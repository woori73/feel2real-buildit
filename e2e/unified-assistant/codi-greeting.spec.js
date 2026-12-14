const { test } = require('@playwright/test');
const { open, expect } = require('./codi-agent-fixture.cjs');

test('가명 학원의 오늘 안내를 먼저 보여 주고 제안은 입력창만 채운다', async ({page}, info) => {
  const greeting = {
    lines: ['오늘 수업 2개 · 첫 수업 15:00 새싹반', '최근 채점에서 자주 틀린 내용은 관계대명사예요 (2문항).', '채점 기다리는 답지 1건'],
    suggestions: ['채점 대기 목록 보여 줘', '오늘 출결 보여 줘']
  };
  const start = Date.now();
  const session = await open(page, {width:390, height:844, greeting});
  const row = page.getByLabel('코디의 오늘 안내');
  await expect(row).toContainText(greeting.lines[1]);
  const duration = Date.now() - start;
  console.log('390px fixture greeting', duration, 'ms');
  expect(session.calls).toHaveLength(0);
  const image = await page.screenshot();
  await info.attach('390px', {body:image,contentType:'image/png'});
  if (process.env.CODI_GREETING_CAPTURE) require('node:fs').writeFileSync(process.env.CODI_GREETING_CAPTURE, image);
  // 제안은 입력창 위 추천 칩이 되고, 누르면 입력창만 채운다(자동 전송 없음). 학원은 마지막에 「회의 녹음해서 정리」(최대 3개).
  const chips = page.getByRole('group', {name:'다음 지시 추천'});
  await expect(chips.getByRole('button')).toHaveText([...greeting.suggestions, '회의 녹음해서 정리']);
  await chips.getByRole('button', {name:greeting.suggestions[0]}).click();
  await expect(page.locator('#codiWorkCommand')).toHaveValue(greeting.suggestions[0]);
  expect(session.calls).toHaveLength(0);
});
