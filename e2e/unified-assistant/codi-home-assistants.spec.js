const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

test.use({ isMobile: true, hasTouch: true });

// 코디 첫 화면 「연결할 수 있는 비서」(원장 2026-12-13): 잘하는 일·아쉬운 점 한 줄씩, 단추 하나(받기 · 비서방에 들이기 · 사용).
const entry = (id, name, extra) => ({ id, name, goodAt: name + '가 잘하는 일', weakAt: name + '의 아쉬운 점', connectHow: '비서방 링크로 이어져요',
  androidPackage: 'com.example.' + id, playUrl: 'https://play.google.com/store/apps/details?id=com.example.' + id, iosUrl: null,
  status: 'AVAILABLE', availableFrom: null, state: 'NONE', join: 'LINK', progress: null, ...extra });
const catalog = () => [entry('one', '비서 하나', { state: 'ACTIVE' }), entry('two', '비서 둘'), entry('three', '비서 셋'),
  entry('soon', '곧 비서', { status: 'COMING', androidPackage: null, playUrl: null, availableFrom: '2026-12-15' })];

test('given 빈 대화 when 390px 첫 화면을 열면 then 비서 카드가 두 줄과 단추 하나로 보이고 입력창을 밀어내지 않으며 말하면 접힌다', async ({ page }, testInfo) => {
  // given / when
  await open(page, { width: 390, menuInstalls: [], menuAssistants: { helper: false, assistants: catalog() } });
  await page.evaluate(() => { window.open = (url) => { window.__opened = url; return null; }; });

  // then
  const home = page.getByRole('group', { name: '연결할 수 있는 비서' });
  await expect(home).toBeVisible();
  const cards = home.locator('.codi-home-card');
  await expect(cards).toHaveCount(4);
  await expect(cards.nth(0)).toContainText('비서 하나가 잘하는 일');
  await expect(cards.nth(0)).toContainText('비서 하나의 아쉬운 점');
  await expect(cards.nth(0)).toContainText('비서방에 있어요');
  await expect(home.getByRole('button', { name: '비서 하나 사용' })).toBeVisible();
  await expect(home.getByRole('button', { name: '비서 둘 받기' })).toBeVisible();
  await expect(cards.nth(3)).toContainText('12월 15일부터');
  await expect(cards.nth(3).getByRole('button')).toHaveCount(0);
  await expect(home.getByRole('link')).toHaveCount(0);
  await expect(home).not.toContainText(/https?:|\/r\/|MCP|undefined|null/);
  for (const button of await home.getByRole('button').all()) expect((await button.boundingBox()).height).toBeGreaterThanOrEqual(44);
  const input = page.getByRole('textbox', { name: '학원 업무 메시지', exact: true });
  await expect(input).toBeInViewport({ ratio: 1 });
  const list = (await home.locator('#codiHomeAssistantList').boundingBox()), form = await page.locator('#codiWorkForm').boundingBox();
  expect(list.y + list.height).toBeLessThanOrEqual(form.y);
  for (const area of [page.locator('#codiChat'), page.locator('html')])
    expect(await area.evaluate(el => el.scrollWidth - el.clientWidth)).toBeLessThanOrEqual(0);
  await testInfo.attach('home-assistants-390', { body: await page.screenshot(), contentType: 'image/png' });

  // when: 웹에서 「받기」 → then 스토어 주소를 연다
  await home.getByRole('button', { name: '비서 둘 받기' }).click();
  await expect.poll(() => page.evaluate(() => window.__opened)).toBe('https://play.google.com/store/apps/details?id=com.example.two');
  await expect(home.locator('[data-home-note=two]')).toContainText('설치를 누르면 코디가 이어서 연결해요');

  // when: 접으면 then 카드가 숨고 제목 한 줄만
  await home.locator('summary').click();
  await expect(cards.first()).toBeHidden();
  await home.locator('summary').click();
  await expect(cards.first()).toBeVisible();

  // when: 웹에서 비서방에 있는 비서 「사용」 → then 비서방을 연다
  await home.getByRole('button', { name: '비서 하나 사용' }).click();
  await expect(page.getByRole('dialog', { name: '비서방' })).toBeVisible();
  await page.keyboard.press('Escape');

  // when: 말을 하면 then 첫 화면 목록이 접혀 대화를 가리지 않는다
  await say(page, '오늘 할 일 알려 줘');
  await expect(home).toBeHidden();
});

test('given 코디 앱·도우미 없음 when 「받기」 뒤 설치하고 돌아오면 then Play 화면을 열고 비서방 초대를 이어 가며 단추가 바뀐다', async ({ page }) => {
  // given: 코디 앱(안드로이드) 플러그인 흉내 — two는 설치 안 됨, three는 설치됨
  await page.addInitScript(() => {
    const installed = { 'com.example.one': true, 'com.example.two': false, 'com.example.three': true };
    window.__codiStore = []; window.__codiInvites = []; window.__codiOpened = [];
    window.Capacitor = { isNativePlatform: () => true, isPluginAvailable: name => name === 'CodiAssistants', Plugins: { CodiAssistants: {
      status: async ({ packages }) => ({ installed: Object.fromEntries(packages.filter(p => p in installed).map(p => [p, installed[p]])) }),
      openStore: async ({ pkg }) => { window.__codiStore.push(pkg); installed[pkg] = true; },
      openApp: async ({ pkg }) => { window.__codiOpened.push(pkg); },
      invite: async payload => { window.__codiInvites.push(payload.pkg); return { route: 'SHARE' }; } } } };
  });
  const installs = [];
  await open(page, { width: 390, menuInstalls: installs, menuAssistants: { helper: false, assistants: catalog() } });
  for (const id of ['two', 'three'])
    await page.route('**/assistant-catalog/' + id + '/invite', route => route.fulfill({ json: { room: { roomId: 3, title: '내 비서방' },
      assistantId: id, assistantName: id, join: 'LINK', shareText: '초대 한 줄', androidPackage: 'com.example.' + id, helper: false } }));
  const home = page.getByRole('group', { name: '연결할 수 있는 비서' });
  await expect(home.getByRole('button', { name: '비서 하나 사용' })).toBeVisible();
  await expect(home.getByRole('button', { name: '비서 셋 비서방에 들이기' })).toBeVisible();
  await expect(home.locator('[data-assistant=three]')).toContainText('설치됨');

  // when: 설치된 비서 「사용」 → then 그 앱을 연다
  await home.getByRole('button', { name: '비서 하나 사용' }).click();
  await expect.poll(() => page.evaluate(() => window.__codiOpened)).toEqual(['com.example.one']);

  // when: 설치 안 된 비서 「받기」
  await home.getByRole('button', { name: '비서 둘 받기' }).click();

  // then: Play 상세 화면을 열고 한 줄 안내
  expect(installs).toEqual(['two']);
  await expect.poll(() => page.evaluate(() => window.__codiStore)).toEqual(['com.example.two']);
  await expect(home.locator('[data-home-note=two]')).toContainText('설치를 누르면 코디가 이어서 연결해요');

  // when: 설치하고 코디로 돌아오면
  await page.evaluate(() => document.dispatchEvent(new Event('resume')));

  // then: 비서방 초대가 이어지고 그 카드 단추는 「비서방에 들이기」(다시 보내기)
  await expect.poll(() => page.evaluate(() => window.__codiInvites)).toEqual(['com.example.two']);
  await expect(home.locator('[data-home-note=two]')).toContainText('내 비서방」에 부를 준비가 됐어요');
  await expect(home.getByRole('button', { name: '비서 둘 비서방에 들이기' })).toBeVisible();

  // when: 설치된 비서 「비서방에 들이기」 → then 같은 초대 흐름
  await home.getByRole('button', { name: '비서 셋 비서방에 들이기' }).click();
  await expect.poll(() => page.evaluate(() => window.__codiInvites)).toEqual(['com.example.two', 'com.example.three']);
});

test('given 웹·코디 도우미 연결 when 「받기」 then 이 컴퓨터에 스토어를 열지 않고 휴대폰 진행 한 줄을 보이며 설치가 끝나면 초대를 이어 간다', async ({ page }) => {
  // given
  const installs = [], invites = [];
  await open(page, { width: 390, menuInstalls: installs, menuAssistants: { helper: true, assistants: catalog() },
    menuInstallPlan: { route: 'HELPER', marketUrl: 'market://details?id=com.example.two', playUrl: null,
      note: '코디가 설치를 눌러요. 안 되면 「설치」를 한 번 눌러 주세요.' } });
  await page.evaluate(() => { window.__opened = []; window.open = url => { window.__opened.push(url); return null; }; });
  let stage = 0;
  const progress = [{ stage: 'INSTALLING', text: '코디가 Play 스토어에서 「설치」를 누르는 중이에요.' },
    { stage: 'INSTALLED', text: '비서 둘 설치를 마쳤어요. 비서방에 들이는 중이에요.' }];
  await page.route('**/assistant-catalog/mine', route => {
    const now = progress[Math.min(stage++, progress.length - 1)];
    return route.fulfill({ json: { helper: true, assistants: catalog().map(a => a.id === 'two' ? { ...a, progress: now } : a) } });
  });
  await page.route('**/assistant-catalog/two/invite', route => {
    invites.push('two');
    return route.fulfill({ json: { room: { roomId: 3, title: '내 비서방' }, assistantId: 'two', assistantName: '비서 둘', join: 'LINK',
      shareText: '초대 한 줄', androidPackage: 'com.example.two', helper: true } });
  });
  await page.evaluate(() => { window.navigator.share = async () => { window.__shared = true; }; });
  const home = page.getByRole('group', { name: '연결할 수 있는 비서' });
  stage = 0;

  // when
  await home.getByRole('button', { name: '비서 둘 받기' }).click();

  // then: 휴대폰이 Play 화면을 연다(이 컴퓨터에는 열지 않음) → 진행 한 줄 → 설치가 끝나면 초대(도우미가 보내기까지)
  expect(installs).toEqual(['two']);
  const note = home.locator('[data-home-note=two]');
  await expect(note).toContainText('코디가 설치를 눌러요');
  await expect(note).toContainText('「설치」를 누르는 중이에요', { timeout: 10000 });
  await expect.poll(() => invites, { timeout: 15000 }).toEqual(['two']);
  await expect(note).toContainText('보내기까지 눌러요');
  expect(await page.evaluate(() => window.__opened)).toEqual([]);
  expect(await page.evaluate(() => window.__shared || false)).toBe(false);
});
