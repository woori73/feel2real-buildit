const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

test.use({ isMobile: true, hasTouch: true });

// 메뉴는 네 줄만(원장 2026-12-11). 기능 목록·링크는 두지 않는다.
const ROWS = ['새 대화', '지난 대화', '비서방', '설정'];

for (const width of [360, 390]) {
  for (const scale of [100, 130, 150, 200]) {
    test(`given ${width}px 글자 ${scale}% when 왼쪽 메뉴 버튼을 누르면 then 서랍의 네 줄이 같은 높이로 스크롤 없이 보인다`, async ({ page }, testInfo) => {
      // given
      await open(page, { width, academyName: '코디 검증용 학원' });
      await page.evaluate(scale => { document.documentElement.style.webkitTextSizeAdjust = scale + '%'; }, scale);
      const menuButton = page.getByRole('button', { name: '메뉴 열기' });
      const invite = page.getByRole('button', { name: '초대' });
      for (const button of [menuButton, invite]) {
        await expect(button).toBeInViewport({ ratio: 1 });
        expect((await button.boundingBox()).height).toBeGreaterThanOrEqual(44);
      }

      // when
      await menuButton.tap();

      // then
      const nav = page.getByRole('dialog', { name: '코디 메뉴' }).getByRole('navigation', { name: '메뉴' });
      const rows = nav.getByRole('button');
      await expect(rows).toHaveText(ROWS);
      await expect(nav.getByRole('link')).toHaveCount(0);
      await expect(menuButton).toHaveAttribute('aria-expanded', 'true');
      const heights = [];
      for (const row of await rows.all()) {
        await expect(row).toBeInViewport({ ratio: 1 });
        heights.push(Math.round((await row.boundingBox()).height));
        expect(await row.evaluate(el => getComputedStyle(el).textDecorationLine)).toBe('none');
      }
      expect(Math.min(...heights)).toBeGreaterThanOrEqual(44);
      if (scale === 100) expect(new Set(heights).size).toBe(1);
      for (const area of [nav, page.locator('#codiChat'), page.locator('html')]) {
        expect(await area.evaluate(el => el.scrollWidth - el.clientWidth)).toBeLessThanOrEqual(0);
      }
      await testInfo.attach(`drawer-${width}-${scale}`, { body: await page.screenshot(), contentType: 'image/png' });
    });
  }
}

test('given 권장 비서 목록 when 메뉴를 열면 then 비서방 바로 아래 작은 줄에 활동 표시가 보이고 링크가 없다', async ({ page }, testInfo) => {
  // given
  const installs = [];
  const assistant = (id, name, extra) => ({ id, name, goodAt: name + '가 잘하는 일', androidPackage: 'com.example.' + id,
    playUrl: null, iosUrl: null, status: 'AVAILABLE', availableFrom: null, state: 'NONE', ...extra });
  await open(page, { width: 390, menuInstalls: installs, menuAssistants: { helper: false, assistants: [
    assistant('one', '비서 하나', { state: 'ACTIVE' }), assistant('two', '비서 둘'),
    assistant('soon', '비서 셋', { status: 'COMING', androidPackage: null, availableFrom: '2026-12-15' })] } });
  await page.evaluate(() => { window.open = () => null; });

  // when
  await page.getByRole('button', { name: '메뉴 열기' }).tap();

  // then
  const nav = page.getByRole('dialog', { name: '코디 메뉴' }).getByRole('navigation', { name: '메뉴' });
  await expect(nav.locator(':scope > button')).toHaveText(ROWS);
  const list = nav.getByRole('list', { name: '권장 비서' });
  await expect(list).toBeVisible();
  expect(await nav.evaluate(el => el.querySelector('#codiRoomOpen').nextElementSibling.id)).toBe('codiMenuAssistants');
  const rows = list.locator('.codi-assist-row');
  await expect(rows).toHaveCount(3);
  await expect(rows.nth(0)).toContainText('활동 중');
  await expect(rows.nth(1)).not.toContainText(/활동 중|사용/);
  await expect(rows.nth(2)).toContainText('곧');
  await expect(rows.nth(2)).toBeDisabled();
  await expect(nav.getByRole('link')).toHaveCount(0);
  await expect(list).not.toContainText(/\/|http|MCP/);
  for (const area of [nav, page.locator('html')]) expect(await area.evaluate(el => el.scrollWidth - el.clientWidth)).toBeLessThanOrEqual(0);
  await testInfo.attach('menu-assistants-390', { body: await page.screenshot(), contentType: 'image/png' });

  // when: 웹에서는 설치 여부를 모르므로 then 설치·초대 단추가 있는 비서 모으기 화면을 연다
  await rows.nth(1).click();
  await expect(page.getByRole('dialog', { name: '비서 모으기' })).toBeVisible();
  expect(installs).toEqual([]);
  await page.getByRole('button', { name: '비서 모으기 닫기' }).click();
  await page.getByRole('button', { name: '메뉴 열기' }).click();

  // when: 활동 중인 비서를 누르면 then 비서방이 열린다
  await rows.nth(0).click();
  await expect(page.getByRole('dialog', { name: '비서방' })).toBeVisible();
});

test('given 코디 앱에서 설치 안 된 비서 when 누르고 설치 뒤 돌아오면 then 스토어를 열고 「사용」으로 바뀌어 초대가 이어진다', async ({ page }) => {
  // given: 코디 앱(안드로이드) 플러그인 흉내 — two는 설치 안 됨, 스토어를 열면 설치된 것으로 바뀐다
  await page.addInitScript(() => {
    const installed = { 'com.example.one': true, 'com.example.two': false };
    window.__codiStore = []; window.__codiInvites = [];
    const plugin = {
      status: async ({ packages }) => ({ installed: Object.fromEntries(packages.filter(p => p in installed).map(p => [p, installed[p]])) }),
      openStore: async ({ pkg }) => { window.__codiStore.push(pkg); installed[pkg] = true; },
      invite: async payload => { window.__codiInvites.push(payload.pkg); return { route: 'SHARE' }; },
    };
    window.Capacitor = { isNativePlatform: () => true, isPluginAvailable: name => name === 'CodiAssistants',
      Plugins: { CodiAssistants: plugin } };
  });
  const installs = [];
  const assistant = (id, name, extra) => ({ id, name, goodAt: name + '가 잘하는 일', androidPackage: 'com.example.' + id,
    playUrl: null, iosUrl: null, status: 'AVAILABLE', availableFrom: null, state: 'NONE', ...extra });
  await open(page, { width: 390, menuInstalls: installs, menuAssistants: { helper: false, assistants: [
    assistant('one', '비서 하나'), assistant('two', '비서 둘')] } });
  await page.route('**/assistant-catalog/two/invite', route => route.fulfill({ json: { room: { roomId: 3, title: '내 비서방' },
    assistantId: 'two', assistantName: '비서 둘', join: 'LINK', shareText: '초대 한 줄', androidPackage: 'com.example.two' } }));
  await page.getByRole('button', { name: '메뉴 열기' }).tap();
  const rows = page.getByRole('list', { name: '권장 비서' }).locator('.codi-assist-row');
  await expect(rows.nth(0)).toContainText('사용');
  await expect(rows.nth(1)).not.toContainText('사용');

  // when: 설치 안 된 비서를 누르면
  await rows.nth(1).click();

  // then: 설치 길을 묻고 스토어를 열고 한 줄 안내
  await expect(page.getByText('설치를 누르면 코디가 이어서 연결해요')).toBeVisible();
  expect(installs).toEqual(['two']);
  expect(await page.evaluate(() => window.__codiStore)).toEqual(['com.example.two']);

  // when: 스토어에서 설치하고 코디로 돌아오면
  await page.evaluate(() => document.dispatchEvent(new Event('resume')));

  // then: 「사용」으로 바뀌고 비서방 초대가 이어진다(돌아오면 서랍은 닫혀 있을 수 있어 글로 확인)
  await expect(page.locator('#codiMenuAssistants [data-assistant=two]')).toContainText('사용');
  await expect.poll(() => page.evaluate(() => window.__codiInvites)).toEqual(['com.example.two']);
  await expect(page.locator('#codiMenuAssistants [data-note=two]')).toContainText('내 비서방」에 부를 준비가 됐어요');
});

test('given 열린 서랍 when 닫기·바깥·Esc then 닫히고 메뉴 버튼으로 초점이 돌아온다', async ({ page }) => {
  // given
  await open(page, { width: 390 });
  const menuButton = page.getByRole('button', { name: '메뉴 열기' });
  const drawer = page.getByRole('dialog', { name: '코디 메뉴' });
  // when / then: 닫기 버튼
  await menuButton.click(); await expect(drawer).toBeVisible();
  await page.getByRole('button', { name: '메뉴 닫기' }).click();
  await expect(drawer).toBeHidden(); await expect(menuButton).toBeFocused();
  await expect(menuButton).toHaveAttribute('aria-expanded', 'false');
  // when / then: 서랍 바깥(오른쪽 어두운 곳)
  await menuButton.click(); await expect(drawer).toBeVisible();
  await page.mouse.click(380, 400);
  await expect(drawer).toBeHidden();
  // when / then: Esc
  await menuButton.click(); await expect(drawer).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(drawer).toBeHidden(); await expect(menuButton).toBeFocused();
});

test('given 설정 when 390px에서 열면 then 비서·목소리·고급만 같은 줄 모양으로 보이고 답변 AI는 자동·Claude·ChatGPT 세 단추', async ({ page }, testInfo) => {
  // given
  await open(page, { width: 390 });
  await page.getByRole('button', { name: '메뉴 열기' }).click();
  // when
  await page.getByRole('navigation', { name: '메뉴' }).getByRole('button', { name: '설정' }).click();
  // then
  const sheet = page.getByRole('dialog', { name: '설정' });
  await expect(sheet).toBeVisible();
  await expect(page.getByRole('dialog', { name: '코디 메뉴' })).toBeHidden();
  await expect(sheet.getByRole('link')).toHaveCount(0);
  await expect(sheet.getByRole('button', { name: /코디 목소리 바꾸기/ })).toHaveText('목소리여성');
  await expect(sheet).not.toContainText(/코디 금고|연락처|받은 자료|세팅|둘러보기|고급 설정/);
  await sheet.locator('#codiAdvanced > summary').click();
  await expect(sheet.getByText('보통은 건드리지 않아도 돼요')).toBeVisible();
  const choices = sheet.getByRole('radiogroup', { name: /답변 AI/ }).getByRole('radio');
  await expect(choices).toHaveText(['자동', 'Claude', 'ChatGPT']);
  await expect(choices.first()).toHaveAttribute('aria-checked', 'true');
  // when: Claude를 고르면 then 숨은 선택 상자도 같이 바뀐다
  await choices.nth(1).click();
  await expect(choices.nth(1)).toHaveAttribute('aria-checked', 'true');
  expect(await page.locator('#codiBrain').inputValue()).toBe('claude');
  expect(await sheet.evaluate(el => el.scrollWidth - el.clientWidth)).toBeLessThanOrEqual(0);
  await testInfo.attach('settings-390', { body: await page.screenshot(), contentType: 'image/png' });
  // when: 닫기
  await sheet.getByRole('button', { name: '설정 닫기' }).click();
  await expect(sheet).toBeHidden();
});

test('given 코디가 화면 카드로 답 when 「비서방 열기」를 누르면 then 주소 글 없이 그 자리에서 비서방이 열린다', async ({ page }) => {
  // given
  await open(page, { width: 390, phoneCard: { id: 'screen-room', type: 'SCREEN', summary: '비서방 열기',
    choices: [{ id: 'room', label: '비서방 열기' }], status: 'screen', undoable: false } });
  await say(page, '비서방 열어줘');
  const card = page.locator('.codi-screen-card');
  await expect(card.getByRole('button')).toHaveText('비서방 열기');
  await expect(card).not.toContainText('/');
  // when
  await card.getByRole('button', { name: '비서방 열기' }).click();
  // then
  await expect(page.getByRole('dialog', { name: '비서방' })).toBeVisible();
});

test('given 모르는 화면 키 when 카드를 그리면 then 단추를 만들지 않는다', async ({ page }) => {
  // given / when
  await open(page, { width: 390, phoneCard: { id: 'screen-x', type: 'SCREEN', summary: '열기',
    choices: [{ id: 'https://example.com', label: '열기' }], status: 'screen', undoable: false } });
  await say(page, '이상한 화면 열어줘');
  await expect(page.locator('#codiWorkLog article.codi-answer[data-complete]').last()).toBeVisible();
  // then
  await expect(page.locator('.codi-screen-card')).toHaveCount(0);
});

test('given 대화가 있는 화면 when 메뉴의 새 대화 then 화면을 비우고 첫 화면 추천을 다시 보인다', async ({ page }) => {
  // given
  await open(page, { width: 390 });
  await say(page, '민수 결석했어');
  await expect(page.locator('#codiWorkLog .codi-question')).toHaveCount(1);
  // when
  await page.getByRole('button', { name: '메뉴 열기' }).click();
  await page.getByRole('navigation', { name: '메뉴' }).getByRole('button', { name: '새 대화' }).click();
  // then
  await expect(page.locator('#codiWorkLog .codi-question')).toHaveCount(0);
  await expect(page.getByRole('dialog', { name: '코디 메뉴' })).toBeHidden();
  await expect(page.getByRole('group', { name: '다음 지시 추천' }).getByRole('button')).toHaveCount(3);
  await expect(page.getByRole('button', { name: '회의 녹음해서 정리' })).toBeVisible();
});

test('given 메뉴의 새 대화 when 첫 요청을 보내면 then 그 요청에만 newChat 표시가 붙는다', async ({ page }) => {
  // given: 서버 대화는 하나로 이어지므로, 새 대화 뒤 첫 요청이 새 일이라는 것을 모델이 알게 한다(2026-12-11 「[코디 위임] NO」)
  const state = await open(page, { width: 390 });
  await say(page, '민수 결석했어');
  await page.getByRole('button', { name: '메뉴 열기' }).click();
  await page.getByRole('navigation', { name: '메뉴' }).getByRole('button', { name: '새 대화' }).click();
  // when
  await say(page, '오늘 수업 정리해 줘');
  await say(page, '고마워');
  // then
  const sent = state.calls.filter(call => call.message);
  expect(sent.map(call => call.message)).toEqual(['민수 결석했어', '오늘 수업 정리해 줘', '고마워']);
  expect(sent.map(call => call.newChat === true)).toEqual([false, true, false]);
});

test('given 카카오 키 when 초대 화면에서 카카오톡으로 보내기 then 나만의 초대 링크를 공유 창에 넘긴다', async ({ page }) => {
  // given
  await open(page, { width: 390 });
  await page.evaluate(() => {
    document.body.dataset.kakaoKey = 'test-key';
    window.sent = [];
    window.Kakao = { isInitialized: () => false, init: key => { window.initKey = key; }, Share: { sendDefault: arg => window.sent.push(arg) } };
  });
  await page.getByRole('button', { name: '초대' }).click();
  const sheet = page.getByRole('dialog', { name: '코디 초대하기' });
  await expect(sheet.getByRole('textbox', { name: '내 초대 링크' })).toHaveValue('http://localhost:8080/i/k7m2p9x4qa');
  // when
  await sheet.getByRole('button', { name: '카카오톡으로 보내기' }).click();
  // then
  const sent = await page.evaluate(() => ({ key: window.initKey, arg: window.sent[0] }));
  expect(sent.key).toBe('test-key');
  expect(sent.arg.objectType).toBe('text');
  expect(sent.arg.text).toContain('코디');
  expect(sent.arg.link.mobileWebUrl).toBe('http://localhost:8080/i/k7m2p9x4qa');
  await expect(sheet.locator('#codiInviteJoined')).toHaveText('카카오톡에서 초대할 친구를 고르세요.');
});

test('given 카카오 키·공유 창 없음 when 링크 복사 then 나만의 초대 링크를 복사한다', async ({ page, context }) => {
  // given
  await context.grantPermissions(['clipboard-read', 'clipboard-write'], { origin: 'http://localhost:8080' });
  await open(page, { width: 390 });
  await page.evaluate(() => { delete document.body.dataset.kakaoKey; delete window.Kakao; Object.defineProperty(navigator, 'share', { value: undefined }); });
  await page.getByRole('button', { name: '초대' }).click();
  const sheet = page.getByRole('dialog', { name: '코디 초대하기' });
  await expect(sheet.getByRole('textbox', { name: '내 초대 링크' })).toHaveValue(/\/i\/k7m2p9x4qa$/);
  // when
  await sheet.getByRole('button', { name: '휴대폰 공유' }).click();
  // then: 공유 창이 없으면 복사로 넘어간다
  await expect(sheet.locator('#codiInviteJoined')).toHaveText('링크를 복사했어요. 카카오톡·문자에 붙여 넣으세요.');
  expect(await page.evaluate(() => navigator.clipboard.readText())).toBe('http://localhost:8080/i/k7m2p9x4qa');
});

test('given 내 링크로 3명 가입 when 390px에서 초대 화면을 열면 then 숫자만 보이고 주소록 찾기로 갈 수 있다', async ({ page }, testInfo) => {
  // given
  await open(page, { width: 390, joined: 3 });
  // when
  await page.getByRole('button', { name: '초대' }).click();
  // then
  const sheet = page.getByRole('dialog', { name: '코디 초대하기' });
  await expect(sheet.locator('#codiInviteJoined')).toHaveText('내 링크로 3명이 가입했어요.');
  await expect(sheet.getByRole('link', { name: '주소록에서 찾기' })).toHaveAttribute('href', '/codi/contacts');
  for (const name of ['링크 복사', '카카오톡으로 보내기', '휴대폰 공유']) await expect(sheet.getByRole('button', { name })).toBeInViewport();
  await expect(sheet).not.toContainText(/보상|포인트|무료/);
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0);
  await page.screenshot({ path: require('node:path').resolve(__dirname, '../../docs/verification/codi-invite-link-20261208/01-invite-390.png') });
  // when / then: 닫으면 초대 버튼으로 돌아온다
  await sheet.getByRole('button', { name: '초대 닫기' }).click();
  await expect(sheet).toBeHidden();
  await expect(page.getByRole('button', { name: '초대' })).toBeFocused();
});
