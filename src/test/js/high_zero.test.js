const assert = require('node:assert/strict');
const test = require('node:test');
const { startResult } = require('../../main/resources/static/js/high_zero.js');

test('given 다시 볼 번호 when 시작 확인 결과를 내면 then 지금 볼 수 있는 회를 차례로 준다', () => {
  // given
  const marks = { 7: 'again', 1: 'ok', 3: 'again', 12: 'again' };
  // when
  const result = startResult(marks);
  // then
  assert.deepEqual(result, { text: '먼저 볼 회', lessons: [3, 7] });
});

test('given 2단계 번호만 다시 볼 때 when 결과를 내면 then 만드는 중이라고 알린다', () => {
  assert.deepEqual(startResult({ 12: 'again', 11: 'again' }), { text: '11, 12회는 2단계에서 배웁니다. 2단계는 만드는 중입니다.', lessons: [] });
});

test('given 맞은 번호만 있을 때 when 결과를 내면 then 열 문항을 다 맞은 때와 푸는 중을 나눈다', () => {
  // given
  const all = Object.fromEntries(Array.from({ length: 10 }, (_, i) => [i + 1, 'ok']));
  // when & then
  assert.match(startResult(all).text, /1단계는 이미 됩니다/);
  assert.match(startResult({ 1: 'ok', 2: 'ok' }).text, /2문항을 확인했습니다/);
});
