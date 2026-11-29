const { test, expect } = require('@playwright/test');
const fs = require('node:fs/promises');
const path = require('node:path');
const root = path.resolve(__dirname, '../../src/main/resources');
const origin = 'http://localhost:8080';

async function open(page, options = {}) {
  let count = 2;
  const saves = [];
  const general = [];
  let reads = 0;
  let releaseUsage;
  const lateUsage = new Promise(resolve => { releaseUsage = resolve; });
  await page.setViewportSize({ width: 360, height: 780 });
  await page.route('**/*', async route => {
    const url = new URL(route.request().url());
    if (url.origin !== origin) return route.abort();
    if (url.pathname === '/codi') return route.fulfill({ path: path.join(root, 'templates/codi_chat.html') });
    if (url.pathname === '/api/auth/me') return route.fulfill({ json: { userId: 41, role: 'TUTOR' } });
    if (url.pathname.endsWith('/monthly-confirmed')) {
      const snapshot = count;
      reads++;
      if (options.lateUsage && reads === 1) await lateUsage;
      return route.fulfill({ json: { monthlyConfirmed: snapshot } });
    }
    if (url.pathname.endsWith('/parent-notices/preview')) {
      if (options.denied) return route.fulfill({ status: 403, json: {} });
      return route.fulfill({ json: { requestId: '03bfd18c-7d0e-4b91-b8be-4b68d2f694ea', kind: 'NOTICE',
        title: '금요일 휴원 안내', body: '금요일은 학원 휴원일입니다. 수업 일정에 참고해 주세요.' } });
    }
    if (url.pathname === '/api/dashboard/parent-notices') {
      const payload = route.request().postDataJSON();
      if (!saves.some(value => value.requestId === payload.requestId)) count++;
      saves.push(payload);
      if (options.lost && saves.length === 1) return route.fulfill({ status: 502, json: {} });
      return route.fulfill({ json: { id: 'saved-notice', ...payload } });
    }
    if (url.pathname.endsWith('/conversation')) {
      general.push(route.request().postDataJSON());
      return route.fulfill({ json: { message: '323', data: { conversationId: 'public-only' } } });
    }
    if (url.pathname.startsWith('/api/')) return route.fulfill({ status: 404, json: {} });
    const asset = path.join(root, 'static', url.pathname);
    try { await fs.access(asset); return route.fulfill({ path: asset }); }
    catch { return route.fulfill({ status: 404, body: '' }); }
  });
  await page.goto(origin + '/codi');
  await page.waitForFunction(() => !document.getElementById('codiChat').classList.contains('checking'));
  await page.getByRole('button', { name: '학원 업무', exact: true }).click();
  await page.getByLabel('학부모에게 안내할 내용').fill('금요일 휴원 안내문을 만들어 줘');
  await page.getByRole('button', { name: '안내문 초안 만들기' }).click();
  await expect(page.locator('#noticePreview')).toBeVisible();
  return { saves, general, releaseUsage, count: () => count };
}

test('given 안내문 요청 when 승인 전·후 then 저장과 월 사용량은 승인 후 한 번 반영', async ({ page }) => {
  const state = await open(page);
  await expect(page.locator('#noticeStatus')).toContainText('초안입니다');
  await expect(page.locator('#noticeUsage')).toHaveText('이번 달 안내문 2건');
  expect(state.saves).toHaveLength(0);
  await page.getByRole('button', { name: '승인하고 저장' }).click();
  await expect(page.locator('#noticeStatus')).toHaveText('안내문 초안을 저장했습니다.');
  await expect(page.locator('#noticeUsage')).toHaveText('이번 달 안내문 3건');
  expect(state.saves).toHaveLength(1);
  await expect(page.getByRole('button', { name: '승인하고 저장' })).toBeDisabled();
  expect(state.general).toHaveLength(0);
  await page.getByRole('button', { name: '자유대화', exact: true }).click();
  await expect(page.locator('#codiCommand')).toHaveValue('');
  await page.getByRole('textbox', { name: '메시지', exact: true }).fill('17 곱하기 19는?');
  await page.getByRole('button', { name: '메시지 보내기', exact: true }).click();
  await expect(page.locator('#codiLog')).toContainText('323');
  expect(state.general).toEqual([{ mode: 'general', message: '17 곱하기 19는?', webSearch: false }]);
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
});

test('given 저장됐지만 응답 유실 when 재시도 then 승인 내용과 요청 ID 유지·계량 한 번', async ({ page }) => {
  const state = await open(page, { lost: true });
  await page.getByRole('button', { name: '승인하고 저장' }).click();
  await expect(page.locator('#noticeStatus')).toContainText('다시 저장');
  await expect(page.getByLabel('제목', { exact: true })).not.toBeEditable();
  await page.getByRole('button', { name: '승인하고 저장' }).click();
  await expect(page.locator('#noticeUsage')).toHaveText('이번 달 안내문 3건');
  expect(state.saves).toHaveLength(2);
  expect(state.saves[1]).toEqual(state.saves[0]);
  expect(state.count()).toBe(3);
});

test('given 승인 전 초안 when 취소·계정 변경 then 저장 없이 학원 입력과 초안 삭제', async ({ page }) => {
  const state = await open(page);
  await page.getByRole('button', { name: '초안 취소' }).click();
  await expect(page.locator('#noticePreview')).toBeHidden();
  expect(state.saves).toHaveLength(0);
  await page.getByLabel('학부모에게 안내할 내용').fill('가명 학원 업무');
  await page.evaluate(() => window.dispatchEvent(new CustomEvent('codi-session', { detail: null })));
  await expect(page.getByLabel('학부모에게 안내할 내용')).toHaveValue('');
  await expect(page.getByRole('button', { name: '안내문 초안 만들기' })).toBeDisabled();
});

test('given 권한 없는 계정 when 학원 초안 요청 then 안내하고 자유대화 경로로 전송하지 않음', async ({ page }) => {
  // Set up with a successful preview, then exercise the refused retry.
  const state = await open(page);
  await page.route('**/api/dashboard/parent-notices/preview', route => route.fulfill({ status: 403, json: {} }));
  await page.getByRole('button', { name: '안내문 초안 만들기' }).click();
  await expect(page.locator('#noticeStatus')).toContainText('학원 원장 계정');
  await expect(page.locator('#noticePreview')).toBeHidden();
  expect(state.saves).toHaveLength(0);
  expect(state.general).toHaveLength(0);
});


test('given 오래 걸린 이전 사용량 조회 when 승인 뒤 최신 사용량 수신 then 이전 수치로 돌아가지 않음', async ({ page }) => {
  const state = await open(page, { lateUsage: true });
  await page.getByRole('button', { name: '승인하고 저장' }).click();
  await expect(page.locator('#noticeUsage')).toHaveText('이번 달 안내문 3건');
  const oldResponse = page.waitForResponse(response => response.url().endsWith('/monthly-confirmed'));
  state.releaseUsage();
  await (await oldResponse).finished();
  await page.evaluate(() => new Promise(resolve => requestAnimationFrame(resolve)));
  expect(state.count()).toBe(3);
  await expect(page.locator('#noticeUsage')).toHaveText('이번 달 안내문 3건');
});

test('given 이전 외형 선택 when 앱을 열고 일곱 몸짓을 표시 then 새싹 고정·깨진 자산 없음', async ({ page }) => {
  // given
  const failures = [];
  const images = [];
  page.on('pageerror', error => failures.push(error.message));
  page.on('response', response => {
    if (response.status() >= 400) failures.push(response.url());
  });
  page.on('request', request => { if (request.resourceType() === 'image') images.push(request.url()); });
  await page.addInitScript(() => localStorage.setItem('f2r.codi.appearance', 'seven'));
  // when
  await open(page);
  // then
  await expect(page.locator('#codiCharacter')).toHaveText('새싹 코디');
  await expect(page.locator('#codiChat')).not.toContainText(/세븐|서수니/);
  await expect(page.locator('[data-codi-look], #codiMenuToggle')).toHaveCount(0);
  for (const pose of ['idle', 'input', 'read', 'work', 'write', 'result', 'error']) {
    await page.evaluate(value => window.dispatchEvent(new CustomEvent('codi-work-pose', { detail: value })), pose);
    await expect(page.locator('#codiAvatar')).toHaveAttribute('data-look', 'codi');
    await expect(page.locator('#codiAvatar')).toHaveAttribute('data-pose', pose);
    await expect.poll(() => page.locator('#codiPortrait').evaluate(image => image.complete && image.naturalWidth > 0)).toBe(true);
  }
  expect(images.filter(url => /home-agent-(seven|suni)/.test(url))).toEqual([]);
  expect(failures).toEqual([]);
});
