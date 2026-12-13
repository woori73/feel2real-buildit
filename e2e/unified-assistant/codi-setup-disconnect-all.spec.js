// 첫 세팅 「모든 연결 끊기」(2026-12-13): 확인 창에서 취소하면 아무것도 끊지 않고, 확인하면 한 번 불러 개수를 보여 준다.
// 서버 없이 템플릿 원본 + 가짜 API. 가명 값만.
const { test, expect } = require('@playwright/test');
const fs = require('node:fs/promises');
const path = require('node:path');

const resources = path.resolve(__dirname, '../../src/main/resources');
const origin = 'http://localhost:8080';

async function open(page) {
  const calls = [];
  await page.setViewportSize({ width: 390, height: 844 });
  await page.route('**/*', async route => {
    const request = route.request(), target = new URL(request.url()), p = target.pathname;
    if (target.origin !== origin) return route.abort();
    if (p === '/codi/setup') {
      const html = await fs.readFile(path.join(resources, 'templates/codi_setup.html'), 'utf8');
      return route.fulfill({ contentType: 'text/html', body: html });
    }
    if (p === '/api/dashboard/codi-setup') return route.fulfill({ json: { profile: { name: '가명 새싹학원', billingReauthMethod: 'PASSWORD' },
      classes: [], students: [], recentImportId: null } });
    if (p === '/api/dashboard/codi-setup/ai-channels') return route.fulfill({ json: { channels: [], apps: [] } });
    if (p === '/api/dashboard/codi-setup/disconnect-all') {
      calls.push(request.method());
      return route.fulfill({ json: { mcpConnections: 2, assistantRoomLinks: 3, phoneHelper: 1 } });
    }
    if (p.startsWith('/api/')) return route.fulfill({ status: 404, json: {} });
    const asset = path.join(resources, 'static', p);
    try { await fs.access(asset); return route.fulfill({ path: asset }); } catch { return route.fulfill({ status: 404, body: '' }); }
  });
  await page.goto(origin + '/codi/setup');
  await expect(page.locator('#profile input[name=name]')).toHaveValue('가명 새싹학원');
  return calls;
}

test('given 확인 창에서 취소 when 모든 연결 끊기를 누르면 then 서버를 부르지 않는다', async ({ page }) => {
  // given
  const calls = await open(page);
  let message = '';
  page.once('dialog', dialog => { message = dialog.message(); return dialog.dismiss(); });

  // when
  await page.getByRole('button', { name: '모든 연결 끊기', exact: true }).click();

  // then
  await expect.poll(() => message).toContain('모두 끊을까요?');
  expect(calls).toEqual([]);
  await expect(page.locator('#notice')).toHaveText('');
});

test('given 확인 창에서 확인 when 모든 연결 끊기를 누르면 then 한 번 POST하고 끊은 개수를 알린다', async ({ page }) => {
  // given
  const calls = await open(page);
  page.once('dialog', dialog => dialog.accept());

  // when
  await page.getByRole('button', { name: '모든 연결 끊기', exact: true }).click();

  // then
  await expect(page.locator('#notice')).toHaveText('AI 연결 2개, 비서방 링크 3개, 내 폰 연결 1개를 끊었습니다.');
  expect(calls).toEqual(['POST']);
  await expect(page.locator('#disconnect-all')).toContainText('다시 쓰려면 하나씩 다시 연결해야 합니다.');
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
});
