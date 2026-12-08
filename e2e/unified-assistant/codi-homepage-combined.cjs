const fs = require('node:fs/promises');
const path = require('node:path');
const origin = 'http://127.0.0.1:18179';
const out = path.resolve('build/reports/codi-homepage');
(async () => {
  await fs.mkdir(out,{recursive:true});
  const ffmpeg = require('node:child_process').execFileSync('which',['ffmpeg'],{encoding:'utf8'}).trim();
  const revision = require(path.join(path.dirname(require.resolve('playwright-core/package.json')),'browsers.json')).browsers.find(t=>t.name==='ffmpeg').revision;
  const ffDir=await fs.mkdtemp(path.join(require('node:os').tmpdir(),'hp-ff-'));
  const ff=path.join(ffDir,'ffmpeg-'+revision);
  await fs.mkdir(ff); await fs.symlink(ffmpeg,path.join(ff,'ffmpeg-linux'));
  process.env.PLAYWRIGHT_BROWSERS_PATH=ffDir;
  const {chromium,expect}=require('@playwright/test');
  const browser=await chromium.launch({executablePath:process.env.CHROMIUM_PATH||'/usr/bin/google-chrome',args:['--no-sandbox']});
  try {
    const context=await browser.newContext({viewport:{width:390,height:844},recordVideo:{dir:out,size:{width:390,height:844}},locale:'ko-KR'});
    await context.addCookies([{name:'ACCESS_TOKEN',value:process.env.CODI_TEST_SESSION,url:origin},
      {name:'codi_setup_later',value:process.env.CODI_TEST_SETUP,url:origin}]);
    await context.route(url=>url.origin!==origin,r=>r.abort());
    const page=await context.newPage();
    await page.goto(origin+'/codi');
    await expect(page.locator('#codiWorkCommand')).toBeEditable();
    const timing={};
    async function say(key,text,reply) {
      await page.locator('#codiWorkCommand').fill(text);
      const start=performance.now(); await page.locator('#codiWorkSend').click();
      await expect(page.getByText(reply,{exact:true})).toBeVisible({timeout:12000});
      timing[key]=Math.round(performance.now()-start);
    }
    const start=performance.now();
    await say('generateMs','우리 학원 홈페이지 만들어 줘','첫 작업본을 만들었어요.');
    const frame=page.locator('#codiHpPreview iframe');
    await expect(frame).toBeVisible({timeout:8000});
    await expect(frame).toHaveAttribute('src',/\/tutor\/academy\/preview/);
    await expect(page.frameLocator('#codiHpPreview iframe').getByText('가명 달빛학원',{exact:true}).first()).toBeVisible({timeout:10000});
    timing.visiblePreviewMs=Math.round(performance.now()-start);
    await page.screenshot({path:path.join(out,'draft.png')});
    await say('designMs','초록색으로 바꾸고 상담 버튼을 넣어 줘','색과 상담 버튼을 바꿨어요.');
    const png=await page.evaluate(()=>{const c=document.createElement('canvas'); c.width=c.height=80;const g=c.getContext('2d');g.fillStyle='#367b68';g.fillRect(0,0,80,80);g.fillStyle='#f0ead6';g.fillRect(22,18,36,44);return c.toDataURL('image/png').split(',')[1];});
    await page.locator('#codiPhotoInput').setInputFiles({name:'sample.png',mimeType:'image/png',buffer:Buffer.from(png,'base64')});
    await say('attachMs','첨부 사진을 홈페이지 원장 사진에 넣어 줘','첨부 사진을 넣었어요.');
    await say('undoMs','방금 거 취소','직전 사진을 되돌렸어요.');
    await say('reviewMs','홈페이지 게시해 줘','작업본을 확인하고 게시해 주세요.');
    const button=page.getByRole('button',{name:'홈페이지 게시',exact:true});
    await expect(button).toBeVisible();
    await page.screenshot({path:path.join(out,'review.png')});
    const approved=performance.now();await button.click();
    await expect(page.getByText('승인한 작업본을 학원 홈페이지에 게시했습니다.',{exact:true})).toBeVisible();
    timing.publishMs=Math.round(performance.now()-approved);timing.totalMs=Math.round(performance.now()-start);
    await page.screenshot({path:path.join(out,'published.png')});
    const v=page.video();await context.close();await v.saveAs(path.join(out,'homepage-combined.webm'));await v.delete();
    await fs.writeFile(path.join(out,'timing.json'),JSON.stringify(timing));
  } finally {await browser.close();await fs.rm(ffDir,{recursive:true});}
})().catch(e=>{console.error(e.message);process.exitCode=1;});
