const { test, expect } = require('@playwright/test');

// 학생 코디 「내 시험」: 배정된 TestPrep 세트·디지털 모의고사 목록과 틀린 문제 묻기. 합성 응답만 쓴다(실제 학생 자료·AI 호출 없음).
const origin = process.env.F2R_E2E_BASE_URL || 'http://localhost:8080';
const shots = process.env.F2R_E2E_SHOT_DIR;
// 서비스 워커가 화면 이동을 가로채면 아래 합성 응답(page.route)이 적용되지 않으므로 끈다.
test.use({ serviceWorkers: 'block', baseURL: origin, viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true });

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

// 「내 시험」은 더보기 안에 있다(홈은 지금 할 것 하나만).
async function openMenu(page, name) {
  await page.locator('.sc-tab[data-go="more"]').click();
  await page.locator('.sc-tile[data-go="' + name + '"]').click();
}
const openExams = page => openMenu(page, 'study');

test('given 배정된 iBT 세트와 제출한 TOEIC 세트 when 학생 코디를 열면 then 내 시험 목록과 틀린 문제 묻기가 보인다', async ({ page }) => {
  // given
  const asked = []; const started = [];
  await mockApi(page, asked, started);

  // when
  await page.goto('/student');
  await expect(page.locator('#scNowExam')).toHaveText('2학년 디지털 모의고사 2회'); // 배정된 시험은 홈에서 먼저 권한다
  await openExams(page);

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
  await page.goto('/student');
  await expect(page.locator('#scExams li')).toHaveCount(3);
  await page.waitForLoadState('networkidle');
  await openExams(page);

  // when
  await page.locator('#scExams li').first().getByRole('button', { name: '시험 보기' }).click();

  // then
  await expect(page).toHaveURL(/\/naesintest\/app\/tp-run\?attempt=77/);
  expect(started[0]).toEqual({ examCode: 'IBT-SET-07' });
});

test('영어 한 과목만 배정된 학생이 홈에서 제출하고 틀린 7번을 다시 연다', async ({ page }) => {
  await mockApi(page, [], []);
  const questions = [2, 7].map(n => ({ questionId: n + 100, orderNo: n, prompt: 'English sample ' + n,
    choices: ['one','two'], choiceIds: ['A','B'], autoScore: true, points: 1 }));
  const exam = { assignmentId: 12, examCode: 'TEST-EN', title: '영어 연습', kind: 'NAESIN', available: true,
    questionCount: 2, versionHash: 'synthetic-only' };
  const attempt = { ...exam, attemptId: 77, status: 'IN_PROGRESS', questions, savedAnswers: {}, remainingSec: 600, timeLimitSec: 600 };
  let submitted = false, count = 0;
  await page.route('**/api/naesintest/app/me', r => r.fulfill({ json: { exams: [exam], results: [] } }));
  await page.route('**/api/naesintest/app/attempts**', r => {
    const path = new URL(r.request().url()).pathname;
    if (path.endsWith('/attempts') && r.request().method() === 'POST') {
      expect(r.request().postDataJSON()).toEqual({ assignmentId: 12 });
      return r.fulfill({ json: { kind: 'NAESIN', attemptId: 77 } });
    }
    if (path.endsWith('/attempts')) return r.fulfill({ json: [] });
    if (path.endsWith('/77')) return r.fulfill({ json: attempt });
    if (path.endsWith('/answers')) return r.fulfill({ status: 204 });
    if (path.endsWith('/77/submit')) {
      expect(r.request().postDataJSON().answers.map(a => a.answerText)).toEqual(['A','B']);
      submitted = true; count++;
      return r.fulfill({ json: { score: 1 } });
    }
    if (submitted && path.endsWith('/77/review')) return r.fulfill({ json: {
      ...exam, examTitle: exam.title, attemptId: 77, score: 1, maxScore: 2,
      items: questions.map((q,i) => ({ ...q, isCorrect: !i, yourAnswer: i ? 'B' : 'A',
        correctAnswer: 'A', explanation: 'Synthetic key ' + q.orderNo }))
    } });
    return r.fulfill({ status: 403 });
  });
  await page.goto('/student');
  await openExams(page);
  // 자기 학원 주소가 내려오지 않으면 다른 학원으로 보내지 않고 버튼을 숨긴다.
  await expect(page.locator('#scAcademyUrl')).toBeHidden();
  await expect(page.locator('#scExams li')).toHaveCount(1);
  await page.locator('#scExams').getByRole('button', { name: '시험 보기' }).click();
  await expect(page).toHaveURL(/app\/run\?attempt=77/);
  await expect(page.locator('#paper')).not.toContainText('Synthetic key');
  await page.locator('[data-pick="A"]').click();
  await page.locator('#nt-next').click();
  await page.locator('[data-pick="B"]').click();
  await page.locator('#nt-omr-toggle').click();
  await page.locator('#nt-submit').click();
  await page.locator('#nt-confirm-ok').click();
  await expect(page.locator('[data-order="7"]')).toContainText('Synthetic key 7');
  await page.goto('/naesintest/app/review?attempt=77&q=7');
  await expect(page.locator('[data-order="7"]')).toContainText('Synthetic key 7');
  await expect(page.locator('article[data-order="2"]')).toHaveCount(0);
  expect(count).toBe(1);
});

test('새 버전이 있어도 대기 중인 문항 질문을 중단하거나 다시 보내지 않는다', async ({ page }) => {
  await mockApi(page, [], []);
  let release, calls = 0;
  const waiting = new Promise(resolve => { release = resolve; });
  await page.route('**/api/naesintest/app/codi/ask', async r => {
    calls++;
    await waiting;
    await r.fulfill({ json: explanation });
  });
  await page.goto('/student?attempt=41&q=3');
  await expect.poll(() => calls).toBe(1);
  await expect(page).toHaveURL(/\/student$/);
  await page.route('**/student', r => r.request().isNavigationRequest() ? r.fallback()
    : r.fulfill({ contentType:'text/html', body:'<script src="/js/student_codi.js?v=future"></script>' }));
  await page.evaluate(() => document.dispatchEvent(new Event('visibilitychange')));
  const update = page.locator('#scUpdate');
  await expect(update).toBeVisible();
  await expect(update).toBeDisabled();
  release();
  await expect(update).toBeEnabled();
  await update.click();
  await expect(page.locator('#scHome')).toBeVisible();
  expect(calls).toBe(1);
});

test('설치 주소와 아이콘을 확인하고 시험 목록 조회가 끊기면 새로 불러온다', async ({page}) => {
  await mockApi(page, [], []);
  await page.route('**/api/naesintest/app/me', r => r.fulfill({ status: 503 }), { times: 1 });
  await page.goto('/student');
  const manifest = await page.locator('link[rel="manifest"]').getAttribute('href');
  expect(manifest).toBe('/manifest-student.json');
  const data = await (await page.request.get(manifest)).json();
  expect(data.start_url).toBe('/student');
  expect(data.display).toBe('standalone');
  for (const icon of data.icons) {
    expect(icon.src).toMatch(/^\/img\/pwa\//);
    expect((await page.request.get(icon.src)).ok()).toBeTruthy();
  }
  await openExams(page);
  await page.getByRole('button',{name:'다시 불러오기'}).click();
  await expect(page.locator('#scExams li')).toHaveCount(3);
});

test('given 다른 학원 학생 when 홈을 열면 then 자기 학원 홈페이지로 연결된다', async ({ page }) => {
  await mockApi(page, [], []);
  await page.route('**/api/naesintest/app/codi/home', r => r.fulfill({ json: { ...home, academyUrl: 'https://other.feel2real.co.kr/' } }));
  await page.goto('/student');
  await openExams(page);
  await expect(page.getByRole('link', { name: '학원 홈페이지' })).toHaveAttribute('href', 'https://other.feel2real.co.kr/');
});

test('given 목록 조회 실패 when 다시 불러오기를 연달아 누르면 then 시험이 한 번씩만 보인다', async ({ page }) => {
  await mockApi(page, [], []);
  let calls = 0;
  await page.route('**/api/naesintest/app/me', async r => {
    if (++calls === 1) return r.fulfill({ status: 503 });
    await new Promise(done => setTimeout(done, 300));
    return r.fulfill({ json: me });
  });
  await page.goto('/student');
  await openExams(page);
  // 같은 버튼을 화면이 바뀌기 전에 두 번 누른 경우
  await page.getByRole('button', { name: '다시 불러오기' }).evaluate(b => { b.click(); b.click(); });
  await expect(page.locator('#scExams li')).toHaveCount(3);
  await page.waitForTimeout(600);
  await expect(page.locator('#scExams li')).toHaveCount(3);
  expect(calls).toBe(3);
});

test('학생 앱은 주소와 저장소에 승인 표시가 있어도 공식 연결 없이 공유하지 않는다', async ({page}) => {
  await mockApi(page, [], []);
  await page.addInitScript(() => localStorage.setItem('shareApproved','true'));
  await page.goto('/student?share=on');
  await page.locator('[data-go="more"]').click();
  const panel = page.locator('#scShare');
  await panel.locator('summary').click();
  await expect(panel.getByRole('status')).toContainText('미연결 · 공유 꺼짐 · 전송 대상 없음');
  await expect(panel.locator('button:disabled')).toHaveCount(4);
});

for (const how of ['종료', '연결 단절']) test('가상 연습실 승인·일시정지·재승인과 ' + how, async ({page}) => {
  const requests = [];
  const html = await (await page.request.get('/student')).text();
  const panel = html.match(/<details [^>]*id="scShare"[\s\S]*?<\/details>/)[0];
  await page.route('**/*', route => {
    const url = route.request().url();
    if (url === origin + '/synthetic-demo') return route.fulfill({contentType:'text/html; charset=utf-8',body:panel});
    if (url === origin + '/js/student_share.js') return route.continue();
    requests.push(url);
    return route.abort();
  });
  await page.clock.install();
  await page.goto('/synthetic-demo');
  await page.evaluate(async () => {
    const {mountShare} = await import('/js/student_share.js');
    const binding = Object.freeze({student:'fake',device:'mock',app:'demo',session:'one'});
    window.events = [];
    mountShare(document.querySelector('details'), {
      binding, isApprovedDemo: b => b === binding,
      onInvalidated: fn => window.disconnect = fn,
      requestPhoneApproval: (b,generation) => new Promise(resolve => {
        window.approve = () => resolve({binding:b,generation,phoneConfirmed:true});
      }),
      pause: () => window.events.push('pause'), stop: () => window.events.push('stop')
    });
  });
  await page.locator('summary').click();
  const status = page.getByRole('status');
  const click = name => page.getByRole('button',{name,exact:true}).click();
  await click('공유 시작');
  await expect(status).toContainText('승인 대기');
  await page.evaluate(() => window.approve());
  await page.clock.fastForward(121000);
  await expect(status).toContainText('공유 중 · 읽기 전용 · 전송 대상은 공식 코디 앱');
  await click('일시정지');
  await page.clock.fastForward(121000);
  await expect(status).toContainText('일시정지 중 · 전송 대상 없음');
  await click('다시 공유');
  await expect(status).toContainText('승인 대기');
  await page.evaluate(() => window.approve());
  await expect(status).toContainText('공유 중');
  await click('일시정지');
  await click('다시 공유');
  if (how === '종료') await click('종료');
  else await page.evaluate(() => window.disconnect());
  await page.evaluate(() => window.approve());
  await expect(status).toContainText('연결 종료');
  expect(await page.evaluate(() => window.events)).toEqual(['pause','pause','stop']);
  expect(requests).toEqual([]);
});

test('given 폭 320px 휴대폰 when 시험 버튼까지 화면을 옮기면 then 하단 메뉴가 버튼을 가리지 않는다', async ({ page }) => {
  // given
  await page.setViewportSize({ width: 320, height: 780 });
  await mockApi(page, [], []);
  await page.goto('/student');
  await expect(page.locator('#scExams li')).toHaveCount(3);
  // when / then: 목록의 모든 버튼과 「정리해 줘」
  for (const [name, selector] of [['study', '#scExams li button'], ['daylog', '#scDayLogSend']]) {
    await openMenu(page, name);
    await expect(page.locator(selector).first()).toBeVisible();
    const covered = await page.evaluate(sel => [...document.querySelectorAll(sel)].filter(e => {
      scrollTo(0, 0);
      e.scrollIntoView({ behavior: 'instant', block: 'end' });
      const r = e.getBoundingClientRect();
      return !e.contains(document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2));
    }).length, selector);
    expect(covered).toBe(0);
  }
});
