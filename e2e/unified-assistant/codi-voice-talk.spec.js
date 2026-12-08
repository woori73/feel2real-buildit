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
  await page.getByRole('button', { name:/코디 목소리 바꾸기/ }).click();
  await page.getByRole('button', { name: '메뉴 닫기' }).click();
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
