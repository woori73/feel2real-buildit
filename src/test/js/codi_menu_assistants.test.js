const { test } = require('node:test');
const assert = require('node:assert/strict');
const m = require('../../main/resources/static/js/codi_menu_assistants.js');

const item = (id, extra = {}) => ({ id, name: id, goodAt: id + ' 잘함', status: 'AVAILABLE', state: 'NONE',
  androidPackage: 'com.example.' + id, ...extra });

test('given 서버 활동·휴대폰 설치 여부 when 줄 상태를 정하면 then 휴대폰이 아는 설치가 먼저이고, 모를 때만 활동 중', () => {
  // given
  const installed = { 'com.example.a': true, 'com.example.b': false };
  // when / then
  assert.equal(m.rowState(item('a', { state: 'ACTIVE' }), installed), 'installed'); // 2026-12-12 원장: 퍼플렉시티(설치·활동 중) → 사용
  assert.equal(m.rowState(item('a'), installed), 'installed');
  assert.equal(m.rowState(item('b'), installed), 'none');
  assert.equal(m.rowState(item('b', { state: 'ACTIVE' }), installed), 'none');
  assert.equal(m.rowState(item('c', { state: 'ACTIVE' }), installed), 'active'); // 웹·아이폰: 설치 여부를 모름
  assert.equal(m.rowState(item('c'), installed), 'unknown');
  assert.equal(m.rowState(item('a'), {}), 'unknown');
  assert.equal(m.rowState(item('d', { status: 'COMING', androidPackage: null }), installed), 'coming');
});

test('given 줄 상태 when 표시와 누름을 정하면 then 사용은 그 앱 열기, 설치 안 됨은 설치, 활동 중(웹)은 비서방', () => {
  // given / when / then
  assert.equal(m.mark('active'), '활동 중');
  assert.equal(m.mark('installed'), '사용');
  assert.equal(m.mark('coming'), '곧');
  assert.equal(m.mark('none'), '');
  assert.equal(m.mark('unknown'), '');
  assert.equal(m.tapAction('active'), 'room');
  assert.equal(m.tapAction('installed'), 'open');
  assert.equal(m.tapAction('none'), 'install');
  assert.equal(m.tapAction('unknown'), 'gather');
  assert.equal(m.tapAction('coming'), null);
});

test('given 설치·활동 상태 when 줄 오른쪽 작은 단추를 정하면 then 활동 중은 비서방, 설치만 됐으면 초대, 그 밖에는 없음', () => {
  // given
  const active = item('p', { state: 'ACTIVE' }), idle = item('g');
  // when / then
  assert.deepEqual(m.secondary(active, 'installed'), { action: 'room', label: '비서방' });
  assert.deepEqual(m.secondary(active, 'none'), { action: 'room', label: '비서방' });
  assert.deepEqual(m.secondary(idle, 'installed'), { action: 'invite', label: '초대' });
  assert.equal(m.secondary(idle, 'none'), null);
  assert.equal(m.secondary(active, 'active'), null); // 줄 자체가 비서방
  assert.equal(m.secondary(idle, 'unknown'), null);
  assert.equal(m.secondary(idle, 'coming'), null);
});

test('given 여덟 비서 when 보일 줄을 고르면 then 부를 수 있는 비서 먼저 여섯 줄과 더 보기', () => {
  // given
  const items = [item('c1', { status: 'COMING' }), ...['a', 'b', 'c', 'd', 'e', 'f'].map(id => item(id)), item('c2', { status: 'COMING' })];
  // when
  const { rows, more } = m.visibleRows(items);
  // then
  assert.equal(rows.length, m.MAX_ROWS);
  assert.ok(rows.every(r => r.status === 'AVAILABLE'));
  assert.equal(more, true);
  assert.deepEqual(m.visibleRows(items.slice(0, 3)), { rows: [items[1], items[2], items[0]], more: false });
  assert.deepEqual(m.visibleRows(null), { rows: [], more: false });
});

test('given 설치를 기다리던 비서 when 돌아와서 다시 보면 then 막 설치된 것만 초대 대상', () => {
  // given
  const waiting = new Set(['a', 'b']);
  const items = [item('a'), item('b'), item('c')];
  // when
  const ready = m.newlyInstalled(waiting, items, { 'com.example.a': true, 'com.example.b': false, 'com.example.c': true });
  // then
  assert.deepEqual(ready.map(i => i.id), ['a']);
  assert.deepEqual(m.newlyInstalled(waiting, items, {}), []);
});

test('given 읽기만 하는 비서 when 작은 글을 만들면 then 방에서 하는 일을 한 줄 덧붙인다', () => {
  // given / when / then
  assert.equal(m.subline(item('p', { join: 'READ', goodAt: '최신 정보' })), '최신 정보 · 읽고 답하면 코디가 옮겨요');
  assert.equal(m.subline(item('c', { join: 'MCP', goodAt: '문서 정리' })), '문서 정리');
  assert.equal(m.subline(null), '');
});

test('given 초대한 비서 when 돌아와서 이어 갈 일을 정하면 then 읽기만은 답 가져오기, 안 들어왔으면 다시 보내기', () => {
  // given / when / then
  assert.equal(m.followUp(item('p', { join: 'READ', state: 'ACTIVE' })), 'relay');
  assert.equal(m.followUp(item('g', { join: 'LINK', state: 'NONE' })), 'retry');
  assert.equal(m.followUp(item('c', { join: 'MCP', state: 'ACTIVE' })), 'done');
  assert.equal(m.followUp(null), 'done');
  assert.match(m.retryText({ name: '퍼플렉시티' }), /퍼플렉시티 첫 화면 때문에.*\[다시 보내기\].*붙여넣기 하면 돼요/);
});

test('given 웹에서 도우미가 설치를 마쳤다고 서버가 알림 when 이어 갈 비서를 고르면 then 기다리던 비서만 초대로 이어 간다', () => {
  // given: 웹은 설치 여부를 모른다(installed 빈 값)
  const waiting = new Set(['a', 'b']);
  const items = [item('a', { progress: { stage: 'INSTALLED', text: 'a 설치를 마쳤어요.' } }),
    item('b', { progress: { stage: 'INSTALLING', text: '설치 중' } }), item('c', { progress: { stage: 'INSTALLED', text: 'c' } })];
  // when
  const ready = m.newlyInstalled(waiting, items, {});
  // then
  assert.deepEqual(ready.map(i => i.id), ['a']);
});

test('given 서버 진행 단계 when 도우미가 아직 일하는지 보면 then 설치·초대 중일 때만 계속 지켜본다', () => {
  // given / when / then
  assert.equal(m.working(item('a', { progress: { stage: 'INSTALLING' } })), true);
  assert.equal(m.working(item('a', { progress: { stage: 'INVITING' } })), true);
  assert.equal(m.working(item('a', { progress: { stage: 'INSTALLED' } })), false);
  assert.equal(m.working(item('a', { progress: { stage: 'STOPPED' } })), false);
  assert.equal(m.working(item('a')), false);
  assert.equal(m.working(null), false);
});

test('given 코디가 대신 묻는 비서 when 줄을 그리면 then 초대 단추 없이 대신 묻는다는 한 줄', () => {
  // given
  const item = { id: 'adot-all', join: 'RELAY', goodAt: '생활 정보', status: 'AVAILABLE' };

  // when
  const button = m.secondary(item, 'installed');
  const line = m.subline(item);

  // then
  assert.equal(button, null);
  assert.equal(line, '생활 정보 · 코디가 대신 묻고 답을 옮겨요');
});
