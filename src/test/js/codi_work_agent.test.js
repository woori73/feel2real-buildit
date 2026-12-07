const { test } = require('node:test');
const assert = require('node:assert/strict');
const { payload, failure } = require('../../main/resources/static/js/codi_work_agent.js');
test('given work text when building payload then independent work token and no general mode or academy snapshot', () => {
  assert.deepEqual(payload('request','work','민수 결석'), { requestId:'request', conversationId:'work', message:'민수 결석' });
});
test('given human approval when building action then no mutable title student id or plan hash is sent', () => {
  assert.deepEqual(payload('request','work',null,{ type:'APPROVE', cardId:'server-card' }),
    { requestId:'request', conversationId:'work', action:{ type:'APPROVE', cardId:'server-card' } });
});
test('given first message when building payload then omit old public conversation id', () => {
  assert.deepEqual(payload('request',null,'안내문'), { requestId:'request', message:'안내문' });
});
test('given errors when describing failure then no success or unsafe automatic retry claim', () => {
  assert.match(failure(403),/권한/); assert.match(failure(409),/새 요청/); assert.match(failure(410),/만료/);
  assert.match(failure(502),/같은 요청/); assert.match(failure(429),/한도/);
});

test('given a removed academy when sending a work request then show the preparing notice', () => {
  assert.equal(failure(403, 'CODI_APP_NOT_READY'), '이 학원의 코디 업무는 준비 중입니다.');
});

test('given split UTF-8 frames when streaming then preview text before the final approval card', async () => {
  const { readAnswer } = require('../../main/resources/static/js/codi_work_agent.js');
  const bytes = new TextEncoder().encode('{"text":"가명"}\n{"answer":{"message":"완료","cards":[]}}\n');
  let push;
  const response = new Response(new ReadableStream({ start(c) { push = c; } }),
    {headers: {'Content-Type': 'application/x-ndjson'}});
  const previews = [];
  const answer = readAnswer(response, text => previews.push(text));
  push.enqueue(bytes.slice(0, 10));
  push.enqueue(bytes.slice(10, bytes.indexOf(10) + 1));
  await new Promise(resolve => setImmediate(resolve));
  assert.deepEqual(previews, ['가명']);
  push.enqueue(bytes.slice(bytes.indexOf(10) + 1));
  push.close();
  assert.deepEqual(await answer, {message:'완료',cards:[]});
});
