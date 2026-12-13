const { test, expect, request } = require('@playwright/test');
const fs = require('fs');

// 예비고1 응시 기록 → 새 응시 기록 → 틀린 문항 함께 점검(2026-12-12).
// 로컬 테스트 DB + 가명 자료만 쓴다(CI: fixtures.sql, 로컬: fixtures/pre-high-records.sql).
// 흐름: 학원에 연결된 가명 학생 계정이 3부 어법 1-1을 끝낸다 → 원장 「새 응시 기록」에 한 줄 생긴다
//   → 오답 번호를 누르면 그 문항(✘ 내 답·✔ 정답·해설)과 점검 칸이 열린다 → 이유·메모·점검 완료
//   → 학생은 예비고1 첫 화면 「내 응시 기록」에서 같은 해설과 선생님 메모를 읽기만 한다(390px, 가로 스크롤 없음).
const base = process.env.F2R_E2E_BASE_URL || 'http://localhost:8080';
const origin = { Origin: base };
const SHOTS = process.env.PRE_HIGH_RECORDS_SHOTS || '';
const GRAMMAR = '/api/naesintest/pre-high/grammar/1-1';
const EXAM = 'prehigh:p3:1-1';
const STUDENT = '가명 예비고학생';
test.describe.configure({ mode: 'serial' });
test.setTimeout(120000);

async function ok(res) {
  expect(res.ok(), await res.text()).toBeTruthy();
  const t = await res.text();
  return t ? JSON.parse(t) : null;
}
const act = async (req, body) => ok(await req.post(GRAMMAR, { data: { number: 0, choice: 0, ...body }, headers: origin }));
const noHorizontalScroll = page => page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);

let businessId, resultId, wrongNo, memo;

test.beforeAll(async () => {
  // given: 가명 학생 계정이 어법 1-1을 모두 ①로 답해 끝낸다(틀린 문항이 생긴다)
  const kid = await request.newContext({ baseURL: base, extraHTTPHeaders: origin });
  await ok(await kid.post('/api/auth/login', { data: { loginId: 'e2e_prehigh', password: 'admin1234' } }));
  let g = await act(kid, { action: 'start' });
  if (!g.item) g = await act(kid, { action: 'restart', attempt: g.id });
  const attempt = g.id;
  while (g.item) g = await act(kid, { action: 'answer', attempt, number: g.item.number, choice: 1 });
  expect(g.results.some(r => r.chosen !== r.question.answer), '모두 ①이 정답이면 틀린 문항이 없습니다').toBeTruthy();
  // 결과를 다시 열어도 같은 응시다(기록은 한 줄)
  await act(kid, { action: 'start' });
  await kid.dispose();

  const admin = await request.newContext({ baseURL: base, extraHTTPHeaders: origin });
  await ok(await admin.post('/api/auth/login', { data: { loginId: 'admin', password: 'admin1234' } }));
  const business = (await ok(await admin.get('/api/exam-results/businesses'))).find(b => b.name === '가명 점검학원');
  expect(business, '가명 점검학원이 없습니다 — e2e/unified-assistant/fixtures.sql을 넣었는지 확인').toBeTruthy();
  businessId = business.businessId;
  const mine = (await ok(await admin.get('/api/exam-results?businessId=' + businessId + '&onlyNew=false'))).results
    .filter(r => r.examCode === EXAM && r.studentName === STUDENT);
  expect(mine.length, '가명 예비고학생 응시 기록이 없습니다 — fixtures의 학원 연결을 확인').toBeGreaterThan(0);
  const latest = mine.reduce((a, b) => (a.resultId > b.resultId ? a : b));
  resultId = latest.resultId;
  wrongNo = latest.wrongItems[0].no;
  await admin.dispose();
});

test('given 예비고1 어법 응시 when 원장이 새 응시 기록에서 오답 번호를 누르면 then 내 답 ✘·정답 ✔·해설과 점검 칸이 보이고 점검이 저장된다', async ({ page }) => {
  // given
  await page.setViewportSize({ width: 1280, height: 900 });
  await ok(await page.request.post('/api/auth/login', { data: { loginId: 'admin', password: 'admin1234' }, headers: origin }));
  await page.goto('/dashboard/exam-results');
  await page.locator('#business').selectOption(String(businessId));
  await page.locator('#tabAll').click();
  const row = page.locator('#list li', { hasText: STUDENT }).filter({ hasText: '예비고1' }).first();
  await expect(row).toContainText('3부');
  await expect(row.locator('.er-progress')).toContainText('점검 0/');
  if (SHOTS) {
    fs.mkdirSync(SHOTS, { recursive: true });
    await page.screenshot({ path: SHOTS + '/pre-high-exam-results-1280.png' });
  }

  // when
  const chip = row.locator('.er-chips', { hasText: '오답' }).locator('a.er-chip').first();
  wrongNo = (await chip.textContent()).trim();
  await chip.click();

  // then
  await expect(page).toHaveURL(new RegExp('/dashboard/exam-results/\\d+/review\\?businessId=' + businessId + '&q=' + wrongNo));
  const card = page.locator('.ec-focus');
  await expect(card).toHaveClass(/nt-item/);
  await expect(card).toHaveClass(/is-wrong/);
  await expect(card.locator('.nt-ans').first()).toContainText('✘ 내 답');
  await expect(card.locator('.nt-ans').nth(1)).toContainText('✔ 정답');
  await expect(card.locator('.nt-exp')).not.toBeEmpty();
  await expect(card.locator('.ec-panel')).toBeVisible();
  await expect(page.locator('#nt-again')).toHaveCount(0);
  await expect(page.locator('#nt-list')).toHaveAttribute('href', '/dashboard/exam-results');

  // when: 이유 「개념」 + 메모 + 점검 완료
  memo = '가명 메모 ' + Date.now().toString(36);
  await card.getByRole('button', { name: '개념' }).click();
  await expect(card.locator('.ec-status')).toHaveText('저장했습니다');
  await card.locator('.ec-panel textarea').fill(memo);
  await card.getByRole('button', { name: '메모 저장' }).click();
  await expect(card.locator('.ec-status')).toHaveText('저장했습니다');
  await card.locator('[data-ec-done]').click();
  await expect(card.locator('[data-ec-done]')).toHaveAttribute('aria-pressed', 'true');
  await expect(page.locator('#ec-progress')).toContainText('점검 1/');
  if (SHOTS) await page.screenshot({ path: SHOTS + '/pre-high-staff-review-1280.png' });
});

test('given 선생님 점검 when 학생이 390px 휴대폰에서 내 응시 기록을 열면 then 같은 문항 해설과 메모를 읽기만 하고 가로 스크롤이 없다', async ({ browser }) => {
  // given
  const ctx = await browser.newContext({ baseURL: base, viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true });
  const page = await ctx.newPage();
  await ok(await page.request.post('/api/auth/login', { data: { loginId: 'e2e_prehigh', password: 'admin1234' }, headers: origin }));

  // when: 예비고1 첫 화면 「내 응시 기록」
  await page.goto('/naesintest/pre-high');
  const records = page.locator('#ph-records');
  await expect(records).toBeVisible();
  const link = records.locator('a[href="/naesintest/pre-high/records/' + resultId + '"]');
  await expect(link).toContainText('틀린 문항');
  expect(await noHorizontalScroll(page)).toBeTruthy();
  if (SHOTS) await page.screenshot({ path: SHOTS + '/pre-high-records-list-390.png' });
  await page.goto('/naesintest/pre-high/records/' + resultId + '?q=' + wrongNo);

  // then
  const card = page.locator('.ec-focus');
  await expect(card).toBeVisible();
  await expect(card.locator('.nt-ans').first()).toContainText('✘ 내 답');
  await expect(card.locator('.ec-note')).toContainText(memo);
  await expect(card.locator('.ec-note')).toContainText('개념');
  await expect(card.locator('textarea, [data-ec-reason]')).toHaveCount(0);
  await expect(page.locator('#nt-again')).toHaveCount(0);
  expect(await noHorizontalScroll(page)).toBeTruthy();
  if (SHOTS) await page.screenshot({ path: SHOTS + '/pre-high-record-review-390.png' });

  // then: 다른 사람 기록은 열리지 않는다(해설 API 404)
  const other = await request.newContext({ baseURL: base, extraHTTPHeaders: origin });
  await ok(await other.post('/api/auth/login', { data: { loginId: 'student', password: 'admin1234' } }));
  expect((await other.get('/api/naesintest/pre-high/records/' + resultId + '/review')).status()).toBe(404);
  await other.dispose();
  await ctx.close();
});
