const test = require('node:test');
const assert = require('node:assert/strict');
const load = () => import('../../main/resources/static/js/home_town/moves.js');

test('Given 코디를 누를 때 나오는 몸짓, When 시작·가운데·끝을 보면, Then 서 있다가 움직이고 끝나면 원래 자세로 돌아간다', async () => {
  // given
  const { TAPS, pose } = await load();
  assert.deepEqual(TAPS, ['cheer', 'spin', 'surprise', 'fight']);
  for (const name of TAPS) {
    // when
    const start = pose(name, 0), mid = pose(name, 0.6);
    // then
    assert.deepEqual([start.y, start.arms[0], start.turn].map(Math.abs), [0, 0, 0], name);
    assert.ok(mid.y + mid.turn + mid.arms[1] + mid.brow[0] > 0.3, name);
    assert.ok(mid.y >= 0, name);
    assert.equal(pose(name, 9), null, name);
  }
  assert.equal(pose('nope', 0), null);
});

test('Given 걷는 코디, When 발을 보면, Then 두 발이 번갈아 나가고 땅 아래로 내려가지 않는다', async () => {
  // given
  const { step } = await load();
  // when / then
  for (let p = 0; p < 7; p += 0.3) {
    const s = step(p);
    assert.ok(Math.abs(s.foot[0].z + s.foot[1].z) < 1e-9);
    assert.ok(s.foot[0].y >= 0 && s.foot[1].y >= 0 && s.foot[0].y * s.foot[1].y === 0);
  }
});

test('Given 갈 곳, When 조금씩 걸으면, Then 그쪽을 보며 가서 정확히 멈춘다', async () => {
  // given
  const { walk } = await load();
  let at = { x: 0, z: 0 }, n = 0;
  // when
  do { at = walk(at.x, at.z, 1, 0, 0.1, 2); n++; if (at.moving) assert.ok(Math.abs(at.face - Math.PI / 2) < 1e-9); } while (at.moving && n < 50);
  // then
  assert.deepEqual([at.x, at.z, at.moving, n], [1, 0, false, 5]);
});
