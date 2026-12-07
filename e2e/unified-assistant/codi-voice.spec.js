const { test } = require('@playwright/test');
const { open, choose, expect } = require('./codi-agent-fixture.cjs');
async function speech(page, options = {}) {
  await page.addInitScript(options => {
    let resolve, reject, listener;
    window.voiceMock = { starts: 0, stops: 0,
      result: text => resolve({ matches: [text] }), error: () => reject(new Error('PRIVATE_TRANSCRIPT_DO_NOT_LOG')),
      ended: () => listener({ status: 'stopped' }) };
    window.Capacitor = { getPlatform: () => 'android', Plugins: { SpeechRecognition: {
      available: async () => ({ available: !options.unsupported }),
      checkPermissions: async () => ({ speechRecognition: options.denied ? 'denied' : 'granted' }),
      requestPermissions: async () => ({ speechRecognition: 'denied' }),
      addListener: async (_, callback) => { listener = callback; return { remove: async () => {} }; },
      start: async () => { window.voiceMock.starts++; return new Promise((done, fail) => { resolve = done; reject = fail; }); },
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
  await expect(page.locator('#codiWorkVoiceStatus')).toContainText('자동으로 전송하지 않습니다');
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
  expect(await page.evaluate(() => window.voiceMock.stops)).toBe(1);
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

test('given 폴드6 좁은 화면 when 음성 입력 안내 표시 then 고지와 겹치지 않고 가로가 잘리지 않음', async ({ page }) => {
  // given / when
  await speech(page);
  await open(page, { width:320, height:640 });
  await dictate(page, '민수 채점');
  // then
  const voice = await page.locator('#codiWorkVoiceStatus').boundingBox();
  const footer = await page.locator('#codiWorkComposer').boundingBox();
  expect(voice.x + voice.width).toBeLessThanOrEqual(320);
  expect(footer.y + footer.height).toBeLessThanOrEqual(640);
});

for (const width of [360, 390]) {
  for (const scale of [130, 150]) {
    test(`given ${width}px 글자 ${scale}% when 여러 문장 받아쓰기 then 메뉴 한 줄과 입력 스크롤 유지`, async ({ page }, testInfo) => {
      // given
      await speech(page);
      const state = await open(page, { width, academyName: '코디 검증용 가상 학원 초등 중등 교육센터' });
      await page.evaluate(scale => { document.documentElement.style.fontSize = scale + '%'; }, scale);
      await expect.poll(() => page.locator('body').evaluate(el => parseFloat(getComputedStyle(el).fontSize)))
        .toBeCloseTo(16 * scale / 100);
      const input = page.locator('#codiWorkCommand');
      const originalHeight = (await input.boundingBox()).height;
      const first = '내용은 맞는데';
      const second = '아직 기록하지 말고 수업 일정을 먼저 확인해 주세요. '.repeat(3).trim();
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
      const nav = page.locator('.codi-bar nav');
      const menu = await nav.evaluate(el => ({
        available: el.clientWidth, used: el.scrollWidth,
        centers: [...el.children].map(a => { const r = a.getBoundingClientRect(); return r.top + r.height / 2; })
      }));
      expect(menu.used).toBeLessThanOrEqual(menu.available);
      expect(Math.max(...menu.centers) - Math.min(...menu.centers)).toBeLessThan(1);
      expect((await nav.boundingBox()).y).toBeGreaterThan((await page.locator('#codiAcademyName').boundingBox()).y);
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

for (const width of [360, 390]) {
  test(`given ${width}px 계측 앱 when 기본과 A 전환 then 동일 화면에서 시간만 복사 가능`, async ({ page }) => {
    const fs = require('node:fs/promises'), path = require('node:path');
    const root = path.resolve(__dirname, '../..');
    const probe = path.join(root, 'mobile/codi/android/app/src/voiceProbe/assets/public');
    await page.setViewportSize({ width, height:780 });
    await page.route('http://localhost:8080/**', async route => {
      const name = new URL(route.request().url()).pathname;
      const files = { '/':'index.html','/voice-probe.js':'voice-probe.js' };
      const file = files[name] ? path.join(probe, files[name]) : path.join(root, 'src/main/resources/static/js/codi_voice_input.js');
      await route.fulfill({ body:await fs.readFile(file), contentType:name === '/' ? 'text/html' : 'text/javascript' });
    });
    await page.addInitScript(() => {
      let send, session, end;
      window.testModes = [];
      window.partial = () => send({ status:'partial', session, matches:['가상 인식'] });
      window.Capacitor = { getPlatform:() => 'android', Plugins:{ SpeechRecognition:{
        available:async () => ({ available:true,codiStreaming:true,segmentedSession:true }),
        checkPermissions:async () => ({ speechRecognition:'granted' }),
        addListener:async (_, cb) => { send = cb; return { remove() {} }; },
        start:options => { session = options.session; window.testModes.push(options.segmentedSession); return new Promise(done => { end = done; }); },
        stop:async () => end?.({ matches:[] })
      } } };
    });
    await page.goto('http://localhost:8080/');
    await page.getByLabel('반응 시간 측정').check();
    for (const enabled of [false, true]) {
      await page.locator('#voiceSegmented').setChecked(enabled);
      await page.locator('#codiWorkMic').click();
      await expect.poll(() => page.evaluate(() => window.testModes.at(-1))).toBe(enabled);
      await page.evaluate(() => window.partial());
      await expect(page.locator('#codiWorkVoiceStatus')).toContainText('가상 인식');
      await expect(page.locator('#voiceReport')).toContainText('첫 중간 결과');
      await expect(page.locator('#voiceReport')).not.toContainText('가상 인식');
      await expect(page.locator('#codiWorkCommand')).toHaveValue('');
      await page.locator('#codiWorkMic').click();
    }
    await page.locator('#voiceTrace').uncheck();
    await expect(page.locator('#voiceReport')).toBeEmpty();
    await page.reload();
    await expect(page.locator('#voiceSegmented')).toBeChecked();
    await expect(page.locator('#voiceTrace')).not.toBeChecked();
  });
}
