const { test } = require('@playwright/test');
const { open,say,expect } = require('./codi-agent-fixture.cjs');

const ALERTS = [
  { kind:'APPROVAL', priority:90, title:'제가 만든 초안 2건이 승인을 기다리고 있어요.', detail:'보시고 괜찮으면 승인만 눌러 주세요. 그 전에는 기록하지 않아요.',
    actions:[{ type:'ASK', label:'코디에게 맡기기', value:'승인 기다리는 초안 보여 줘' }], hideKey:'APPROVAL' },
  { kind:'GRADING', priority:70, title:'채점 기다리는 답지가 3건 있어요. 먼저 볼까요?', detail:'사진을 보고 제가 바로 채점해 드릴게요.',
    actions:[{ type:'ASK', label:'코디에게 맡기기', value:'채점 대기 목록 보여 줘' }, { type:'OPEN', label:'열기', value:'/easy/records' }], hideKey:'GRADING' }
];

test('given 360px 첫 화면 when 먼저 찾은 일을 맡기면 then 한 번에 코디에게 보내지고 가로 잘림이 없다', async ({ page }) => {
  // given
  const state = await open(page, { alerts:ALERTS });
  const box = page.locator('#codiAlerts');
  await expect(box).toBeVisible();
  // when
  await box.getByRole('button', { name:'코디에게 맡기기' }).first().click();
  // then
  // 카드 단추 한 번으로 보낸다(#1802: 입력창에 채운 뒤 화살표를 또 누르지 않게).
  await expect.poll(() => state.calls.length).toBe(1);
  expect(JSON.stringify(state.calls[0])).toContain('승인 기다리는 초안 보여 줘');
  await expect(box.locator('img.codi-alert-face').first()).toHaveAttribute('src', /\/img\/agents\/codi\//);
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  for (const button of await box.locator('.codi-alert button:visible').all())
    expect((await button.boundingBox()).height).toBeGreaterThanOrEqual(44);
});

test('given 먼저 찾은 일 when 「다음에」와 「다시 보지 않기」를 누르면 then 카드가 사라지고 서버에 숨김을 저장한다', async ({ page }) => {
  // given
  const alertHides = [];
  await open(page, { alerts:ALERTS, alertHides });
  const box = page.locator('#codiAlerts');
  // when
  await box.locator('.codi-alert').first().getByRole('button', { name:'다음에' }).click();
  await box.locator('.codi-alert').first().getByRole('button', { name:'다시 보지 않기' }).click();
  // then
  await expect(box).toBeHidden();
  await expect.poll(() => alertHides).toEqual([{ key:'APPROVAL', scope:'TODAY' }, { key:'GRADING', scope:'KIND' }]);
});

test('given 먼저 찾은 일 when 원장이 대화를 보내면 then 카드는 접혀 대화를 밀지 않는다', async ({ page }) => {
  // given
  await open(page, { alerts:ALERTS });
  await expect(page.locator('#codiAlerts .codi-alert').first()).toBeVisible();
  // when
  await say(page, '오늘 출결 보여 줘');
  // then
  await expect(page.locator('#codiAlerts')).not.toHaveAttribute('open', '');
  await expect(page.locator('#codiAlerts .codi-alert').first()).toBeHidden();
});
