const { test, expect } = require('@playwright/test');

const origin = process.env.F2R_E2E_BASE_URL || 'http://localhost:8080';
test.use({ baseURL: origin, viewport: { width: 320, height: 740 }, isMobile: true, hasTouch: true });

test('given an anonymous mobile visitor when opening the home then student entry and Codi consultation are usable', async ({ page }) => {
  // given
  await page.route('**/*', route => new URL(route.request().url()).origin === origin ? route.continue() : route.abort());

  // when
  await page.goto('/');

  // then
  await expect(page.locator('.fr-brand')).toHaveText('Feel to Real (F2R)');
  await expect(page.locator('h1')).toHaveText(/학원과 학생을\s*앱 하나로 잇습니다/);
  await expect(page.locator('#connect, a[href$="#connect"]')).toHaveCount(0);
  expect(await page.locator('main > section').evaluateAll(items => items.map(item => item.id)))
    .toEqual(['harbor', 'start', 'day', 'real', 'parent', 'coordinator', 'naesin', 'play', 'price', 'newstart', 'contact']);
  expect(await page.locator('main > details').evaluateAll(items => items.map(item => [item.open, ...[...item.querySelectorAll(':scope > section')].map(s => s.id)])))
    .toEqual([[false, 'intro', 'gather'], [false, 'how'], [false, 'tech'], [false, 'proof']]);
  await page.getByRole('link', { name: '코디 미리 보기', exact: true }).click();
  await expect(page.locator('#codi-app')).toBeVisible();
  await expect(page.locator('[data-account-menu]')).toBeHidden();
  expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBe(0);

  await page.getByRole('link', { name: /학교별 영어 모의고사/ }).click();
  await expect(page).toHaveURL(origin + '/naesintest');
  await expect(page.getByRole('link', { name: '상담하기', exact: true })).toHaveCount(0);
  // 홈에서 옮겨 간 쪽: 예전 주소로 들어와도 새 쪽이 열리고 칸은 하나만 나온다
  for (const [old, path] of [['high', '/study/high/ebs'], ['lecture', '/study/middle/math'], ['middle-ibt', '/study/middle/toefl'], ['high-sat-ap', '/study/high/sat-ap']]) {
    await page.goto('about:blank');
    await page.goto('/#' + old);
    await expect(page).toHaveURL(origin + path);
    await expect(page.locator('main > section')).toHaveCount(1);
    await expect(page.locator('#' + old)).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBe(0);
  }
  await page.goto('/codi/consult');
  await expect(page.locator('h1')).toContainText('입시·학습 상담은 F2R 코디에게');
  await expect(page.getByRole('link', { name: '바뀌는 입시 글 읽기' })).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBe(0);
});

test('given an anonymous visitor when opening a private path then the common login modal opens on the public home', async ({ page }) => {
  await page.route('**/*', route => new URL(route.request().url()).origin === origin ? route.continue() : route.abort());
  await page.goto('/zz-not-listed?from=example');
  await expect(page.locator('[data-login-modal]')).toBeVisible();
  expect(await page.evaluate(() => window.__f2rLoginReturnUrl)).toBe('/zz-not-listed?from=example');
});
