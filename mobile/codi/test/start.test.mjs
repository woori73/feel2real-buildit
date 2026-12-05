import assert from 'node:assert/strict';
import { test } from 'node:test';
import startPage from '../../../src/main/resources/static/js/codi_start.js';

import guidePage from '../../../src/main/resources/static/js/codi_guide.js';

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

function page(platform, connected, userAgent = '', setupState) {
  const nodes = {}, launches = [], copies = [], requests = [], timers = new Map();
  const ids = ['codiStart', 'codiConnectGuide', 'codiGuideClose', 'codiCopyAddress', 'codiContinue',
    'codiLaunchStatus', 'codiGuideStatus', 'copyStatus', 'codiGuideTitle', 'codiGuideIntro'];
  if (setupState) ids.push('codiSetup', 'codiRemainingSetup');
  for (const id of ids) nodes[id] = {
    open: false, textContent: '', addEventListener(type, callback) { this[type] = callback; },
    showModal() { this.open = true; }, close() { this.open = false; }, focus() { this.focused = true; }
  };
  const controls = new Map();
  if (setupState) nodes.codiSetup.querySelector = key => {
    if (!controls.has(key)) controls.set(key, { addEventListener(type, callback) { this[type] = callback; } });
    return controls.get(key);
  };
  const win = {
    localStorage: { getItem: () => setupState?.stored || '[]', setItem() {} },
    async fetch(url) {
      requests.push(url);
      if (url === '/api/codi/setup-status') return { ok: !!setupState.flags, json: async () => setupState.flags };
      if (connected instanceof Error) throw connected;
      return { ok: true, json: async () => connected };
    },
    setTimeout(fn) { timers.set(fn, fn); return fn; }, clearTimeout(fn) { timers.delete(fn); },
    location: { assign: url => launches.push(url) },
    navigator: { userAgent, clipboard: { writeText: async value => copies.push(value) } }
  };
  if (platform !== 'web') win.Capacitor = {
    getPlatform: () => platform,
    Plugins: {
      AppLauncher: { async openUrl({ url }) { launches.push(url); return { completed: true }; } },
      Clipboard: { write: async ({ string }) => copies.push(string) }
    }
  };
  const elements = { 'code': { textContent: address }, '[data-copy-status]': nodes.copyStatus,
    '[data-copy-connector]': nodes.codiCopyAddress };
  guidePage.bindConnectorCopy(win, { querySelector: selector => elements[selector] });
  startPage.bindCodiStart(win, { getElementById: id => nodes[id] });
  return { nodes, launches, copies, requests, timers, win };
}

test('given an active grant when starting twice then skip guide and recheck each time', async () => {
  // given
  const { nodes, launches, requests } = page('android', [{ revoked: true, expires_at: '2099-01-01' }, { revoked: false, expires_at: '2099-01-01' }]);
  // when
  await nodes.codiStart.click();
  await nodes.codiStart.click();
  // then
  assert.equal(nodes.codiConnectGuide.open, false);
  assert.deepEqual(launches, [androidApp, androidApp]);
  assert.deepEqual(requests, Array(2).fill('/api/mcp/connections?view=status'));
});

for (const platform of ['android', 'ios', 'web']) {
  test(`given ${platform} first connection when starting and copying then guide precedes handoff`, async () => {
    // given
    const { nodes, launches, copies, requests, timers } = page(platform, []);
    // when
    await nodes.codiStart.click();
    // then
    assert.equal(nodes.codiConnectGuide.open, true);
    assert.deepEqual(launches, platform === 'web' ? [] : [{ android: androidApp, ios: iosApp }[platform]]);
    assert.equal(nodes.codiGuideTitle.textContent, '처음 한 번 연결하기');
    assert.equal(requests.length, 1);
    // when
    await nodes.codiCopyAddress.click();
    // then
    assert.deepEqual(copies, [address]);
    assert.equal(nodes.copyStatus.textContent, '주소를 복사했습니다');
    for (const fn of timers.values()) fn();
    assert.equal(nodes.copyStatus.textContent, '');
    // when
    await nodes.codiContinue.click();
    // then
    assert.deepEqual(launches.at(-1), { android: androidApp, ios: iosApp, web: 'https://claude.ai/download' }[platform]);
  });
}

test('given expired and revoked history when starting then offer reconnection before handoff', async () => {
  // given
  const { nodes, launches } = page('ios', [{ revoked: false, expires_at: '2000-01-01' },
    { revoked: true, expires_at: '2099-01-01' }]);
  // when
  await nodes.codiStart.click();
  // then
  assert.equal(nodes.codiConnectGuide.open, true);
  assert.equal(nodes.codiGuideTitle.textContent, '연결이 끊겼어요');
  assert.match(nodes.codiGuideIntro.textContent, /30일 동안 쓰지 않았거나 비밀번호/);
  assert.deepEqual(launches, [iosApp]);
  nodes.codiGuideClose.click();
  assert.equal(nodes.codiConnectGuide.open, false);
  assert.equal(nodes.codiStart.focused, true);
});

test('given an unavailable status service when starting then open the native app immediately', async () => {
  // given
  const { nodes, launches } = page('ios', new Error());
  // when
  await nodes.codiStart.click();
  // then
  assert.equal(nodes.codiConnectGuide.open, false);
  assert.deepEqual(launches, [iosApp]);
});

test('given a connection expiring at this instant when classifying then it is disconnected', () => {
  // given
  const expiry = '2030-05-01T00:00:00Z';
  // when / then
  assert.equal(startPage.connectionHistory([{ revoked: false, expires_at: expiry }], Date.parse(expiry)), 'disconnected');
});

test('given unavailable native handlers when using guide then failed operations remain retryable', async () => {
  // given
  const { nodes, win } = page('android', []);
  delete win.Capacitor.Plugins.Clipboard;
  win.Capacitor.Plugins.AppLauncher.openUrl = async () => ({ completed: false });
  // when
  await nodes.codiStart.click();
  await nodes.codiCopyAddress.click();
  // then
  assert.match(nodes.copyStatus.textContent, /길게 눌러/);
  // when
  await nodes.codiContinue.click();
  // then
  assert.match(nodes.codiGuideStatus.textContent, /열 수 없습니다/);
  assert.equal(nodes.codiConnectGuide.open, true);
  assert.equal(nodes.codiContinue.disabled, false);
});

const appShellAgent = 'Mozilla/5.0 (Linux; Android 15; SM-F956N Build/AP3A; wv) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36';

test('given the installed app without native bridge and an active grant when starting then hand Claude to Android directly', async () => {
  // given
  const { nodes, launches } = page('web', [{ revoked: false, expires_at: '2099-01-01' }], appShellAgent);
  // when
  await nodes.codiStart.click();
  await nodes.codiStart.click();
  // then
  assert.equal(nodes.codiConnectGuide.open, false);
  assert.deepEqual(launches, [playStore, playStore]);
  assert.equal(nodes.codiContinue.textContent, '');
});

test('given the installed app without native bridge and no grant when continuing then open Claude instead of the download page', async () => {
  // given
  const { nodes, launches } = page('web', [], appShellAgent);
  // when
  await nodes.codiStart.click();
  // then
  assert.equal(nodes.codiConnectGuide.open, true);
  assert.deepEqual(launches, [playStore]);
  // when
  await nodes.codiContinue.click();
  // then
  assert.deepEqual(launches, [playStore, playStore]);
  assert.equal(nodes.codiConnectGuide.open, false);
});

test('given user agents when detecting the app shell then only Android WebView without bridge qualifies', () => {
  // given / when / then
  assert.equal(startPage.inAndroidAppShell({ navigator: { userAgent: appShellAgent } }), true);
  assert.equal(startPage.inAndroidAppShell({ navigator: { userAgent: 'Mozilla/5.0 (Linux; Android 15) Chrome/131.0 Mobile' } }), false);
  assert.equal(startPage.inAndroidAppShell({ navigator: { userAgent: appShellAgent }, Capacitor: { getPlatform: () => 'android' } }), false);
});

function withTasks(platform, connected, userAgent) {
  const task = { dataset: { say: '오늘 출석 확인해 줘' }, addEventListener(type, cb) { this[type] = cb; } };
  const built = page(platform, connected, userAgent);
  const doc = { getElementById: id => built.nodes[id], querySelectorAll: () => [task] };
  startPage.bindCodiStart(built.win, doc);
  return { ...built, task };
}

test('given a connected app when tapping a task then copy its sentence and open Claude without the guide', async () => {
  // given
  const { nodes, launches, copies, task } = withTasks('android', [{ revoked: false, expires_at: '2099-01-01' }]);
  // when
  await task.click();
  // then
  assert.deepEqual(copies, ['오늘 출석 확인해 줘']);
  assert.deepEqual(launches, [androidApp]);
  assert.equal(nodes.codiConnectGuide.open, false);
  assert.match(nodes.codiLaunchStatus.textContent, /붙여넣으세요/);
});

test('given a connected web browser when tapping a task then open Claude web with the sentence filled in', async () => {
  // given
  const { launches, task } = withTasks('web', [{ revoked: false, expires_at: '2099-01-01' }]);
  // when
  await task.click();
  // then
  assert.deepEqual(launches, ['https://claude.ai/new?q=' + encodeURIComponent('오늘 출석 확인해 줘')]);
});

test('given no connection when tapping a task then open Claude and keep the connector guide waiting', async () => {
  // given
  const { nodes, launches, task } = withTasks('android', []);
  // when
  await task.click();
  // then
  assert.equal(nodes.codiConnectGuide.open, true);
  assert.equal(nodes.codiGuideTitle.textContent, '처음 한 번 연결하기');
  assert.deepEqual(launches, [androidApp]);
});

test('given a feature card with a short when tapped then play it first and hand the task over from the player', async () => {
  // given
  const video = { src: '', poster: '', pause() { this.paused = true; }, play() { this.playing = true; return Promise.resolve(); } };
  const go = { addEventListener(type, cb) { this[type] = cb; } };
  const close = { addEventListener(type, cb) { this[type] = cb; } };
  const title = { textContent: '' };
  const player = { open: false, showModal() { this.open = true; }, close() { this.open = false; },
    querySelector: sel => ({ video, '[data-player-go]': go, '[data-player-close]': close, '.codi-player-title': title })[sel] };
  const card = { dataset: { say: '오늘 출석 확인해 줘', video: '/video/shorts/ep01-attend' },
    querySelector: () => ({ textContent: '출결코디' }), addEventListener(type, cb) { this[type] = cb; } };
  const built = page('android', [{ revoked: false, expires_at: '2099-01-01' }]);
  built.nodes.codiPlayer = player;
  startPage.bindCodiStart(built.win, { getElementById: id => built.nodes[id], querySelectorAll: () => [card] });
  // when
  card.click();
  // then
  assert.equal(player.open, true);
  assert.equal(video.src, '/video/shorts/ep01-attend.mp4');
  assert.equal(title.textContent, '출결코디');
  assert.deepEqual(built.launches, []);
  // when
  await go.click({ currentTarget: go });
  // then
  assert.equal(player.open, false);
  assert.deepEqual(built.copies, ['오늘 출석 확인해 줘']);
  assert.deepEqual(built.launches, [androidApp]);
});

test('given card names when shortening for the orbit then drop 코디 and fit long names', () => {
  // given
  const names = ['출결코디', '정부지원코디', '모의고사코디', '시험장코디'];
  // when
  const labels = names.map(startPage.orbitLabel);
  // then
  assert.deepEqual(labels, ['출결', '지원', '모의', '시험장']);
});

test('given feature cards when building the orbit then each circle taps its card around Codi', () => {
  // given
  const made = [], classes = new Set(), clicked = [];
  const element = tag => {
    const e = { tag, style: { setProperty(k, v) { this[k] = v; } }, attrs: {}, children: [], dataset: {},
      setAttribute(k, v) { this.attrs[k] = v; }, appendChild(c) { this.children.push(c); }, append(...c) { this.children.push(...c); },
      addEventListener(t, fn) { this[t] = fn; } };
    made.push(e);
    return e;
  };
  const cards = ['출결코디', '채점코디', '정부지원코디'].map(name => ({
    querySelector: s => (s === 'b' ? { textContent: name } : { getAttribute: () => `/video/${name}.jpg` }),
    click() { clicked.push(name); }
  }));
  const host = element('div');
  host.dataset.codiPose = '/img/codi.webp';
  const doc = { getElementById: id => (id === 'codiOrbit' ? host : null), querySelectorAll: () => cards,
    createElement: element, documentElement: { classList: { add: c => classes.add(c) } } };
  // when
  const count = startPage.buildCodiOrbit(doc);
  const nodes = host.children[0].children;
  nodes[2].click();
  // then
  assert.equal(count, 3);
  assert.deepEqual(nodes.map(n => n.style['--a']), ['0deg', '120deg', '240deg']);
  assert.match(nodes[2].innerHTML, /<span>지원<\/span>/);
  assert.equal(nodes[0].attrs['aria-label'], '출결코디');
  assert.deepEqual(clicked, ['정부지원코디']);
  assert.equal(host.children[1].src, '/img/codi.webp');
  assert.ok(classes.has('has-codi-orbit'));
});

test('given no orbit host when building then leave the card grid alone', () => {
  // given
  const classes = new Set();
  const doc = { getElementById: () => null, querySelectorAll: () => [], documentElement: { classList: { add: c => classes.add(c) } } };
  // when
  const count = startPage.buildCodiOrbit(doc);
  // then
  assert.equal(count, 0);
  assert.equal(classes.size, 0);
});

test('given a tapped circle when focusing then the player grows from that circle and the video toggles on tap', () => {
  // given
  const props = {}, classes = new Set();
  const video = { controls: true, paused: true, played: 0, play() { this.played++; }, pause() {} };
  const player = { classList: { add: c => classes.add(c) }, style: { setProperty: (k, v) => { props[k] = v; } }, querySelector: () => video };
  const doc = { getElementById: () => player, defaultView: { innerWidth: 360, innerHeight: 800 } };
  const node = { getBoundingClientRect: () => ({ left: 300, top: 100, width: 40, height: 40 }) };
  // when
  startPage.focusFrom(doc, node);
  video.onclick();
  // then
  assert.ok(classes.has('is-focus'));
  assert.deepEqual(props, { '--from-x': '140px', '--from-y': '-280px' });
  assert.equal(video.controls, false);
  assert.equal(video.played, 1);
});

function setupPage(stored = '[]', state = 'first', fetch) {
  const calls = [], copies = [], listeners = {}, store = { 'codi-setup': stored };
  const el = () => ({ textContent: '', innerHTML: '', addEventListener(t, fn) { this[t] = fn; } });
  const parts = Object.fromEntries(['[data-setup-dots]', '[data-setup-face]', '[data-setup-title]', '[data-setup-chips]',
    '[data-setup-go]', '[data-setup-status]', '[data-setup-next]', '[data-setup-close]'].map(k => [k, el()]));
  const dialog = { open: false, querySelector: k => parts[k], showModal() { this.open = true; }, close() { this.open = false; } };
  const win = { fetch, localStorage: { getItem: k => store[k], setItem: (k, v) => { store[k] = v; } }, addEventListener: (t, fn) => { listeners[t] = fn; } };
  const doc = { getElementById: id => (id === 'codiSetup' ? dialog : null), addEventListener() {} };
  const io = {
    copy: async text => { copies.push(text); return true; },
    connectionState: async () => state,
    openClaude: async (sentence, url) => calls.push(['claude', sentence, url]),
    openStore: async () => calls.push(['store']),
    onReady: () => calls.push(['ready'])
  };
  const setup = startPage.bindCodiSetup(win, doc, io);
  return { setup, parts, dialog, calls, copies, store, listeners, setState: s => { state = s; } };
}

test('given finished steps when finding the next step then return the first unfinished one', () => {
  // given
  const done = ['claude', 'connect'];
  // when
  const next = startPage.nextSetupStep(done);
  const all = startPage.nextSetupStep(startPage.SETUP_STEPS.map(s => s.key));
  // then
  assert.equal(next, 2);
  assert.equal(all, startPage.SETUP_STEPS.length);
});

test('given a new user when opening setup and getting Claude then coming back moves to connect', async () => {
  // given
  const { setup, parts, dialog, calls } = setupPage();
  // when
  setup.open();
  await parts['[data-setup-go]'].click();
  await setup.back();
  // then
  assert.ok(dialog.open);
  assert.deepEqual(calls, [['store']]);
  assert.equal(parts['[data-setup-title]'].textContent, '코디 연결');
  assert.match(parts['[data-setup-dots]'].innerHTML, /is-done/);
});

test('given the connect step when returning before the connector is active then stay and retry until active', async () => {
  // given
  const { setup, parts, calls, copies, setState } = setupPage('["claude"]');
  setup.open();
  // when
  await parts['[data-setup-go]'].click();
  await setup.back();
  const stayed = parts['[data-setup-title]'].textContent;
  await parts['[data-setup-go]'].click();
  setState('active');
  await setup.back();
  // then
  assert.equal(stayed, '코디 연결');
  assert.equal(copies[0], 'https://feel2real.co.kr/mcp');
  assert.deepEqual(calls[0], ['claude', '', 'https://claude.ai/settings/connectors']);
  assert.equal(parts['[data-setup-title]'].textContent, '학원 확인');
});

test('given the last step when Claude gets the sentence and the user returns then setup closes as ready', async () => {
  // given
  const { setup, parts, dialog, calls, copies, store } = setupPage('["claude","connect","academy","students"]');
  setup.open();
  // when
  await parts['[data-setup-go]'].click();
  await setup.back();
  // then
  assert.equal(copies[0], '통장 거래내역 장부에 넣어 줘');
  assert.deepEqual(calls, [['claude', '통장 거래내역 장부에 넣어 줘', undefined], ['ready']]);
  assert.equal(dialog.open, false);
  assert.ok(setup.ready());
  assert.equal(JSON.parse(store['codi-setup']).length, 5);
});

test('given broken saved progress when binding setup then start from the first step', () => {
  // given
  const { setup, parts } = setupPage('{not json');
  // when
  setup.open();
  // then
  assert.equal(parts['[data-setup-title]'].textContent, 'Claude 앱');
  assert.equal(setup.ready(), false);
});

test('given an already connected user when the server says active then Claude and connect steps are skipped', () => {
  // given
  const { setup, parts } = setupPage();
  // when
  setup.connected();
  setup.open();
  // then
  assert.equal(parts['[data-setup-title]'].textContent, '학원 확인');
});

const stepsFromServer = done => Object.fromEntries(
  startPage.SETUP_STEPS.map(({ key }) => [key, { done: done.includes(key) }]));

test('given server students done when opening setup then replace local steps including stale completions', async () => {
  const state = stepsFromServer(['claude', 'connect', 'academy', 'students']);
  const requests = [];
  const { setup, parts, store } = setupPage('["ledger"]', 'active', async url => {
    requests.push(url);
    return { ok: true, json: async () => state };
  });
  await setup.open();
  assert.ok(requests.every(url => url === '/api/codi/setup-status'));
  assert.deepEqual(JSON.parse(store['codi-setup']), ['claude', 'connect', 'academy', 'students']);
  assert.match(parts['[data-setup-dots]'].innerHTML, /class="is-done"><i>✓<.i><span>학생/);
  assert.equal(parts['[data-setup-title]'].textContent, '통장 장부');
});

test('given updated server flags when returning without a pending action then refresh completed dots', async () => {
  let state = stepsFromServer(['claude', 'connect', 'academy', 'students']);
  const { setup, parts, listeners } = setupPage('[]', 'active', async () => ({ ok: true, json: async () => state }));
  await setup.open();
  state = stepsFromServer(['claude', 'connect', 'academy']);
  await listeners.focus();
  assert.equal(parts['[data-setup-title]'].textContent, '학생 명단');
  await parts['[data-setup-go]'].click();
  await setup.back();
  assert.equal(parts['[data-setup-title]'].textContent, '학생 명단');
});

test('given an incomplete server response when opening then preserve stored progress', async () => {
  const { setup, parts, store } = setupPage('["claude"]', 'first', async () => ({ ok: true, json: async () => ({}) }));
  await setup.open();
  assert.equal(parts['[data-setup-title]'].textContent, '코디 연결');
  assert.deepEqual(JSON.parse(store['codi-setup']), ['claude']);
});

test('given only Claude and connect complete when starting then launch and keep the optional steps accessible', async () => {
  const flags = stepsFromServer(['claude', 'connect']);
  const { setup } = setupPage('[]', 'active', async () => ({ ok: true, json: async () => flags }));
  await setup.refresh();
  assert.equal(setup.ready(), true);
  const { nodes, launches } = page('android', [], '', { flags });
  await nodes.codiStart.click();
  assert.deepEqual(launches, [androidApp]);
  assert.equal(nodes.codiStart.textContent, '코디에게 직접 말하기');
  assert.equal(nodes.codiSetup.open, false);
  assert.equal(nodes.codiRemainingSetup.hidden, false);
  await nodes.codiRemainingSetup.click();
  assert.equal(nodes.codiSetup.open, true);
  assert.equal(nodes.codiSetup.querySelector('[data-setup-title]').textContent, '학원 확인');
});

test('given server connect false despite cached completion when starting then open the connection step', async () => {
  const flags = stepsFromServer(['claude', 'academy', 'students', 'ledger']);
  const { nodes, launches } = page('android', [], '', { flags, stored: '["claude","connect"]' });
  await nodes.codiStart.click();
  assert.deepEqual(launches, []);
  assert.equal(nodes.codiStart.textContent, '시작하기');
  assert.equal(nodes.codiSetup.open, true);
  assert.equal(nodes.codiSetup.querySelector('[data-setup-title]').textContent, '코디 연결');
});

test('given offline status and cached connection when starting then use local progress and native fallback', async () => {
  const { nodes, launches } = page('android', new Error('offline'), '', { stored: '["claude","connect"]' });
  await nodes.codiStart.click();
  assert.deepEqual(launches, [androidApp]);
  assert.equal(nodes.codiRemainingSetup.hidden, false);
});
