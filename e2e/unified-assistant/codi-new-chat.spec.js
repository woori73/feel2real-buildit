const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

test.use({ isMobile: true, hasTouch: true });

// 원장 결정 2026-12-11: 「새 대화」를 누르면 서버에서도 새 대화로 시작한다. 앞 대화는 「지난 대화」에 남고, 열면 그 대화를 이어 간다.
// 서버를 흉내 낸다: newChat:true 요청은 새 대화 id를, 대화 id를 보낸 요청은 그 대화를 이어 간다(지금 대화 = 마지막으로 보낸 대화).
const OLD = '11111111-1111-4111-8111-111111111111';
const NEW = '22222222-2222-4222-8222-222222222222';

async function server(page) {
  const turns = { [OLD]: [], [NEW]: [] };
  const sent = [], sessions = [];
  let current = OLD;
  await page.route(url => url.pathname === '/api/dashboard/codi-agent/conversation', async route => {
    const body = route.request().postDataJSON();
    sent.push(body);
    const conversation = body.newChat ? NEW : (body.conversationId || current);
    current = conversation;
    const message = '답: ' + body.message;
    turns[conversation].push({ question: body.message, reply: message, cards: [], requestId: body.requestId });
    return route.fulfill({ json: { conversationId: conversation, message, cards: [] } });
  });
  await page.route(url => url.pathname === '/api/dashboard/codi-agent/session', async route => {
    const opened = new URL(route.request().url()).searchParams.get('conversation');
    sessions.push(opened);
    const id = opened || current;
    return route.fulfill({ json: { agentEngine: true, toolsConnected: true, academyName: '가명 학원', personal: false,
      conversations: turns[id].length ? [{ conversationId: id, turns: turns[id] }] : [] } });
  });
  await page.route(url => url.pathname === '/api/dashboard/codi-agent/conversations', route => route.fulfill({ json: { days: [
    ...(turns[NEW].length ? [{ day: '2026-12-11', title: turns[NEW][0].question, turns: turns[NEW].length, conversationId: NEW, current: current === NEW }] : []),
    { day: '2026-12-11', title: turns[OLD][0]?.question || '', turns: turns[OLD].length, conversationId: OLD, current: current === OLD }] } }));
  return { sent, sessions };
}

test('given 앞 대화 when 새 대화를 누르고 보내면 then 새 대화로 가고 지난 대화에서 앞 대화를 열어 그 대화로 이어 보낸다', async ({ page }) => {
  // given: 앞 대화에서 한 번 주고받음
  await open(page, { width: 390 });
  const fake = await server(page);
  await page.reload();
  await say(page, '민수 결석했어');
  await expect(page.locator('#codiWorkLog .codi-question')).toHaveText(['민수 결석했어']);

  // when: 메뉴 「새 대화」 뒤 두 번 보냄
  await page.getByRole('button', { name: '메뉴 열기' }).click();
  await page.getByRole('navigation', { name: '메뉴' }).getByRole('button', { name: '새 대화' }).click();
  await say(page, '오늘 수업 정리해 줘');
  await expect(page.locator('#codiWorkLog .codi-answer').last()).toContainText('답: 오늘 수업 정리해 줘');
  await say(page, '고마워');
  await expect(page.locator('#codiWorkLog .codi-answer').last()).toContainText('답: 고마워');

  // then: 새 대화 첫 요청만 newChat이고 앞 대화 id를 보내지 않으며, 다음 요청은 서버가 준 새 대화 id로 이어 간다
  const messages = fake.sent.filter(call => call.message);
  expect(messages.map(call => call.message)).toEqual(['민수 결석했어', '오늘 수업 정리해 줘', '고마워']);
  expect(messages.map(call => call.newChat === true)).toEqual([false, true, false]);
  expect(messages[1].conversationId).toBeUndefined();
  expect(messages[2].conversationId).toBe(NEW);
  await expect(page.locator('#codiWorkLog .codi-question')).toHaveText(['오늘 수업 정리해 줘', '고마워']);

  // when: 지난 대화 목록에서 앞 대화 열기
  await page.getByRole('button', { name: '메뉴 열기' }).click();
  await page.locator('#codiHistoryOpen').click();
  const rows = page.locator('#codiHistoryList li');
  await expect(rows).toHaveCount(2);
  await expect(rows.first()).toContainText('오늘 수업 정리해 줘 (2) · 지금 대화');
  await expect(rows.nth(1)).toContainText('민수 결석했어 (1)');
  await rows.nth(1).getByRole('button', { name: /대화 열기$/ }).click();

  // then: 앞 대화의 글만 보이고, 이어 보낸 요청은 앞 대화 id로 간다(newChat 없음)
  await expect(page.getByRole('dialog', { name: '지난 대화' })).toBeHidden();
  await expect(page.locator('#codiWorkLog .codi-question')).toHaveText(['민수 결석했어']);
  expect(fake.sessions).toContain(OLD);
  await say(page, '그 결석 보강은?');
  await expect(page.locator('#codiWorkLog .codi-question')).toHaveText(['민수 결석했어', '그 결석 보강은?']);
  const last = fake.sent.at(-1);
  expect(last.conversationId).toBe(OLD);
  expect(last.newChat).toBeUndefined();
});

test('given 새 대화 첫 요청이 실패 when 다시 보내면 then 여전히 새 대화 요청이다', async ({ page }) => {
  // given: 앞 대화가 답을 만드는 중이라 첫 요청이 409
  await open(page, { width: 390 });
  const fake = await server(page);
  let busy = true;
  await page.route(url => url.pathname === '/api/dashboard/codi-agent/conversation', async route => {
    if (!busy) return route.fallback();
    busy = false;
    fake.sent.push(route.request().postDataJSON());
    return route.fulfill({ status: 409, json: { message: '이전 답변을 마친 뒤 다시 보내 주세요.' } });
  });
  await page.reload();
  await page.getByRole('button', { name: '메뉴 열기' }).click();
  await page.getByRole('navigation', { name: '메뉴' }).getByRole('button', { name: '새 대화' }).click();
  await say(page, '새 일');
  await expect(page.locator('#codiWorkStatus')).toContainText('새 요청으로 다시 확인해 주세요');

  // when
  await say(page, '새 일');
  await expect(page.locator('#codiWorkLog .codi-answer').last()).toContainText('답: 새 일');

  // then
  expect(fake.sent.map(call => call.newChat === true)).toEqual([true, true]);
});
