const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

test('given 두 도구 when 결과 수신 then 접힌 카드 하나와 펼친 두 줄·실패 상태', async ({page}, info) => {
  await open(page,{width:390,height:844,agentEngine:true,toolsConnected:true,academyName:'가람 시연 학원'});
  // Control delivery across network chunks so that the first assertion runs before any result exists.
  await page.evaluate(() => {
    const original=window.fetch;
    window.fetch=(url, options) => {
      if (!String(url).endsWith('/conversation?stream')) return original(url,options);
      return Promise.resolve(new Response(new ReadableStream({start(controller) {
        window.emitToolFrame = frame => controller.enqueue(new TextEncoder().encode(JSON.stringify(frame)+'\n'));
        window.endToolStream = () => controller.close();
        window.emitToolFrame({tool:{index:1,label:'수강료 현황 확인',status:'running'}});
      }}),{headers:{'Content-Type':'application/x-ndjson'}}));
    };
  });
  await say(page,'오늘 우리 학원 할 일 정리해 줘');
  const card=page.locator('details.codi-tool-trace'), title=card.locator('summary');
  await expect.poll(() => page.evaluate(() => Boolean(window.emitToolFrame))).toBe(true);
  await expect(card).toHaveCount(0);
  await page.evaluate(()=>{
    const steps=[{index:1,label:'수강료 현황 확인',status:'done',summary:'결과 2건을 확인했습니다.'},
      {index:2,label:'출결 이력 확인',status:'failed',summary:'결과를 받지 못했습니다.'}];
    window.emitToolFrame({tool:steps[0]});
    window.emitToolFrame({tool:{...steps[1],status:'running',summary:''}});
    window.emitToolFrame({tool:steps[1]});
    window.emitToolFrame({answer:{conversationId:'synthetic-room',message:'이번 달 청구가 2건 있습니다. 출결 조회는 다시 확인해 주세요.',tools:steps,cards:[],model:'test'}});
    window.endToolStream();
  });
  await expect(page.getByText('이번 달 청구가 2건 있습니다. 출결 조회는 다시 확인해 주세요.')).toBeVisible();
  await expect(card).toHaveCount(1);
  // 원장 화면에는 처리 내역이 보이지 않는다(원장 2026-12-14). 진단 정보를 켠 관리자에게만 보인다.
  await expect(card).toBeHidden();
  await page.evaluate(() => document.getElementById('codiChat').classList.add('debug-model'));
  await expect(title).toHaveText('처리 내역');
  await expect(card.locator('.codi-model-info')).toBeHidden();
  await expect(card.locator('ul')).toBeHidden();
  await capture('folded');
  await title.click();
  await expect(card.locator('.codi-model-info')).toBeVisible();
  await expect(card.locator('li')).toHaveCount(2);
  await expect(card.locator('li').first()).toContainText('✓ 수강료 현황 확인');
  await expect(card.locator('li').last()).toContainText('! 출결 이력 확인');
  await capture('expanded');
  async function capture(state) {
    const path=info.outputPath('390-'+state+'.png');
    await page.screenshot({path});
    await info.attach(state,{path,contentType:'image/png'});
  }
});

test('given 미연결 원장 when 첫 동의 then 화면 이동 없이 연결하고 다시 열어도 카드 숨김',async ({page})=>{
  const options={agentEngine:true,toolsConnected:false};
  await open(page,options);
  let calls=0;
  await page.route('**/codi/agent/connect',route=>{
    expect(route.request().method()).toBe('POST');
    expect(route.request().postDataJSON()).toEqual({accepted:true});
    calls++; options.toolsConnected=true;
    return route.fulfill({json:{connected:true}});
  });
  await expect(page.locator('#codiAgentConnect')).toBeVisible();
  await page.getByRole('button',{name:'동의하고 연결'}).click();
  await expect(page.locator('#codiAgentConnect')).toBeHidden();
  await page.reload();
  await expect(page.locator('#codiWorkCommand')).toBeEditable();
  await expect(page.locator('#codiAgentConnect')).toBeHidden();
  expect(calls).toBe(1);
});

test('given 저장한 학원 할 일 답변 when 원장이 다시 열면 then 수강료·수업·출결 카드 복원', async ({page},info)=>{
  const question='오늘 우리 학원 할 일 정리해 줘';
  const tools=['수강료 현황 확인','반과 수업 확인','출결 이력 확인'].map((label,i)=>({
    index:i+1,label,status:'done',summary:['해당 항목이 없습니다.','결과 2건을 확인했습니다.','결과 1건을 확인했습니다.'][i]
  }));
  await open(page,{width:390,height:844,agentEngine:true,toolsConnected:true,role:'ADMIN',
    greeting:{lines:['오늘 수업은 두 반입니다.'],suggestions:['오늘 수업 보여 줘']}});
  await page.route('**/api/dashboard/codi-agent/session',route=>route.fulfill({json:{
    academyName:'가람 시연 학원',agentEngine:true,toolsConnected:true,
    conversations:[{conversationId:'demo-room',turns:[{question,
      reply:'이번 달 청구는 0건입니다.\n오늘 수업은 두 반입니다.\n장기 미등원 학생 1명의 출결을 확인해 주세요.',model:'시연 모델',tools,cards:[]}]}]
  }}));
  await page.reload();
  const card=page.locator('.codi-tool-trace');
  await expect(card).toBeHidden();
  await page.locator('#codiMenuButton').click();
  await page.locator('#codiSettingsOpen').click();
  await page.locator('#codiAdvanced > summary').click();
  await page.getByLabel('답변 진단 정보').check();
  await page.keyboard.press('Escape');
  await expect(card.locator('summary')).toHaveText('처리 내역');
  await expect(card.locator('li').first()).toBeHidden();
  await expect(page.locator('.codi-model-info')).toBeHidden();
  for (const state of ['folded','expanded']) {
    if (state==='expanded') await card.locator('summary').click();
    const path=info.outputPath('daily-'+state+'.png');
    await page.screenshot({path});
    await info.attach(state,{path,contentType:'image/png'});
  }
  await expect(card.locator('li')).toHaveCount(3);
  await expect(page.locator('.codi-model-info')).toContainText('시연 모델');
});
