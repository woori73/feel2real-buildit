const { test } = require("node:test");
const assert = require("node:assert");
const { lineAt, nextSpeed } = require("../../main/resources/static/js/weekly_qr.js");

test("칠판 줄은 목소리 시각이 되면 보인다", () => {
  // given
  const times = [0.3, 4, 9.5];
  // when & then
  assert.equal(lineAt(times, 0), -1);
  assert.equal(lineAt(times, 0.3), 0);
  assert.equal(lineAt(times, 8), 1);
  assert.equal(lineAt(times, 100), 2);
});

test("빠르기는 네 가지를 차례로 돈다", () => {
  // given
  let speed = 1;
  // when
  const seen = [1, 2, 3, 4].map(() => (speed = nextSpeed(speed)));
  // then
  assert.deepEqual(seen, [1.25, 1.5, 0.8, 1]);
});
