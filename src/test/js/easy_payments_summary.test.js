const { test } = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');

const PAY = require(path.resolve(__dirname, '../../main/resources/static/js/easy_payments.js'));

test('given 한 달 청구 4건(완납 3·미납 1) when 요약하면 then 결제선생처럼 건수·금액·비율이 나온다', () => {
  // given
  const list = [
    { status: 'PAID', billedAmount: 540000, paidAmount: 540000 },
    { status: 'PAID', billedAmount: 350000, paidAmount: 350000 },
    { status: 'UNPAID', billedAmount: 350000, paidAmount: 0 },
    { status: 'PAID', billedAmount: 550000, paidAmount: 550000 }
  ];
  // when
  const s = PAY.summarize(list);
  // then
  assert.deepEqual(s.billed, { count: 4, amount: 1790000 });
  assert.deepEqual(s.paid, { count: 3, amount: 1440000, pct: 75 });
  assert.deepEqual(s.unpaid, { count: 1, amount: 350000, pct: 25 });
  assert.equal(s.partial.count, 0);
});

test('given 일부납 when 요약하면 then 낸 돈은 일부납 금액, 남은 돈은 미납 금액에 들어간다', () => {
  // given
  const list = [{ status: 'PARTIAL', billedAmount: 300000, paidAmount: 100000 }];
  // when
  const s = PAY.summarize(list);
  // then
  assert.deepEqual(s.partial, { count: 1, amount: 100000, pct: 100 });
  assert.equal(s.unpaid.count, 0);
  assert.equal(s.unpaid.amount, 200000);
});

test('given 빈 목록 when 요약하면 then 0건·0원·0%', () => {
  // given / when
  const s = PAY.summarize([]);
  // then
  assert.deepEqual(s.billed, { count: 0, amount: 0 });
  assert.equal(s.paid.pct, 0);
});

test('given 상태 탭 when 거르면 then 그 상태만, 전체(빈 값)면 원본 그대로 복사본', () => {
  // given
  const list = [{ status: 'PAID' }, { status: 'UNPAID' }, { status: 'PAID' }];
  // when
  const paid = PAY.filterByStatus(list, 'PAID');
  const all = PAY.filterByStatus(list, '');
  // then
  assert.equal(paid.length, 2);
  assert.equal(all.length, 3);
  assert.notEqual(all, list);
});
