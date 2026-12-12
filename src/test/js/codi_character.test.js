const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { STATES, BASE, resolve, shouldPlay, source, nextScrolled, sizeFor, fromPose } = require('../../main/resources/static/js/codi_character.js');

const manifestPath = path.join(__dirname, '../../main/resources/static/video/codi/character/manifest.json');
const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));

test('given 저장소의 목록 when 읽으면 then 9가지 모습이 모두 있고 인사 영상 파일이 실제로 있다', () => {
  // given / when
  const names = Object.keys(manifest.states);
  // then
  assert.deepEqual([...names].sort(), [...STATES].sort());
  assert.equal(manifest.fallback, 'hello');
  for (const suffix of ['-480.mp4', '-480.webm', '-480.webp', '.mp4']) {
    assert.ok(fs.existsSync(path.join(path.dirname(manifestPath), 'hello' + suffix)), 'hello' + suffix);
  }
});

test('given 영상이 아직 없는 모습 when 고르면 then 인사 영상으로 보인다', () => {
  // given
  const state = 'working';
  // when
  const entry = resolve(manifest, state);
  // then
  assert.equal(entry.state, 'hello');
  assert.equal(entry.mp4, BASE + 'hello-480.mp4');
  assert.equal(entry.poster, BASE + 'hello-480.webp');
});

test('given 영상이 들어온 모습 when 고르면 then 그 모습의 파일을 쓴다', () => {
  // given
  const next = { fallback: 'hello', states: { hello: { file: 'hello' }, working: { file: 'working' } } };
  // when
  const entry = resolve(next, 'working');
  // then
  assert.equal(entry.state, 'working');
  assert.equal(entry.webm, BASE + 'working-480.webm');
});

test('given 모르는 모습·이상한 파일 이름·빈 목록 when 고르면 then 인사로 돌아가거나 아무것도 틀지 않는다', () => {
  // given
  const odd = { states: { hello: { file: 'hello' }, sorry: { file: '../x' } } };
  // when / then
  assert.equal(resolve(odd, 'dance').state, 'hello');
  assert.equal(resolve(odd, 'sorry').state, 'hello');
  assert.equal(resolve({}, 'hello'), null);
  assert.equal(resolve(null, 'hello'), null);
});

test('given 동작 줄이기 또는 숨은 화면 when 재생 여부를 정하면 then 그림만 보인다', () => {
  // given / when / then
  assert.equal(shouldPlay({ reducedMotion: true, hidden: false }), false);
  assert.equal(shouldPlay({ reducedMotion: false, hidden: true }), false);
  assert.equal(shouldPlay({ reducedMotion: false, hidden: false }), true);
  assert.equal(shouldPlay(null), false);
});

test('given webm 을 읽는 기기와 못 읽는 기기 when 주소를 고르면 then 각각 webm · mp4', () => {
  // given
  const entry = resolve(manifest, 'hello');
  // when / then
  assert.equal(source(entry, true), BASE + 'hello-480.webm');
  assert.equal(source(entry, false), BASE + 'hello-480.mp4');
  assert.equal(source(null, true), '');
});

test('given 대화를 내리고 올림 when 작게 할지 정하면 then 내리면 작아지고 맨 위로 올려야 다시 커진다', () => {
  // given / when / then
  assert.equal(nextScrolled(false, { scrollTop: 10, overflow: 300 }), false);
  assert.equal(nextScrolled(false, { scrollTop: 120, overflow: 300 }), true);
  assert.equal(nextScrolled(true, { scrollTop: 30, overflow: 300 }), true);
  assert.equal(nextScrolled(true, { scrollTop: 0, overflow: 300 }), false);
});

test('given 작아지며 대화가 한 화면에 다 들어옴 when 다시 정하면 then 커졌다 작아졌다 하지 않고 작게 둔다', () => {
  // given: 작아진 뒤 대화 칸이 넓어져 내릴 거리가 없다(저절로 맨 위)
  const view = { scrollTop: 0, overflow: 0 };
  // when
  const scrolled = nextScrolled(true, view);
  // then
  assert.equal(scrolled, true);
});

test('given 빈 대화·대화 중·내림·낮은 화면 when 크기를 정하면 then 무대·머리·작게', () => {
  // given / when / then
  assert.equal(sizeFor({ empty: true }), 'stage');
  assert.equal(sizeFor({ empty: false, scrolled: false }), 'head');
  assert.equal(sizeFor({ empty: false, scrolled: true }), 'compact');
  assert.equal(sizeFor({ empty: true, short: true }), 'compact');
});

test('given 기존 몸짓 이벤트 when 얼굴 모습으로 바꾸면 then 듣기·생각·일·완료·미안해요로 이어지고 모르는 값은 무시한다', () => {
  // given / when / then
  assert.equal(fromPose('idle'), 'hello');
  assert.equal(fromPose('input'), 'listening');
  assert.equal(fromPose('read'), 'thinking');
  assert.equal(fromPose('work'), 'working');
  assert.equal(fromPose('result'), 'done');
  assert.equal(fromPose('error'), 'sorry');
  assert.equal(fromPose('toString'), null);
  assert.equal(fromPose('write'), null);
});
