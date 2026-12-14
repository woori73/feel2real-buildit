const { test, expect } = require('@playwright/test');

// 학생 코디 「내 시험」: 배정된 TestPrep 세트·디지털 모의고사 목록과 틀린 문제 묻기. 합성 응답만 쓴다(실제 학생 자료·AI 호출 없음).
const origin = process.env.F2R_E2E_BASE_URL || 'http://localhost:8080';
const shots = process.env.F2R_E2E_SHOT_DIR;
test.use({ baseURL: origin, viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true });

const home = {
  brand: 'F2R 학원 전용 코디', callName: '하늘', grade: 2, consented: true, usageNotice: '', ideaNotice: '',
  nickname: null, creditOk: false, betaOk: false, promoOk: false, examTitle: '', examDate: null, daysLeft: null,
  dailyLimit: 60, usedToday: 0, cards: [], candidates: [], credits: {}, assistants: []
};
const me = {
  exams: [
    { examCode: 'IBT-SET-07', title: 'iBT Reading Set 07', kind: 'PRACTICE', questionCount: 10, attempts: 0, available: true },
    { examCode: 'NS-MOCK-02', title: '2학년 디지털 모의고사 2회', kind: 'NAESIN', questionCount: 25, attempts: 0,
      assignmentId: 12, available: true }
  ],
  results: [
    { attemptId: 41, examTitle: 'TOEIC Part 5 세트 03', kind: 'TOEIC', score: 7, maxScore: 10, correctCount: 7, totalCount: 10 }
  ]
};
const explanation = {
  text: '3번은 빈칸 뒤에 완전한 문장이 와서 관계대명사 which가 아니라 관계부사 where가 맞아. 너는 which를 골랐어. '
    + '선생님 메모: 「선행사가 장소일 때 뒤 문장 구조 먼저 확인」. 비슷한 문제 두 개 더 풀어 볼까?',
  usedToday: 1, dailyLimit: 60,
  cards: [{ type: 'STUDENT_LINKS', summary: 'TOEIC Part 5 세트 03 · 3번 해설',
    links: [{ label: '해설 보기', url: '/naesintest/app/tp-review?attempt=41&q=3' }] }]
};

async function mockApi(page, asked, started) {
  await page.route('**/*', route => new URL(route.request().url()).origin === origin ? route.continue() : route.abort());
  await page.route('**/api/naesintest/app/me', route => route.fulfill({ contentType: 'application/json', body: JSON.stringify(me) }));
  await page.route('**/api/naesintest/app/attempts', route => {
    started.push(route.request().postDataJSON());
    return route.fulfill({ contentType: 'application/json', body: JSON.stringify({ attemptId: 77, kind: 'PRACTICE' }) });
  });
  await page.route('**/naesintest/app/tp-run**', route => route.fulfill({ contentType: 'text/html', body: '<h1>run</h1>' }));
  await page.route('**/api/naesintest/app/codi/**', route => {
    const path = new URL(route.request().url()).pathname.replace('/api/naesintest/app/codi', '');
    const json = body => route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) });
    if (path === '/home') return json(home);
    if (path === '/events') return route.fulfill({ status: 204 });
    if (path === '/ask') { asked.push(route.request().postData()); return json(explanation); }
    if (path === '/contributions') return json([]);
    return json({});
  });
}

test('given 배정된 iBT 세트와 제출한 TOEIC 세트 when 학생 코디를 열면 then 내 시험 목록과 틀린 문제 묻기가 보인다', async ({ page }) => {
  // given
  const asked = []; const started = [];
  await mockApi(page, asked, started);

  // when
  await page.goto('/naesintest/app/codi');

  // then
  const box = page.locator('#scExams');
  await expect(box.locator('li')).toHaveCount(3);
  await expect(box).toContainText('iBT Reading Set 07');
  await expect(box).toContainText('iBT · 10문항');
  await expect(box).toContainText('7/10점 · 7/10 정답');
  await page.locator('#scExamsBox').scrollIntoViewIfNeeded();
  if (shots) await page.screenshot({ path: shots + '/student-codi-assigned-390.png', fullPage: false });
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);

  // when
  await box.getByRole('button', { name: '틀린 문제 코디에게 묻기' }).click();

  // then
  await expect(page.locator('#scLog')).toContainText('관계부사 where');
  await expect(page.locator('#scLog').getByRole('link', { name: '해설 보기' })).toHaveAttribute('href', /tp-review\?attempt=41&q=3/);
  expect(asked.join()).toContain('TOEIC Part 5 세트 03 틀린 문제 같이 보자');
  await page.locator('#scLog li').last().scrollIntoViewIfNeeded();
  if (shots) await page.screenshot({ path: shots + '/student-codi-wrong-item-390.png', fullPage: false });
});

test('given 배정된 iBT 세트 when 시험 보기를 누르면 then 기존 tp-run 풀이 화면으로 간다', async ({ page }) => {
  // given
  const started = [];
  await mockApi(page, [], started);
  await page.goto('/naesintest/app/codi');
  await expect(page.locator('#scExams li')).toHaveCount(3);
  await page.waitForLoadState('networkidle');

  // when
  await page.locator('#scExams li').first().getByRole('button', { name: '시험 보기' }).click();

  // then
  await expect(page).toHaveURL(/\/naesintest\/app\/tp-run\?attempt=77/);
  expect(started[0]).toEqual({ examCode: 'IBT-SET-07' });
});
