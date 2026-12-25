const test = require('node:test');
const assert = require('node:assert/strict');
const T = require('../../main/resources/static/js/teacher_day.js');

test('given 등원만 적힌 학생 when 단추를 만들면 then 등원에만 시각과 기록 번호가 있다', () => {
  // given / when
  const acts = T.actsOf([{ eventId: 9, type: 'CHECK_IN', time: '15:02' }]);
  // then
  assert.deepEqual(acts.map(a => a.label), ['등원 15:02', '하원', '지각', '결석']);
  assert.deepEqual(acts.map(a => a.eventId), [9, null, null, null]);
});

test('given 오늘 수업인 학생과 아닌 학생 when 나누면 then 오늘 수업과 오늘 온 학생이 위로 온다', () => {
  // given
  const a = { today: true, marks: [] }, b = { today: false, marks: [] }, c = { today: false, marks: [{ type: 'CHECK_IN' }] };
  // when / then
  assert.deepEqual(T.splitToday([a, b, c]), { main: [a, c], rest: [b] });
});

test('given 낸 학생·일부 낸 학생·수강료를 안 적은 학생 when 더하면 then 받은 돈과 남은 돈이 맞는다', () => {
  // given
  const paid = { state: 'PAID', fee: 200000, paid: 200000, paidOn: '2026-12-03' };
  const part = { state: 'PARTIAL', fee: 200000, paid: 50000 }, none = { state: 'UNPAID', fee: null, paid: 0 };
  // when / then
  assert.equal(T.tuitionSum([paid, part, none]), '받은 돈 250,000원 · 아직 1명 150,000원');
  assert.deepEqual([paid, part, none].map(T.tuitionLine), ['200,000원 · 12/3 냄', '200,000원 중 50,000원 냄', '수강료를 아직 안 적었어요']);
  assert.deepEqual(T.splitPaid([paid, part, none]), { main: [part, none], rest: [paid] });
});

test('given 쉼표나 원이 붙은 금액 when 읽으면 then 숫자가 되고 글자는 null이다', () => {
  assert.equal(T.amountOf('250,000원'), 250000);
  assert.equal(T.amountOf('이십오만'), null);
});
