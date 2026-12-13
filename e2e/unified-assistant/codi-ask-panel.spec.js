const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

test.use({ isMobile: true, hasTouch: true });

// 코디 「비서들에게 묻기」(원장 2026-12-13): 승인 영수증의 [비서들에게 묻는 중] 줄이 살아 있는 칸이 되어 답을 도착 순서로 보이고,
// 기다리는 비서는 한 줄, 연결 안 된 비서는 [지시 채우기], 다 모이면 종합 의견과 걸린 시간을 보인다.
test('given 비서들에게 묻기를 승인한 대화 when 답이 차례로 오면 then 도착 순서·대기 줄·지시 채우기·평가·종합 의견이 390px에 보인다', async ({ page }, testInfo) => {
  // given: 코디 앱(안드로이드) 플러그인 흉내 — 공유 화면 채우기(invite)를 기록한다
  await page.addInitScript(() => {
    window.__invites = [];
    window.Capacitor = { isNativePlatform: () => true, isPluginAvailable: name => name === 'CodiAssistants',
      Plugins: { CodiAssistants: { invite: async payload => { window.__invites.push(payload); return { route: 'SHARE' }; },
        status: async () => ({ installed: {} }) } } };
  });
  const answer = (assistantId, name, extra) => ({ assistantId, name, state: 'SENT', route: 'HELPER', note: null, seconds: null,
    dispatchSeconds: null, postId: null, body: null, rating: null, adoption: null, adoptionReason: null, handoffText: null,
    dispatchText: null, androidPackage: 'com.example.' + assistantId, method: 'SHARE_INTENT', ...extra });
  const handoff = answer('chatgpt', 'ChatGPT', { state: 'STOPPED', route: 'HANDOFF', note: '로그인 화면이에요. 아래 단추로 직접 보내 주세요.',
    handoffText: 'F2R 비서방(roomId 5) 질문 #질문-ab12cd: 특강? — 3~5문장으로 답해 assistant_room_post로 올려 줘.' });
  const base = { askId: 4, code: '#질문-ab12cd', roomId: 5, statusLine: null, summary: null, summarizing: false, untrusted: false,
    totalSeconds: null, timings: {}, waitSeconds: 60, capSeconds: 180 };
  const views = [
    { ...base, status: 'ASKING', elapsedSeconds: 2, arrived: [], waiting: ['Claude', 'Gemini', 'Perplexity'],
      pending: [answer('claude', 'Claude', { state: 'SENDING', dispatchText: 'F2R 비서방 질문 #질문-ab12cd: 특강?' }),
        answer('gemini', 'Gemini', { state: 'WAITING' }), answer('perplexity', 'Perplexity', { state: 'WAITING' }), handoff] },
    { ...base, status: 'ASKING', elapsedSeconds: 15, untrusted: true, waiting: ['Claude'],
      arrived: [answer('perplexity', 'Perplexity', { state: 'ANSWERED', seconds: 9, postId: 21,
        body: '<img src=x onerror="window.injected=1">겨울 특강은 오전 반이 좋아요.' }),
        answer('gemini', 'Gemini', { state: 'ANSWERED', seconds: 14, postId: 22, body: '가'.repeat(400) })],
      pending: [answer('claude', 'Claude'), handoff] },
    { ...base, status: 'DONE', elapsedSeconds: 48, untrusted: true, waiting: [], totalSeconds: 48,
      timings: { firstDispatch: 1, firstAnswer: 9, allAnswered: 40, summary: 6 },
      summary: '결론: 오전 반을 먼저 여세요.\n공통 의견: 오전 선호(Perplexity·Gemini·Claude).',
      arrived: [answer('perplexity', 'Perplexity', { state: 'ANSWERED', seconds: 9, postId: 21, body: '겨울 특강은 오전 반이 좋아요.' }),
        answer('gemini', 'Gemini', { state: 'ANSWERED', seconds: 14, postId: 22, body: '제미나이 답' }),
        answer('claude', 'Claude', { state: 'ANSWERED', seconds: 40, postId: 23, body: '클로드 답' })],
      pending: [handoff] }];
  let step = 0;
  const posts = [];
  await open(page, { width: 390, height: 844, personal: true,
    personalReply: '비서 4곳에 묻는 중이에요. 코디 도우미가 3곳에 차례로 보내요.\n[비서들에게 묻는 중](/codi/ask/4)' });
  await page.route('**/api/codi/ask/4', route => route.fulfill({ json: views[Math.min(step, views.length - 1)] }));
  await page.route('**/api/codi/ask/4/*', route => {
    posts.push({ path: new URL(route.request().url()).pathname, body: route.request().postDataJSON() });
    return route.request().url().endsWith('/rating') ? route.fulfill({ status: 204, body: '' }) : route.fulfill({ json: views[step] });
  });

  // when: 승인 뒤 영수증 줄이 대화에 놓이면
  await say(page, '겨울 특강 시간표 비서들한테도 물어봐 줘');

  // then: 칸으로 바뀌고, 도우미가 보내는 Claude는 공유 화면으로 입력칸을 먼저 채운다(한 번)
  const panel = page.locator('.codi-ask-panel[data-ask-id="4"]');
  await expect(panel).toBeVisible();
  await expect(page.locator('a[href="/codi/ask/4"]')).toHaveCount(0);
  await expect(panel.locator('.codi-ask-title')).toHaveText('비서들에게 묻는 중');
  await expect(panel.locator('.codi-ask-waiting')).toHaveText('대기 중: Claude, Gemini, Perplexity');
  await expect.poll(() => page.evaluate(() => window.__invites.map(i => i.pkg))).toEqual(['com.example.claude']);

  // when: 연결이 안 된 ChatGPT는 [지시 채우기]
  await panel.getByRole('button', { name: 'ChatGPT에 지시 채우기' }).click();

  // then
  await expect.poll(() => page.evaluate(() => window.__invites.map(i => i.pkg))).toEqual(['com.example.claude', 'com.example.chatgpt']);
  await expect(panel.locator('.codi-ask-hint')).toContainText('ChatGPT에서 보내기만 눌러 주세요');
  expect(posts.find(p => p.path.endsWith('/handoff')).body).toEqual({ assistantId: 'chatgpt' });

  // when: 답이 도착하면
  step = 1;

  // then: 먼저 온 답이 위, 도착 초, 글은 글자로만, 긴 답은 접힌다
  const cards = panel.locator('.codi-ask-answer');
  await expect(cards).toHaveCount(2);
  await expect(cards.locator('.codi-ask-name')).toHaveText(['Perplexity', 'Gemini']);
  await expect(cards.locator('.codi-ask-seconds')).toHaveText(['9초', '14초']);
  await expect(cards.nth(0)).toContainText('<img src=x onerror="window.injected=1">겨울 특강은');
  await expect(panel.locator('img')).toHaveCount(0);
  await expect(cards.nth(1).locator('details')).toHaveCount(1);
  await expect(panel.locator('.codi-ask-waiting')).toHaveText('대기 중: Claude');
  await expect(panel.locator('.codi-ask-untrusted')).toBeVisible();

  // when: 👍를 누르고 다시 누르면
  const up = cards.nth(0).getByRole('button', { name: 'Perplexity 좋은 답' });
  await up.click();
  await expect(panel.locator('.codi-ask-answer').nth(0).getByRole('button', { name: 'Perplexity 좋은 답' })).toHaveAttribute('aria-pressed', 'true');
  await panel.locator('.codi-ask-answer').nth(0).getByRole('button', { name: 'Perplexity 좋은 답' }).click();

  // then
  await expect.poll(() => posts.filter(p => p.path.endsWith('/rating')).map(p => p.body.rating)).toEqual(['UP', '']);
  await testInfo.attach('ask-panel-arriving-390', { body: await page.screenshot(), contentType: 'image/png' });

  // when: 모두 답하고 종합이 끝나면
  step = 2;

  // then
  await expect(panel.locator('.codi-ask-title')).toHaveText('비서들의 답');
  await expect(panel.locator('.codi-ask-name')).toHaveText(['Perplexity', 'Gemini', 'Claude']);
  await expect(panel.locator('.codi-ask-summary-text')).toContainText('결론: 오전 반을 먼저 여세요.');
  await expect(panel.locator('.codi-ask-footer')).toHaveText('총 48초 · 첫 답 9초 · 모두 40초');
  await expect(panel.locator('.codi-ask-waiting')).toHaveCount(0);
  expect(await page.evaluate(() => window.injected)).toBeUndefined();
  for (const area of [panel, page.locator('html')]) expect(await area.evaluate(el => el.scrollWidth - el.clientWidth)).toBeLessThanOrEqual(0);
  for (const b of await panel.getByRole('button').all()) expect((await b.boundingBox()).height).toBeGreaterThanOrEqual(44);
  await testInfo.attach('ask-panel-done-390', { body: await page.screenshot(), contentType: 'image/png' });
});
