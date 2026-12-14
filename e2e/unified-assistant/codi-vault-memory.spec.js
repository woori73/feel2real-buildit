const { test, expect } = require('@playwright/test');
const fs = require('node:fs/promises');
const path = require('node:path');
const { open } = require('./codi-agent-fixture.cjs');

const root = path.resolve(__dirname, '../../src/main/resources');
const origin = 'http://localhost:8080';

test.use({ isMobile: true, hasTouch: true });

test('given 학원 PC가 홈택스 로그인에 성공 when 코디 앱을 열면 then 제안 카드가 한 번 뜨고 아니요를 보낸다', async ({ page }) => {
  // given
  const offerAnswers = [];
  await open(page, { width: 390, offers: [{ site: 'hometax.go.kr', label: '홈택스', question: '다음부터 코디가 홈택스에 로그인할까요?' }], offerAnswers });
  const card = page.getByRole('dialog', { name: '로그인 유지 제안' });
  await expect(card).toContainText('다음부터 코디가 홈택스에 로그인할까요?');
  await expect(card).toBeInViewport();
  await page.screenshot({ path: path.resolve(__dirname, '../../docs/verification/codi-vault-memory-20261208/02-offer-390.png') });

  // when
  await card.getByRole('button', { name: '아니요' }).click();

  // then
  await expect(card).toContainText('다음에도 묻지 않을게요');
  expect(offerAnswers).toEqual([{ site: 'hometax.go.kr', answer: 'NO' }]);
  await page.evaluate(() => document.dispatchEvent(new Event('visibilitychange')));
  await expect(page.getByRole('dialog', { name: '로그인 유지 제안' })).toHaveCount(1);
  await expect(card).toBeHidden({ timeout: 5000 });
});

test('given 학원 PC가 홈택스 인증서를 쓰려 함 when 코디 앱을 열면 then 승인 카드가 뜨고 [승인]을 보낸다', async ({ page }) => {
  // given
  const approvalDecisions = [];
  await open(page, { width: 390, approvalDecisions, approvals: [{ id: 'ap-1', site: 'HOMETAX', siteLabel: '홈택스', purpose: 'HOMETAX_FILL',
    purposeLabel: '작성(제출은 원장님)', question: '홈택스에 공동인증서로 들어갈까요?', status: 'PENDING', autoApproved: false,
    needsBiometric: true, expiresAt: '2026-12-08T10:15:00' }] });
  const card = page.getByRole('dialog', { name: '금고 사용 승인' });
  await expect(card).toContainText('홈택스에 공동인증서로 들어갈까요?');
  await expect(card).toContainText('10:15까지');
  await expect(card).toBeInViewport();
  await page.screenshot({ path: path.resolve(__dirname, '../../docs/verification/codi-vault-approvals-20261208/01-approval-390.png') });

  // when: 웹은 생체인증 없이 버튼만
  await card.getByRole('button', { name: '승인' }).click();

  // then
  await expect(card).toContainText('승인했어요');
  expect(approvalDecisions).toEqual([{ id: 'ap-1', decision: 'APPROVE' }]);
  await expect(card).toBeHidden({ timeout: 5000 });
});

async function openSettings(page) {
  const memory = {
    ready: true,
    profile: [
      { field: 'OWNER_NAME', label: '원장 이름', multiple: false, values: [{ itemId: 'p1', label: '원장 이름', hint: '김*수' }] },
      { field: 'OWNER_PHONE', label: '본인 휴대폰', multiple: false, values: [] },
      { field: 'SHIPPING_ADDRESS', label: '배송지', multiple: true, values: [{ itemId: 's1', label: '학원', hint: '서울 … (14자)' }] }
    ],
    sites: [{ site: 'hometax.go.kr', label: '홈택스', keepLogin: true, saved: true, expiresAt: '2027-03-07T10:00:00', lastUsedAt: null }]
  };
  const calls = [];
  let lgItems = [];
  await page.setViewportSize({ width: 390, height: 844 });
  await page.route('**/*', async (route) => {
    const request = route.request(), url = new URL(request.url());
    if (url.origin !== origin) return route.abort();
    if (url.pathname === '/codi/settings') return route.fulfill({ contentType: 'text/html', body: await fs.readFile(path.join(root, 'templates/codi_settings.html'), 'utf8') });
    if (url.pathname === '/api/codi/vault/lg-thinq' && request.method() === 'PUT') {
      const {pat} = request.postDataJSON();
      lgItems = [{id:'fake-lg', label:'LG 열쇠', kind:'LG_PAT', enabled:true, hint:'저장됨 · •••• ' + pat.slice(-4)}];
      calls.push('lg-key-saved');
      return route.fulfill({status:204});
    }
    if (url.pathname === '/api/codi/vault') return route.fulfill({ json: { ready: true, switches: {}, items: lgItems, alerts: [], devices: [], savedCount: 4, usedToday: 2 } });
    if (url.pathname === '/api/codi/vault/approvals') return route.fulfill({ json: [
      { id: 'a2', siteLabel: '홈택스', purposeLabel: '작성(제출은 원장님)', status: 'APPROVED', autoApproved: true, createdAt: '2026-12-08T14:02:00', decidedAt: '2026-12-08T14:02:00' },
      { id: 'a1', siteLabel: '홈택스', purposeLabel: '조회', status: 'APPROVED', autoApproved: false, createdAt: '2026-12-08T09:30:00', decidedAt: '2026-12-08T09:31:00' }] });
    if (url.pathname === '/api/codi/vault/events') return route.fulfill({ json: [] });
    if (url.pathname === '/api/codi/vault/memory') return route.fulfill({ json: memory });
    if (url.pathname.startsWith('/api/codi/vault/')) {
      calls.push({ method: request.method(), path: url.pathname + url.search, body: request.postDataJSON() });
      if (url.pathname === '/api/codi/vault/sites') memory.sites[0] = { ...memory.sites[0], keepLogin: false, saved: false };
      return route.fulfill({ json: {} });
    }
    const asset = path.join(root, 'static', url.pathname);
    try { await fs.access(asset); return route.fulfill({ path: asset }); } catch { return route.fulfill({ status: 404, body: '' }); }
  });
  await page.goto(origin + '/codi/settings');
  return calls;
}

test('given 저장된 원장 이름 when 새 이름으로 덮어쓰면 then 가린 값만 보이고 입력칸은 비운다', async ({ page }) => {
  // given
  const calls = await openSettings(page);
  const box = page.locator('#profileFields');
  await expect(box).toContainText('김*수');
  await expect(box).toContainText('아직 없음');

  // when
  const input = page.getByRole('textbox', { name: '원장 이름 새 값' });
  await input.fill('김가짜');
  await box.getByRole('button', { name: '덮어쓰기' }).first().click();

  // then
  await expect(page.locator('#message')).toHaveText('저장했습니다.');
  expect(calls).toContainEqual({ method: 'PUT', path: '/api/codi/vault/profile', body: { field: 'OWNER_NAME', value: '김가짜', itemId: 'p1' } });
  await expect(page.getByRole('textbox', { name: '원장 이름 새 값' })).toHaveValue('');
  await expect(page.locator('body')).not.toContainText('김가짜');
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
});

test('given 홈택스 로그인 유지 중 when 유지를 끄면 then 확인 뒤 끄고 저장 없음으로 바뀐다', async ({ page }) => {
  // given
  const calls = await openSettings(page);
  await expect(page.locator('#sites')).toContainText('2027-03-07까지 유지');
  page.on('dialog', (d) => d.accept());

  // when
  await page.locator('#sites').getByRole('checkbox').uncheck();

  // then
  await expect(page.locator('#sites')).toContainText('로그인 유지 꺼짐');
  expect(calls).toContainEqual({ method: 'PUT', path: '/api/codi/vault/sites', body: { site: 'hometax.go.kr', keepLogin: false } });
});

test('given 배송지 하나 when 새 배송지를 더하면 then SHIPPING_ADDRESS로 추가 요청을 보낸다', async ({ page }) => {
  // given
  const calls = await openSettings(page);

  // when
  await page.getByRole('textbox', { name: '배송지 이름' }).fill('집');
  await page.getByRole('textbox', { name: '새 배송지 주소' }).fill('경기 성남시 가짜로 3');
  await page.getByRole('button', { name: '배송지 더하기' }).click();

  // then
  await expect(page.locator('#message')).toHaveText('배송지를 더했습니다.');
  expect(calls).toContainEqual({ method: 'PUT', path: '/api/codi/vault/profile', body: { field: 'SHIPPING_ADDRESS', value: '경기 성남시 가짜로 3', label: '집' } });
  await page.screenshot({ path: path.resolve(__dirname, '../../docs/verification/codi-vault-memory-20261208/01-settings-390.png'), fullPage: true });
});

test('given 금고 화면 when 열면 then 제목은 코디 금고, 맨 위 한 줄 요약과 승인 기록(자동 여부)이 보인다', async ({ page }) => {
  // given / when
  await openSettings(page);

  // then
  await expect(page).toHaveTitle('코디 금고 · F2R 코디');
  await expect(page.locator('#vaultSummary')).toHaveText('저장된 것 4개 · 오늘 코디가 2번 썼어요');
  const log = page.locator('#approvals');
  await expect(log).toContainText('2026-12-08 14:02 · 홈택스 · 작성(제출은 원장님)');
  await expect(log).toContainText('자동 승인(오늘 승인됨)');
  await expect(log).toContainText('승인 09:31');
  await page.locator('#approvalBox').scrollIntoViewIfNeeded();
  await page.screenshot({ path: path.resolve(__dirname, '../../docs/verification/codi-vault-approvals-20261208/02-settings-390.png'), fullPage: true });
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
});

test('given 원장 금고 when LG 열쇠를 교체하고 다시 열면 then 끝 네 자리만 표시한다', async ({page}) => {
  const calls = await openSettings(page);
  await expect(page.locator('#lgKeyStatus')).toContainText('설정에서 LG 열쇠를 붙여 넣어 주세요');
  const form = page.locator('#lgKeyForm');
  const input = form.locator('input[type=password]');
  for (const suffix of ['1234', '5678']) {
    await input.fill('fixture-secret-' + suffix);
    await form.getByRole('button').click();
    await expect(input).toHaveValue('');
    await expect(page.locator('#lgKeyStatus')).toHaveText('저장됨 · •••• ' + suffix);
  }
  await page.reload();
  await expect(page.locator('#lgKeyStatus')).toHaveText('저장됨 · •••• 5678');
  await expect(input).toHaveValue('');
  await expect(page.locator('body')).not.toContainText('fixture-secret');
  await expect(page.locator('#lgKeyStatus')).not.toContainText('1234');
  expect(calls.filter(c => c === 'lg-key-saved')).toHaveLength(2);
});
