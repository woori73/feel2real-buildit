// 코디 얼굴(원장 2026-12-12): 위쪽 가운데 큰 원형 영상 + 「코디」 이름표. 390px 휴대폰, 가명 자료만.
// CODI_CHARACTER_SHOTS=1 이면 docs/codi/character-face/ 에 화면을 찍는다.
const path = require('node:path');
const fs = require('node:fs');
const { test, expect } = require('@playwright/test');
const { open, say, choose } = require('./codi-agent-fixture.cjs');

test.use({ isMobile: true, hasTouch: true });
const W = 390, H = 844;
const dir = process.env.CODI_CHARACTER_SHOTS ? path.resolve(__dirname, '../../docs/codi/character-face') : '';
async function shot(page, name) {
  if (!dir) return;
  fs.mkdirSync(dir, { recursive: true });
  await page.waitForTimeout(400); // 크기 바뀜(0.28초)이 끝난 뒤
  await page.screenshot({ path: path.join(dir, name + '.png') });
}
const face = page => page.locator('#codiFace');
const ring = page => page.locator('#codiFace .codi-face-ring');
const video = page => page.locator('#codiFaceVideo');
async function expectButtonsTappable(page) {
  for (const name of ['메뉴 열기', '초대']) {
    const button = page.locator('.codi-bar').getByRole('button', { name, exact: true });
    const box = await button.boundingBox();
    const hit = await page.evaluate(([x, y]) => document.elementFromPoint(x, y)?.closest('button')?.getAttribute('aria-label') || document.elementFromPoint(x, y)?.closest('button')?.textContent.trim(),
      [box.x + box.width / 2, box.y + box.height / 2]);
    expect(hit).toBe(name);
  }
}

// 얼굴 고리(커진 모습 포함)가 메뉴·초대 단추와 가로로 겹치지 않는다.
async function expectButtonsNotCovered(page) {
  const face = await ring(page).boundingBox();
  for (const name of ['메뉴 열기', '초대']) {
    const b = await page.locator('.codi-bar').getByRole('button', { name, exact: true }).boundingBox();
    const apart = face.x + face.width <= b.x || b.x + b.width <= face.x;
    expect(apart, name + ' 단추와 얼굴이 겹침').toBe(true);
  }
}

test('given 빈 대화 when 열면 then 위쪽 가운데 큰 얼굴(무대)과 이름표가 보이고 위 줄 단추는 눌린다', async ({ page }) => {
  // given / when
  await open(page, { width: W, height: H });
  // then
  await expect(face(page)).toHaveAttribute('data-size', 'stage');
  await expect(page.locator('#codiFace .codi-face-name')).toHaveText('코디');
  const box = await ring(page).boundingBox();
  expect(box.width).toBeGreaterThanOrEqual(190);
  expect(Math.abs(box.x + box.width / 2 - W / 2)).toBeLessThan(2);
  // 영상은 화면이 뜬 뒤 하나만 받아 소리 없이 반복한다
  await expect.poll(() => video(page).evaluate(v => v.currentSrc)).toMatch(/\/video\/codi\/character\/hello-480\.(webm|mp4)$/);
  await expect.poll(() => video(page).evaluate(v => !v.paused && v.muted && v.loop)).toBe(true);
  expect(await page.locator('video').count()).toBe(1);
  await expectButtonsTappable(page);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(W);
  await shot(page, '01-empty-390');
});

test('given 첫 말을 보냄 when 대화가 생기면 then 얼굴이 머리 크기로 줄고, 대화를 내리면 위 줄 가운데 작은 얼굴(80~96px)이 된다', async ({ page }) => {
  // given
  await open(page, { width: W, height: H });
  // when
  await say(page, '가명 학생 3시에 왔어');
  await expect(page.getByRole('button', { name: '김○수 · 3학년 · B반', exact: true })).toBeVisible();
  // then
  await expect(face(page)).toHaveAttribute('data-size', 'head');
  const head = await ring(page).boundingBox();
  expect(head.width).toBeGreaterThanOrEqual(160);
  await expectButtonsTappable(page);
  await shot(page, '02-after-message-390');
  // when: 대화가 길어져 내려가면
  for (let i = 0; i < 4; i++) await say(page, '가명 질문 ' + i + ' ' + '길게 '.repeat(24));
  await page.locator('#codiWorkLog').evaluate(log => { log.scrollTop = log.scrollHeight; });
  // then
  await expect(face(page)).toHaveAttribute('data-size', 'compact');
  // 원장 2026-12-12: 48px은 너무 작았다 → 88px, 위 줄 단추와 겹치지 않는다
  await expect.poll(async () => Math.round((await ring(page).boundingBox()).width)).toBe(88);
  await expectButtonsNotCovered(page);
  await expectButtonsTappable(page);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(W);
  await shot(page, '03-scrolled-390');
  // when: 맨 위로 올리면 다시 커진다
  await page.locator('#codiWorkLog').evaluate(log => { log.scrollTop = 0; });
  await expect(face(page)).toHaveAttribute('data-size', 'head');
});

test('given 승인 카드 when 답이 오면 then 얼굴은 완료 모습을 지키고, 승인 뒤 대기로 돌아간다', async ({ page }) => {
  // given
  await open(page, { width: W, height: H });
  // when
  await say(page, '가명 학생 3시에 왔어');
  await choose(page);
  await expect(page.locator('[data-action=APPROVE]')).toBeVisible();
  // then
  await expect(face(page)).toHaveAttribute('data-state', 'result');
  await expect(face(page)).toHaveAttribute('data-file', 'result');
  await page.waitForTimeout(5500); // 완료 한 바퀴(5초)가 지나도 승인 카드가 있으면 그대로
  await expect(face(page)).toHaveAttribute('data-state', 'result');
  // when: 승인하면
  await page.locator('[data-action=APPROVE]').click();
  await expect(page.getByText('출결을 기록했습니다.')).toBeVisible();
  // then
  await expect(face(page)).toHaveAttribute('data-state', 'idle', { timeout: 8000 });
});

test('given 다른 스크립트 when CodiCharacter.set 과 codi-character 이벤트를 쓰면 then 아는 모습만 바뀐다', async ({ page }) => {
  // given
  await open(page, { width: W, height: H });
  // when / then
  expect(await page.evaluate(() => window.CodiCharacter.set('phone'))).toBe(true);
  await expect(face(page)).toHaveAttribute('data-state', 'phone');
  await expect(face(page)).toHaveAttribute('data-file', 'phone');
  await expect.poll(() => video(page).evaluate(v => v.currentSrc)).toMatch(/phone-480\.(webm|mp4)$/);
  expect(await page.evaluate(() => window.CodiCharacter.set('dance'))).toBe(false);
  await expect(face(page)).toHaveAttribute('data-state', 'phone');
  await page.evaluate(() => window.dispatchEvent(new CustomEvent('codi-character', { detail: 'working' })));
  await expect(face(page)).toHaveAttribute('data-state', 'work');
  expect(await page.evaluate(() => window.CodiCharacter.states.length)).toBe(10);
});

test('given 동작 줄이기 when 열면 then 영상을 받지 않고 그림만 보인다', async ({ page }) => {
  // given
  await page.emulateMedia({ reducedMotion: 'reduce' });
  // when
  await open(page, { width: W, height: H });
  await page.waitForTimeout(1200);
  // then
  expect(await video(page).getAttribute('src')).toBeNull();
  await expect(video(page)).toHaveAttribute('poster', '/video/codi/character/hello-480.webp');
  await expect(face(page)).toBeVisible();
});

test('given 영상이 돌던 화면 when 화면이 가려지면 then 영상을 멈춘다', async ({ page }) => {
  // given
  await open(page, { width: W, height: H });
  await expect.poll(() => video(page).evaluate(v => !v.paused)).toBe(true);
  // when
  await page.evaluate(() => {
    Object.defineProperty(document, 'hidden', { configurable: true, get: () => true });
    document.dispatchEvent(new Event('visibilitychange'));
  });
  // then
  await expect.poll(() => video(page).evaluate(v => v.paused)).toBe(true);
});

test('given 처음 열기 when 인사 한 바퀴가 지나면 then 대기 모습이 되고, 영상은 지금 모습 하나만 받는다', async ({ page }) => {
  // given
  await open(page, { width: W, height: H });
  await expect(face(page)).toHaveAttribute('data-state', 'hello');
  // when / then
  await expect(face(page)).toHaveAttribute('data-state', 'idle', { timeout: 8000 });
  await expect.poll(() => video(page).evaluate(v => v.currentSrc)).toMatch(/idle-480\.(webm|mp4)$/);
  const videos = await page.evaluate(() => performance.getEntriesByType('resource').map(e => e.name).filter(n => /\/video\/codi\/character\/.*\.(webm|mp4)$/.test(n)).map(n => n.split('/').pop().split('-')[0]));
  expect([...new Set(videos)].sort()).toEqual(['hello', 'idle']);
});

test('given 답을 기다리는 중 when 답 글자가 들어오기 시작하면 then 답을 쓰는 중, 「다시 확인」을 누르면 다시 시도 모습', async ({ page }) => {
  // given
  const state = await open(page, { width: W, height: H, hold: true });
  await say(page, '가명 질문입니다');
  await expect(face(page)).toHaveAttribute('data-state', /read|work/);
  // when: 스트리밍 미리보기처럼 끝나지 않은 답이 붙으면
  await page.evaluate(() => { const turn = [...document.querySelectorAll('#codiWorkLog .codi-turn')].pop(); const a = document.createElement('article'); a.className = 'codi-answer'; a.textContent = '정리하고 있어요'; turn.append(a); });
  // then
  await expect(face(page)).toHaveAttribute('data-state', 'write');
  state.release();
  // when: 다시 시도 단추
  await page.evaluate(() => { const b = document.createElement('button'); b.type = 'button'; b.textContent = '같은 요청 다시 확인'; b.id = 'zzRetry'; document.getElementById('codiWorkStatus').append(b); });
  await page.locator('#zzRetry').click();
  // then
  await expect(face(page)).toHaveAttribute('data-state', 'repair');
});

test('given 작은 얼굴 when 답을 쓰거나 소리로 읽는 동안 then 140px 쯤으로 커졌다가 끝나면 작은 얼굴로 돌아온다', async ({ page }) => {
  // given: 대화를 내려 작은 얼굴
  await open(page, { width: W, height: H });
  for (let i = 0; i < 4; i++) await say(page, '가명 질문 ' + i + ' ' + '길게 '.repeat(24));
  await page.locator('#codiWorkLog').evaluate(log => { log.scrollTop = log.scrollHeight; });
  await expect(face(page)).toHaveAttribute('data-size', 'compact');
  await expect(face(page)).not.toHaveAttribute('data-speaking', 'on');
  // when: 생각하던 중 스트리밍 미리보기처럼 끝나지 않은 답이 붙으면(답을 쓰는 중)
  await page.evaluate(() => window.CodiCharacter.set('read'));
  await page.evaluate(() => { const turn = [...document.querySelectorAll('#codiWorkLog .codi-turn')].pop(); const a = document.createElement('article'); a.className = 'codi-answer'; a.id = 'zzStream'; a.textContent = '정리하고 있어요'; turn.append(a); });
  // then
  await expect(face(page)).toHaveAttribute('data-state', 'write');
  await expect(face(page)).toHaveAttribute('data-speaking', 'on');
  await expect.poll(async () => Math.round((await ring(page).boundingBox()).width)).toBeGreaterThanOrEqual(136);
  await expect(face(page)).toHaveAttribute('data-size', 'compact'); // 대화 줄은 밀지 않는다
  await expectButtonsNotCovered(page);
  await expectButtonsTappable(page);
  await shot(page, '04-speaking-390');
  // when: 답이 끝나면
  await page.evaluate(() => { document.getElementById('zzStream').dataset.complete = ''; window.dispatchEvent(new CustomEvent('codi-work-pose', { detail: 'result' })); });
  // then
  await expect(face(page)).not.toHaveAttribute('data-speaking', 'on');
  await expect.poll(async () => Math.round((await ring(page).boundingBox()).width)).toBe(88);
  // when: 답 읽기(소리)
  await page.evaluate(() => window.dispatchEvent(new CustomEvent('codi-speaking', { detail: true })));
  // then
  await expect(face(page)).toHaveAttribute('data-speaking', 'on');
  await page.evaluate(() => window.dispatchEvent(new CustomEvent('codi-speaking', { detail: false })));
  await expect(face(page)).not.toHaveAttribute('data-speaking', 'on');
});

test('given 동작 줄이기 when 답을 쓰는 동안 then 작은 얼굴을 키우지 않는다', async ({ page }) => {
  // given
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await open(page, { width: W, height: H });
  for (let i = 0; i < 4; i++) await say(page, '가명 질문 ' + i + ' ' + '길게 '.repeat(24));
  await page.locator('#codiWorkLog').evaluate(log => { log.scrollTop = log.scrollHeight; });
  await expect(face(page)).toHaveAttribute('data-size', 'compact');
  // when
  await page.evaluate(() => window.dispatchEvent(new CustomEvent('codi-speaking', { detail: true })));
  // then
  await expect(face(page)).toHaveAttribute('data-speaking', 'on');
  expect(Math.round((await ring(page).boundingBox()).width)).toBe(88);
});

test('given 대화를 내린 작은 얼굴 when 전화(음성 대화)를 하면 then 통화 내내 크게, 끝나면 작은 얼굴로 돌아온다', async ({ page }) => {
  // given
  await open(page, { width: W, height: H });
  for (let i = 0; i < 4; i++) await say(page, '가명 질문 ' + i + ' ' + '길게 '.repeat(24));
  await page.locator('#codiWorkLog').evaluate(log => { log.scrollTop = log.scrollHeight; });
  await expect(face(page)).toHaveAttribute('data-size', 'compact');
  // when: 통화 루프가 듣기·생각·말하기를 알리면(codi_voice_talk.js 와 같은 이벤트)
  for (const value of ['listening', 'thinking', 'speaking']) {
    await page.evaluate(v => window.dispatchEvent(new CustomEvent('codi-voice-call', { detail: v })), value);
    // then
    await expect(face(page)).toHaveAttribute('data-size', 'call');
    await expect.poll(async () => Math.round((await ring(page).boundingBox()).width)).toBeGreaterThanOrEqual(176);
  }
  await expectButtonsNotCovered(page);
  await expectButtonsTappable(page);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(W);
  await shot(page, '05-call-390');
  // when: 통화가 끝나면
  await page.evaluate(() => window.dispatchEvent(new CustomEvent('codi-voice-call', { detail: 'idle' })));
  // then
  await expect(face(page)).toHaveAttribute('data-size', 'compact');
});

// 각 모습을 390px 위쪽 화면으로 찍는다(CODI_CHARACTER_SHOTS=1 일 때만 저장).
test('given 10가지 모습 when 하나씩 바꾸면 then 각 영상이 재생되고 같은 자리·크기로 보인다', async ({ page }) => {
  // given
  await open(page, { width: W, height: H });
  await expect.poll(() => video(page).evaluate(v => !v.paused)).toBe(true);
  const first = await ring(page).boundingBox();
  for (const name of ['hello', 'idle', 'input', 'read', 'write', 'work', 'phone', 'repair', 'error', 'result']) {
    // when
    await page.evaluate(n => { window.CodiCharacter.set(n); }, name);
    // then
    await expect(face(page)).toHaveAttribute('data-file', name);
    await expect.poll(() => video(page).evaluate(v => v.currentSrc.split('/').pop().split('-')[0] + ':' + (v.readyState >= 2 && !v.paused))).toBe(name + ':true');
    expect(await ring(page).boundingBox()).toEqual(first);
    if (dir) {
      fs.mkdirSync(path.join(dir, 'states'), { recursive: true });
      await page.waitForTimeout(1200);
      await page.screenshot({ path: path.join(dir, 'states', name + '-390.png'), clip: { x: 0, y: 0, width: W, height: 280 } });
    }
  }
});
