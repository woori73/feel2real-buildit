const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const { MENU, QUIZ, UNITS, LINKS, around, mark, stepAt } = require('../../main/resources/static/js/f2r_home_town.js');
const html = fs.readFileSync('src/main/resources/templates/public/landing_codi.html', 'utf8');

test('Given 건물 다섯 채, When 메뉴를 보면, Then 이름표마다 메뉴가 있고 화면 안 주소는 실제로 있는 칸이다', () => {
  // given
  const places = [...html.matchAll(/data-place="(\w+)"/g)].map((m) => m[1]);
  // when
  const inPage = Object.values(MENU).flatMap((m) => m[2]).map((l) => l[1]).filter((h) => h.startsWith('#'));
  // then
  assert.deepEqual(places.sort(), Object.keys(MENU).sort());
  for (const h of inPage) assert.ok(html.includes(`id="${h.slice(1)}"`), h);
});

test('Given 과목 문제, When 답을 고르면, Then 맞으면 풀이를 보여 주고 틀리면 답을 알려 주지 않는다', () => {
  for (const q of QUIZ) {
    // given
    const wrong = 1 - q[4];
    // when
    const right = mark(q, q[4]), miss = mark(q, wrong);
    // then
    assert.equal(right.ok, true);
    assert.ok(right.say.includes(q[5]));
    assert.deepEqual(miss, { ok: false, say: '다시 생각해 보세요.' });
    assert.ok(fs.existsSync(`src/main/resources/static/images/home/town/${q[0]}.webp`), q[0]);
  }
});

test('Given 단원 지도, When 일차함수를 누르면, Then 먼저 볼 단원과 이어지는 단원이 나오고 강의는 모두 20편이다', () => {
  // given / when
  const a = around('g');
  // then
  assert.deepEqual(a.before.map((k) => UNITS[k][0]), ['문자와 식', '좌표평면과 그래프']);
  assert.deepEqual(a.next.map((k) => UNITS[k][0]), ['일차함수와 일차방정식', '이차함수']);
  assert.ok(LINKS.every((e) => UNITS[e[0]] && UNITS[e[1]]));
  const ids = Object.values(UNITS).flatMap((u) => u[3].map((l) => l[1]));
  assert.equal(new Set(ids).size, 20);
});

test('Given 하루 칸 셋, When 읽는 줄을 지난 칸을 세면, Then 마지막으로 지난 칸이 켜진다', () => {
  assert.equal(stepAt([500, 900, 1300], 400), 0);
  assert.equal(stepAt([-200, 300, 800], 400), 1);
  assert.equal(stepAt([-900, -400, 100], 400), 2);
});

test('Given 3D를 못 쓰는 기기, When 홈을 그리면, Then 멈춘 그림 파일이 있고 3D 코드는 우리 서버 것만 쓴다', () => {
  // given
  const dir = 'src/main/resources/static/';
  // when / then
  for (const f of ['images/home/town/map.webp', 'images/home/town/town.webp', 'vendor/three-r170/three.module.min.js', 'vendor/three-r170/LICENSE']) assert.ok(fs.existsSync(dir + f), f);
  for (const f of ['town', 'toys', 'codi', 'moves']) assert.doesNotMatch(fs.readFileSync(`${dir}js/home_town/${f}.js`, 'utf8'), /https?:\/\//);
});
