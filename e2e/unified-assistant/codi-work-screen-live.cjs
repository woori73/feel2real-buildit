// Disposable MySQL rehearsal. The academy PC browser only opens the bundled synthetic form.
const { chromium, expect } = require('@playwright/test');
const path = require('node:path');
const fs = require('node:fs/promises');
const origin = 'http://127.0.0.1:18179';
const job = process.env.CODI_SCREEN_JOB;
const out = path.resolve('build/reports/codi-work-screen');

(async () => {
  await fs.mkdir(out, {recursive:true});
  const browser = await chromium.launch({executablePath:process.env.CHROMIUM_PATH || '/usr/bin/google-chrome',
    args:['--no-sandbox']});
  try {
    const pc = await browser.newContext({offline:true, viewport:{width:390,height:800}});
    const form = await pc.newPage();
    await form.setContent(await fs.readFile('tools/f2r-pc/hometax/preview.html','utf8'));
    const phone = await browser.newContext({viewport:{width:390,height:844}, locale:'ko-KR'});
    await phone.route(url => url.origin !== origin && url.protocol !== 'blob:', route => route.abort());
    await phone.addCookies([{name:'ACCESS_TOKEN',value:process.env.CODI_TEST_SESSION,url:origin}]);
    const page = await phone.newPage();
    const send = async sequence => {
      const image = await form.screenshot({type:'jpeg',quality:70});
      const response = await fetch(origin + '/api/codi-demo-worker/screens/' + job + '/frames/' + sequence,
        {method:'POST',headers:{'Content-Type':'image/jpeg','X-Codi-Screen-Ticket':process.env.CODI_SCREEN_TICKET},body:image});
      expect(response.status).toBe(204);
    };
    const response = await page.goto(origin + '/codi/work-screen/' + job);
    expect(response.status()).toBe(200);
    await expect(page.locator('#state')).toContainText('첫 화면');
    const start = performance.now();
    await send(0);
    await expect(page.locator('#state')).toHaveText('학원 PC에서 입력 중');
    await page.waitForFunction(() => document.querySelector('#frame').naturalWidth === 390);
    const first = Math.round(performance.now()-start);
    await page.screenshot({path:path.join(out,'pc-open-390.png')});
    let sequence = 0;
    const fields = {income_supply:'30,000',income_vat:'3,000',expense_supply:'10,000',expense_vat:'1,000'};
    for (const [field,amount] of Object.entries(fields)) {
      await form.locator('#' + field).evaluate((input,value) => input.value = value, amount);
      await send(++sequence);
    }
    await form.locator('#status').evaluate(node => node.textContent = '장부 2건 입력 완료 · 원장 확인 대기');
    await send(5);
    await expect(page.locator('#state')).toHaveText('입력 완료 · 원장 확인 대기');
    await page.locator('#frame').evaluate(img => img.decode());
    const complete = Math.round(performance.now()-start);
    await page.screenshot({path:path.join(out,'pc-filled-390.png')});
    await fs.writeFile(path.join(out,'timing.json'),JSON.stringify({firstFrameMs:first, formReadyMs:complete, viewport:[390,844]},null,2));
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error.message); process.exitCode=1; });
