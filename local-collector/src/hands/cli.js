// 비서가 한 줄 명령으로 부르는 손. 첫 open이 보이는 창을 띄우고, 다음 명령들이 같은 창을 이어 쓴다.
//   open <주소> | wait | look | click <ref> | fill <ref> <값> | download <ref> <화면 건수> <화면 합계> | close
import fs from 'node:fs/promises';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import crypto from 'node:crypto';
import { spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { BrowserHands } from './browserHands.js';

const HOME = process.env.F2R_HANDS_HOME || path.join(os.homedir(), '.f2r-ledger-hands');
const STATE = path.join(HOME, 'session.json');
const IDLE_MS = 30 * 60_000;

async function launch() {
  const { chromium } = await import('playwright');
  const headless = process.env.F2R_HANDS_TEST_HEADLESS === '1';
  let last;
  // PC에 이미 있는 브라우저를 먼저 쓴다. 따로 내려받지 않아도 된다.
  for (const channel of headless ? [undefined] : ['chrome', 'msedge', undefined]) {
    try { return await chromium.launch({ headless, channel }); } catch (e) { last = e; }
  }
  throw last;
}

async function serve() {
  const token = crypto.randomBytes(24).toString('hex');
  const hands = new BrowserHands(await launch(), {
    downloadDir: path.join(HOME, 'files'), allowLoopback: process.env.F2R_HANDS_TEST_LOOPBACK === '1',
  });
  let idle;
  const stop = async () => { await hands.close().catch(() => {}); await fs.rm(STATE, { force: true }); process.exit(0); };
  const touch = () => { clearTimeout(idle); idle = setTimeout(stop, IDLE_MS); };
  const run = { open: (a) => hands.open(a[0]), wait: (a) => hands.waitLogin(a[0] ? Number(a[0]) : undefined), look: () => hands.look(),
    click: (a) => hands.click(a[0]), fill: (a) => hands.fill(a[0], a[1] ?? ''), download: (a) => hands.download(a[0], { count: a[1], total: a[2] }),
    close: () => ({ status: 'CLOSED' }) };
  const server = http.createServer(async (req, res) => {
    if (req.headers.authorization !== `Bearer ${token}` || req.method !== 'POST') { res.writeHead(403).end(); return; }
    touch();
    let body = '';
    for await (const c of req) body += c;
    const [name, ...args] = JSON.parse(body);
    let out;
    try { out = run[name] ? await run[name](args) : { error: 'UNKNOWN_COMMAND' }; } catch (e) { out = { error: e.message.split('\n')[0] }; }
    res.end(JSON.stringify(out));
    if (name === 'close') setTimeout(stop, 50);
  });
  server.requestTimeout = 0;
  server.listen(0, '127.0.0.1', async () => {
    await fs.mkdir(HOME, { recursive: true, mode: 0o700 });
    await fs.writeFile(STATE, JSON.stringify({ port: server.address().port, token }), { mode: 0o600 });
    touch();
  });
}

const readState = () => fs.readFile(STATE, 'utf8').then(JSON.parse).catch(() => null);

function send({ port, token }, command) {
  return new Promise((resolve, reject) => {
    const req = http.request({ host: '127.0.0.1', port, method: 'POST', headers: { authorization: `Bearer ${token}` } }, async (res) => {
      let body = '';
      for await (const c of res) body += c;
      try { resolve(JSON.parse(body)); } catch { reject(new Error('NO_WINDOW')); }
    });
    req.on('error', () => reject(new Error('NO_WINDOW')));
    req.end(JSON.stringify(command));
  });
}

export async function command(args) {
  let state = await readState();
  if (args[0] === 'open') {
    const alive = state && await send(state, ['ping']).then(() => true, () => false);
    if (!alive) {
      await fs.rm(STATE, { force: true });
      spawn(process.execPath, [fileURLToPath(import.meta.url), '--serve'], { detached: true, stdio: 'ignore', windowsHide: true }).unref();
      state = null;
      for (let i = 0; i < 120 && !state; i += 1) { await new Promise((r) => setTimeout(r, 250)); state = await readState(); }
    }
  }
  if (!state) return { error: 'NO_WINDOW' };
  return send(state, args).catch((e) => ({ error: e.message }));
}

if (process.argv[1] && fileURLToPath(import.meta.url) === path.resolve(process.argv[1])) {
  if (process.argv[2] === '--serve') await serve();
  else {
    const out = await command(process.argv.slice(2));
    console.log(JSON.stringify(out, null, 1));
    if (out.error) process.exitCode = 1;
  }
}
