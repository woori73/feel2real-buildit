import {mkdtemp, rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {setTimeout as delay} from 'node:timers/promises';
import {chromium} from 'playwright';
import {login, openWork, PhoneRequired, scopedState, siteConfig, watchAccess, work} from './sites.mjs';

async function networkPolicy(context, config) {
  await context.routeWebSocket(/.*/, (socket) => socket.close());
  await context.route('**/*', async (route) => {
    try {
      const req = route.request();
      const url = new URL(req.url());
      if (!config.origins.has(url.origin) ||
          (!['GET', 'HEAD'].includes(req.method()) && !config.postUrls.has(url.origin + url.pathname))) {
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
          if (!config.origins.has(target.origin) || target.username || target.password || replay) {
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

async function awaitApproval(api, job, pollMs, limit) {
  let approval = await api.requestApproval(job);
  while (approval.status === 'PENDING' && Date.now() < limit) {
    await delay(pollMs);
    approval = await api.approval(job, approval.id);
  }
  if (['PENDING', 'DENIED', 'EXPIRED'].includes(approval.status)) throw new ApprovalWait();
  if (approval.status !== 'APPROVED' || !approval.id) throw new Error('INVALID_APPROVAL');
  return approval.id;
}

export async function runOnce({
  api, configs, tmpRoot = tmpdir(), executablePath, testBrowser = false, log = () => {},
  approvalPollMs = 3000,
}) {
  const job = await api.claim();
  if (!job) return 'IDLE';
  let folder;
  let browser;
  let context;
  let result = {outcome: 'FAILED'};
  try {
    if (job.preferredWorker !== 'CLOUD_BROWSER') throw new Error('INVALID_WORKER');
    const config = siteConfig(job.siteHost, configs[job.task], testBrowser);
    const limit = Date.now() + 16 * 60_000;
    const approve = () => awaitApproval(api, job, approvalPollMs, limit);
    const sessionApproval = await approve();
    let saved = scopedState((await api.session(job, sessionApproval))?.state, config);
    folder = await mkdtemp(join(tmpRoot, 'codi-job-'));
    browser = await chromium.launch({
      headless: true,
      executablePath,
      chromiumSandbox: !testBrowser,
      env: {PATH: process.env.PATH, HOME: folder, TMPDIR: folder, LANG: 'C.UTF-8'},
      downloadsPath: folder,
      args: ['--disable-dev-shm-usage', '--disable-background-networking',
        '--force-webrtc-ip-handling-policy=disable_non_proxied_udp'],
      timeout: 12_000,
    });
    const openBrowser = async (state) => {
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
      // Do not carry an expired site's cookies, local storage or init scripts into the next login.
      if (context) await context.close();
      context = undefined;
      page = await openBrowser();
      let passwordApproval;
      const refreshed = await login(page, config, async () => {
        passwordApproval = await approve();
        return api.password(job, passwordApproval);
      });
      if (!await openWork(page, config)) throw new PhoneRequired();
      if (refreshed) await api.saveSession(job, passwordApproval, scopedState(await context.storageState(), config));
    }
    result = await work(page, job, config);
  } catch (error) {
    if (error instanceof ApprovalWait) result = {outcome: 'APPROVAL_WAIT'};
    else if (error instanceof PhoneRequired) result = {outcome: 'PHONE_REQUIRED'};
  } finally {
    try {
      if (browser) await browser.close();
    } catch {
      result = {outcome: 'FAILED'};
    }
    try {
      if (folder) await rm(folder, {recursive: true, force: true});
    } catch {
      result = {outcome: 'FAILED'};
    }
  }
  await api.finish(job, result);
  log(result.outcome);
  return result.outcome;
}
