const { test, expect } = require('@playwright/test');
const fs = require('fs');
const path = require('path');

// 예비고1 디지털 영어 모의고사 채점 결과 — 틀린 문항 칩 → 문항 상세(2026-12-12).
// 로컬 앱 + dev-seed 가명 학생(student)만 쓴다. 응시는 브라우저 세션의 내 응시다.
// 흐름: API로 6부 1회·3부 어법·4부 어휘를 일부 틀리고 일부 비워 끝낸다 → 화면에서 결과를 열어
//   칩(오답 번호마다, 무응답 묶음) → 문항 카드(내 답 ✘·정답 ✔·해설) → 다음 틀린 문항 → 결과로 돌아가기.
const base = process.env.F2R_E2E_BASE_URL || 'http://localhost:8080';
const origin = { Origin: base };
const SHOTS = process.env.PRE_HIGH_REVIEW_SHOTS || '';
const RES = path.resolve(__dirname, '../../src/main/resources');
test.describe.configure({ mode: 'serial' });
test.setTimeout(180000);

async function ok(res) {
  expect(res.ok(), await res.text()).toBeTruthy();
  const t = await res.text();
  return t ? JSON.parse(t) : null;
}
// 응시 API의 number·choice는 숫자 칸이라 늘 보낸다(화면 스크립트와 같다).
const act = async (req, api, body) => ok(await req.post(api, { data: { number: 0, choice: 0, ...body }, headers: origin }));
const login = async page => ok(await page.request.post('/api/auth/login', { data: { loginId: 'student', password: 'admin1234' }, headers: origin }));
const noHorizontalScroll = page => page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);

/** 6부 1회: 18~20번 오답, 21~23번 무응답, 나머지 정답. 어휘 47번 오답, 48~50번 무응답(5초씩 지나감). */
async function finishPart6(req) {
  const api = '/api/naesintest/pre-high/part6/1';
  const round = JSON.parse(fs.readFileSync(path.join(RES, 'prehigh-part6/r01/round.json'), 'utf8'));
  let s = await act(req, api, { action: 'start' });
  if (s.phase === 'REVIEW') s = await act(req, api, { action: 'restart', attempt: s.id });
  const id = s.id;
  for (let i = 0; i < 28; i++) {
    if (i >= 3 && i <= 5) continue;
    const answer = round.reading[i].answer;
    await act(req, api, { action: 'read-answer', attempt: id, number: i + 1, choice: i < 3 ? answer % 5 + 1 : answer });
  }
  await act(req, api, { action: 'reading-done', attempt: id });
  await act(req, api, { action: 'words-start', attempt: id });
  for (let n = 1; n <= 47; n++) {
    const answer = round.words[n - 1].answer;
    await act(req, api, { action: 'word-answer', attempt: id, number: n, choice: n === 47 ? answer % 5 + 1 : answer });
  }
  let last = null;
  for (let tries = 0; tries < 30; tries++) {
    await new Promise(r => setTimeout(r, 1000));
    last = await act(req, api, { action: 'state', attempt: id });
    if (last.phase === 'REVIEW') break;
  }
  expect(last.phase).toBe('REVIEW');
}

test('given 6부 1회를 일부 틀리고 비운 응시 when 결과에서 칩을 누르면 then 그 문항 상세(지문 그림·내 답 ✘·정답 ✔·해설)로 가고 다음 틀린 문항·결과로 돌아가기가 된다 (1280px)', async ({ page }) => {
  // given
  await page.setViewportSize({ width: 1280, height: 900 });
  await login(page);
  await finishPart6(page.request);
  // 해설이 빈 문항은 「해설 준비 중」(18번 해설만 화면 응답에서 비운다)
  await page.route('**/api/naesintest/pre-high/part6/1', async route => {
    const response = await route.fetch();
    const json = await response.json();
    if (json.readingResults) json.readingResults[0].explanation = '';
    await route.fulfill({ response, json });
  });
  await page.goto('/naesintest/pre-high/part6/1');
  await page.locator('[data-action="start"]:not([data-untimed])').click();
  // when
  const chips = page.locator('.ph-rv-chips');
  await expect(chips).toBeVisible();
  if (SHOTS) await page.screenshot({ path: SHOTS + '/part6-result-1280.png' });
  await chips.locator('[data-ec-jump="r3"]').click();
  // then
  const card = page.locator('[data-qid="r3"]');
  await expect(card).toHaveClass(/ec-focus/);
  await expect(card.locator('.ph-rv-yours')).toContainText('✘ 내 답');
  await expect(card.locator('.ph-rv-key')).toContainText('✔ 정답');
  await expect(card.locator('.ph-explanation')).toBeVisible();
  await expect(card.locator('img.nt-img')).toHaveCount(1);
  await expect(card.locator('.ec-tag-wrong')).toHaveText('오답');
  await expect(page.locator('#ec-bar')).toContainText('20번');
  if (SHOTS) await page.screenshot({ path: SHOTS + '/part6-detail-1280.png' });
  // 칩: 오답은 번호마다, 무응답은 묶음
  await expect(chips.locator('.ec-chip:not(.is-blank)').filter({ hasText: /^18$/ })).toHaveCount(1);
  await expect(chips.locator('.ec-chip.is-blank')).toHaveText(['21–23', '48–50']);
  await expect(chips.locator('[data-ec-jump="w47"]')).toHaveText('47');
  // 다음 틀린 문항 → 21번(무응답)
  await page.locator('#ec-bar [data-ec-step="1"]').click();
  const blank = page.locator('[data-qid="r4"]');
  await expect(blank).toHaveClass(/ec-focus/);
  await expect(blank.locator('.ph-rv-yours.is-blank')).toContainText('무응답');
  // 번호를 누르면 그 문항만 보이는 오답 문항 페이지(#1852) — 칩은 결과 화면에 있으므로 먼저 결과로 돌아간다
  await expect(page.locator('.ec-one-nav')).toContainText('21번');
  await page.locator('.ec-one-nav [data-ec-one-back]').click();
  await expect(page.locator('.ec-one-nav')).toHaveCount(0);
  // 해설이 없으면 빈칸 대신 「해설 준비 중」
  await page.locator('[data-ec-jump="r1"]').click();
  await expect(page.locator('[data-qid="r1"] .ph-rv-pending')).toHaveText('해설 준비 중');
  // 결과로 돌아가기
  await page.locator('[data-qid="r1"] [data-ph-back]').click();
  await expect(page.locator('#ph-rv-top')).toBeInViewport();
  // 처음 보기는 「틀린 문항만」(1~7부 공통) → 맞힌 24번 카드는 숨고, 「전체 문항」에서 보인다
  await expect(page.locator('#ec-bar [data-ec-filter="wrong"]')).toHaveAttribute('aria-pressed', 'true');
  await expect(page.locator('[data-qid="r7"]')).toBeHidden();
  await expect(page.locator('[data-qid="r3"]')).toBeVisible();
  await page.locator('#ec-bar [data-ec-filter="all"]').click();
  await expect(page.locator('[data-qid="r7"]')).toBeVisible();
  await page.locator('#ec-bar [data-ec-filter="wrong"]').click();
  await expect(page.locator('[data-qid="r7"]')).toBeHidden();
  expect(await noHorizontalScroll(page)).toBeTruthy();
});

test('given 같은 방식의 응시(새 브라우저 세션) when 390px 휴대폰에서 ?q=19로 열면 then 19번 상세로 바로 가고 가로 스크롤이 없다', async ({ page }) => {
  // given — 응시는 세션에 있으므로 새 브라우저에서 다시 끝낸다
  await page.setViewportSize({ width: 390, height: 844 });
  await login(page);
  await finishPart6(page.request);
  // when
  await page.goto('/naesintest/pre-high/part6/1?q=19');
  await page.locator('[data-action="start"]:not([data-untimed])').click();
  // then
  const card = page.locator('[data-qid="r2"]');
  // 결과(문항 그림 포함)를 처음 그리는 데 CI에서 5초를 넘길 때가 있다
  await expect(card).toHaveClass(/ec-focus/, { timeout: 20000 });
  await expect(card).toBeInViewport();
  await expect(page.locator('#ec-bar')).toContainText('19번');
  expect(await noHorizontalScroll(page)).toBeTruthy();
  if (SHOTS) await page.screenshot({ path: SHOTS + '/part6-detail-390.png' });
  await page.locator('[data-ec-jump="w47"]').click();
  const word = page.locator('[data-qid="w47"]');
  await expect(word.locator('.ph-rv-choices li.is-yours')).toHaveCount(1);
  await expect(word.locator('.ph-rv-choices li.is-key')).toHaveCount(1);
  await expect(word.locator('.ph-explanation')).toContainText('단어 뜻');
  expect(await noHorizontalScroll(page)).toBeTruthy();
});

test('given 어법(3부)·어휘(4부) 응시 when 결과에서 오답 칩을 누르면 then 글 보기에 내 답 ✘·정답 ✔·해설이 보인다 (390px)', async ({ page }) => {
  // given
  await page.setViewportSize({ width: 390, height: 844 });
  await login(page);
  const grammarApi = '/api/naesintest/pre-high/grammar/1-1';
  let g = await act(page.request, grammarApi, { action: 'start' });
  if (!g.item) g = await act(page.request, grammarApi, { action: 'restart', attempt: g.id });
  while (g.item) g = await act(page.request, grammarApi, { action: 'answer', attempt: g.id, number: g.item.number, choice: 1 });
  const vocabApi = '/api/naesintest/pre-high/part4/1';
  let v = await act(page.request, vocabApi, { action: 'start' });
  if (!v.item) v = await act(page.request, vocabApi, { action: 'restart', attempt: v.id });
  while (v.item) v = await act(page.request, vocabApi, { action: 'answer', attempt: v.id, number: v.item.number, choice: 1 });
  // when
  await page.goto('/naesintest/pre-high/grammar/1-1');
  await page.locator('[data-action="start"]:not([data-untimed])').click();
  const firstWrong = page.locator('.ph-rv-chips .ec-chip').first();
  await firstWrong.click();
  // then
  const card = page.locator('.ph-rv-item.ec-focus');
  await expect(card.locator('.ph-rv-choices li.is-yours .ph-rv-mark')).toHaveText('✘ 내 답');
  await expect(card.locator('.ph-rv-choices li.is-key .ph-rv-mark')).toHaveText('✔ 정답');
  await expect(card.locator('.ph-explanation')).toContainText('어법 원리');
  expect(await noHorizontalScroll(page)).toBeTruthy();
  if (SHOTS) await page.screenshot({ path: SHOTS + '/grammar-detail-390.png' });

  await page.goto('/naesintest/pre-high/part4/1');
  await page.locator('[data-action="start"]:not([data-untimed])').click();
  await page.locator('.ph-rv-chips .ec-chip').first().click();
  const vcard = page.locator('.ph-rv-item.ec-focus');
  await expect(vcard.locator('.ph-rv-yours')).toContainText('✘ 내 답');
  await expect(vcard.locator('.ph-rv-key')).toContainText('✔ 정답');
  await expect(vcard.locator('.ph-explanation')).toContainText('뜻');
  await expect(page.locator('#ec-bar [data-ec-filter="wrong"]')).toHaveAttribute('aria-pressed', 'true');
  expect(await noHorizontalScroll(page)).toBeTruthy();
  if (SHOTS) await page.screenshot({ path: SHOTS + '/vocabulary-detail-390.png' });
});
