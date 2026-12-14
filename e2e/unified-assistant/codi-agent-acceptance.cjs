// Real Spring and disposable MySQL, no intercepted responses. Only aggregate timings leave this process.
const {chromium,expect}=require('@playwright/test');
(async()=>{
  const url=new URL('http://127.0.0.1:'+Number(process.env.CODI_TEST_PORT));
  const browser=await chromium.launch({executablePath:process.env.CHROMIUM_PATH||'/usr/bin/google-chrome',args:['--no-sandbox']});
  try {
    const context=await browser.newContext({viewport:{width:390,height:844},locale:'ko-KR'});
    await context.addCookies([
      {name:'ACCESS_TOKEN',value:process.env.CODI_TEST_SESSION,url:url.href},
      {name:'codi_setup_later',value:process.env.CODI_TEST_SETUP,url:url.href}
    ]);
    const page=await context.newPage();
    const [session] = await Promise.all([
      page.waitForResponse(r => r.url() === url.href+'api/dashboard/codi-agent/session'),
      page.goto(url.href+'codi')
    ]);
    expect(session.status()).toBe(200);
    const approve=page.getByRole('button',{name:'승인하고 기록',exact:true});
    if(process.argv[2]==='draft'){
      await page.locator('#codiWorkCommand').fill('준호 3시에 왔어');
      const send=page.locator('#codiWorkSend');
      await expect(send).toBeEnabled();
      const start=performance.now();
      await send.click();
      await expect(approve).toBeVisible();
      await expect(page.locator('#codiWorkLog')).toContainText(/준호 · \d{4}-\d{2}-\d{2} 15:00 · 등원/);
      console.log('draftMs='+Math.round(performance.now()-start));
    } else {
      await expect(approve).toBeEnabled();
      const endpoint='/api/dashboard/codi-agent/conversation';
      const posted=page.waitForRequest(r=>new URL(r.url()).pathname===endpoint && r.method()==='POST');
      const start=performance.now();
      await approve.click();
      await expect(page.locator('#codiWorkLog')).toContainText('승인한 내용을 기록했습니다.');
      console.log('approveMs='+Math.round(performance.now()-start));
      const body=(await posted).postData();
      const replay=await page.evaluate(async ({endpoint,body})=>(await fetch(endpoint,{method:'POST',headers:{'Content-Type':'application/json'},body})).status,{endpoint,body});
      expect(replay).toBe(200);
    }
  } finally {await browser.close();}
})().catch(e=>{console.error(e);process.exitCode=1;});
