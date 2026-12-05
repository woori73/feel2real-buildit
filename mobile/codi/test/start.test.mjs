import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { runInNewContext } from 'node:vm';
import { test } from 'node:test';
import guidePage from '../../../src/main/resources/static/js/codi_guide.js';
import workAgent from '../../../src/main/resources/static/js/codi_work_agent.js';
import buildWeb from '../scripts/build-web.cjs';

const read = file => readFileSync(new URL(file, import.meta.url), 'utf8');
const template = name => read('../../../src/main/resources/templates/' + name + '.html');
const work = template('codi_chat');
const waiting = template('codi_preparing');
const launch = read('../www/launch.js');
const entry = buildWeb.resolveOrigin() + '/codi';
const address = 'https://feel2real.co.kr/mcp';
const external = /claude\.ai|claude:\/\/|com\.anthropic\.claude|intent:\/\/|apps\.apple\.com|play\.google\.com/i;

// Execute the installed shell's real bootstrap. Only the server can choose an academy or a view.
function visit(device = {}, retry = false) {
  const visits = [];
  let click;
  const button = { addEventListener(event, handler) { assert.equal(event, 'click'); click = handler; } };
  runInNewContext(launch, {
    codiEntry: entry, document: { getElementById: () => retry ? button : null },
    window: { ...device, location: { replace: url => visits.push(url) } }
  });
  return { visits, click };
}

for (const platform of ['android', 'ios']) {
  for (const installed of ['installed', 'absent', 'launcher error']) {
    test(`given ${platform} and external app ${installed} when opening Codi then only the F2R entry is visited`, () => {
      // given
      const calls = [];
      const device = { Capacitor: { getPlatform: () => platform, Plugins: { AppLauncher: { openUrl(url) {
        calls.push(url);
        if (installed === 'launcher error') throw Error();
        return { completed: installed === 'installed' };
      } } } } };
      // when / then
      assert.deepEqual(visit(device).visits, [entry]);
      assert.deepEqual(calls, []);
    });
  }
}

test('given an active connection when opening twice then both entries go to the server for authorization', () => {
  const device = { localStorage: { getItem: () => 'active' } };
  assert.deepEqual([...visit(device).visits, ...visit(device).visits], [entry, entry]);
});

for (const platform of ['android', 'ios', 'web']) {
  test(`given ${platform} first visit when starting then there is no connector setup step`, () => {
    assert.deepEqual(visit({ Capacitor: { getPlatform: () => platform } }).visits, [entry]);
    assert.doesNotMatch(waiting, /data-copy-connector|codiSetup/);
  });
}

test('given expired or revoked connections when entering then no reconnection handoff runs', () => {
  const device = { fetch() { assert.fail('shell must not query connection history'); } };
  assert.deepEqual(visit(device).visits, [entry]);
  assert.doesNotMatch(work, /mcp\/connections/);
});

test('given an unavailable status service when starting then the work entry remains reachable', () => {
  assert.deepEqual(visit({ fetch: () => Promise.reject(Error()) }).visits, [entry]);
});

test('given an expired grant when opening a work message then the browser sends no connection timestamp', () => {
  assert.deepEqual(workAgent.payload('request', null, '출석 확인'), { requestId: 'request', message: '출석 확인' });
});

test('given missing native handlers when retrying offline then reopen the same F2R entry', () => {
  const { visits, click } = visit({ Capacitor: { Plugins: {} } }, true);
  assert.deepEqual(visits, []);
  click();
  assert.deepEqual(visits, [entry]);
});

test('given a WebView without a native bridge when opening then stay on F2R', () => {
  assert.deepEqual(visit({ navigator: { userAgent: 'Android; wv)' } }).visits, [entry]);
});

test('given an unconnected WebView when retrying then no app store can open', () => {
  const { visits, click } = visit({ navigator: { userAgent: 'Android; wv)' } }, true);
  click();
  assert.deepEqual(visits, [entry]);
  assert.doesNotMatch(read('../www/offline.html'), external);
});

test('given native and browser entrypoints when rendering then neither shell document links to a third party', () => {
  for (const file of ['../www/index.html', '../www/offline.html']) {
    assert.doesNotMatch(read(file), /href="(?:https?:|intent:|claude:)/);
  }
});

test('given an allowed academy when starting work then render the local composer without a paste dialog', () => {
  assert.match(work, /id="codiWorkForm"/);
  assert.doesNotMatch(work, /codiHandoff|data-handoff|data-copy-connector/);
});

test('given a connected web browser when submitting a task then use the work request body and no external URL', () => {
  const sentence = '오늘 출석 확인해 줘';
  const request = workAgent.requestBody(workAgent.payload('request', null, sentence));
  assert.equal(JSON.parse(request.body).message, sentence);
  assert.doesNotMatch(work, external);
});

test('given an unavailable academy when entering then only login and inquiry are offered', () => {
  const links = [...waiting.matchAll(/<a href="([^"]+)">([^<]+)<\/a>/g)].map(m => [m[1], m[2]]);
  assert.deepEqual(links, [['/?login=required&amp;returnUrl=%2Fcodi', '로그인'], ['/#contact', '문의']]);
});

test('given a work task when entering then the work form is available without a promo video', () => {
  assert.match(work, /id="codiWorkArea"/);
  assert.doesNotMatch(work, /data-video|codiPlayer/);
});

test('given a pending academy when reading its title then show the academy preparation message', () => {
  assert.match(waiting, /<h1>이 학원의 코디는 준비 중입니다<\/h1>/);
});

test('given a work academy when viewing the main controls then use message and photo input', () => {
  assert.match(work, /id="codiWorkCommand"/);
  assert.match(work, /id="codiPhotoInput"/);
});

test('given no academy assignment when displaying the page then no task shortcuts are exposed', () => {
  assert.doesNotMatch(waiting, /<form|<textarea|data-say|codiOrbit/);
});

test('given an academy work screen when starting a task then the default view is work mode', () => {
  assert.match(work, /id="codiChat" class="work-mode"/);
});

test('given old device setup progress when opening then local storage cannot select the initial step', () => {
  assert.deepEqual(visit({ localStorage: { getItem() { assert.fail('unexpected setup read'); } } }).visits, [entry]);
});

test('given a new owner when choosing login then return to the F2R work entry', () => {
  const href = waiting.match(/href="([^"]+)">로그인/)[1].replace('&amp;', '&');
  assert.equal(new URL(href, entry).searchParams.get('returnUrl'), '/codi');
});

test('given a missing connection when returning then the pending page contains no connector action', () => {
  assert.doesNotMatch(waiting, /mcp\/connections|clipboard|Claude|<script/i);
});

test('given an offline owner when retrying twice then only the same work entry is requested', () => {
  const { visits, click } = visit({}, true);
  click();
  click();
  assert.deepEqual(visits, [entry, entry]);
});

test('given broken saved setup data when entering then the shell still opens the server route', () => {
  assert.deepEqual(visit({ localStorage: { getItem: () => '{broken' } }).visits, [entry]);
});

test('given a connected user when access is revoked then the work client explains the academy restriction', () => {
  assert.match(workAgent.failure(403, 'CODI_APP_NOT_READY'), /학원.*준비 중/);
});

test('given connection guide when name and address copy pressed then each value is copied with its own message', async () => {
  // given
  const copies = [];
  const status = { textContent: '' };
  const buttons = {};
  const button = () => ({ addEventListener(_, fn) { this.click = fn; } });
  buttons.url = button(); buttons.name = button();
  const win = { clearTimeout() {}, setTimeout() {}, navigator: { clipboard: { async writeText(t) { copies.push(t); } } } };
  const elements = { '[data-copy-value="url"]': { textContent: address }, '[data-copy-value="name"]': { textContent: ' F2R 코디 ' },
    '[data-copy-status]': status, '[data-copy-connector]': buttons.url, '[data-copy-name]': buttons.name };
  guidePage.bindConnectorCopy(win, { querySelector: s => elements[s] });
  // when
  await buttons.name.click();
  const afterName = status.textContent;
  await buttons.url.click();
  // then
  assert.deepEqual(copies, ['F2R 코디', address]);
  assert.equal(afterName, '이름을 복사했습니다');
  assert.equal(status.textContent, '주소를 복사했습니다');
});
