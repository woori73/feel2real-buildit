const { test } = require('node:test');
const assert = require('node:assert/strict');
const m = require('../../main/resources/static/js/codi_menu_assistants.js');

const item = (id, extra = {}) => ({ id, name: id, goodAt: id + ' 잘함', status: 'AVAILABLE', state: 'NONE',
  androidPackage: 'com.example.' + id, ...extra });

test('given 서버 활동·휴대폰 설치 여부 when 줄 상태를 정하면 then 활동 중이 가장 강하고 모르면 unknown', () => {
  // given
  const installed = { 'com.example.a': true, 'com.example.b': false };
  // when / then
  assert.equal(m.rowState(item('a', { state: 'ACTIVE' }), installed), 'active');
  assert.equal(m.rowState(item('a'), installed), 'installed');
  assert.equal(m.rowState(item('b'), installed), 'none');
  assert.equal(m.rowState(item('c'), installed), 'unknown');
  assert.equal(m.rowState(item('a'), {}), 'unknown');
  assert.equal(m.rowState(item('d', { status: 'COMING', androidPackage: null }), installed), 'coming');
});

test('given 줄 상태 when 표시와 누름을 정하면 then 활동 중·사용·곧만 표시하고 한 번에 다음 일로', () => {
  // given / when / then
  assert.equal(m.mark('active'), '활동 중');
  assert.equal(m.mark('installed'), '사용');
  assert.equal(m.mark('coming'), '곧');
  assert.equal(m.mark('none'), '');
  assert.equal(m.mark('unknown'), '');
  assert.equal(m.tapAction('active'), 'room');
  assert.equal(m.tapAction('installed'), 'invite');
  assert.equal(m.tapAction('none'), 'install');
  assert.equal(m.tapAction('unknown'), 'gather');
  assert.equal(m.tapAction('coming'), null);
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
