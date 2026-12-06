const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const sound = require('../../main/resources/static/js/f2r_home_sound.js');

const root = path.resolve(__dirname, '../../..');

test('Given 아직 아무 선택이 없음, When 방문객이 화면을 한 번 누르면, Then 소리를 켠다', () => {
  // given
  const pref = null;
  // when / then
  assert.equal(sound.shouldUnmute(pref, true), true);
  assert.equal(sound.shouldUnmute(pref, false), false, '누르기 전엔 소리 없음(브라우저 규칙)');
});

test('Given 방문객이 「소리 끄기」를 고름, When 다시 누르거나 새 영상이 나오면, Then 소리를 켜지 않는다', () => {
  // given
  const pref = 'off';
  // when / then
  assert.equal(sound.shouldUnmute(pref, true), false);
  assert.equal(sound.shouldUnmute(pref, false), false);
});

test('Given 계속 소리 상태(on), When 새 영상이 재생되면, Then 소리를 켠다', () => {
  // given / when / then
  assert.equal(sound.shouldUnmute('on', false), true);
});

test('Given 홈 템플릿, When 스크립트를 보면, Then 소리 스크립트가 세계관 영상 스크립트 뒤에 있다', () => {
  // given
  const html = fs.readFileSync(path.join(root, 'src/main/resources/templates/public/landing_codi.html'), 'utf8');
  // when
  const at = html.indexOf('/js/f2r_home_sound.js');
  // then
  assert.ok(at > html.indexOf('/js/f2r_home_world.js'), '세계관 영상 뒤');
  assert.match(html, /data-gate-sound/);
});

test('Given 홈 템플릿, When 세계관 영상 틀을 보면, Then 세계관 「소리 켜기」 버튼(data-world-sound)이 그대로 있다 — 소리 처리는 그 위에 합침', () => {
  // given
  const html = fs.readFileSync(path.join(root, 'src/main/resources/templates/public/landing_codi.html'), 'utf8');
  const js = fs.readFileSync(path.join(root, 'src/main/resources/static/js/f2r_home_sound.js'), 'utf8');
  // when / then
  assert.match(html, /data-world-sound/);
  assert.match(js, /\[data-world-sound\]/);
  assert.match(js, /\[data-world-intro\] video/);
});
