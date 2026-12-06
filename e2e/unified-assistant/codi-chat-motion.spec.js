const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

async function expectPose(page, pose, animated = true) {
  const filename = pose + (animated ? '-loop.webp' : '.webp');
  for (const selector of ['#codiPortrait', '#codiCharacter img']) {
    const image = page.locator(selector);
    await expect.poll(() => image.evaluate(img =>
      img.complete && img.naturalWidth > 0 ? new URL(img.currentSrc).pathname : ''
    )).toBe('/img/agents/codi/' + filename);
  }
}

for (const width of [360, 390]) {
  test(`given ${width}px 코디 대화 when 입력하고 답변을 기다리면 then 두 캐릭터가 함께 움직인다`, async ({ page }, testInfo) => {
    // given
    const state = await open(page, { width, hold: true, academyName: '코디 화면 검증용 가상 학원 초등 중등 고등 통합교육센터' });
    await expect(page.getByRole('heading', { name: 'F2R 코디' }).getByRole('img')).toHaveAttribute('src', '/img/F2R_logo_pure.svg');
    await expectPose(page, 'idle');
    await testInfo.attach(`codi-${width}-idle`, { body: await page.screenshot(), contentType: 'image/png' });

    // when
    await page.locator('#codiWorkCommand').fill('휴원 안내문 초안 만들어 줘');
    await expectPose(page, 'input');
    await page.locator('#codiWorkSend').click();
    try {
      await expectPose(page, 'work');
      await testInfo.attach(`codi-${width}-waiting`, { body: await page.screenshot(), contentType: 'image/png' });
    } finally {
      state.release();
    }
    // then
    await expectPose(page, 'result');
  });
}

test('given 동작 줄이기 when 읽기·오류와 시스템 설정이 바뀌면 then 두 이미지가 현재 상태를 유지한다', async ({ page }) => {
  // given
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await open(page, { denied: true });
  await expectPose(page, 'idle', false);
  // when
  await page.evaluate(() => window.dispatchEvent(new CustomEvent('codi-voice-pose', { detail: 'read' })));
  await expectPose(page, 'read', false);
  await page.emulateMedia({ reducedMotion: 'no-preference' });
  await expectPose(page, 'read');
  await say(page, '휴원 안내문 초안 만들어 줘');
  // then
  await expectPose(page, 'error');
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await expectPose(page, 'error', false);
});
