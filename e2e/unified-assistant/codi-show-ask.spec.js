const {test,expect}=require('@playwright/test');
const {open,say}=require('./codi-agent-fixture.cjs');

// 「보여 주며 묻기」(원장 2026-12-13): 코디 화면 안 뒷카메라 + 물을 때마다 지금 장면 한 장.
// 가짜 카메라: 캔버스 영상(captureStream). 요청한 조건과 끈 트랙을 window에 남긴다.
async function fakeCamera(page, {deny = false} = {}) {
  await page.addInitScript(denied => {
    window.cameraRequests = [];
    window.cameraTracks = [];
    const media = navigator.mediaDevices || {};
    Object.defineProperty(navigator, 'mediaDevices', {configurable:true, value:media});
    media.getUserMedia = async constraints => {
      window.cameraRequests.push(constraints);
      if (denied) throw Object.assign(new Error('denied'), {name:'NotAllowedError'});
      const canvas = document.createElement('canvas');
      canvas.width = 640; canvas.height = 480;
      const context = canvas.getContext('2d');
      const draw = () => { context.fillStyle = '#2a6'; context.fillRect(0, 0, 640, 480); context.fillStyle = '#fff';
        context.fillText('MODEL X-100', 40, 60); };
      draw(); setInterval(draw, 100);
      const stream = canvas.captureStream(10);
      window.cameraTracks.push(...stream.getTracks());
      return stream;
    };
  }, deny);
}
async function openShowAsk(page) {
  if (await page.locator('#codiGradingPhotos').isHidden()) await page.getByRole('button', {name:'사진·파일 첨부', exact:true}).click();
  await page.getByRole('button', {name:'보여주며 묻기', exact:true}).click();
}
function frames(multipart) { return (multipart.match(/name="photos"; filename="photo-\d+\.(jpg|png)"/g) || []); }

test('given a rear camera when asking twice while showing an object then each question carries one current frame', async ({page}) => {
  await fakeCamera(page);
  await open(page, {agentEngine:true, width:390});
  const sent = [];
  await page.route('**/codi-agent/conversation*', async route => {
    sent.push(route.request().postDataBuffer().toString('utf8'));
    await route.fulfill({json:{conversationId:'sample', message:'MODEL X-100 사용법입니다. 출처: 제조사 설명서', cards:[]}});
  });
  // given
  await openShowAsk(page);
  await expect(page.locator('#codiShowAsk')).toBeVisible();
  await expect.poll(() => page.evaluate(() => document.getElementById('codiShowAskVideo').videoWidth)).toBeGreaterThan(0);
  expect(await page.evaluate(() => window.cameraRequests[0].video.facingMode)).toEqual({ideal:'environment'});
  expect(await page.evaluate(() => window.cameraRequests[0].audio)).toBe(false);
  await expect(page.locator('#codiShowAskOpen')).toHaveAttribute('aria-pressed', 'true');
  // when
  await say(page, '이거 어떻게 써?');
  await expect.poll(() => sent.length).toBe(1);
  await expect(page.locator('#codiWorkLog')).toContainText('MODEL X-100 사용법입니다');
  await say(page, '전원은 어디서 켜?');
  await expect.poll(() => sent.length).toBe(2);
  // then: 질문마다 장면 한 장(일반 사진 첨부와 같은 multipart), 카메라는 켜진 채, 보낸 뒤 입력창 첨부는 비었다
  expect(sent[0]).toContain('이거 어떻게 써?');
  expect(sent[1]).toContain('전원은 어디서 켜?');
  expect(frames(sent[0])).toHaveLength(1);
  expect(frames(sent[1])).toHaveLength(1);
  expect(sent[0]).toMatch(/Content-Type: image\/(jpeg|png)/);
  await expect(page.locator('#codiShowAsk')).toBeVisible();
  await expect(page.locator('#codiPhotoList li')).toHaveCount(0);
});

test('given the camera is open when closing it then the preview hides, tracks stop and later questions carry no frame', async ({page}) => {
  await fakeCamera(page);
  const {calls} = await open(page, {agentEngine:true, width:390});
  // given
  await openShowAsk(page);
  await expect.poll(() => page.evaluate(() => document.getElementById('codiShowAskVideo').videoWidth)).toBeGreaterThan(0);
  // when
  await page.getByRole('button', {name:'카메라 끄기', exact:true}).click();
  await say(page, '오늘 할 일 알려 줘');
  // then
  await expect(page.locator('#codiShowAsk')).toBeHidden();
  expect(await page.evaluate(() => window.cameraTracks.every(track => track.readyState === 'ended'))).toBe(true);
  await expect.poll(() => calls.at(-1)?.message).toBe('오늘 할 일 알려 줘');
});

test('given camera permission is denied when opening show-and-ask then the preview stays closed with one next step', async ({page}) => {
  await fakeCamera(page, {deny:true});
  await open(page, {agentEngine:true, width:360});
  // when
  await openShowAsk(page);
  // then
  await expect(page.locator('#codiWorkStatus')).toContainText('권한에서 카메라를 허용');
  await expect(page.locator('#codiShowAsk')).toBeHidden();
});

test('given the camera is open when the app goes to another screen then the camera turns off', async ({page}) => {
  await fakeCamera(page);
  await open(page, {agentEngine:true, width:390});
  // given
  await openShowAsk(page);
  await expect.poll(() => page.evaluate(() => document.getElementById('codiShowAskVideo').videoWidth)).toBeGreaterThan(0);
  // when
  await page.evaluate(() => {
    Object.defineProperty(document, 'hidden', {configurable:true, get:() => true});
    document.dispatchEvent(new Event('visibilitychange'));
  });
  // then
  await expect(page.locator('#codiShowAsk')).toBeHidden();
  expect(await page.evaluate(() => window.cameraTracks.every(track => track.readyState === 'ended'))).toBe(true);
});

test('given the camera is open when call mode submits a spoken question then the frame goes with it', async ({page}) => {
  await fakeCamera(page);
  await open(page, {agentEngine:true, width:390});
  const sent = [];
  await page.route('**/codi-agent/conversation*', async route => {
    sent.push(route.request().postDataBuffer().toString('utf8'));
    await route.fulfill({json:{conversationId:'sample', message:'네', cards:[]}});
  });
  // given
  await openShowAsk(page);
  await expect.poll(() => page.evaluate(() => document.getElementById('codiShowAskVideo').videoWidth)).toBeGreaterThan(0);
  // when: 전화 모드처럼 받아쓴 글을 입력창에 넣고 form.requestSubmit()
  await page.evaluate(() => {
    const input = document.getElementById('codiWorkCommand');
    input.value = '이 버튼은 뭐야?';
    input.dataset.voiceDraft = 'true';
    input.dispatchEvent(new Event('input', {bubbles:true}));
    document.getElementById('codiWorkForm').requestSubmit();
  });
  // then
  await expect.poll(() => sent.length).toBe(1);
  expect(sent[0]).toContain('이 버튼은 뭐야?');
  expect(frames(sent[0])).toHaveLength(1);
});
