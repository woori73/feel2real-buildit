const assert = require('node:assert/strict');
const test = require('node:test');
const { estimate, resultPayload, range } = require('../../main/resources/static/js/codi_rate.js');

test('given 원장님이 상담에서 답한 순부채 when 셈하면 then 같은 감면 금액이 나온다', () => {
  // given / when / then
  assert.equal(estimate({ debt: 5145, weak: true }, 2026).cut[1], 4631); // 상담 4번: 약 4,630
  assert.equal(estimate({ debt: 1387, weak: true }, 2026).cut.join('~'), '832~1248'); // 상담 8번
  assert.equal(estimate({ debt: 4500, weak: true }, 2026).cut[1], 4050); // 상담 26번
});

test('given 재산이 빚보다 큰 집 when 셈하면 then 감면이 없다고 알린다', () => {
  // given: 확정 0% 사례(무담보 6,300, 집 3.2억, 대출 1.84억)
  const r = estimate({ debt: 6300, home: 32000, homeLoan: 18400, region: 'etc' }, 2026);
  // when / then
  assert.deepEqual([r.kind, r.rate, r.cut], ['none', [0, 0], [0, 0]]);
});

test('given 소득이 다를 때 when 셈하면 then 여유가 클수록 아래쪽이 30%로 내려간다', () => {
  // given
  const at = (income) => estimate({ debt: 5000, income, family: 1 }, 2026);
  // when / then
  assert.deepEqual([at(150).rate, at(150).kind], [[60, 80], 'basic']);
  assert.deepEqual([at(171).rate, at(171).kind], [[30, 80], 'edge']);
  assert.deepEqual([at(600).rate, at(600).kind], [[30, 75], 'able']);
  assert.equal(estimate({ debt: 5000, income: 164, family: 1 }, 2027).kind, 'basic'); // 2027년 생계비
});

test('given 차·보증금·집 when 재산을 셈하면 then 차는 4천만 넘는 만큼만, 공제는 한 번만', () => {
  // given / when / then
  assert.deepEqual(estimate({ debt: 9000, car: 4000 }, 2026).asset, [0, 0]);
  assert.deepEqual(estimate({ debt: 9000, car: 4500, cash: 300 }, 2026).asset, [800, 800]);
  assert.deepEqual(estimate({ debt: 9000, home: 13000, homeLoan: 10000, deposit: 3000, region: 'metro' }, 2026).asset, [1200, 4000]);
  assert.deepEqual(estimate({ debt: 3000, home: 5000, region: 'metro' }, 2026).rate, [0, 80]); // 공제에 따라 0일 수도 있다
});

test('given 빈 칸 when 셈하면 then 답이 없고, 남길 값에는 이름이 없다', () => {
  // given / when
  const sent = resultPayload({ debt: '8000', income: '180', family: '', region: 'metro', cash: '300' }, 2026, { kind: 'FINAL', rate: '70', month: '' });
  // then
  assert.equal(estimate({}, 2026), null);
  assert.deepEqual(sent, { kind: 'FINAL', rate: 70, appliedMonth: null, debt: 8000, income: 180, family: 1, weak: false, region: 'metro', asset: 300 });
  assert.equal(range([500, 3300]), '500~3,300');
});
