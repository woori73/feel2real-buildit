const { test } = require('@playwright/test');
const { open,say,expect } = require('./codi-agent-fixture.cjs');
test('given 자연어 안내문 when 초안 승인 then 저장은 승인 후·월 사용량 반영', async ({ page }) => {
  // given
  const state = await open(page,{ notice:true }); await say(page,'금요일 휴원 안내문 써줘');
  await expect(page.getByRole('button',{ name:'승인하고 저장',exact:true })).toBeVisible(); expect(state.rows()).toBe(0);
  // when
  await page.getByRole('button',{ name:'승인하고 저장',exact:true }).click();
  // then
  await expect(page.locator('#codiWorkUsage')).toHaveText('이번 달 안내문 3건'); expect(state.count()).toBe(3);
  expect(state.calls[0].message).toBe('금요일 휴원 안내문 써줘');
  expect(state.calls[1].action).toEqual({ type:'APPROVE',cardId:'draft-one' });
  expect(state.calls[1]).not.toHaveProperty('title'); expect(state.general).toHaveLength(0);
});
test('given 안내문 저장 응답 유실 when 코디가 자동으로 한 번 재시도 then 승인 내용 동일·사용량 1 증가', async ({ page }) => {
  // given
  const state = await open(page,{ notice:true,lost:true }); await say(page,'금요일 휴원 안내문');
  // when: 첫 저장 응답이 502로 끊기면 코디가 잠시 뒤 같은 요청을 한 번 다시 보낸다
  await page.getByRole('button',{ name:'승인하고 저장',exact:true }).click();
  // then
  await expect(page.locator('#codiWorkUsage')).toHaveText('이번 달 안내문 3건',{ timeout:15000 });
  expect(state.calls[1]).toEqual(state.calls[2]); expect(state.count()).toBe(3);
});
test('given 업무 화면 when 초안 작성 then 자유대화에 입력·이력 전송 0', async ({ page }) => {
  // given
  const state = await open(page,{ notice:true }); await say(page,'금요일 휴원 안내문');
  await expect(page.getByRole('button',{ name:'승인하고 저장',exact:true })).toBeVisible();
  await page.locator('#codiWorkCommand').fill('업무에만 남길 가명 요청');
  // when
  await expect(page.locator('#codiGeneralComposer')).toBeHidden();
  // then
  await expect(page.locator('#codiWorkCommand')).toHaveValue('업무에만 남길 가명 요청');
  await expect(page.locator('#codiWorkLog')).not.toContainText('323');
  expect(state.general).toHaveLength(0);
  expect(state.rows()).toBe(0);
});
test('given 이전 외형 선택 when 일곱 몸짓 then 새싹만·깨진 자산 및 콘솔 오류 0', async ({ page }) => {
  // given
  const errors=[],images=[]; page.on('pageerror',e=>errors.push(e.message));
  page.on('response',r=>{ if(r.status()>=400) errors.push(r.url()); });
  page.on('request',r=>{ if(r.resourceType()==='image') images.push(r.url()); });
  await page.addInitScript(()=>localStorage.setItem('f2r.codi.appearance','seven'));
  // when
  await open(page);
  for(const pose of ['idle','input','read','work','write','result','error']) {
    await page.evaluate(value=>window.dispatchEvent(new CustomEvent('codi-work-pose',{ detail:value })),pose);
    await expect(page.locator('#codiPortrait')).toHaveJSProperty('complete',true);
    await expect.poll(()=>page.locator('#codiPortrait').evaluate(img=>img.naturalWidth)).toBeGreaterThan(0);
  }
  // then
  await expect(page.locator('#codiCharacter')).toHaveText('새싹 코디');
  expect(errors).toEqual([]); expect(images.some(url=>/seven|suni/.test(url))).toBe(false);
});
test('given 좁은 폴드 화면 when 긴 대화와 승인 카드 then 가로 잘림·44px 미만 버튼 없음', async ({ page }) => {
  // given / when
  await open(page,{ notice:true }); await say(page,'금요일 휴원 안내문');
  await expect(page.getByRole('button',{ name:'승인하고 저장',exact:true })).toBeVisible();
  // then
  expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  for(const button of await page.locator('.codi-work-card button:visible').all()) {
    const box=await button.boundingBox(); expect(box.height).toBeGreaterThanOrEqual(44); expect(box.width).toBeGreaterThanOrEqual(44);
  }
  await page.screenshot({ path:process.env.CODI_M3_SCREENSHOT || '/tmp/codi-m3-chat.png' });
});
