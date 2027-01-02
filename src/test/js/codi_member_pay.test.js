const assert = require('node:assert/strict');
const test = require('node:test');
const { money, readPay, readRent, holidayHours, insurance, incomeTax, payslip, slipText, rent, wants } = require('../../main/resources/static/js/codi_member_pay.js');
const table = require('../../main/resources/static/vendor/finance-ai-skills/gani_2026-03-01.json');
const slip = (text) => payslip(readPay(text), table);

test('given 여러 모양의 금액 when 읽으면 then 원으로 바꾼다', () => {
  // given / when / then
  assert.deepEqual(['11,000', '1만1천', '1만 1,000', '2,000만', '2천만', '1억2천만', '만'].map(money), [11000, 11000, 11000, 20000000, 20000000, 120000000, 10000]);
});

test('given 말로 적은 근무 when 읽으면 then 시급·시간·식대·가족을 찾는다', () => {
  // given / when
  const a = readPay('알바 시급 1만1천원, 주 5일 하루 4시간 30분'), b = readPay('월급 250 식대 20만원 가족 3명 3.3%'), c = readPay('시급은 11000 주3일 6시간 연장 5시간 직원 6명');
  // then
  assert.deepEqual([a.wage, a.week, a.mode], [11000, 22.5, 'insured']);
  assert.deepEqual([b.salary, b.meal, b.family, b.mode, b.wage], [2500000, 200000, 3, 'freelance', null]);
  assert.deepEqual([c.wage, c.week, c.extra, c.five], [11000, 18, 5, true]);
  assert.equal(readPay('새출발기금 신청하고 싶어요'), null);
});

test('given 주 근무시간 when 주휴시간을 세면 then 15시간부터 비례하고 8시간에서 멈춘다', () => {
  // given / when / then
  assert.deepEqual([14, 15, 20, 40, 52].map(holidayHours), [0, 3, 4, 8, 8]);
});

test('given 최저시급 주 40시간 when 계산하면 then 고시의 월 환산액과 같다', () => {
  // given / when
  const s = slip('시급 10,700원 주 40시간');
  // then
  assert.equal(s.total, 2236300);
  assert.equal(s.low, false);
  assert.equal(slip('시급 10,600원 주 40시간').low, true);
});

test('given 월 300만원 when 보험료와 세금을 떼면 then 공개 기준표의 예시와 같다', () => {
  // given / when
  const i = insurance(3000000, 174), s = slip('월급 300만원');
  // then
  assert.deepEqual(i, { pension: 150000, health: 107850, care: 14990, job: 30000 });
  assert.equal(incomeTax(table, 3000000, 1, 0), 74350);
  assert.equal(s.cut, 150000 + 107850 + 14990 + 30000 + 74350 + 7430);
  assert.equal(s.net, s.total - s.cut);
  assert.equal(incomeTax(table, 3000000, 2, 1), 56850 - 20830);
  assert.equal(incomeTax(table, 12000000, 1, 0), null);
});

test('given 짧게 일하는 직원 when 계산하면 then 주휴수당·국민연금·건강보험이 없고 고용보험은 월 80만원부터다', () => {
  // given / when
  const short = slip('시급 11,000원 주 13시간'), pricey = slip('시급 20,000원 주 13시간');
  // then
  assert.deepEqual(short.cuts, []);
  assert.equal(short.items.some((i) => i.name === '주휴수당'), false);
  assert.deepEqual(pricey.cuts.map((c) => c.name).filter((n) => !/소득세/.test(n)), ['고용보험']);
});

test('given 주 48시간 when 계산하면 then 40시간을 넘은 시간을 연장으로 나누고 5명 이상이면 1.5배다', () => {
  // given / when
  const small = slip('시급 11000원 주 48시간'), big = slip('시급 11000원 주 48시간 직원 5명');
  const extra = (s) => s.items.find((i) => i.name === '연장근로수당').won;
  // then
  assert.equal(extra(small), 11000 * 35);
  assert.equal(extra(big), 11000 * 35 * 1.5);
  assert.equal(small.items[0].won, 11000 * 174);
});

test('given 식대 when 계산하면 then 20만원까지 세금과 보험에서 뺀다', () => {
  // given / when
  const s = slip('월급 250만원 식대 20만원');
  // then
  assert.equal(s.total, 2700000);
  assert.equal(s.cuts.find((c) => c.name === '국민연금').won, 125000);
});

test('given 시급만 적은 말 when 계산하면 then 일주일 시간을 묻고 이번 달 시간을 적으면 그 시간으로 계산한다', () => {
  // given / when / then
  assert.deepEqual(slip('시급 11,000원'), { need: 'week' });
  assert.equal(slip('시급 11,000원 주 20시간 이번 달 86시간').items[0].won, 946000);
});

test('given 급여명세서 when 글로 만들면 then 법이 정한 항목이 모두 있다', () => {
  // given
  const s = slip('시급 11,000원 주 20시간');
  // when
  const text = slipText(s, '직원 가', '2027.01.10');
  // then
  for (const part of ['이름: 직원 가', '지급일: 2027.01.10', '지급 합계 1,155,000원', '- 기본급 957,000원 (11,000원 × 87시간)', '- 주휴수당 198,000원 (11,000원 × 18시간)', '공제 합계', '- 국민연금', '받는 금액']) assert.ok(text.includes(part), part);
});

test('given 매출과 비용 when 적정 월세를 구하면 then 비율과 남는 돈으로 알려 준다', () => {
  // given / when
  const full = rent(readRent('매출 2,000만원, 재료비 35%, 인건비 400만원, 월세 200만원 생활비 500만원'));
  const bare = rent(readRent('월매출 1500 임대료 300'));
  // then
  assert.deepEqual([full.easy, full.ratio, full.left, full.max, full.after], [2000000, 10, 9000000, 4000000, 7000000]);
  assert.equal(full.best, 2000000);
  assert.equal(rent(readRent('매출 1000만원 재료비 50% 인건비 450만원')).best, 500000); // 남는 돈이 10%보다 적으면 그만큼만
  assert.deepEqual([bare.ratio, bare.level, bare.max], [20, '많이 부담돼요', null]);
  assert.equal(readRent('하루 매출 80만원, 월세 200만원').sales, 20800000);
  assert.equal(readRent('월세가 밀렸어요'), null);
});

test('given 첫 화면에 적은 말 when 계산할 말이면 then 그때만 가로챈다', () => {
  // given / when / then
  assert.equal(wants('시급 11000원 주 20시간 주휴수당 얼마야'), true);
  assert.equal(wants('매출 2천만원이면 적정 월세가 얼마야'), true);
  assert.equal(wants('주휴수당을 못 줘서 신고당했어요'), false);
  assert.equal(wants('월세 200만원인데 새출발기금 되나요'), false);
});
