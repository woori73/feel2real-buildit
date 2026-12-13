const { test } = require('node:test');
const assert = require('node:assert/strict');
const h = require('../../main/resources/static/js/codi_home_assistants.js');

const item = (id, extra = {}) => ({ id, name: id, goodAt: id + ' 잘함', weakAt: id + ' 아쉬움', status: 'AVAILABLE', state: 'NONE',
  androidPackage: 'com.example.' + id, ...extra });

test('given 휴대폰 설치 여부와 비서방 활동 when 카드 상태를 정하면 then 설치 안 됨·설치됨·비서방에 있음·곧', () => {
  // given
  const installed = { 'com.example.a': true, 'com.example.b': false };
  // when / then
  assert.equal(h.homeState(item('a'), installed), 'installed');
  assert.equal(h.homeState(item('a', { state: 'ACTIVE' }), installed), 'joined');
  assert.equal(h.homeState(item('b'), installed), 'missing');
  assert.equal(h.homeState(item('b', { state: 'ACTIVE' }), installed), 'missing'); // 이 휴대폰에 없으면 먼저 받기
  assert.equal(h.homeState(item('c'), {}), 'missing'); // 웹: 설치 여부를 모름 → 스토어
  assert.equal(h.homeState(item('c', { state: 'ACTIVE' }), {}), 'joined');
  assert.equal(h.homeState(item('d', { status: 'COMING', androidPackage: null }), installed), 'coming');
});

test('given 카드 상태 when 단추를 정하면 then 받기·비서방에 들이기·사용 하나씩, 곧 나올 비서는 없음', () => {
  // given / when / then
  assert.deepEqual(h.homeButton('missing'), { action: 'install', label: '받기' });
  assert.deepEqual(h.homeButton('installed'), { action: 'invite', label: '비서방에 들이기' });
  assert.deepEqual(h.homeButton('joined'), { action: 'use', label: '사용' });
  assert.equal(h.homeButton('coming'), null);
});

test('given 비서방에 있는 비서 when 사용을 누르면 then 이 휴대폰에 설치됐으면 그 앱을, 모르면 비서방을 연다', () => {
  // given
  const a = item('a', { state: 'ACTIVE' });
  // when / then
  assert.equal(h.useAction(a, { 'com.example.a': true }), 'open');
  assert.equal(h.useAction(a, {}), 'room');
  assert.equal(h.useAction(item('w', { androidPackage: null }), { x: true }), 'room');
});

test('given 상태 when 이름 옆 표시를 정하면 then 날짜가 있으면 그날부터, 그 밖에는 짧은 말', () => {
  // given / when / then
  assert.equal(h.chip(item('s', { status: 'COMING', availableFrom: '2026-12-15' }), 'coming'), '12월 15일부터');
  assert.equal(h.chip(item('s', { status: 'COMING' }), 'coming'), '곧 나와요');
  assert.equal(h.chip(item('a'), 'joined'), '비서방에 있어요');
  assert.equal(h.chip(item('a'), 'installed'), '설치됨');
  assert.equal(h.chip(item('a'), 'missing'), '');
});

test('given 섞인 목록 when 카드 순서를 정하면 then 지금 부를 수 있는 비서 먼저, 빈 값은 뺀다', () => {
  // given
  const list = [item('soon', { status: 'COMING' }), null, item('a'), item('b')];
  // when
  const rows = h.homeRows(list);
  // then
  assert.deepEqual(rows.map(i => i.id), ['a', 'b', 'soon']);
  assert.deepEqual(h.homeRows(undefined), []);
});

test('given 대화 기록 when 첫 화면인지 보면 then 사용자의 말이 없을 때만(코디 인사만 있어도) 첫 화면', () => {
  // given
  const log = has => ({ querySelector: sel => (sel === '.codi-question' && has ? {} : null) });
  // when / then
  assert.equal(h.emptyConversation(log(false)), true);
  assert.equal(h.emptyConversation(log(true)), false);
  assert.equal(h.emptyConversation(null), true);
});
