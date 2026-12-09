const {test, expect} = require('@playwright/test');
const {open} = require('./codi-agent-fixture.cjs');

async function meetingPage(page, form) {
  await open(page, {width:390,height:844});
  let uploaded = false, confirmed;
  const root = '**/api/dashboard/codi-agent/meeting-records';
  await page.route(root + '/**', async route => {
    const path = new URL(route.request().url()).pathname;
    let data = [];
    if (path.endsWith('/businesses')) data = [{businessId:12,name:'가명 사업체'}];
    if (path.endsWith('/forms') && route.request().method() === 'POST') {uploaded = true;data = form;}
    else if (path.endsWith('/forms') && uploaded) data = [{...form,uploaded:'2026-01-02'}];
    if (path.endsWith('/confirm')) {
      confirmed = route.request().postDataJSON();
      data = {...form,profile:confirmed,confirmed:true};
    }
    await route.fulfill({json:data});
  });
  return () => confirmed;
}

test('given 공유받은 녹음 when 참석자 동의 거절 then 업로드 호출 없이 닫힌다', async ({page}) => {
  await meetingPage(page);
  await page.evaluate(async () => {
    window.calls = 0;
    window.Capacitor = {Plugins:{CodiShare:{uploadRecording:async () => {window.calls++;}}}};
    await window.codiMeeting.receive({id:'example',recording:'mp4'},async () => {});
  });
  await page.getByText('참석자 모두 녹화·기록에 동의했나요?').waitFor();
  await page.getByRole('button',{name:'아니요'}).click();
  await expect(page.locator('#meetingDialog')).toBeHidden();
  expect(await page.evaluate(() => window.calls)).toBe(0);
});

test('given 제출 형식이 없는 새 공고 when 양식 등록 then 한 줄 질문 후 사용자가 고른 형식만 확정', async ({page},info) => {
  const stored=await meetingPage(page,{id:'synthetic',series:'가명 공모',cells:[],structure:[],confirmed:false,
    profile:{formats:[],bodyPages:4,excludedPages:0,characterLimits:{},omitBlocks:[],evidence:['본문 네 쪽']}});
  await page.locator('#codiMenuButton').click();
  await page.locator('#meetingOpen').click();
  await page.getByText('새 기수 양식 등록').click();
  await page.locator('#meetingSeries').fill('가명 공모');
  await page.locator('#meetingTemplate').setInputFiles({name:'example.hwpx',mimeType:'application/hwp+zip',buffer:Buffer.from('synthetic')});
  await page.locator('#meetingRegister').click();
  await expect(page.getByText('어떤 형식으로 제출하시나요?')).toBeVisible();
  expect(stored()).toBeUndefined();
  await page.getByLabel('제출 형식 (쉼표로 구분)').fill('hwpx');
  await page.getByRole('button',{name:'이 기준으로 사용'}).click();
  await expect(page.getByText('확인한 공고 프로필')).toBeVisible();
  expect(stored().formats).toEqual(['hwpx']);
  expect(await page.locator('#meetingDialog').evaluate(node=>node.scrollWidth<=node.clientWidth)).toBe(true);
  await page.screenshot({path:info.outputPath('announcement-profile-390.png')});
});

test('given 정리가 끝난 기록 when 코디를 다시 열면 then 완료 알림을 표시한다', async ({page}) => {
  await open(page,{width:390,meetingNotifications:[{id:'sample-job',businessId:12,phase:'DONE'}]});
  await expect(page.getByRole('button',{name:'회의·강의 정리가 끝났어요. 기록 보기'})).toBeVisible();
});
