const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const live = require('../../main/resources/static/js/f2r_home_codi_live.js');

test('Given 네 가지 일, When 시간표를 만들면, Then 대기→듣는 중으로 시작해 초안 작성(초안 표시)으로 끝나고 시간은 늘어난다', () => {
  for (const key of live.ORDER) {
    // given / when
    const tl = live.timeline(key);
    // then
    assert.equal(tl[0].pose, 'idle');
    assert.equal(tl[1].pose, 'input');
    assert.equal(tl[1].show, 'say');
    assert.deepEqual(tl.at(-1), { at: tl.at(-1).at, pose: 'write', show: 'draft' });
    for (let i = 1; i < tl.length; i++) assert.ok(tl[i].at > tl[i - 1].at, key);
  }
});

test('Given 모든 몸짓, When 그림 주소를 만들면, Then 저장소에 움직이는 그림과 정지 그림이 모두 있다', () => {
  // given
  const dir = path.join(__dirname, '../../main/resources/static');
  for (const pose of Object.keys(live.POSE)) {
    // when / then
    assert.ok(fs.existsSync(path.join(dir, live.poseSrc(pose, false))), pose + ' loop');
    assert.ok(fs.existsSync(path.join(dir, live.poseSrc(pose, true))), pose + ' still');
  }
});

test('Given 없는 일 이름, When 시간표를 만들면, Then 오류를 낸다', () => {
  assert.throws(() => live.timeline('nope'), /unknown scene/);
});

test('Given 홈 템플릿, When 첫 화면을 보면, Then 일 고르기 버튼 4개와 승인 버튼이 있고 스크립트가 연결돼 있다', () => {
  // given
  const html = fs.readFileSync(path.join(__dirname, '../../main/resources/templates/public/landing_codi.html'), 'utf8');
  // when
  const keys = [...html.matchAll(/data-codi-scene="(\w+)"/g)].map((m) => m[1]);
  // then
  assert.deepEqual(keys, live.ORDER);
  assert.match(html, /data-codi-approve>승인<\/button>/);
  assert.match(html, /\/js\/f2r_home_codi_live\.js/);
});
