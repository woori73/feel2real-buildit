const { test } = require('node:test');
const assert = require('node:assert/strict');
const p = require('../../main/resources/static/js/codi_ask_panel.js');

test('given 승인 영수증 링크 when 묻기 번호를 읽으면 then /codi/ask/{id}만 받는다', () => {
  // given / when / then
  assert.equal(p.askIdFrom('/codi/ask/12'), 12);
  assert.equal(p.askIdFrom('https://feel2real.co.kr/codi/ask/7'), 7);
  assert.equal(p.askIdFrom('/codi/ask/12/x'), null);
  assert.equal(p.askIdFrom('/codi/asking'), null);
  assert.equal(p.askIdFrom(null), null);
});

test('given 순서가 섞인 답 when 화면에 놓으면 then 먼저 도착한 답이 위', () => {
  // given
  const arrived = [{ assistantId: 'claude', seconds: 14, postId: 21 }, { assistantId: 'perplexity', seconds: 9, postId: 22 },
    { assistantId: 'chatgpt', seconds: 14, postId: 20 }];
  // when
  const order = p.orderArrived(arrived).map(a => a.assistantId);
  // then
  assert.deepEqual(order, ['perplexity', 'chatgpt', 'claude']);
  assert.equal(arrived[0].assistantId, 'claude'); // 원본은 그대로
});

test('given 기다리는 비서 when 한 줄로 쓰면 then 「대기 중: …」, 없으면 빈 줄', () => {
  assert.equal(p.waitingLine(['Gemini', 'Perplexity']), '대기 중: Gemini, Perplexity');
  assert.equal(p.waitingLine([]), '');
});

test('given 초 when 글로 바꾸면 then 1분 넘으면 분·초', () => {
  assert.equal(p.secondsLabel(12), '12초');
  assert.equal(p.secondsLabel(75), '1분 15초');
  assert.equal(p.secondsLabel(120), '2분');
  assert.equal(p.secondsLabel(null), '');
});

test('given 묻기 상태 when 계속 볼지 정하면 then 종합 전·늦은 답 기다림만 계속', () => {
  assert.equal(p.shouldPoll({ status: 'ASKING', waiting: [] }), true);
  assert.equal(p.shouldPoll({ status: 'DONE', waiting: [], elapsedSeconds: 30, capSeconds: 180 }), false);
  assert.equal(p.shouldPoll({ status: 'DONE', waiting: ['Gemini'], elapsedSeconds: 200, capSeconds: 180 }), true);
  assert.equal(p.shouldPoll({ status: 'DONE', waiting: ['Gemini'], elapsedSeconds: 900, capSeconds: 180 }), false);
});

test('given 도우미가 보내는 중 when 공유로 미리 채울 곳을 고르면 then SHARE_INTENT·글 있는 곳을 한 번만', () => {
  // given
  const view = { pending: [
    { assistantId: 'claude', state: 'SENDING', method: 'SHARE_INTENT', androidPackage: 'com.anthropic.claude', dispatchText: '지시' },
    { assistantId: 'chatgpt', state: 'WAITING', method: 'SHARE_INTENT', androidPackage: 'com.openai.chatgpt', dispatchText: null },
    { assistantId: 'gemini', state: 'SENDING', method: 'UI_TYPE', androidPackage: 'g', dispatchText: '지시' }] };
  const done = new Set();
  // when
  const first = p.prefillTargets(view, done).map(a => a.assistantId);
  done.add('claude');
  const again = p.prefillTargets(view, done);
  // then
  assert.deepEqual(first, ['claude']);
  assert.deepEqual(again, []);
});

test('given 끝난 묻기 when 아래 줄을 쓰면 then 총 시간과 첫 답·모두 시간', () => {
  assert.equal(p.footer({ totalSeconds: 48, timings: { firstAnswer: 9, allAnswered: 40 } }), '총 48초 · 첫 답 9초 · 모두 40초');
  assert.equal(p.footer({ totalSeconds: null, elapsedSeconds: 20, timings: {} }), '진행 20초');
  assert.equal(p.title({ status: 'DONE' }), '비서들의 답');
  assert.equal(p.title({ status: 'ASKING' }), '비서들에게 묻는 중');
});

test('given 👍를 누른 답 when 같은 것을 다시 누르면 then 지워지고, 다른 것은 바뀐다', () => {
  assert.equal(p.nextRating('', 'UP'), 'UP');
  assert.equal(p.nextRating('UP', 'UP'), '');
  assert.equal(p.nextRating('UP', 'DOWN'), 'DOWN');
  assert.equal(p.handoffLabel({ name: 'Perplexity' }), 'Perplexity에 지시 채우기');
});

test('given 코디가 확인한 표지 when 한 줄로 쓰면 then 「확인 필요 · 다시 물음」, 없으면 빈 줄', () => {
  // given
  const offTopic = { labels: ['확인 필요', '다시 물음'] };
  const plain = { labels: [] };
  // when / then
  assert.equal(p.marksLine(offTopic), '확인 필요 · 다시 물음');
  assert.equal(p.marksLine({ labels: ['출처 없음'] }), '출처 없음');
  assert.equal(p.marksLine(plain), '');
  assert.equal(p.marksLine(null), '');
});

test('given 단계 기록 when 펼칠 글을 만들면 then 서버 한 줄 그대로, 없으면 빈 줄', () => {
  // given
  const relay = { stageLine: '찾음 7초 · 보냄 12초 · 답 41초 · 정리됨' };
  // when / then
  assert.equal(p.stageText(relay), '찾음 7초 · 보냄 12초 · 답 41초 · 정리됨');
  assert.equal(p.stageText({ stageLine: null }), '');
  assert.equal(p.stageText(undefined), '');
});

test('given a two-assistant ask when an answer card is drawn then only the first right answer is marked', () => {
  // given
  const winner = 'muse';
  // when / then
  assert.equal(p.winnerMark(winner, { assistantId: 'muse' }), '먼저 끝냄');
  assert.equal(p.winnerMark(winner, { assistantId: 'pickle' }), '');
  assert.equal(p.winnerMark(null, { assistantId: 'muse' }), '');
});
