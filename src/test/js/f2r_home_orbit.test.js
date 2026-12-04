const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const orbit = require('../../main/resources/static/js/f2r_home_orbit.js');

const root = path.resolve(__dirname, '../../..');

test('Given 궤도 자리, When 맨 위로 돌리면, Then 가장 짧은 쪽으로 돌아 그 자리가 0도(맨 위)에 온다', () => {
  // given
  const cur = 0;
  // when
  const t1 = orbit.turnTo(1, cur);
  const t13 = orbit.turnTo(13, cur);
  // then
  assert.equal(orbit.slotAngle(1, t1) % 360, 0);
  assert.ok(Math.abs(t13 - cur) <= 180, '반 바퀴 넘게 돌지 않는다');
  assert.equal(((orbit.slotAngle(13, t13) % 360) + 360) % 360, 0);
});

test('Given 퀘스트 13편, When 원천기술 자료를 보면, Then 모두 역할·통로·다음 일이 있고 다음 일은 있는 퀘스트다', () => {
  // given / when
  const ns = Object.keys(orbit.QUESTS).map(Number);
  // then
  assert.deepEqual(ns, [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13]);
  ns.forEach(n => {
    const q = orbit.QUESTS[n];
    assert.ok(q.r.length > 0 && q.r.every(i => i >= 0 && i < orbit.ROLES.length), n + ' 역할');
    assert.ok(q.t && q.dd && q.i && q.o, n + ' 글');
    assert.ok(orbit.nextOf(n) && orbit.nextOf(n) !== n, n + ' 다음 일');
  });
  assert.equal(orbit.SLOTS, 14);
});

test('Given 원천기술 7편, When 범례를 보면, Then 0~6편이 순서대로 있고 「예시」·다른 회사 이름이 없다', () => {
  // given / when
  const ids = orbit.TECH.map(t => t.id);
  // then
  assert.deepEqual(ids, [0, 1, 2, 3, 4, 5, 6]);
  assert.doesNotMatch(JSON.stringify([orbit.QUESTS, orbit.TECH]), /예시|뮤즈|피클/);
});

test('Given 홈 템플릿, When 궤도 칸을 보면, Then 사용 설명서 안에 있고 쇼츠 카드 20편이 그대로 남아 있다(JS 없을 때 대비)', () => {
  // given
  const html = fs.readFileSync(path.join(root, 'src/main/resources/templates/public/landing_codi.html'), 'utf8');
  // when
  const how = html.slice(html.indexOf('id="how"'), html.indexOf('id="tech"'));
  // then
  assert.match(how, /data-codi-orbit/);
  for (let n = 1; n <= 13; n++) assert.match(html, new RegExp('id="short-' + n + '"'));
  for (let n = 0; n <= 6; n++) assert.match(html, new RegExp('id="tech-short-' + n + '"'));
  assert.match(html, /\/js\/f2r_home_orbit\.js/);
});
