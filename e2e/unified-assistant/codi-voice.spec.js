const { test } = require('@playwright/test');
const { open, choose, expect } = require('./codi-agent-fixture.cjs');
const { fakeMicrophone, fakeDictation } = require('./codi-voice-media.cjs');

// 마이크 받아쓰기(ChatGPT 앱 방식): 누르면 통째로 녹음 → 다시 누르면 녹음 전체를 한 번 받아써 입력창에 한 번 넣는다.
async function dictate(page, parts) {
  await page.locator('#codiWorkMic').click();
  await expect.poll(() => page.evaluate(() => window.mediaProbe.opened)).toBeGreaterThan(0);
  await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'true');
  for (const part of [].concat(parts)) await page.evaluate(text => window.mediaProbe.say(text), part);
  await page.locator('#codiWorkMic').click();
  await expect(page.locator('#codiWorkCommand')).toHaveValue([].concat(parts).join(''));
  await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'false');
}

test('given 원장 음성 when 결석 입력 then 자동전송 0·선택 승인 후 기록·undo', async ({ page }) => {
  // given
  await fakeMicrophone(page); const state = await open(page); await fakeDictation(page);
  const errors = []; page.on('pageerror', e => errors.push(e.message));
  // when
  await dictate(page, '민수 결석했어');
  // then
  expect(state.calls).toHaveLength(0); expect(state.general).toHaveLength(0); expect(state.rows()).toBe(0);
  await expect(page.locator('#codiWorkVoiceStatus')).toBeEmpty();
  await page.locator('#codiWorkSend').click(); await choose(page); expect(state.rows()).toBe(0);
  await page.getByRole('button', { name: '승인하고 기록', exact: true }).click();
  await expect(page.getByRole('button', { name: '10분 내 출결 취소' })).toBeVisible(); expect(state.rows()).toBe(1);
  await page.getByRole('button', { name: '10분 내 출결 취소' }).click();
  await expect(page.locator('#codiWorkLog')).toContainText('취소됨'); expect(state.cancelled()).toBe(true); expect(errors).toEqual([]);
});

test('given 40단어가 넘는 긴 말을 쉬어 가며 when 마이크로 멈추면 then 녹음 전체를 한 번 받아써 빠짐·겹침 없이 한 번 보인다', async ({ page }) => {
  // given
  await fakeMicrophone(page); const state = await open(page); const posts = await fakeDictation(page);
  const parts = ['내일 오후 세 시에 김 선생님 반 수업을 네 시로 옮기고 ', '학부모님들께 안내 문자 보낼 준비해 줘 ',
    '그리고 지난주에 결석한 학생들 보강 일정도 같이 정리해서 ', '이번 주 금요일까지 원장실 책상 위에 올려 두고 ', '끝나면 나한테 한 줄로 알려 줘'];
  // when
  await dictate(page, parts);
  // then
  expect(posts).toHaveLength(1);
  expect(posts[0].text).toBe(parts.join(''));
  expect(posts[0].type).toBe('audio/webm');
  expect(await page.evaluate(() => window.mediaProbe.stopped)).toBe(1);
  expect(state.calls).toHaveLength(0);
});

test('given 받아쓰는 중 when ↑ 를 한 번 누르면 then 녹음을 끝내 받아쓴 전체 문장을 한 번만 보낸다', async ({ page }) => {
  // given
  await fakeMicrophone(page); const state = await open(page); await fakeDictation(page);
  await page.locator('#codiWorkMic').click();
  await expect.poll(() => page.evaluate(() => window.mediaProbe.opened)).toBe(1);
  await page.evaluate(() => { window.mediaProbe.say('민수 결석했어 '); window.mediaProbe.say('내일 보강도 잡아 줘'); });
  // when
  await page.locator('#codiWorkSend').click();
  // then
  await expect.poll(() => state.calls.length).toBe(1);
  expect(state.calls[0].message).toBe('민수 결석했어 내일 보강도 잡아 줘');
  await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'false');
});

for (const [option, instruction] of Object.entries({ denied: '마이크 권한을 허용해 주세요(설정 → 앱 → 코디 → 권한).',
  unsupported: '이 화면에서는 마이크 녹음을 쓸 수 없습니다. 코디 앱을 최신 버전으로 업데이트해 주세요.' })) {
  test(`given ${option} when 마이크 then 원인별 안내·입력 보존·전송 0`, async ({ page }) => {
    // given
    await fakeMicrophone(page, { [option]: true });
    const state = await open(page); await page.locator('#codiWorkCommand').fill('기존 입력');
    // when
    await page.locator('#codiWorkMic').click();
    // then
    await expect(page.locator('#codiWorkVoiceStatus')).toHaveText(instruction);
    await expect(page.locator('#codiWorkCommand')).toHaveValue('기존 입력'); expect(state.calls).toHaveLength(0);
    await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'false');
  });
}

test('given 받아쓰는 중 when 화면 이탈·세션 해제 then 녹음을 버리고 마이크를 반납한다', async ({ page }) => {
  // given
  await fakeMicrophone(page); const state = await open(page); const posts = await fakeDictation(page);
  await page.locator('#codiWorkMic').click();
  await expect.poll(() => page.evaluate(() => window.mediaProbe.opened)).toBe(1);
  await page.evaluate(() => window.mediaProbe.say('업무 자료'));
  // when
  await page.evaluate(() => window.dispatchEvent(new Event('pagehide')));
  // then
  await expect(page.locator('#codiWorkMic')).toHaveAttribute('aria-pressed', 'false');
  expect(await page.evaluate(() => window.mediaProbe.stopped)).toBe(1);
  await page.evaluate(() => window.dispatchEvent(new CustomEvent('codi-session', { detail: null })));
  await expect(page.locator('#codiWorkCommand')).toHaveValue(''); await expect(page.locator('#codiWorkMic')).toBeDisabled();
  expect(posts).toHaveLength(0); expect(state.calls).toHaveLength(0);
});

test('given 폴드6 좁은 화면 when 받아쓴 뒤 then 입력창·마이크가 가로로 잘리지 않고 화면 안에 있다', async ({ page }) => {
  // given / when
  await fakeMicrophone(page);
  await open(page, { width:320, height:640 }); await fakeDictation(page);
  await dictate(page, '민수 채점');
  // then
  const input = await page.locator('#codiWorkCommand').boundingBox();
  const mic = await page.locator('#codiWorkMic').boundingBox();
  const footer = await page.locator('#codiWorkComposer').boundingBox();
  expect(input.x + input.width).toBeLessThanOrEqual(320);
  expect(mic.x + mic.width).toBeLessThanOrEqual(320);
  expect(footer.y + footer.height).toBeLessThanOrEqual(640);
});

test('given 받아쓴 휴대폰 번호 when 전송 then 카톡 안내만 표시하고 요청과 대화 기록 생략', async ({ page }) => {
  // given
  await fakeMicrophone(page);
  const state = await open(page); await fakeDictation(page);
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

test('given 브라우저 녹음 권한이 없는 0.4.25 이하 앱 when 마이크로 길게 말하고 멈추면 then 네이티브 녹음 전체(WAV)를 한 번 받아쓴다', async ({ page }) => {
  // given
  await fakeMicrophone(page, { denied: true });
  await page.addInitScript(() => {
    const probe = window.nativeProbe = { starts: 0, heard: '' };
    window.Capacitor = { getPlatform: () => 'android', Plugins: { SpeechRecognition: {
      available: async () => ({ available: true, recording: true }),
      checkPermissions: async () => ({ speechRecognition: 'granted' }),
      requestPermissions: async () => ({ speechRecognition: 'granted' }),
      start: () => { probe.starts++; return new Promise(() => {}); },
      stop: async () => {},
      takeRecording: async () => {
        const audio = probe.heard; probe.heard = '';
        return audio ? { audio: btoa(String.fromCharCode(...new TextEncoder().encode(audio))), mime: 'audio/wav' } : {};
      }
    } } };
  });
  const state = await open(page); const posts = await fakeDictation(page);
  const said = '내일 오후 세 시에 김 선생님 반 수업을 네 시로 옮기고 학부모님들께 안내 문자 보낼 준비해 줘';
  // when
  await page.locator('#codiWorkMic').click();
  await expect.poll(() => page.evaluate(() => window.nativeProbe.starts)).toBe(1);
  await page.evaluate(text => { window.nativeProbe.heard = text; }, said);
  await page.locator('#codiWorkMic').click();
  // then
  await expect(page.locator('#codiWorkCommand')).toHaveValue(said);
  expect(posts).toHaveLength(1); expect(posts[0].type).toBe('audio/wav');
  expect(state.calls).toHaveLength(0);
});
