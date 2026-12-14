const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { STATES, BASE, normalize, resolve, shouldPlay, source, nextScrolled, sizeFor, speaking, callState, fromPose, decide } = require('../../main/resources/static/js/codi_character.js');

const manifestPath = path.join(__dirname, '../../main/resources/static/video/codi/character/manifest.json');
const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));

test('given 저장소의 목록 when 읽으면 then 인사와 9가지 모습이 모두 있고 각 영상·그림 파일이 실제로 있다', () => {
  // given / when
  const names = Object.keys(manifest.states);
  // then
  assert.deepEqual([...names].sort(), [...STATES].sort());
  assert.equal(names.length, 10);
  assert.equal(manifest.fallback, 'idle');
  for (const name of names) {
    for (const suffix of ['-480.mp4', '-480.webm', '-480.webp']) {
      const file = manifest.states[name].file + suffix;
      assert.ok(fs.existsSync(path.join(path.dirname(manifestPath), file)), file);
    }
  }
});

test('given 영상이 없는 모습 when 고르면 then 대기 영상으로 보인다', () => {
  // given
  const partial = { fallback: 'idle', states: { idle: { file: 'idle' }, work: { file: null } } };
  // when
  const entry = resolve(partial, 'work');
  // then
  assert.equal(entry.state, 'idle');
  assert.equal(entry.mp4, BASE + 'idle-480.mp4');
  assert.equal(entry.poster, BASE + 'idle-480.webp');
});

test('given 영상이 있는 모습 when 고르면 then 그 모습의 파일을 쓴다', () => {
  // given / when
  const entry = resolve(manifest, 'phone');
  // then
  assert.equal(entry.state, 'phone');
  assert.equal(entry.webm, BASE + 'phone-480.webm');
});

test('given 모르는 모습·이상한 파일 이름·빈 목록 when 고르면 then 대기로 돌아가거나 아무것도 틀지 않는다', () => {
  // given
  const odd = { fallback: 'idle', states: { idle: { file: 'idle' }, error: { file: '../x' } } };
  // when / then
  assert.equal(resolve(odd, 'dance').state, 'idle');
  assert.equal(resolve(odd, 'error').state, 'idle');
  assert.equal(resolve({}, 'idle'), null);
  assert.equal(resolve(null, 'idle'), null);
});

test('given 처음 설계한 이름 when 정리하면 then 새 모습 이름으로 바뀌고 모르는 이름은 버린다', () => {
  // given / when / then
  assert.equal(normalize('listening'), 'input');
  assert.equal(normalize('approval'), 'result');
  assert.equal(normalize('sorry'), 'error');
  assert.equal(normalize('sleep'), 'idle');
  assert.equal(normalize('phone'), 'phone');
  assert.equal(normalize('toString'), null);
  assert.equal(normalize(3), null);
});

test('given 대화 흐름 when 다음 모습을 고르면 then 인사·승인·다시 시도는 잠깐 오는 몸짓에 끊기지 않는다', () => {
  // given / when / then
  assert.equal(decide('hello', 'idle', {}), 'hello');
  assert.equal(decide('hello', 'input', {}), 'input');
  assert.equal(decide('result', 'idle', { waiting: true }), 'result');
  assert.equal(decide('result', 'idle', { waiting: false }), 'idle');
  assert.equal(decide('repair', 'read', {}), 'repair');
  assert.equal(decide('repair', 'work', {}), 'repair');
  assert.equal(decide('repair', 'result', {}), 'result');
  assert.equal(decide('idle', 'done', {}), 'result');
  assert.equal(decide('idle', 'dance', {}), null);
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
  const entry = resolve(manifest, 'read');
  // when / then
  assert.equal(source(entry, true), BASE + 'read-480.webm');
  assert.equal(source(entry, false), BASE + 'read-480.mp4');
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

test('given 전화(음성 대화) 중 when 크기를 정하면 then 내렸거나 화면이 낮아도 통화 내내 크게, 빈 대화면 무대', () => {
  // given / when / then
  assert.equal(sizeFor({ empty: false, scrolled: true, call: true }), 'call');
  assert.equal(sizeFor({ empty: false, short: true, call: true }), 'call');
  assert.equal(sizeFor({ empty: false, scrolled: false, call: true }), 'call');
  assert.equal(sizeFor({ empty: true, call: true }), 'stage');
  assert.equal(sizeFor({ empty: false, scrolled: true, call: false }), 'compact');
});

test('given 답 쓰는 중·답 읽기·통화에서 말하기 when 말하는 중인지 보면 then 셋 중 하나면 말하는 중', () => {
  // given / when / then
  assert.equal(speaking({ state: 'write', reading: false, call: 'idle' }), true);
  assert.equal(speaking({ state: 'idle', reading: true, call: 'idle' }), true);
  assert.equal(speaking({ state: 'read', reading: false, call: 'speaking' }), true);
  assert.equal(speaking({ state: 'read', reading: false, call: 'thinking' }), false);
  assert.equal(speaking({ state: 'result', reading: false, call: 'listening' }), false);
  assert.equal(speaking(null), false);
});

test('given 통화 상태 이벤트 값 when 정리하면 then 듣기·생각·말하기만 통화이고 나머지는 끝', () => {
  // given / when / then
  for (const value of ['listening', 'thinking', 'speaking']) assert.equal(callState(value), value);
  assert.equal(callState('idle'), 'idle');
  assert.equal(callState(undefined), 'idle');
  assert.equal(callState('toString'), 'idle');
});

test('given 기존 몸짓 이벤트 when 얼굴 모습으로 바꾸면 then 같은 이름의 모습이 되고 모르는 값은 무시한다', () => {
  // given / when / then
  for (const pose of ['idle', 'input', 'read', 'write', 'work', 'result', 'error']) assert.equal(fromPose(pose), pose);
  assert.equal(fromPose('toString'), null);
  assert.equal(fromPose('repair'), null);
});
