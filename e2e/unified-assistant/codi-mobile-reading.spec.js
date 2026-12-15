const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

// 원장 실사용(2026-12-11, 안드로이드 코디 앱 ~412px): 긴 적중 분석 답의 표가 눌려 읽기 어렵고,
// 다른 앱에 갔다 오면 대화가 맨 위로 가 있고, 답 끝 「제작 현황」 카드(초록 막대 두 개 · 제목 반복 · 「완료」)를 알아볼 수 없었다.
const room = '6a0f3d2e-4b7c-4e1a-9c2d-1f5e8a7b3c90';
const shots = process.env.CODI_SHOT_DIR;
const shot = async (page, name) => { if (shots) await page.screenshot({ path: shots + '/' + name + '.png', fullPage: false }); };

const report = [
  '## 가명중 2학년 2학기 기말 적중 분석',
  '',
  '| 항목 | 내용 |',
  '|---|---|',
  '| 적중 요약 | 예상문제 25문항 가운데 서술형 2문항과 객관식 9문항이 실제 시험의 평가 요소와 같았습니다. 특히 관계대명사 what과 간접의문문 어순은 그대로 나왔습니다. |',
  '| 다음 준비 | 학생별 오답이 많은 문법 요소(관계대명사·분사구문)를 다음 주 보충 수업 학습지로 묶어 두면 좋습니다. |',
  '',
  '| 번호 | 실제 시험 평가 요소 | 예상문제 | 판정 | 비고 |',
  '|---|---|---|---|---|',
  '| 3 | 관계대명사 what의 쓰임 구별 | 7번 | 적중 | 선택지 구성까지 비슷함 |',
  '| 11 | 간접의문문 어순 배열 | 서술형 2 | 적중 | 조건 문장 길이만 다름 |',
  '| 18 | 분사구문 의미 해석 | 없음 | 확인 중 | 원장 확인 필요 |',
  '',
  '적중 리포트 초안은 저장해 두었어요.'
].join('\n');
async function hideAndReturn(page) {
  await page.evaluate(() => {
    Object.defineProperty(document, 'hidden', { configurable:true, value:true });
    document.dispatchEvent(new Event('visibilitychange'));
  });
  await page.waitForTimeout(100);
  await page.evaluate(() => { delete document.hidden; document.dispatchEvent(new Event('visibilitychange')); });
}
const views = [{ type:'LECTURE_STATUS', title:'제작 현황', rows:[{ label:'완료', value:2, detail:null, url:null }], series:[], actions:[] }];

test('given 긴 표가 있는 답 when 412px 휴대폰에서 보면 then 표는 옆으로 밀어 보고 화면은 옆으로 밀리지 않는다', async ({ page }) => {
  // given
  await open(page, { agentEngine:true, toolsConnected:true, width:412, height:915 });
  await page.route('**/codi-agent/conversation*', route => route.fulfill({ json:{ conversationId:room, message:report, cards:[], views } }));
  // when
  await say(page, '적중 분석 보여 줘');
  await expect(page.locator('#codiWorkLog .codi-answer[data-complete] .codi-table-scroll table')).toHaveCount(2);
  await page.locator('#codiWorkLog .codi-table-scroll').first().scrollIntoViewIfNeeded();
  await shot(page, 'table-two-column');
  await page.locator('#codiWorkLog .codi-table-scroll').nth(1).scrollIntoViewIfNeeded();
  await shot(page, 'table-five-column');
  // then: 칸은 읽을 만한 너비(8em 이상)이고, 넘치는 표만 옆으로 밀린다. 화면 전체는 옆으로 밀리지 않는다.
  const layout = await page.evaluate(() => {
    const frames = [...document.querySelectorAll('#codiWorkLog .codi-table-scroll')];
    const em = parseFloat(getComputedStyle(frames[0]).fontSize);
    return {
      pageFits: document.documentElement.scrollWidth <= innerWidth,
      framesInside: frames.every(f => f.getBoundingClientRect().right <= innerWidth + 0.5),
      narrowest: Math.min(...frames.flatMap(f => [...f.querySelectorAll('td')].map(td => td.getBoundingClientRect().width))) / em,
      wideScrolls: frames[1].scrollWidth > frames[1].clientWidth,
      touch: getComputedStyle(frames[1]).overscrollBehaviorX,
      longCellLines: (() => { const td = frames[0].querySelector('tbody td:last-child'); return td.getBoundingClientRect().height / parseFloat(getComputedStyle(td).lineHeight || em * 1.6); })()
    };
  });
  expect(layout.pageFits).toBe(true);
  expect(layout.framesInside).toBe(true);
  expect(layout.narrowest).toBeGreaterThanOrEqual(7.9);
  expect(layout.wideScrolls).toBe(true);
  expect(layout.touch).toBe('contain');
  // 두 칸 표의 긴 글은 너무 좁은 기둥(한 줄에 몇 글자)으로 눌리지 않는다: 열 줄 이하로 읽힌다.
  expect(layout.longCellLines).toBeLessThanOrEqual(10);
  // when: 다섯 칸 표를 옆으로 민다
  await page.locator('#codiWorkLog .codi-table-scroll').nth(1).evaluate(f => { f.scrollLeft = 400; });
  // then: 표 안만 밀리고 화면은 그대로
  expect(await page.evaluate(() => [window.scrollX, document.documentElement.scrollWidth <= innerWidth])).toEqual([0, true]);
  await shot(page, 'table-five-column-swiped');
});

test('given 끝난 제작 작업 when 제작 현황 카드를 보면 then 막대·제목 반복 없이 무엇이 끝났고 어디서 보는지 한 줄로 보인다', async ({ page }) => {
  // given
  await open(page, { agentEngine:true, toolsConnected:true, width:412, height:915 });
  await page.route('**/codi-agent/conversation*', route => route.fulfill({ json:{ conversationId:room, message:'적중 리포트 초안은 저장해 두었어요.', cards:[], views } }));
  // when
  await say(page, '적중 분석 보여 줘');
  const card = page.getByRole('region', { name:'제작 현황' });
  await expect(card).toBeVisible();
  await card.scrollIntoViewIfNeeded();
  await shot(page, 'production-status-card');
  // then
  await expect(card.locator('svg')).toHaveCount(0);
  await expect(card.locator('caption')).toHaveCount(0);
  await expect(card).toContainText('문제제작 2건 모두 완료');
  await expect(card.getByRole('link', { name:'결과 보기' })).toHaveAttribute('href', '/dashboard/factory');
});

test('given 완료 7 · 실패 3 when 제작 현황 카드를 보면 then 무엇의 숫자인지, 실패한 작업과 이유, 다음 할 일이 보인다', async ({ page }) => {
  // given: 원장 화면(2026-12-11 22:55)과 같은 숫자
  const failed = [{ label:'완료', value:7 }, { label:'실패', value:3 },
    { label:'실패한 작업', value:null, detail:'직보 · 가명고 1학년 기말 · 이유: 기출 자료를 찾지 못했습니다' },
    { label:'실패한 작업', value:null, detail:'예상문제 · 가명중 2학년 2학기 기말 · 이유 기록 없음' },
    { label:'실패한 작업', value:null, detail:'학습지 · 이유: 검수 통과 전에 시간이 끝났습니다' }].map(r => ({ detail:null, url:null, ...r }));
  const actions = [{ label:'실패한 작업 다시 맡기기', fill:'실패한 문제제작 작업의 이유를 확인하고 고쳐서 다시 맡겨 줘' }];
  await open(page, { agentEngine:true, toolsConnected:true, width:412, height:915 });
  await page.route('**/codi-agent/conversation*', route => route.fulfill({ json:{ conversationId:room, message:'제작 작업을 확인했어요.', cards:[],
    views:[{ type:'LECTURE_STATUS', title:'제작 현황', rows:failed, series:[], actions }] } }));
  // when
  await say(page, '제작 현황 알려 줘');
  const card = page.getByRole('region', { name:'제작 현황' });
  await card.scrollIntoViewIfNeeded();
  await shot(page, 'production-status-failed');
  // then
  await expect(card.locator('svg, caption, table')).toHaveCount(0);
  await expect(card.getByRole('heading')).toHaveCount(1);
  await expect(card).toContainText('최근 맡긴 문제제작 10건: 완료 7건 · 실패 3건');
  await expect(card).toContainText('실패한 3건은 아래 이유를 보고 고쳐서 다시 맡기면 돼요.');
  await expect(card.getByRole('list', { name:'실패한 작업' }).getByRole('listitem')).toHaveCount(3);
  await expect(card.getByRole('link', { name:'결과 보기' })).toHaveAttribute('href', '/dashboard/factory');
  await expect(card.getByRole('button')).toHaveText(['실패한 작업 다시 맡기기']);
});

test('given 배포 전에 열어 둔 화면 when 다른 앱에 갔다 돌아오면 then 새 화면 코드로 한 번만 새로 읽는다', async ({ page }) => {
  // given
  await open(page, { agentEngine:true, toolsConnected:true, width:412, height:915 });
  await expect(page.locator('#codiWorkCommand')).toBeEditable();
  const fs = require('node:fs'), path = require('node:path');
  const template = fs.readFileSync(path.resolve(__dirname, '../../src/main/resources/templates/codi_chat.html'), 'utf8');
  let loads = 0;
  page.on('load', () => loads++);
  await page.evaluate(() => { window.oldPage = true; });
  // when: 서버가 새 판으로 배포됨
  await page.route(url => url.pathname === '/codi', route => route.fulfill({ contentType:'text/html',
    body:template.replace('codi_voice_talk.js?v=', 'codi_voice_talk.js?v=deployed-2-') }));
  await hideAndReturn(page);
  // then
  await expect.poll(() => page.evaluate(() => window.oldPage === undefined).catch(() => false), { timeout:10000 }).toBe(true);
  await expect(page.locator('script[src*="codi_voice_talk.js?v=deployed-2-"]')).toHaveCount(1);
  await page.waitForTimeout(500);
  await hideAndReturn(page);
  await page.waitForTimeout(2500);
  expect(loads).toBe(1);
});

function session(turns) {
  return { agentEngine:true, toolsConnected:true, academyName:'가명 시연 학원', personal:false,
    conversations:[{ conversationId:room, turns:turns.map((t, i) => ({ requestId:'00000000-0000-4000-8000-0000000000' + String(i).padStart(2, '0'),
      question:t[0], reply:t[1], cards:[], tools:[], views:[] })) }] };
}
const long = n => Array.from({ length:n }, (_, i) => ['질문 ' + (i + 1), '답 ' + (i + 1) + '\n' + '긴 설명 줄입니다. '.repeat(30)]);

test('given 긴 대화 when 처음 열면 then 최신 답이 보이는 맨 아래에서 시작한다', async ({ page }) => {
  // given
  await open(page, { agentEngine:true, toolsConnected:true, width:412, height:915 });
  await page.route('**/codi-agent/session', route => route.fulfill({ json:session(long(8)) }));
  // when
  await page.reload();
  await expect(page.locator('#codiWorkLog .codi-answer')).toHaveCount(8);
  // then
  await expect.poll(() => page.locator('#codiWorkLog').evaluate(l => l.scrollHeight - l.scrollTop - l.clientHeight)).toBeLessThan(4);
});

test('given 대화 중간을 읽던 중 when 다른 앱에 갔다 돌아오면 then 가장 최근 글(맨 아래)에서 시작한다', async ({ page }) => {
  // given
  await open(page, { agentEngine:true, toolsConnected:true, width:412, height:915 });
  await page.route('**/codi-agent/session', route => route.fulfill({ json:session(long(8)) }));
  await page.reload();
  await expect(page.locator('#codiWorkLog .codi-answer')).toHaveCount(8);
  const log = page.locator('#codiWorkLog');
  await log.evaluate(l => { l.dispatchEvent(new Event('pointerdown')); l.scrollTop = Math.round(l.scrollHeight * 0.4); });
  await page.waitForTimeout(100);
  const before = await log.evaluate(l => l.scrollTop);
  await shot(page, 'scroll-before-leaving');
  // when
  await hideAndReturn(page);
  await expect(page.locator('#codiWorkLog .codi-answer')).toHaveCount(8);
  await page.waitForTimeout(400);
  await shot(page, 'scroll-after-return');
  // then: 원장 결정 2026-12-15 — 돌아오면 읽던 자리 대신 가장 최근 글
  expect(before).toBeGreaterThan(0);
  await expect.poll(() => log.evaluate(l => l.scrollHeight - l.scrollTop - l.clientHeight)).toBeLessThan(4);
});

test('given 자리를 비운 사이 새 답이 옴 when 돌아오면 then 새 질문과 답의 시작이 보인다', async ({ page }) => {
  // given
  await open(page, { agentEngine:true, toolsConnected:true, width:412, height:915 });
  let turns = long(8);
  await page.route('**/codi-agent/session', route => route.fulfill({ json:session(turns) }));
  await page.reload();
  await expect(page.locator('#codiWorkLog .codi-answer')).toHaveCount(8);
  await page.locator('#codiWorkLog').evaluate(l => { l.dispatchEvent(new Event('pointerdown')); l.scrollTop = 200; });
  await page.waitForTimeout(100);
  // when: 다른 기기·이어 받기로 새 답이 저장된 뒤 돌아온다
  turns = [...turns, ['새로 온 질문', '새로 온 답\n' + '긴 설명 줄입니다. '.repeat(120)]];
  await hideAndReturn(page);
  await expect(page.locator('#codiWorkLog .codi-answer')).toHaveCount(9);
  await page.waitForTimeout(400);
  // then
  const top = await page.evaluate(() => {
    const log = document.getElementById('codiWorkLog'), q = [...log.querySelectorAll('.codi-question')].pop();
    return Math.round(q.getBoundingClientRect().top - log.getBoundingClientRect().top);
  });
  expect(top).toBeGreaterThanOrEqual(-2);
  expect(top).toBeLessThan(40);
});
