const {test, expect} = require('@playwright/test');
const {open, say} = require('./codi-agent-fixture.cjs');
const view = {type:'ATTENDANCE_VIEW',title:'출결',rows:[],attendance:{date:'2026-12-08',groups:[{className:'새싹반',present:1,absent:1,late:0,unrecorded:1,
  students:[{displayName:'가○',status:'결석',time:'14:00'},{displayName:'나○',status:'등원',time:'14:05'},{displayName:'다○',status:'미기록'}]}]},series:[],actions:[{label:'결석 안내 만들기',fill:'결석 학부모 안내문을 만들어 줘'}]};
const draft = {id:'demo',type:'NOTICE',summary:'가명 학원 안내문',status:'review_required',choices:[]};
const room = '03bfd18c-7d0e-4b91-b8be-4b68d2f694ea';
for (const [width,height] of [[390,780],[360,780],[390,420]]) {
  test('given 가명 출결 when 오늘 출결 보여 줘 then 보기와 승인 분리 및 입력만 채움 '+width+'x'+height,async({page})=>{
    await open(page,{width,height,academyName:'가명 시연 학원'});
    let sends=0;
    await page.route('**/codi-agent/conversation*',route=>{
      sends++;
      return route.fulfill({json:{conversationId:room,message:'조회한 학생의 결석 기록은 한 건이에요.',views:[view],cards:[draft]}});
    });
    await say(page,'오늘 출결 보여 줘');
    const card=page.getByRole('region',{name:'출결',exact:true});
    await expect(card.locator('details')).not.toHaveAttribute('open','');
    await card.locator('summary').click();
    await expect(card.getByRole('listitem').first()).toContainText('가○');
    expect(await page.evaluate(()=>{
      const answer=document.querySelector('.codi-answer[data-complete]'),view=document.querySelector('.codi-view-card'),approval=document.querySelector('[data-card=demo]');
      return {answerFirst:!!(answer.compareDocumentPosition(view)&4),viewBeforeApproval:!!(view.compareDocumentPosition(approval)&4),fits:document.documentElement.scrollWidth<=innerWidth && view.getBoundingClientRect().right<=innerWidth};
    })).toEqual({answerFirst:true,viewBeforeApproval:true,fits:true});
    await card.getByRole('button').click();
    await expect(page.locator('#codiWorkCommand')).toHaveValue(view.actions[0].fill);
    expect(sends).toBe(1);
    await page.route('**/codi-agent/session',route=>route.fulfill({json:{agentEngine:true,toolsConnected:true,academyName:'가명 시연 학원',
      conversations:[{conversationId:room,turns:[{question:'오늘 출결 보여 줘',reply:'조회한 학생의 결석 기록은 한 건이에요.',views:[view],cards:[]}]}]}}));
    await page.reload();
    await expect(card.getByRole('button')).toBeVisible();
    expect(sends).toBe(1);
  });
}

test('given 개별 수업 when 날짜만 조회 then 학생별 줄 목록 한 장', async({page})=>{
  await open(page,{width:390,height:780});
  await page.route('**/codi-agent/conversation*', route => route.fulfill({json:{
    conversationId:room,message:'오늘 개별 수업 출결이에요.',cards:[],
    views:[{...view,attendance:{date:'2026-12-08',students:[{displayName:'가○',status:'미기록'}]}}]
  }}));
  await say(page,'오늘 출결 보여 줘');
  const card=page.getByRole('region',{name:'출결',exact:true});
  await expect(card.getByRole('listitem')).toHaveText('가○미기록');
  await expect(card.locator('details')).toHaveCount(0);
});

test('given 가명 대전 답변 when 대안 보기 선택 then 390px에서 입력창만 채움', async ({page}, info) => {
  await open(page, {width:390,height:780,academyName:'가명 시연 학원'});
  let sends = 0;
  await page.route('**/codi-agent/conversation*', route => {
    sends++;
    return route.fulfill({json:{
      conversationId:room, message:'대전 당일치기 동선을 알아볼게요. 출발역을 골라 주세요.', cards:[],
      views:[{type:'FOLLOW_UP_CHOICES',title:'어디서 출발하세요?',rows:[],series:[],actions:[
        {label:'서울역',fill:'서울역'}, {label:'수서역',fill:'수서역'},
        {label:'광명역',fill:'광명역'}, {label:'편한 출발지를 추천해 줘',fill:'편한 출발지를 추천해 줘'}
      ]}]
    }});
  });
  await say(page, '대전 당일치기 알아서 준비해줘');
  const card = page.getByRole('region', {name:'어디서 출발하세요?',exact:true});
  await expect(card.getByRole('button')).toHaveCount(4);
  await expect(card).not.toContainText('조회한 항목이 없어요.');
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  const image = info.outputPath('390-daejeon-fixture.png');
  await card.scrollIntoViewIfNeeded();
  await page.screenshot({path:image});
  await info.attach('390px 가명 대전 UI 시험', {path:image,contentType:'image/png'});
  await card.getByRole('button', {name:'편한 출발지를 추천해 줘'}).click();
  await expect(page.locator('#codiWorkCommand')).toHaveValue('편한 출발지를 추천해 줘');
  expect(sends).toBe(1);
});
