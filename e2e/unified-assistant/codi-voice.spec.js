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
test('given 자유대화 음성 when 전송 then 일반 요청만·업무 이력 미전송', async ({ page }) => {
  // given
  await speech(page); const state = await open(page); await page.locator('#codiWorkCommand').fill('업무 전용 메모');
  await page.locator('#codiGeneralTab').click();
  // when
  await dictate(page, '17 곱하기 19는?', false);
  // then
  expect(state.general).toHaveLength(0); expect(state.calls).toHaveLength(0);
  await expect(page.locator('#codiPrivacy')).toContainText('개인정보');
  await page.locator('#codiSend').click(); await expect.poll(() => state.general.length).toBe(1);
  expect(state.general[0]).toEqual({ mode: 'general', message: '17 곱하기 19는?', webSearch: false });
  await page.locator('#codiWorkTab').click(); await expect(page.locator('#codiWorkCommand')).toHaveValue('업무 전용 메모');
});
for (const option of ['denied', 'unsupported', 'oldApk']) {
  test(`given ${option} when 마이크 then 키보드 폴백·입력 보존·전송 0`, async ({ page }) => {
    // given
    if (option !== 'oldApk') await speech(page, { [option]: true });
    const state = await open(page); await page.locator('#codiWorkCommand').fill('기존 입력');
    // when
    await page.locator('#codiWorkMic').click();
    // then
    await expect(page.locator('#codiWorkVoiceStatus')).toContainText('키보드의 마이크');
    await expect(page.locator('#codiWorkCommand')).toHaveValue('기존 입력'); expect(state.calls).toHaveLength(0);
    await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'false');
  });
}
test('given 업무 음성 인식 중 when 탭 전환 then 늦은 결과 양쪽 입력 미반영', async ({ page }) => {
  // given
  await speech(page); const state = await open(page); await page.locator('#codiWorkMic').click();
  await expect.poll(() => page.evaluate(() => window.voiceMock.starts)).toBe(1);
  // when
  await page.locator('#codiGeneralTab').click(); await page.evaluate(() => window.voiceMock.result('업무 자료'));
  // then
  await expect(page.locator('#codiCommand')).toHaveValue(''); await expect(page.locator('#codiWorkCommand')).toHaveValue('');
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
  await expect(page.locator('#codiMic')).toBeDisabled(); await expect(page.locator('#codiWorkVoiceStatus')).toBeEmpty();
});
test('given 인식 오류 when 실패 then 전사 로그 0·44px·작은 화면 재시도·취소', async ({ page }) => {
  // given
  const messages = []; page.on('console', message => messages.push(message.text()));
  await speech(page); await open(page); await page.locator('#codiWorkMic').click();
  await expect.poll(() => page.evaluate(() => window.voiceMock.starts)).toBe(1);
  // when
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
  await page.locator('#codiWorkMic').click(); await expect.poll(() => page.evaluate(() => window.voiceMock.starts)).toBe(2);
  await page.locator('#codiWorkMic').click(); await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'false');
});

test('given 폴드6 좁은 화면 when 음성 입력 안내 표시 then 고지와 겹치지 않고 가로가 잘리지 않음', async ({ page }) => {
  // given / when
  await speech(page);
  await open(page, { width:320, height:640 });
  await dictate(page, '민수 채점');
  // then
  const privacy = await page.locator('#codiWorkPrivacy').boundingBox();
  const voice = await page.locator('#codiWorkVoiceStatus').boundingBox();
  const footer = await page.locator('#codiWorkComposer').boundingBox();
  expect(voice.y).toBeGreaterThanOrEqual(privacy.y + privacy.height);
  expect(voice.x + voice.width).toBeLessThanOrEqual(320);
  expect(footer.y + footer.height).toBeLessThanOrEqual(640);
});
