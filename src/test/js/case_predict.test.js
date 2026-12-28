const assert = require('node:assert/strict');
const test = require('node:test');
const { predict, band, similar, check } = require('../../main/resources/static/js/case_predict.js');

// 학생 앱처럼 x가 클수록 결과가 오르는 자료(지난 점수 → 다음 점수)
const scores = [40, 50, 60, 70, 80, 90].map((x) => ({ x, y: x + 3, w: 1 }));
const HOW = { near: 6, step: 5, from: 40 };

test('given 오르는 자료 when 예측하면 then 가까운 사례를 따르고 x가 커질 때 내려가지 않는다', () => {
  // given
  let before = 0;
  // when / then
  for (let x = 40; x <= 90; x += 1) { const y = predict(scores, x, HOW); assert.ok(y >= before - 1e-9); before = y; }
  assert.ok(Math.abs(predict(scores, 70, HOW) - 73) < 1);
});

test('given 튀는 사례가 섞인 내리는 자료 when 예측하면 then x가 커질 때 오르지 않는다', () => {
  // given
  const cases = [{ x: 0, y: 80 }, { x: 10, y: 60 }, { x: 20, y: 75 }, { x: 30, y: 40 }];
  let before = 100;
  // when / then
  for (let x = 0; x <= 30; x += 5) { const y = predict(cases, x, { near: 3, step: 5, falling: true }); assert.ok(y <= before + 1e-9); before = y; }
});

test('given 예측값 when 폭을 잡으면 then 한계를 넘지 않는다', () => {
  // given / when / then
  assert.deepEqual(band(67, { min: 30, max: 90 }), [60, 70]);
  assert.deepEqual(band(5, { min: 30, max: 90 }), [30, 40]);
  assert.deepEqual(band(99, { min: 30, max: 90 }), [80, 90]);
});

test('given 사례 when 비슷한 것과 정확도를 물으면 then 가까운 순서와 맞힌 수를 준다', () => {
  // given / when / then
  assert.deepEqual(similar(scores, 72, 2).map((c) => c.x), [70, 80]);
  assert.deepEqual(check(scores, HOW, { min: 0, max: 100, width: 20 }).count, 6);
});
