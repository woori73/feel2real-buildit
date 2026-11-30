const { test } = require('node:test');
const assert = require('node:assert/strict');
const { payload, failure, createReceiptRecovery } = require('../../main/resources/static/js/codi_work_agent.js');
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
const completed = { id:'card',type:'ATTENDANCE',status:'completed',summary:'김○수 · 2학년 · A반',undoable:true };
test('given confirmed receipt when same identity resumes then recover only masked receipt and server token', () => {
  const recovery = createReceiptRecovery();
  recovery.remember('TUTOR/7', { conversationId:'work',message:'private text',cards:[{ ...completed,choices:['private'],secret:'excluded' }] });
  assert.deepEqual(recovery.restore('TUTOR/7'), { conversationId:'work',cards:[completed] });
});
test('given pending approval or notice when resuming then no draft or approval action is retained', () => {
  const recovery = createReceiptRecovery();
  recovery.remember('TUTOR/7', { conversationId:'work',cards:[{ ...completed,status:'review_required' },{ ...completed,id:'notice',type:'NOTICE' }] });
  assert.equal(recovery.restore('TUTOR/7'),null);
});
test('given receipt when repeatedly resumed then expiry stays anchored to first confirmation', () => {
  let time = 0; const recovery = createReceiptRecovery(() => time);
  recovery.remember('TUTOR/7', { conversationId:'work',cards:[completed] });
  time = 599999;
  recovery.remember('TUTOR/7',recovery.restore('TUTOR/7'));
  time = 600000;
  assert.equal(recovery.restore('TUTOR/7'),null);
});
test('given receipt when identity changes or logout occurs then previous identity cannot recover it', () => {
  for (const next of ['TUTOR/8', null]) {
    const recovery = createReceiptRecovery();
    recovery.remember('TUTOR/7', { conversationId:'work',cards:[completed] });
    assert.equal(recovery.restore(next),null);
    assert.equal(recovery.restore('TUTOR/7'),null);
  }
});
test('given receipt when cancelled or conversation replaced then old undo token is discarded', () => {
  const recovery = createReceiptRecovery();
  recovery.remember('TUTOR/7', { conversationId:'work',cards:[completed] });
  recovery.remember('TUTOR/7', { conversationId:'work',cards:[{ ...completed,status:'cancelled',undoable:false }] });
  assert.equal(recovery.restore('TUTOR/7'),null);
  recovery.remember('TUTOR/7', { conversationId:'work',cards:[completed] });
  recovery.remember('TUTOR/7', { conversationId:'new',cards:[] });
  assert.equal(recovery.restore('TUTOR/7'),null);
});
test('given many completed receipts when remembering then recovery memory remains bounded', () => {
  const recovery = createReceiptRecovery();
  recovery.remember('TUTOR/7', { conversationId:'work',cards:Array.from({ length:25 },(_,id) => ({ ...completed,id:String(id) })) });
  const restored = recovery.restore('TUTOR/7');
  assert.equal(restored.cards.length,20); assert.equal(restored.cards[0].id,'5');
});
