const {test, expect} = require('@playwright/test');
const {open, say} = require('./codi-agent-fixture.cjs');
// 「오답 어디서 봐?」 — 코디가 f2r_screen_find 결과로 「이 화면입니다」 카드를 붙인다(가명·합성 데이터).
const view = {type:'SCREEN_FIND',title:'이 화면입니다',series:[],actions:[],rows:[
  {label:'학생 시험 결과·오답 (새 응시 기록)',detail:'재원생 앱에서 학생이 끝낸 시험의 점수와 틀린 문항(오답)을 확인합니다.',url:'/dashboard/exam-results'},
  {label:'학생부',detail:'학생 한 명의 출결·수업·채점·오답 기록을 봅니다.',url:'/easy/records'},
  {label:'바깥 주소',detail:'열기 링크가 없어야 합니다.',url:'//evil.example/x'}]};
for (const [width,height] of [[390,780],[1280,800]]) {
  test('given 화면 찾기 결과 when 오답 어디서 봐 then 사이트 안 열기 링크만 보인다 '+width, async ({page}) => {
    await open(page,{width,height});
    await page.route('**/codi-agent/conversation*', route => route.fulfill({json:{conversationId:'03bfd18c-7d0e-4b91-b8be-4b68d2f694ea',
      message:'1. 위쪽 「업무 대시보드」를 누르세요.\n2. 「새 응시 기록」을 누르면 학생별 점수와 틀린 문항이 보여요.',views:[view],cards:[]}}));
    await say(page,'학생 오답 어디서 봐?');
    const card = page.getByRole('region',{name:'이 화면입니다',exact:true});
    await expect(card).toBeVisible();
    const links = card.getByRole('link',{name:'열기'});
    await expect(links).toHaveCount(2);
    await expect(links.first()).toHaveAttribute('href','http://localhost:8080/dashboard/exam-results');
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  });
}
