const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

test('given 원장 연결 요청 when 열쇠와 기기 제어 동의 then 금고로만 전달하고 입력을 지운다', async ({ page }) => {
  const session = await open(page, { width:390, agentEngine:true, toolsConnected:true });
  const requests = [];
  await page.route('**/codi/agent/connect', route => {
    requests.push(route.request().postDataJSON());
    return route.fulfill({json:{connected:true}});
  });
  await page.route('**/api/codi/vault/lg-thinq', route => {
    requests.push(route.request().postDataJSON());
    return route.fulfill({json:{connected:true,message:'학원 청소기 연결됐어요. 지금 충전 중이에요.'}});
  });
  await say(page,'LG 청소기 연결해 줘');
  const card = page.getByRole('dialog',{name:'LG 청소기 연결'});
  await expect(card.getByRole('link')).toHaveAttribute('href','https://connect-pat.lgthinq.com');
  const input = card.getByLabel('LG 열쇠');
  await expect(input).toHaveAttribute('type','password');
  await input.fill('example-only');
  await card.getByRole('button',{name:'연결 확인'}).click();
  expect(requests).toEqual([]);
  await card.getByRole('checkbox').check();
  await card.getByRole('button',{name:'연결 확인'}).click();
  await expect(card.getByRole('status')).toContainText('충전 중');
  await expect(input).toHaveValue('');
  expect(requests).toEqual([{accepted:true,deviceControl:true},{pat:'example-only'}]);
  expect(session.calls).toHaveLength(0);
  expect(session.general).toHaveLength(0);
});
