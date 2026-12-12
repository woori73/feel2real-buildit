const { test } = require('@playwright/test');
const { open, say, expect } = require('./codi-agent-fixture.cjs');

// 실사용(2026-12-12, 코디 앱 0.4.15): 휴대폰 카드가 뜬 뒤 다른 앱에 갔다 돌아오면 대화를 서버 기준으로 다시 그리는데,
// 카드가 저장되지 않아 버튼 없는 글로 바뀌었다(일정 카드, 카톡 공유 카드 둘 다). 카드와 버튼, 「열었음」 상태가 남아야 한다.
async function hideAndReturn(page) {
  await page.evaluate(() => {
    Object.defineProperty(document, 'hidden', { configurable:true, value:true });
    document.dispatchEvent(new Event('visibilitychange'));
  });
  await page.evaluate(() => {
    delete document.hidden;
    document.dispatchEvent(new Event('visibilitychange'));
  });
  await page.waitForFunction(() => !document.getElementById('codiChat').classList.contains('checking'));
}

const calendar = { id:'8d0f0e0a-3c1b-4b8e-9d55-1f2a3b4c5d6e', type:'PHONE_ACTION', status:'phone_intent',
  summary:'일정 「상담」 2026-12-13 15:00 (60분)\n[휴대폰에서 직접 실행]을 누르면 코디 앱이 기본 앱을 엽니다. 캘린더에서 저장을 누르면 들어갑니다.',
  phone:{ app:'CALENDAR', action:'ADD', target:'상담', message:'', record:'false', when:'2026-12-13T15:00', minutes:'60' } };
const kakao = { id:'5a6b7c8d-1e2f-4a3b-8c4d-9e0f1a2b3c4d', type:'PHONE_ACTION', status:'phone_share_only',
  summary:'카카오톡 · 방: 우리 좋아\n보낼 문장:\n테스트\n[공유로 보내기]를 고르고 승인하시면 보냅니다. 아직 보내지 않았습니다.',
  phone:{ app:'KAKAOTALK', action:'SEND', target:'우리 좋아', message:'테스트', record:'false' } };

test('given 일정 카드를 열어 둠 when 다른 앱에 갔다 돌아오면 then 카드와 [휴대폰에서 직접 실행] 버튼, 열었음 상태가 남는다', async ({ page }, info) => {
  // given: 코디 앱(기본 앱 열기 가능)
  await page.addInitScript(() => {
    window.intentCalls = [];
    window.codiIntentsReady = true;
    window.codiIntentAction = async phone => { window.intentCalls.push(phone); return true; };
  });
  await open(page, { agentEngine:true, toolsConnected:true, width:390, height:844, phoneCard:calendar });
  await say(page, "내일 오후 3시에 '상담' 일정 만들어 줘");
  const card = page.locator('[data-card="' + calendar.id + '"]');
  const run = card.getByRole('button', { name:'휴대폰에서 직접 실행', exact:true });
  await expect(run).toBeVisible();
  await expect(card).toContainText('아직 열지 않음');
  await run.click();
  await expect(card).toContainText('열었음');
  expect(await page.evaluate(() => window.intentCalls.length)).toBe(1);
  // when
  await hideAndReturn(page);
  // then: 같은 카드가 카드로 다시 그려지고 버튼과 열었음 상태가 남는다(글로 바뀌지 않는다)
  const again = page.locator('[data-card="' + calendar.id + '"]');
  await expect(again).toHaveCount(1);
  await expect(again.getByRole('button', { name:'휴대폰에서 직접 실행', exact:true })).toBeEnabled();
  await expect(again).toContainText('열었음');
  await expect(again).toContainText('일정 「상담」 2026-12-13 15:00');
  await expect(page.locator('#codiWorkLog .codi-share-row:not(.codi-draft-share)')).toHaveCount(0);
  expect(await page.evaluate(() => window.intentCalls.length)).toBe(1); // 다시 그려도 저절로 열지 않는다
  await page.screenshot({ path:info.outputPath('calendar-card-after-return.png') });
});

test('given 카톡 공유 카드로 공유창을 열었음 when 다른 앱에 갔다 돌아오면 then 공유 카드와 버튼이 남고 떠도는 「공유」 줄이 없다', async ({ page }, info) => {
  // given: 공유창만 열 수 있는 기기
  await page.addInitScript(() => {
    window.shared = [];
    Object.defineProperty(navigator, 'share', { configurable:true, value:async data => { window.shared.push(data.text); } });
  });
  const state = await open(page, { agentEngine:true, toolsConnected:true, width:390, height:844, phoneCard:kakao });
  await say(page, '카톡 우리 좋아 방에 테스트 보내 줘');
  const card = page.locator('[data-card="' + kakao.id + '"]');
  const share = card.getByRole('button', { name:'공유로 보내기', exact:true });
  await expect(share).toBeVisible();
  await share.click();
  await expect(card).toContainText('열었음');
  expect(await page.evaluate(() => window.shared)).toEqual(['테스트']);
  // when
  await hideAndReturn(page);
  // then
  const again = page.locator('[data-card="' + kakao.id + '"]');
  await expect(again).toHaveCount(1);
  await expect(again.getByRole('button', { name:'공유로 보내기', exact:true })).toBeEnabled();
  await expect(again).toContainText('카카오톡 · 방: 우리 좋아');
  await expect(again).toContainText('열었음');
  await expect(page.locator('#codiWorkLog .codi-share-row:not(.codi-draft-share)')).toHaveCount(0);
  expect(await page.evaluate(() => window.shared)).toEqual(['테스트']);
  expect(state.calls).toHaveLength(1);
  await page.screenshot({ path:info.outputPath('kakao-card-after-return.png') });
});
