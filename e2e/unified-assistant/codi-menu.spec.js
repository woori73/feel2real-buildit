const { test, expect } = require('@playwright/test');
const { open } = require('./codi-agent-fixture.cjs');

test.use({ isMobile: true, hasTouch: true });

for (const width of [360, 390]) {
  for (const scale of [100, 130, 150, 200]) {
    test(`given ${width}px 글자 ${scale}% when 코디 메뉴를 열면 then 모든 링크가 스크롤 없이 보인다`, async ({ page }, testInfo) => {
      // given
      await open(page, { width, academyName: '코디 검증용 학원' });
      await expect(page.locator('#codiMenu')).toBeHidden();
      await page.locator('#codiMenuButton').click();
      const nav = page.getByRole('navigation', { name: '학원 업무 메뉴' });
      const links = nav.getByRole('link');

      // when: mobile text adjustment enlarges rendered text even where CSS font-size is capped in vw.
      await page.evaluate(scale => { document.documentElement.style.webkitTextSizeAdjust = scale + '%'; }, scale);
      await expect(links.last()).toHaveCSS('font-size', (16 * scale / 100) + 'px');

      // then
      await expect(links).toHaveText(['세팅 3/3 완료', '받은 자료함', '내 AI 연결하기', '코디 기억 설정']);
      for (const link of await links.all()) {
        await expect(link).toBeInViewport({ ratio: 1 });
        const fullyVisible = await link.evaluate(el => {
          const text = document.createRange();
          text.selectNodeContents(el);
          const box = text.getBoundingClientRect();
          const menu = el.parentElement.getBoundingClientRect();
          return box.left >= menu.left && box.right <= menu.right &&
            [box.left + 1, box.right - 1].every(x =>
              el.contains(document.elementFromPoint(x, (box.top + box.bottom) / 2)));
        });
        expect(fullyVisible).toBe(true);
      }
      for (const area of [nav, page.locator('#codiChat'), page.locator('html')]) {
        expect(await area.evaluate(el => el.scrollWidth - el.clientWidth)).toBeLessThanOrEqual(0);
      }
      await testInfo.attach(`menu-${width}-${scale}`, { body: await page.screenshot(), contentType: 'image/png' });
    });
  }
}
