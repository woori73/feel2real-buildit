const {test,expect}=require('@playwright/test');
const {open}=require('./codi-agent-fixture.cjs');
const cards=require('../../src/main/resources/codi/task_catalog.json');
const api='**/api/dashboard/codi-agent/catalog';
for (const [label,facts,connection] of [
  ['금고 미준비',null,'처음 한 번 연결'],
  ['홈택스 저장',['홈택스 비밀번호 있음'],'승인 한 번'],
  ['홈택스 꺼짐',['홈택스 비밀번호 있음 · 사용 꺼짐'],'처음 한 번 연결']
]) {
  test('given '+label+' when 390px 둘러보기에서 시작 then 입력만 채우고 연결 상태를 표시한다',async({page}, info)=>{
    const state=await open(page,{width:390});
    const clicks=[];
    await page.route(api,route=>route.fulfill({json:{cards,personal:['hiring'],counts:{homepage:10}}}));
    await page.route(api+'/hometax/start',route=>{ clicks.push(route.request().method()); return route.fulfill({status:204}); });
    await page.route('**/api/codi/vault/facts',route=>facts ? route.fulfill({json:{facts}}) : route.fulfill({status:503}));
    await page.reload();
    // 첫 화면에는 일 목록 타일을 두지 않는다(원장 2026-12-11: 기능 나열 금지). 목록은 둘러보기 시트에서만.
    await expect(page.locator('#codiWorkLog .codi-first-message')).toBeVisible();
    await expect(page.getByRole('region',{name:'추천하는 일'})).toHaveCount(0);
    // 둘러보기는 메뉴에 두지 않는다. 코디의 「맡길 수 있는 일 보기」 카드가 여는 것과 같은 길로 연다.
    await page.evaluate(() => window.codiScreens.openScreen('explore'));
    const dialog=page.getByRole('dialog',{name:'둘러보기'});
    await expect(dialog.locator('.codi-task-card').first()).toContainText('원장님 대화에서');
    await expect(dialog.getByText('10명이 맡겼어요')).toHaveCount(1);
    await expect(dialog.getByRole('button',{name:'위키',exact:true})).toHaveCount(0);
    expect(await dialog.evaluate(e=>e.scrollWidth<=e.clientWidth && e.getBoundingClientRect().right<=innerWidth)).toBe(true);
    if (!facts) {
      await dialog.getByRole('button',{name:'혜택',exact:true}).click();
      const screenshot=await page.screenshot({path:process.env.CODI_CATALOG_CAPTURE});
      await info.attach('390px 둘러보기',{body:screenshot,contentType:'image/png'});
    }
    await dialog.getByRole('button',{name:'일',exact:true}).click();
    const task=dialog.locator('article').filter({has:page.getByRole('heading',{name:'홈택스 입력을 준비해 드릴게요'})});
    await expect(task).toContainText(connection);
    await task.getByRole('button').click();
    await expect(page.locator('#codiWorkCommand')).toHaveValue('홈택스 현금영수증 입력 준비해 줘');
    await expect.poll(()=>clicks).toEqual(['POST']);
    expect(state.calls).toEqual([]);
    expect(state.general).toEqual([]);
  });
}
