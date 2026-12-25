const test = require('node:test');
const assert = require('node:assert/strict');
const { won, signed, day, examName, waitingRows, orderView } = require('../../main/resources/static/js/f2r_points.js');

test('들어온 포인트에는 +, 쓴 포인트에는 -가 붙는다', () => {
  // given / when / then
  assert.equal(won(7500), '7,500');
  assert.equal(signed(1500), '+1,500');
  assert.equal(signed(-6000), '-6,000');
});

test('서버의 UTC 시각을 한국 날짜로 보여 준다', () => {
  // given: 한국 시간으로는 다음 날 새벽
  const at = '2026-12-25T16:00:00';
  // when / then
  assert.equal(day(at), '12월 26일');
});

test('확인 중인 것과 받지 못한 까닭만 모은다', () => {
  // given
  const exam = { school: '견본고', grade: 1, term: '1학기 중간', subject: '수학', at: '2026-12-25T01:00:00' };
  const data = {
    charges: [{ id: 3, amount: 10000, depositor: '가나다', at: '2026-12-25T01:00:00' }],
    exams: [{ ...exam, status: 'WAITING' }, { ...exam, status: 'REJECTED', reply: '다시 찍어 주세요.' }, { ...exam, status: 'DONE' }],
  };
  // when
  const rows = waitingRows(data);
  // then
  assert.equal(rows.length, 3);
  assert.equal(rows[0].cancel, 3);
  assert.equal(rows[1].title, examName(exam));
  assert.equal(rows[2].sub, '다시 찍어 주세요.');
});

test('문제지와 해설지가 모두 있어야 의뢰를 보낼 수 있다', () => {
  // given
  const order = { school: '견본고', grade: 10, subject: '영어', term: '2학기 기말', count: 40, at: '2026-12-25T01:00:00', rangeText: '3과', tips: '', status: 'PAID', files: [{ kind: 'EXAM' }, { kind: 'QUESTION' }] };
  // when
  const half = orderView(order), full = orderView({ ...order, files: [...order.files, { kind: 'ANSWER' }] }), sent = orderView({ ...order, status: 'SENT' });
  // then
  assert.equal(half.title, '견본고 고1 영어 2학기 기말 · 40문항');
  assert.equal(half.ready, false);
  assert.equal(full.ready, true);
  assert.equal(sent.open, false);
});
