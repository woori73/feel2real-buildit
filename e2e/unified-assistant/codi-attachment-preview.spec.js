const {test} = require('@playwright/test');
const {open, expect} = require('./codi-agent-fixture.cjs');
// 카메라는 입력창의 ＋(사진·파일 첨부) 안에 있다(Claude 앱처럼). 열고 누른다.
async function tapCamera(page) {
  if (await page.locator('#codiGradingPhotos').isHidden()) await page.getByRole('button', {name:'사진·파일 첨부', exact:true}).click();
  await page.getByRole('button', {name:'사진 찍기', exact:true}).click();
}

async function camera(page) {
  await page.evaluate(() => {
    const canvas = document.createElement('canvas');
    canvas.width = 500; canvas.height = 500;
    const pen = canvas.getContext('2d');
    pen.fillStyle = '#fff9df'; pen.fillRect(0,0,500,500);
    pen.fillStyle = '#256d52'; pen.fillRect(0,0,500,82);
    pen.fillStyle = '#fff'; pen.font = 'bold 32px sans-serif'; pen.fillText('ENGLISH PRACTICE',24,54);
    pen.fillStyle = '#394b42'; pen.font = '24px sans-serif'; pen.fillText('1. Choose the correct word.',24,140);
    for (let y = 190; y < 440; y += 70) { pen.fillStyle='#abd0c0'; pen.fillRect(32,y,395,4); }
    const data = canvas.toDataURL('image/jpeg').split(',')[1];
    window.Capacitor = {isNativePlatform:()=>true, Plugins:{Camera:{getPhoto:async()=>({base64String:data})}}};
  });
  await tapCamera(page);
}

test('given 카메라 when 사진 촬영과 삭제 then 닫힌 패널 위에서 미리보기·확대·첨부 해제', async ({page}, info) => {
  const state = await open(page,{width:360,height:780});
  await camera(page);
  const list = page.locator('#codiPhotoList');
  await expect(list.locator('img')).toHaveCount(1);
  await expect.poll(() => list.locator('img').evaluate(img => img.naturalWidth)).toBe(500);
  await expect(page.locator('#codiGradingPhotos')).toBeHidden();
  await expect(page.locator('#codiPhotoToggle')).toHaveAttribute('aria-expanded','false');
  await page.screenshot({path:info.outputPath('cover-camera.png')});
  await list.getByRole('button',{name:/크게 보기/}).click();
  await expect(page.getByRole('dialog').locator('img')).toBeVisible();
  await page.getByRole('button',{name:'닫기',exact:true}).click();
  await list.getByRole('button',{name:/삭제/}).click();
  await expect(list).toBeHidden();
  await expect(page.locator('#codiWorkSend')).toBeDisabled();
  expect(state.calls).toHaveLength(0);
});

function twoPagePdf() {
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R 4 0 R] /Count 2 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 180 240] /Resources <<>> >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 180 240] /Resources <<>> >>'
  ];
  let pdf = '%PDF-1.4\n';
  const offsets = [0];
  objects.forEach((obj,i) => { offsets.push(pdf.length); pdf += (i+1) + ' 0 obj\n' + obj + '\nendobj\n'; });
  const xref = pdf.length;
  pdf += 'xref\n0 5\n0000000000 65535 f \n' + offsets.slice(1).map(n =>
    String(n).padStart(10,'0') + ' 00000 n \n').join('') + 'trailer\n<< /Size 5 /Root 1 0 R >>\nstartxref\n' + xref + '\n%%EOF';
  return Buffer.from(pdf);
}

test('given PDF 두 쪽 when 선택 then 파일명·실제 쪽수·쪽 이동을 기기에서 표시', async ({page}) => {
  await open(page);
  await page.locator('#codiPhotoToggle').click();
  await page.locator('#codiPdf').setInputFiles({name:'연습.pdf',mimeType:'application/pdf',buffer:twoPagePdf()});
  await expect(page.locator('#codiGradingPhotos')).toBeHidden();
  const card = page.getByRole('button',{name:'연습.pdf 크게 보기'});
  await expect(card).toContainText('연습.pdf');
  await expect(card).toContainText('2쪽');
  await card.click();
  const dialog = page.getByRole('dialog');
  await expect(dialog.locator('canvas')).toBeVisible();
  await dialog.getByRole('button',{name:'다음'}).click();
  await expect(dialog.locator('output')).toHaveText('2 / 2');
});

const examOwner = 'TUTOR/7';
async function draft(page) {
  return page.evaluate(owner => window.codiLocalAttachments.read(owner,'draft').then(item =>
    item && {text:item.text,files:item.files.length,voice:item.voiceDraft}), examOwner);
}

test('given 촬영 후 입력 when 앱 가림·복귀와 WebView 새로고침 then 초안 복원·전송 뒤에는 말풍선에만 남음', async ({page}, info) => {
  let sent, sends = 0;
  const room = 'a29ba40d-3b03-4103-93a9-d302ae9818a7';
  await open(page,{width:360,height:780});
  await page.route('**/codi-agent/session', route => route.fulfill({json:{agentEngine:true,toolsConnected:true,
    conversations:sent ? [{conversationId:room,turns:[{question:sent.message,reply:'확인했습니다.',cards:[],
      requestId:sent.requestId,attachmentSources:sent.attachmentSources}]}] : []}}));
  await page.route('**/codi-agent/conversation*',async route => {
    const r = route.request(), form = await new Response(r.postDataBuffer(),{headers:{'content-type':r.headers()['content-type']}}).formData();
    sent = JSON.parse(await form.get('request').text()); sends++;
    await route.fulfill({json:{conversationId:room,message:'확인했습니다.',cards:[]}});
  });
  await camera(page);
  const text = '이 연습지의 첫 문제를 설명해 줘';
  await page.locator('#codiWorkCommand').fill(text);
  await expect.poll(() => draft(page)).toEqual({text,files:1,voice:false});
  await page.evaluate(() => {
    Object.defineProperty(document,'hidden',{configurable:true,value:true});
    document.dispatchEvent(new Event('visibilitychange'));
  });
  await expect(page.locator('#codiPhotoList li')).toHaveCount(0);
  await page.evaluate(() => {
    delete document.hidden;
    document.dispatchEvent(new Event('visibilitychange'));
  });
  await expect(page.locator('#codiWorkCommand')).toHaveValue(text);
  await page.reload();
  await expect(page.locator('#codiWorkCommand')).toHaveValue(text);
  await expect(page.locator('#codiPhotoList img')).toBeVisible();
  expect(sends).toBe(0);
  await page.screenshot({path:info.outputPath('cover-restored-draft.png')});
  await page.locator('#codiWorkSend').click();
  await expect(page.locator('#codiWorkLog .codi-question img')).toBeVisible();
  await expect(page.locator('#codiWorkLog')).toContainText('확인했습니다.');
  expect(sent.attachmentSources).toEqual([null]);
  await page.reload();
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  await expect(page.locator('#codiPhotoList')).toBeHidden();
  const restored = page.locator('#codiWorkLog .codi-question img');
  await expect(restored).toBeVisible();
  await expect.poll(() => restored.evaluate(img => img.naturalWidth)).toBe(320);
  expect(await draft(page)).toBeUndefined();
  await page.screenshot({path:info.outputPath('cover-sent.png')});
  await restored.click(); await expect(page.getByRole('dialog').locator('img')).toBeVisible();
  await page.getByRole('button',{name:'닫기',exact:true}).click();
  await page.clock.setFixedTime(new Date(Date.now() + 8*86400000));
  await page.reload();
  await expect(page.locator('#codiWorkLog .codi-question')).toContainText('미리보기 만료');
});

test('given 임시 PDF와 음성 초안 when 같은 계정 재접속·계정 전환 then 같은 사람만 복원하고 이전 기기 자료 삭제', async ({page}) => {
  await open(page);
  const input = page.locator('#codiWorkCommand');
  await input.evaluate(el => { el.value = '음성 초안'; el.dataset.voiceDraft = 'true'; el.dispatchEvent(new Event('input')); });
  await page.locator('#codiPhotoInput').setInputFiles({name:'연습.pdf',mimeType:'application/pdf',buffer:twoPagePdf()});
  await expect.poll(() => draft(page)).toEqual({text:'음성 초안',files:1,voice:true});
  await page.reload();
  await expect(input).toHaveAttribute('data-voice-draft','true');
  await expect(page.locator('#codiPhotoList')).toContainText('2쪽');
  await page.route('**/api/auth/me',route => route.fulfill({json:{userId:8,role:'TUTOR'}}));
  await page.reload();
  await expect(input).toHaveValue('');
  await expect(page.locator('#codiPhotoList')).toBeHidden();
  await page.route('**/api/auth/me',route => route.fulfill({json:{userId:7,role:'TUTOR'}}));
  await page.reload();
  await expect.poll(() => draft(page)).toBeUndefined();
  await expect(input).toHaveValue('');
});

test('given 작성한 초안 when 24시간 경과 후 WebView 시작 then 글과 파일 모두 만료', async ({page}) => {
  await open(page);
  await camera(page);
  await page.locator('#codiWorkCommand').fill('다음 수업');
  await expect.poll(() => draft(page)).toEqual({text:'다음 수업',files:1,voice:false});
  await page.clock.setFixedTime(new Date(Date.now()+86400001));
  await page.reload();
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  await expect(page.locator('#codiPhotoList')).toBeHidden();
  expect(await draft(page)).toBeUndefined();
});

test('given 다른 기기 when 대화 복원 then 직접 첨부는 만료·자료함 파일은 인증된 기존 경로에서만 읽음', async ({page}) => {
  const id = 'dc122f93-6df4-481e-8458-ca4d7b0a54f2';
  await open(page);
  await page.route('**/codi-agent/session', route => route.fulfill({json:{conversations:[{conversationId:'room',
    turns:[{question:'보낸 첨부',reply:'확인',cards:[],requestId:'sent',attachmentSources:[null,id]}]}]}}));
  let reads = 0;
  await page.route('**/codi/inbox/'+id+'/file?grading=true', route => {
    reads++;
    return route.fulfill({contentType:'image/png',body:Buffer.from(
      'iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAFklEQVR4nGP8//8/AwMDEwMDAwMDAwAkBgMB/DXemwAAAABJRU5ErkJggg==','base64')});
  });
  await page.reload();
  const question = page.locator('article.codi-question');
  await expect(question).toContainText('미리보기 만료');
  await expect(question.locator('img')).toHaveAttribute('src',/^blob:/);
  expect(reads).toBe(1);
});

test('given 저장된 초안 when 서버가 로그아웃을 확인 then 재로그인에도 이전 초안 없음', async ({page}) => {
  await open(page);
  await page.locator('#codiWorkCommand').fill('기기에만 있는 글');
  await expect.poll(() => draft(page)).toEqual({text:'기기에만 있는 글',files:0,voice:false});
  await page.route(url => url.pathname === '/' && url.searchParams.has('login'),
    route => route.fulfill({contentType:'text/html',body:'<main>로그인</main>'}));
  await page.route('**/api/auth/me',route => route.fulfill({status:401,json:{}}));
  await page.reload();
  await page.waitForURL(/login=required/);
  await page.route('**/api/auth/me',route => route.fulfill({json:{userId:7,role:'TUTOR'}}));
  await page.goto('http://localhost:8080/codi');
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  await expect.poll(() => draft(page)).toBeUndefined();
});

test('given 받아쓰기 직후 when 앱 상태와 pageshow로 복귀 then 마지막 편집까지 복원하고 전송 요청은 없음', async ({page}) => {
  await page.addInitScript(() => {
    window.Capacitor = {Plugins:{App:{addListener:(name, fn) => {
      if (name === 'appStateChange') window.changeAppState = fn;
    }}}};
  });
  const state = await open(page);
  const input = page.locator('#codiWorkCommand');
  await expect(page.locator('#codiCapture')).toBeEnabled();
  await input.pressSequentially('Fold6');
  await page.evaluate(() => { window.changeAppState({isActive:false}); window.changeAppState({isActive:true}); });
  await expect(input).toHaveValue('Fold6');
  await page.evaluate(() => window.dispatchEvent(new PageTransitionEvent('pageshow',{persisted:true})));
  await expect(input).toHaveValue('Fold6');
  await input.fill('마지막 받아쓰기');
  await page.reload();
  await expect(input).toHaveValue('마지막 받아쓰기');
  expect(state.calls).toHaveLength(0);
});

test('given 실제 서비스 워커 when 로그아웃 요청 then 기기의 초안과 전송 썸네일을 함께 지움', async ({page}) => {
  const http = require('node:http');
  const fs = require('node:fs/promises');
  const path = require('node:path');
  const root = path.resolve(__dirname,'../../src/main/resources/static');
  const scripts = new Set(['/sw.js','/js/pwa.js','/js/codi_local_attachments.js']);
  let logouts = 0;
  const server = http.createServer(async (req,res) => {
    if (scripts.has(req.url)) {
      res.writeHead(200,{'Content-Type':'text/javascript'});
      res.end(await fs.readFile(path.join(root,req.url)));
    } else if (req.url === '/api/auth/logout' && req.method === 'POST') {
      logouts++;
      res.writeHead(204); res.end();
    } else {
      res.writeHead(200,{'Content-Type':'text/html'});
      res.end(req.url === '/' ? '<script src="/js/codi_local_attachments.js"></script><script src="/js/pwa.js"></script>' : 'offline');
    }
  });
  await new Promise(resolve => server.listen(0,'127.0.0.1',resolve));
  try {
    await page.goto('http://127.0.0.1:' + server.address().port + '/');
    await page.waitForFunction(() => !!navigator.serviceWorker.controller);
    const records = await page.evaluate(async owner => {
      const store = window.codiLocalAttachments;
      await store.activate(owner);
      await store.draft(owner,{text:'시험 초안',files:[]});
      await store.sent(owner,'sample',[{blob:new Blob(['fixture'])}]);
      const notification = new Promise(resolve => navigator.serviceWorker.addEventListener('message', evt => {
        if (evt.data === 'codi-local-logout') resolve();
      }));
      await fetch('/api/auth/logout',{method:'POST'});
      await notification;
      await store.activate(owner);
      return [await store.read(owner,'draft'),await store.read(owner,'sent/sample')];
    },examOwner);
    expect(records).toEqual([undefined,undefined]);
    expect(logouts).toBe(1);
  } finally {
    server.closeAllConnections();
    await new Promise(resolve => server.close(resolve));
  }
});
