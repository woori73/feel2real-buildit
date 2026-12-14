const {test, expect} = require('@playwright/test');
const path = require('node:path');
const {open, say} = require('./codi-agent-fixture.cjs');
const root = path.resolve(__dirname, '../../src/main/resources');
const id = '12345678-1234-4234-8234-123456789012';
const view = '/codi/work-screen/' + id;

test('given an approved PC job when opening its live screen then show the current frame and clear it on access loss', async ({page}) => {
  await open(page, {width:390, height:844, academyName:'시연 학원'});
  await page.route('**/api/dashboard/codi-agent/conversation', route => {
    const approved = Boolean(route.request().postDataJSON().action);
    return route.fulfill({json:{conversationId:'demo', message:approved ? '학원 PC에 부가세 입력 연습을 맡겼습니다.\n[작업 화면 보기](' + view + ')' : '확인해 주세요.',
      cards:approved ? [] : [{id:'demo',type:'DEMO_HOMETAX',status:'review_required',summary:'가명 학원 입력 연습'}]}});
  });
  await say(page, '부가세 신고 준비해 줘');
  await expect(page.getByRole('link',{name:'작업 화면 보기'})).toHaveCount(0);
  await page.getByRole('button',{name:'학원 PC에 맡기기'}).click();
  const link = page.getByRole('link',{name:'작업 화면 보기'});
  await expect(link).toHaveAttribute('href', view);
  await page.route('**' + view, route => route.fulfill({path:path.join(root,'templates/codi_work_screen.html')}));
  const jpeg = await page.screenshot({type:'jpeg'});
  let access = true;
  await page.route('**/api/dashboard/codi-agent/work-screen/*', route => {
    if (!access) return route.fulfill({status:404});
    const after = new URL(route.request().url()).searchParams.get('after');
    const headers = {'X-Codi-Job-Status':'running','X-Codi-Frame':'5'};
    return after === '5' ? route.fulfill({status:204,headers})
      : route.fulfill({headers,contentType:'image/jpeg',body:jpeg});
  });
  await link.click();
  await expect(page.locator('#state')).toHaveText('입력 완료 · 원장 확인 대기');
  await expect(page.locator('#frame')).toBeVisible();
  access = false;
  await expect(page.locator('#frame')).toBeHidden();
  await expect(page.locator('#state')).toContainText('열 수 없습니다');
});
