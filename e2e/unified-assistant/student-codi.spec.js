const { test, expect } = require('@playwright/test');

// 학원 전용 코디(학생용) 기본 흐름. 실제 페이지(/naesintest/app/codi)에 합성 응답만 넣는다(실제 학생 자료·AI 호출 없음).
const origin = process.env.F2R_E2E_BASE_URL || 'http://localhost:8080';
test.use({ baseURL: origin, viewport: { width: 360, height: 740 }, isMobile: true, hasTouch: true });

function homeBody(consented) {
  return {
    brand: 'F2R 학원 전용 코디', callName: '하늘', grade: 2, consented,
    usageNotice: '서비스를 개선하려고 기능 사용 기록(무엇을 눌렀는지·걸린 시간)을 익명으로 모아요. 대화 내용과 사진은 모으지 않아요.',
    ideaNotice: '', nickname: null, creditOk: false, betaOk: false, promoOk: false,
    examTitle: '기말고사', examDate: '2027-01-09', daysLeft: 12, dailyLimit: 60, usedToday: 0,
    cards: consented ? [
      { kind: 'EXAM', title: '시험 D-12', body: '하늘, 기말고사 12일 남았어. 오늘은 약점인 관계대명사 5문제 + 학원 진도 복습 20분.', action: { label: '오늘 할 공부 보기', feature: 'CHIP_TODAY' } },
      { kind: 'HOMEWORK', title: '학원 숙제', body: '워크북 p.40', action: { label: '숙제 모르는 문제 찍기', feature: 'PHOTO_SOLVE' } }
    ] : [],
    candidates: [], credits: {}, assistants: []
  };
}

async function mockApi(page, events) {
  let consented = false;
  await page.route('**/*', route => new URL(route.request().url()).origin === origin ? route.continue() : route.abort());
  await page.route('**/api/naesintest/app/codi/**', async route => {
    const url = new URL(route.request().url());
    const path = url.pathname.replace('/api/naesintest/app/codi', '');
    const json = body => route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) });
    if (path === '/home') return json(homeBody(consented));
    if (path === '/consent') { consented = true; return json(homeBody(true)); }
    if (path === '/events') { events.push(route.request().postDataJSON().feature); return route.fulfill({ status: 204 }); }
    if (path === '/ask') return json({ text: '오늘은 관계대명사 5문제부터 풀자!', usedToday: 1, dailyLimit: 60 });
    if (path === '/attendance') return json({ checkIn: route.request().method() === 'POST' ? '16:05' : null, checkOut: null });
    if (path === '/records') return json({ attendance: [{ date: '2026-12-23', label: '등원', time: '15:30' }],
      gradings: [{ id: 1, date: '2026-12-23', subject: '영어 문법', material: '대명사', correct: 37, total: 50, wrong: [{ no: '3', topic: '재귀용법', reason: '강조용법과 구분' }] }] });
    if (path === '/records/coach') return json({ date: '2026-12-23', text: '재귀용법을 다시 보자.' });
    if (path.startsWith('/study-log')) return json(route.request().method() === 'GET' ? { items: [] } : { id: 1, date: '2026-12-23', learned: '관계대명사', homework: '워크북 40쪽', mine: true });
    if (path === '/contributions') return json([]);
    return json({});
  });
}

async function noHorizontalScroll(page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
}

test('given 초대 링크로 들어온 학생 when 동의하고 칩 하나를 누르면 then 먼저 알리기 카드와 답이 바로 보인다', async ({ page }) => {
  // given
  const events = [];
  await mockApi(page, events);
  await page.goto('/naesintest/app/codi');
  await expect(page.locator('h1')).toHaveText('F2R 학원 전용 코디');
  await expect(page.locator('#scConsent')).toBeVisible();
  await expect(page.locator('#scUsageNotice')).toContainText('익명');

  // when
  await page.getByLabel('만 14세 이상').check();
  await page.locator('#scConsentBtn').click();

  // then
  await expect(page.locator('#scCards li')).toHaveCount(2);
  await expect(page.locator('#scCards')).toContainText('시험 D-12');
  await page.getByRole('button', { name: '오늘 할 공부', exact: true }).click();
  await expect(page.locator('#scLog')).toContainText('오늘은 관계대명사 5문제부터 풀자!');
  await expect(page.locator('#scLimit')).toContainText('1 / 60');
  await page.getByRole('button', { name: '시험까지 며칠?' }).click();
  await expect(page.locator('#scLog')).toContainText('D-12');
  await expect.poll(() => events).toContain('CHIP_EXAM_DAYS');
  await noHorizontalScroll(page);
});

test('given 360px 화면에 글자 200% when 첫 화면을 보면 then 가로로 넘치지 않는다', async ({ page }) => {
  // given
  await mockApi(page, []);
  await page.goto('/naesintest/app/codi');
  await page.getByLabel('만 14세 이상').check();
  await page.locator('#scConsentBtn').click();
  await expect(page.locator('#scCards li')).toHaveCount(2);

  // when
  await page.evaluate(() => { document.documentElement.style.fontSize = '200%'; });
  await page.evaluate(() => document.querySelectorAll('details').forEach(d => { d.open = true; }));

  // then
  await noHorizontalScroll(page);
  await expect(page.locator('#scSteps li')).toHaveCount(5);
  await expect(page.getByRole('button', { name: '오늘 할 공부', exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: '수행평가 도와줘' })).toBeHidden();
});

test('given 처음 들어온 학생 when 시작하기를 누르고 바로 학원 탭을 열면 then 다시 열지 않아도 내용이 보인다', async ({ page }) => {
  // given
  await mockApi(page, []);
  await page.goto('/naesintest/app/codi');

  // when
  await page.getByLabel('만 14세 이상').check();
  await page.locator('#scConsentBtn').click();
  await page.locator('.sc-tab[data-go="academy"]').click();

  // then
  await expect(page.locator('#scMaterials')).toBeVisible();
  await expect(page.locator('#scCoach')).toBeVisible();
  await page.locator('.sc-tab[data-go="admissions"]').click();
  await expect(page.locator('#scAdmissions')).toBeVisible();
});

test('given 동의한 학생 when 더보기의 비서 앱 안내를 열면 then 홈의 8개 목록에서 설치 화면으로 이어진다', async ({ page }) => {
  // given
  const events = [];
  await mockApi(page, events);
  await page.goto('/naesintest/app/codi');
  await page.getByLabel('만 14세 이상').check();
  await page.locator('#scConsentBtn').click();
  await expect(page.locator('#scCards li')).toHaveCount(2);
  // when
  await page.locator('.sc-tab[data-go="more"]').click();
  await page.evaluate(() => document.querySelectorAll('details').forEach(d => { d.open = true; }));
  await page.locator('#scSteps li', { hasText: '비서 앱 설치' }).getByRole('button', { name: '열기' }).click();
  // then
  const links = page.locator('#scAssistantList a');
  await expect(links).toHaveCount(8);
  await expect(links.first()).toBeInViewport();
  await expect(links.filter({ hasText: '클로드' })).toContainText('만 18세부터');
  const popup = page.waitForEvent('popup');
  await links.filter({ hasText: '뮤즈' }).click();
  await popup;
  await expect(links.filter({ hasText: '뮤즈' })).toHaveAttribute('href', 'https://play.google.com/store/apps/details?id=com.facebook.aura');
  await expect.poll(() => events).toContain('PHONE_ASSISTANT');
  await noHorizontalScroll(page);
});

test('given 처음 화면 when 만 14세 미만을 고를 때만 then 보호자 칸이 보이고 빠뜨리면 이유를 말한다', async ({ page }) => {
  // given
  await mockApi(page, []);
  await page.goto('/naesintest/app/codi');
  await expect(page.locator('#scConsent')).toBeVisible();
  await expect(page.locator('#scGuardianRow')).toBeHidden();

  // when
  await page.getByRole('radio', { name: '만 14세 미만' }).check();
  await expect(page.locator('#scGuardianRow')).toBeVisible();
  await page.locator('#scConsentBtn').click();

  // then
  await expect(page.locator('#scStatusText')).toContainText('보호자');
  await expect(page.locator('#scRetry')).toBeHidden();
  await expect(page.locator('#scCodeLogin')).toBeHidden();
  await page.locator('#scGuardian').check();
  await page.locator('#scConsentBtn').click();
  await expect(page.locator('#scHome')).toBeVisible();
});

test('given 로그인이 풀린 학생 when 코디를 열면 then 접속 코드를 넣고 코디로 돌아온다', async ({ page }) => {
  // given
  let signedIn = false;
  await mockApi(page, []);
  await page.route('**/api/naesintest/app/codi/home', route => signedIn ? route.fallback() : route.fulfill({ status: 401 }));
  await page.route('**/api/naesintest/app/me', route => route.fulfill({ status: 401 }));
  await page.route('**/api/naesintest/app/login', route => { signedIn = true; return route.fulfill({ contentType: 'application/json', body: '{"ok":true}' }); });
  await page.goto('/naesintest/app/codi');
  await expect(page.locator('#scStatusText')).toContainText('초대 링크를 다시 눌러');
  await expect(page.locator('#scRetry')).toBeHidden();

  // when
  await page.getByRole('link', { name: '접속 코드 넣기' }).click();
  await expect(page.locator('#naInstallBtn')).toBeHidden();
  await page.locator('#naCode').fill('AB23-CD45');
  await page.getByRole('button', { name: '들어가기' }).click();

  // then
  await expect(page).toHaveURL(/\/naesintest\/app\/codi$/);
  await expect(page.locator('#scConsent')).toBeVisible();
});

test('given 처음 들어온 학생 when 설치 준비가 되면 then 맨 위 버튼 한 번으로 설치 창이 뜨고 아이콘 안내가 바뀐다', async ({ page }) => {
  // given
  await mockApi(page, []);
  await page.goto('/naesintest/app/codi');
  // when
  await page.evaluate(() => {
    const e = new Event('beforeinstallprompt', { cancelable: true });
    e.prompt = () => { window.prompted = true; };
    e.userChoice = Promise.resolve({ outcome: 'accepted' });
    window.dispatchEvent(e);
  });
  await page.getByRole('button', { name: '바탕화면에 아이콘 만들기' }).click();
  await page.evaluate(() => window.dispatchEvent(new Event('appinstalled')));
  // then
  expect(await page.evaluate(() => window.prompted)).toBe(true);
  await expect(page.locator('#scInstallText')).toContainText('아이콘을 만들었어');
  await noHorizontalScroll(page);
});

test('given 아이폰으로 링크를 연 학생 when 화면이 열리면 then 아이콘이 학생 링크로 열리게 바뀌고 주소에는 열쇠가 남지 않는다', async ({ page }) => {
  // given
  const key = 'B'.repeat(43);
  await mockApi(page, []);
  // when
  await page.goto('/naesintest/app/codi#i=' + key);
  // then
  await expect(page.locator('link[rel="manifest"]')).toHaveAttribute('href', '/s/' + key + '.webmanifest');
  expect(page.url()).not.toContain(key);
});

test('given 학원에 온 학생 when 「등원」을 누르면 then 시각이 보이고 다시 누를 수 없다', async ({ page }) => {
  // given
  await mockApi(page, []);
  page.on('dialog', d => d.accept());
  await page.goto('/naesintest/app/codi');
  await page.getByLabel('만 14세 이상').check();
  await page.locator('#scConsentBtn').click();
  // when
  await page.getByRole('button', { name: '등원', exact: true }).click();
  // then
  await expect(page.locator('#scAttendanceText')).toContainText('등원 16:05');
  await expect(page.getByRole('button', { name: '등원', exact: true })).toBeDisabled();
  await noHorizontalScroll(page);
});

test('given 수업을 마친 학생 when 배운 것과 숙제를 적어 보내면 then 정리했다고 알려 주고 고칠 수 있다', async ({ page }) => {
  // given
  await mockApi(page, []);
  await page.goto('/naesintest/app/codi');
  await page.getByLabel('만 14세 이상').check();
  await page.locator('#scConsentBtn').click();
  // when
  await page.getByLabel('오늘 배운 것과 숙제').fill('관계대명사 배웠고 숙제는 워크북 40쪽');
  await page.getByRole('button', { name: '정리해 줘' }).click();
  // then
  await expect(page.locator('#scDayLogDone')).toContainText('정리해서 저장했어');
  await expect(page.locator('#scDayLogHomework')).toHaveValue('워크북 40쪽');
  await page.getByRole('button', { name: '고쳐서 저장' }).click();
  await expect(page.locator('#scDayLogDone')).toContainText('고쳐서 저장했어');
  await noHorizontalScroll(page);
});

test('given 학원에서 채점한 학생 when 기록을 열고 알려 달라고 하면 then 오답·출결이 보이고 코디가 말해 준다', async ({ page }) => {
  // given
  await mockApi(page, []);
  await page.goto('/naesintest/app/codi');
  await page.getByLabel('만 14세 이상').check();
  await page.locator('#scConsentBtn').click();
  // when
  await page.locator('#scGradingBox > summary').click();
  await page.locator('.sc-graded > summary').click();
  await page.locator('#scAttendBox > summary').click();
  await page.locator('#scTalk').click();
  // then
  await expect(page.locator('#scGradingList')).toContainText('강조용법과 구분');
  await expect(page.locator('#scAttendList')).toContainText('2026-12-23 등원 15:30');
  await expect(page.locator('#scTalkText')).toHaveText('재귀용법을 다시 보자.');
  await noHorizontalScroll(page);
});

for (const [how, off, others, expected] of [['알림을 켠 적 없는', false, false, 1], ['스스로 끈', true, false, 0], ['다른 학생이 켠 휴대폰을 쓰는', false, true, 0]])
test('given ' + how + ' 학생 when 「등원」을 누르면 then 알림 등록은 ' + expected + '번이고 등원은 그대로 된다', async ({ page }) => {
  // given: 알림을 지원하고 아직 허용을 묻지 않은 휴대폰
  await page.addInitScript(([off, others]) => {
    if (off) localStorage.setItem('scPushOff', '1');
    const sub = { endpoint: 'https://fcm.googleapis.com/x', unsubscribe: async () => true };
    let now = others ? sub : null;
    const reg = { addEventListener() {}, update: async () => {}, pushManager: { getSubscription: async () => now, subscribe: async () => (now = sub) } };
    window.asked = 0;
    window.PushManager = window.PushManager || class {};
    window.Notification = class { static permission = 'default'; static async requestPermission() { window.asked++; return (Notification.permission = 'granted'); } };
    Object.defineProperty(navigator, 'serviceWorker', { value: { ready: Promise.resolve(reg), getRegistration: async () => reg, register: async () => reg, addEventListener() {} } });
  }, [off, others]);
  await mockApi(page, []);
  const saved = [];
  await page.route('**/api/naesintest/app/codi/push**', route => {
    const path = new URL(route.request().url()).pathname.split('/codi')[1];
    if (path === '/push' && route.request().method() === 'POST') saved.push(1);
    return route.fulfill({ json: path === '/push/key' ? { key: 'BAAA' } : { mine: saved.length > 0, on: true } });
  });
  page.on('dialog', d => d.accept());
  await page.goto('/naesintest/app/codi');
  await page.getByLabel('만 14세 이상').check();
  await page.locator('#scConsentBtn').click();
  await expect(page.locator('#scPush')).toBeVisible();
  // when
  await page.locator('[data-attendance="CHECK_IN"]').click();
  // then
  await expect(page.locator('#scAttendanceText')).toContainText('16:05');
  await expect.poll(() => saved.length).toBe(expected);
  expect(await page.evaluate(() => window.asked)).toBe(off ? 0 : 1);
});

for (const ok of [true, false]) test('given 로그인이 없는 아이콘 화면 when ' + (ok ? '받은' : '지난') + ' 학생 링크를 붙여 넣으면 then ' + (ok ? '코디로 들어간다' : '새 링크를 받으라고 알린다'), async ({ page }) => {
  // given
  const key = 'C'.repeat(43);
  await mockApi(page, []);
  await page.route('**/api/naesintest/app/me', route => route.fulfill({ status: 401 }));
  await page.route('**/s/*', route => route.fulfill(route.request().method() === 'POST'
    ? { status: 303, headers: { location: ok ? '/naesintest/app/codi' : '/s/expired' } } : { status: 200, body: 'expired' }));
  await page.goto('/naesintest/app');
  // when
  await page.locator('#naCode').fill('https://feel2real.co.kr/s/' + key);
  await page.getByRole('button', { name: '들어가기' }).click();
  // then
  if (ok) await expect(page).toHaveURL(/\/naesintest\/app\/codi$/);
  else await expect(page.locator('#naStatus')).toContainText('새 링크');
});

for (const [name, path, code] of [['코드가 든 예전 링크', '/naesintest/app#code=AB23CD45', false], ['코드 직접 입력', '/naesintest/app', true],
  ['시험을 마치고 돌아온 화면', '/naesintest/app', false], ['시험만 보기', '/naesintest/app?exams=1', false]]) {
  test('given ' + name + ' when 로그인되어 있으면 then ' + (path.includes('exams') ? '시험 목록이' : '학생 코디가') + ' 열린다', async ({ page }) => {
    // given
    let signedIn = !code;
    await mockApi(page, []);
    await page.route('**/api/naesintest/app/login', route => { signedIn = true; return route.fulfill({ contentType: 'application/json', body: '{"ok":true}' }); });
    await page.route('**/api/naesintest/app/me', route => signedIn
      ? route.fulfill({ contentType: 'application/json', body: '{"studentName":"가명","exams":[],"results":[]}' }) : route.fulfill({ status: 401 }));
    // when
    await page.goto(path);
    if (code) {
      await page.locator('#naCode').fill('AB23CD45');
      await page.getByRole('button', { name: '들어가기' }).click();
    }
    // then
    if (path.includes('exams')) await expect(page.locator('#naExams')).toBeVisible();
    else {
      await expect(page).toHaveURL(/\/naesintest\/app\/codi$/);
      await expect(page.locator('#scConsent')).toBeVisible();
    }
  });
}
