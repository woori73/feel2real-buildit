const { test, expect } = require('@playwright/test');
const { open } = require('./codi-agent-fixture.cjs');

test.use({ isMobile: true, hasTouch: true });

const LINKS = ['세팅 3/3 완료', '받은 자료함', '내 AI 연결하기', '코디 기억 설정', '연락처 · 초대'];

for (const width of [360, 390]) {
  for (const scale of [100, 130, 150, 200]) {
    test(`given ${width}px 글자 ${scale}% when 왼쪽 메뉴 버튼을 누르면 then 서랍 안 링크가 스크롤 없이 보인다`, async ({ page }, testInfo) => {
      // given
      await open(page, { width, academyName: '코디 검증용 학원' });
      await page.evaluate(scale => { document.documentElement.style.webkitTextSizeAdjust = scale + '%'; }, scale);
      const menuButton = page.getByRole('button', { name: '메뉴 열기' });
      const invite = page.getByRole('button', { name: '초대' });
      for (const button of [menuButton, invite]) {
        await expect(button).toBeInViewport({ ratio: 1 });
        expect((await button.boundingBox()).height).toBeGreaterThanOrEqual(44);
      }

      // when
      await menuButton.tap();

      // then
      const nav = page.getByRole('dialog', { name: '코디 메뉴' }).getByRole('navigation', { name: '학원 업무 메뉴' });
      const links = nav.getByRole('link');
      await expect(links).toHaveText(LINKS);
      await expect(menuButton).toHaveAttribute('aria-expanded', 'true');
      for (const link of await links.all()) {
        await expect(link).toBeInViewport({ ratio: 1 });
        expect((await link.boundingBox()).height).toBeGreaterThanOrEqual(44);
      }
      for (const area of [nav, page.locator('#codiChat'), page.locator('html')]) {
        expect(await area.evaluate(el => el.scrollWidth - el.clientWidth)).toBeLessThanOrEqual(0);
      }
      await testInfo.attach(`drawer-${width}-${scale}`, { body: await page.screenshot(), contentType: 'image/png' });
    });
  }
}

test('given 열린 서랍 when 닫기·바깥·Esc then 닫히고 메뉴 버튼으로 초점이 돌아온다', async ({ page }) => {
  // given
  await open(page, { width: 390 });
  const menuButton = page.getByRole('button', { name: '메뉴 열기' });
  const drawer = page.getByRole('dialog', { name: '코디 메뉴' });
  // when / then: 닫기 버튼
  await menuButton.click(); await expect(drawer).toBeVisible();
  await page.getByRole('button', { name: '메뉴 닫기' }).click();
  await expect(drawer).toBeHidden(); await expect(menuButton).toBeFocused();
  await expect(menuButton).toHaveAttribute('aria-expanded', 'false');
  // when / then: 서랍 바깥(오른쪽 어두운 곳)
  await menuButton.click(); await expect(drawer).toBeVisible();
  await page.mouse.click(380, 400);
  await expect(drawer).toBeHidden();
  // when / then: Esc
  await menuButton.click(); await expect(drawer).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(drawer).toBeHidden(); await expect(menuButton).toBeFocused();
});

test('given 카카오 키 when 초대를 누르면 then 카카오톡 공유 창에 코디 초대 글과 링크를 넘긴다', async ({ page }) => {
  // given
  await open(page, { width: 390 });
  await page.evaluate(() => {
    document.body.dataset.kakaoKey = 'test-key';
    window.sent = [];
    window.Kakao = { isInitialized: () => false, init: key => { window.initKey = key; }, Share: { sendDefault: arg => window.sent.push(arg) } };
  });
  // when
  await page.getByRole('button', { name: '초대' }).click();
  // then
  const sent = await page.evaluate(() => ({ key: window.initKey, arg: window.sent[0] }));
  expect(sent.key).toBe('test-key');
  expect(sent.arg.objectType).toBe('text');
  expect(sent.arg.text).toContain('코디');
  expect(sent.arg.link.mobileWebUrl).toBe('http://localhost:8080/?from=codi-invite');
  await expect(page.locator('#codiInviteStatus')).toHaveText('카카오톡에서 초대할 친구를 고르세요. 여러 명을 함께 고를 수 있어요.');
});

test('given 카카오 키 없음 when 초대를 누르면 then 초대 글과 링크를 복사한다', async ({ page, context }) => {
  // given
  await context.grantPermissions(['clipboard-read', 'clipboard-write'], { origin: 'http://localhost:8080' });
  await open(page, { width: 390 });
  await page.evaluate(() => { delete document.body.dataset.kakaoKey; delete window.Kakao; Object.defineProperty(navigator, 'share', { value: undefined }); });
  // when
  await page.getByRole('button', { name: '초대' }).click();
  // then
  await expect(page.locator('#codiInviteStatus')).toHaveText('초대 글과 링크를 복사했어요. 카카오톡에 붙여 넣으세요.');
  expect(await page.evaluate(() => navigator.clipboard.readText())).toContain('/?from=codi-invite');
});
