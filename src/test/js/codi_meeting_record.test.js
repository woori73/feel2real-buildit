const { test } = require('node:test');
const assert = require('node:assert/strict');
const { sessionStep, meetingHash, reviewHint } = require('../../main/resources/static/js/codi_meeting_record.js');

test('given an open popup when the app goes to the background (file picker, share sheet) then the popup is kept', () => {
  // given: 같은 계정으로 쓰는 중
  const known = 'TUTOR/7';
  // when: 앱이 잠깐 뒤로 가면서 코디가 세션을 null 로 알린다
  const step = sessionStep(known, null);
  // then: 로그아웃이 아니므로 창을 닫거나 비우지 않는다
  assert.deepEqual(step, { reset: false, known: 'TUTOR/7' });
});

test('given the same account when the app comes back then the popup is kept', () => {
  // given / when
  const step = sessionStep('TUTOR/7', 'TUTOR/7');
  // then
  assert.deepEqual(step, { reset: false, known: 'TUTOR/7' });
});

test('given a different account when the session changes then the popup is reset', () => {
  // given / when
  const step = sessionStep('TUTOR/7', 'ADMIN/9');
  // then
  assert.deepEqual(step, { reset: true, known: 'ADMIN/9' });
});

test('given a meeting deep link when reading the hash then only a positive business id is accepted', () => {
  // given / when / then
  assert.equal(meetingHash('#meeting-12'), '12');
  assert.equal(meetingHash('#meeting-0'), null);
  assert.equal(meetingHash('#other'), null);
  assert.equal(meetingHash(''), null);
});

test('given no form chosen when pressing 프로필 보기 then the user gets a hint instead of nothing', () => {
  // given / when / then
  assert.match(reviewHint(''), /양식/);
  assert.equal(reviewHint('f1'), null);
});
