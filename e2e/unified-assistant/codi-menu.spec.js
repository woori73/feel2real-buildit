const { test, expect } = require('@playwright/test');
const { open } = require('./codi-agent-fixture.cjs');

test.use({ isMobile: true, hasTouch: true });

const LINKS = ['받은 자료함', '기억', '금고', 'AI 연결', '연락처 · 초대', '데이터와 개인 정보'];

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
      const nav = page.getByRole('dialog', { name: '코디 메뉴' }).getByRole('navigation', { name: '메뉴 목록' });
      const links = nav.getByRole('link');
      await expect(links).toHaveText(LINKS);
      await expect(menuButton).toHaveAttribute('aria-expanded', 'true');
      for (const link of await links.all()) {
        // 맨 아래 「설정」 묶음(데이터와 개인 정보)은 서랍을 세로로 내려서 본다. 위쪽 자료·연결 링크는 내리지 않고 보인다.
        if ((await link.textContent()) === '데이터와 개인 정보') await link.evaluate(el => el.scrollIntoView({ block: 'center' }));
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

test('given 카카오 키 when 초대 화면에서 카카오톡으로 보내기 then 나만의 초대 링크를 공유 창에 넘긴다', async ({ page }) => {
  // given
  await open(page, { width: 390 });
  await page.evaluate(() => {
    document.body.dataset.kakaoKey = 'test-key';
    window.sent = [];
    window.Kakao = { isInitialized: () => false, init: key => { window.initKey = key; }, Share: { sendDefault: arg => window.sent.push(arg) } };
  });
  await page.getByRole('button', { name: '초대' }).click();
  const sheet = page.getByRole('dialog', { name: '코디 초대하기' });
  await expect(sheet.getByRole('textbox', { name: '내 초대 링크' })).toHaveValue('http://localhost:8080/i/k7m2p9x4qa');
  // when
  await sheet.getByRole('button', { name: '카카오톡으로 보내기' }).click();
  // then
  const sent = await page.evaluate(() => ({ key: window.initKey, arg: window.sent[0] }));
  expect(sent.key).toBe('test-key');
  expect(sent.arg.objectType).toBe('text');
  expect(sent.arg.text).toContain('코디');
  expect(sent.arg.link.mobileWebUrl).toBe('http://localhost:8080/i/k7m2p9x4qa');
  await expect(sheet.locator('#codiInviteNote')).toHaveText('카카오톡에서 초대할 친구를 고르세요.');
});

test('given 카카오 키·공유 창 없음 when 링크 복사 then 나만의 초대 링크를 복사한다', async ({ page, context }) => {
  // given
  await context.grantPermissions(['clipboard-read', 'clipboard-write'], { origin: 'http://localhost:8080' });
  await open(page, { width: 390 });
  await page.evaluate(() => { delete document.body.dataset.kakaoKey; delete window.Kakao; Object.defineProperty(navigator, 'share', { value: undefined }); });
  await page.getByRole('button', { name: '초대' }).click();
  const sheet = page.getByRole('dialog', { name: '코디 초대하기' });
  await expect(sheet.getByRole('textbox', { name: '내 초대 링크' })).toHaveValue(/\/i\/k7m2p9x4qa$/);
  // when
  await sheet.getByRole('button', { name: '휴대폰 공유' }).click();
  // then: 공유 창이 없으면 복사로 넘어간다
  await expect(sheet.locator('#codiInviteNote')).toHaveText('링크를 복사했어요. 카카오톡·문자에 붙여 넣으세요.');
  expect(await page.evaluate(() => navigator.clipboard.readText())).toBe('http://localhost:8080/i/k7m2p9x4qa');
});

test('given 내 링크로 3명 가입 when 390px에서 초대 화면을 열면 then 숫자만 보이고 주소록 찾기로 갈 수 있다', async ({ page }, testInfo) => {
  // given
  await open(page, { width: 390, joined: 3 });
  // when
  await page.getByRole('button', { name: '초대' }).click();
  // then
  const sheet = page.getByRole('dialog', { name: '코디 초대하기' });
  await expect(sheet.locator('#codiInviteJoined')).toHaveText('가입 3명');
  await expect(sheet.getByRole('link', { name: '주소록에서 찾기' })).toHaveAttribute('href', '/codi/contacts');
  for (const name of ['링크 복사', '카카오톡으로 보내기', '휴대폰 공유']) await expect(sheet.getByRole('button', { name })).toBeInViewport();
  await expect(sheet).not.toContainText(/보상|포인트|무료/);
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
  await page.screenshot({ path: require('node:path').resolve(__dirname, '../../docs/verification/codi-invite-link-20261208/01-invite-390.png') });
  // when / then: 닫으면 초대 버튼으로 돌아온다
  await sheet.getByRole('button', { name: '초대 닫기' }).click();
  await expect(sheet).toBeHidden();
  await expect(page.getByRole('button', { name: '초대' })).toBeFocused();
});
