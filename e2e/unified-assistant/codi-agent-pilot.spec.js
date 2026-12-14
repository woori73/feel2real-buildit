const {test,expect}=require('@playwright/test');
const {open,say}=require('./codi-agent-fixture.cjs');
// 카메라는 입력창의 ＋(사진·파일 첨부) 안에 있다(Claude 앱처럼). 열고 누른다.
async function tapCamera(page) {
  if (await page.locator('#codiGradingPhotos').isHidden()) await page.getByRole('button', {name:'사진·파일 첨부', exact:true}).click();
  await page.getByRole('button', {name:'사진 찍기', exact:true}).click();
}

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
  await expect(page.getByRole('navigation', {name:'메뉴'}).getByRole('button', {name:'설정'})).toBeVisible();
  await expect(page.locator('#codiWorkspaceName')).toHaveText('원장님의 학원');
});

test('given automatic selection when choosing ChatGPT then the next turn and a reload keep that choice', async ({page}) => {
  const {calls} = await open(page, {agentEngine:true, toolsConnected:true, width:390});
  const menu = page.getByRole('button', {name:'메뉴 열기'});
  // 답변 AI는 설정 → 접힌 「고급」 안의 세 단추(자동·Claude·ChatGPT). 자동 글자는 짧게 「자동」.
  const choices = page.getByRole('radiogroup', {name:/답변 AI/}).getByRole('radio');
  const openAdvanced = async () => {
    await menu.click();
    await page.locator('#codiSettingsOpen').click();
    await expect(choices.first()).toBeHidden();
    await page.locator('#codiAdvanced > summary').click();
  };
  await openAdvanced();
  await expect(choices).toHaveText(['자동', 'Claude', 'ChatGPT']);
  await expect(choices.first()).toHaveAttribute('aria-checked', 'true');
  expect((await choices.first().boundingBox()).height).toBeGreaterThanOrEqual(40);
  await choices.nth(2).click();
  await page.getByRole('button', {name:'설정 닫기'}).click();
  await say(page, '이번 달 장부를 확인해 줘');
  await expect.poll(() => calls.at(-1)?.brain).toBe('chatgpt');

  await page.reload();
  await openAdvanced();
  await expect(choices.nth(2)).toHaveAttribute('aria-checked', 'true');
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
  await tapCamera(page);
  // Same authenticated owner returns from the native Activity.
  await page.evaluate(()=>document.dispatchEvent(new Event('visibilitychange')));
  await expect(page.locator('#codiPhotoList li')).toHaveCount(1);
  await tapCamera(page);
  await page.evaluate(()=>document.dispatchEvent(new Event('visibilitychange')));
  await expect(page.locator('#codiPhotoList li')).toHaveCount(2);
  await tapCamera(page);
  await page.evaluate(()=>window.dispatchEvent(new CustomEvent('codi-session',{detail:{principal:'different-owner'}})));
  await expect(page.locator('#codiPhotoList li')).toHaveCount(0);
});

test('given a web phone when the camera is tapped then the rear camera picker opens without sending', async ({page}) => {
  const {calls} = await open(page, {width:360});
  const picker = page.waitForEvent('filechooser');
  await tapCamera(page);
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
  await tapCamera(page);
  await expect(page.locator('#codiPhotoList li')).toHaveCount(1);
  expect(multipart).toBeUndefined();
  await say(page,'이 사진을 설명해 줘');
  await expect.poll(()=>multipart).toContain('이 사진을 설명해 줘');
  expect(multipart).toContain('photo-1.jpg');
  expect(multipart).not.toContain('studentId');
});

test('given an admin agent session when a long answer streams then usage appears in expanded details after enabling diagnostics', async ({page}) => {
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
  await page.locator('#codiSettingsOpen').click();
  await page.locator('#codiAdvanced > summary').click();
  await page.getByLabel('답변 진단 정보').check();
  await page.getByRole('button', {name:'설정 닫기'}).click();
  await expect(page.locator('.codi-model-info')).toBeHidden();
  await page.getByText('처리 내역', {exact:true}).click();
  await expect(page.locator('.codi-model-info')).toBeVisible();
  await expect(page.locator('.codi-model-usage')).toContainText('입력 101 · 출력 17 · 캐시 읽기 90 · 캐시 쓰기 8');
  await expect(page.locator('#codiWorkLog')).not.toContainText('중간 본문');
});


test('given split Markdown on a 390px phone when the answer ends then headings, list, table, and one source chip render', async ({page}) => {
  await open(page, {agentEngine:true, toolsConnected:true, width:390});
  const url = 'https://example.test/long-reference';
  const chunks = ['##', '# 자료 확인\n- **수업** `1회`\n', '| 항목 | 내용 |\n| --- | --- |\n',
    '| 확인 | ' + '가'.repeat(140) + ' |\n', '```html\n<button onfocus="alert(1)">예시</button>\n```\n',
    url + '\n[출처 확인](' + url + ')\n[위험](javascript:alert(1))'];
  const answer = {conversationId:'sample', message:chunks.join(''), cards:[]};
  await page.route(url => url.pathname.endsWith('/codi-agent/conversation') && url.searchParams.has('stream'),
    route => route.fulfill({contentType:'application/x-ndjson',body:
      [...chunks.map(text => ({text})), {answer}].map(frame => JSON.stringify(frame)).join('\n') + '\n'}));
  await say(page, '이 자료를 확인해 줘');
  const message = page.locator('#codiWorkLog .codi-answer').last();
  await expect(message.getByRole('heading', {name:'자료 확인'})).toBeVisible();
  await expect(message.locator('li strong')).toHaveText('수업');
  await expect(message.locator('pre code')).toContainText('<button');
  await expect(message.locator('pre button')).toHaveCount(0);
  // 같은 주소는 출처 칩 하나로만 보인다(이름은 사이트 이름)
  await expect(message.getByRole('link')).toHaveCount(1);
  await expect(message.getByRole('link')).toHaveAttribute('href', url);
  await expect(message).not.toContainText(/###|\*\*|\| --- \||https:\/\//);
  expect(await page.locator('html').evaluate(el => el.scrollWidth - el.clientWidth)).toBe(0);
  expect(await message.locator('.codi-table-scroll').evaluate(el => el.scrollWidth - el.clientWidth)).toBe(0);
});
