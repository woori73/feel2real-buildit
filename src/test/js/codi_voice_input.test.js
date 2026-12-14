const { test } = require('node:test');
const assert = require('node:assert/strict');
const { createVoiceInput, soundsFinished, talkQuietMs, TALK_END_MS, TALK_PAUSE_MS, insertTranscript, segmentText, trackPartial, sessionTail, useContinuous, fallback, offlineStop } = require('../../main/resources/static/js/codi_voice_input.js');

function fixture(overrides = {}, callbacks = {}) {
  let value = '기존 메모', done, fail, listener, current = true;
  const timers = new Map();
  const history = [], messages = [], writes = [], starts = [];
  let stops = 0, removed = 0;
  const plugin = {
    available: async () => ({ available: true }),
    checkPermissions: async () => ({ speechRecognition: 'granted' }),
    requestPermissions: async () => ({ speechRecognition: 'granted' }),
    addListener: async (_, callback) => { listener = callback; return { remove: async () => { removed++; } }; },
    start: options => { starts.push(options); return new Promise((resolve, reject) => { done = resolve; fail = reject; }); },
    stop: async () => { stops++; }, ...overrides
  };
  const controller = createVoiceInput({ ...callbacks, plugin, maxLength: 10000, current: () => current,
    readDraft: () => ({ value, start: value.length, end: value.length }),
    writeDraft: text => { value = text; writes.push(text); }, state: s => history.push(s), message: s => messages.push(s),
    schedule: (callback, ms) => { timers.set(ms, callback); return ms; }, unschedule: id => timers.delete(id) });
  return { controller, history, messages, writes, starts, value: () => value, stops: () => stops, removed: () => removed,
    edit: text => { value = text; }, invalidate: () => { current = false; },
    result: (matches, extra) => done({ matches, ...extra }), fail: (error = 'not printed') => fail(new Error(error)), failWith: error => fail(error), event: status => listener({ status }), timeout: (ms = 30000) => timers.get(ms)() };
}
const tick = () => new Promise(resolve => setImmediate(resolve));
async function started(f) { const promise = f.controller.start(); await new Promise(resolve => setImmediate(resolve)); return { promise }; }

test('given 선택 영역·기존 입력 when 전사 삽입 then 나머지 입력 보존·길이 제한', () => {
  // given / when / then
  assert.equal(insertTranscript({ value: '다음 기존 부탁', start: 3, end: 5 }, ['휴원 안내'], 2000), '다음 휴원 안내 부탁');
  assert.equal(insertTranscript({ value: '', start: 0, end: 0 }, ['  민수 결석했어  '], 2000), '민수 결석했어');
  assert.equal(insertTranscript({ value: 'a'.repeat(2000), start: 2000, end: 2000 }, ['추가'], 2000), null);
  assert.equal(insertTranscript({ value: '', start: 0, end: 0 }, [], 2000), null);
});
test('given 시스템 인식 when 최종 텍스트 then 입력만 채움·한국어·중간결과 미사용', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  f.event('stopped'); f.result(['민수 결석했어']); await tick();
  f.result(['아직 기록하지 말고']); await tick();
  f.controller.cancel(); f.result(['늦은 문장']); await promise;
  // then
  assert.equal(f.value(), '기존 메모 민수 결석했어 아직 기록하지 말고'); assert.equal(f.writes.length, 2);
  assert.equal(f.starts.length, 3);
  for (const options of f.starts) assert.deepEqual(options, { language: 'ko-KR', maxResults: 1, partialResults: false, popup: false });
  assert.ok(f.history.includes('converting')); assert.equal(f.removed(), 1); assert.equal(f.stops(), 2);
  assert.equal(f.controller.isRunning(), false);
});
test('given 권한 거부 when 마이크 then 앱 권한 안내·입력 보존·인식 미시작', async () => {
  // given
  const f = fixture({ checkPermissions: async () => ({ speechRecognition: 'denied' }), requestPermissions: async () => ({ speechRecognition: 'denied' }) });
  // when
  await f.controller.start();
  // then
  assert.equal(f.starts.length, 0); assert.deepEqual(f.messages, ['설정 → 앱 → 코디 → 권한에서 마이크를 허용해 주세요']); assert.equal(f.value(), '기존 메모');
});
test('given 최초 권한 when 인식을 재시작하면 then 권한 요청은 1회', async () => {
  // given
  let requests = 0;
  const f = fixture({ checkPermissions: async () => ({ speechRecognition: 'prompt' }), requestPermissions: async () => { requests++; return { speechRecognition: 'granted' }; } });
  // when
  const { promise } = await started(f); f.result(['확인']); await tick(); f.controller.cancel(); f.result([]); await promise;
  // then
  assert.equal(requests, 1); assert.equal(f.starts.length, 2);
});
test('given 미지원 when 마이크 then 안내·인식 호출 0', async () => {
  // given
  const f = fixture({ available: async () => ({ available: false }) });
  // when
  await f.controller.start();
  // then
  assert.equal(f.starts.length, 0); assert.equal(f.messages[0], '이 휴대폰에서 음성 인식을 찾지 못했습니다. 키보드 마이크를 써 주세요');
});
test('given 인식 중 when 취소 후 늦은 결과 then 입력 변경 0·리스너 제거', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  f.controller.cancel(); f.result(['학원 자료']); await promise;
  // then
  assert.deepEqual(f.writes, []); assert.equal(f.removed(), 1); assert.equal(f.stops(), 2);
});
test('given 인식 중 when 세션 무효화 then 늦은 전사 폐기', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  f.invalidate(); f.result(['학생 이름']); await promise;
  // then
  assert.deepEqual(f.writes, []); assert.deepEqual(f.messages, []);
});
test('given 인식 중 when 직접 타이핑 then 사용자가 수정한 원문 보존', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  f.edit('수정한 원문'); f.result(['음성 결과']); await promise;
  // then
  assert.equal(f.value(), '수정한 원문'); assert.deepEqual(f.writes, []); assert.match(f.messages[0], /입력 내용이 바뀌어/);
});
test('given 인식 오류 when 거절 then 원시 오류·전사 노출 없이 일반 안내', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  f.fail(); await tick(); f.fail(); await promise;
  // then
  assert.deepEqual(f.messages, [fallback]); assert.equal(f.stops(), 2); assert.equal(f.removed(), 1);
});
test('given 응답 없는 인식 when 시간 초과 then 중단·기존 입력 보존', async () => {
  // given
  const f = fixture({}, { mode:"talk" }), { promise } = await started(f);
  // when
  f.timeout(); f.result(['늦은 결과']); await promise;
  // then
  assert.equal(f.stops(), 2); assert.deepEqual(f.writes, []); assert.match(f.messages[0], /시간이 끝났습니다/);
});
test('given 듣는 중 when 마이크 재탭 then 새 인식 없이 취소', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  await f.controller.start(); f.result(['늦은 결과']); await promise;
  // then
  assert.equal(f.starts.length, 1); assert.deepEqual(f.writes, []); assert.equal(f.controller.isRunning(), false);
});

test('given 브리지 또는 음성 기능이 없는 앱 when 마이크를 누르면 then 최신 앱 설치 안내', async () => {
  const messages = [];
  const voice = createVoiceInput({ plugin:null, current:() => true, readDraft:() => ({ value:'' }),
    state:() => {}, message:text => messages.push(text), writeDraft:() => assert.fail('unexpected transcript') });
  await voice.start();
  assert.deepEqual(messages, ['앱을 최신 버전으로 다시 설치해 주세요']);
});

test('given 권한 허용 후 회수 when 인식 시작이 거절되면 then 권한 설정 안내', async () => {
  const f = fixture({ start:async () => { throw Error('Missing permission'); } });
  await f.controller.start();
  assert.deepEqual(f.messages, ['설정 → 앱 → 코디 → 권한에서 마이크를 허용해 주세요']);
  assert.deepEqual(f.writes, []);
});

test('given 첫 실패 뒤 확정 문장 when 다시 두 번 연속 실패 then 문장을 보존하고 정지', async () => {
  const f = fixture(), { promise } = await started(f);
  f.fail('No match'); await tick(); f.result(['첫 문장']); await tick();
  f.result([]); await tick(); f.fail('No match'); await promise;
  assert.equal(f.value(), '기존 메모 첫 문장');
  assert.equal(f.starts.length, 4);
  assert.equal(f.controller.isRunning(), false);
  assert.match(f.messages.at(-1), /두 번 연속/);
});
test('given 전화 모드에서 한 문장 확정 후 when 2분 상한 then 뒤늦은 결과를 버린다', async () => {
  const f = fixture({}, {mode:'talk'}), { promise } = await started(f);
  f.result(['받은 문장']); await tick(); f.timeout(120000); f.result(['추가 문장']); await promise;
  assert.deepEqual(f.writes, ['기존 메모 받은 문장']);
  assert.equal(f.controller.isRunning(), false);
});
test('given 첫 문장 확정 후 when 다음 문장이 10000자를 초과 then 앞 문장만 유지', async () => {
  const f = fixture(), { promise } = await started(f);
  f.result(['첫 문장']); await tick(); f.result(['가'.repeat(10000)]); await promise;
  assert.deepEqual(f.writes, ['기존 메모 첫 문장']);
  assert.equal(f.controller.isRunning(), false);
});

test('given 긴 말의 첫 구간 when 전송 후 마지막 확정 결과 도착 then 끝 단어까지 보존', async () => {
  const f = fixture({finish:async () => {}}), {promise} = await started(f);
  f.result(['오늘 우리 학원 할 일']); await tick();
  f.event('started');
  const completed = f.controller.finish();
  f.result(['정리해 줘']);
  assert.equal(await completed,true);
  await promise;
  assert.equal(f.value(),'기존 메모 오늘 우리 학원 할 일 정리해 줘');
});

test('given WebView 중간 결과 when 브라우저 최종 결과 후 종료 then 마지막 단어 포함', async () => {
  const { browserPlugin } = require('../../main/resources/static/js/codi_voice_input.js');
  let recognizer;
  class Speech { start() { recognizer=this; } stop() { this.onend(); } }
  const plugin = browserPlugin(Speech), result = plugin.start();
  const part = (transcript,isFinal) => Object.assign([{transcript}], {isFinal});
  recognizer.onresult({resultIndex:0,results:[part('오늘 우리 학원 할 일',true),part('정리',false)]});
  recognizer.onresult({resultIndex:1,results:[part('오늘 우리 학원 할 일',true),part('정리해 줘',true)]});
  await plugin.finish();
  assert.deepEqual(await result,{matches:['오늘 우리 학원 할 일 정리해 줘']});
});

test('given partial 지원 APK when 오늘 뒤에 잠깐 멈추고 계속 말해 문장을 끝내면 then 기다리지 않고 바로 확정', async()=>{
  const handlers={}, finalized=[], previews=[];
  const f=fixture({available:async()=>({available:true,partialWithFinal:true}),
    addListener:async(name,callback)=>{handlers[name]=callback;return {remove:()=>{}};}
  },{mode:'talk',onFinalized:x=>finalized.push(x),interim:x=>previews.push(x)});
  const {promise}=await started(f);
  assert.equal(f.starts[0].partialResults,true);assert.equal(f.starts[0].waitForFinal,true);
  handlers.partialResults({matches:['오늘']});
  assert.deepEqual(previews,['오늘']);assert.deepEqual(f.writes,[]);
  f.result(['오늘']); await tick();
  handlers.listeningState({status:'started'});
  // when: 「오늘」은 끝난 말이 아니라 다시 듣고, 끝난 문장이 확정되면 다시 기다리지 않는다.
  assert.deepEqual(finalized,[]);
  f.result(['2학기 기말 직보 수업을 한다']);await promise;
  // then
  assert.deepEqual(finalized,['기존 메모 오늘 2학기 기말 직보 수업을 한다']);
  assert.equal(f.starts.length,2);
});

test('given 앞 어절 확정 when 네트워크 오류 then 기존 글만 남고 자동 전송용 결과 없음',async()=>{
  const finalized=[];let failures=0;
  const f=fixture({},{onFinalized:x=>finalized.push(x),onFailure:()=>failures++});
  const {promise}=await started(f);f.result(['오늘']);await tick();f.fail('Network error');await promise;
  assert.equal(f.value(),'기존 메모 오늘');assert.equal(failures,1);assert.deepEqual(finalized,[]);
});

test('given 받아쓰기에서 첫 구간 확정 when 다음 구간이 늦게 시작해도 then 두 구간을 이어 쓰고 수동 종료한다',async () => {
  const handlers = {}, finalized = [];
  const f = fixture({
    available:async () => ({available:true, partialWithFinal:true, readyEvents:true}),
    addListener:async (name,fn) => { handlers[name]=fn; return {remove(){}}; }
  },{onFinalized:text=>finalized.push(text)});
  const {promise}=await started(f);
  handlers.listeningState({status:'ready'});
  handlers.listeningState({status:'started'});
  handlers.listeningState({status:'stopped'});
  f.result(['오늘 가람중 2학년']); await tick();
  assert.equal(f.starts.length,2);
  handlers.listeningState({status:'ready'});
  assert.deepEqual(finalized,[]);
  f.result(['누리중 2학년 직보 수업']); await tick();
  assert.equal(f.controller.isRunning(),true);
  assert.equal(f.value(),'기존 메모 오늘 가람중 2학년 누리중 2학년 직보 수업');
  const ended = f.controller.finish();
  f.result([]);
  assert.equal(await ended,true);
  await promise;
});

test('given 전화 모드의 첫 구간 when 다음 인식기가 준비되기 전 then 재시작 대기를 침묵으로 세지 않는다',async () => {
  const handlers = {}, timers = new Map(), finalized=[];
  let resolve, draft='';
  const plugin={
    available:async()=>({available:true,readyEvents:true}),
    checkPermissions:async()=>({speechRecognition:'granted'}),
    addListener:async(name,fn)=>{handlers[name]=fn;return {remove(){}};},
    start:()=>new Promise(done=>{resolve=done;}), stop:()=>resolve?.({matches:[]})
  };
  const c=createVoiceInput({plugin,mode:'talk',maxLength:2000,current:()=>true,
    readDraft:()=>({value:draft,start:0,end:0}),writeDraft:v=>{draft=v;},
    onFinalized:text=>finalized.push(text),state(){},message(){},
    schedule:(fn,ms)=>{timers.set(ms,fn);return ms;},unschedule:id=>timers.delete(id)});
  const running=c.start(); await tick();
  resolve({matches:['오늘 가람중 2학년']}); await tick();
  assert.equal(timers.has(TALK_PAUSE_MS),false);
  handlers.listeningState({status:'ready'});
  assert.equal(timers.has(TALK_PAUSE_MS),true);
  handlers.listeningState({status:'started'}); assert.equal(timers.has(TALK_PAUSE_MS),false);
  resolve({matches:['누리중 2학년 직보 수업']}); await tick();
  handlers.listeningState({status:'ready'}); timers.get(TALK_PAUSE_MS)();
  await running;
  assert.deepEqual(finalized,['오늘 가람중 2학년 누리중 2학년 직보 수업']);
});

test('given 전화 모드 리스너 등록 중 취소 when 받아쓰기를 즉시 시작 then 이전 리스너와 마이크를 먼저 반납', async () => {
  const events = [];
  let registered, released, first = true;
  const plugin = {
    available: async () => ({ available: true, partialWithFinal: true }),
    checkPermissions: async () => ({ speechRecognition: 'granted' }),
    async addListener(name) {
      events.push('add ' + name);
      if (first) {
        first = false;
        await new Promise(resolve => { registered = resolve; });
      }
      return { remove: () => { events.push('remove ' + name); } };
    },
    async stop() {
      events.push('stop');
      if (events.includes('remove partialResults') && !released) {
        await new Promise(resolve => { released = resolve; });
      }
    },
    start: async () => { events.push('listen'); throw Error('Missing permission'); }
  };
  const options = { plugin, current: () => true, readDraft: () => ({value:''}), state() {}, message() {} };
  const talk = createVoiceInput({...options, mode:'talk'}), mic = createVoiceInput(options);
  const talking = talk.start(); await tick();
  talk.cancel();
  const dictating = mic.start(); await tick();
  assert.deepEqual(events, ['stop', 'add partialResults']);
  registered(); await tick();
  assert.deepEqual(events.slice(-2), ['remove partialResults', 'stop']);
  released(); await Promise.all([talking, dictating]);
  assert.deepEqual(events.slice(4), ['stop', 'add partialResults', 'add listeningState', 'listen',
    'remove partialResults', 'remove listeningState', 'stop']);
});

// 앱을 새로 연 뒤 첫 마이크: 인식 서비스가 차가워 마이크가 늦게 열리거나, 열리기 전에 오류로 끝난다.
function coldFixture(extra = {}) {
  const handlers = {};
  const f = fixture({
    available: async () => ({ available: true, partialWithFinal: true, readyEvents: true }),
    addListener: async (name, fn) => { handlers[name] = fn; return { remove() {} }; }, ...extra
  });
  const failCode = (message, code) => f.failWith(Object.assign(new Error(message), { code }));
  return { f, handlers, failCode };
}

test('given 첫 마이크 when Android가 아직 준비 전 then 「준비 중」이고 ready 뒤에만 「듣는 중」', async () => {
  // given
  const { f, handlers } = coldFixture();
  // when
  const { promise } = await started(f);
  // then
  assert.equal(f.history.at(-1), 'requesting');
  assert.ok(!f.history.includes('listening'));
  handlers.listeningState({ status: 'ready' });
  assert.equal(f.history.at(-1), 'listening');
  f.controller.cancel(); f.result([]); await promise;
});

test('given 첫 마이크 when 준비 전 오류(차가운 인식기) then 표준 인식기로 한 번 다시 시작해 받아쓴다', async () => {
  // given
  const { f, handlers, failCode } = coldFixture();
  const { promise } = await started(f);
  // when
  failCode('error from server', 'SPEECH_BEFORE_READY_11'); await tick();
  // then
  assert.equal(f.starts.length, 2);
  assert.equal(f.starts[0].preferOnDevice, undefined);
  assert.equal(f.starts[1].preferOnDevice, false);
  assert.deepEqual(f.messages, []);
  handlers.listeningState({ status: 'ready' });
  f.result(['내일 보강 안내']); await tick();
  assert.equal(f.value(), '기존 메모 내일 보강 안내');
  f.controller.cancel(); f.result([]); await promise;
});

test('given 표준 인식기로 바꾼 뒤 when 또 준비 전 오류 then 더 바꾸지 않고 기존 실패 처리로 끝난다', async () => {
  const { f, failCode } = coldFixture();
  const { promise } = await started(f);
  failCode('error from server', 'SPEECH_BEFORE_READY_11'); await tick();
  failCode('error from server', 'SPEECH_BEFORE_READY_11'); await tick();
  failCode('error from server', 'SPEECH_BEFORE_READY_11'); await tick();
  await promise;
  assert.ok(f.starts.slice(1).every(options => options.preferOnDevice === false));
  assert.ok(f.starts.length <= 3);
  assert.equal(f.controller.isRunning(), false);
  assert.deepEqual(f.messages, [fallback]);
});

test('given 준비된 뒤 when 오류 then 인식기를 바꾸지 않는다(침묵·실패는 기존 규칙)', async () => {
  const { f, handlers, failCode } = coldFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  failCode('No speech input', 'SPEECH_6'); await tick();
  f.timeout(300); await tick(); // 조용한 마이크는 잠깐 쉬고 같은 인식기로 다시 듣는다
  assert.equal(f.starts.length, 2);
  assert.ok(f.starts.every(options => options.preferOnDevice === undefined));
  f.controller.cancel(); f.result([]); await promise;
});

test('given 이번만 허용 권한 when 권한 창이 떠 있는 동안 then 화면 숨김으로 취소하지 않도록 대기 중임을 알린다', async () => {
  // given
  let grant;
  const f = fixture({ checkPermissions: async () => ({ speechRecognition: 'prompt' }),
    requestPermissions: () => new Promise(resolve => { grant = resolve; }) });
  // when
  const { promise } = await started(f);
  // then
  assert.equal(f.controller.awaitingPermission(), true);
  grant({ speechRecognition: 'granted' }); await tick(); await tick();
  assert.equal(f.controller.awaitingPermission(), false);
  assert.equal(f.starts.length, 1);
  f.controller.cancel(); f.result([]); await promise;
});

// 실사용(폴드6): 열 단어쯤에서 말풍선이 멈추고, 그 사이 말이 빠졌다. 들린 말은 버리지 않는다.
function partialFixture(extra = {}, callbacks = {}) {
  const handlers = {}, previews = [];
  const f = fixture({
    available: async () => ({ available: true, partialWithFinal: true, readyEvents: true }),
    addListener: async (name, fn) => { handlers[name] = fn; return { remove() {} }; }, ...extra
  }, { interim: text => previews.push(text), ...callbacks });
  return { f, handlers, previews, partial: text => handlers.partialResults({ matches: [text] }) };
}

test('given segmentText when 확정이 비었거나 중간 결과의 앞부분뿐이면 then 들린 말을 쓰고, 고친 확정은 확정을 쓴다', () => {
  // given / when / then
  assert.equal(segmentText(undefined, '오늘 가람중 2학년'), '오늘 가람중 2학년');
  assert.equal(segmentText('', '  '), '');
  assert.equal(segmentText('오늘 가람중', '오늘 가람중 2학년 직보'), '오늘 가람중 2학년 직보');
  assert.equal(segmentText('오늘가람중.', '오늘 가람중 2학년'), '오늘 가람중 2학년');
  assert.equal(segmentText('일정 확인', '이 정 확인해'), '일정 확인');
  assert.equal(segmentText('오늘 가람중 2학년 수업', '오늘 가람중'), '오늘 가람중 2학년 수업');
});

test('given 중간 결과가 보인 구간 when 확정 없이 No match로 끝나면 then 그 말을 넣고 바로 다음 구간을 듣는다', async () => {
  // given
  const { f, handlers, partial } = partialFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  // when
  partial('오늘 가람중 2학년 직보 수업은'); f.fail('No match'); await tick();
  // then
  assert.equal(f.value(), '기존 메모 오늘 가람중 2학년 직보 수업은');
  assert.equal(f.starts.length, 2);
  assert.equal(f.controller.isRunning(), true);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 중간 결과 뒤 No match가 두 번 when 계속 말하면 then 실패로 멈추지 않고 두 구간 모두 넣는다', async () => {
  // given
  const { f, partial } = partialFixture();
  const { promise } = await started(f);
  // when
  partial('첫째 말'); f.fail('No match'); await tick();
  partial('둘째 말'); f.result([]); await tick();
  // then
  assert.equal(f.value(), '기존 메모 첫째 말 둘째 말');
  assert.equal(f.controller.isRunning(), true);
  assert.ok(!f.messages.some(text => /두 번 연속/.test(text)));
  f.controller.cancel(); f.result([]); await promise;
});

test('given 중간 결과가 더 긴 구간 when 확정이 앞부분만 오면 then 끝 단어까지 넣는다', async () => {
  // given
  const { f, partial } = partialFixture();
  const { promise } = await started(f);
  // when
  partial('내일 보강 안내 문자 써 줘'); f.result(['내일 보강 안내']); await tick();
  // then
  assert.equal(f.value(), '기존 메모 내일 보강 안내 문자 써 줘');
  f.controller.cancel(); f.result([]); await promise;
});

test('given 한 구간 확정 뒤 when 다음 구간 중간 결과 then 미리보기는 받아쓴 말과 지금 말을 함께 보여 준다', async () => {
  // given
  const { f, partial, previews } = partialFixture();
  const { promise } = await started(f);
  partial('오늘 가람중'); f.result(['오늘 가람중 2학년']); await tick();
  // when
  partial('직보 수업');
  // then
  assert.deepEqual(previews, ['오늘 가람중', '오늘 가람중 2학년 직보 수업']);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 듣던 인식기가 오래 조용했다 when 말 없이 끝나면 then 기다리지 않고, 바로 끝나면 0.3초 쉰다', async () => {
  // given
  let clock = 0;
  const { f, handlers } = partialFixture({}, { now: () => clock });
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  // when: 5초 들은 뒤 침묵 종료
  clock = 5000; f.fail('No match'); await tick();
  // then
  assert.equal(f.starts.length, 2);
  // when: 시작하자마자 침묵 종료
  f.fail('No speech input'); await tick();
  // then
  assert.equal(f.starts.length, 2);
  f.timeout(300); await tick();
  assert.equal(f.starts.length, 3);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 중간 결과만 보인 채 when 마이크를 다시 눌러 끝내고 확정이 비면 then 그 말을 넣고 완료', async () => {
  // given
  const { f, partial } = partialFixture({ finish: async () => {} });
  const { promise } = await started(f);
  partial('학부모 상담 일정 잡아 줘');
  // when
  const ended = f.controller.finish(); f.fail('No match');
  // then
  assert.equal(await ended, true);
  await promise;
  assert.equal(f.value(), '기존 메모 학부모 상담 일정 잡아 줘');
});

test('given 전화 모드 중간 결과 when 네트워크 오류 then 그 차례를 버리고 입력은 그대로', async () => {
  // given
  const { f, partial } = partialFixture({}, { mode: 'talk' });
  const { promise } = await started(f);
  partial('내일 수업');
  // when
  f.fail('Network error'); await promise;
  // then
  assert.deepEqual(f.writes, []);
  assert.deepEqual(f.messages, [fallback]);
});

test('given 받아쓰기 중간 결과 when 네트워크 오류 then 들린 말은 넣고 계속 듣는다', async () => {
  // given
  const { f, partial } = partialFixture();
  const { promise } = await started(f);
  partial('수납 현황 보여');
  // when
  f.fail('Network error'); await tick();
  // then
  assert.equal(f.value(), '기존 메모 수납 현황 보여');
  assert.equal(f.starts.length, 2);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 브라우저 인식 when 앞부분 확정·뒷부분 미확정 then 미리보기는 전체 문장', () => {
  // given
  const { browserPlugin } = require('../../main/resources/static/js/codi_voice_input.js');
  let recognizer; const previews = [];
  class Speech { start() { recognizer = this; } }
  const plugin = browserPlugin(Speech);
  plugin.addListener('partialResults', event => previews.push(event.matches[0]));
  void plugin.start();
  const part = (transcript, isFinal) => Object.assign([{ transcript }], { isFinal });
  // when
  recognizer.onresult({ results: [part('오늘 우리 학원', true), part('할 일', false)] });
  // then
  assert.deepEqual(previews, ['오늘 우리 학원 할 일']);
});

// Android 13+ continuous dictation: one session through pauses, each segment written as it arrives.
function continuousFixture(extra = {}, callbacks = {}) {
  return partialFixture({
    available: async () => ({ available: true, partialWithFinal: true, readyEvents: true, segmentedSession: true }),
    finish: async () => {}, ...extra
  }, callbacks);
}
const segment = (handlers, text) => handlers.segmentResults({ matches: [text] });
const ended = { segmented: true }; // what the bridge resolves when a segmented session ends

test('given sessionTail when 늦은 중간 결과·누적 텍스트·새 말이 오면 then 아직 쓰지 않은 말만 돌려준다', () => {
  // given
  const written = '오늘 가람중 2학년', last = '2학년';
  // when / then
  assert.equal(sessionTail('', '', '  첫 말  '), '첫 말');
  assert.equal(sessionTail(written, last, '2학년'), '');
  assert.equal(sessionTail(written, last, '2학'), '');
  assert.equal(sessionTail(written, last, '오늘 가람중 2학년, 직보 수업'), '직보 수업');
  assert.equal(sessionTail(written, last, '직보 수업'), '직보 수업');
  assert.equal(sessionTail(written, last, undefined), '');
});

test('given useContinuous when 받아쓰기·안드로이드 13 다리면 then 연속 모드, 아니면 기존 구간 반복', () => {
  // given
  const plugin = {};
  const modern = { partialWithFinal: true, segmentedSession: true };
  // when / then
  assert.equal(useContinuous(plugin, modern, 'dictation'), true);
  assert.equal(useContinuous(plugin, modern, 'talk'), false);
  assert.equal(useContinuous(plugin, { partialWithFinal: true }, 'dictation'), false);
  assert.equal(useContinuous(plugin, { partialWithFinal: true, segmentedSession: false }, 'dictation'), false);
  assert.equal(useContinuous(plugin, undefined, 'dictation'), false);
});

test('given 연속 모드 when 쉬어 가며 말해 구간이 차례로 오면 then 순서대로 바로 입력하고 한 세션을 유지한다', async () => {
  // given
  const { f, handlers, partial, previews } = continuousFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  // when
  partial('오늘 가람중'); segment(handlers, '오늘 가람중 2학년');
  partial('직보 수업은'); segment(handlers, '직보 수업은 3시');
  partial('보강도');
  // then
  assert.equal(f.value(), '기존 메모 오늘 가람중 2학년 직보 수업은 3시');
  assert.equal(f.starts.length, 1);
  assert.equal(f.starts[0].segmented, true);
  assert.equal(previews.at(-1), '오늘 가람중 2학년 직보 수업은 3시 보강도');
  f.controller.cancel(); f.result([]); await promise;
});

test('given 연속 모드 when 중간 결과 뒤 같은 구간 확정·늦은 같은 중간 결과가 오면 then 두 번 쓰지 않는다', async () => {
  // given
  const { f, handlers, partial, previews } = continuousFixture();
  const { promise } = await started(f);
  // when
  partial('민수 결석했어'); segment(handlers, '민수 결석했어');
  partial('민수 결석했어'); segment(handlers, '민수 결석했어');
  // then
  assert.equal(f.value(), '기존 메모 민수 결석했어');
  assert.equal(f.writes.length, 1);
  assert.deepEqual(previews, ['민수 결석했어', '민수 결석했어']);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 연속 모드 when 세션이 끝날 때 확정 안 된 중간 결과가 남으면 then 그 말도 넣고 다음 세션을 바로 연다', async () => {
  // given
  const { f, handlers, partial } = continuousFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  segment(handlers, '내일 보강 안내');
  // when
  partial('문자 써 줘'); f.result([], ended); await tick();
  // then
  assert.equal(f.value(), '기존 메모 내일 보강 안내 문자 써 줘');
  assert.equal(f.starts.length, 2);
  assert.equal(f.controller.isRunning(), true);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 연속 모드 when 오래 조용해 세션이 끝나면 then 실패로 보지 않고 다음 세션을 연다', async () => {
  // given
  let clock = 0;
  const { f, handlers } = continuousFixture({}, { now: () => clock });
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  segment(handlers, '첫째 말'); handlers.partialResults({ matches: ['첫째 말'] });
  // when: 세 번 연달아 조용히 끝난다
  for (let i = 0; i < 3; i++) { clock += 10000; f.result([], ended); await tick(); }
  // then
  assert.equal(f.value(), '기존 메모 첫째 말');
  assert.equal(f.starts.length, 4);
  assert.ok(!f.messages.some(text => /두 번 연속/.test(text)));
  f.controller.cancel(); f.result([]); await promise;
});

test('given 연속 모드 when 마이크를 다시 눌러 끝내면 then 받아쓴 구간을 지키고 완료한다', async () => {
  // given
  const { f, handlers } = continuousFixture();
  const { promise } = await started(f);
  segment(handlers, '학부모 상담 일정 잡아 줘');
  // when
  const done = f.controller.finish(); f.result([], ended);
  // then
  assert.equal(await done, true);
  await promise;
  assert.equal(f.value(), '기존 메모 학부모 상담 일정 잡아 줘');
  assert.equal(f.controller.isRunning(), false);
});

test('given 연속 모드를 두 인식기 모두 준비 전에 거부 when 시작하면 then 기존 구간 반복으로 다시 듣고, 다음 탭도 기존 방식', async () => {
  // given
  const { f, handlers } = continuousFixture();
  const { promise } = await started(f);
  const refuse = () => f.failWith(Object.assign(new Error('Client side error'), { code: 'SPEECH_BEFORE_READY_5' }));
  // when: 휴대폰 안 인식기와 표준 인식기가 차례로 연속 모드를 거부한다
  refuse(); await tick();
  refuse(); await tick();
  handlers.listeningState({ status: 'ready' });
  f.result(['결석 기록해 줘']); await tick();
  // then
  assert.equal(f.starts[0].segmented, true);
  assert.equal(f.starts[1].segmented, true);
  assert.equal(f.starts[1].preferOnDevice, false);
  assert.equal(f.starts[2].segmented, undefined);
  assert.equal(f.starts[2].preferOnDevice, false);
  assert.equal(f.value(), '기존 메모 결석 기록해 줘');
  f.controller.cancel(); f.result([]); await promise;
  // when: 같은 다리로 다시 누른다
  const again = await started(f);
  // then
  assert.equal(f.starts.at(-1).segmented, undefined);
  f.controller.cancel(); f.result([]); await again.promise;
});

test('given 연속 모드를 못 쓰는 다리 when 받아쓰면 then 기존 구간 반복을 쓰고 segmented를 보내지 않는다', async () => {
  // given
  const { f, partial } = partialFixture();
  const { promise } = await started(f);
  // when
  partial('오늘 수업'); f.result(['오늘 수업']); await tick();
  // then
  assert.equal(f.value(), '기존 메모 오늘 수업');
  assert.equal(f.starts.length, 2);
  for (const options of f.starts) assert.equal(options.segmented, undefined);
  f.controller.cancel(); f.result([]); await promise;
});

// 긴 받아쓰기(약 10단어): 인식기가 중간 결과를 새로 시작하거나, 확정에 마지막 부분만 담아 보내도 앞말을 잃지 않는다.
const FIRST = '오늘 가람중 2학년 직보 수업은 세 시에 시작하고 교재는 기출 모음집으로';
const SECOND = '숙제는 30쪽까지 내 줘';

test('given segmentText when 확정이 들린 말의 끝부분만이면 then 앞말을 지우지 않는다', () => {
  // given
  const heard = FIRST + ' ' + SECOND;
  // when / then
  assert.equal(segmentText(SECOND, heard), heard);
  assert.equal(segmentText('숙제는 30쪽까지 내 줘.', heard), heard);
  assert.equal(segmentText(SECOND, SECOND, [FIRST]), FIRST + ' ' + SECOND);
  assert.equal(segmentText('숙제는 서른 쪽까지 내 줘', '숙제는 30쪽까지', [FIRST]), FIRST + ' 숙제는 서른 쪽까지 내 줘');
  assert.equal(segmentText(FIRST + ' ' + SECOND, '숙제는', [FIRST]), FIRST + ' ' + SECOND);
  assert.equal(segmentText('', SECOND, [FIRST]), FIRST + ' ' + SECOND);
});

test('given trackPartial when 중간 결과가 처음부터 다시 시작되면 then 앞말을 덩어리로 보관하고, 고침·짧은 반복은 덩어리로 보지 않는다', () => {
  // given
  const empty = [];
  // when / then: 처음 듣는 말
  assert.deepEqual(trackPartial(empty, '', '오늘'), { chunks: [], heard: '오늘' });
  // when / then: 이어 말함
  assert.deepEqual(trackPartial(empty, '오늘', '오늘 가람중'), { chunks: [], heard: '오늘 가람중' });
  // when / then: 인식기가 새로 시작(짧고 다르게 시작)
  assert.deepEqual(trackPartial(empty, FIRST, '숙제는'), { chunks: [FIRST], heard: '숙제는' });
  // when / then: 앞부분만 다시 온 늦은 결과는 더 긴 말을 유지
  assert.deepEqual(trackPartial(empty, FIRST, '오늘 가람중'), { chunks: [], heard: FIRST });
  // when / then: 비슷한 길이의 고침은 바꿔 쓴다
  assert.deepEqual(trackPartial(empty, '이 정 확인해', '일정 확인해'), { chunks: [], heard: '일정 확인해' });
  assert.deepEqual(trackPartial(empty, FIRST, '  '), { chunks: [], heard: FIRST });
});

test('given 구간 반복 받아쓰기 when 약 10단어 뒤 중간 결과가 새로 시작되고 확정에 뒷말만 오면 then 기존 입력 뒤에 전부 남는다', async () => {
  // given
  const { f, partial, previews } = partialFixture();
  const { promise } = await started(f);
  // when
  partial('오늘 가람중 2학년'); partial(FIRST); partial('숙제는'); partial(SECOND);
  f.result([SECOND]); await tick();
  // then
  assert.equal(f.value(), '기존 메모 ' + FIRST + ' ' + SECOND);
  assert.equal(previews.at(-1), FIRST + ' ' + SECOND);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 구간 반복 받아쓰기 when 중간 결과는 전부인데 확정이 뒷말만이면 then 전부 넣고 다음 구간도 뒤에 붙인다', async () => {
  // given
  const { f, partial } = partialFixture();
  const { promise } = await started(f);
  // when: 1구간
  partial(FIRST); partial(FIRST + ' ' + SECOND); f.result([SECOND]); await tick();
  // when: 인식기 재시작 뒤 2구간
  partial('그리고 내일은'); f.result(['그리고 내일은 휴강']); await tick();
  // then
  assert.equal(f.value(), '기존 메모 ' + FIRST + ' ' + SECOND + ' 그리고 내일은 휴강');
  assert.equal(f.starts.length, 3);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 연속 모드 when 한 구간 안에서 중간 결과가 새로 시작되고 구간 확정이 뒷말만이면 then 앞말을 지우지 않고 다음 구간을 잇는다', async () => {
  // given
  const { f, handlers, partial } = continuousFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  // when
  partial(FIRST); partial('숙제는'); partial(SECOND); segment(handlers, SECOND);
  partial('그리고'); segment(handlers, '그리고 내일은 휴강');
  // then
  assert.equal(f.value(), '기존 메모 ' + FIRST + ' ' + SECOND + ' 그리고 내일은 휴강');
  assert.equal(f.starts.length, 1);
  f.controller.cancel(); f.result([], ended); await promise;
});

test('given 전화 모드 when 긴 말 뒤 확정이 뒷말만이면 then 그 차례에 말 전체가 들어간다', async () => {
  // given
  const { f, partial } = partialFixture({}, { mode: 'talk' });
  const { promise } = await started(f);
  // when
  partial(FIRST); partial('숙제는'); f.result([SECOND]); await tick();
  // then
  assert.equal(f.value(), '기존 메모 ' + FIRST + ' ' + SECOND);
  f.controller.cancel(); f.result([]); await promise;
});

// 문장 중간의 짧은 쉼에서 받아쓰기가 끝나던 문제(「코디에게 비서방 대화 / 요약해줘」).
test('given 연속 모드를 휴대폰 안 인식기가 준비 전에 거부 when 시작하면 then 연속 모드를 버리지 않고 표준 인식기로 연속 듣기를 한다', async () => {
  // given
  const { f, handlers, partial } = continuousFixture();
  const { promise } = await started(f);
  // when
  f.failWith(Object.assign(new Error('Client side error'), { code: 'SPEECH_BEFORE_READY_5' })); await tick();
  handlers.listeningState({ status: 'ready' });
  partial('코디에게 비서방 대화'); segment(handlers, '코디에게 비서방 대화');
  partial('요약해줘'); segment(handlers, '요약해줘');
  // then
  assert.equal(f.starts.length, 2);
  assert.equal(f.starts[1].segmented, true);
  assert.equal(f.starts[1].preferOnDevice, false);
  assert.equal(f.value(), '기존 메모 코디에게 비서방 대화 요약해줘');
  assert.deepEqual(f.messages, []);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 연속 모드 when 휴대폰 안 인식기가 짧은 쉼에서 확정 한 번으로 끝내면 then 그 말을 넣고 표준 인식기로 이어 듣는다', async () => {
  // given: 0.4.11 앱의 휴대폰 안 인식기가 연속 모드를 무시하고 쉼에서 확정을 돌려준다
  const { f, handlers, partial } = continuousFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  // when
  partial('코디에게 비서방 대화'); f.result(['코디에게 비서방 대화']); await tick();
  handlers.listeningState({ status: 'ready' });
  partial('요약해줘'); segment(handlers, '요약해줘');
  // then
  assert.equal(f.value(), '기존 메모 코디에게 비서방 대화 요약해줘');
  assert.equal(f.writes.length, 2);
  assert.equal(f.starts.length, 2);
  assert.equal(f.starts[0].preferOnDevice, undefined);
  assert.equal(f.starts[1].segmented, true);
  assert.equal(f.starts[1].preferOnDevice, false);
  assert.equal(f.controller.isRunning(), true);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 연속 모드 when 오래 조용해 세션이 끝나면 then 인식기를 바꾸지 않는다', async () => {
  // given
  let clock = 0;
  const { f, handlers } = continuousFixture({}, { now: () => clock });
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  segment(handlers, '보강 안내');
  // when
  clock += 10000; f.result([], ended); await tick();
  // then
  assert.equal(f.starts.length, 2);
  assert.equal(f.starts[1].preferOnDevice, undefined);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 연속 모드 when 마이크를 다시 눌러 끝내고 마지막 확정이 오면 then 인식기를 바꾸지 않고 한 번만 쓴다', async () => {
  // given: 앱(네이티브)이 쉼 뒤에도 같은 호출로 이어 듣고, 끝낼 때만 확정을 돌려준다
  const { f, handlers } = continuousFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  segment(handlers, '코디에게 비서방 대화'); segment(handlers, '요약해줘');
  // when
  const done = f.controller.finish(); f.result(['요약해줘']);
  // then
  assert.equal(await done, true);
  await promise;
  assert.equal(f.value(), '기존 메모 코디에게 비서방 대화 요약해줘');
  assert.equal(f.starts.length, 1);
});

// Claude-app-like dictation (live): words go into the draft as they are heard, pauses do not end the tap,
// a busy recognizer is retried quietly and the end of a tap adds no status line.
function liveFixture(extra = {}) {
  const { f, handlers, partial } = continuousFixture(extra, { live: true });
  const failCode = (message, code) => f.failWith(Object.assign(new Error(message), { code }));
  return { f, handlers, partial, failCode };
}

test('given 실시간 받아쓰기 when 말하는 중 중간 결과가 오면 then 입력창에 바로 보이고 확정이 그 자리를 바꾼다', async () => {
  // given
  const { f, handlers, partial } = liveFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  // when
  partial('오늘 가람중');
  const shown = f.value();
  partial('오늘 가람중 이 학년');
  segment(handlers, '오늘 가람중 2학년');
  // then
  assert.equal(shown, '기존 메모 오늘 가람중');
  assert.equal(f.value(), '기존 메모 오늘 가람중 2학년');
  assert.deepEqual(f.messages, []);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 실시간 받아쓰기 when 쉬었다가 이어 말하면 then 세션 하나로 앞말 뒤에 쌓이고 계속 듣는다', async () => {
  // given
  const { f, handlers, partial } = liveFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  // when
  partial('내일 보강'); segment(handlers, '내일 보강');
  partial('안내문 써 줘');
  // then
  assert.equal(f.value(), '기존 메모 내일 보강 안내문 써 줘');
  assert.equal(f.starts.length, 1);
  assert.equal(f.controller.isRunning(), true);
  assert.equal(f.history.at(-1), 'listening');
  f.controller.cancel(); f.result([]); await promise;
});

test('given 연속 받아쓰기 when 인식을 시작하면 then 알림음을 끄는 quiet를 함께 요청한다', async () => {
  // given
  const { f } = liveFixture();
  // when
  const { promise } = await started(f);
  // then
  assert.equal(f.starts[0].segmented, true);
  assert.equal(f.starts[0].quiet, true);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 실시간 받아쓰기 when 인식기가 바쁨(8) 오류로 끊기면 then 안내 없이 잠깐 뒤 다시 듣고 받아쓴 말은 남는다', async () => {
  // given
  const { f, handlers, partial, failCode } = liveFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  segment(handlers, '오늘 출결');
  // when
  failCode('RecognitionService busy', 'SPEECH_BEFORE_READY_8'); await tick();
  f.timeout(300); await tick();
  // then
  assert.equal(f.starts.length, 2);
  assert.deepEqual(f.messages, []);
  assert.equal(f.controller.isRunning(), true);
  partial('정리해 줘');
  assert.equal(f.value(), '기존 메모 오늘 출결 정리해 줘');
  f.controller.cancel(); f.result([]); await promise;
});

test('given 실시간 받아쓰기 when 인터넷이 끊겨(2) 다시 들어도 또 끊기면 then 짧은 한 줄만 보이고 받아쓴 글은 그대로 둔다', async () => {
  // given
  const { f, handlers, partial, failCode } = liveFixture({ available: async () => ({ available: true, partialWithFinal: true, readyEvents: true }) });
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  partial('학부모 상담');
  // when
  failCode('Network error', 'SPEECH_2'); await tick();
  failCode('Network error', 'SPEECH_2'); await tick();
  failCode('Network error', 'SPEECH_2'); await promise;
  // then
  assert.deepEqual(f.messages, [offlineStop]);
  assert.equal(f.value(), '기존 메모 학부모 상담');
  assert.equal(f.controller.isRunning(), false);
});

test('given 실시간 받아쓰기 when 마이크로 멈춰 마지막 확정이 오면 then 확인 안내 줄 없이 끝난다', async () => {
  // given
  const { f, handlers, partial } = liveFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  partial('민수 결석');
  // when
  const done = f.controller.finish();
  segment(handlers, '민수 결석했어'); f.result([], ended);
  // then
  assert.equal(await done, true);
  await promise;
  assert.equal(f.value(), '기존 메모 민수 결석했어');
  assert.deepEqual(f.messages, []);
  assert.equal(f.controller.isRunning(), false);
});

test('given 실시간 받아쓰기 when 멈춘 뒤 확정이 오지 않으면 then 보이던 글을 두고 조용히 끝난다', async () => {
  // given
  const { f, handlers, partial } = liveFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  partial('수업 자료');
  // when
  const done = f.controller.finish();
  f.timeout(2000);
  // then
  assert.equal(await done, false);
  f.result([]); await promise;
  assert.equal(f.value(), '기존 메모 수업 자료');
  assert.deepEqual(f.messages, []);
  assert.equal(f.controller.isRunning(), false);
});

// 전화 모드는 사용자가 말을 마치면 ↑ 없이 코디에 보낸다. 확정된 말이 있는 차례는 다음 재시작이 실패해도 그 말로 끝낸다.
function talkFixture(mode) {
  const handlers = {}, timers = new Map(), finalized = [], messages = [];
  let resolve, reject, draft = '', starts = 0;
  const plugin = {
    available: async () => ({ available: true, partialWithFinal: true, readyEvents: true, segmentedSession: true }),
    checkPermissions: async () => ({ speechRecognition: 'granted' }),
    addListener: async (name, fn) => { handlers[name] = fn; return { remove() {} }; },
    start: () => { starts++; return new Promise((ok, no) => { resolve = ok; reject = no; }); },
    stop: async () => { resolve?.({ matches: [] }); }, finish: async () => {}
  };
  const controller = createVoiceInput({ plugin, mode, maxLength: 2000, current: () => true,
    readDraft: () => ({ value: draft, start: draft.length, end: draft.length }), writeDraft: v => { draft = v; },
    onFinalized: text => finalized.push(text), state() {}, message: m => messages.push(m),
    schedule: (fn, ms) => { timers.set(ms, fn); return ms; }, unschedule: id => timers.delete(id) });
  return { controller, handlers, timers, finalized, messages, draft: () => draft, starts: () => starts,
    say: async words => {
      handlers.listeningState({ status: 'ready' }); handlers.listeningState({ status: 'started' });
      handlers.partialResults({ matches: [words] }); handlers.listeningState({ status: 'stopped' });
      resolve({ matches: [words] }); await tick(); await tick();
    },
    fail: (message, code) => { const error = new Error(message); error.code = code; reject(error); } };
}

test('given 전화 모드에서 말을 확정 when 다음 인식기가 바쁨·클라이언트 오류로 끝나면 then 그 말로 차례를 끝내 자동 전송된다', async () => {
  for (const [message, code] of [['RecognitionService busy', 'SPEECH_BEFORE_READY_8'], ['Client side error', 'SPEECH_5']]) {
    // given
    const f = talkFixture('talk');
    const running = f.controller.start(); await tick(); await tick();
    await f.say('관악캠퍼스가 맞다');
    // when
    f.fail(message, code); await running;
    // then
    assert.deepEqual(f.finalized, ['관악캠퍼스가 맞다']);
    assert.ok(!f.messages.includes(fallback));
    assert.equal(f.controller.isRunning(), false);
  }
});

test('given 전화 모드에서 말을 확정 when 다음 인식기가 네트워크 오류 then 보내지 않고 글은 입력창에 남긴다', async () => {
  // given
  const f = talkFixture('talk');
  const running = f.controller.start(); await tick(); await tick();
  await f.say('오늘 해야 하는');
  // when: 인터넷이 끊기면 보내도 실패한다.
  f.fail('Network error', 'SPEECH_2'); await running;
  // then
  assert.deepEqual(f.finalized, []);
  assert.equal(f.draft(), '오늘 해야 하는');
  assert.deepEqual(f.messages, [fallback]);
});

test('given 전화 모드에서 말을 확정 when 잡음으로 다시 말이 시작된 뒤 확인 없이 끝나면 then 확정된 말로 차례를 끝낸다', async () => {
  // given
  const f = talkFixture('talk');
  const running = f.controller.start(); await tick(); await tick();
  await f.say('내일 오후');
  f.handlers.listeningState({ status: 'ready' }); f.handlers.listeningState({ status: 'started' });
  f.handlers.listeningState({ status: 'stopped' });
  // when: 끝나지 않은 말 뒤 쉼 → 마지막 말 확인 요청 → 인식기는 「No match」
  f.timers.get(TALK_PAUSE_MS)(); await tick();
  f.fail('No match', 'SPEECH_7'); await running;
  // then
  assert.deepEqual(f.finalized, ['내일 오후']);
  assert.ok(!f.messages.some(m => /마지막 말을 확인하지 못했습니다/.test(m)));
});

test('given 마이크(받아쓰기) 모드에서 말을 확정 when 다음 인식기가 바쁨 오류 then 자동 전송 없이 조용히 다시 듣는다', async () => {
  // given
  const f = talkFixture('dictation');
  const running = f.controller.start(); await tick(); await tick();
  await f.say('관악캠퍼스가 맞다');
  // when
  f.fail('RecognitionService busy', 'SPEECH_8'); await tick(); f.timers.get(300)(); await tick(); await tick();
  // then: 글은 입력창에 그대로, 보내기는 사용자가 ↑ 로 한다.
  assert.deepEqual(f.finalized, []);
  assert.equal(f.draft(), '관악캠퍼스가 맞다');
  assert.equal(f.controller.isRunning(), true);
  assert.equal(f.starts(), 3);
  f.controller.cancel(); await running;
});

test('given 전화 대화 when 말을 마치고 다음 인식기 재시작이 실패해도 then ↑ 없이 코디에 보내고 다음 듣기로 이어 간다', async () => {
  // given: 화면과 같은 연결(createVoiceInput 전화 모드 → createTalkLoop)
  const { createTalkLoop } = require('../../main/resources/static/js/codi_voice_talk.js');
  const fixtures = [], sent = [], spoken = [], states = [];
  // 화면의 listen()처럼 한 차례를 듣고 확정된 말로 끝나면 그 말을, 아니면 안내를 돌려준다.
  const listen = () => {
    const f = talkFixture('talk');
    fixtures.push(f);
    return f.controller.start().then(() => {
      if (!f.finalized.length) throw new Error(f.messages.at(-1) || 'empty');
      return f.finalized.at(-1);
    });
  };
  const loop = createTalkLoop({ listen, send: async text => { sent.push(text); return '네, 관악캠퍼스로 안내할게요.'; },
    speak: async text => { spoken.push(text); }, state: s => states.push(s), message() {}, maxMisses: 1 });
  // when
  loop.start(); await tick(); await tick(); await tick();
  await fixtures[0].say('관악캠퍼스가 맞다');
  fixtures[0].fail('RecognitionService busy', 'SPEECH_BEFORE_READY_8');
  for (let i = 0; i < 10; i++) await tick();
  // then
  assert.deepEqual(sent, ['관악캠퍼스가 맞다']);
  assert.deepEqual(spoken, ['네, 관악캠퍼스로 안내할게요.']);
  assert.equal(fixtures.length, 2);
  assert.equal(states.at(-1), 'listening');
  loop.stop(); fixtures[1].controller.cancel(); await tick();
});

// 전화 모드 말 끝 판단(원장 실사용 2026-12-13: 말을 마친 뒤 한참 있다가 보내짐).
test('given 한국어 말끝 when soundsFinished·talkQuietMs then 끝난 문장은 1초, 조사·연결어미·명사로 멈춘 말은 더 기다린다', () => {
  // given
  const finished = ['응', '네', '아니', '좋아', '내일 세 시에 상담 잡아 줘', '오늘 할 일 알려 주세요', '관악캠퍼스가 맞다',
    '수업 끝났어?', '고마워', '그거 어때 ', '확인했습니다.'];
  const unfinished = ['오늘', '오늘 수업은', '숙제 내 주고', '그래서', '학생 이름을', '내일 오후', '그런데', '2학년', ''];
  // when / then
  for (const text of finished) {
    assert.equal(soundsFinished(text), true, text);
    assert.equal(talkQuietMs(text), TALK_END_MS, text);
  }
  for (const text of unfinished) {
    assert.equal(soundsFinished(text), false, text);
    assert.equal(talkQuietMs(text), TALK_PAUSE_MS, text);
  }
  assert.ok(TALK_END_MS <= 1500 && TALK_PAUSE_MS < 2500);
});

test('given 전화 모드 when 끝난 문장의 중간 결과 뒤 조용하면 then 1초 뒤 마지막 말을 확인해 바로 보낸다', async () => {
  // given
  const f = talkFixture('talk');
  const running = f.controller.start(); await tick(); await tick();
  f.handlers.listeningState({ status: 'ready' }); f.handlers.listeningState({ status: 'started' });
  // when
  f.handlers.partialResults({ matches: ['내일 세 시에 상담 잡아 줘'] });
  // then: 1초 쉼 창만 있다(예전 2.5초 창 없음)
  assert.equal(f.timers.has(TALK_END_MS), true);
  assert.equal(f.timers.has(2500), false);
  f.timers.get(TALK_END_MS)(); await tick();
  f.fail('No match', 'SPEECH_7'); await running;
  assert.deepEqual(f.finalized, ['내일 세 시에 상담 잡아 줘']);
});

test('given 전화 모드 when 조사로 멈춘 중간 결과 then 더 긴 쉼 창으로 말을 끊지 않는다', async () => {
  // given
  const f = talkFixture('talk');
  const running = f.controller.start(); await tick(); await tick();
  f.handlers.listeningState({ status: 'ready' }); f.handlers.listeningState({ status: 'started' });
  // when
  f.handlers.partialResults({ matches: ['내일 수업은'] });
  // then
  assert.equal(f.timers.has(TALK_PAUSE_MS), true);
  assert.equal(f.timers.has(TALK_END_MS), false);
  // when: 이어서 말해 문장을 끝내면 짧은 창으로 바뀐다
  f.handlers.partialResults({ matches: ['내일 수업은 쉬어요'] });
  // then
  assert.equal(f.timers.has(TALK_END_MS), true);
  f.controller.cancel(); await running;
});

test('given 전화 모드 when 인식기가 끝난 문장을 확정 then 다시 듣지 않고 바로 차례를 끝낸다', async () => {
  // given
  const f = talkFixture('talk');
  const running = f.controller.start(); await tick(); await tick();
  // when
  await f.say('출석 체크해 줘'); await running;
  // then
  assert.deepEqual(f.finalized, ['출석 체크해 줘']);
  assert.equal(f.starts(), 1);
  assert.equal(f.controller.isRunning(), false);
});

test('given 마이크(받아쓰기) 모드 when 끝난 문장을 확정 then 자동으로 끝내지 않고 계속 듣는다', async () => {
  // given
  const f = talkFixture('dictation');
  const running = f.controller.start(); await tick(); await tick();
  // when
  await f.say('출석 체크해 줘');
  // then
  assert.deepEqual(f.finalized, []);
  assert.equal(f.controller.isRunning(), true);
  f.controller.cancel(); await running;
});
