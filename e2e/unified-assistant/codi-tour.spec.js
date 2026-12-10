const { test, expect } = require('@playwright/test');
const { open } = require('./codi-agent-fixture.cjs');

test.use({ isMobile: true, hasTouch: true });

for (const scale of [100, 200]) {
  test(`given 처음 연 사용자 360px 글자 ${scale}% when 「보여 줘」 → 카드 예시 then 입력창만 채우고 보내지 않으며 다시 묻지 않는다`, async ({ page }, testInfo) => {
    // given
    const { calls } = await open(page, { width: 360, tour: true });
    if (scale === 200) await page.addStyleTag({ content: 'html{font-size:200% !important}' });
    const offer = page.getByRole('article', { name: '코디 사용법 안내' });
    await expect(offer).toContainText('30초만 볼까요?');
    await testInfo.attach(`tour-offer-${scale}`, { body: await page.screenshot(), contentType: 'image/png' });

    // when
    await offer.getByRole('button', { name: '보여 줘' }).click();
    const sheet = page.getByRole('dialog', { name: '코디 사용법' });
    await expect(sheet).toBeVisible();
    await testInfo.attach(`tour-card-${scale}`, { body: await page.screenshot(), contentType: 'image/png' });
    const example = sheet.locator('.codi-tour-example').first();
    const text = (await example.textContent()).replace(/[「」]/g, '');
    await example.click();

    // then
    await expect(sheet).toBeHidden();
    await expect(page.locator('#codiWorkCommand')).toHaveValue(text);
    expect(calls).toHaveLength(0);
    expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
    await page.reload();
    await page.waitForFunction(() => !document.getElementById('codiChat').classList.contains('checking'));
    await expect(page.locator('.codi-tour-offer')).toHaveCount(0);
  });
}

test('given 「괜찮아요」를 누른 사용자 when ☰ 「사용법 다시 보기」 then 카드가 다시 열리고 마지막은 「시작하기」', async ({ page }) => {
  // given
  await open(page, { width: 390, tour: true });
  await page.getByRole('button', { name: '괜찮아요' }).click();
  await expect(page.locator('.codi-tour-offer')).toHaveCount(0);
  // when
  await page.getByRole('button', { name: '메뉴 열기' }).click();
  await page.getByRole('button', { name: '사용법 다시 보기' }).click();
  // then
  const sheet = page.getByRole('dialog', { name: '코디 사용법' });
  await expect(sheet).toBeVisible();
  const next = sheet.getByRole('button', { name: /다음|시작하기/ });
  for (let i = 0; i < 6 && (await next.textContent()) === '다음'; i++) { await next.click(); await page.waitForTimeout(400); }
  await expect(next).toHaveText('시작하기');
  await next.click();
  await expect(sheet).toBeHidden();
});

test('given 폴드 커버처럼 짧은 화면 when 사용법 제안이 떠 있으면 then 입력창과 보내기 버튼을 덮지 않는다', async ({ page }) => {
  // given
  await open(page, { width: 320, height: 700, tour: true });
  await expect(page.getByRole('article', { name: '코디 사용법 안내' })).toBeVisible();
  await page.locator('#codiWorkCommand').fill('휴원 안내문');
  // when
  await page.setViewportSize({ width: 320, height: 310 });
  // then
  const send = page.locator('#codiWorkSend');
  await expect(send).toBeInViewport();
  expect(await send.evaluate(b => { const r = b.getBoundingClientRect(); return document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2) === b
    || b.contains(document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2)); })).toBe(true);
});
