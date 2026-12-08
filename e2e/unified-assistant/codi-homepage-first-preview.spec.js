const {test, expect} = require('@playwright/test');
const {open, say} = require('./codi-agent-fixture.cjs');

test('given an academy without a draft when the first edit arrives then preview opens and the next message can be sent', async ({page}) => {
  const session = await open(page, {width:390, height:844, academyName:'가명 달빛학원'});
  await expect(page.locator('.codi-bar nav #codiHpToggle')).toHaveCount(0);
  await page.route('**/tutor/academy/preview?*', route => route.fulfill({contentType:'text/html', body:'<h1>가명 달빛학원</h1>'}));
  await page.evaluate(() => window.dispatchEvent(new CustomEvent('codi-homepage-edited', {detail:1})));
  await expect(page.frameLocator('#codiHpPreview iframe').getByRole('heading', {name:'가명 달빛학원'})).toBeVisible();
  await expect(page.getByRole('button',{name:'홈페이지',exact:true})).toBeVisible();
  await say(page,'상담 버튼을 바꿔 줘');
  await expect.poll(() => session.calls.at(-1)?.message).toBe('상담 버튼을 바꿔 줘');
});
