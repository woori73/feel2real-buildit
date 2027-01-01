const test = require('node:test'), assert = require('node:assert/strict');
const X = require('../../main/resources/static/js/student_sheets.js');

test('QR에서 온 쪽만 받고 확인 시험이나 이상한 주소는 받지 않는다', () => {
  // given·when·then
  assert.equal(X.fromLink('?sheet=1-1-ma1'), '1-1-ma1');
  for (const bad of ['', '?sheet=check-ma-1', '?sheet=../home', '?sheet=1', '?attempt=3']) assert.equal(X.fromLink(bad), '');
});
test('번호를 누르면 맞음, 틀림, 못 풂을 돌고 맞은 것은 보내지 않는다', () => {
  // given
  const r = { 1: 'O', 2: 'O', 3: 'O' };
  // when
  r[2] = X.next(r[2]); r[3] = X.next(X.next(r[3]));
  // then
  assert.deepEqual(X.form(r), { wrong: ['2'], blank: ['3'] });
  assert.equal(X.next('BLANK'), 'O');
});
test('예상 등급은 폭으로, 폭이 없으면 하나로 적는다', () => {
  assert.equal(X.gradeText({ grade: 2, low: 1, high: 3 }), '예상 2등급 (1~3)');
  assert.equal(X.gradeText({ grade: 1, low: 1, high: 1 }), '예상 1등급');
});
test('기록이 세 문항보다 적으면 익힘 대신 부족하다고 말하고 먼저 할 유형을 짚는다', () => {
  assert.equal(X.skillText({ seen: 2, wrong: 1, level: null, first: null }), '2문항 가운데 1문항 틀렸어. 아직 기록이 부족해.');
  assert.match(X.skillText({ seen: 4, wrong: 3, level: '낮음', first: '항등식' }), /익힘 낮음\. 먼저 「항등식」부터/);
});
test('풀던 시험은 시간이 남았을 때만 이어 푼다', () => {
  // given
  const text = JSON.stringify({ end: 1000, answers: { 1: 3 }, at: 2 });
  // when·then
  assert.deepEqual(X.resumed(text, 500), { end: 1000, answers: { 1: 3 }, at: 2 });
  for (const [t, now] of [[text, 1000], [null, 0], ['{', 0], ['{"end":9}', 0]]) assert.equal(X.resumed(t, now), null);
  assert.equal(X.clock(61.2), '1:02');
  assert.equal(X.clock(-3), '0:00');
});
