const {test,expect} = require('@playwright/test');
const {open,say} = require('./codi-agent-fixture.cjs');
const fs = require('node:fs/promises');
const path = require('node:path');

for (const [type, command, summary, label] of [
  ['DEMO_EXAM','그 범위로 만든 문제 5개를 올려 줘','시연 영어 · 다섯 문항 게시\n1. 주어 찾기\n2. 알맞은 동사\n3. 문장 순서\n4. 어휘 고르기\n5. 글의 요지','5문항 게시'],
  ['DEMO_PAYMENT','수강료 결제 안내 보내 줘','시연별 (가명) · 예시 수강료 1,200원 · 카톡 공유용 시험 결제 안내','시험 결제 안내 만들기'],
  ['DEMO_HOMETAX','부가세 신고 준비해줘','가명 학원 부가세 입력 연습 · 학원 PC에 맡기기','학원 PC에 맡기기']
]) {
  test('given a demo request when '+type+' arrives then wait for the owner button',async({page},info)=>{
    await open(page,{width:390,height:844,academyName:'시연 학원'});
    let approvals=0;
    await page.route('**/api/dashboard/codi-agent/conversation',route=>{
      const approved = !!route.request().postDataJSON().action;
      if (approved) approvals++;
      return route.fulfill({json:{conversationId:'demo',message:approved?'확인했습니다.':'확인해 주세요.',
        cards:approved?[]:[{id:'sample',type,status:'review_required',summary}]}});
    });
    const start=performance.now();
    await say(page,command);
    const button=page.getByRole('button',{name:label});
    await expect(button).toBeVisible();
    console.log(type,'fixture→card ms',Math.round(performance.now()-start));
    expect(approvals).toBe(0);
    const screenshot=await page.screenshot();
    await info.attach(type,{body:screenshot,contentType:'image/png'});
    if (process.env.CODI_CAPTURE_DIR) await fs.writeFile(path.join(process.env.CODI_CAPTURE_DIR,type+'.png'),screenshot);
    await button.click();
    await expect(page.getByText('확인했습니다.',{exact:true})).toBeVisible();
    expect(approvals).toBe(1);
  });
}
