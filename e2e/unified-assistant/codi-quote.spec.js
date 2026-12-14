const {test} = require('@playwright/test');
const {open, say, expect} = require('./codi-agent-fixture.cjs');

// 코디 답 속 「>」 인용: 글자 그대로 보이지 않고 연한 상자, [복사]·[카톡으로 보내기]. 가명 학원·문장만 쓴다.
const reply = [
  '보낼 안내문 초안입니다.',
  '> 안녕하세요, **예시학원**입니다.',
  '> 금요일 수업은 휴강입니다.',
  '>',
  '> <img src=x onerror="window.injected=1">감사합니다.',
  '보내기 전에 한 번 확인해 주세요.'
].join('\n');

test('given 「>」 인용이 든 답 when 그리면 then 한 상자·문단 간격·복사·공유 버튼, HTML은 글자 그대로', async ({page, context}, info) => {
  // given
  await context.grantPermissions(['clipboard-read', 'clipboard-write']);
  await page.addInitScript(() => {
    window.shareCalls = [];
    window.Capacitor = {getPlatform:() => 'android', isPluginAvailable:name => name === 'CodiShare',
      Plugins:{CodiShare:{open:async ({text}) => { window.shareCalls.push(text); },
        peek:async () => ({}), dismiss:async () => {}, addListener:async () => {}}}};
  });
  await open(page, {width:390, height:844, personal:true, personalReply:reply});
  // when
  await say(page, '휴강 안내문 써 줘');
  // then
  const answer = page.locator('#codiWorkLog article.codi-answer').last();
  const quote = answer.locator('blockquote.codi-quote');
  await expect(quote).toHaveCount(1);
  await expect(quote.locator('p')).toHaveCount(2);
  await expect(quote.locator('strong')).toHaveText('예시학원');
  await expect(quote).toContainText('<img src=x onerror="window.injected=1">감사합니다.');
  await expect(quote.locator('img')).toHaveCount(0);
  expect(await answer.evaluate(el => [...el.querySelectorAll('p')].some(p => p.textContent.trim().startsWith('>')))).toBe(false);
  expect(await page.evaluate(() => window.injected)).toBeUndefined();
  const background = await quote.evaluate(el => getComputedStyle(el).backgroundColor);
  expect(background).not.toBe('rgba(0, 0, 0, 0)');
  await quote.scrollIntoViewIfNeeded();
  await page.screenshot({path:info.outputPath('codi-quote-390.png')});

  const plain = '안녕하세요, 예시학원입니다.\n금요일 수업은 휴강입니다.\n\n<img src=x onerror="window.injected=1">감사합니다.';
  await quote.getByRole('button', {name:'복사', exact:true}).click();
  await expect(page.locator('#codiWorkStatus')).toHaveText('인용한 글을 복사했어요.');
  expect(await page.evaluate(() => navigator.clipboard.readText())).toBe(plain);
  await quote.getByRole('button', {name:'카톡으로 보내기', exact:true}).click();
  await expect.poll(() => page.evaluate(() => window.shareCalls)).toEqual([plain]);
});
