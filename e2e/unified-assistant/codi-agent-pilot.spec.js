const {test,expect}=require('@playwright/test');
const {open,say}=require('./codi-agent-fixture.cjs');

test('given a deadline table when Claude answers then render safe links, emphasis and cells',async ({page})=>{
  await open(page);
  await page.route('**/api/dashboard/codi-agent/conversation',route=>route.fulfill({json:{
    conversationId:'sample',cards:[],message:'**마감 순**\n| 사업 | 마감 |\n| --- | --- |\n| [시험 공고](https://example.org) | 12/9 |\n- <img src=x onerror=alert(1)>'
  }}));
  await say(page,'정부지원 공고 마감 순으로');
  await expect(page.locator('#codiWorkLog strong')).toHaveText('마감 순');
  await expect(page.locator('#codiWorkLog table a')).toHaveAttribute('href','https://example.org/');
  await expect(page.locator('#codiWorkLog li')).toHaveText('<img src=x onerror=alert(1)>');
  await expect(page.locator('#codiWorkLog img')).toHaveCount(0);
});

test('given a native camera when it returns after session revalidation then retain both captures only for the same owner',async ({page})=>{
  await open(page);
  await page.evaluate(()=>{
    window.Capacitor={isNativePlatform:()=>true,Plugins:{Camera:{getPhoto:async()=>{
      window.dispatchEvent(new CustomEvent('codi-session',{detail:null}));
      return {base64String:btoa('synthetic-image')};
    }}}};
  });
  await page.locator('#codiPhotoToggle').click();
  await page.locator('#codiCapture').click();
  // Same authenticated owner returns from the native Activity.
  await page.evaluate(()=>document.dispatchEvent(new Event('visibilitychange')));
  await expect(page.locator('#codiPhotoList li')).toHaveCount(1);
  await page.locator('#codiCapture').click();
  await page.evaluate(()=>document.dispatchEvent(new Event('visibilitychange')));
  await expect(page.locator('#codiPhotoList li')).toHaveCount(2);
  await page.locator('#codiCapture').click();
  await page.evaluate(()=>window.dispatchEvent(new CustomEvent('codi-session',{detail:{principal:'different-owner'}})));
  await expect(page.locator('#codiPhotoList li')).toHaveCount(0);
});
