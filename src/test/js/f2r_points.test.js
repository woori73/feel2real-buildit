const test = require('node:test');
const assert = require('node:assert/strict');
const { won, signed, day, examName, waitingRows, orderView, untilText, periodRows, historyRows, cardView } = require('../../main/resources/static/js/f2r_points.js');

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

test('기간은 한국 날짜로, 올해가 아니면 연도를 붙인다', () => {
  // given: UTC로는 2026년 마지막 날, 한국은 이미 2027년
  const now = new Date('2026-12-31T16:00:00Z');
  // when / then
  assert.equal(untilText('2027-01-28', now), '1월 28일');
  assert.equal(untilText('2028-01-10', now), '2028년 1월 10일');
});

test('끝나는 날짜별로 보이고, 1년 지난 충전은 돌려받을 돈을 보인다', () => {
  // given
  const now = new Date('2027-01-10T03:00:00Z');
  const data = { periods: [{ until: '2027-01-28', paid: false, amount: 1500 }, { until: '2028-01-10', paid: true, amount: 10000 }], late: { points: 0, won: 0 } };
  // when / then
  assert.deepEqual(periodRows(data, now)[0], { title: '1월 28일까지', sub: '받은 포인트', amount: '1,500포인트' });
  assert.equal(periodRows(data, now).length, 2);
  const late = periodRows({ periods: [], late: { points: 10000, won: 9000 } }, now);
  assert.equal(late[0].amount, '9,000원');
});

test('기간이 끝난 포인트를 내역에 날짜 순서로 끼운다', () => {
  // given
  const data = {
    entries: [{ memo: '코디 대화', at: '2027-02-20T01:00:00.000Z', amount: -10 }, { memo: '추천', at: '2027-01-10T01:00:00.000Z', amount: 1500 }],
    ended: [{ until: '2027-02-10', paid: false, amount: 1490 }],
  };
  // when
  const rows = historyRows(data);
  // then
  assert.deepEqual(rows.map((r) => r.amount), [-10, -1490, 1500]);
  assert.equal(day(rows[1].at), '2월 10일');
});

test('카드 충전은 다 남았으면 바로 취소, 일부를 썼으면 환불 요청이다', () => {
  // given
  const c = { amount: 10000, left: 10000, at: '2026-12-29T01:00:00' };
  // when / then
  assert.equal(cardView(c).act, 'cancel');
  assert.equal(cardView({ ...c, left: 4000 }).act, 'ask');
  assert.equal(cardView({ ...c, left: 4000, asked: true }).act, null);
  assert.equal(cardView({ ...c, left: 0, canceling: true }).act, 'cancel');
});
