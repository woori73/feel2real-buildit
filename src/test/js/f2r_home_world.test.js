const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const world = require('../../main/resources/static/js/f2r_home_world.js');

const root = path.resolve(__dirname, '../../..');

test('Given 화면 모양, When 세계관 영상을 고르면, Then 세로 화면은 9:16(tall), 가로 화면은 16:9(wide)', () => {
  // given
  const base = '/video/world/world-intro';
  // when / then
  assert.equal(world.pickSrc(base, 390, 844), '/video/world/world-intro-tall');
  assert.equal(world.pickSrc(base, 1280, 800), '/video/world/world-intro-wide');
  assert.equal(world.pickSrc(base, 800, 800), '/video/world/world-intro-wide');
});

test('Given 이번 방문 기록, When 보여 줄지 정하면, Then 처음 한 번만 보여 준다', () => {
  // given / when / then
  assert.equal(world.shouldShow(false, false), true);
  assert.equal(world.shouldShow(true, false), false);
});

test('Given 자동 검사 브라우저(webdriver), When 보여 줄지 정하면, Then 영상으로 홈을 가리지 않는다', () => {
  // given / when / then
  assert.equal(world.shouldShow(false, true), false);
});

test('Given 홈 템플릿, When 세계관 영상 틀을 보면, Then 처음엔 숨겨져 있고 건너뛰기 버튼과 영상 주소가 있다', () => {
  // given
  const html = fs.readFileSync(path.join(root, 'src/main/resources/templates/public/landing_codi.html'), 'utf8');
  // when
  const at = html.indexOf('data-world-intro=');
  const box = html.slice(at, html.indexOf('</div>', at));
  // then
  assert.ok(at > 0 && at < html.indexOf('id="main"'), '본문보다 앞');
  assert.match(box, /data-world-intro="\/video\/world\/world-intro"/);
  assert.match(html.slice(at - 200, at), /hidden/);
  assert.match(box, /data-world-skip/);
  assert.match(html, /\/js\/f2r_home_world\.js/);
});

test('Given 홈 첫 화면, When 다시 보기 버튼을 보면, Then 처음엔 숨겨져 있고(영상 파일 확인 뒤 보임) 코디 켜기 버튼 옆에 있다', () => {
  // given
  const html = fs.readFileSync(path.join(root, 'src/main/resources/templates/public/landing_codi.html'), 'utf8');
  // when
  const at = html.indexOf('data-world-replay');
  const tag = html.slice(html.lastIndexOf('<button', at), html.indexOf('</button>', at));
  // then
  assert.ok(at > 0, '다시 보기 버튼');
  assert.match(tag, /hidden/);
  assert.match(tag, /세계관 영상 보기/);
  assert.ok(Math.abs(at - html.indexOf('data-codi-skip-intro')) < 300, '건너뛰고 코디 켜기 옆');
});

test('Given 홈 템플릿, When 세계관 영상 칸을 보면, Then 저절로 여는 표시가 없다(눌러야 열린다)', () => {
  // given
  const html = fs.readFileSync(path.join(root, 'src/main/resources/templates/public/landing_codi.html'), 'utf8');
  const js = fs.readFileSync(path.join(root, 'src/main/resources/static/js/f2r_home_world.js'), 'utf8');
  // when / then
  assert.doesNotMatch(html, /data-world-auto/);
  assert.match(js, /hasAttribute\('data-world-auto'\) && shouldShow\(/);
});

test('Given 음소거 여부, When 소리 버튼 글자를 정하면, Then 음소거면 소리 켜기, 아니면 소리 끄기', () => {
  // given / when / then
  assert.equal(world.soundLabel(true), '소리 켜기');
  assert.equal(world.soundLabel(false), '소리 끄기');
});

test('Given 홈 템플릿, When 세계관 영상 틀을 보면, Then 음소거로 시작하고 소리 켜기 버튼이 있다', () => {
  // given
  const html = fs.readFileSync(path.join(root, 'src/main/resources/templates/public/landing_codi.html'), 'utf8');
  // when
  const at = html.indexOf('data-world-intro=');
  const box = html.slice(at, html.indexOf('</div>', at));
  // then
  assert.match(box, /<video muted/);
  assert.match(box, /data-world-sound[^>]*aria-pressed="false"[^>]*>소리 켜기</);
});

test('Given 홈 템플릿, When 영상 주소를 모두 모으면, Then 세계관 영상과 코디 설명 쇼츠만 있고 예전 F2R 영상(gate/codi·promo)은 없다', () => {
  // given
  const html = fs.readFileSync(path.join(root, 'src/main/resources/templates/public/landing_codi.html'), 'utf8');
  // when
  const urls = [...new Set(html.match(/\/video\/[A-Za-z0-9_./-]+/g))];
  // then
  assert.ok(urls.length > 0);
  urls.forEach(u => assert.match(u, /^\/video\/(world|shorts)\//, u));
  assert.doesNotMatch(html, /data-gate-playlist="[^"]*(^|,)(codi|promo)(,|")/);
});
