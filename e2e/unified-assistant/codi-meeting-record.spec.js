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
  await page.getByRole('button',{name:'회의 녹음해서 정리'}).click();
  await page.locator('#meetingDialog .codi-advanced > summary').click();
  await page.getByText('새 서식 등록').click();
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
  await expect(page.getByRole('button',{name:'회의 정리가 끝났어요 · 정리 보기'})).toBeVisible();
});

test('given 첫 화면 추천 when 「회의 녹음해서 정리」→기록 시작→끝내기 then 한 화면에서 시간을 보이고 녹음을 올린다', async ({page},info) => {
  // given: 마이크·녹음기는 가짜(브라우저 권한 없이)
  await page.addInitScript(() => {
    navigator.mediaDevices.getUserMedia = async () => ({getTracks:() => [{stop() {}}]});
    window.MediaRecorder = class {
      static isTypeSupported(type) { return type === 'audio/webm'; }
      constructor(stream, options) { this.stream = stream; this.mimeType = options?.mimeType || ''; }
      start() { this.ondataavailable?.({data:new Blob(['synthetic-audio'], {type:'audio/webm'})}); }
      stop() { setTimeout(() => this.onstop?.(), 0); }
    };
  });
  await meetingPage(page);
  const begun = [], put = [];
  await page.route('**/api/dashboard/codi-agent/meeting-records/12', async route => {
    if (route.request().method() === 'POST') {begun.push(route.request().postDataJSON());return route.fulfill({json:{id:'sample-job',uploadUrl:'http://localhost:8080/sample-upload'}});}
    return route.fulfill({json:[]});
  });
  await page.route('**/sample-upload', route => {put.push(route.request().method());return route.fulfill({status:200,body:''});});
  await page.route('**/meeting-records/12/sample-job/uploaded', route => route.fulfill({status:204,body:''}));
  // when
  await page.getByRole('button',{name:'회의 녹음해서 정리'}).click();
  const dialog = page.getByRole('dialog',{name:'회의 기록'});
  await expect(dialog.getByText('말하는 내용을 받아 적고, 끝나면 코디가 정리해 드려요.')).toBeVisible();
  await expect(dialog.getByRole('button',{name:'새 서식 등록'})).toBeHidden();
  await expect(dialog.locator('#meetingBusinessRow')).toBeHidden();
  await page.screenshot({path:info.outputPath('meeting-start-390.png')});
  await dialog.getByRole('button',{name:'기록 시작'}).click();
  // then: 녹음 중에는 시간과 끝내기만
  await expect(dialog.getByText('녹음 중')).toBeVisible();
  await expect(dialog.locator('#meetingTimer')).toHaveText(/^0:0\d$/);
  await expect(dialog.getByRole('button',{name:'기록 시작'})).toBeHidden();
  await dialog.getByRole('button',{name:'끝내기'}).click();
  await expect(dialog.locator('#meetingStatus')).toHaveText('받았어요. 정리가 끝나면 알려 드릴게요.');
  expect(begun).toEqual([{consent:true,studentLesson:false,format:'webm',bytes:15}]);
  expect(put).toEqual(['PUT']);
  await expect(dialog.getByRole('button',{name:'기록 시작'})).toBeVisible();
});
