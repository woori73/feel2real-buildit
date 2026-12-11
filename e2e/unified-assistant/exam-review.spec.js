const { test, expect, request } = require('@playwright/test');
const fs = require('fs');

// 틀린 문항 함께 점검(2026-12-11). 로컬 테스트 DB + 가명 사업체·가명 재원생만 쓴다(CI: fixtures.sql, 로컬: fixtures/exam-review.sql).
// 흐름: 원장이 코드 발급·iBT 배정 → 학생 앱이 1~100번 일부만 답하고 제출(101~120 무응답)
//   → 원장이 새 응시 기록에서 오답 번호를 눌러 그 문항으로 이동 → 이유·메모 저장·점검 완료 → 목록 「점검 1/N」
//   → 학생 앱 해설에서 같은 문항으로 바로 가서 선생님 메모를 읽기만 한다.
const base = process.env.F2R_E2E_BASE_URL || 'http://localhost:8080';
const origin = { Origin: base };
const EXAM = 'TP-PRACTICE-2026-SET09';
const SHOTS = process.env.EXAM_REVIEW_SHOTS || '';
test.describe.configure({ mode: 'serial' });

async function ok(res) {
  expect(res.ok(), await res.text()).toBeTruthy();
  const t = await res.text();
  return t ? JSON.parse(t) : null;
}

let businessId, studentId, code, attemptId, firstWrongNo, memo;

test.beforeAll(async () => {
  // given: 원장 로그인, 가명 사업체·학생 찾기, 코드 발급·배정
  const admin = await request.newContext({ baseURL: base, extraHTTPHeaders: origin });
  await ok(await admin.post('/api/auth/login', { data: { loginId: 'admin', password: 'admin1234' } }));
  // CI는 fixtures.sql, 로컬은 fixtures/exam-review.sql로 넣은 가명 자료. 없으면 무엇이 빠졌는지 바로 알린다.
  const business = (await ok(await admin.get('/api/exam-results/businesses'))).find(b => b.name === '가명 점검학원');
  expect(business, '가명 점검학원 사업체가 없습니다 — e2e/unified-assistant/fixtures.sql을 넣었는지 확인').toBeTruthy();
  businessId = business.businessId;
  const student = (await ok(await admin.get('/api/admin/easy/student-app/students?businessId=' + businessId)))
    .find(s => s.name === '가명 점검학생');
  expect(student, '가명 점검학생이 없습니다 — e2e/unified-assistant/fixtures.sql을 넣었는지 확인').toBeTruthy();
  studentId = student.studentId;
  code = (await ok(await admin.post('/api/admin/easy/student-app/students/' + studentId + '/code?businessId=' + businessId))).code;
  await ok(await admin.post('/api/admin/easy/student-app/students/' + studentId + '/assignments?businessId=' + businessId, { data: { examCode: EXAM } }));

  // 학생 앱: 시작 → 1~100번 객관식만 「A」로 답하고 제출(101~120 무응답)
  const kid = await request.newContext({ baseURL: base, extraHTTPHeaders: origin });
  await ok(await kid.post('/api/naesintest/app/login', { data: { code } }));
  const run = await ok(await kid.post('/api/naesintest/app/attempts', { data: { examCode: EXAM } }));
  attemptId = run.attemptId;
  const answers = run.questions.filter(q => q.autoScore && q.choices && q.choices.length && q.orderNo <= 100)
    .map(q => ({ questionId: q.questionId, answerText: 'A' }));
  await ok(await kid.post('/api/naesintest/app/attempts/' + attemptId + '/submit', { data: { answers } }));
  await admin.dispose();
  await kid.dispose();
});

test('given 새 응시 기록 when 오답 번호를 누르고 이유·메모를 저장하면 then 그 문항에서 점검되고 목록 진행이 늘어난다', async ({ page }) => {
  // given
  await page.setViewportSize({ width: 1280, height: 900 });
  await ok(await page.request.post('/api/auth/login', { data: { loginId: 'admin', password: 'admin1234' }, headers: origin }));
  await page.goto('/dashboard/exam-results');
  await page.locator('#business').selectOption(String(businessId));
  await page.locator('#tabAll').click();
  const row = page.locator('#list li', { hasText: '가명 점검학생' }).first();
  await expect(row.locator('.er-chips', { hasText: '무응답' })).toContainText(/101(–\d+)?/);
  await expect(row.locator('.er-progress')).toContainText('점검 0/');
  if (SHOTS) await page.screenshot({ path: SHOTS + '/exam-results-desktop.png', fullPage: false });

  // when: 첫 오답 번호를 누른다
  const chip = row.locator('.er-chips', { hasText: '오답' }).locator('a.er-chip').first();
  firstWrongNo = (await chip.textContent()).trim();
  await chip.click();

  // then: 그 문항이 강조되고 학생 답(✘)·정답(✔)·해설과 점검 칸이 보인다
  await expect(page).toHaveURL(new RegExp('/dashboard/exam-results/\\d+/review\\?businessId=' + businessId + '&q=' + firstWrongNo));
  const card = page.locator('.ec-focus');
  await expect(card).toBeVisible();
  await expect(card.locator('.opt.sel')).toContainText('정답');
  await expect(card.locator('.ec-panel')).toBeVisible();
  await expect(page.locator('#ec-bar')).toContainText(firstWrongNo + '번');

  // when: 이유 「개념」 + 메모 저장 + 점검 완료
  memo = '가명 메모 ' + Date.now().toString(36);
  await card.getByRole('button', { name: '개념' }).click();
  await expect(card.locator('.ec-status')).toHaveText('저장했습니다');
  await card.locator('.ec-panel textarea').fill(memo);
  await card.getByRole('button', { name: '메모 저장' }).click();
  await expect(card.locator('.ec-status')).toHaveText('저장했습니다');
  await card.locator('[data-ec-done]').click();
  await expect(card.locator('[data-ec-done]')).toHaveAttribute('aria-pressed', 'true');
  await expect(page.locator('#ec-progress')).toContainText('점검 1/');
  if (SHOTS) await card.screenshot({ path: SHOTS + '/exam-review-item-desktop.png' });

  // then: 무응답 문항은 이유가 무응답으로 미리 골라져 있다
  await page.locator('.ec-chips .ec-chip.is-blank').first().click();
  await expect(page.locator('.ec-focus [data-ec-reason="BLANK"]')).toHaveAttribute('aria-pressed', 'true');

  // then: 목록에 진행이 남는다
  await page.goto('/dashboard/exam-results');
  await page.locator('#business').selectOption(String(businessId));
  await page.locator('#tabAll').click();
  await expect(page.locator('#list li', { hasText: '가명 점검학생' }).first().locator('.er-progress')).toContainText('점검 1/');
});

test('given 강사 메모 when 학생 앱 해설에서 그 문항 번호로 열면 then 그 문항으로 바로 가고 메모를 읽기만 한다', async ({ browser }) => {
  // given
  const ctx = await browser.newContext({ baseURL: base, viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true });
  const page = await ctx.newPage();
  await ok(await page.request.post('/api/naesintest/app/login', { data: { code }, headers: origin }));
  // when
  await page.goto('/naesintest/app/tp-review?attempt=' + attemptId + '&q=' + firstWrongNo);
  // then
  const card = page.locator('.ec-focus');
  await expect(card).toBeVisible();
  await expect(card.locator('.ec-note')).toContainText(memo);
  await expect(card.locator('.ec-note')).toContainText('개념');
  await expect(card.locator('textarea, [data-ec-reason]')).toHaveCount(0);
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
  if (SHOTS) {
    fs.mkdirSync(SHOTS, { recursive: true });
    await page.screenshot({ path: SHOTS + '/student-review-390.png' });
  }
  await ctx.close();
});

test('given 내신 응시 when 오답 번호로 함께 점검을 열면 then 내신 해설 화면에서 그 문항에 점검 칸이 붙는다', async ({ page }) => {
  // given: 내신 회차를 배정하고 앞 5문항만 답해 제출
  const admin = await request.newContext({ baseURL: base, extraHTTPHeaders: origin });
  await ok(await admin.post('/api/auth/login', { data: { loginId: 'admin', password: 'admin1234' } }));
  const naesin = (await ok(await admin.get('/api/admin/easy/student-app/exams?businessId=' + businessId))).find(e => e.kind === 'NAESIN');
  await ok(await admin.post('/api/admin/easy/student-app/students/' + studentId + '/assignments?businessId=' + businessId, { data: { examCode: naesin.examCode } }));
  const kid = await request.newContext({ baseURL: base, extraHTTPHeaders: origin });
  await ok(await kid.post('/api/naesintest/app/login', { data: { code } }));
  const run = await ok(await kid.post('/api/naesintest/app/attempts', { data: { examCode: naesin.examCode } }));
  const answers = run.questions.filter(q => q.autoScore && q.choices && q.choices.length).slice(0, 5)
    .map(q => ({ questionId: q.questionId, answerText: 'A' }));
  await ok(await kid.post('/api/naesintest/app/attempts/' + run.attemptId + '/submit', { data: { answers } }));
  const result = (await ok(await admin.get('/api/exam-results?businessId=' + businessId + '&onlyNew=false')))
    .results.find(r => r.examCode === naesin.examCode);
  const no = result.wrongItems[0].no;
  await admin.dispose();
  await kid.dispose();

  // when
  await page.setViewportSize({ width: 390, height: 844 });
  await ok(await page.request.post('/api/auth/login', { data: { loginId: 'admin', password: 'admin1234' }, headers: origin }));
  await page.goto('/dashboard/exam-results/' + result.resultId + '/review?businessId=' + businessId + '&q=' + no);

  // then
  const card = page.locator('.ec-focus');
  await expect(card).toHaveClass(/nt-item/);
  await expect(card.locator('.ec-panel')).toBeVisible();
  await expect(page.locator('#nt-again')).toHaveCount(0);
  await expect(page.locator('#nt-list')).toHaveAttribute('href', '/dashboard/exam-results');
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
  if (SHOTS) await page.screenshot({ path: SHOTS + '/staff-review-naesin-390.png' });
});
