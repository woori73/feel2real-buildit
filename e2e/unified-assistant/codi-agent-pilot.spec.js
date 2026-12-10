const {test,expect}=require('@playwright/test');
const {open,say}=require('./codi-agent-fixture.cjs');

test('given a delayed conversation script when the page opens then session restore and the first menu click work', async ({page}) => {
  let release;
  const workScriptReady = new Promise(resolve => { release = resolve; });
  const opening = open(page, {workScriptReady});
  const menu = page.getByRole('button', {name:'메뉴 열기'});
  try {
    await expect(menu).toBeDisabled();
  } finally {
    release();
    await opening;
  }
  await menu.click();
  await expect(page.getByRole('link', {name:'세팅 3/3 완료'})).toBeVisible();
  await expect(page.locator('#codiWorkspaceName')).toHaveText('원장님의 학원');
});

test('given a Claude default when choosing ChatGPT then the next turn and a reload keep that choice', async ({page}) => {
  const {calls} = await open(page, {agentEngine:true, toolsConnected:true, width:390});
  const menu = page.getByRole('button', {name:'메뉴 열기'});
  const model = page.getByRole('combobox', {name:'답변 모델'});
  await menu.click();
  await expect(model).toHaveValue('claude');
  expect((await model.boundingBox()).height).toBeGreaterThanOrEqual(44);
  await model.selectOption('chatgpt');
  await page.getByRole('button', {name:'메뉴 닫기'}).click();
  await say(page, '이번 달 장부를 확인해 줘');
  await expect.poll(() => calls.at(-1)?.brain).toBe('chatgpt');

  await page.reload();
  await menu.click();
  await expect(model).toHaveValue('chatgpt');
});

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
  await expect(page.locator('#codiGradingPhotos')).toBeHidden();
  await page.getByRole('button', {name:'사진 찍기',exact:true}).click();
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

test('given a web phone when the camera is tapped then the rear camera picker opens without sending', async ({page}) => {
  const {calls} = await open(page, {width:360});
  const picker = page.waitForEvent('filechooser');
  await page.getByRole('button', {name:'사진 찍기',exact:true}).click();
  const chooser = await picker;
  expect(await chooser.element().getAttribute('capture')).toBe('environment');
  await chooser.setFiles({name:'sample.jpg',mimeType:'image/jpeg',buffer:Buffer.from('example')});
  await expect(page.locator('#codiPhotoList li')).toHaveCount(1);
  expect(calls).toHaveLength(0);
});

test('given a captured photo when asking for a description then the general conversation receives the same attachment', async ({page}) => {
  await open(page, {agentEngine:true,width:390});
  await page.evaluate(()=>{
    const data = document.createElement('canvas').toDataURL('image/jpeg').split(',')[1];
    window.Capacitor={isNativePlatform:()=>true,Plugins:{Camera:{getPhoto:async()=>({base64String:data})}}};
  });
  let multipart;
  await page.route('**/codi-agent/conversation*', async route=>{
    multipart=route.request().postDataBuffer().toString('utf8');
    await route.fulfill({json:{conversationId:'sample',message:'사진 설명입니다.',cards:[]}});
  });
  await page.getByRole('button',{name:'사진 찍기',exact:true}).click();
  await expect(page.locator('#codiPhotoList li')).toHaveCount(1);
  expect(multipart).toBeUndefined();
  await say(page,'이 사진을 설명해 줘');
  await expect.poll(()=>multipart).toContain('이 사진을 설명해 줘');
  expect(multipart).toContain('photo-1.jpg');
  expect(multipart).not.toContain('studentId');
});

test('given an admin agent session when a long answer streams then usage appears only after enabling diagnostics', async ({page}) => {
  await open(page, {agentEngine:true,role:"ADMIN"});
  const question = '자료 '.repeat(4000);
  await page.route(url => url.pathname.endsWith('/codi-agent/conversation') && url.searchParams.has('stream'),
    async route => {
      expect(route.request().postDataJSON().message).toBe(question.trim());
      const answer = {conversationId:'sample', message:'최종 답변', cards:[], model:'시범 모델',
        usage:{input:101,output:17,cacheRead:90,cacheWrite:8}};
      await route.fulfill({contentType:'application/x-ndjson',body:
        JSON.stringify({text:'중간 본문'})+'\n'+JSON.stringify({answer})+'\n'});
    });
  await say(page, question.trim());
  await expect(page.locator('#codiWorkLog')).toContainText('최종 답변');
  await expect(page.locator('.codi-model-info')).toBeHidden();
  await page.locator('#codiMenuButton').click();
  await page.getByLabel('답변 진단 정보').check();
  await expect(page.locator('.codi-model-info')).toBeVisible();
  await expect(page.locator('.codi-model-info')).toContainText('입력 101 · 출력 17 · 캐시 읽기 90 · 캐시 쓰기 8');
  await expect(page.locator('#codiWorkLog')).not.toContainText('중간 본문');
});
