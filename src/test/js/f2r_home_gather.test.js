const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const gather = require('../../main/resources/static/js/f2r_home_gather.js');

const root = path.resolve(__dirname, '../../..');

test('Given 칸 위치, When 진행 정도를 계산하면, Then 칸에 들어오기 전 0 · 다 지나면 1 · 중간은 비율', () => {
  // given: 칸 높이 3000, 화면 높이 800 → 움직일 수 있는 길이 2200
  // when / then
  assert.equal(gather.progressOf(300, 3000, 800), 0);
  assert.equal(gather.progressOf(-1100, 3000, 800), 0.5);
  assert.equal(gather.progressOf(-5000, 3000, 800), 1);
  // 칸이 화면보다 짧으면 마지막 장면
  assert.equal(gather.progressOf(0, 600, 800), 1);
});

test('Given 장면 처음·끝, When 단계를 보면, Then 처음엔 흩어져 있고 끝엔 코디·잎이 다 보인다', () => {
  // given / when
  const start = gather.phases(0);
  const end = gather.phases(1);
  // then
  assert.deepEqual(start, { gather: 0, fold: 0, codi: 0, leaves: 0 });
  assert.deepEqual(end, { gather: 1, fold: 1, codi: 1, leaves: 1 });
  // 모이는 단계가 코디가 자라는 단계보다 먼저
  assert.ok(gather.phases(0.5).gather > gather.phases(0.5).codi);
});

test('Given 진행 위치, When 문장을 고르면, Then 장면 순서대로 한 줄씩 나오고 「예시」·다른 회사 이름은 없다', () => {
  // given / when
  const lines = [0, 0.35, 0.6, 0.95].map(p => gather.lineAt(p)[0]);
  // then
  assert.deepEqual(lines, ['원장님 일은 여기저기 흩어져 있어요', '말 한마디면 한곳으로', '코디가 하나로 모아요', '이제 코디에게 말하세요']);
  const all = JSON.stringify([gather.LINES, gather.DOCS]);
  assert.doesNotMatch(all, /예시|게스탈트|Gestalt|뮤즈|피클/);
  assert.equal(gather.DOCS.length, 14);
});

test('Given 홈 템플릿, When 모으기 칸을 보면, Then 첫 화면(소개) 다음 · 사용 설명서 앞에 있고 마지막 장면이 처음부터 들어 있다', () => {
  // given
  const html = fs.readFileSync(path.join(root, 'src/main/resources/templates/public/landing_codi.html'), 'utf8');
  // when
  const sec = html.slice(html.indexOf('id="gather"'), html.indexOf('id="how"'));
  // then
  assert.ok(html.indexOf('id="intro"') < html.indexOf('id="gather"'));
  assert.ok(html.indexOf('id="gather"') < html.indexOf('id="how"'));
  assert.match(sec, /data-gather-title>이제 코디에게 말하세요</);
  assert.match(sec, /\/img\/agents\/codi\/idle-loop\.webp/);
  assert.match(sec, /data-gather-go>코디 켜기</);
  assert.match(html, /\/js\/f2r_home_gather\.js/);
});
