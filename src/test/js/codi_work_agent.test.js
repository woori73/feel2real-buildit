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
test('given 지금 대화 또는 지난 대화에서 연 대화 when 복원 주소를 만들면 then 연 대화 id만 붙는다', () => {
  // given
  const { sessionUrl } = require('../../main/resources/static/js/codi_work_agent.js');
  // when / then
  assert.equal(sessionUrl(null), '/api/dashboard/codi-agent/session');
  assert.equal(sessionUrl('0f8fad5b-d9cb-469f-a165-70867728950e'),
    '/api/dashboard/codi-agent/session?conversation=0f8fad5b-d9cb-469f-a165-70867728950e');
  assert.equal(sessionUrl('a&b'), '/api/dashboard/codi-agent/session?conversation=a%26b');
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

test('given a stream cut before the final answer when reading then the error is marked lost so the screen re-attaches instead of resending', async () => {
  // given: 진행 글만 오고 연결이 끊긴 스트림(다른 앱으로 넘어감·네트워크 끊김)
  const { readAnswer } = require('../../main/resources/static/js/codi_work_agent.js');
  const response = new Response('{"text":"사진 읽는 중"}\n', {headers: {'Content-Type': 'application/x-ndjson'}});
  // when
  const error = await readAnswer(response, () => {}).catch(failure => failure);
  // then
  assert.equal(error.lost, true);
  assert.match(error.message, /같은 요청/);
});

test('given a server error frame when reading then the failure is not treated as a lost connection', async () => {
  // given
  const { readAnswer } = require('../../main/resources/static/js/codi_work_agent.js');
  const response = new Response('{"error":"답변을 완료하지 못했습니다."}\n', {headers: {'Content-Type': 'application/x-ndjson'}});
  // when
  const error = await readAnswer(response, () => {}).catch(failure => failure);
  // then
  assert.equal(error.lost, undefined);
  assert.equal(error.message, '답변을 완료하지 못했습니다.');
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

test('given a failed approval when the composer state is checked then a new message can still be sent', () => {
  // given: 승인 요청이 502로 실패해 다시 확인 버튼만 남은 상태
  const { composerBlocked } = require('../../main/resources/static/js/codi_work_agent.js');
  const afterFailedApproval = { principal: 'ACADEMY/1', restoring: false, pending: null };
  // when / then: 입력창은 열려 있고, 로그인 전·복원 중·응답 대기 중에만 잠긴다
  assert.equal(composerBlocked(afterFailedApproval), false);
  assert.equal(composerBlocked({ ...afterFailedApproval, principal: null }), true);
  assert.equal(composerBlocked({ ...afterFailedApproval, restoring: true }), true);
  assert.equal(composerBlocked({ ...afterFailedApproval, pending: {} }), true);
});

test('given owner-named assistants when building the assistant list then only slot and cleaned name are sent', () => {
  // given
  const { assistantNames } = require('../../main/resources/static/js/codi_work_agent.js');
  const list = [
    { slot: 1, label: '  ChatGPT ', source: '비서 1', durableReceipt: true },
    { slot: 2, label: '예시\u0007 비서', source: '비서 2' },
    { slot: 3, label: '비서 3', source: '비서 3' },
    { slot: 4, label: '   ', source: '비서 4' },
  ];
  // when
  const result = assistantNames(list);
  // then
  assert.deepEqual(result, [{ slot: 1, name: 'ChatGPT' }, { slot: 2, name: '예시 비서' }]);
});

test('given invalid slots or a long name when building the assistant list then drop bad slots and cut the name at 20 chars', () => {
  // given
  const { assistantNames } = require('../../main/resources/static/js/codi_work_agent.js');
  const list = [{ slot: 0, label: '제미나이' }, { slot: 11, label: '제미나이' }, { slot: '2', label: '제미나이' },
    { slot: 5, label: '가'.repeat(25) }, null];
  // when
  const result = assistantNames(list);
  // then
  assert.deepEqual(result, [{ slot: 5, name: '가'.repeat(20) }]);
});

test('given ten registered assistants when building the list then slots 6 to 10 are sent and 11 is dropped', () => {
  // given: 비서 칸 10개(2026-12-11)
  const { assistantNames, assistantName } = require('../../main/resources/static/js/codi_work_agent.js');
  const list = [{ slot: 6, label: '예시 비서' }, { slot: 10, label: '다른 비서' }, { slot: 11, label: '넘친 비서' },
    { slot: 9, label: '비서 9' }];
  // when
  const result = assistantNames(list);
  // then: 기본 이름 「비서 9」·「비서 10」은 이름 없음
  assert.deepEqual(result, [{ slot: 6, name: '예시 비서' }, { slot: 10, name: '다른 비서' }]);
  assert.equal(assistantName('비서 10'), '');
});

test('given a card target for slot 10 when choosing handoff targets then slot 10 only, not slot 1', () => {
  // given: 끝 글자만 읽어 ASSISTANT_10을 1번으로 보던 길
  const { handoffTargets, assistantSlot } = require('../../main/resources/static/js/codi_work_agent.js');
  const available = [{ slot: 1, label: 'ChatGPT' }, { slot: 10, label: '예시 비서' }];
  // when
  const result = handoffTargets({ app: 'ASSISTANT_10', action: 'DELEGATE' }, available);
  // then
  assert.deepEqual(result.map(a => a.slot), [10]);
  assert.equal(assistantSlot('ASSISTANT_A'), 1);
  assert.equal(assistantSlot('ASSISTANT_B'), 2);
  assert.equal(assistantSlot('ASSISTANT_7'), 7);
  assert.equal(assistantSlot('ASSISTANT_11'), 0);
});

test('given no plugin list when building the assistant list then send nothing', () => {
  // given
  const { assistantNames, assistantName } = require('../../main/resources/static/js/codi_work_agent.js');
  // when
  const result = assistantNames(undefined);
  // then
  assert.deepEqual(result, []);
  assert.equal(assistantName(undefined), '');
  assert.equal(assistantName('비서 2'), '');
});

test('given a 502 while the server restarts when sending then wait once and send the same request again', async () => {
  // given: 첫 응답은 배포 중 502, 두 번째는 정상
  const { fetchAfterRestart } = require('../../main/resources/static/js/codi_work_agent.js');
  const statuses = [502, 200]; const waits = [];
  // when
  const response = await fetchAfterRestart(async () => ({ status: statuses.shift() }), async ms => { waits.push(ms); });
  // then: 4초 한 번 기다린 뒤 두 번째 응답을 쓴다
  assert.equal(response.status, 200);
  assert.deepEqual(waits, [4000]);
});

test('given a normal or client error response when sending then no retry', async () => {
  // given
  const { fetchAfterRestart } = require('../../main/resources/static/js/codi_work_agent.js');
  for (const status of [200, 409, 429]) {
    let calls = 0;
    // when
    const response = await fetchAfterRestart(async () => { calls++; return { status }; }, async () => {});
    // then
    assert.equal(response.status, status); assert.equal(calls, 1);
  }
});

test('given two 502 responses when sending then retry only once and keep the second failure', async () => {
  // given
  const { fetchAfterRestart } = require('../../main/resources/static/js/codi_work_agent.js');
  let calls = 0;
  // when
  const response = await fetchAfterRestart(async () => { calls++; return { status: 502 }; }, async () => {});
  // then
  assert.equal(response.status, 502); assert.equal(calls, 2);
});

test('given an approval result when deciding the share row then no lone 공유 button is added', () => {
  // given: 승인 뒤 입력창 위에 「공유」 한 줄만 남던 일(2026-12-11)
  const { shareRowWanted } = require('../../main/resources/static/js/codi_work_agent.js');
  const receipt = { message: '출결을 기록했어요.', cards: [] };
  // when
  const afterAction = shareRowWanted(receipt, true);
  // then
  assert.equal(afterAction, false);
});

test('given an empty or card-only answer when deciding the share row then it is hidden', () => {
  // given
  const { shareRowWanted } = require('../../main/resources/static/js/codi_work_agent.js');
  // when / then
  assert.equal(shareRowWanted({ message: '   ', cards: [] }), false);
  assert.equal(shareRowWanted({ message: undefined }), false);
  assert.equal(shareRowWanted(undefined), false);
  assert.equal(shareRowWanted({ message: '맡길게요', cards: [{ type: 'PHONE_ACTION' }] }), false);
  assert.equal(shareRowWanted({ message: '확인해 주세요', cards: [{ type: 'NOTICE', status: 'review_required' }] }), false);
});

test('given a normal answer with content when deciding the share row then 공유 is offered', () => {
  // given
  const { shareRowWanted } = require('../../main/resources/static/js/codi_work_agent.js');
  // when
  const wanted = shareRowWanted({ message: '설명회 일정을 정리했어요.', cards: [] });
  // then
  assert.equal(wanted, true);
});

test('given a share-screen name when sending assistant names then only the app name goes to Codi', () => {
  // given
  const { assistantName } = require('../../main/resources/static/js/codi_work_agent.js');
  // when / then
  assert.equal(assistantName('Claude에게 질문하기'), 'Claude');
  assert.equal(assistantName('피클'), '피클');
});

test('given ten registered assistants and a card for one when laying out the handoff card then one main button and the rest folded', () => {
  // given: 원장 실사용(2026-12-11) — 위임 카드에 비서 단추가 10개 가까이 줄지어 나온 일
  const { handoffLayout } = require('../../main/resources/static/js/codi_work_agent.js');
  const available = Array.from({ length: 10 }, (_, i) => ({ slot: i + 1, label: '가명 ' + (i + 1) }));
  // when
  const named = handoffLayout({ app: 'ASSISTANT_4', action: 'DELEGATE' }, available);
  const both = handoffLayout({ app: 'ASSISTANTS', action: 'DELEGATE' }, available);
  // then: 부른 비서 하나만 큰 단추, 나머지 9개는 「다른 비서」 안
  assert.equal(named.main.slot, 4);
  assert.equal(named.others.length, 9);
  assert.ok(!named.others.includes(named.main));
  assert.equal(both.main.slot, 1);
  assert.equal(both.others.length, 9);
});

test('given the named assistant is not on the device when laying out the handoff card then no main button and everything folded', () => {
  // given
  const { handoffLayout } = require('../../main/resources/static/js/codi_work_agent.js');
  const available = [{ slot: 1, label: '가명 1' }, { slot: 2, label: '가명 2' }];
  // when
  const layout = handoffLayout({ app: 'ASSISTANT_7', action: 'DELEGATE' }, available);
  // then
  assert.equal(layout.main, null);
  assert.equal(layout.others.length, 2);
  assert.deepEqual(handoffLayout({ app: 'ASSISTANT_A', action: 'DELEGATE' }, undefined), { main: null, others: [] });
});

test('given a handoff card when choosing its guidance then one short line that never asks to pick the app', () => {
  // given
  const { handoffHint } = require('../../main/resources/static/js/codi_work_agent.js');
  // when
  const claude = handoffHint('Claude');
  const other = handoffHint('가명 1');
  const shareOnly = handoffHint(null);
  // then: Claude는 사용자 요금제로 이어서 처리, 다른 비서는 보내기만, 줄바꿈 없는 한 줄
  assert.equal(claude, 'Claude에서 이어서 합니다 · 내 Claude 요금제로 처리');
  assert.equal(other, '누르면 가명 1에 지시가 채워져요 · 보내기만 눌러 주세요');
  for (const line of [claude, other, shareOnly]) {
    assert.ok(!line.includes('\n'));
    assert.ok(!/받을 앱과 대상|비서 앱이 열리면/.test(line));
  }
});

test('given a poll with no network or a restarting server when deciding then keep following the server turn', () => {
  // given
  const { transientPoll } = require('../../main/resources/static/js/codi_work_agent.js');
  // when / then
  assert.equal(transientPoll(null), true);
  for (const status of [502, 503, 504]) assert.equal(transientPoll({ status }), true);
  for (const status of [403, 500]) assert.equal(transientPoll({ status }), false);
});

test('given repeated transient poll failures when waiting then the interval grows up to ten seconds', () => {
  // given
  const { pollDelay } = require('../../main/resources/static/js/codi_work_agent.js');
  // when
  const delays = [0, 1, 2, 3, 10].map(n => pollDelay(n, 2000));
  // then
  assert.deepEqual(delays, [2000, 4000, 8000, 10000, 10000]);
});

test('given a draft saved for a sent turn when the device still holds that unanswered turn then the draft is not put back in the composer', () => {
  // given
  const { draftHeldByTurn } = require('../../main/resources/static/js/codi_work_agent.js');
  const draft = { text: '비서방 대화 정리해 줘', pendingId: 'turn-1', files: [] };
  // when / then
  assert.equal(draftHeldByTurn(draft, { requestId: 'turn-1' }), true);
  assert.equal(draftHeldByTurn(draft, { requestId: 'other' }), false);
  assert.equal(draftHeldByTurn(draft, null), false);
  assert.equal(draftHeldByTurn({ text: '쓰던 글', pendingId: null }, { requestId: 'turn-1' }), false);
});

test('given the server does not know a turn when deciding then resend only turns the server never accepted', () => {
  // given
  const { missingTurnAction } = require('../../main/resources/static/js/codi_work_agent.js');
  // when / then
  assert.equal(missingTurnAction({ requestId: 'turn-1' }), 'resend');
  assert.equal(missingTurnAction({ requestId: 'turn-1', accepted: true }), 'ask');
});

test('given 스트림이 끊긴 뒤 다시 붙은 결과 when 화면이 할 일을 고르면 then 서버가 실패라고 할 때만 실패 안내다', () => {
  // given
  const { followOutcome } = require('../../main/resources/static/js/codi_work_agent.js');
  // when / then: 서버가 끝낸 답은 그린다
  assert.equal(followOutcome({ answer: { conversationId: 'room', message: '비서방에 올렸어요.' } }), 'answer');
  // when / then: 서버가 받은 적 없는 턴은 같은 requestId로 한 번 다시 보낸다
  assert.equal(followOutcome({ missing: true }, { accepted: false }), 'resend');
  // when / then: 다시 보낸 뒤에도 모르거나, 받은 뒤 잃었으면(배포 재시작) 실패가 아니라 「다시 이어서」
  assert.equal(followOutcome({ missing: true }, { accepted: false, resent: true }), 'lost');
  assert.equal(followOutcome({ missing: true }, { accepted: true }), 'lost');
  // when / then: 서버가 실패라고 했을 때만 실패
  assert.equal(followOutcome({ error: '답변을 완료하지 못했습니다.' }, { accepted: true }), 'error');
  // when / then: 화면이 떠나 멈췄으면 아무것도 보이지 않는다(돌아오면 다시 붙음)
  assert.equal(followOutcome(null), 'stop');
});

test('given 서버가 받은 턴을 잃음 when 안내를 만들면 then 실패 문구가 아니라 다시 이어서로 고르게 한다', () => {
  // given
  const { LOST_TURN } = require('../../main/resources/static/js/codi_work_agent.js');
  // when / then
  assert.equal(LOST_TURN.label, '다시 이어서');
  assert.doesNotMatch(LOST_TURN.message, /완료하지 못했습니다|실패/);
  assert.match(LOST_TURN.message, /이어서/);
});

test('given a saved unanswered turn when resending then the same request id, text and photo sources go out again', () => {
  // given
  const { resendSubmission } = require('../../main/resources/static/js/codi_work_agent.js');
  const photo = new File([new Uint8Array([1])], 'exam.jpg', { type: 'image/jpeg' });
  const saved = { requestId: 'turn-1', text: '채점해 줘', files: [{ file: photo, name: 'exam.jpg', source: 'inbox-1' }],
    request: { requestId: 'turn-1', conversationId: 'room', message: '채점해 줘', brain: 'auto', attachmentSources: ['inbox-1'] } };
  // when
  const submission = resendSubmission(saved, [photo]);
  // then
  assert.deepEqual(submission.request, saved.request);
  assert.notEqual(submission.request, saved.request);
  assert.deepEqual(submission.photos, [photo]);
  assert.deepEqual(submission.originals, [photo]);
});

test('given an older saved turn without the request body when resending then rebuild it from the text and attachment sources', () => {
  // given
  const { resendSubmission } = require('../../main/resources/static/js/codi_work_agent.js');
  const photo = new File([new Uint8Array([1])], 'exam.jpg', { type: 'image/jpeg' });
  // when
  const withPhoto = resendSubmission({ requestId: 'turn-2', text: '', files: [{ file: photo, name: 'exam.jpg' }] }, [photo]);
  const textOnly = resendSubmission({ requestId: 'turn-3', text: '지난주 출결 분석해 줘', files: [] }, []);
  // then
  assert.deepEqual(withPhoto.request, { requestId: 'turn-2', message: '', attachmentSources: [null] });
  assert.deepEqual(textOnly, { request: { requestId: 'turn-3', message: '지난주 출결 분석해 줘' }, photos: null, originals: [] });
});

test('given 열어 둔 휴대폰 카드 when 앱이 돌아와 대화를 다시 그리면 then 저장된 열었음 상태를 읽어 같은 카드에 이어 보인다', () => {
  // given
  const { phoneCardOpened, markPhoneCardOpened, phoneHint } = require('../../main/resources/static/js/codi_work_agent.js');
  const values = new Map();
  const storage = { getItem: key => values.get(key) ?? null, setItem: (key, value) => values.set(key, value) };
  const calendar = { id:'card-1', type:'PHONE_ACTION', status:'phone_intent', phone:{ app:'CALENDAR', action:'ADD', target:'상담' } };
  const intent = { direct:true, share:false, primary:'direct', intent:true };
  assert.equal(phoneCardOpened('card-1', storage), false);
  assert.match(phoneHint(calendar, intent, false), /^아직 열지 않음/);
  // when
  markPhoneCardOpened('card-1', storage);
  // then
  assert.equal(phoneCardOpened('card-1', storage), true);
  assert.equal(phoneCardOpened('card-2', storage), false);
  assert.match(phoneHint(calendar, intent, true), /^열었음/);
});

test('given 저장소를 쓸 수 없는 기기 when 열었음 상태를 읽고 쓰면 then 오류 없이 열지 않은 것으로 본다', () => {
  // given
  const { phoneCardOpened, markPhoneCardOpened } = require('../../main/resources/static/js/codi_work_agent.js');
  const broken = { getItem: () => { throw new Error('blocked'); }, setItem: () => { throw new Error('blocked'); } };
  // when / then
  assert.doesNotThrow(() => markPhoneCardOpened('card-1', broken));
  assert.equal(phoneCardOpened('card-1', broken), false);
  assert.equal(phoneCardOpened('', undefined), false);
});

test('given 카톡 공유 카드 when 공유창을 연 뒤 다시 그리면 then 공유 단추 안내가 열었음으로 바뀐다', () => {
  // given
  const { phoneButtons, phoneHint } = require('../../main/resources/static/js/codi_work_agent.js');
  const kakao = { id:'k', type:'PHONE_ACTION', status:'phone_share_only',
    phone:{ app:'KAKAOTALK', action:'SEND', target:'우리 좋아', message:'테스트' } };
  const phone = phoneButtons(kakao, false, false);
  // when
  const before = phoneHint(kakao, phone, false), after = phoneHint(kakao, phone, true);
  // then
  assert.deepEqual(phone, { direct:false, share:true, primary:'share' });
  assert.match(before, /공유창에서/);
  assert.match(after, /^열었음/);
});

test('given 휴대폰 단추 누르기 승인 카드 when 단추 글을 정하면 then 「눌러도 돼요」·「취소」이고 기록·미기록 말이 없다', () => {
  // given
  const { reviewLabels } = require('../../main/resources/static/js/codi_work_agent.js');
  // when
  const tap = reviewLabels('PHONE_TAP', false);
  const ledger = reviewLabels('MCP', false);
  const batch = reviewLabels('ATTENDANCE_BATCH', true);
  // then
  assert.deepEqual(tap, { hint: '휴대폰에서 누르기 전이에요', approve: '눌러도 돼요', discard: '취소' });
  assert.doesNotMatch(Object.values(tap).join(' '), /기록/);
  assert.deepEqual(ledger, { hint: '승인 전 · 미기록', approve: '승인하고 기록', discard: '초안 취소' });
  assert.equal(batch.approve, '모두 기록 승인');
  assert.equal(reviewLabels('PHONE_CANCEL', false).approve, '진행 중인 작업 멈추기');
});

test('given 다른 비서 글을 읽은 뒤의 휴대폰 시작·다른 AI 기록 취소 카드 when 단추 글을 정하면 then 시작·취소 말로 보인다', () => {
  // given
  const { reviewLabels } = require('../../main/resources/static/js/codi_work_agent.js');
  // when
  const start = reviewLabels('PHONE_START', false);
  const undo = reviewLabels('UNDO', false);
  // then
  assert.deepEqual(start, { hint: '다른 비서의 글을 읽은 뒤의 요청이에요', approve: '휴대폰에서 시작', discard: '취소' });
  assert.deepEqual(undo, { hint: '10분 안에 취소할 수 있어요', approve: '기록 취소', discard: '그대로 두기' });
});

test('given 비서들에게 묻기 카드 when 단추 글을 정하면 then 기록 말 없이 「비서들에게 묻기」·취소', () => {
  // given / when
  const words = require('../../main/resources/static/js/codi_work_agent.js').reviewLabels('ASK_ASSISTANTS', false);
  // then
  assert.deepEqual(words, { hint: '비서 앱에 보내기 전이에요', approve: '비서들에게 묻기', discard: '취소' });
});

test('modelLabel: 관리자에게는 실제 모델 이름까지 보인다', () => {
  // given
  const { modelLabel } = require('../../main/resources/static/js/codi_work_agent.js');
  // when
  const admin = modelLabel('gpt-6.1-sol', true);
  const tutor = modelLabel('gpt-6.1-sol', false);
  // then
  assert.equal(admin, '처리한 AI · ChatGPT (gpt-6.1-sol)');
  assert.equal(tutor, '처리한 AI · ChatGPT');
});
test('given running thinking step when building live step line then label and headline only while running', () => {
  // given
  const { stepLine } = require('../../main/resources/static/js/codi_work_agent.js');
  // when / then
  assert.equal(stepLine({ index: 1, label: '생각 중', status: 'running', summary: '출결 기록 확인' }), '생각 중 · 출결 기록 확인');
  assert.equal(stepLine({ index: 1, label: '생각 중', status: 'running', summary: '' }), '생각 중');
  assert.equal(stepLine({ index: 1, label: '생각 중', status: 'done', summary: '생각을 정리했습니다.' }), '');
  assert.equal(stepLine(null), '');
});
test('given many text deltas in one frame when batching preview then markup is drawn once per frame', () => {
  // given
  const { frameBatcher } = require('../../main/resources/static/js/codi_work_agent.js');
  const frames = [];
  let draws = 0;
  const draw = frameBatcher(() => { draws++; }, fn => frames.push(fn));
  // when
  draw(); draw(); draw();
  frames.shift()();
  draw();
  frames.shift()();
  // then
  assert.equal(draws, 2);
  assert.equal(frames.length, 0);
});
test('given queued frame when preview is cancelled then the late frame draws nothing', () => {
  // given
  const { frameBatcher } = require('../../main/resources/static/js/codi_work_agent.js');
  const frames = [];
  let draws = 0;
  const draw = frameBatcher(() => { draws++; }, fn => frames.push(fn));
  draw();
  // when
  draw.cancel();
  frames.shift()();
  // then
  assert.equal(draws, 0);
});

test('given 다시 그린 대화의 기억 카드 when 상태를 보면 then 그대로면 [취소]가 남고 취소·수정된 카드는 취소됨·고친 기억으로 [취소] 없이 보인다', () => {
  // given: 다른 앱에 갔다 돌아와 대화를 다시 그렸을 때 서버가 준 「기억했어요」 카드들
  const { memoryCardState } = require('../../main/resources/static/js/codi_work_agent.js');
  const saved = { id: 'm1', type: 'MEMORY_SAVED', summary: '기억했어요: 목표 · 비서실장', choices: [{ id: 'OWNER', label: '취소' }], status: 'saved' };
  const cancelled = { ...saved, choices: [], status: 'cancelled' };
  const changed = { ...saved, choices: [], status: 'changed' };
  // when
  const states = [saved, cancelled, changed].map(memoryCardState);
  // then
  assert.deepEqual(states[0], { cancellable: true, note: '' });
  assert.deepEqual(states[1], { cancellable: false, note: '취소됨' });
  assert.equal(states[2].cancellable, false);
  assert.match(states[2].note, /고친 기억/);
});

test('given 다시 그린 대화 when 기억 카드를 그리면 then 방금 받은 답과 같은 render 경로로 카드와 [취소]가 그려진다', () => {
  // given: 화면 코드
  const source = require('node:fs').readFileSync(require.resolve('../../main/resources/static/js/codi_work_agent.js'), 'utf8');
  // when: 대화 복원은 저장된 턴의 cards를 그대로 render에 넘긴다
  const replay = source.includes('render({ conversationId, message: turn.reply || \'\', cards: turn.cards');
  // then: 기억 카드 분기는 상태를 보고 [취소]를 붙인다
  assert.equal(replay, true);
  assert.match(source, /card\.type === 'MEMORY_SAVED'[\s\S]*memoryCardState\(card\)[\s\S]*if \(state\.cancellable\) box\.append\(cancel\)/);
});

test('given 보낸 뒤 코디가 일하는 중 when 보내기 단추를 그리면 then ↑ 대신 ■ 정지가 되고, 끝나면 다시 ↑ 가 된다', () => {
  // given
  const { sendButtonMode } = require('../../main/resources/static/js/codi_work_agent.js');
  const working = { principal: 'owner', pending: { requestId: 'turn-1' } };
  // when / then
  assert.equal(sendButtonMode(working), 'stop');
  assert.equal(sendButtonMode({ ...working, pending: null }), 'send');
  assert.equal(sendButtonMode({ ...working, principal: null }), 'send');
});
