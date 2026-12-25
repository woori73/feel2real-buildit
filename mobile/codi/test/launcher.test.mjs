import assert from 'node:assert/strict';
import { cpSync, mkdtempSync, readFileSync, rmSync } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';
import buildWeb from '../scripts/build-web.cjs';

const root = fileURLToPath(new URL('..', import.meta.url));
function makeBuild(t, origin, kind) {
  const dir = mkdtempSync(path.join(os.tmpdir(), 'codi-launch-'));
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  cpSync(path.join(root, 'www'), path.join(dir, 'www'), { recursive: true });
  cpSync(path.join(root, 'capacitor.config.js'), path.join(dir, 'capacitor.config.js'));
  buildWeb.build(dir, origin, kind);
  const config = createRequire(import.meta.url)(path.join(dir, 'capacitor.config.js'));
  const script = ['entry.js', 'launch.js'].map(name => readFileSync(path.join(dir, config.webDir, name), 'utf8')).join('\n');
  return { config, script, dir };
}
function openPage(script, retryButton, timers = []) {
  const navigations = [];
  runInNewContext(script, {
    document: { getElementById: () => retryButton },
    window: { location: { replace: url => navigations.push(url) }, setTimeout: (run, ms) => timers.push({ run, ms }) }
  });
  return navigations;
}

test('production and pilot builds use the same destination for entry, retry and the native allowlist', t => {
  for (const origin of [undefined, 'https://pilot.example.test', 'https://pilot.example.test:8443']) {
    const { config, script } = makeBuild(t, origin);
    const entry = `${origin ?? 'https://feel2real.co.kr'}/codi`;
    assert.deepEqual(openPage(script, null), [entry]);
    assert.deepEqual(config.server.allowNavigation, [new URL(entry).hostname, 'nid.naver.com', 'kauth.kakao.com', 'accounts.kakao.com']);
    const handlers = {};
    const visits = openPage(script, { addEventListener: (event, handler) => { handlers[event] = handler; } });
    assert.equal(visits.length, 0);
    handlers.click();
    assert.deepEqual(visits, [entry]);
  }
});

test('given the member app when it is built then its name, id and first screen are not the operator app', t => {
  // given / when
  const { config, script, dir } = makeBuild(t, undefined, 'member');
  const pages = ['index.html', 'offline.html', 'load-error.html'].map(name => readFileSync(path.join(dir, config.webDir, name), 'utf8')).join('\n');
  // then
  assert.equal(config.appId, 'kr.co.feel2real.newstart');
  assert.equal(config.appName, 'F2R 채무조정');
  assert.deepEqual(openPage(script, null), ['https://feel2real.co.kr/codi/in?app=1']);
  assert.doesNotMatch(pages, /코디|학원/);
  assert.equal(makeBuild(t).config.appId, 'kr.co.feel2real.codi');
  assert.throws(() => makeBuild(t, undefined, 'other'));
});

test('build rejects cleartext URLs, paths, credentials, query parameters and fragments', () => {
  for (const value of ['http://pilot.test','https://pilot.test/chat','https://a:b@pilot.test','https://pilot.test/?a=1','https://pilot.test/#demo']) {
    assert.throws(() => buildWeb.resolveOrigin(value));
  }
});


test('given a native speech build when launching then recognized speech cannot enter bridge debug logs', t => {
  // given / when
  const { config } = makeBuild(t, 'https://pilot.example.test');
  // then
  assert.equal(config.loggingBehavior, 'none');
  assert.equal(config.android.webContentsDebuggingEnabled, false);
});

test('given the offline screen during a deploy restart when nobody taps retry then it reconnects to Codi by itself', t => {
  // given
  const { script } = makeBuild(t, 'https://pilot.example.test');
  const timers = [];
  // when
  const visits = openPage(script, { addEventListener() {} }, timers);
  // then
  assert.equal(visits.length, 0);
  assert.equal(timers.length, 1);
  assert.ok(timers[0].ms >= 3000 && timers[0].ms <= 10000);
  timers[0].run();
  assert.deepEqual(visits, ['https://pilot.example.test/codi']);
});

function runErrorPage(t, search) {
  // given: the bundled entry plus the error page script, as the app loads them.
  const tmp = mkdtempSync(path.join(os.tmpdir(), 'codi-error-'));
  t.after(() => rmSync(tmp, { recursive: true, force: true }));
  cpSync(path.join(root, 'www'), path.join(tmp, 'www'), { recursive: true });
  cpSync(path.join(root, 'capacitor.config.js'), path.join(tmp, 'capacitor.config.js'));
  buildWeb.build(tmp, 'https://pilot.example.test');
  const script = ['entry.js', 'load-error.js'].map(name => readFileSync(path.join(tmp, '.build/www', name), 'utf8')).join('\n');
  const buttons = { retry: { hidden: false, handlers: {}, addEventListener(e, h) { this.handlers[e] = h; } },
    back: { hidden: false, handlers: {}, addEventListener(e, h) { this.handlers[e] = h; } } };
  const navigations = [];
  runInNewContext(script, {
    URL, URLSearchParams,
    document: { getElementById: id => buttons[id] },
    window: { location: { search, replace: url => navigations.push(url) } }
  });
  return { buttons, navigations };
}

test('given a failed F2R screen when the app error page opens then retry reopens it and back returns to Codi', t => {
  // given
  const failed = 'https://pilot.example.test/academy/enrolled-approvals?business=3';
  // when
  const { buttons, navigations } = runErrorPage(t, '?retry=' + encodeURIComponent(failed));
  buttons.retry.handlers.click();
  buttons.back.handlers.click();
  // then
  assert.equal(buttons.retry.hidden, false);
  assert.deepEqual(navigations, [failed, 'https://pilot.example.test/codi']);
});

test('given a retry address on another site when the error page opens then it hides retry and never goes there', t => {
  for (const search of ['?retry=' + encodeURIComponent('https://evil.example/x'), '?retry=javascript:alert(1)', '?retry=' + encodeURIComponent('http://pilot.example.test/x'), '']) {
    // given / when
    const { buttons, navigations } = runErrorPage(t, search);
    buttons.back.handlers.click();
    // then
    assert.equal(buttons.retry.hidden, true, search);
    assert.equal(buttons.retry.handlers.click, undefined, search);
    assert.deepEqual(navigations, ['https://pilot.example.test/codi']);
  }
});
