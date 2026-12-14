// Render real server pages from the disposable MySQL rehearsal. Leave sending and payment to people.
const {chromium,expect}=require('@playwright/test');
const path=require('node:path');
(async()=>{
  const origin='http://127.0.0.1:18179';
  const browser=await chromium.launch({executablePath:process.env.CHROMIUM_PATH||'/usr/bin/google-chrome',args:['--no-sandbox']});
  try {
    const page=await browser.newPage({viewport:{width:390,height:844},locale:'ko-KR'});
    await page.route(url=>url.origin!==origin,route=>route.abort());
    await page.context().addCookies([{name:'ACCESS_TOKEN',value:process.env.CODI_TEST_SESSION,url:origin}]);
    for (const [file,route,check] of [
      ['published-five','/naesintest/school/codi-demo',async()=>{
        const row=page.locator('tr[data-exam]').filter({hasText:process.env.CODI_TEST_TITLE});
        await expect(row).toContainText('5문항');
        await row.scrollIntoViewIfNeeded();
      }],
      ['share-test-bill',process.env.CODI_SHARE_PATH,async()=>{
        await expect(page.getByRole('button',{name:'카톡으로 보내기'})).toBeVisible();
        await expect(page.locator('main')).toContainText('1,200원');
      }]
    ]) {
      const start=performance.now();
      const response=await page.goto(origin+route);
      expect(response.status()).toBe(200);
      await check();
      console.log(file,Math.round(performance.now()-start)+'ms');
      if(process.env.CODI_CAPTURE_DIR) await page.screenshot({path:path.join(process.env.CODI_CAPTURE_DIR,file+'.png')});
    }
  } finally {await browser.close();}
})().catch(e=>{console.error(e.message);process.exitCode=1;});
