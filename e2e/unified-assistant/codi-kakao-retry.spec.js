const {test, expect} = require('@playwright/test');
const {open,say} = require('./codi-agent-fixture.cjs');

test('given 승인한 안내문 when 공유 화면을 다녀오고 대화를 복원하면 then 재승인 없이 카톡으로 보내기가 남는다', async ({page}) => {
  await open(page,{agentEngine:true, notice:true});
  const link = '/dashboard/parent-notices?draft=00000000-0000-4000-8000-000000000123';
  const message = '안내문 초안을 저장했습니다.\n[안내문 열기]('+link+')';
  let approvals = 0;
  await page.route('**/codi-agent/conversation?stream', async route => {
    if (!route.request().postDataJSON().action) return route.fallback();
    approvals++;
    await route.fulfill({json:{conversationId:'test-room',message,cards:[]}});
  });
  await say(page,'내일 휴강 안내문');
  await page.getByRole('button',{name:'승인하고 저장'}).click();
  const card = page.getByLabel('승인된 카톡 공유');
  await expect(card.getByRole('link',{name:'카톡으로 보내기'})).toHaveAttribute('href',link);
  await page.route('**/dashboard/parent-notices?draft=*',r=>r.fulfill({body:'가명 공유 화면'}));
  await card.getByRole('link').click();
  await page.route('**/codi-agent/session',r=>r.fulfill({json:{agentEngine:true, toolsConnected:true, conversations:[
    {conversationId:'test-room',turns:[{question:'승인',reply:message,cards:[]}]}
  ]}}));
  await page.goBack();
  await expect(card.getByRole('link',{name:'카톡으로 보내기'})).toBeVisible();
  await expect(page.getByRole('button',{name:'승인하고 저장'})).toHaveCount(0);
  expect(approvals).toBe(1);
});

test('given 구형 WebView when 카톡이 열리지 않으면 then 같은 청구서에서 다시 공유 창을 연다', async ({page}) => {
  await page.setContent('<div data-url="https://example.test/bill" data-id="test" data-demo="true"><span data-sent></span><button>카톡 공유</button></div><p id="share-feedback"></p>');
  await page.evaluate(() => {
    document.body.dataset.kakaoKey = 'test-only';
    window.Capacitor = {getPlatform: () => 'android', isPluginAvailable: () => false};
    window.openedLinks = [];
    window.Kakao = {isInitialized: () => true, Share: {sendDefault(payload) {
      window.openedLinks.push(payload.link.webUrl);
      if (window.openedLinks.length === 2) {
        Object.defineProperty(document, 'hidden', {configurable: true, value: true});
        document.dispatchEvent(new Event('visibilitychange'));
      }
    }}};
  });
  const root = require('path').resolve(__dirname, '../../src/main/resources/static/js');
  await page.addScriptTag({path:root+'/codi_kakao_share.js'});
  await page.addScriptTag({path:root+'/tuition_share.js'});
  await page.clock.install();
  await page.getByRole('button',{name:'카톡 공유'}).click();
  await page.clock.fastForward(5000);
  await expect(page.locator('#share-feedback')).toContainText('카톡을 열지 못했어요');
  await expect(page.locator('[data-sent]')).toBeEmpty();
  await page.getByRole('button',{name:'카톡 열기'}).click();
  await expect(page.locator('[data-sent]')).toHaveText('공유 창 열림');
  expect(await page.evaluate(() => window.openedLinks)).toEqual(['https://example.test/bill','https://example.test/bill']);
});
