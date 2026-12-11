const { test } = require('node:test');
const assert = require('node:assert/strict');
const { validTime, statusValue, message, DEFAULT_TIME } = require('../../main/resources/static/js/codi_morning_brief.js');

test('given 비었거나 틀린 시각 when 고르면 then 기본 07:30을 쓴다', () => {
  // given / when / then
  assert.equal(DEFAULT_TIME, '07:30');
  assert.equal(validTime(''), '07:30');
  assert.equal(validTime('25:10'), '07:30');
  assert.equal(validTime('7:05'), '07:05');
});

test('given 켜진 상태와 꺼진 상태 when 설정 줄 값을 만들면 then 「켜짐 시각」이나 「꺼짐」만 보여 준다', () => {
  // given / when / then
  assert.equal(statusValue({ enabled: true, time: '06:50' }), '켜짐 06:50');
  assert.equal(statusValue({ enabled: false, time: '06:50' }), '꺼짐');
  assert.equal(statusValue(null), '꺼짐');
  assert.ok(![statusValue({ enabled: true, time: '7:05' }), statusValue(null)].some(text => text.includes('·')));
});

test('given 켰지만 일정 권한이 없을 때 when 안내하면 then 1인칭으로 시각을 말하고 일정 권한은 선택으로 안내한다', () => {
  // given
  const state = { enabled: true, time: '07:30', calendar: false };
  // when
  const text = message(state);
  // then
  assert.equal(text, '매일 07:30에 제가 먼저 오늘 할 일을 알려 드릴게요. 휴대폰 일정도 함께 보려면 일정 권한을 허용해 주세요.');
  assert.equal(message({ ...state, calendar: true }), '매일 07:30에 제가 먼저 오늘 할 일을 알려 드릴게요.');
});

test('given 알림 권한 거부 when 안내하면 then 설정에서 켜는 방법을 알려 준다', () => {
  // given / when
  const text = message(null, { code: 'denied' });
  // then
  assert.match(text, /설정에서 코디 알림을 켜/);
  assert.equal(message({ enabled: false }), '아침 알림을 껐어요.');
});
