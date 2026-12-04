import assert from 'node:assert/strict';
import { test } from 'node:test';
import startPage from '../../../src/main/resources/static/js/codi_start.js';

const androidApp = 'intent://#Intent;package=com.anthropic.claude;end';
const playStore = 'https://play.google.com/store/apps/details?id=com.anthropic.claude';
const iosApp = 'claude://';
const appStore = 'https://apps.apple.com/app/id6473753684';
const address = 'https://feel2real.co.kr/mcp';

for (const [platform, app, store] of [['android', androidApp, playStore], ['ios', iosApp, appStore]]) {
  for (const outcome of ['installed', 'absent', 'rejected']) {
    test(`given ${platform} app ${outcome} when opened then system receives the correct destination`, async () => {
      // given
      const calls = [];
      const launcher = { async openUrl({ url }) {
        calls.push(url);
        if (outcome === 'rejected' && url === app) throw new Error();
        return { completed: outcome === 'installed' || url === store };
      } };
      // when
      await startPage.openCodiApp(platform, launcher);
      // then
      assert.deepEqual(calls, outcome === 'installed' ? [app] : [app, store]);
    });
  }
}

function page(platform, connected) {
  const nodes = {}, launches = [], copies = [], requests = [], timers = new Map();
  const ids = ['codiStart', 'codiConnectGuide', 'codiGuideClose', 'codiCopyAddress', 'codiContinue',
    'codiLaunchStatus', 'codiGuideStatus'];
  for (const id of ids) nodes[id] = {
    open: false, textContent: '', addEventListener(type, callback) { this[type] = callback; },
    showModal() { this.open = true; }, close() { this.open = false; }, focus() { this.focused = true; }
  };
  const win = {
    async fetch(url) {
      requests.push(url);
      if (connected instanceof Error) throw connected;
      return { ok: true, json: async () => connected };
    },
    setTimeout(fn) { timers.set(fn, fn); return fn; }, clearTimeout(fn) { timers.delete(fn); },
    location: { assign: url => launches.push(url) },
    navigator: { clipboard: { writeText: async value => copies.push(value) } }
  };
  if (platform !== 'web') win.Capacitor = {
    getPlatform: () => platform,
    Plugins: {
      AppLauncher: { async openUrl({ url }) { launches.push(url); return { completed: true }; } },
      Clipboard: { write: async ({ string }) => copies.push(string) }
    }
  };
  startPage.bindCodiStart(win, { getElementById: id => nodes[id] });
  return { nodes, launches, copies, requests, timers, win };
}

test('given an active grant when starting twice then skip guide and recheck each time', async () => {
  // given
  const { nodes, launches, requests } = page('android', true);
  // when
  await nodes.codiStart.click();
  await nodes.codiStart.click();
  // then
  assert.equal(nodes.codiConnectGuide.open, false);
  assert.deepEqual(launches, [androidApp, androidApp]);
  assert.deepEqual(requests, Array(2).fill('/api/mcp/connections/active'));
});

for (const platform of ['android', 'ios', 'web']) {
  test(`given ${platform} first connection when starting and copying then guide precedes handoff`, async () => {
    // given
    const { nodes, launches, copies, requests, timers } = page(platform, false);
    // when
    await nodes.codiStart.click();
    // then
    assert.equal(nodes.codiConnectGuide.open, true);
    assert.equal(launches.length, 0);
    assert.equal(requests.length, platform === 'web' ? 0 : 1);
    // when
    await nodes.codiCopyAddress.click();
    // then
    assert.deepEqual(copies, [address]);
    assert.equal(nodes.codiGuideStatus.textContent, '주소를 복사했습니다');
    for (const fn of timers.values()) fn();
    assert.equal(nodes.codiGuideStatus.textContent, '');
    // when
    await nodes.codiContinue.click();
    // then
    assert.deepEqual(launches, [{ android: androidApp, ios: iosApp, web: 'https://claude.ai/download' }[platform]]);
  });
}

test('given unavailable connection status when guide is dismissed then no external app opens', async () => {
  // given
  const { nodes, launches } = page('ios', new Error());
  // when
  await nodes.codiStart.click();
  assert.equal(nodes.codiConnectGuide.open, true);
  nodes.codiGuideClose.click();
  // then
  assert.equal(nodes.codiConnectGuide.open, false);
  assert.equal(nodes.codiStart.focused, true);
  assert.deepEqual(launches, []);
});

test('given unavailable native handlers when using guide then failed operations remain retryable', async () => {
  // given
  const { nodes, win } = page('android', false);
  delete win.Capacitor.Plugins.Clipboard;
  win.Capacitor.Plugins.AppLauncher.openUrl = async () => ({ completed: false });
  // when
  await nodes.codiStart.click();
  await nodes.codiCopyAddress.click();
  // then
  assert.match(nodes.codiGuideStatus.textContent, /길게 눌러/);
  // when
  await nodes.codiContinue.click();
  // then
  assert.match(nodes.codiGuideStatus.textContent, /열 수 없습니다/);
  assert.equal(nodes.codiConnectGuide.open, true);
  assert.equal(nodes.codiContinue.disabled, false);
});
