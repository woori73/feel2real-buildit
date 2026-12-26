const { test } = require("node:test");
const assert = require("node:assert");
const { lineAt, stepSpeed } = require("../../main/resources/static/js/weekly_qr.js");

test("줄은 목소리 시각이 되면 나온다", () => {
  // given
  const times = [0.3, 4, 9.5];
  // when & then
  assert.equal(lineAt(times, 0), -1);
  assert.equal(lineAt(times, 0.3), 0);
  assert.equal(lineAt(times, 8), 1);
  assert.equal(lineAt(times, 100), 2);
});

test("빠르기는 0.1배씩 바뀌고 0.7배와 1.5배에서 멈춘다", () => {
  // given
  const press = (from, by, times) => Array.from({ length: times }).reduce((speed) => stepSpeed(speed, by), from);
  // when & then
  assert.equal(press(1, 1, 3), 1.3);
  assert.equal(press(1, -1, 2), 0.8);
  assert.equal(press(1, 1, 9), 1.5);
  assert.equal(press(1, -1, 9), 0.7);
});
