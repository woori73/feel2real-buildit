// 코디 화면 통일(원장 2026-12-11: 「기능 나열이라 쓸 수 없다」). 390px 휴대폰, 가명 자료만.
// 각 상태를 만들고 CODI_UI_SHOTS=before|after 이면 docs/codi/ui-unify/<phase>/ 에 찍는다.
const { test, expect } = require('@playwright/test');
const { open, say, choose } = require('./codi-agent-fixture.cjs');
const { shot, android, phase } = require('./codi-ui-shots.cjs');

test.use({ isMobile: true, hasTouch: true });
const W = 390, H = 844;
const room = '03bfd18c-7d0e-4b91-b8be-4b68d2f694ea';
const after = phase !== 'before';
// 카드마다 행동 단추는 두 개까지(학생 고르기 같은 선택지 줄은 행동 단추가 아니다).
async function expectTwoActionsAtMost(page) {
  const counts = await page.locator('.codi-work-card, .codi-view-card, .codi-vault-offer').evaluateAll(cards => cards.map(card =>
    [...card.querySelectorAll(':scope > button, :scope > div > button')].filter(b => !/^SELECT_/.test(b.dataset.action || '') && b.offsetParent).length));
  for (const count of counts) expect(count).toBeLessThanOrEqual(2);
}

test('01 첫 화면 · 02 첨부 · 03 첨부 미리보기', async ({ page }) => {
  await open(page, { width: W, height: H, academyName: '가명 새싹학원' });
  await shot(page, '01-chat-empty');
  if (after) {
    // 대화 한 화면: 위쪽은 메뉴·이름·초대(원장 결정 12-08), 첫 화면에 기능 타일 없음, 입력창은 첨부·마이크·음성 대화·보내기
    await expect(page.locator('.codi-bar > button:visible')).toHaveCount(2);
    await expect(page.locator('.codi-bar').getByRole('button', { name: '초대', exact: true })).toBeVisible();
    await expect(page.locator('.codi-task-recommend, .codi-task-card:visible')).toHaveCount(0);
    await expect(page.locator('#codiWorkForm > button:visible')).toHaveCount(4);
    await expect(page.locator('#codiCharacter')).toBeHidden();
  }
  await page.locator('#codiPhotoToggle').click();
  await shot(page, '02-attach-open');
  if (after) await expect(page.locator('#codiGradingPhotos')).toContainText(/카메라[\s\S]*사진[\s\S]*파일/);
  await page.locator('#codiPhotoInput').setInputFiles([
    { name: '가명-답지.png', mimeType: 'image/png', buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64') }
  ]);
  await shot(page, '03-attach-tiles');
  await page.locator('.codi-attachment-tile').first().click();
  await shot(page, '04-attach-preview');
});

test('05 선택 카드 · 06 승인 카드 · 07 기록 완료', async ({ page }) => {
  await open(page, { width: W, height: H });
  await say(page, '가명 학생 3시에 왔어');
  await expect(page.getByRole('button', { name: '김○수 · 3학년 · B반', exact: true })).toBeVisible();
  await shot(page, '05-choice-card');
  await choose(page);
  await expect(page.locator('[data-action=APPROVE]')).toBeVisible();
  await shot(page, '06-approval-card');
  if (after) await expectTwoActionsAtMost(page);
  await page.locator('[data-action=APPROVE]').click();
  await expect(page.getByText('출결을 기록했습니다.')).toBeVisible();
  await shot(page, '07-approval-done');
});

test('08 보기 카드와 처리 내역', async ({ page }) => {
  await open(page, { width: W, height: H });
  const view = { type: 'ATTENDANCE_VIEW', title: '출결', rows: [], attendance: { date: '2026-12-08', groups: [{ className: '새싹반', present: 2, absent: 1, late: 0, unrecorded: 0,
    students: [{ displayName: '가○', status: '결석', time: '14:00' }, { displayName: '나○', status: '등원', time: '14:05' }, { displayName: '다○', status: '등원', time: '14:07' }] }] },
    series: [], actions: [{ label: '결석 안내 만들기', fill: '결석 학부모 안내문을 만들어 줘' }] };
  await page.route('**/codi-agent/conversation*', route => route.fulfill({ json: { conversationId: room, message: '오늘 결석은 한 명이에요.', views: [view], cards: [],
    tools: [{ index: 1, name: 'f2r_attendance_check', label: '출결 확인', state: 'done' }] } }));
  await say(page, '오늘 출결 보여 줘');
  await expect(page.locator('.codi-view-card')).toBeVisible();
  await shot(page, '08-view-card');
});

test('09 다른 비서에게 맡기기 카드 · 10 맡긴 일 진행', async ({ page }) => {
  await android(page);
  const rows = [];
  await open(page, { width: W, height: H, phoneCard: { id: '91111111-1111-4111-8111-111111111111', type: 'PHONE_ACTION', status: 'phone_share_only',
    summary: '가명 설명회 일정 조사', phone: { app: 'ASSISTANTS', action: 'DELEGATE', target: '', message: '가명 설명회 일정을 찾아 주세요.' } } });
  await page.route('**/codi-agent/delegations**', async route => {
    const request = route.request();
    if (request.method() === 'GET') return route.fulfill({ json: rows });
    const entry = request.postDataJSON?.();
    if (entry?.id && !rows.some(r => r.id === entry.id)) rows.push({ ...entry, state: 'WAITING', sent: new Date().toISOString() });
    return route.fulfill({ status: 204 });
  });
  await say(page, '가명 설명회 일정 알아서 찾아 줘');
  await expect(page.getByRole('button', { name: '가명 1에 맡기기' })).toBeVisible();
  await shot(page, '09-handoff-card');
  if (after) await expectTwoActionsAtMost(page);
  await page.getByRole('button', { name: '가명 1에 맡기기' }).click();
  await expect(page.locator('#codiDelegationCards')).toContainText('가명 1');
  await shot(page, '10-delegation-queue');
});

test('11 코디가 먼저 찾은 일', async ({ page }) => {
  await open(page, { width: W, height: H, alerts: [
    { kind: 'APPROVAL', priority: 90, title: '제가 만든 초안 2건이 승인을 기다리고 있어요.', detail: '보시고 괜찮으면 승인만 눌러 주세요.',
      actions: [{ type: 'ASK', label: '코디에게 맡기기', value: '승인 기다리는 초안 보여 줘' }], hideKey: 'APPROVAL' },
    { kind: 'GRADING', priority: 70, title: '채점 기다리는 답지가 3건 있어요.', detail: '사진을 보고 바로 채점해 드릴게요.',
      actions: [{ type: 'ASK', label: '코디에게 맡기기', value: '채점 대기 목록 보여 줘' }, { type: 'OPEN', label: '열기', value: '/easy/records' }], hideKey: 'GRADING' }] });
  await expect(page.locator('#codiAlerts')).toBeVisible();
  await shot(page, '11-alerts');
});

test('12 메뉴 서랍 · 13 설정 · 14 고급 · 15 지난 대화', async ({ page }) => {
  await open(page, { width: W, height: H, academyName: '가명 새싹학원' });
  await page.route('**/codi-agent/conversations', route => route.fulfill({ json: { days: [
    { day: '2026-12-10', title: '가명 학생 출결', turns: 4 }, { day: '2026-12-09', title: '휴원 안내문', turns: 2 }] } }));
  await page.getByRole('button', { name: '메뉴 열기' }).click();
  await shot(page, '12-drawer');
  if (after) await expect(page.getByRole('navigation', { name: '메뉴' }).getByRole('button')).toHaveText(['새 대화', '지난 대화', '비서방', '설정']);
  await page.getByRole('dialog', { name: '코디 메뉴' }).getByRole('button', { name: '설정' }).click();
  await expect(page.getByRole('dialog', { name: '설정' })).toBeVisible();
  await shot(page, '13-settings');
  await page.locator('#codiAdvanced > summary').click();
  await shot(page, '14-settings-advanced');
  await page.getByRole('button', { name: '설정 닫기' }).click();
  await page.getByRole('button', { name: '메뉴 열기' }).click();
  await page.locator('#codiHistoryOpen').click();
  await expect(page.locator('#codiHistoryList li')).toHaveCount(2);
  await shot(page, '15-history');
});

test('16 비서방 · 17 초대 · 18 둘러보기 · 19 회의 기록', async ({ page }) => {
  await open(page, { width: W, height: H, joined: 2 });
  await page.route('**/codi-agent/assistant-rooms', route => route.fulfill({ json: [
    { roomId: 1, title: '겨울 특강 준비', status: 'OPEN', updatedAt: '2026-12-10T10:00:00' }] }));
  await page.evaluate(() => window.codiScreens.openScreen('room'));
  await expect(page.locator('#codiRoom')).toBeVisible();
  await shot(page, '16-room');
  await page.keyboard.press('Escape');
  await page.getByRole('button', { name: '초대', exact: true }).click();
  await expect(page.locator('#codiInviteSheet')).toBeVisible();
  await shot(page, '17-invite');
  await page.keyboard.press('Escape');
  await page.evaluate(() => window.codiScreens.openScreen('explore'));
  await expect(page.locator('#codiExplore')).toBeVisible();
  await shot(page, '18-explore');
  await page.keyboard.press('Escape');
  await page.evaluate(() => window.codiScreens.openScreen('meeting'));
  await expect(page.locator('#meetingDialog')).toBeVisible();
  await shot(page, '19-meeting');
});

test('20 금고 로그인 유지 제안 · 21 금고 사용 승인', async ({ page }) => {
  await open(page, { width: W, height: H, offers: [{ site: 'hometax.go.kr', label: '홈택스', question: '다음부터 코디가 홈택스에 로그인할까요?' }],
    approvals: [{ id: 'ap-1', site: 'HOMETAX', siteLabel: '홈택스', purpose: 'HOMETAX_FILL', purposeLabel: '작성(제출은 원장님)',
      question: '홈택스에 공동인증서로 들어갈까요?', status: 'PENDING', autoApproved: false, needsBiometric: false, expiresAt: '2026-12-08T10:15:00' }] });
  await expect(page.getByRole('dialog', { name: '로그인 유지 제안' })).toBeVisible();
  await expect(page.getByRole('dialog', { name: '금고 사용 승인' })).toBeVisible();
  await shot(page, '20-vault-cards');
  if (after) {
    await expectTwoActionsAtMost(page);
    // 카드는 한 모양: 같은 바탕·둥글기·그림자 없음
    const looks = await page.locator('.codi-vault-offer').evaluateAll(cards => cards.map(c => {
      const s = getComputedStyle(c); return [s.backgroundColor, s.borderTopLeftRadius, s.boxShadow.includes('inset') ? 'inset' : s.boxShadow].join('|');
    }));
    expect(looks.every(look => look.endsWith('|16px|none') || look.endsWith('|16px|inset'))).toBe(true);
    expect(new Set(looks.map(look => look.split('|')[0])).size).toBe(1);
  }
});

// ---------- 따로 열리는 코디 화면(서버 없이 템플릿 원본 + 가짜 API). 반복 목록(th:each)은 빈 상태로 본다. ----------
const fs = require('node:fs/promises');
const nodePath = require('node:path');
const resources = nodePath.resolve(__dirname, '../../src/main/resources');
const origin = 'http://localhost:8080';
const memoryData = { notice: '입력한 내용은 AI 학습에 쓰이지 않습니다.',
  choices: { OWNER: { enabled: true }, STUDENT: { enabled: true }, CONTACT: { enabled: false }, ACCOUNT: { enabled: false } },
  cards: [{ id: 'm1', category: 'OWNER', subject: '원장 습관', note: '3시라고 하면 오후 3시' },
    { id: 'm2', category: 'STUDENT', subject: '가명 학생', note: '관계대명사 what 자주 틀림' }] };
const vaultMemory = { ready: true,
  profile: [{ field: 'OWNER_NAME', label: '원장 이름', multiple: false, values: [{ itemId: 'p1', label: '원장 이름', hint: '김*수' }] },
    { field: 'SHIPPING_ADDRESS', label: '배송지', multiple: true, values: [] }],
  sites: [{ site: 'hometax.go.kr', label: '홈택스', keepLogin: true, saved: true, expiresAt: '2027-03-07T10:00:00', lastUsedAt: null }] };
// 열쇠 한곳(가짜 값): 서버 열쇠 두 줄 + 백업 상태
const serviceKeys = { keys: [
  { name: 'DEMO_API_KEY', label: '답변 AI 열쇠', usedFor: '코디 답변', status: 'SET', statusLabel: '넣음', updatedAt: '2026-12-10T09:00:00' },
  { name: 'DEMO_MAIL_KEY', label: '메일 보내기 열쇠', usedFor: '안내 메일', status: 'EMPTY', statusLabel: '서버 설정 사용' }],
  backup: { repo: 'example/worker', status: '어제 백업' } };
async function openPage(page, url, template, apis = {}) {
  await page.setViewportSize({ width: W, height: H });
  await page.route('**/*', async route => {
    const request = route.request(), target = new URL(request.url());
    if (target.origin !== origin) return route.abort();
    if (target.pathname === url) {
      const html = (await fs.readFile(nodePath.join(resources, 'templates', template + '.html'), 'utf8'))
        .replace(/<article[^>]*th:each[\s\S]*?<\/article>/g, '').replace(/<nav th:if="\$\{page[\s\S]*?<\/nav>/g, '')
        .replace('th:attr="data-admin=${serviceKeysAdmin}"', 'data-admin="true"');
      return route.fulfill({ contentType: 'text/html', body: html });
    }
    const p = target.pathname;
    if (apis[p]) return apis[p](route);
    if (p === '/api/dashboard/codi-agent/memories') return route.fulfill({ json: memoryData });
    if (p === '/api/codi/vault') return route.fulfill({ json: { ready: true, switches: {}, items: [], alerts: [], devices: [], savedCount: 2, usedToday: 1 } });
    if (p === '/api/admin/service-keys') return route.fulfill({ json: serviceKeys });
    if (p === '/api/codi/vault/memory') return route.fulfill({ json: vaultMemory });
    if (p === '/api/codi/vault/approvals' || p === '/api/codi/vault/events') return route.fulfill({ json: [] });
    if (p === '/api/dashboard/codi-agent/invite') return route.fulfill({ json: { path: '/i/k7m2p9x4qa', joined: 0 } });
    if (p.startsWith('/api/')) return route.fulfill({ status: 404, json: {} });
    const asset = nodePath.join(resources, 'static', p);
    try { await fs.access(asset); return route.fulfill({ path: asset }); } catch { return route.fulfill({ status: 404, body: '' }); }
  });
  await page.goto(origin + url);
  await page.waitForLoadState('networkidle');
}
for (const [name, url, template] of [
  ['22-vault', '/codi/settings', 'codi_settings'],
  ['23-inbox', '/codi/inbox', 'codi_inbox'],
  ['24-connect', '/codi/inbox/connect', 'codi_inbox_connect'],
  ['25-memories', '/codi/memories', 'codi_memories'],
  ['26-contacts', '/codi/contacts', 'codi_contacts'],
  ['27-setup', '/codi/setup', 'codi_setup'],
  ['28-work-screen', '/codi/work-screen/1', 'codi_work_screen']
]) {
  test(name + ' 따로 열리는 코디 화면', async ({ page }) => {
    await openPage(page, url, template);
    await shot(page, name, { fullPage: true });
    expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
  });
}

// 첫 세팅 「허용한 AI 채널」(원장 결정 B안): 390px에서 목록·추가(직접 입력 패키지)·삭제. 가명 앱·가명 채널만.
test('29 첫 세팅 · 허용한 AI 채널', async ({ page }) => {
  const apps = [{ name: '테스트비서', androidPackage: 'com.test.assistant' }];
  const rows = [{ id: 1, appPackage: 'com.test.assistant', appName: '테스트비서', channelName: '테스트비서' }];
  const sent = [];
  await openPage(page, '/codi/setup', 'codi_setup', {
    '/api/dashboard/codi-setup': route => route.fulfill({ json: { profile: { name: '가명 새싹학원', billingReauthMethod: 'PASSWORD' },
      classes: [], students: [], recentImportId: null } }),
    '/api/dashboard/codi-setup/ai-channels': route => {
      const request = route.request();
      if (request.method() === 'POST') {
        const body = request.postDataJSON();
        sent.push(body);
        rows.push({ id: 2, appPackage: body.appPackage, appName: null, channelName: body.channelName });
        return route.fulfill({ json: rows.at(-1) });
      }
      return route.fulfill({ json: { channels: rows, apps } });
    },
    '/api/dashboard/codi-setup/ai-channels/1': route => {
      rows.splice(0, 1);
      return route.fulfill({ status: 200, body: '' });
    }
  });
  const section = page.locator('#ai-channels');
  await expect(page.locator('#profile input[name=name]')).toHaveValue('가명 새싹학원');
  await expect(section).toContainText('여기 있는 AI 비서 채널에는 코디가 질문을 바로 보냅니다. 학생·학부모 정보가 들어가면 그래도 묻습니다.');
  await expect(section.locator('li')).toHaveCount(1);
  await expect(section.locator('li').first()).toContainText('테스트비서 · 테스트비서');
  await expect(section.getByLabel('앱 패키지')).toBeHidden();
  await page.locator('#aiChannelApp').selectOption('__other__');
  await section.getByLabel('앱 패키지').fill('com.typed.app');
  await section.getByLabel('채널 이름').fill('가명   채널');
  await section.getByRole('button', { name: '추가', exact: true }).click();
  await expect(section.locator('li')).toHaveCount(2);
  expect(sent).toEqual([{ appPackage: 'com.typed.app', channelName: '가명   채널' }]);
  await expect(page.locator('#notice')).toHaveText('AI 채널을 추가했습니다.');
  await shot(page, '29-setup-ai-channels', { fullPage: true });
  page.once('dialog', dialog => dialog.accept());
  await section.locator('li').first().getByRole('button', { name: '삭제' }).click();
  await expect(section.locator('li')).toHaveCount(1);
  await expect(section.locator('li').first()).toContainText('com.typed.app');
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
});
