import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { assertAllowedUrl, isDangerous, isDownloadQuestion, maskNumbers } from '../src/hands/guards.js';
import { compareWithScreen, readRows, summarize, toAmount } from '../src/hands/tableFile.js';

test('공식 주소만 열고 비슷한 가짜 주소는 막는다', () => {
  // given
  const good = 'https://www.cardsales.or.kr/signin';
  const bad = ['http://www.cardsales.or.kr/', 'https://cardsales.or.kr.evil.com/', 'https://evilcardsales.or.kr/', 'http://localhost:1/'];
  // when / then
  assert.equal(assertAllowedUrl(good), good);
  for (const url of bad) assert.throws(() => assertAllowedUrl(url), /NOT_OFFICIAL_SITE/);
});

test('돈이 움직이는 단추는 막고 조회 단추는 누른다', () => {
  // given
  const blocked = ['이체', '계좌 이체 실행', '카드 해지', '비밀번호 변경', '결제하기'];
  const allowed = ['조회', '결제내역 조회', '이체내역', '엑셀 다운로드', '기간별 승인내역'];
  // when / then
  assert.deepEqual(blocked.filter((l) => !isDangerous(l)), []);
  assert.deepEqual(allowed.filter(isDangerous), []);
});

test('카드번호는 가리고 날짜와 금액은 남긴다', () => {
  // given
  const text = '1234-5678-9012-3456 2026-12-24 1,234,500원';
  // when
  const masked = maskNumbers(text);
  // then
  assert.equal(masked, '****3456 2026-12-24 1,234,500원');
});

test('내려받기를 묻는 창만 받아들인다', () => {
  // given / when / then
  assert.equal(isDownloadQuestion('엑셀로 내려받으시겠습니까?'), true);
  assert.equal(isDownloadQuestion('해지하시겠습니까?'), false);
});

test('CSV, 한글 옛 부호, HTML 표 엑셀을 같은 줄로 읽는다', () => {
  // given
  const csv = Buffer.from('\uFEFF거래일,가맹점,승인금액\n2026-12-12,"가,나",10\n');
  const euckr = Buffer.concat([Buffer.from([0xb1, 0xdd, 0xbe, 0xd7]), Buffer.from(',a,b\n10,x,y\n')]); // 금액
  const html = Buffer.from('<table><tr><th>거래일</th><th>카드</th><th>승인금액</th></tr><tr><td>2026-12-12</td><td>A&amp;B</td><td>1,000</td></tr></table>');
  // when / then
  assert.deepEqual(readRows(csv)[1], ['2026-12-12', '가,나', '10']);
  assert.equal(readRows(euckr)[0][0], '금액');
  assert.deepEqual(readRows(html)[1], ['2026-12-12', 'A&B', '1,000']);
});

test('엑셀 파일을 읽고 합계 줄은 거래로 세지 않는다', () => {
  // given
  const buffer = fs.readFileSync(new URL('./fixtures/approvals.xlsx', import.meta.url));
  // when
  const summary = summarize(readRows(buffer));
  // then
  assert.equal(summary.amountColumn, '승인금액');
  assert.equal(summary.count, 3);
  assert.equal(summary.total, 350000);
});

test('화면 건수나 합계가 다르거나 없으면 저장할 수 없다고 한다', () => {
  // given
  const summary = { count: 3, total: 350000 };
  // when / then
  assert.deepEqual(compareWithScreen(summary, { count: '3', total: '350,000원' }), { matched: true });
  assert.equal(compareWithScreen(summary, { count: '4', total: '350000' }).reason, 'COUNT_DIFFERENT');
  assert.equal(compareWithScreen(summary, { count: '3', total: '1' }).reason, 'TOTAL_DIFFERENT');
  assert.equal(compareWithScreen(summary, {}).reason, 'SCREEN_TOTAL_MISSING');
});

test('금액이 아닌 값은 숫자로 만들지 않는다', () => {
  // given / when / then
  assert.equal(toAmount('-1,000원'), -1000);
  assert.equal(toAmount('취소'), null);
  assert.equal(toAmount(''), null);
});
