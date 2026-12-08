// Real owner session in the disposable MySQL test application. All names are synthetic.
const fs = require('node:fs/promises');
const path = require('node:path');
const {chromium, expect} = require('@playwright/test');
const origin = 'http://127.0.0.1:18179';
const out = path.resolve('build/reports/codi-homepage');

(async () => {
  await fs.mkdir(out,{recursive:true});
  const browser = await chromium.launch({executablePath:process.env.CHROMIUM_PATH || '/usr/bin/google-chrome',args:['--no-sandbox']});
  try {
    const context = await browser.newContext({viewport:{width:390,height:844},locale:'ko-KR'});
    await context.addCookies([
      {name:'ACCESS_TOKEN',value:process.env.CODI_TEST_SESSION,url:origin},
      {name:'codi_setup_later',value:process.env.CODI_TEST_SETUP,url:origin}
    ]);
    await context.route(url => url.origin !== origin, route => route.abort());
    const page = await context.newPage();
    const start = performance.now();
    await page.goto(origin+'/codi');
    const publish = page.getByRole('button',{name:'홈페이지 게시',exact:true});
    await expect(publish).toBeVisible({timeout:15000});
    const restoredMs = Math.round(performance.now()-start);
    const previewStart = performance.now();
    const popupReady = context.waitForEvent('page');
    await page.getByRole('link',{name:'작업본 미리보기'}).click();
    const preview = await popupReady;
    await preview.waitForURL(origin+'/tutor/academy/preview');
    await preview.waitForLoadState('domcontentloaded');
    await preview.close();
    const previewMs = Math.round(performance.now()-previewStart);
    await page.screenshot({path:path.join(out,'before.png')});
    const submit = performance.now();
    await publish.click();
    await expect(page.getByText('승인한 작업본을 학원 홈페이지에 게시했습니다.',{exact:true})).toBeVisible();
    const publishedMs = Math.round(performance.now()-submit);
    await page.screenshot({path:path.join(out,'published.png')});
    await fs.writeFile(path.join(out,'timing.json'),JSON.stringify({restoredMs,previewMs,publishedMs}));
  } finally { await browser.close(); }
})().catch(error => {console.error(error.message); process.exitCode=1;});
