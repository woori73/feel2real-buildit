const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

test('given 원장 연결 요청 when 기기 제어 동의 then 열쇠 입력 없이 동의만 전송한다', async ({ page }) => {
  const session = await open(page, {width:390, agentEngine:true, toolsConnected:true,
    phoneCard:{id:'consent', type:'DEVICE_CONSENT', summary:'LG ThinQ 기기 제어 동의', status:'consent_required'}});
  const requests = [];
  await page.route('**/codi/agent/connect', route => {
    requests.push(route.request().postDataJSON());
    return route.fulfill({json:{connected:true}});
  });
  await say(page,'LG 청소기 연결해 줘');
  expect(requests).toEqual([]);
  await page.getByRole('button', {name:'기기 제어 동의'}).click();
  const card = page.getByRole('dialog',{name:'LG 청소기 연결'});
  await expect(card.locator('input:not([type="checkbox"])')).toHaveCount(0);
  await card.getByRole('button',{name:'연결 확인'}).click();
  expect(requests).toEqual([]);
  await card.getByRole('checkbox').check();
  await card.getByRole('button',{name:'연결 확인'}).click();
  await expect(card.getByRole('status')).toContainText('기기 제어를 켰어요');
  expect(requests).toEqual([{accepted:true,deviceControl:true}]);
  expect(session.calls).toHaveLength(1);
  expect(session.general).toHaveLength(0);
});
