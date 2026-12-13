const { test } = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');

const PR = require(path.resolve(__dirname, '../../main/resources/static/js/pre_high_records.js'));

test('given 응시 일시 when 화면 글로 바꾸면 then 「12월 12일 10:05」, 모르는 값은 빈 글', () => {
  // given / when / then
  assert.equal(PR.when('2026-12-12T10:05:00'), '12월 12일 10:05');
  assert.equal(PR.when(null), '');
});

test('given 내 예비고1 기록 when 목록 한 줄을 그리면 then 기록 해설 주소·점수·틀린 문항 수, 제목은 이스케이프', () => {
  // given
  const r = { resultId: 5, examTitle: '예비고1 영어 6부 <b>1회</b>', submittedAt: '2026-12-12T10:50:00', score: 26, maxScore: 78, wrongCount: 52 };
  // when
  const html = PR.itemHtml(r);
  // then
  assert.match(html, /href="\/naesintest\/pre-high\/records\/5"/);
  assert.match(html, /26 \/ 78점 · 틀린 문항 52개/);
  assert.match(html, /&lt;b&gt;1회&lt;\/b&gt;/);
});

test('given 다 맞힌 기록 when 그리면 then 「모두 맞혔습니다」', () => {
  // given / when
  const html = PR.listHtml([{ resultId: 1, examTitle: 'x', submittedAt: '2026-12-12T09:00:00', score: 100, maxScore: 100, wrongCount: 0 }]);
  // then
  assert.match(html, /모두 맞혔습니다/);
  assert.equal((html.match(/<li>/g) || []).length, 1);
});

test('given 기록 번호 when 해설 주소를 만들면 then 로그인 전용 기록 화면 주소이고 번호는 인코딩한다', () => {
  // given / when
  const url = PR.recordUrl(7);
  const odd = PR.recordUrl('1/2');
  // then
  assert.equal(url, '/naesintest/pre-high/records/7');
  assert.equal(odd, '/naesintest/pre-high/records/1%2F2');
});
