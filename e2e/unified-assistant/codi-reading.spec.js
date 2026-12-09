const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');
const { mkdir, copyFile } = require('node:fs/promises');
const path = require('node:path');

const prompt = '가상의 학원에서 이번 주 수업을 준비하는 방법을 다섯 가지로 정리해 줘';
const points = [
  '수업 목표 정하기\n이번 주가 끝났을 때 학생이 스스로 설명할 수 있어야 할 내용을 한 문장으로 적어 보세요.',
  '지난 수업 돌아보기\n학생들이 어려워했던 부분을 다시 살펴보고 수업 첫머리에 풀 짧은 연습 문제를 고르세요.',
  '수업 자료 준비하기\n핵심 개념을 보여 줄 예시 한 가지와 학생이 직접 시도할 활동 한 가지를 준비하세요.',
  '시간 나누기\n복습과 설명, 연습에 쓸 시간을 정하고 질문이 길어져도 다음 활동을 시작할 기준을 정하세요.',
  '마무리 질문 고르기\n학생이 오늘 배운 것을 자기 말로 설명할 수 있는 질문으로 수업을 마무리하세요.'
];
const capture = process.env.CODI_READING_CAPTURE;

for (const [width,height] of [[390,844],[360,780],[360,400]]) {
  test('given '+width+'×'+height+' when a long answer arrives then the question stays at the top until the reader scrolls', async ({page}, info) => {
    await open(page,{width,height,academyName:'가명 새봄학원'});
    let release;
    const held = new Promise(resolve => { release = resolve; });
    await page.route('**/codi-agent/conversation', async route => {
      await held;
      return route.fulfill({json:{conversationId:'example-room',message:points.join('\n\n'),cards:[]}});
    });
    await expect(page.getByLabel('코디의 오늘 안내')).toBeVisible();
    await say(page,prompt);
    const log=page.locator('#codiWorkLog'), question=log.locator('.codi-question').last();
    const topGap=async () => (await question.boundingBox()).y-(await log.boundingBox()).y;
    try {
      await expect(page.locator('.codi-turn #codiPresence')).toBeVisible();
      await expect.poll(topGap).toBeLessThan(2);
    } finally { release(); }
    const answer=log.locator('.codi-turn .codi-answer[data-complete]');
    await expect(answer).toContainText(points[4].split('\n')[0]);
    expect(Math.abs(await topGap())).toBeLessThan(2);
    expect((await answer.boundingBox()).width).toBeGreaterThan((await log.boundingBox()).width-8);
    const field=await page.locator('#codiWorkCommand').boundingBox(), send=await page.locator('#codiWorkSend').boundingBox();
    expect(field.y+field.height).toBeLessThanOrEqual(send.y);
    expect(send.y+send.height).toBeLessThanOrEqual(height);
    const png=await page.screenshot();
    await info.attach('읽기 시작 화면',{body:png,contentType:'image/png'});
    await log.evaluate(el => el.scrollTo(0,el.scrollHeight));
    await expect(answer.getByText(/학생이 오늘 배운/)).toBeInViewport();
    if (capture) {
      await mkdir(capture,{recursive:true});
      const file=path.join(capture,width+'x'+height);
      await require('node:fs/promises').writeFile(file+'.png',png);
      const video=page.video();
      await page.context().close();
      await copyFile(await video.path(),file+'.webm');
    }
  });
}

test('given 음성 안내 when 3초가 지나면 then 입력창 위 안내만 사라진다',async ({page})=>{
  await open(page);
  const note=page.locator('#codiWorkVoiceStatus');
  await page.clock.install();
  await note.evaluate(el=>{ el.textContent='키보드 마이크를 써 주세요.'; });
  await expect(note).toBeVisible();
  expect((await note.boundingBox()).y).toBeLessThan((await page.locator('#codiWorkForm').boundingBox()).y);
  await page.clock.fastForward(3001);
  await expect(note).toBeHidden();
});

test('given an earlier answer when the reader scrolls back during the next reply then completion preserves that position', async ({page})=>{
  await open(page);
  let release;
  const held = new Promise(resolve=>{ release=resolve; });
  let calls=0;
  await page.route('**/codi-agent/conversation',async route=>{
    if (++calls===2) await held;
    return route.fulfill({json:{conversationId:'example-room',message:points.join('\n\n'),cards:[]}});
  });
  await say(page,prompt);
  await expect(page.locator('.codi-answer[data-complete]')).toHaveCount(1);
  await say(page,'지난 답변을 더 자세히 설명해 줘');
  const log=page.locator('#codiWorkLog');
  try {
    expect(await log.evaluate(el=>el.scrollTop)).toBeGreaterThan(60);
    await log.evaluate(el=>el.scrollTo(0,40));
  } finally { release(); }
  await expect(log.locator('.codi-answer[data-complete]')).toHaveCount(2);
  expect(await log.evaluate(el=>el.scrollTop)).toBe(40);
});

test('given a slow greeting when it arrives after send then the new question remains aligned',async ({page})=>{
  let release;
  const held = new Promise(resolve=>{ release=resolve; });
  // Install while the fixture is opening, before its first greeting request.
  await page.addInitScript(()=>{
    const fetchPage=window.fetch;
    window.fetch=async (...args)=>{
      if (String(args[0]).endsWith('/greeting')) await new Promise(done=>{ window.releaseGreeting=done; });
      return fetchPage(...args);
    };
  });
  await open(page);
  await page.route('**/codi-agent/conversation',async route=>{
    await held;
    return route.fulfill({json:{conversationId:'example-room',message:'준비됐어요.',cards:[]}});
  });
  try {
    await say(page,prompt);
    const response = page.waitForResponse(r=>r.url().endsWith('/greeting'));
    await page.evaluate(()=>window.releaseGreeting());
    await (await response).finished();
    await expect(page.getByLabel('코디의 오늘 안내')).toHaveCount(0);
    const question=await page.locator('.codi-question').last().boundingBox();
    const log=await page.locator('#codiWorkLog').boundingBox();
    expect(Math.abs(question.y-log.y)).toBeLessThan(2);
  } finally { release(); }
});
