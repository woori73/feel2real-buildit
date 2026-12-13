const { test } = require('@playwright/test');
const { open, choose, say, expect } = require('./codi-agent-fixture.cjs');
async function speech(page, options = {}) {
  await page.addInitScript(options => {
    let resolve, reject, listener;
    window.voiceMock = { starts: 0, stops: 0,
      result: text => resolve({ matches: [text] }), error: (message = 'PRIVATE_TRANSCRIPT_DO_NOT_LOG', code) => reject(Object.assign(new Error(message), code ? { code } : {})),
      ended: () => listener({ status: 'stopped' }) };
    window.Capacitor = { getPlatform: () => 'android', Plugins: { SpeechRecognition: {
      available: async () => ({ available: !options.unsupported }),
      checkPermissions: async () => ({ speechRecognition: options.denied ? 'denied' : 'granted' }),
      requestPermissions: async () => ({ speechRecognition: 'denied' }),
      addListener: async (_, callback) => { listener = callback; return { remove: async () => {} }; },
      start: async () => { window.voiceMock.starts++; return new Promise((done, fail) => { resolve = done; reject = fail; }); },
      finish: async () => resolve({ matches: [] }),
      stop: async () => { window.voiceMock.stops++; }
    } } };
  }, options);
}
async function dictate(page, text, work = true) {
  await page.locator(work ? '#codiWorkMic' : '#codiMic').click();
  await expect.poll(() => page.evaluate(() => window.voiceMock.starts)).toBeGreaterThan(0);
  await page.evaluate(text => { window.voiceMock.ended(); window.voiceMock.result(text); }, text);
  await expect(page.locator(work ? '#codiWorkCommand' : '#codiCommand')).toHaveValue(text);
}
test('given 원장 음성 when 결석 입력 then 자동전송 0·선택 승인 후 기록·undo', async ({ page }) => {
  // given
  await speech(page); const state = await open(page); const errors = []; page.on('pageerror', e => errors.push(e.message));
  // when
  await dictate(page, '민수 결석했어');
  // then
  expect(state.calls).toHaveLength(0); expect(state.general).toHaveLength(0); expect(state.rows()).toBe(0);
  // 듣는 상태는 입력창 안(안내 문구·눌린 마이크)에만 보이고 위에 줄이 생기지 않는다. 전송은 ↑ 를 누를 때만.
  await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'true');
  await expect(page.locator('#codiWorkCommand')).toHaveAttribute('placeholder', /다 말하면 ↑ 를 누르세요/);
  await expect(page.locator('#codiWorkVoiceStatus')).toBeEmpty();
  await page.locator('#codiWorkSend').click(); await choose(page); expect(state.rows()).toBe(0);
  await page.getByRole('button', { name: '승인하고 기록', exact: true }).click();
  await expect(page.getByRole('button', { name: '10분 내 출결 취소' })).toBeVisible(); expect(state.rows()).toBe(1);
  await page.getByRole('button', { name: '10분 내 출결 취소' }).click();
  await expect(page.locator('#codiWorkLog')).toContainText('취소됨'); expect(state.cancelled()).toBe(true); expect(errors).toEqual([]);
});
test('given 안내문 음성 when 검토 후 전송 then 승인 전 계량 불변·승인 후 +1', async ({ page }) => {
  // given / when
  await speech(page); const state = await open(page, { notice: true }); await dictate(page, '금요일 휴원 안내문 써줘');
  // then
  expect(state.count()).toBe(2); expect(state.calls).toHaveLength(0);
  await page.locator('#codiWorkSend').click(); await expect(page.getByRole('button', { name: '승인하고 저장' })).toBeVisible();
  expect(state.rows()).toBe(0); expect(state.count()).toBe(2);
  await page.getByRole('button', { name: '승인하고 저장' }).click();
  await expect(page.locator('#codiWorkUsage')).toHaveText('이번 달 안내문 3건'); expect(state.rows()).toBe(1);
});
test('given 업무 화면 when 음성을 입력 then 업무 입력만 바뀌고 모델 요청은 전송하지 않는다', async ({ page }) => {
  // given
  await speech(page);
  const state = await open(page);
  // when
  await dictate(page, '휴원 안내문');
  // then
  await expect(page.locator('#codiMic')).toBeHidden();
  await expect(page.locator('#codiCommand')).toHaveCount(0);
  expect(state.general).toHaveLength(0);
  expect(state.calls).toHaveLength(0);
});
for (const [option, instruction] of Object.entries({ denied:'설정 → 앱 → 코디 → 권한에서 마이크를 허용해 주세요',
  unsupported:'이 휴대폰에서 음성 인식을 찾지 못했습니다. 키보드 마이크를 써 주세요', oldApk:'앱을 최신 버전으로 다시 설치해 주세요' })) {
  test(`given ${option} when 마이크 then 원인별 안내·입력 보존·전송 0`, async ({ page }) => {
    // given
    if (option !== 'oldApk') await speech(page, { [option]: true });
    else await page.addInitScript(() => { window.Capacitor = {getPlatform:()=> 'android', Plugins:{}}; });
    const state = await open(page); await page.locator('#codiWorkCommand').fill('기존 입력');
    // when
    await page.locator('#codiWorkMic').click();
    // then
    await expect(page.locator('#codiWorkVoiceStatus')).toHaveText(instruction);
    await expect(page.locator('#codiWorkCommand')).toHaveValue('기존 입력'); expect(state.calls).toHaveLength(0);
    await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'false');
  });
}
test('given 업무 음성 인식 중 when 화면 이탈 then 늦은 결과 양쪽 입력 미반영', async ({ page }) => {
  // given
  await speech(page); const state = await open(page); await page.locator('#codiWorkMic').click();
  await expect.poll(() => page.evaluate(() => window.voiceMock.starts)).toBe(1);
  // when
  await page.evaluate(() => { window.dispatchEvent(new Event('pagehide')); window.voiceMock.result('업무 자료'); });
  // then
  await expect(page.locator('#codiCommand')).toHaveCount(0); await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  expect(state.calls).toHaveLength(0); expect(state.general).toHaveLength(0);
  expect(await page.evaluate(() => window.voiceMock.stops)).toBe(2);
});
test('given 음성 인식 중 when 세션 해제 then 전사 폐기·마이크 비활성', async ({ page }) => {
  // given
  await speech(page); await open(page); await page.locator('#codiWorkMic').click();
  await expect.poll(() => page.evaluate(() => window.voiceMock.starts)).toBe(1);
  // when
  await page.evaluate(() => { window.dispatchEvent(new CustomEvent('codi-session', { detail: null })); window.voiceMock.result('학생 정보'); });
  // then
  await expect(page.locator('#codiWorkCommand')).toHaveValue(''); await expect(page.locator('#codiWorkMic')).toBeDisabled();
  await expect(page.locator('#codiMic')).toHaveCount(0); await expect(page.locator('#codiWorkVoiceStatus')).toBeEmpty();
});
test('given 인식 오류 when 실패 then 전사 로그 0·44px·작은 화면 재시도·취소', async ({ page }) => {
  // given
  const messages = []; page.on('console', message => messages.push(message.text()));
  await speech(page); await open(page); await page.locator('#codiWorkMic').click();
  await expect.poll(() => page.evaluate(() => window.voiceMock.starts)).toBe(1);
  // when
  await page.evaluate(() => window.voiceMock.error());
  await expect.poll(() => page.evaluate(() => window.voiceMock.starts)).toBe(2);
  await page.evaluate(() => window.voiceMock.error());
  // then
  await expect(page.locator('#codiWorkVoiceStatus')).toContainText('키보드의 마이크');
  expect(messages.join('\n')).not.toContain('PRIVATE_TRANSCRIPT');
  for (const height of [780, 430]) {
    await page.setViewportSize({ width: 360, height });
    await expect.poll(() => page.locator('#codiChat').evaluate(el => Math.round(el.getBoundingClientRect().height))).toBe(height);
    const box = await page.locator('#codiWorkMic').boundingBox(); expect(box.width).toBeGreaterThanOrEqual(44); expect(box.height).toBeGreaterThanOrEqual(44);
    expect(box.x + box.width).toBeLessThanOrEqual(360); expect(box.y + box.height).toBeLessThanOrEqual(height);
  }
  await page.locator('#codiWorkMic').click(); await expect.poll(() => page.evaluate(() => window.voiceMock.starts)).toBe(3);
  await page.locator('#codiWorkMic').click(); await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'false');
});

test('given 폴드6 좁은 화면 when 받아쓰는 중 then 입력창·마이크가 가로로 잘리지 않고 화면 안에 있다', async ({ page }) => {
  // given / when
  await speech(page);
  await open(page, { width:320, height:640 });
  await dictate(page, '민수 채점');
  // then
  const input = await page.locator('#codiWorkCommand').boundingBox();
  const mic = await page.locator('#codiWorkMic').boundingBox();
  const footer = await page.locator('#codiWorkComposer').boundingBox();
  expect(input.x + input.width).toBeLessThanOrEqual(320);
  expect(mic.x + mic.width).toBeLessThanOrEqual(320);
  expect(footer.y + footer.height).toBeLessThanOrEqual(640);
});

for (const width of [360, 390]) {
  for (const scale of [130, 150]) {
    test(`given ${width}px 글자 ${scale}% when 여러 문장 받아쓰기 then 위쪽 버튼 한 줄과 입력 스크롤 유지`, async ({ page }, testInfo) => {
      // given
      await speech(page);
      const state = await open(page, { width, academyName: '코디 검증용 가상 학원 초등 중등 교육센터' });
      await page.evaluate(scale => { document.documentElement.style.fontSize = scale + '%'; }, scale);
      await expect.poll(() => page.locator('body').evaluate(el => parseFloat(getComputedStyle(el).fontSize)))
        .toBeCloseTo(16 * scale / 100);
      const input = page.locator('#codiWorkCommand');
      const originalHeight = (await input.boundingBox()).height;
      const first = '내용은 맞는데';
      const second = '아직 기록하지 말고 수업 일정을 먼저 확인해 주세요. '.repeat(7).trim();
      // when
      await dictate(page, first);
      await expect.poll(() => page.evaluate(() => window.voiceMock.starts)).toBe(2);
      await page.evaluate(text => window.voiceMock.result(text), second);
      await expect(input).toHaveValue(first + ' ' + second);
      // then
      const size = await input.evaluate(el => ({
        height: el.clientHeight, content: el.scrollHeight, line: parseFloat(getComputedStyle(el).lineHeight)
      }));
      expect(size.height).toBeGreaterThan(originalHeight);
      expect(size.height).toBeLessThanOrEqual(Math.ceil(5 * size.line + 17));
      expect(size.content).toBeGreaterThan(size.height);
      const top = [await page.getByRole('button', { name: '메뉴 열기' }).boundingBox(), await page.getByRole('button', { name: '초대' }).boundingBox()];
      expect(Math.abs((top[0].y + top[0].height / 2) - (top[1].y + top[1].height / 2))).toBeLessThan(1);
      expect(top[1].x + top[1].width).toBeLessThanOrEqual(width);
      await testInfo.attach(`voice-${width}-${scale}`, { body: await page.screenshot(), contentType: 'image/png' });
      expect(state.calls).toHaveLength(0);
      await page.locator('#codiWorkSend').click();
      await expect.poll(() => state.calls.length).toBe(1);
      await page.evaluate(() => window.voiceMock.result('늦은 결과'));
      await expect(input).toHaveValue('');
      expect(state.calls[0].message).toBe(first + ' ' + second);
    });
  }
}

test('given 받아쓴 뒤 when 직접 글자를 바꿨다가 복구하면 then 늦은 전사도 넣지 않음', async ({ page }) => {
  await speech(page);
  const state = await open(page);
  await dictate(page, '첫 문장');
  const input = page.locator('#codiWorkCommand');
  await input.press('End');
  await input.press('x');
  await input.press('Backspace');
  await page.evaluate(() => window.voiceMock.result('늦은 결과'));
  await expect(input).toHaveValue('첫 문장');
  await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'false');
  expect(state.calls).toHaveLength(0);
});

test('given 받아쓴 휴대폰 번호 when 전송 then 카톡 안내만 표시하고 요청과 대화 기록 생략', async ({ page }) => {
  // given
  await speech(page);
  const state = await open(page);
  await dictate(page, '학부모 번호 010.0000.1234');
  // when
  await page.locator('#codiWorkSend').click();
  // then
  await expect(page.locator('#codiWorkStatus')).toHaveText('전화번호는 코디에 입력하지 않아요. 안내문은 초안을 만든 뒤 [카톡으로 보내기]로 학부모님께 직접 보내 주세요.');
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  await expect(page.locator('#codiWorkLog')).not.toContainText('010.0000.1234');
  expect(state.calls).toHaveLength(0);
  expect(state.general).toHaveLength(0);
});

test('given 전화 대화에서 첫 단어 뒤 짧은 쉼 when 끝 문장 확정 then 미리 보여 준 뒤 전체를 한 번 전송', async ({ page }) => {
  // given: 「오늘」 뒤 1.5초 쉼(끝나지 않은 말은 1.8초까지 기다린다)
  await speech(page);
  const state = await open(page);
  await page.clock.install({ time: new Date('2026-01-01T00:00:00Z') });
  await page.clock.pauseAt(new Date('2026-01-01T00:01:00Z'));
  await page.locator('#codiTalk').click();
  await page.evaluate(() => window.voiceMock.result('오늘'));
  await expect(page.locator('#codiWorkCommand')).toHaveValue('오늘');
  await page.clock.runFor(1500);
  expect(state.calls).toHaveLength(0);
  // when: 이어서 말한 끝난 문장이 확정되면
  await page.evaluate(() => window.voiceMock.result('2학기 기말 직보 수업을 한다'));
  // then: 다시 기다리지 않고 두 말을 합친 한 문장을 한 번만 보낸다
  const sentence = '오늘 2학기 기말 직보 수업을 한다';
  await expect.poll(() => state.calls.length).toBe(1);
  expect(state.calls[0].message).toBe(sentence);
  await page.clock.runFor(5000);
  expect(state.calls).toHaveLength(1);
});

test('given 전화 대화 도중 일부 문장 확정 when 네트워크 오류 then 입력을 보존하고 보내지 않는다', async ({ page }) => {
  await speech(page);
  const state = await open(page);
  await page.clock.install({ time: new Date('2026-01-01T00:00:00Z') });
  await page.clock.pauseAt(new Date('2026-01-01T00:01:00Z'));
  await page.locator('#codiTalk').click();
  await page.evaluate(() => window.voiceMock.result('오늘 해야 하는'));
  // 인터넷이 끊기면 보내도 실패하므로 받아쓴 글을 입력창에 남긴다.
  await page.evaluate(() => window.voiceMock.error('Network error', 'SPEECH_2'));
  await page.clock.runFor(5000);
  await expect(page.locator('#codiWorkCommand')).toHaveValue('오늘 해야 하는');
  await expect(page.locator('#codiTalk')).toHaveAttribute('aria-pressed', 'false');
  expect(state.calls).toHaveLength(0);
});

test('given 전화 대화에서 말을 확정 when 다음 인식기 재시작이 바쁨 오류 then ↑ 없이 들은 말을 보낸다', async ({ page }) => {
  await speech(page);
  const state = await open(page);
  await page.clock.install({ time: new Date('2026-01-01T00:00:00Z') });
  await page.clock.pauseAt(new Date('2026-01-01T00:01:00Z'));
  await page.locator('#codiTalk').click();
  await page.evaluate(() => window.voiceMock.result('관악캠퍼스가 맞다'));
  await page.evaluate(() => window.voiceMock.error('RecognitionService busy', 'SPEECH_BEFORE_READY_8'));
  await page.clock.runFor(1000);
  await expect.poll(() => state.calls.length).toBe(1);
  expect(state.calls[0].message).toBe('관악캠퍼스가 맞다');
});

// 한국어는 한두 어절도 온전한 대답이라 짧아도 그대로 보낸다.
for (const [context, spoken] of [
  ['일반 답변', '네.'],
  ['승인 대기 카드', '그거 해'],
  ['직전 질문', '그거 해'],
  ['일반 답변', '오늘'],
  ['직전 질문', '관악캠퍼스가 맞다']
]) {
  test(`given ${context} when 전화로 ${spoken} then 메시지 한 번 전송`, async ({ page }) => {
    await speech(page);
    const state = await open(page);
    const cards = context === '승인 대기 카드' ? [{
      id: 'example-draft', type: 'ATTENDANCE', status: 'review_required', summary: '가명 학생 출결 초안'
    }] : [];
    await page.route('**/codi-agent/conversation', route => route.fulfill({ json: {
      conversationId: 'example-room', message: context === '직전 질문' ? '어느 쪽이 좋을까요?' : '확인했어요.', cards
    } }), { times: 1 });
    await say(page, '준비 상태 확인해 줘');
    await expect(page.locator('article.codi-answer[data-complete]').last()).toBeVisible();
    await page.clock.install({ time: new Date('2026-01-01T00:00:00Z') });
    await page.clock.pauseAt(new Date('2026-01-01T00:01:00Z'));
    await page.locator('#codiTalk').click();
    await page.evaluate(text => window.voiceMock.result(text), spoken);
    await page.clock.runFor(4001);
    await expect.poll(() => state.calls.length).toBe(1);
    expect(state.calls[0].message).toBe(spoken);
    expect(state.calls[0].action).toBeFalsy();
    expect(state.rows()).toBe(0);
  });
}

test('given 폴드 커버 받아쓰기 when 두 구간 사이에 쉬어도 then 직접 멈추고 보낼 때까지 전체 문장이 남는다', async ({page}, info) => {
  await speech(page);
  const state=await open(page,{width:390,academyName:'가명 시연 학원'});
  await page.clock.install();
  await page.locator('#codiWorkMic').click();
  await page.evaluate(()=>window.voiceMock.result('오늘 압구정중 2학년'));
  await page.clock.runFor(1500);
  await page.evaluate(()=>window.voiceMock.result('예시중 2학년 직보 수업'));
  await page.clock.runFor(6000);
  const input=page.locator('#codiWorkCommand');
  await expect(input).toHaveValue('오늘 압구정중 2학년 예시중 2학년 직보 수업');
  await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed','true');
  await page.locator('#codiWorkMic').click();
  await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed','false');
  expect(state.calls).toHaveLength(0);
  const image=await page.screenshot();
  await info.attach('390px 가명 받아쓰기 재현',{body:image,contentType:'image/png'});
  if(process.env.CODI_VOICE_SCREENSHOT) await require('node:fs/promises').writeFile(process.env.CODI_VOICE_SCREENSHOT,image);
  await page.locator('#codiWorkSend').click();
  await expect.poll(()=>state.calls.length).toBe(1);
  expect(state.calls[0].voiceInput).toBe(true);
});

// 안드로이드 13+ 연속 받아쓰기 다리(가짜): 중간 결과·구간 확정을 보내고, 세션은 멈출 때까지 이어진다.
async function continuousSpeech(page) {
  await page.addInitScript(() => {
    const handlers = {}; let resolve;
    window.liveMock = { starts: [], finishes: 0, stops: 0,
      ready: () => handlers.listeningState?.({ status: 'ready' }),
      partial: text => handlers.partialResults?.({ matches: [text] }),
      segment: text => handlers.segmentResults?.({ matches: [text] }),
      end: () => resolve?.({ matches: [], segmented: true }) };
    window.Capacitor = { getPlatform: () => 'android', Plugins: { SpeechRecognition: {
      available: async () => ({ available: true, partialWithFinal: true, readyEvents: true, segmentedSession: true }),
      checkPermissions: async () => ({ speechRecognition: 'granted' }),
      addListener: async (name, callback) => { handlers[name] = callback; return { remove: async () => { delete handlers[name]; } }; },
      removeAllListeners: async () => {},
      start: async options => { window.liveMock.starts.push(options); return new Promise(done => { resolve = done; }); },
      finish: async () => { window.liveMock.finishes++; },
      stop: async () => { window.liveMock.stops++; }
    } } };
  });
}
async function listen(page) {
  await page.locator('#codiWorkMic').click();
  await expect.poll(() => page.evaluate(() => window.liveMock.starts.length)).toBe(1);
  await page.evaluate(() => window.liveMock.ready());
}

test('given 연속 받아쓰기 when 말하는 중 then 말이 입력창에 바로 들어가고 쉬어도 끝나지 않으며 키보드를 띄우지 않는다', async ({ page }) => {
  // given
  await continuousSpeech(page);
  const state = await open(page, { width:390 });
  await listen(page);
  const input = page.locator('#codiWorkCommand');
  // when
  await page.evaluate(() => window.liveMock.partial('오늘 가람중'));
  // then: 확정 전에도 입력창에 보인다
  await expect(input).toHaveValue('오늘 가람중');
  await expect(page.locator('#codiWorkSend')).toBeEnabled();
  // when: 쉼(구간 확정) 뒤 이어 말한다
  await page.evaluate(() => { window.liveMock.segment('오늘 가람중 2학년'); window.liveMock.partial('직보 수업'); });
  await page.waitForTimeout(3000);
  // then
  await expect(input).toHaveValue('오늘 가람중 2학년 직보 수업');
  await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'true');
  expect(await page.evaluate(() => window.liveMock.starts.length)).toBe(1);
  expect(await page.evaluate(() => window.liveMock.starts[0].quiet)).toBe(true);
  expect(await page.evaluate(() => document.activeElement?.id)).not.toBe('codiWorkCommand');
  await expect(page.locator('#codiWorkVoiceStatus')).toBeEmpty();
  expect(state.calls).toHaveLength(0);
});

test('given 연속 받아쓰기 중 when 화살표를 한 번 누르면 then 받아쓰기를 멈추고 보이는 전체 문장을 한 번만 보낸다', async ({ page }) => {
  // given
  await continuousSpeech(page);
  const state = await open(page, { width:390 });
  await listen(page);
  await page.evaluate(() => { window.liveMock.segment('내일 보강 안내문'); window.liveMock.partial('써 줘'); });
  await expect(page.locator('#codiWorkCommand')).toHaveValue('내일 보강 안내문 써 줘');
  // when
  await page.locator('#codiWorkSend').click();
  // then
  await expect.poll(() => state.calls.length).toBe(1);
  expect(state.calls[0].message).toBe('내일 보강 안내문 써 줘');
  expect(state.calls[0].voiceInput).toBe(true);
  await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'false');
  expect(await page.evaluate(() => window.liveMock.finishes)).toBe(1);
  // 늦게 온 결과는 다시 보내거나 입력창에 넣지 않는다
  await page.evaluate(() => { window.liveMock.segment('늦은 결과'); window.liveMock.end(); });
  await page.waitForTimeout(1500);
  expect(state.calls).toHaveLength(1);
  await expect(page.locator('#codiWorkCommand')).not.toHaveValue(/늦은 결과/);
});

test('given 대화가 있는 화면 when 받아쓰기를 시작하고 마이크로 멈추면 then 대화 목록 위치와 입력창 위치가 튀지 않는다', async ({ page }) => {
  // given
  await continuousSpeech(page);
  await open(page, { width:390, height:780 });
  const position = () => page.evaluate(() => {
    const log = document.getElementById('codiWorkLog'), form = document.getElementById('codiWorkForm');
    return { logTop: Math.round(log.getBoundingClientRect().top), logHeight: Math.round(log.getBoundingClientRect().height),
      scroll: log.scrollTop, formTop: Math.round(form.getBoundingClientRect().top), formBottom: Math.round(form.getBoundingClientRect().bottom) };
  });
  const before = await position();
  // when
  await listen(page);
  await page.evaluate(() => window.liveMock.partial('민수 결석'));
  const during = await position();
  await page.evaluate(() => window.liveMock.segment('민수 결석했어'));
  await page.locator('#codiWorkMic').click();
  await page.evaluate(() => window.liveMock.end());
  await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'false');
  await page.waitForTimeout(3500);
  const after = await position();
  // then
  await expect(page.locator('#codiWorkCommand')).toHaveValue('민수 결석했어');
  expect(during).toEqual(before);
  expect(after).toEqual(before);
  await expect(page.locator('#codiWorkVoiceStatus')).toBeEmpty();
});
