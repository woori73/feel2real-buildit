const { test } = require('@playwright/test');
const { open,say,choose,expect } = require('./codi-agent-fixture.cjs');
const SHOTS = require('node:path').resolve(__dirname, '../../docs/verification/codi-open-by-invite-20261208');
// 서랍이 미끄러져 들어오는 움직임이 끝난 뒤 찍는다.
async function drawerSettled(page) {
  await expect.poll(() => page.locator('#codiDrawer').evaluate(el => el.getAnimations().every(a => a.playState === 'finished'))).toBe(true);
}

test('given 자연어 동명이인 when 후보 선택 승인 취소 then 폼 없이 정확한 카드·10분 취소', async ({ page }) => {
  // given
  const state = await open(page); await say(page,'민수 결석했어');
  // when / then
  await expect(page.getByRole('button',{ name:'김○수 · 3학년 · B반',exact:true })).toBeVisible();
  expect(state.rows()).toBe(0);
  await choose(page);
  await expect(page.locator('#codiWorkLog')).toContainText('승인 전 · 미기록');
  await expect(page.locator('.codi-work-card').last()).toContainText('B반');
  expect(state.rows()).toBe(0);
  await page.getByRole('button',{ name:'승인하고 기록',exact:true }).click();
  await expect(page.getByRole('button',{ name:'10분 내 출결 취소' })).toBeVisible();
  expect(state.rows()).toBe(1);
  await page.getByRole('button',{ name:'10분 내 출결 취소' }).click();
  await expect(page.locator('#codiWorkLog')).toContainText('취소됨 · 원본 기록 보존');
  expect(state.rows()).toBe(1); expect(state.cancelled()).toBe(true);
  expect(state.calls[0].message).toBe('민수 결석했어');
  expect(state.calls[1].action).toEqual({ type:'SELECT_STUDENT',cardId:'choose-student',choiceId:'b' });
  expect(state.calls[2].action).toEqual({ type:'APPROVE',cardId:'draft-one' });
  expect(state.calls[2]).not.toHaveProperty('planHash');
});
test('given M3 채팅 화면 when 업무 탭 열기 then 구조화 폼·이름필드·드롭다운·찾기 버튼 0', async ({ page }) => {
  // given / when
  await open(page);
  // then
  await expect(page.locator('#codiWorkArea input, #codiWorkArea select, #codiWorkArea form')).toHaveCount(0);
  await expect(page.locator('#attendanceName,#noticeInstruction,#codiNoticeTab,#codiAttendanceTab')).toHaveCount(0);
  await expect(page.getByRole('button',{ name:/학생 찾기|안내문 초안 만들기/ })).toHaveCount(0);
  await expect(page.getByRole('textbox',{ name:'학원 업무 메시지',exact:true })).toBeVisible();
});
test('given 단일 후보 when 자연어 요청 then 초안 확인 후 취소까지 출결 0', async ({ page }) => {
  // given / when
  const state = await open(page,{ single:true }); await say(page,'민수 결석');
  await page.getByRole('button',{ name:'초안 취소' }).click();
  // then
  await expect(page.locator('#codiWorkLog')).toContainText('기록하지 않았습니다');
  expect(state.rows()).toBe(0);
});
test('given 여러 사업체 when 업무 요청 then 가명 사업체·학생 버튼으로 차례로 선택', async ({ page }) => {
  // given / when
  const state = await open(page,{ businesses:true }); await say(page,'민수 결석');
  await page.getByRole('button',{ name:'가명 B학원',exact:true }).click(); await choose(page);
  // then
  await expect(page.getByRole('button',{ name:'승인하고 기록',exact:true })).toBeVisible();
  expect(state.calls[1].action).toMatchObject({ type:'SELECT_BUSINESS',choiceId:'biz-b' }); expect(state.rows()).toBe(0);
});
test('given 승인 응답 유실 when 코디가 같은 요청을 자동으로 한 번 재확인 then 요청 ID·카드 유지 추가 기록 0', async ({ page }) => {
  // given
  const state = await open(page,{ single:true,lost:true }); await say(page,'민수 결석');
  // when: 첫 승인 응답이 502로 끊기면 코디가 잠시 뒤 같은 요청을 한 번 다시 보낸다
  await page.getByRole('button',{ name:'승인하고 기록',exact:true }).click();
  // then
  await expect(page.getByRole('button',{ name:'10분 내 출결 취소' })).toBeVisible({ timeout:15000 });
  const approvals = state.calls.filter(c => c.action?.type === 'APPROVE');
  expect(approvals).toHaveLength(2); expect(approvals[0]).toEqual(approvals[1]); expect(state.rows()).toBe(1);
});
test('given 취소 시간 만료 when undo then 서버 거절을 취소 성공으로 표시하지 않음', async ({ page }) => {
  // given
  const state = await open(page,{ single:true,expired:true }); await say(page,'민수 결석');
  await page.getByRole('button',{ name:'승인하고 기록',exact:true }).click();
  // when
  await page.getByRole('button',{ name:'10분 내 출결 취소' }).click();
  // then
  await expect(page.locator('#codiWorkStatus')).toContainText('상태가 달라'); expect(state.cancelled()).toBe(false);
  await expect(page.locator('#codiWorkLog')).not.toContainText('취소됨');
});
test('given 같은 날짜 중복 when 승인 then 추가기록 없음·undo 제공 없음', async ({ page }) => {
  // given / when
  await open(page,{ single:true,duplicate:true }); await say(page,'민수 결석');
  await page.getByRole('button',{ name:'승인하고 기록',exact:true }).click();
  // then
  await expect(page.locator('#codiWorkLog')).toContainText('중복 · 추가 기록 없음');
  await expect(page.getByRole('button',{ name:'10분 내 출결 취소' })).toHaveCount(0);
});
test('given 권한 거절 when 업무 요청 then 코디에 남고 자유대화에 업무 전송 0', async ({ page }) => {
  // given / when
  const state = await open(page,{ denied:true }); await say(page,'민수 결석');
  // then
  await expect(page.locator('#codiWorkStatus')).toContainText('권한'); expect(page.url()).toContain('/codi'); expect(state.general).toHaveLength(0);
  await expect(page.getByRole('button',{ name:'자유대화',exact:true })).toHaveCount(0);
  await expect(page.locator('#codiCommand')).toHaveCount(0);
});
test('given 업무 대화 when 세션 변경 then 입력·후보·토큰·승인 모두 제거', async ({ page }) => {
  // given
  const state = await open(page); await say(page,'민수 결석');
  await expect(page.getByRole('button',{ name:'김○수 · 3학년 · B반',exact:true })).toBeVisible();
  // when
  await page.evaluate(() => window.dispatchEvent(new CustomEvent('codi-session',{ detail:null })));
  // then
  await expect(page.locator('#codiWorkLog')).toBeEmpty(); await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  await expect(page.locator('#codiWorkSend')).toBeDisabled(); expect(state.rows()).toBe(0);
});
test('given 한글 조합 입력 when 모바일 Enter then 중복 전송 없이 전송 버튼 1회', async ({ page }) => {
  // given
  const state = await open(page,{ single:true }); const input = page.locator('#codiWorkCommand');
  await input.fill('민수 결석');
  // when
  await input.dispatchEvent('compositionstart'); await input.press('Enter'); await input.dispatchEvent('compositionend');
  // then
  expect(state.calls).toHaveLength(0);
  await page.getByRole('button',{ name:'학원 업무 메시지 보내기',exact:true }).click();
  await expect(page.getByRole('button',{ name:'승인하고 기록',exact:true })).toBeVisible(); expect(state.calls).toHaveLength(1);
});

test('given 승인 전 출결 when 화면 재진입 then 서버 카드와 대화를 복원하고 한 번만 기록', async ({ page }) => {
  // given
  const state = await open(page, { single:true });
  await say(page, '시험학생 출석');
  const approve = page.getByRole('button', { name:'승인하고 기록', exact:true });
  await expect(approve).toBeVisible();
  await expect(page.locator('#codiPoseText')).toHaveText('답변 완료');
  // when
  await page.reload();
  // then
  await expect(page.locator('#codiWorkspaceName')).toHaveText('원장님의 학원');
  await expect(page.locator('#codiWorkLog')).toContainText('시험학생 출석');
  await expect(approve).toHaveCount(1);
  await expect(approve).toBeEnabled();
  expect(state.rows()).toBe(0);
  expect(await page.evaluate(() => JSON.stringify([localStorage, sessionStorage]))).not.toContain('시험학생');
  await approve.click();
  await expect(page.locator('#codiPoseText')).toHaveText('답변 완료');
  await expect(page.getByText('서버 확인 완료', { exact:true })).toBeVisible();
  expect(state.rows()).toBe(1);
  await page.reload();
  await expect(page.locator('#codiWorkLog')).toContainText('시험학생 출석');
  await expect(approve).toHaveCount(0);
});

test('given 미승인 카드 when 다른 앱에서 돌아오면 then 재인증하고 서버 카드를 한 장만 표시', async ({ page }) => {
  const state = await open(page, { single:true });
  await say(page, '시험학생 출석');
  const card = page.getByRole('button', { name:'승인하고 기록', exact:true });
  await expect(card).toBeVisible();
  const restored = page.waitForResponse(r => r.url().endsWith('/codi-agent/session'));
  // when
  await page.evaluate(() => {
    Object.defineProperty(document, 'hidden', { configurable:true, value:true });
    document.dispatchEvent(new Event('visibilitychange'));
    Object.defineProperty(document, 'hidden', { configurable:true, value:false });
    document.dispatchEvent(new Event('visibilitychange'));
    delete document.hidden;
  });
  await restored;
  // then
  await expect(card).toHaveCount(1);
  await expect(card).toBeEnabled();
  expect(state.rows()).toBe(0);
});

for (const width of [360, 390]) {
  test(`given 긴 학원명 when ${width}px 업무 화면 then 상단에는 메뉴·로고·코디·초대만, 학원명은 메뉴의 내 업무 공간에만`, async ({ page }, testInfo) => {
    // given
    const academyName = '코디 화면 검증용 가상 학원 초등 중등 고등 통합교육센터';
    await open(page, { width, academyName });
    const header = page.locator('.codi-bar');
    await expect(page.locator('#codiWorkspaceName')).toHaveText(academyName);
    // when
    const topText = await header.evaluate(el => [...el.children].filter(c => c.tagName !== 'DIALOG').map(c => c.innerText).join(' '));
    // then: 캡처·화면 공유 때 상단에 학원명이 0건
    expect(topText).not.toContain(academyName);
    await expect(header.locator('#codiAcademyName')).toHaveCount(0);
    await expect(header.getByRole('heading', { name: 'F2R 코디' })).toBeVisible();
    const parts = [header.getByRole('button', { name: '메뉴 열기' }), header.getByRole('heading'), header.getByRole('button', { name: '초대' })];
    const boxes = [];
    for (const part of parts) boxes.push(await part.boundingBox());
    for (const box of boxes) {
      expect(Math.abs(box.y + box.height / 2 - (boxes[0].y + boxes[0].height / 2))).toBeLessThan(2);
      expect(box.x + box.width).toBeLessThanOrEqual(width);
    }
    await testInfo.attach(`codi-header-${width}`, { body: await page.screenshot(), contentType: 'image/png' });
    // when: 메뉴를 열면
    await header.getByRole('button', { name: '메뉴 열기' }).click();
    // then: 맨 위에 「내 업무 공간: 학원명」
    const line = page.locator('#codiWorkspace');
    await expect(line).toBeVisible();
    await expect(line).toHaveText(`내 업무 공간: ${academyName}`);
    const lineBox = await line.boundingBox(), firstLink = await page.locator('#codiMenu button').first().boundingBox();
    expect(lineBox.y).toBeLessThan(firstLink.y);
    expect(lineBox.x + lineBox.width).toBeLessThanOrEqual(width);
    if (width === 390) {
      await page.locator('#codiMenuClose').click();
      await expect(page.locator('#codiDrawer')).toBeHidden();
      await page.screenshot({ path: SHOTS + '/01-academy-top-390.png' });
      await header.getByRole('button', { name: '메뉴 열기' }).click();
      await drawerSettled(page);
      await page.screenshot({ path: SHOTS + '/02-academy-drawer-390.png' });
    }
  });
}

test('given 업무 공간 없는 초대 사용자 when 코디를 열면 then 개인 비서로 대화하고 학원 도구는 0개', async ({ page }) => {
  // given
  const state = await open(page, { width: 390, personal: true, agentEngine: true,
    personalReply: 'Dear Ms. Kim,\nThank you for your message. I would be glad to help.' });
  const header = page.locator('.codi-bar');
  await expect(page.locator('#codiWorkCommand')).toHaveAttribute('placeholder', '코디에게 말하기');
  await expect(page.locator('#codiWorkCommand')).toBeEditable();
  // when
  await header.getByRole('button', { name: '메뉴 열기' }).click();
  // then: 학원 이름 줄·학원 도구 0개, 메뉴는 학원과 같은 네 줄(원장 결정 12-11). 친구 초대는 위쪽 「초대」 단추.
  await expect(page.locator('#codiWorkspace')).toBeHidden();
  await expect(page.locator('[data-academy-only]:visible')).toHaveCount(0);
  await expect(page.locator('#codiMenu a:visible')).toHaveCount(0);
  await expect(page.locator('#codiMenu button:visible')).toHaveText(['새 대화', '지난 대화', '비서방', '설정']);
  await expect(header.getByRole('button', { name: '초대', exact: true })).toBeVisible();
  await drawerSettled(page);
  await page.screenshot({ path: SHOTS + '/03-personal-drawer-390.png' });
  // when: 위쪽 초대 단추
  await page.locator('#codiMenuClose').click();
  await header.getByRole('button', { name: '초대', exact: true }).click();
  // then: 내 초대 링크는 받고, 학원용 주소록 찾기는 없다
  const sheet = page.locator('#codiInviteSheet');
  await expect(sheet.locator('#codiInviteLink')).toHaveValue(/\/i\/k7m2p9x4qa$/);
  await expect(sheet.getByRole('link', { name: '주소록에서 찾기' })).toBeHidden();
  const shown = await sheet.innerText();
  expect(shown).toContain('아는 분께 내 링크를');
  expect(shown).not.toContain('원장님');
  await page.screenshot({ path: SHOTS + '/05-personal-invite-390.png' });
  await sheet.locator('#codiInviteClose').click();
  await expect(page.locator('#codiAgentConnect')).toBeHidden();
  // when: 일반 대화
  await say(page, '영어 이메일 정중하게 고쳐줘');
  // then
  await expect.poll(() => state.calls.at(-1)?.message).toBe('영어 이메일 정중하게 고쳐줘');
  await expect(page.locator('#codiWorkLog')).toContainText('I would be glad to help.');
  await expect(page.locator('#codiWorkLog .codi-work-card')).toHaveCount(0);
  await page.screenshot({ path: SHOTS + '/04-personal-chat-390.png' });
});

test('given 후보 카드 when 원장이 맞다고 입력 then 보이는 카드 ID와 답을 함께 전송', async ({ page }) => {
  // given
  const state = await open(page);
  await say(page, '가나명 등원');
  const card = page.locator('[data-card]').last();
  await expect(card).toBeVisible();
  const id = await card.getAttribute('data-card');
  // when
  await say(page, '맞다');
  // then
  await expect.poll(() => state.calls.at(-1)).toMatchObject({ message: '맞다', replyToCardId: id });
});

test('given 조회 답변에 별표와 태그가 있을 때 when 표시 then 별표는 제거하고 태그는 글자로 유지', async ({ page }) => {
  // given
  await open(page);
  await page.route('**/api/dashboard/codi-agent/conversation', route => route.fulfill({
    json: { conversationId: 'f9cce18d-71cd-42c3-993a-67d3366c9ea9', cards: [],
      message: '**김○우** 학생의 마지막 출석은 **12월 4일(금요일)**입니다. <b>등원</b>' }
  }));
  // when
  await say(page, '진우 마지막으로 출석한 요일이 언제인지 확인');
  // then
  const bubble = page.locator('#codiWorkLog .codi-answer').last();
  await expect(bubble).toHaveText('김○우 학생의 마지막 출석은 12월 4일(금요일)입니다. <b>등원</b>');
  await expect(bubble.locator('b')).toHaveCount(0);
});
