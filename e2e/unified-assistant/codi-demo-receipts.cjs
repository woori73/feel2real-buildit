// Disposable app and MySQL; record the two human handoffs without sending or paying.
const fs=require('node:fs/promises');
const path=require('node:path');
const origin='http://127.0.0.1:18179';
const out=path.resolve('build/reports/codi-demo56');
(async()=>{
  const revision=require(path.join(path.dirname(require.resolve('playwright-core/package.json')),'browsers.json')).browsers.find(t=>t.name==='ffmpeg').revision;
  const dir=await fs.mkdtemp(path.join(require('node:os').tmpdir(),'codi-demo56-'));
  const ff=path.join(dir,'ffmpeg-'+revision);await fs.mkdir(ff);
  await fs.symlink(require('node:child_process').execFileSync('which',['ffmpeg'],{encoding:'utf8'}).trim(),path.join(ff,'ffmpeg-linux'));
  process.env.PLAYWRIGHT_BROWSERS_PATH=dir;
  const {chromium,expect}=require('@playwright/test');
  await fs.mkdir(out,{recursive:true});
  const browser=await chromium.launch({executablePath:process.env.CHROMIUM_PATH||'/usr/bin/google-chrome',args:['--no-sandbox']});
  const timing={};
  try {
    for(const [key,route] of [['published-five','/naesintest/school/codi-demo'],['share-test-bill',process.env.CODI_SHARE_PATH]]) {
      const ctx=await browser.newContext({viewport:{width:390,height:844},locale:'ko-KR',recordVideo:{dir:out,size:{width:390,height:844}}});
      await ctx.route(url=>url.origin!==origin,r=>r.abort());
      await ctx.addCookies([{name:'ACCESS_TOKEN',value:process.env.CODI_TEST_SESSION,url:origin}]);
      const page=await ctx.newPage();
      const start=performance.now();const res=await page.goto(origin+route);expect(res.status()).toBe(200);
      if(key==='published-five') {
        const row=page.locator('tr[data-exam]').filter({hasText:process.env.CODI_TEST_TITLE});
        await expect(row).toContainText('5문항'); await row.scrollIntoViewIfNeeded();
      } else {
        await expect(page.getByRole('button',{name:'카톡으로 보내기'})).toBeVisible();
        await expect(page.locator('main')).toContainText('1,200원');
      }
      timing[key]=Math.round(performance.now()-start);
      await page.screenshot({path:path.join(out,key+'.png')});
      await page.waitForTimeout(1200);
      const video=page.video();await ctx.close();await video.saveAs(path.join(out,key+'.webm'));await video.delete();
    }
    await fs.writeFile(path.join(out,'timing.json'),JSON.stringify(timing));
  } finally {await browser.close();await fs.rm(dir,{recursive:true});}
})().catch(e=>{console.error(e.message);process.exitCode=1;});
