const { test } = require('@playwright/test');
const { open, say, expect } = require('./codi-agent-fixture.cjs');

test('given 전화 비서 통화 when 코디 화면 then 이름·용건·회신 시간 카드', async ({ page }) => {
  // given
  const calls = [{ id:1, callerName:'김가명', purpose:'겨울 특강 시간표 문의', callbackTime:'내일 오후 4시', callerLast4:'1234',
    callStartedAt:'2026-12-07T05:00:00Z', receivedAt:'2026-12-07T05:02:00Z' }];
  // when
  await open(page, { calls });
  // then
  const card = page.locator('#codiCalls .codi-call-card');
  await expect(card).toHaveCount(1);
  await expect(card).toContainText('김가명 (뒷자리 1234)');
  await expect(card).toContainText('용건: 겨울 특강 시간표 문의');
  await expect(card).toContainText('회신 희망: 내일 오후 4시');
});

test('given 통화 없음 when 코디 화면 then 통화 카드 영역 숨김', async ({ page }) => {
  // given / when
  await open(page);
  // then
  await expect(page.locator('#codiCalls')).toBeHidden();
  await expect(page.locator('#codiTalk')).toBeEnabled();
});

test('given 코디 답 when 소리로 듣기 then 답 글은 그대로·선택한 목소리로 TTS 요청', async ({ page }) => {
  // given
  const tts = [];
  await page.addInitScript(() => { window.speechSynthesis.speak = () => {}; });
  await open(page, { tts });
  await page.locator('#codiMenuButton').click();
  await page.locator('#codiSettingsOpen').click();
  await page.getByRole('button', { name:/코디 목소리 바꾸기/ }).click();
  await page.getByRole('button', { name: '설정 닫기' }).click();
  await say(page, '민수 결석했어');
  const answer = page.locator('#codiWorkLog article.codi-answer[data-complete]').last();
  await expect(answer).toBeVisible();
  const before = await answer.textContent();
  // when
  await page.locator('.codi-listen').last().click();
  // then
  await expect.poll(() => tts.length).toBe(1);
  expect(tts[0].voice).toBe('male');
  expect(await answer.textContent()).toBe(before);
  expect(before).not.toContain('소리로 듣기');
});

async function openAndroidVoice(page, options = {}) {
  await page.addInitScript(() => {
    const listeners = { partialResults: new Set(), listeningState: new Set() };
    let result, failure;
    const probe = window.speechProbe = {
      starts: 0, stops: 0, peakListeners: 0,
      count: () => listeners.partialResults.size + listeners.listeningState.size,
      partial: text => listeners.partialResults.forEach(callback => callback({ matches: [text] })),
      fail: () => failure(new Error('Network error')),
      final: text => result({ matches: [text] })
    };
    window.Capacitor = { getPlatform: () => 'android', Plugins: { SpeechRecognition: {
      available: async () => ({ available: true, partialWithFinal: true, readyEvents: true }),
      checkPermissions: async () => ({ speechRecognition: 'granted' }),
      async addListener(name, callback) {
        const group = listeners[name];
        group.add(callback);
        probe.peakListeners = Math.max(probe.peakListeners, group.size);
        return { remove: async () => { group.delete(callback); } };
      },
      start(options) {
        if (!options.partialResults || !options.waitForFinal) throw Error('expected partial and final callbacks');
        probe.starts++;
        return new Promise((resolve, reject) => { result = resolve; failure = reject; });
      },
      async stop() { probe.stops++; failure?.(new Error('CANCELLED')); }
    } } };
  });
  return open(page, options);
}

test('given 첫 전화 인식 when 중간 결과 뒤 실패 then 상태 줄에 글·오류 안내가 보이고 마이크 받아쓰기 가능', async ({ page }) => {
  const session = await openAndroidVoice(page);
  const status = page.locator('#codiWorkVoiceStatus');
  await page.clock.install();
  await page.locator('#codiTalk').click();
  await expect.poll(() => page.evaluate(() => window.speechProbe.starts)).toBe(1);
  await page.evaluate(() => window.speechProbe.partial('내일 수업'));
  await expect(status).toHaveText('내일 수업');
  await page.clock.runFor(3100);
  await expect(status).toBeVisible();
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  await page.evaluate(() => window.speechProbe.fail());
  await expect(status).toContainText('키보드의 마이크');
  await expect.poll(() => page.evaluate(() => window.speechProbe.count())).toBe(0);

  await page.locator('#codiWorkMic').click();
  await expect.poll(() => page.evaluate(() => window.speechProbe.starts)).toBe(2);
  await page.evaluate(() => window.speechProbe.final('다음 수업을 준비해 줘'));
  await expect(page.locator('#codiWorkCommand')).toHaveValue('다음 수업을 준비해 줘');
  expect(session.calls).toHaveLength(0);
});

test('given 전화 인식 when 버튼·화면 숨김·페이지 이탈로 세 번 끝내면 then 이벤트별 리스너 최대 하나·종료 후 모두 제거', async ({ page }) => {
  await openAndroidVoice(page);
  const talk = page.locator('#codiTalk');
  for (const [index, reason] of ['button', 'hidden', 'pagehide'].entries()) {
    await talk.click();
    await expect.poll(() => page.evaluate(() => window.speechProbe.starts)).toBe(index + 1);
    if (reason === 'button') await talk.click();
    else if (reason === 'hidden') await page.evaluate(() => {
      Object.defineProperty(document, 'hidden', { configurable: true, value: true });
      document.dispatchEvent(new Event('visibilitychange'));
      delete document.hidden;
      document.dispatchEvent(new Event('visibilitychange'));
    });
    else await page.evaluate(() => window.dispatchEvent(new Event('pagehide')));
    await expect(talk).toHaveAttribute('aria-pressed', 'false');
    await expect.poll(() => page.evaluate(() => window.speechProbe.count())).toBe(0);
    await expect.poll(() => page.evaluate(() => window.speechProbe.stops)).toBe(2 * (index + 1));
  }
  expect(await page.evaluate(() => window.speechProbe.peakListeners)).toBe(1);
});

test('given 인식 응답 없음 when 전화 모드 30초 경과 then 이유를 알리고 마이크를 반납', async ({ page }) => {
  await openAndroidVoice(page);
  await page.clock.install();
  await page.locator('#codiTalk').click();
  await expect.poll(() => page.evaluate(() => window.speechProbe.starts)).toBe(1);
  await page.clock.fastForward(30001);
  await expect(page.locator('#codiWorkVoiceStatus')).toContainText('시간이 끝났습니다');
  await expect(page.locator('#codiTalk')).toHaveAttribute('aria-pressed', 'false');
  await expect.poll(() => page.evaluate(() => window.speechProbe.count())).toBe(0);
});

test('given 390px 가명 대화 when 읽기·계속·끄기를 요청하면 then 새 답만 요청한 횟수로 읽는다', async ({page}, info) => {
  const tts = [];
  const answer = '내일 첫 수업은 오후 두 시예요.\n가명반의 준비물은 연습장입니다.';
  await page.addInitScript(() => { window.speechSynthesis.speak = () => {}; });
  await open(page, { width:390, height:844, personal:true, agentEngine:true, tts, personalReply:answer });
  const completed = page.locator('#codiWorkLog article[data-complete]');
  await say(page, '대답을 소리로 하세요');
  await expect(page.getByRole('button',{name:/읽는 중/})).toBeVisible();
  const path = info.outputPath('codi-requested-voice-390.png');
  await page.screenshot({path});
  await info.attach('가명 대화 · 요청한 답 읽는 중 · 390px',{path,contentType:'image/png'});
  expect(tts.map(x=>x.text)).toEqual([answer.replace('\n',' ')]);
  await say(page, '다음 수업은 언제야?');
  await expect(completed).toHaveCount(2);
  expect(tts).toHaveLength(1);
  await say(page, '계속 소리로');
  await expect.poll(() => tts.length).toBe(2);
  await say(page, '준비물은 뭐야?');
  await expect.poll(() => tts.length).toBe(3);
  await say(page, '소리 꺼 줘');
  await expect(completed).toHaveCount(5);
  await say(page, '준비물 다시 알려 줘');
  await expect(completed).toHaveCount(6);
  expect(tts).toHaveLength(3);
});

test('given 자동 읽기의 TTS 요청 대기 중 when 전화 시작 then 늦게 도착한 답을 재생하지 않는다', async ({page}) => {
  await openAndroidVoice(page);
  await page.evaluate(() => { window.spoken = 0; window.speechSynthesis.speak = () => window.spoken++; });
  let release;
  const held = new Promise(resolve => { release = resolve; });
  await page.route('**/api/codi/tts', async route => {
    await held;
    await route.fulfill({status:503,body:''}).catch(() => {});
  });
  const pending = page.waitForRequest('**/api/codi/tts');
  await say(page,'소리로 답해');
  await pending;
  const cancelled = page.waitForEvent('requestfailed', r => r.url().endsWith('/api/codi/tts'));
  await page.locator('#codiTalk').click();
  release();
  await cancelled;
  await expect.poll(() => page.evaluate(() => window.speechProbe.starts)).toBe(1);
  expect(await page.evaluate(() => window.spoken)).toBe(0);
  await page.locator('#codiTalk').click();
});

test('given 자동 읽기를 요청한 답 대기 중 when 전화가 먼저 시작되면 then 소리로 듣기는 통화 종료까지 잠긴다', async ({page}) => {
  const tts = [];
  const session = await openAndroidVoice(page, {hold:true, tts});
  const arrived = page.waitForRequest('**/api/dashboard/codi-agent/conversation');
  await say(page, '소리로 답해');
  await arrived;
  const phone = page.locator('#codiTalk');
  await phone.click();
  await expect.poll(() => page.evaluate(() => window.speechProbe.starts)).toBe(1);
  session.release();

  const read = page.locator('#codiWorkLog .codi-listen').last();
  await expect(page.locator('article.codi-answer[data-complete]')).toBeVisible();
  await expect(read).toBeDisabled();
  expect(tts).toHaveLength(0);
  await phone.click();
  await expect(read).toBeEnabled();
  expect(tts).toHaveLength(0);
  await read.click();
  await expect.poll(() => tts.length).toBe(1);
});

test('given 계속 읽던 대화 when 새로고침하면 then 지난 답은 조용하고 다음 답의 오디오만 재생된다', async ({page}) => {
  await page.emulateMedia({reducedMotion:"reduce"});
  await page.addInitScript(() => {
    window.playbacks = 0;
    window.speechSynthesis.speak = utterance => {
      window.playbacks++;
      utterance.onend();
    };
  });
  const tts = [];
  await open(page, {agentEngine:true, tts});
  await say(page,'계속 소리로');
  await expect.poll(() => page.evaluate(() => window.playbacks)).toBe(1);
  await page.reload();
  await expect(page.locator('article.codi-answer[data-complete]')).toBeVisible();
  expect(tts).toHaveLength(1);
  await say(page,'이번 주 계획을 알려 줘');
  await expect.poll(() => page.evaluate(() => window.playbacks)).toBe(1);
  expect(tts).toHaveLength(2);
});
