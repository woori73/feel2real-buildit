const test = require('node:test');
const assert = require('node:assert/strict');
const { handoffSteps } = require('../../main/resources/static/js/codi_handoff.js');

test('Given 설치 앱에서 복사 성공, When 붙여넣기 안내를 만들면, Then Play 스토어 열기 → 길게 눌러 붙여넣기 → 보내기 3단계다', () => {
  // given
  const shell = true, copied = true;
  // when
  const steps = handoffSteps(shell, copied);
  // then
  assert.deepEqual(steps, ['Play 스토어에서 「열기」', '입력창을 길게 눌러 「붙여넣기」', '보내기 ↑']);
});

test('Given 네이티브 앱에서 복사 실패, When 붙여넣기 안내를 만들면, Then 직접 복사 후 Claude를 열고 붙여넣도록 안내한다', () => {
  // given
  const shell = false, copied = false;
  // when
  const steps = handoffSteps(shell, copied);
  // then
  assert.deepEqual(steps, ['위 문장을 직접 길게 눌러 복사', 'Claude 열기', '입력창을 길게 눌러 「붙여넣기」', '보내기 ↑']);
});
