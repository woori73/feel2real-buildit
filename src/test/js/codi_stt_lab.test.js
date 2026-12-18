const { test } = require('node:test');
const assert = require('node:assert/strict');
const lab = require('../../main/resources/static/js/codi_stt_lab.js');

test('given 녹음 형식 지원 목록 when 형식을 고르면 then 처음 지원되는 것을 쓰고 없으면 빈 값', () => {
  // given
  const webmOnly = { isTypeSupported: t => t === 'audio/webm' };
  const none = { isTypeSupported: () => false };

  // when / then
  assert.equal(lab.recorderType(webmOnly), 'audio/webm');
  assert.equal(lab.recorderType(none), '');
  assert.equal(lab.recorderType(undefined), '');
});

test('given 경과 시간 when 시계를 만들면 then 1분에서 멈춘 m:ss / 1:00', () => {
  // given / when / then
  assert.equal(lab.clock(7400), '0:07 / 1:00');
  assert.equal(lab.clock(75000), '1:00 / 1:00');
  assert.equal(lab.clock(-1), '0:00 / 1:00');
});

test('given 서버 결과 when 나누면 then 받아쓴 엔진은 카드, 열쇠 없는 엔진은 이름만', () => {
  // given
  const results = [
    { label: '엔진 A', engine: 'openai', status: 'ok', text: '안녕' },
    { label: '엔진 B', engine: 'gemini-smart', status: 'error', error: 'http_500' },
    { label: '', engine: 'gemini-verbatim', status: 'skipped' },
  ];

  // when
  const { cards, skipped } = lab.splitResults(results);

  // then
  assert.deepEqual(cards.map(c => c.engine), ['openai', 'gemini-smart']);
  assert.deepEqual(skipped, ['gemini-verbatim']);
  assert.deepEqual(lab.splitResults(null), { cards: [], skipped: [] });
});

test('given 성공·빈 글·실패 when 카드 글을 만들면 then 각각 글·안내·사유', () => {
  // given / when / then
  assert.equal(lab.cardText({ status: 'ok', text: '출석 체크' }), '출석 체크');
  assert.equal(lab.cardText({ status: 'ok', text: '' }), '(받아쓴 글이 없어요)');
  assert.equal(lab.cardText({ status: 'error', error: 'timeout' }), '받아쓰지 못했어요 (timeout)');
});

test('given 고른 결과 when 투표 본문을 만들면 then 글은 빼고 엔진·초·글자 수·후보 수만', () => {
  // given
  const result = { engine: 'openai', seconds: 1.25, text: '안녕하세요', label: '엔진 A' };

  // when
  const body = lab.voteBody(result, 3);

  // then
  assert.deepEqual(body, { engine: 'openai', seconds: 1.25, chars: 5, candidates: 3 });
  assert.equal(JSON.stringify(body).includes('안녕'), false);
});

test('given 응답 코드 when 실패 문구를 고르면 then 403·413·415와 그 밖', () => {
  // given / when / then
  assert.match(lab.failure(403), /원장/);
  assert.match(lab.failure(413), /1분/);
  assert.match(lab.failure(415), /형식/);
  assert.match(lab.failure(500), /다시/);
});
