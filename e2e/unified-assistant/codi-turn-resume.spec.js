const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

// 원장이 사진을 붙여 보낸 뒤 「일하는 중」에 다른 앱으로 넘어갔다가 돌아오는 경우(2026-12-11 실사용).
// 서버는 같은 턴을 계속 처리하고, 화면은 다시 보내지 않고 그 턴에 다시 붙어 끝난 답을 보여야 한다.
const room = '5b1d0c6e-1f9a-4d5e-9a63-2d7f3c1e8b40';
const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAFklEQVR4nGP8//8/AwMDEwMDAwMDAwAkBgMB/DXemwAAAABJRU5ErkJggg==', 'base64');

async function hideAndReturn(page) {
  await page.evaluate(() => {
    Object.defineProperty(document, 'hidden', { configurable:true, value:true });
    document.dispatchEvent(new Event('visibilitychange'));
  });
  await page.evaluate(() => {
    delete document.hidden;
    document.dispatchEvent(new Event('visibilitychange'));
  });
}

async function routeTurn(page, { held, polls, finishAfter = 1, sent }) {
  // 보내기: 서버가 받아 일하는 중. 응답은 오지 않는다(화면을 떠나 연결이 끊긴 상태).
  await page.route(url => url.pathname.endsWith('/codi-agent/conversation'), route => {
    sent.push(route.request().url());
    held.push(route);
  });
  await page.route(url => url.pathname.includes('/codi-agent/conversation/turns/'), route => {
    polls.push(route.request().url().split('/').pop());
    if (polls.length <= finishAfter) {
      return route.fulfill({ json:{ state:'RUNNING', elapsedSeconds:95, text:'',
        tools:[{ index:1, label:'사진 나눠 읽기', status:'running', summary:'1/2' }] } });
    }
    return route.fulfill({ json:{ state:'DONE', answer:{ conversationId:room, message:'6장 모두 채점했어요. 틀린 문항은 3개예요.', cards:[] } } });
  });
}

test('given 사진을 보낸 뒤 일하는 중 when 다른 앱에 갔다 돌아오면 then 다시 보내지 않고 일하는 중을 거쳐 끝난 답을 보인다', async ({ page }, info) => {
  // given
  const sent = [], held = [], polls = [];
  await open(page, { agentEngine:true, toolsConnected:true, width:390 });
  await routeTurn(page, { held, polls, finishAfter:2, sent });
  await page.locator('#codiPhotoToggle').click();
  await page.locator('#codiPhotoInput').setInputFiles({ name:'exam.png', mimeType:'image/png', buffer:png });
  await say(page, '이 시험지 채점해 줘');
  await expect.poll(() => sent.length).toBe(1);
  const requestId = await page.evaluate(() => window.codiLocalAttachments.read(
    'TUTOR/7', 'turn').then(turn => turn?.requestId));
  expect(requestId).toMatch(/^[0-9a-f-]{36}$/);
  // when: 일하는 중에 다른 앱으로 넘어갔다가 돌아온다
  await hideAndReturn(page);
  // then: 다시 붙어 「코디가 일하는 중」과 서버가 알려 준 단계를 보인다(입력창에 초안을 되돌리지 않음)
  await expect(page.locator('#codiWorkRunText')).toContainText('코디가 일하는 중');
  await expect(page.locator('#codiWorkRunText')).toContainText('사진 나눠 읽기');
  await expect(page.locator('#codiWorkLog .codi-question')).toContainText('이 시험지 채점해 줘');
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  await page.screenshot({ path:info.outputPath('resume-running.png') });
  // then: 서버 작업이 끝나면 답을 보이고, 같은 요청은 다시 보내지 않았다
  await expect(page.locator('#codiWorkLog')).toContainText('6장 모두 채점했어요. 틀린 문항은 3개예요.');
  await expect(page.locator('#codiWorkSend')).toBeDisabled();
  expect(sent).toHaveLength(1);
  expect(new Set(polls)).toEqual(new Set([requestId]));
  await expect.poll(() => page.evaluate(() => window.codiLocalAttachments.read('TUTOR/7', 'turn'))).toBeUndefined();
  await page.screenshot({ path:info.outputPath('resume-finished.png') });
});

test('given 보낸 턴이 일하는 중 when WebView가 새로 열리면 then 같은 턴에 다시 붙어 끝난 답만 보인다', async ({ page }) => {
  // given
  const sent = [], held = [], polls = [];
  await open(page, { agentEngine:true, toolsConnected:true, width:390 });
  await routeTurn(page, { held, polls, finishAfter:1, sent });
  await say(page, '지난주 출결 분석해 줘');
  await expect.poll(() => sent.length).toBe(1);
  // when: Android가 WebView를 다시 만든다(새로고침)
  await page.reload();
  // then
  await expect(page.locator('#codiWorkLog')).toContainText('6장 모두 채점했어요. 틀린 문항은 3개예요.');
  await expect(page.locator('#codiWorkLog .codi-question')).toContainText('지난주 출결 분석해 줘');
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  expect(sent).toHaveLength(1);
});

test('given 서버에 닿지 않은 턴 when WebView가 새로 열리면 then 초안으로 되돌리지 않고 같은 requestId로 한 번 다시 보내 답을 보인다', async ({ page }) => {
  // given: 보내는 중에 앱이 끝나 서버가 이 턴을 모른다(상태 읽기 404)
  const sent = [], polls = [];
  await open(page, { agentEngine:true, toolsConnected:true, width:390 });
  await page.route(url => url.pathname.endsWith('/codi-agent/conversation'), route => {
    sent.push(route.request().postDataJSON());
    if (sent.length === 1) return; // 첫 전송은 끊긴 채 응답이 없다
    return route.fulfill({ contentType:'application/x-ndjson',
      body:JSON.stringify({ answer:{ conversationId:room, message:'다시 보내 받은 답', cards:[] } }) + '\n' });
  });
  await page.route(url => url.pathname.includes('/codi-agent/conversation/turns/'), route => { polls.push(1); route.fulfill({ status:404, json:{} }); });
  await say(page, '보내다 끊긴 요청');
  await expect.poll(() => sent.length).toBe(1);
  // when
  await page.reload();
  // then
  await expect(page.locator('#codiWorkLog')).toContainText('다시 보내 받은 답');
  await expect(page.locator('#codiWorkLog .codi-question')).toContainText('보내다 끊긴 요청');
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  expect(sent).toHaveLength(2);
  expect(sent[1].requestId).toBe(sent[0].requestId);
  expect(sent[1].message).toBe('보내다 끊긴 요청');
  await expect.poll(() => page.evaluate(() => window.codiLocalAttachments.read('TUTOR/7', 'turn'))).toBeUndefined();
});

test('given 서버가 받은 턴이 서버 재시작으로 사라짐 when 돌아오면 then 몰래 다시 돌리지 않고 질문과 다시 확인 단추를 보인다', async ({ page }) => {
  // given: 서버가 받았다(RUNNING을 한 번 읽음) → 그 뒤 서버가 이 턴을 모른다
  const sent = [], polls = [];
  await open(page, { agentEngine:true, toolsConnected:true, width:390 });
  await page.route(url => url.pathname.endsWith('/codi-agent/conversation'), route => { sent.push(1); });
  await page.route(url => url.pathname.includes('/codi-agent/conversation/turns/'), route => {
    polls.push(1);
    if (polls.length === 1) return route.fulfill({ json:{ state:'RUNNING', elapsedSeconds:5, text:'', tools:[] } });
    return route.fulfill({ status:404, json:{} });
  });
  await say(page, '비서방 대화 정리해 줘');
  await expect.poll(() => sent.length).toBe(1);
  await hideAndReturn(page);
  await expect(page.locator('#codiWorkRunText')).toContainText('코디가 일하는 중');
  // when: 다시 열린다
  await page.reload();
  // then: 실패가 아니라 멈춘 일로 안내하고 「다시 이어서」를 고르게 한다
  await expect(page.locator('#codiWorkStatus button')).toHaveText('다시 이어서');
  await expect(page.locator('#codiWorkStatus')).toContainText('서버를 새로 고치는 동안 이 일이 멈췄어요');
  await expect(page.locator('#codiWorkStatus')).not.toContainText('완료하지 못했습니다');
  await expect(page.locator('#codiWorkLog .codi-question')).toContainText('비서방 대화 정리해 줘');
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  expect(sent).toHaveLength(1);
});

test('given 긴 요청이 일하는 중 when 앱 정지로 스트림이 끊기고 돌아오면 then 서버 작업에 다시 붙어 답을 보이고 초안을 되돌리지 않는다', async ({ page }) => {
  // given
  const sent = [], held = [], polls = [];
  await open(page, { agentEngine:true, toolsConnected:true, width:390 });
  await routeTurn(page, { held, polls, finishAfter:2, sent });
  await say(page, '비서방 대화를 ① 요약 ② 누가 무엇을 제안 ③ 남은 질문 ④ 누가 맡을지로 정리해 줘');
  await expect.poll(() => sent.length).toBe(1);
  // when: 다른 앱으로 넘어가 WebView가 멈추며 스트림 연결이 끊기고, Capacitor resume이 늦게 한 번 더 온다
  await page.evaluate(() => { Object.defineProperty(document, 'hidden', { configurable:true, value:true }); document.dispatchEvent(new Event('visibilitychange')); });
  await held[0].abort('connectionreset');
  await page.evaluate(() => { delete document.hidden; document.dispatchEvent(new Event('visibilitychange')); });
  await page.waitForTimeout(300);
  await page.evaluate(() => document.dispatchEvent(new Event('resume')));
  // then
  await expect(page.locator('#codiWorkLog .codi-question')).toContainText('비서방 대화를 ① 요약');
  await expect(page.locator('#codiWorkLog')).toContainText('6장 모두 채점했어요. 틀린 문항은 3개예요.');
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  expect(sent).toHaveLength(1);
});

test('given 사진을 준비하는 중 when 다른 앱으로 넘어갔다 돌아오면 then 보내기를 멈추지 않고 서버 턴에 다시 붙는다', async ({ page }) => {
  // given: 사진 준비(크기 줄이기)가 오래 걸린다
  await page.addInitScript(() => {
    const original = window.createImageBitmap;
    window.createImageBitmap = (...args) => new Promise(resolve => setTimeout(resolve, 1200)).then(() => original(...args));
  });
  const sent = [], polls = [];
  await open(page, { agentEngine:true, toolsConnected:true, width:390 });
  await page.route(url => url.pathname.endsWith('/codi-agent/conversation'), route => { sent.push(1); });
  await page.route(url => url.pathname.includes('/codi-agent/conversation/turns/'), route => {
    polls.push(1);
    if (!sent.length) return route.fulfill({ status:404, json:{} });
    if (polls.length < 6) return route.fulfill({ json:{ state:'RUNNING', elapsedSeconds:3, text:'', tools:[] } });
    return route.fulfill({ json:{ state:'DONE', answer:{ conversationId:room, message:'6장 모두 채점했어요. 틀린 문항은 3개예요.', cards:[] } } });
  });
  await page.locator('#codiPhotoToggle').click();
  await page.locator('#codiPhotoInput').setInputFiles({ name:'exam.png', mimeType:'image/png', buffer:png });
  await say(page, '6장 채점해 줘');
  // when: 보내자마자 다른 앱으로 갔다가 사진 준비가 끝나기 전에 돌아온다
  await page.evaluate(() => { Object.defineProperty(document, 'hidden', { configurable:true, value:true }); document.dispatchEvent(new Event('visibilitychange')); });
  await page.waitForTimeout(1500);
  await page.evaluate(() => { delete document.hidden; document.dispatchEvent(new Event('visibilitychange')); });
  // then
  await expect(page.locator('#codiWorkLog')).toContainText('6장 모두 채점했어요. 틀린 문항은 3개예요.', { timeout:20000 });
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  await expect(page.locator('#codiWorkStatus')).not.toContainText('닿지 않았습니다');
  expect(sent).toHaveLength(1);
});

test('given 돌아온 직후 망이 불안정 when 이전 대화 읽기와 상태 읽기가 잠시 실패하면 then 턴을 버리지 않고 다시 붙어 답을 보인다', async ({ page }) => {
  // given
  const sent = [], held = [], polls = [];
  await open(page, { agentEngine:true, toolsConnected:true, width:390 });
  await page.route(url => url.pathname.endsWith('/codi-agent/conversation'), route => { sent.push(1); held.push(route); });
  await say(page, '지난주 출결 분석해 줘');
  await expect.poll(() => sent.length).toBe(1);
  await page.route(url => url.pathname === '/api/dashboard/codi-agent/session', route => route.abort('internetdisconnected'));
  await page.route(url => url.pathname.includes('/codi-agent/conversation/turns/'), route => {
    polls.push(1);
    if (polls.length <= 3) return polls.length === 2 ? route.fulfill({ status:503, json:{} }) : route.abort('internetdisconnected');
    return route.fulfill({ json:{ state:'DONE', answer:{ conversationId:room, message:'지난주 출결을 정리했어요.', cards:[] } } });
  });
  // when
  await hideAndReturn(page);
  // then
  await expect(page.locator('#codiWorkLog')).toContainText('지난주 출결을 정리했어요.', { timeout:30000 });
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  expect(sent).toHaveLength(1);
});

// 2026-12-12 실사용: 긴 일(비서방 올리기) 중 연결이 끊기면 서버는 일을 이어 가는데 화면은 실패처럼 보였다.
// 화면을 떠나지 않은 채 스트림만 끊겨도(통화 중·망 흔들림) 서버에 다시 붙고, 서버가 실패라고 할 때만 실패를 보인다.
test('given 스트림이 열린 뒤 끊김 when 서버가 받은 턴을 잃었으면(배포 재시작) then 실패 대신 다시 이어서를 보이고 누르면 같은 requestId로 이어서 답을 보인다', async ({ page }) => {
  // given: 서버가 받아 글을 흘리다가 연결이 끊긴다(답 없음). 그 뒤 서버는 이 턴을 모른다(재시작)
  const sent = [], polls = [];
  await open(page, { agentEngine:true, toolsConnected:true, width:390 });
  await page.route(url => url.pathname.endsWith('/codi-agent/conversation'), route => {
    sent.push(route.request().postDataJSON());
    if (sent.length === 1) return route.fulfill({ contentType:'application/x-ndjson', body:JSON.stringify({ text:'비서방 글을 읽는 중' }) + '\n' });
    return route.fulfill({ contentType:'application/x-ndjson',
      body:JSON.stringify({ answer:{ conversationId:room, message:'비서방에 정리해 올렸어요.', cards:[] } }) + '\n' });
  });
  await page.route(url => url.pathname.includes('/codi-agent/conversation/turns/'), route => { polls.push(1); route.fulfill({ status:404, json:{} }); });
  // when
  await say(page, '비서방에 오늘 회의 정리해서 올려 줘');
  // then: 실패 문구가 아니라 멈춘 일 안내와 「다시 이어서」
  await expect(page.locator('#codiWorkStatus button')).toHaveText('다시 이어서');
  await expect(page.locator('#codiWorkStatus')).not.toContainText('완료하지 못했습니다');
  expect(sent).toHaveLength(1);
  // when: 「다시 이어서」를 누른다
  await page.locator('#codiWorkStatus button').click();
  // then: 같은 requestId로 이어서 답을 보인다(서버는 같은 턴을 두 번 돌리지 않음)
  await expect(page.locator('#codiWorkLog')).toContainText('비서방에 정리해 올렸어요.');
  expect(sent).toHaveLength(2);
  expect(sent[1].requestId).toBe(sent[0].requestId);
  await expect(page.locator('#codiWorkStatus')).not.toContainText('다시 이어서');
});

test('given 보내자마자 연결이 끊겨 서버가 받지 못함 when 화면을 떠나지 않았어도 then 실패를 보이지 않고 같은 requestId로 한 번 다시 보내 답을 보인다', async ({ page }) => {
  // given
  const sent = [];
  await open(page, { agentEngine:true, toolsConnected:true, width:390 });
  await page.route(url => url.pathname.endsWith('/codi-agent/conversation'), route => {
    sent.push(route.request().postDataJSON());
    if (sent.length === 1) return route.abort('connectionreset');
    return route.fulfill({ contentType:'application/x-ndjson',
      body:JSON.stringify({ answer:{ conversationId:room, message:'다시 보내 받은 답', cards:[] } }) + '\n' });
  });
  await page.route(url => url.pathname.includes('/codi-agent/conversation/turns/'), route => route.fulfill({ status:404, json:{} }));
  // when
  await say(page, '끊긴 요청');
  // then
  await expect(page.locator('#codiWorkLog')).toContainText('다시 보내 받은 답');
  await expect(page.locator('#codiWorkStatus')).not.toContainText('같은 요청');
  expect(sent).toHaveLength(2);
  expect(sent[1].requestId).toBe(sent[0].requestId);
  await expect(page.locator('#codiWorkLog .codi-question')).toHaveCount(1);
});

test('given 서버가 이 턴을 실패로 끝냈다 when 돌아오면 then 그때만 실패 안내를 보이고 다시 돌아와도 같은 안내를 되풀이하지 않는다', async ({ page }) => {
  // given
  const sent = [], held = [], polls = [];
  await open(page, { agentEngine:true, toolsConnected:true, width:390 });
  await page.route(url => url.pathname.endsWith('/codi-agent/conversation'), route => { sent.push(1); held.push(route); });
  let state = 'RUNNING';
  await page.route(url => url.pathname.includes('/codi-agent/conversation/turns/'), route => {
    polls.push(state);
    if (state === 'RUNNING') return route.fulfill({ json:{ state:'RUNNING', elapsedSeconds:5, text:'', tools:[] } });
    return route.fulfill({ json:{ state:'FAILED', message:'답변을 완료하지 못했습니다.' } });
  });
  await say(page, '비서방에 올려 줘');
  await expect.poll(() => sent.length).toBe(1);
  await page.evaluate(() => { Object.defineProperty(document, 'hidden', { configurable:true, value:true }); document.dispatchEvent(new Event('visibilitychange')); });
  await held[0].abort('connectionreset');
  state = 'FAILED';
  // when
  await page.evaluate(() => { delete document.hidden; document.dispatchEvent(new Event('visibilitychange')); });
  // then
  await expect(page.locator('#codiWorkStatus')).toContainText('답변을 완료하지 못했습니다');
  const failedPolls = polls.length;
  // when: 다시 다른 앱에 갔다 돌아온다
  await hideAndReturn(page);
  await page.waitForTimeout(1500);
  // then: 끝난 턴을 다시 읽지 않고 같은 오류를 되풀이하지 않는다
  expect(polls.length).toBe(failedPolls);
  await expect(page.locator('#codiWorkStatus')).not.toContainText('답변을 완료하지 못했습니다');
  expect(sent).toHaveLength(1);
});
