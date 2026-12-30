const test = require('node:test');
const assert = require('node:assert/strict');
const page = require('../../main/resources/static/js/status_report.js');

const report = over => ({ year: 2026, due: '2027-02-10', daysLeft: 42, academy: true,
  sales: { total: 1000, invoice: 0, card: 700, cashReceipt: 0, other: 300, cashFromHometax: false },
  evidence: { total: 90, invoice: 20, taxInvoice: 30, card: 40 }, income: { total: 1000, tuition: 900, support: 0, etc: 100 },
  costs: { books: 1, ads: 0, deposit: null, rent: 5, car: null, electric: null, otherEvidence: 3 },
  courses: [{ name: '영어', people: 9, price: 100, total: 900 }], answers: {}, ...over });
const cell = (r, part, name) => page.sheet(r).find(p => p[0].includes(part))[1].find(x => x[0] === name)[1];

test('given 기한 when 안내 줄 then 남은 날과 지난 기한을 구분한다', () => {
  // given / when / then
  assert.equal(page.dueText(report()), '2026년 수입 신고 · 2027년 2월 10일까지 · 42일 남았어요');
  assert.match(page.dueText(report({ daysLeft: 0 })), /오늘까지/);
  assert.match(page.dueText(report({ daysLeft: -1 })), /지났어요/);
});

test('given 현금영수증 합계를 안 적음 when 표 then 현금영수증과 기타는 아직 모르는 칸이다', () => {
  // given
  const before = report();
  const after = report({ sales: { ...before.sales, cashReceipt: 200, other: 100, cashFromHometax: true } });
  // when / then
  assert.equal(cell(before, '구성', '기타 매출'), null);
  assert.equal(cell(after, '구성', '현금영수증 매출'), 200);
  assert.equal(cell(after, '구성', '기타 매출'), 100);
});

test('given 학원이 아닌 사업체 when 표 then 학원 검토표를 빼고, 채운 칸 수를 센다', () => {
  // given
  const other = report({ academy: false, sales: { ...report().sales, cashFromHometax: true } });
  // when / then
  assert.equal(page.sheet(other).some(p => p[0].startsWith('검토표')), false);
  assert.equal(page.headline(other), '홈택스에 적을 숫자가 모두 준비됐어요.');
  assert.match(page.headline(report()), /칸 중 \d+칸을 채웠어요/);
});

test('given 적은 글자 when 숫자로 읽기 then 쉼표는 빼고 빈칸은 null, 글자는 거절한다', () => {
  // given / when / then
  assert.equal(page.parse('1,234'), 1234);
  assert.equal(page.parse(' '), null);
  assert.equal(page.parse('0'), 0);
  assert.equal(page.parse('12.5', true), 12.5);
  assert.throws(() => page.parse('12.5'), /숫자만/);
  assert.throws(() => page.parse('열 명'), /숫자만/);
});

test('given 서버 오류 when 읽기 then 이유는 그대로, 나머지는 짧은 안내로 알린다', async () => {
  // given
  const reply = (status, text) => ({ ok: false, status, text: async () => text });
  // when / then
  await assert.rejects(page.read(reply(400, '신고할 연도를 확인해 주세요.')), /연도를 확인/);
  await assert.rejects(page.read(reply(403, '')), /다시 로그인/);
  await assert.rejects(page.read(reply(500, '<html>')), /잠시 뒤 다시/);
});

test('given 묻는 칸 when 묶음과 비교 then 빠진 칸이 없다', () => {
  // given / when / then
  assert.deepEqual(page.groups({ academy: true, typed: true }).flatMap(g => g[1]).sort(), Object.keys(page.FIELDS).sort());
});

test('given 빈 장부 when 합계를 일부만 적으면 then 안 적은 칸은 0이 아니라 빈칸이고 합계 칸을 묻는다', () => {
  // given
  const S = require('../../main/resources/static/js/status_report.js');
  const r = { academy: true, typed: true, courses: [], missing: ['totals.invoiceSales', 'totals.rent'],
    answers: { totals: { cardSales: 700 } }, sales: { total: 700, invoice: 0, card: 700, cashReceipt: 0, other: 0, cashFromHometax: true },
    income: { total: 700, tuition: 700, etc: 0 }, evidence: { total: 0, invoice: 0, taxInvoice: 0, card: 0 },
    costs: { books: 0, ads: 0, deposit: 0, rent: 0, car: 0, electric: 0, otherEvidence: 0 } };
  // when
  const cells = Object.fromEntries(S.sheet(r).flatMap(p => p[1]).map(x => [x[0], x[1]]));
  // then
  assert.equal(cells['신용카드 매출'], 700);
  assert.equal(cells['계산서 발행금액'], null);
  assert.equal(cells['수입금액'], null);
  assert.equal(cells['연간임차료'], null);
  assert.ok(S.groups(r).some(g => g[0] === '한 해 매출'));
  assert.ok(!S.groups({ academy: false, typed: true }).flatMap(g => g[1]).includes('totals.rent'));
  assert.ok(!S.groups({ academy: true, typed: false }).flatMap(g => g[1]).includes('totals.cardSales'));
});
