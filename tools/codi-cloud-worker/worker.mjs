import {mkdtemp, rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {setTimeout as delay} from 'node:timers/promises';
import {chromium} from 'playwright';
import {login, openWork, permitsRequest, PhoneRequired, scopedState, siteConfig, watchAccess, work} from './sites.mjs';

async function networkPolicy(context, config) {
  await context.routeWebSocket(/.*/, (socket) => socket.close());
  await context.route('**/*', async (route) => {
    try {
      const req = route.request();
      const url = new URL(req.url());
      if (!permitsRequest(config, url, req.method(), req.postData(), req.headers()['content-type'])) {
        await route.abort('blockedbyclient');
        return;
      }
      // Inspect the redirect before letting Chromium follow it. Service workers and sockets are disabled.
      const response = await route.fetch({maxRedirects: 0, timeout: 12_000});
      try {
        const location = response.headers().location;
        if (response.status() >= 300 && response.status() < 400 && location) {
          const target = new URL(location, url);
          // 307/308 can replay the login body to a different endpoint.
          const replay = [307, 308].includes(response.status()) && !['GET', 'HEAD'].includes(req.method());
          const method = req.method() === 'HEAD' ? 'HEAD' : 'GET';
          if (replay || !permitsRequest(config, target, method)) {
            await route.abort('blockedbyclient');
            return;
          }
        }
        await route.fulfill({response});
      } finally {
        await response.dispose();
      }
    } catch {
      await route.abort('failed').catch(() => {});
    }
  });
}

class ApprovalWait extends Error {}

async function awaitApproval(api, job, pollMs, limit, signal) {
  const remaining = Math.floor(limit - performance.now());
  if (remaining <= 0) throw new ApprovalWait();
  const budget = AbortSignal.timeout(remaining);
  const polling = AbortSignal.any([signal, budget]);
  try {
    let approval = await api.requestApproval(job, polling);
    while (approval.status === 'PENDING') {
      await delay(pollMs, undefined, {signal: polling});
      approval = await api.approval(job, approval.id, polling);
    }
    polling.throwIfAborted();
    if (['DENIED', 'EXPIRED'].includes(approval.status)) throw new ApprovalWait();
    if (approval.status !== 'APPROVED' || !approval.id) throw new Error('INVALID_APPROVAL');
    return approval.id;
  } catch (error) {
    if (budget.aborted && !signal.aborted) throw new ApprovalWait();
    throw error;
  }
}

export const APPROVAL_MAX_MS = 12 * 60_000;
const failed = Object.freeze({outcome: 'FAILED'});

async function closeWithinBudget(browser) {
  if (!browser) return;
  const timer = new AbortController();
  try {
    await Promise.race([
      browser.close(),
      delay(3000, undefined, {signal: timer.signal}).then(() => { throw new Error('BROWSER_CLOSE_TIMEOUT'); }),
    ]);
  } finally {
    timer.abort();
  }
}

export async function runOnce({
  api, configs, tmpRoot = tmpdir(), executablePath, testBrowser = false, log = () => {},
  approvalPollMs = 3000, approvalWaitMs = APPROVAL_MAX_MS, signal = new AbortController().signal,
}) {
  const job = await api.claim(signal);
  if (!job) return 'IDLE';

  let folder;
  let opening;
  let browser;
  let context;
  let result = failed;
  let stop;
  const interrupted = new Promise((resolve, reject) => {
    stop = () => reject(new Error('WORKER_INTERRUPTED'));
    if (signal.aborted) stop();
    else signal.addEventListener('abort', stop, {once: true});
  });

  async function execute() {
    signal.throwIfAborted();
    if (job.preferredWorker !== 'CLOUD_BROWSER') throw new Error('INVALID_WORKER');
    const config = siteConfig(job.siteHost, configs[job.task], testBrowser);
    const limit = performance.now() + Math.min(approvalWaitMs, APPROVAL_MAX_MS);
    const approve = () => awaitApproval(api, job, approvalPollMs, limit, signal);
    const sessionApproval = await approve();
    let saved = scopedState((await api.session(job, sessionApproval, signal))?.state, config);
    signal.throwIfAborted();
    const temp = await mkdtemp(join(tmpRoot, 'codi-job-'));
    if (signal.aborted) {
      await rm(temp, {recursive: true, force: true});
      signal.throwIfAborted();
    }
    folder = temp;
    opening = chromium.launch({
      headless: true,
      executablePath,
      chromiumSandbox: !testBrowser,
      env: {PATH: process.env.PATH, HOME: folder, TMPDIR: folder, LANG: 'C.UTF-8'},
      downloadsPath: folder,
      args: ['--disable-dev-shm-usage', '--disable-background-networking',
        '--force-webrtc-ip-handling-policy=disable_non_proxied_udp'],
      timeout: 12_000,
    });
    browser = await opening;
    signal.throwIfAborted();
    const openBrowser = async (state) => {
      signal.throwIfAborted();
      context = await browser.newContext({
        storageState: state,
        acceptDownloads: false,
        serviceWorkers: 'block',
      });
      context.setDefaultTimeout(8_000);
      context.setDefaultNavigationTimeout(12_000);
      await networkPolicy(context, config);
      const page = await context.newPage();
      watchAccess(page);
      return page;
    };
    let page = saved ? await openBrowser(saved) : undefined;
    const authenticated = page && await openWork(page, config);
    saved = undefined;
    if (!authenticated) {
      if (context) await context.close();
      context = undefined;
      page = await openBrowser();
      let passwordApproval;
      const refreshed = await login(page, config, async () => {
        signal.throwIfAborted();
        passwordApproval = await approve();
        return api.password(job, passwordApproval, signal);
      });
      if (!await openWork(page, config)) throw new PhoneRequired();
      if (refreshed) await api.saveSession(job, passwordApproval, scopedState(await context.storageState(), config), signal);
    }
    signal.throwIfAborted();
    return work(page, job, config);
  }

  try {
    result = await Promise.race([execute(), interrupted]);
  } catch (error) {
    if (!signal.aborted && error instanceof ApprovalWait) result = {outcome: 'APPROVAL_WAIT'};
    else if (!signal.aborted && error instanceof PhoneRequired) result = {outcome: 'PHONE_REQUIRED'};
  } finally {
    signal.removeEventListener('abort', stop);
    try {
      // If shutdown raced Chromium startup, close it before removing its temporary directory.
      if (!browser && opening) browser = await opening;
      await closeWithinBudget(browser);
    } catch {
      result = failed;
    }
    try {
      if (folder) await rm(folder, {recursive: true, force: true});
    } catch {
      result = failed;
    }
  }
  const outcome = await api.finish(job, signal.aborted ? failed : result);
  log(outcome);
  return outcome;
}
