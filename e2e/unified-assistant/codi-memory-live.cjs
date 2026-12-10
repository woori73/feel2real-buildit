// Real Spring, authenticated synthetic academy and disposable MySQL. Save only synthetic UI evidence.
const fs = require('node:fs/promises');
const path = require('node:path');
const {spawnSync} = require('node:child_process');
const origin = 'http://127.0.0.1:18179';
const out = path.resolve('build/reports/codi-person-memory');

(async () => {
  await fs.mkdir(out,{recursive:true});
  // The runner provides system Chromium and ffmpeg, without Playwright's browser downloads.
  const ffmpeg = spawnSync('which',['ffmpeg'],{encoding:'utf8'}).stdout.trim();
  if (!ffmpeg) throw Error('ffmpeg is required for the 390px recording');
  const registry = require(path.join(path.dirname(require.resolve('playwright-core/package.json')),'browsers.json'));
  const revision = registry.browsers.find(tool => tool.name==='ffmpeg').revision;
  const local = await fs.mkdtemp(path.join(require('node:os').tmpdir(),'codi-memory-ffmpeg-'));
  const dir = path.join(local,'ffmpeg-'+revision);
  await fs.mkdir(dir);
  await fs.symlink(ffmpeg,path.join(dir,'ffmpeg-linux'));
  process.env.PLAYWRIGHT_BROWSERS_PATH=local;
  const {chromium,expect} = require('@playwright/test');
  const browser=await chromium.launch({executablePath:process.env.CHROMIUM_PATH||'/usr/bin/google-chrome',args:['--no-sandbox']});
  try {
    const context=await browser.newContext({viewport:{width:390,height:844},locale:'ko-KR',recordVideo:{dir:out,size:{width:390,height:844}}});
    await context.addCookies([{name:'ACCESS_TOKEN',value:process.env.CODI_TEST_SESSION,url:origin}]);
    await context.route(url=>url.origin!==origin,route=>route.abort());
    const page=await context.newPage();
    page.on('dialog',d=>d.accept());
    const start=performance.now();
    const result=await page.goto(origin+'/codi/memories');
    expect(result.status()).toBe(200);
    await expect(page.getByText('전화 상담을 선호해요.',{exact:true})).toBeVisible();
    const openMs=Math.round(performance.now()-start);
    await page.screenshot({path:path.join(out,'person-card-390.png')});
    const contact=page.locator('#CONTACT');
    await contact.getByRole('switch',{name:'학부모 연락처 기억'}).click();
    await contact.getByRole('button',{name:'카드 추가'}).click();
    await page.getByLabel('대상',{exact:true}).fill('시연별 어머님');
    await page.getByLabel('기억할 내용').fill('010-0000-0046');
    const save=performance.now();
    await page.getByRole('button',{name:'저장',exact:true}).click();
    await expect(contact.getByText('•••• 0046',{exact:true})).toBeVisible();
    const saveMs=Math.round(performance.now()-save);
    await page.reload();
    await expect(contact.getByText('•••• 0046',{exact:true})).toBeVisible();
    const video=page.video();
    await context.close();
    await video.saveAs(path.join(out,'person-memory-390.webm'));
    await video.delete();
    await fs.writeFile(path.join(out,'timing.json'),JSON.stringify({openMs,saveMs,viewport:[390,844]},null,2));
  } finally { await browser.close(); await fs.rm(local,{recursive:true}); }
})().catch(e=>{console.error(e.message); process.exitCode=1;});
