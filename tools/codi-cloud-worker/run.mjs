import {pathToFileURL} from 'node:url';
import {workerApi} from './api.mjs';
import {runOnce} from './worker.mjs';

export async function runWorker(options, {deadlineMs = 18 * 60_000, events = process} = {}) {
  const controller = new AbortController();
  const stop = () => controller.abort();
  const shutdownEvents = ['SIGTERM', 'SIGINT', 'uncaughtException', 'unhandledRejection'];
  for (const event of shutdownEvents) events.on(event, stop);
  const deadline = setTimeout(stop, deadlineMs);
  try {
    return await runOnce({...options, signal: controller.signal});
  } finally {
    clearTimeout(deadline);
    for (const event of shutdownEvents) events.off(event, stop);
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  process.umask(0o077);
  delete process.env.DEBUG;
  delete process.env.PWDEBUG;
  try {
    const configs = JSON.parse(process.env.CODI_SITE_CONFIG_JSON || '{}');
    const api = workerApi(process.env.F2R_ORIGIN, process.env.F2R_CLOUD_TOKEN);
    delete process.env.F2R_CLOUD_TOKEN;
    const outcome = await runWorker({api, configs, log: (event) => process.stdout.write(event + '\n')});
    if (outcome === 'FAILED') process.exit(1);
  } catch {
    process.stderr.write('CLOUD_WORKER_FAILED\n');
    process.exit(1);
  }
}
