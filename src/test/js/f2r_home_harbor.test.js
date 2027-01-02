const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const { SPOTS, MOVED, movedTo, facing, walkTime } = require('../../main/resources/static/js/f2r_home_harbor.js');
const html = fs.readFileSync('src/main/resources/templates/public/landing_codi.html', 'utf8');
const room = fs.readFileSync('src/main/resources/templates/public/study/room.html', 'utf8');

test('Given 별빛포구 건물, When 코디가 설 자리를 보면, Then 건물마다 그림 안의 자리가 하나씩 있다', () => {
  // given
  const places = [...html.matchAll(/class="fb-pin" data-place="(\w+)"/g)].map((m) => m[1]);
  // when
  const spots = Object.keys(SPOTS);
  // then
  assert.deepEqual(places.sort(), spots.sort());
  for (const [x, y] of Object.values(SPOTS)) assert.ok(x > 0 && x < 1 && y > 0 && y < 1);
});

test('Given 예전 홈 주소, When 들어오면, Then 옮겨 간 쪽으로 가고 남아 있는 칸은 그대로 둔다', () => {
  // given
  const old = ['#high', '#weekly', '#grade1', '#lecture', '#middle-ibt', '#high-sat-ap'];
  // when
  const to = old.map(movedTo);
  // then
  assert.deepEqual(to, ['/study/high/ebs', '/study/w/1-1', '/study/high/grade1', '/study/middle/math', '/study/middle/toefl', '/study/high/sat-ap']);
  for (const keep of ['', '#start', '#price', '#parent', '#coordinator', '#short-5', '#harbor', '#toString']) assert.equal(movedTo(keep), null, keep);
  for (const [id, path] of Object.entries(MOVED)) {
    assert.ok(!html.includes(`id="${id}"`), `${id}는 홈에 없다`);
    const part = path.startsWith('/') && path.split('#')[1];
    if (part) assert.ok(room.includes(`id="${part}"`), path);
  }
});

test('Given 걷는 쪽, When 걸음 그림을 고르면, Then 앞·오른쪽·뒤·왼쪽이 맞고 줄은 여덟 안에 있다', () => {
  assert.deepEqual([facing(0, 1), facing(1, 0), facing(0, -1), facing(-1, 0)], [0, 2, 4, 6]);
  for (let a = 0; a < 7; a += 0.1) { const r = facing(Math.sin(a), Math.cos(a)); assert.ok(r >= 0 && r < 8); }
});

test('Given 먼 건물, When 걷는 시간을 재면, Then 멀수록 길지만 1.1초를 넘지 않는다', () => {
  assert.equal(walkTime(0, 0), 0);
  assert.ok(walkTime(.1, 0) < walkTime(.3, 0));
  assert.equal(walkTime(1, 1), 1100);
});
