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

test('given phone control ready when building payload then only a flag is added and no words are inspected', () => {
  const { payload } = require('../../main/resources/static/js/codi_work_agent.js');
  globalThis.codiPhoneReady = true;
  try {
    for (const text of ['휴강 안내 카톡으로 넣어 줘', '단톡방에 공지 올려', '민수 결석'])
      assert.deepEqual(payload('request', 'work', text), { requestId: 'request', conversationId: 'work', message: text, phoneReady: true });
  } finally { delete globalThis.codiPhoneReady; }
  assert.equal('phoneReady' in payload('request', 'work', '단톡방에 공지 올려'), false);
});

test('given basic phone feature card then direct only inside the Codi app, never shared', () => {
  const { phoneButtons } = require('../../main/resources/static/js/codi_work_agent.js');
  const alarm = { id: 'a1', type: 'PHONE_ACTION', status: 'phone_intent',
    phone: { app: 'ALARM', action: 'SET', target: '등원 준비', message: '', record: 'false', when: '07:30' } };
  // 코디 앱(시연·스토어 공통, 직접 조작 준비와 무관): 직접 실행만
  assert.deepEqual(phoneButtons(alarm, false, true), { direct: true, share: false, primary: 'direct', intent: true });
  // 웹 브라우저: 버튼 없음(안내만)
  assert.deepEqual(phoneButtons(alarm, true, undefined), { direct: false, share: false, primary: 'direct', intent: true });
  // 문자도 공유가 아니라 문자 앱 작성 화면
  const sms = { ...alarm, phone: { app: 'SMS', action: 'COMPOSE', target: '예시 어머님', message: '보강 안내', record: 'false' } };
  assert.equal(phoneButtons(sms, false, true).share, false);
  // 카톡 카드는 기존 그대로
  const kakao = { ...alarm, status: 'phone_direct', phone: { app: 'KAKAOTALK', action: 'SEND', target: '방', message: '문장', record: 'false' } };
  assert.deepEqual(phoneButtons(kakao, true, true), { direct: true, share: true, primary: 'direct' });
});

test('given phone card then nothing runs until a button, direct only in ready demo app, share always', () => {
  const { phoneButtons } = require('../../main/resources/static/js/codi_work_agent.js');
  const card = { id: 'c1', type: 'PHONE_ACTION', status: 'phone_direct',
    phone: { app: 'KAKAOTALK', action: 'SEND', target: '예시 공지방', message: '내일 휴강입니다.', record: 'false' } };
  // 시연 앱 + 직접 조작 준비: 두 버튼, 직접 실행을 먼저 권함
  assert.deepEqual(phoneButtons(card, true), { direct: true, share: true, primary: 'direct' });
  // 「공유로」라고 말함: 두 버튼, 공유를 먼저 권함
  assert.deepEqual(phoneButtons({ ...card, status: 'phone_share' }, true), { direct: true, share: true, primary: 'share' });
  // 스토어 앱(직접 조작 없음): 공유만
  assert.deepEqual(phoneButtons(card, false), { direct: false, share: true, primary: 'share' });
  assert.deepEqual(phoneButtons({ ...card, status: 'phone_share_only' }, true), { direct: false, share: true, primary: 'share' });
  // 카드가 아니면 버튼 없음
  assert.equal(phoneButtons({ ...card, type: 'NOTICE' }, true), null);
  assert.equal(phoneButtons({ ...card, phone: null }, true), null);
});

test('given a delegate card for both assistants when only B is installed then only a B handoff button', () => {
  const { handoffTargets } = require('../../main/resources/static/js/codi_work_agent.js');
  // given
  const plan = { app: 'ASSISTANTS', action: 'DELEGATE', message: '설명회 일정 알아봐 줘' };
  const available = [{ source: '비서 B', label: '비서 B' }];
  // when / then
  assert.deepEqual(handoffTargets(plan, available).map(a => a.source), ['비서 B']);
  assert.deepEqual(handoffTargets({ ...plan, app: 'ASSISTANT_A' }, available), []);
});

test('given a non-delegate card or no device list when choosing handoff targets then nothing', () => {
  const { handoffTargets } = require('../../main/resources/static/js/codi_work_agent.js');
  const both = [{ source: '비서 A', label: '예시' }, { source: '비서 B', label: '비서 B' }];
  assert.deepEqual(handoffTargets({ app: 'KAKAOTALK', action: 'SEND' }, both), []);
  assert.deepEqual(handoffTargets({ app: 'ASSISTANT_A', action: 'DELEGATE' }, undefined), []);
  assert.deepEqual(handoffTargets({ app: 'ASSISTANT_A', action: 'DELEGATE' }, both).map(a => a.label), ['예시']);
});

test('given registered assistants when building request then slots and catalog names only (no alias)', () => {
  // given
  const { assistantRequest } = require('../../main/resources/static/js/codi_work_agent.js');
  const list = [{ slot: 1, name: 'Claude', label: '내 글쓰기 비서' }, { slot: 3, label: '이름 없는 앱' }, { slot: 9, name: 'Gemini' }];
  // when
  const body = assistantRequest(list);
  // then
  assert.deepEqual(body, { assistantSlots: [1, 3], assistants: [{ slot: 1, name: 'Claude' }] });
  assert.equal(JSON.stringify(body).includes('내 글쓰기 비서'), false);
});

test('given no named assistants when building request then old slot list only', () => {
  // given
  const { assistantRequest } = require('../../main/resources/static/js/codi_work_agent.js');
  // when / then
  assert.deepEqual(assistantRequest([{ slot: 2 }]), { assistantSlots: [2] });
  assert.deepEqual(assistantRequest(null), { assistantSlots: [] });
});
