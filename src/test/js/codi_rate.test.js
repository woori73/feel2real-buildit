const assert = require('node:assert/strict');
const test = require('node:test');
const { check, predict, band } = require('../../main/resources/static/js/case_predict.js');
const { estimate, resultPayload, range, KNOWN, HOW, RANGE } = require('../../main/resources/static/js/codi_rate.js');

const inBand = (c) => { const [low, high] = band(predict(KNOWN.filter((o) => o !== c), c.x, HOW), RANGE); return c.y >= low && c.y <= high; };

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

test('given 지피지기 사례 when 하나씩 빼고 맞혀 보면 then 25건 중 22건, 실제 결과는 11건 중 10건이 폭 안에 든다', () => {
  // given
  const real = KNOWN.filter((c) => c.w === 2);
  // when
  const all = check(KNOWN, HOW, RANGE);
  const hitReal = real.filter((c) => inBand(c)).length;
  // then: 사례를 더하거나 셈을 고칠 때 이보다 나빠지면 안 된다
  assert.ok(all.hit / all.count >= 22 / 25);
  assert.ok(hitReal / real.length >= 10 / 11);
});

test('given 어떤 상황이든 when 셈하면 then 30~90% 안의 10%p 폭이고 소득이 늘면 올라가지 않는다', () => {
  // given
  for (const weak of [false, true]) for (const age of ['mid', 'young']) for (const debt of [1000, 12000, 40000]) {
    let before = 100;
    for (let income = 0; income <= 15000; income += 250) {
      // when
      const [low, high] = estimate({ debt, income, weak, age, family: 2 }, 2026).rate;
      // then
      assert.ok(low >= 30 && high <= 90 && high - low === 10 && low <= before, [debt, income, age, low, high].join());
      before = low;
    }
  }
});

test('given 90% 규칙 when 셈하면 then 취약계층·70세 이상과 빚 1억 이하 저소득만 80~90%다', () => {
  // given
  const at = (v) => estimate({ debt: 9500, family: 1, ...v }, 2026).rate.join('~');
  // when / then
  assert.equal(at({ income: 9000, weak: true }), '80~90');
  assert.equal(at({ income: 9000, age: 'old' }), '80~90');
  assert.equal(at({ income: 1800 }), '80~90');
  assert.equal(at({ income: 1800, debt: 10100 }), '70~80');
  assert.equal(at({ income: 1900 }), '70~80');
  assert.equal(estimate({ debt: 3200, income: 300, age: 'young' }, 2026).rate.join('~'), '60~70'); // 자료 3593: 임시안 66%
  assert.equal(estimate({ debt: 9000, income: 1900 }, 2027).kind, 'low'); // 2027년 생계비
});

test('given 차·보증금·집 when 재산을 셈하면 then 4천만 넘는 차는 전체를, 공제는 집과 보증금에서 한 번만', () => {
  // given / when / then
  assert.equal(estimate({ debt: 9000, car: 4000 }, 2026).asset, 0);
  assert.equal(estimate({ debt: 9000, car: 4500, cash: 300 }, 2026).asset, 4800);
  assert.equal(estimate({ debt: 9000, cash: 200 }, 2026).asset, 0);
  assert.equal(estimate({ debt: 45000, home: 24000, homeLoan: 17000 }, 2026).asset, 5000); // 카페 글 5712
  assert.equal(estimate({ debt: 9000, deposit: 2000, land: 500 }, 2026).asset, 500); // 토지는 공제가 없다
});

test('given 빈 칸 when 셈하면 then 답이 없고, 남길 값에는 이름이 없다', () => {
  // given / when
  const sent = resultPayload({ debt: '8000', income: '2160', family: '', region: 'metro', cash: '300' }, 2026, { kind: 'FINAL', rate: '70', month: '' });
  // then
  assert.equal(estimate({}, 2026), null);
  assert.deepEqual(sent, { kind: 'FINAL', rate: 70, appliedMonth: null, debt: 8000, income: 180, family: 1, weak: false, region: 'metro', asset: 300 });
  assert.equal(range([500, 3300]), '500~3,300');
});
