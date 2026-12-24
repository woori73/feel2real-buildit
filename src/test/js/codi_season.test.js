const test = require('node:test');
const assert = require('node:assert/strict');
const { seasonOn, fall } = require('../../main/resources/static/js/codi_season.js');

test('given 해를 넘는 겨울 기간 when 날짜를 보면 then 12~2월에만 겨울이다', () => {
  // given / when / then
  assert.equal(seasonOn(new Date(2026, 11, 24)), 'winter');
  assert.equal(seasonOn(new Date(2027, 1, 28)), 'winter');
  assert.equal(seasonOn(new Date(2027, 2, 1)), null);
  assert.equal(seasonOn(new Date(2026, 10, 30)), null);
});

test('given 바닥에 닿은 눈송이 when 더 내리면 then 위에서 다시 시작하고 화면 밖으로 나가지 않는다', () => {
  // given
  const flake = { x: 0, y: 99, r: 1, speed: 30, sway: 4 };
  // when
  const next = fall(flake, .1, 200, 100);
  // then
  assert.equal(next.y, -4);
  assert.ok(next.x >= 0 && next.x < 200);
});
