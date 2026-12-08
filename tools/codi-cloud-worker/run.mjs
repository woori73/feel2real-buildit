import {workerApi} from './api.mjs';
import {runOnce} from './worker.mjs';

process.umask(0o077);
delete process.env.DEBUG;
delete process.env.PWDEBUG;
// One Fargate task runs at most one job. Keep a hard deadline below the server-side lease.
const deadline = setTimeout(() => {
  process.stderr.write('CLOUD_WORKER_DEADLINE\n');
  process.exit(1);
}, 18 * 60_000);
try {
  const configs = JSON.parse(process.env.CODI_SITE_CONFIG_JSON || '{}');
  const api = workerApi(process.env.F2R_ORIGIN, process.env.F2R_CLOUD_TOKEN);
  delete process.env.F2R_CLOUD_TOKEN;
  await runOnce({api, configs, log: (event) => process.stdout.write(event + '\n')});
} catch {
  process.stderr.write('CLOUD_WORKER_FAILED\n');
  process.exitCode = 1;
} finally {
  clearTimeout(deadline);
}
