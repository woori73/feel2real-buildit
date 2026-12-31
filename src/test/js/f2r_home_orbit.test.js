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
  const t1 = orbit.turnTo(1, cur, 16);
  const t15 = orbit.turnTo(15, cur, 16);
  // then
  assert.equal(orbit.slotAngle(1, t1, 16) % 360, 0);
  assert.ok(Math.abs(t15 - cur) <= 180, '반 바퀴 넘게 돌지 않는다');
  assert.equal(((orbit.slotAngle(15, t15, 16) % 360) + 360) % 360, 0);
});

test('Given 퀘스트 16편, When 원천기술 자료를 보면, Then 모두 역할·통로·다음 일이 있고 다음 일은 화면에 있는 퀘스트다', () => {
  // given / when
  const ns = Object.keys(orbit.QUESTS).map(Number);
  // then
  assert.deepEqual(ns, [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16]);
  ns.forEach(n => {
    const q = orbit.QUESTS[n];
    assert.ok(q.r.length > 0 && q.r.every(i => i >= 0 && i < orbit.ROLES.length), n + ' 역할');
    assert.ok(q.t && q.dd && q.i && q.o, n + ' 글');
    assert.notEqual(orbit.nextOf(n, 16), n, n + ' 다음 일');
  });
  // 화면에 13편만 있으면 14·15편으로 가지 않는다
  assert.ok(ns.filter(n => n <= 13).every(n => orbit.nextOf(n, 13) <= 13));
});

test('Given 궤도 자리 수, When 노드 크기를 정하면, Then 기본 크기를 넘지 않고 자리가 많으면 작아진다', () => {
  // given / when
  const pc14 = orbit.nodeSize(600, 14), pc16 = orbit.nodeSize(600, 16), ph16 = orbit.nodeSize(288, 16);
  // then
  assert.ok(pc14 <= 64 && pc16 <= pc14);
  assert.ok(ph16 <= 46 && ph16 >= 30);
  assert.ok(2 * Math.PI * 288 * 0.41 / 16 > ph16, '휴대폰 16자리도 겹치지 않는다');
});

test('Given 원천기술 7편, When 범례를 보면, Then 0~6편이 순서대로 있고 「예시」·다른 회사 이름이 없다', () => {
  // given / when
  const ids = orbit.TECH.map(t => t.id);
  // then
  assert.deepEqual(ids, [0, 1, 2, 3, 4, 5, 6]);
  // 차원연산 자리는 원장이 고른 이름 「새 업종」, 2026-12-05부터 그 자리에 사업계획서코디
  assert.match(orbit.TECH[2].part, /새 업종/);
  assert.match(orbit.TECH[2].part, /사업계획서/);
  assert.equal(orbit.QUESTS[16].t, '계획서');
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

test('Given 소리를 켜고 보던 편, When 다른 편으로 넘어가면, Then 이전 편 영상은 멈추고 소리가 꺼진다', () => {
  // given
  const v = { paused: false, muted: false, pause() { this.paused = true; } };
  const b = { attrs: {}, textContent: '소리 끄기', setAttribute(k, val) { this.attrs[k] = val; } };
  const card = { querySelectorAll: () => [v], querySelector: () => b };
  // when
  orbit.stopVideos(card);
  // then
  assert.equal(v.paused, true);
  assert.equal(v.muted, true);
  assert.equal(b.textContent, '소리 켜기');
  assert.equal(b.attrs['aria-pressed'], 'false');
});

test('Given 접힌 칸 안의 궤도, When 그림을 걸면, Then 펼칠 때 한 번 걸고, 이미 펴져 있으면 바로 건다', () => {
  // given
  const heard = [];
  let done = 0;
  const closed = { closest: () => ({ open: false, addEventListener: (k, f, o) => heard.push([k, f, o.once]) }) };
  // when
  orbit.whenOpen(closed, () => { done++; });
  // then
  assert.equal(done, 0);
  assert.equal(heard[0][0], 'toggle');
  assert.equal(heard[0][2], true);
  // when
  heard[0][1]();
  orbit.whenOpen({ closest: () => ({ open: true }) }, () => { done++; });
  orbit.whenOpen({ closest: () => null }, () => { done++; });
  // then
  assert.equal(done, 3);
});
