const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { SCREENS, target, cardKey, brainChoice, tappedOutside } = require('../../main/resources/static/js/codi_screens.js');
const resources = path.join(__dirname, '../../main/resources');

test('given 화면 키 when 고르면 then 앱 안 창은 단추 id, 다른 화면은 주소로 연다', () => {
  // given / when
  const room = target('room', false), inbox = target('inbox', false);
  // then
  assert.equal(room.open, 'codiRoomOpen');
  assert.equal(room.label, '비서방 열기');
  assert.equal(inbox.href, '/codi/inbox');
  assert.equal(inbox.label, '다른 AI가 보낸 자료 보기');
});

test('given 모르는 키나 이상한 값 when 고르면 then 아무것도 열지 않는다', () => {
  // given / when / then
  for (const key of ['hack', '', null, undefined, 'toString', '__proto__', 'https://example.com']) assert.equal(target(key, false), null);
});

test('given 개인 비서 when 학원 전용 화면을 고르면 then 열지 않고 공통 화면은 연다', () => {
  // given / when / then
  for (const key of ['vault', 'contacts', 'inbox', 'connect', 'setup', 'explore', 'meeting']) assert.equal(target(key, true), null);
  assert.equal(target('memories', true).href, '/codi/memories');
  assert.equal(target('voice', true).sheet, true);
});

test('given 서버 화면 목록 when 비교하면 then 클라이언트와 같은 키만 쓴다', () => {
  // given
  const java = fs.readFileSync(path.join(__dirname, '../../main/java/f2r/tutor_solution/private_tutor_solution_back/domain/unifiedassistant/CodiScreens.java'), 'utf8');
  // when
  const serverKeys = [...java.matchAll(/^\s+[A-Z_]+\("([A-Za-z]+)", "[^"]+", (?:true|false)\)/gm)].map(m => m[1]).sort();
  // then
  assert.deepEqual(serverKeys, Object.keys(SCREENS).sort());
  for (const screen of Object.values(SCREENS)) assert.doesNotMatch(screen.label, /\/|http/);
});

test('given 화면 카드 when 키를 읽으면 then SCREEN 카드의 첫 선택지만 쓴다', () => {
  // given / when / then
  assert.equal(cardKey({ type: 'SCREEN', choices: [{ id: 'meeting', label: '회의 기록 시작' }] }), 'meeting');
  assert.equal(cardKey({ type: 'NOTICE', choices: [{ id: 'meeting' }] }), null);
  assert.equal(cardKey({ type: 'SCREEN' }), null);
  assert.equal(cardKey(null), null);
});

test('given 저장된 답변 AI 값 when 고르면 then 아는 값만, 나머지는 자동', () => {
  // given / when / then
  assert.equal(brainChoice('claude'), 'claude');
  assert.equal(brainChoice('chatgpt'), 'chatgpt');
  assert.equal(brainChoice('gpt-x'), 'auto');
  assert.equal(brainChoice(undefined), 'auto');
});

test('given 코디 메뉴 when 열면 then 새 대화·지난 대화·비서방·설정 네 줄만 있고 기능 목록·링크가 없다', () => {
  // given
  const html = fs.readFileSync(path.join(resources, 'templates/codi_chat.html'), 'utf8');
  // when
  const nav = html.slice(html.indexOf('<nav id="codiMenu"'), html.indexOf('</nav>', html.indexOf('<nav id="codiMenu"')));
  const rows = [...nav.matchAll(/<span class="codi-row-label">([^<]+)<\/span>/g)].map(m => m[1]);
  // then
  assert.deepEqual(rows, ['새 대화', '지난 대화', '비서방', '설정']);
  assert.doesNotMatch(nav, /<a\s/);
  assert.doesNotMatch(html, /세팅 \$\{setupCount\}|고급 설정|autoBrainLabel/);
});

test('given 설정 시트 when 열면 then 비서·고급만 템플릿에 있고 답변 AI 자동은 짧게 「자동」', () => {
  // given
  const html = fs.readFileSync(path.join(resources, 'templates/codi_chat.html'), 'utf8');
  // when
  const sheet = html.slice(html.indexOf('<dialog id="codiSettings"'), html.indexOf('</dialog>', html.indexOf('<dialog id="codiSettings"')));
  // then
  assert.doesNotMatch(sheet, /href=|코디 금고|연락처|받은 자료|세팅|둘러보기/);
  assert.match(sheet, /보통은 건드리지 않아도 돼요/);
  assert.match(sheet, /<option value="auto">자동<\/option>/);
  assert.match(sheet, /data-brain="auto" aria-checked="true">자동</);
});

test('given 코디 시트 when 시트 위쪽 어두운 곳을 누르면 then 닫기 대상이고 시트 안은 아니다', () => {
  // given
  const rect = { left: 0, right: 400, top: 120, bottom: 900 };
  // when
  const above = tappedOutside(rect, 200, 60);
  const inside = tappedOutside(rect, 200, 500);
  // then
  assert.equal(above, true);
  assert.equal(inside, false);
});

test('given 다른 계정으로 로그인 when 승인하면 then 로그아웃 뒤 코디 주소로 간다', async () => {
  // given
  const { switchAccount } = require('../../main/resources/static/js/codi_screens.js');
  const calls = [];
  // when
  const done = await switchAccount(() => true, async () => calls.push('logout'), href => calls.push(href));
  // then
  assert.equal(done, true);
  assert.deepEqual(calls, ['logout', '/codi']);
});

test('given 다른 계정으로 로그인 when 취소하면 then 로그아웃하지 않는다', async () => {
  // given
  const { switchAccount } = require('../../main/resources/static/js/codi_screens.js');
  const calls = [];
  // when
  const done = await switchAccount(() => false, async () => calls.push('logout'), href => calls.push(href));
  // then
  assert.equal(done, false);
  assert.deepEqual(calls, []);
});

test('given 로그아웃 요청이 실패해도 when 승인하면 then 코디 주소로 가서 로그인 화면을 연다', async () => {
  // given
  const { switchAccount } = require('../../main/resources/static/js/codi_screens.js');
  const calls = [];
  // when
  await switchAccount(() => true, async () => { throw new Error('offline'); }, href => calls.push(href));
  // then
  assert.deepEqual(calls, ['/codi']);
});

test('given 코디 설정 when 열면 then 다른 계정으로 로그인 줄이 있다', () => {
  // given / when
  const html = fs.readFileSync(path.join(resources, 'templates/codi_chat.html'), 'utf8');
  // then
  assert.match(html, /id="codiSwitchAccount"[^>]*>.*다른 계정으로 로그인/);
});
