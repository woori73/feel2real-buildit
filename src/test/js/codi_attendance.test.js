const test = require('node:test');
const assert = require('node:assert/strict');
const { parseCommand } = require('../../main/resources/static/js/codi_attendance.js');

test('given Korean keyboard dictation when attendance phrase is recognized then only name and event type are extracted', () => {
  // given / when / then
  assert.deepEqual(parseCommand(' 김민수 결석했어 ', 'CHECK_IN'), { query: '김민수', eventType: 'ABSENT' });
  assert.deepEqual(parseCommand('이영희 지각했어요.', 'CHECK_IN'), { query: '이영희', eventType: 'LATE' });
  assert.deepEqual(parseCommand('박가명 조퇴', 'CHECK_IN'), { query: '박가명', eventType: 'EARLY_LEAVE' });
  assert.deepEqual(parseCommand('최가명 등원으로 기록해 줘', 'ABSENT'), { query: '최가명', eventType: 'CHECK_IN' });
});

test('given only a name or unsupported phrase when parsed then keep chosen type and do not guess a student', () => {
  // given / when / then
  assert.deepEqual(parseCommand(' 김민수 ', 'LATE'), { query: '김민수', eventType: 'LATE' });
  assert.deepEqual(parseCommand('김민수 수강료 알려줘', 'CHECK_IN'), { query: '김민수 수강료 알려줘', eventType: 'CHECK_IN' });
  assert.deepEqual(parseCommand('   ', 'ABSENT'), { query: '', eventType: 'ABSENT' });
});
