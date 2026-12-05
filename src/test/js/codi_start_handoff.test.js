const test = require('node:test');
const assert = require('node:assert/strict');
const { handoffSteps, claudeWebUrl } = require('../../main/resources/static/js/codi_start.js');

test('Given 복사 성공, When 붙여넣기 안내를 만들면, Then Claude 열기 → 비어 있으면 길게 눌러 붙여넣기 → 보내기 3단계다', () => {
  // given
  const copied = true;
  // when
  const steps = handoffSteps(copied);
  // then
  assert.deepEqual(steps, ['Claude 열기', '입력창이 비어 있으면 길게 눌러 「붙여넣기」', '보내기 ↑']);
});

test('Given 복사 실패, When 붙여넣기 안내를 만들면, Then 위 말을 그대로 쓰라고 안내한다', () => {
  // given
  const copied = false;
  // when
  const steps = handoffSteps(copied);
  // then
  assert.equal(steps[1], '입력창이 비어 있으면 위 말을 그대로 쓰기');
  assert.equal(steps.length, 3);
});

test('Given 맡길 말, When Claude 주소를 만들면, Then Play 스토어가 아니라 claude.ai 새 대화에 말이 채워진 주소다', () => {
  // given
  const sentence = '이번 달 장부 정리해 줘';
  // when
  const url = claudeWebUrl(sentence);
  // then
  assert.equal(url, 'https://claude.ai/new?q=' + encodeURIComponent(sentence));
  assert.doesNotMatch(url, /play\.google/);
});

test('Given 「코디에게 직접 말하기」(말 없음), When Claude 주소를 만들면, Then 빈 새 대화 주소다', () => {
  // given / when
  const url = claudeWebUrl('');
  // then
  assert.equal(url, 'https://claude.ai/new');
});
