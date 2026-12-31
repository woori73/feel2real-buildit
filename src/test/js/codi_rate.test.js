const assert = require('node:assert/strict');
const test = require('node:test');
const { predict, band } = require('../../main/resources/static/js/case_predict.js');
const { estimate, resultPayload, range, KNOWN, HOW, RANGE, BY_AGE } = require('../../main/resources/static/js/codi_rate.js');

const inBand = (c) => { const [low, high] = band(predict(KNOWN.filter((o) => o !== c), c.x, HOW) + (BY_AGE[c.age] || 0), RANGE); return c.rate >= low && c.rate <= high; };

test('given 취약계층의 상담 기록 when 셈하면 then 원장님이 답한 90% 금액이 위쪽 끝이다', () => {
  // given / when / then
  assert.equal(estimate({ debt: 5145, weak: true }, 2026).cut[1], 4631); // 상담 4번: 약 4,630
  assert.equal(estimate({ debt: 1387, weak: true }, 2026).cut[1], 1248); // 상담 8번
  assert.equal(estimate({ debt: 4500, weak: true }, 2026).cut[1], 4050); // 상담 26번
});

test('given 재산이 빚보다 큰 집 when 셈하면 then 감면이 없다고 알린다', () => {
  // given: 확정 0% 사례(무담보 6,300, 집 3.2억, 대출 1.84억)
  const r = estimate({ debt: 6300, home: 32000, homeLoan: 18400, region: 'etc' }, 2026);
  // when / then
  assert.deepEqual([r.kind, r.rate, r.cut], ['none', [0, 0], [0, 0]]);
});

test('given 지피지기 사례 when 하나씩 빼고 맞혀 보면 then 40건 중 35건, 실제 결과는 13건 중 12건이 폭 안에 든다', () => {
  // given
  const real = KNOWN.filter((c) => c.w === 2);
  // when
  const hit = KNOWN.filter(inBand).length, hitReal = real.filter(inBand).length;
  // then: 사례를 더하거나 셈을 고칠 때 이보다 나빠지면 안 된다
  assert.ok(hit / KNOWN.length >= 35 / 40, hit + '/' + KNOWN.length);
  assert.ok(hitReal / real.length >= 12 / 13, hitReal + '/' + real.length);
});

test('given 같은 소득 when 나이대만 바꾸면 then 젊을수록 낮고 70세 이상은 소득과 상관없이 90%다', () => {
  // given
  const at = (age, income = 3300) => estimate({ debt: 15000, income, age }, 2026).rate;
  // when
  const lows = ['20', '30', '40', '50', '60'].map((age) => at(age)[0]);
  // then
  assert.deepEqual([...lows].sort((x, y) => x - y), lows);
  assert.ok(lows[0] < lows[4]);
  for (const income of [0, 3300, 15000]) assert.deepEqual(at('70', income), [90, 90]);
});

test('given 어떤 상황이든 when 셈하면 then 30~90% 안의 10%p 폭이고 소득이 늘면 올라가지 않는다', () => {
  // given
  for (const weak of [false, true]) for (const age of ['20', '30', '40', '50', '60']) for (const debt of [1000, 12000, 40000]) {
    let before = 100;
    for (let income = 0; income <= 15000; income += 250) {
      // when
      const [low, high] = estimate({ debt, income, weak, age, family: 2 }, 2026).rate;
      // then
      assert.ok(low >= 30 && high <= 90 && high - low === (weak ? 0 : 10) && low <= before, [debt, income, age, low, high].join());
      before = low;
    }
  }
});

test('given 90% 규칙과 감면표 when 셈하면 then 공식 기준대로다', () => {
  // given
  const at = (v) => estimate({ debt: 9500, family: 1, ...v }, 2026).rate.join('~');
  // when / then
  assert.equal(at({ income: 9000, weak: true }), '90~90');
  assert.equal(at({ income: 1800 }), '80~90');
  assert.equal(at({ income: 1800, debt: 10100 }), '67~77');
  assert.equal(at({ income: 9000, sick: true }), '80~80');
  assert.equal(at({ income: 9000, care: true }), '70~70'); // 자료 2574: 소득이 높아 60%대여도 감면표에 들면 70%
  assert.equal(at({ income: 1000, care: true }), '80~90'); // 저소득이 더 유리하다
  assert.equal(estimate({ debt: 3200, income: 300, age: '20' }, 2026).rate.join('~'), '61~71'); // 자료 3593: 임시안 66%
  assert.equal(estimate({ debt: 9000, income: 1900 }, 2027).kind, 'low'); // 2027년 생계비
});

test('given 소득이 많은 60대 when 셈하면 then 감면표와 실제 사례가 다르다고 알린다', () => {
  // given / when / then
  assert.equal(estimate({ debt: 9900, income: 6300, age: '60' }, 2026).sixty, true); // 카페 글 5701
  assert.equal(estimate({ debt: 9900, income: 500, age: '60' }, 2026).sixty, false);
  assert.equal(estimate({ debt: 9900, income: 6300, age: '50' }, 2026).sixty, false);
});

test('given 집·보증금·차 when 재산을 셈하면 then 공제를 많이 받은 경우와 적게 받은 경우의 폭이다', () => {
  // given
  const asset = (v) => estimate({ debt: 45000, ...v }, 2026).asset;
  // when / then
  assert.deepEqual(asset({ home: 24000, homeLoan: 17000 }), [4500, 5620]); // 카페 글 5712: 5,000
  assert.deepEqual(asset({ deposit: 2500, family: 2 }), [0, 300]); // 감사원 보고서: 보증금 2,500에서 2,200을 빼 300
  assert.deepEqual(asset({ deposit: 5000, family: 3, region: 'city' }), [2050, 2200]); // 자료 3497: 3인 2,950
  assert.deepEqual(asset({ car: 4000, cash: 200 }), [0, 0]);
  assert.deepEqual(asset({ car: 4500, cash: 300 }), [4800, 4800]); // 4천만 넘는 차는 전체
  assert.deepEqual(asset({ deposit: 1000, land: 500 }), [500, 500]); // 토지는 공제가 없다
});

test('given 빈 칸 when 셈하면 then 답이 없고, 남길 값에는 이름이 없다', () => {
  // given / when
  const sent = resultPayload({ debt: '8000', income: '2160', family: '', region: 'metro', cash: '300', age: '50' }, 2026, { kind: 'FINAL', rate: '70', month: '' });
  // then
  assert.equal(estimate({}, 2026), null);
  assert.deepEqual(sent, { kind: 'FINAL', rate: 70, appliedMonth: null, debt: 8000, income: 180, family: 1, weak: false, region: 'metro', asset: 300, age: 50 });
  assert.equal(range([500, 3300]), '500~3,300');
});
