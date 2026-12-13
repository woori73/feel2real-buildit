const { test } = require('node:test');
const assert = require('node:assert/strict');
const g = require('../../main/resources/static/js/codi_assistant_gather.js');

const entry = { id: 'demo', name: '데모', status: 'AVAILABLE', androidPackage: 'com.example.demo',
  playUrl: 'https://play.google.com/store/apps/details?id=com.example.demo', iosUrl: 'https://apps.apple.com/app/id123456' };

test('given 기기 종류 when 스토어 주소를 고르면 then 그 기기 스토어 먼저', () => {
  // given / when / then
  assert.equal(g.platformOf('Mozilla/5.0 (Linux; Android 14)'), 'android');
  assert.equal(g.platformOf('Mozilla/5.0 (iPhone; CPU iPhone OS 18_0)'), 'ios');
  assert.equal(g.storeUrl(entry, 'ios'), entry.iosUrl);
  assert.equal(g.storeUrl(entry, 'android'), entry.playUrl);
  assert.equal(g.storeUrl({ iosUrl: entry.iosUrl }, 'android'), entry.iosUrl);
  assert.equal(g.storeUrl({}, 'other'), '');
});

test('given 기기가 알려 준 설치 여부 when 상태와 단추를 정하면 then 설치·초대·로그인 순서', () => {
  // given / when / then
  assert.equal(g.installState(entry, { 'com.example.demo': true }), 'installed');
  assert.equal(g.installState(entry, { 'com.example.demo': false }), 'missing');
  assert.equal(g.installState(entry, {}), 'unknown');
  assert.deepEqual(g.actionsFor(entry, 'installed'), ['invite', 'login']);
  assert.deepEqual(g.actionsFor(entry, 'missing'), ['install']);
  assert.deepEqual(g.actionsFor(entry, 'unknown'), ['install', 'invite']);
  assert.deepEqual(g.actionsFor({ status: 'COMING' }, 'unknown'), []);
  assert.equal(g.badge({ status: 'COMING', availableFrom: '2026-12-15' }, 'unknown'), '곧 나와요 · 12월 15일');
});

test('given 초대 응답 when 공유 값을 만들면 then 지시문 한 줄과 받을 앱만 담긴다', () => {
  // given
  const invite = { shareText: 'https://x/r/abc 이 링크는\n내 비서방이야.', androidPackage: 'com.example.demo',
    url: 'https://x/r/abc', room: { roomId: 3, title: '내 비서방' }, expiresAt: 't' };
  // when
  const payload = g.sharePayload(invite);
  // then
  assert.deepEqual(Object.keys(payload).sort(), ['pkg', 'text']);
  assert.equal(payload.text, 'https://x/r/abc 이 링크는 내 비서방이야.');
  assert.doesNotMatch(payload.text, /비밀번호|password/i);
});

test('given 초대 결과 when 안내를 만들면 then 보내기만 누르라고 한다', () => {
  // given / when / then
  assert.match(g.invitedMessage({ room: { title: '내 비서방' }, join: 'LINK' }, 'SHARE'), /보내기만/);
  assert.match(g.invitedMessage({ join: 'MCP' }, 'COPIED'), /F2R 연결/);
});

test('given 도우미·읽기만 초대 when 안내를 만들면 then 도우미가 보내기까지 하고 읽기만 비서는 답을 옮긴다고 말한다', () => {
  // given / when
  const helper = g.invitedMessage({ room: { title: '내 비서방' }, join: 'LINK', helper: true }, 'SHARE');
  const read = g.invitedMessage({ join: 'READ' }, 'SHARE');
  // then
  assert.match(helper, /코디가 그 앱에 지시문을 넣고 보내기까지/);
  assert.match(read, /첫 화면이 먼저 나오면 닫고 입력칸에 붙여넣기/);
  assert.match(read, /읽고 답만 해요/);
});
