const { test, expect } = require('@playwright/test');

// 홈페이지 가입은 「코디 시작하기」 하나(원장 결정 2026-12-10). 학생·강사 선택 없이 가입 뒤 개인 코디로 간다.
test('코디 시작하기는 360px 화면에서 한 가지 가입 양식만 보이고 가로로 넘치지 않는다', async ({ page }) => {
  // given
  await page.setViewportSize({ width: 360, height: 740 });
  // when
  await page.goto('/register');
  // then
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('코디 시작하기');
  await expect(page.locator('form.cs-form')).toHaveCount(1);
  await expect(page.locator('.role-tab, #tabTutor, #tabStudent')).toHaveCount(0);
  for (const label of ['아이디', '비밀번호', '이름', '이메일']) {
    const field = page.getByLabel(label, { exact: true });
    await expect(field).toBeVisible();
    const box = await field.boundingBox();
    expect(box.x).toBeGreaterThanOrEqual(0);
    expect(box.x + box.width).toBeLessThanOrEqual(360);
  }
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  expect(overflow).toBeLessThanOrEqual(0);
  await expect(page.getByRole('button', { name: '코디 시작하기' })).toBeVisible();
});

test('만 14세 확인 없이 누르면 가입 요청을 보내지 않고 안내한다', async ({ page }) => {
  // given
  await page.setViewportSize({ width: 360, height: 740 });
  await page.goto('/register');
  let posted = false;
  page.on('request', (request) => { if (request.url().endsWith('/api/users/members')) posted = true; });
  // when
  await page.getByLabel('아이디', { exact: true }).fill('codistart1');
  await page.getByLabel('비밀번호', { exact: true }).fill('password123');
  await page.getByLabel('이름', { exact: true }).fill('코디');
  await page.getByLabel('이메일', { exact: true }).fill('codi@example.com');
  await page.getByRole('button', { name: '코디 시작하기' }).click();
  // then
  await expect(page.getByRole('alert')).toContainText('만 14세');
  expect(posted).toBe(false);
});
