// 명령이 하나씩 따로 불려도 같은 창이 이어지는지 본다.
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { execFile } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const CLI = fileURLToPath(new URL('../src/hands/cli.js', import.meta.url));

test('따로 부른 명령들이 같은 창을 이어 쓰고 닫으면 끝난다', async (t) => {
  // given
  const home = fs.mkdtempSync(path.join(os.tmpdir(), 'hands-cli-'));
  let loggedIn = false;
  const server = http.createServer((q, res) => {
    res.setHeader('content-type', 'text/html; charset=utf-8');
    res.end(loggedIn ? '<a href="#">로그아웃</a><button>조회</button>' : '<meta http-equiv="refresh" content="1"><input type="password">');
  });
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  const env = { ...process.env, F2R_HANDS_HOME: home, F2R_HANDS_TEST_HEADLESS: '1', F2R_HANDS_TEST_LOOPBACK: '1' };
  const hands = (...args) => new Promise((resolve) => execFile(process.execPath, [CLI, ...args], { env }, (_, out) => resolve(JSON.parse(out))));
  t.after(async () => { await hands('close'); server.close(); fs.rmSync(home, { recursive: true, force: true }); });
  // when
  const opened = await hands('open', `http://127.0.0.1:${server.address().port}/`);
  const early = await hands('look');
  loggedIn = true;
  const waited = await hands('wait', '10000');
  const view = await hands('look');
  const closed = await hands('close');
  await new Promise((r) => setTimeout(r, 1500));
  const after = await hands('look');
  // then
  assert.equal(opened.status, 'WAITING_FOR_LOGIN');
  assert.equal(early.error, 'LOGIN_IS_FOR_THE_PERSON');
  assert.equal(waited.status, 'LOGGED_IN');
  assert.deepEqual(view.controls.map((c) => c.label), ['로그아웃', '조회']);
  assert.equal(closed.status, 'CLOSED');
  assert.equal(after.error, 'NO_WINDOW');
});
