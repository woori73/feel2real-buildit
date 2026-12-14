const { test } = require('@playwright/test');
const { open, say, expect } = require('./codi-agent-fixture.cjs');
const { fakeMicrophone, fakeDictation } = require('./codi-voice-media.cjs');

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

test('given 남성 목소리 when 「소리로 답해」라고 말하면 then 답 글은 그대로·선택한 목소리로 TTS 요청, 답 아래 「소리로 듣기」 단추는 없다', async ({ page }) => {
  // given
  const tts = [];
  await page.addInitScript(() => { window.spokenTexts = []; window.speechSynthesis.speak = u => { window.spokenTexts.push(u.text); }; });
  await open(page, { tts });
  await page.locator('#codiMenuButton').click();
  await page.locator('#codiSettingsOpen').click();
  await page.getByRole('button', { name:/코디 목소리 바꾸기/ }).click();
  await page.getByRole('button', { name: '설정 닫기' }).click();
  // when
  await say(page, '민수 결석했어 소리로 답해');
  // then
  const answer = page.locator('#codiWorkLog article.codi-answer[data-complete]').last();
  await expect(answer).toBeVisible();
  await expect.poll(() => tts.length).toBe(1);
  expect(tts[0].voice).toBe('male');
  expect(await answer.textContent()).not.toContain('소리로 듣기');
  await expect(page.locator('#codiWorkLog').getByRole('button', { name: /소리로 듣기/ })).toHaveCount(0);
});

async function openAndroidVoice(page, options = {}) {
  await fakeMicrophone(page);
  const session = await open(page, options);
  await fakeDictation(page);
  return session;
}

test('given 전화 대화 when 쉬어 가며 길게 말한 뒤 조용해지면 then 한 차례 녹음 전체를 한 번 받아써 그대로 보낸다', async ({ page }) => {
  // given
  const session = await openAndroidVoice(page);
  const parts = ['내일 오후 세 시 수업을 네 시로 옮기고 ', '학부모님들께 안내 문자 보낼 준비해 줘 ', '그리고 보강 일정도 같이 정리해 줘'];
  await page.locator('#codiTalk').click();
  await expect.poll(() => page.evaluate(() => window.mediaProbe.opened)).toBe(1);
  // when: 말(0.5초 소리) → 1초 쉼(끊지 않음) → 말(0.5초 소리) → 조용
  await page.evaluate(text => window.mediaProbe.say(text), parts[0]);
  await page.waitForTimeout(500);
  await page.evaluate(() => window.mediaProbe.silence());
  await page.waitForTimeout(1000);
  await page.evaluate(texts => texts.forEach(text => window.mediaProbe.say(text)), parts.slice(1));
  await page.waitForTimeout(500);
  await page.evaluate(() => window.mediaProbe.silence());
  // then
  await expect.poll(() => session.calls.length, { timeout: 10000 }).toBe(1);
  expect(session.calls[0].message).toBe(parts.join(''));
  await page.locator('#codiTalk').click();
  await expect(page.locator('#codiTalk')).toHaveAttribute('aria-pressed', 'false');
});

test('given 전화 듣는 중 when 버튼·화면 숨김·페이지 이탈로 세 번 끝내면 then 매번 마이크를 반납한다', async ({ page }) => {
  await openAndroidVoice(page);
  const talk = page.locator('#codiTalk');
  for (const [index, reason] of ['button', 'hidden', 'pagehide'].entries()) {
    await talk.click();
    await expect.poll(() => page.evaluate(() => window.mediaProbe.opened)).toBe(index + 1);
    if (reason === 'button') await talk.click();
    else if (reason === 'hidden') await page.evaluate(() => {
      Object.defineProperty(document, 'hidden', { configurable: true, value: true });
      document.dispatchEvent(new Event('visibilitychange'));
      delete document.hidden;
      document.dispatchEvent(new Event('visibilitychange'));
    });
    else await page.evaluate(() => window.dispatchEvent(new Event('pagehide')));
    await expect(talk).toHaveAttribute('aria-pressed', 'false');
    await expect.poll(() => page.evaluate(() => window.mediaProbe.stopped)).toBe(index + 1);
  }
});

test('given 마이크 권한 거부 when 전화 then 이유를 알리고 전화를 끝낸다', async ({ page }) => {
  await fakeMicrophone(page, { denied: true });
  await open(page);
  await page.locator('#codiTalk').click();
  await expect(page.locator('#codiWorkVoiceStatus')).toContainText('마이크 권한을 허용해 주세요');
  await expect(page.locator('#codiTalk')).toHaveAttribute('aria-pressed', 'false');
});

test('given 390px 가명 대화 when 읽기·계속·끄기를 요청하면 then 새 답만 요청한 횟수로 읽는다', async ({page}, info) => {
  const tts = [];
  const answer = '내일 첫 수업은 오후 두 시예요.\n가명반의 준비물은 연습장입니다.';
  await page.addInitScript(() => { window.spokenTexts = []; window.speechSynthesis.speak = u => { window.spokenTexts.push(u.text); }; });
  await open(page, { width:390, height:844, personal:true, agentEngine:true, tts, personalReply:answer });
  const completed = page.locator('#codiWorkLog article[data-complete]');
  await say(page, '대답을 소리로 하세요');
  await expect.poll(() => tts.length).toBe(1);
  const path = info.outputPath('codi-requested-voice-390.png');
  await page.screenshot({path});
  await info.attach('가명 대화 · 요청한 답 읽는 중 · 390px',{path,contentType:'image/png'});
  // 첫 문장 소리만 먼저 요청한다. 서버 목소리가 꺼져 있으면(503) 기기 목소리가 답 전체를 한 번 읽는다.
  expect(tts.map(x=>x.text)).toEqual(['내일 첫 수업은 오후 두 시예요.']);
  await expect.poll(() => page.evaluate(() => window.spokenTexts)).toEqual([answer.replace('\n',' ')]);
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
  expect(await page.evaluate(() => window.spokenTexts.length)).toBe(3);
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
  await expect.poll(() => page.evaluate(() => window.mediaProbe.opened)).toBe(1);
  expect(await page.evaluate(() => window.spoken)).toBe(0);
  await page.locator('#codiTalk').click();
});

test('given 자동 읽기를 요청한 답 대기 중 when 전화가 먼저 시작되면 then 통화 중 도착한 답은 읽지 않는다', async ({page}) => {
  const tts = [];
  const session = await openAndroidVoice(page, {hold:true, tts});
  const arrived = page.waitForRequest('**/api/dashboard/codi-agent/conversation');
  await say(page, '소리로 답해');
  await arrived;
  const phone = page.locator('#codiTalk');
  await phone.click();
  await expect.poll(() => page.evaluate(() => window.mediaProbe.opened)).toBe(1);
  session.release();

  await expect(page.locator('article.codi-answer[data-complete]')).toBeVisible();
  expect(tts).toHaveLength(0);
  await phone.click();
  await expect(phone).toHaveAttribute('aria-pressed', 'false');
  expect(tts).toHaveLength(0);
  await expect(page.locator('#codiWorkLog').getByRole('button', { name: /소리로 듣기/ })).toHaveCount(0);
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

// ---------- 앱(코디 통화 알림)에서는 다른 앱으로 가도 통화가 이어진다 ----------
async function openAppCall(page, { overlay = true } = {}) {
  await fakeMicrophone(page);
  await page.addInitScript(overlayGranted => {
    const callListeners = {};
    const probe = window.callProbe = {
      callStarts: 0, callStops: 0, attached: 0, confirms: 0,
      hangup: () => callListeners.hangup?.({}),
      screen: image => callListeners.screen?.({ image, mime: 'image/jpeg' })
    };
    window.confirm = () => { probe.confirms++; return false; };
    window.Capacitor = { getPlatform: () => 'android', isNativePlatform: () => true,
      isPluginAvailable: name => name === 'CodiCall',
      Plugins: {
        CodiCall: {
          async addListener(name, callback) { callListeners[name] = callback; return { remove: async () => {} }; },
          async start() { probe.callStarts++; return { overlay: overlayGranted, active: true }; },
          async stop() { probe.callStops++; },
          async overlayStatus() { return { overlay: overlayGranted }; },
          async openOverlaySettings() { return { overlay: overlayGranted }; },
          async screenAttached() { probe.attached++; }
        }
      } };
  }, overlay);
  return open(page);
}

test('given 앱에서 코디 통화 중 when 다른 앱으로 가 화면이 숨겨짐 then 통화·듣기가 이어지고 세션을 내리지 않는다', async ({ page }) => {
  // given
  await openAppCall(page);
  const talk = page.locator('#codiTalk');
  await talk.click();
  await expect.poll(() => page.evaluate(() => window.mediaProbe.opened)).toBe(1);
  await expect.poll(() => page.evaluate(() => window.callProbe.callStarts)).toBe(1);
  const stopsBefore = await page.evaluate(() => window.mediaProbe.stopped); 
  // when
  await page.evaluate(() => {
    Object.defineProperty(document, 'hidden', { configurable: true, value: true });
    document.dispatchEvent(new Event('visibilitychange'));
    document.dispatchEvent(new Event('resume'));
  });
  // then
  await expect(talk).toHaveAttribute('aria-pressed', 'true');
  expect(await page.evaluate(() => window.mediaProbe.stopped)).toBe(stopsBefore);
  expect(await page.evaluate(() => window.callProbe.callStops)).toBe(0);
  await expect(page.locator('#codiChat')).not.toHaveClass(/checking/);
});

test('given 앱에서 코디 통화 중 when 알림·떠 있는 코디의 「끝내기」 then 통화와 듣기를 끝내고 알림을 거둔다', async ({ page }) => {
  // given
  await openAppCall(page);
  const talk = page.locator('#codiTalk');
  await talk.click();
  await expect.poll(() => page.evaluate(() => window.mediaProbe.opened)).toBe(1);
  const stopsBefore = await page.evaluate(() => window.mediaProbe.stopped);
  // when
  await page.evaluate(() => window.callProbe.hangup());
  // then
  await expect(talk).toHaveAttribute('aria-pressed', 'false');
  await expect.poll(() => page.evaluate(() => window.mediaProbe.stopped)).toBeGreaterThan(stopsBefore);
  await expect.poll(() => page.evaluate(() => window.callProbe.callStops)).toBe(1);
});

test('given 앱에서 코디 통화 중 when 「화면 보여주기」 한 장이 옴 then 입력창 사진으로 붙이고 보냈어요 안내를 요청', async ({ page }) => {
  // given
  await openAppCall(page);
  await page.locator('#codiTalk').click();
  await expect.poll(() => page.evaluate(() => window.callProbe.callStarts)).toBe(1);
  const jpeg = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=';
  // when
  await page.evaluate(image => window.callProbe.screen(image), jpeg);
  // then
  await expect.poll(() => page.evaluate(() => window.callProbe.attached)).toBe(1);
  await expect(page.locator('#codiPhotoToggle')).toHaveAttribute('aria-pressed', 'true');
  await expect(page.locator('#codiWorkVoiceStatus')).toContainText('화면 1장을 붙였어요');
});

test('given 처음 통화·떠 있는 코디 권한 없음 when 전화 버튼 then 한 번만 설명하고 거절해도 통화 시작', async ({ page }) => {
  // given
  await openAppCall(page, { overlay: false });
  const talk = page.locator('#codiTalk');
  // when
  await talk.click();
  // then
  await expect.poll(() => page.evaluate(() => window.mediaProbe.opened)).toBe(1);
  expect(await page.evaluate(() => window.callProbe.confirms)).toBe(1);
  await talk.click();
  await expect(talk).toHaveAttribute('aria-pressed', 'false');
  await talk.click();
  await expect.poll(() => page.evaluate(() => window.mediaProbe.opened)).toBe(2);
  expect(await page.evaluate(() => window.callProbe.confirms)).toBe(1);
});
