const test = require('node:test');
const assert = require('node:assert/strict');
const G = require('../../main/resources/static/js/student_grade.js');

test('label — 1~12로 저장된 학년은 초6·중2·고1로 보인다', () => {
  // given / when / then
  assert.equal(G.label('', 6), '초6');
  assert.equal(G.label(null, 8), '중2');
  assert.equal(G.label('가명고', 10), '고1');
});

test('label — 학교 안 학년은 학교 이름으로 정하고, 학교를 모르면 N학년', () => {
  assert.equal(G.label('가명중', 2), '중2');
  assert.equal(G.label('가명고등학교', 1), '고1');
  assert.equal(G.label('가명초', 3), '초3');
  assert.equal(G.label('', 2), '2학년');
});

test('label — 비었거나 0이면 아무것도 보이지 않는다', () => {
  for (const empty of [null, undefined, 0, '']) assert.equal(G.label('가명중', empty), '');
});

test('value — 고치는 칸에는 1~12로 맞춘 값이 골라진다', () => {
  assert.equal(G.value('가명중', 2), 8);
  assert.equal(G.value('가명고', 3), 12);
  assert.equal(G.value('가명중', 8), 8);
  assert.equal(G.value('', 2), 2);
  assert.equal(G.value('가명중', 0), 0);
  assert.deepEqual(G.OPTIONS[7], [8, '중2']);
});
