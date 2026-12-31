(function () {
  'use strict';
  const endpoint = '/api/dashboard/codi-agent/conversation';
  const SEND_ICON = '<svg aria-hidden="true" viewBox="0 0 24 24"><path d="M12 19V5m-6 6 6-6 6 6"/></svg>';
  const STOP_ICON = '<svg aria-hidden="true" viewBox="0 0 24 24"><rect x="7" y="7" width="10" height="10" rx="1.5" fill="currentColor" stroke="none"/></svg>';
  const STOPPED_NOTE = '멈췄어요. 이어서 하려면 다시 말씀해 주세요.';
  function payload(requestId, conversationId, message, action) {
    // 이 기기에서 휴대폰 조작을 쓸 수 있는지 매 요청 알린다. 언제 쓸지는 서버의 모델이 뜻으로 판단한다(낱말 검사 없음).
    return { requestId, ...(conversationId ? { conversationId } : {}), ...(action ? { action } : { message }),
      ...(globalThis.codiPhoneReady === true ? { phoneReady: true } : {}) };
  }
  // 지금 대화(conversation 없음) 또는 지난 대화 목록에서 연 대화를 읽는 주소.
  function sessionUrl(conversation) {
    return '/api/dashboard/codi-agent/session' + (conversation ? '?conversation=' + encodeURIComponent(conversation) : '');
  }
  // 거래내역 파일(엑셀·CSV)은 그림으로 바꾸지 않고 확장자만 살려 보낸다. 서버가 장부 초안 도구로 읽는다.
  function statementExtension(file) {
    return file?.name?.match(/\.(xlsx|xls|csv)$/i)?.[1]?.toLowerCase() || null;
  }
  globalThis.codiStatementExtension = statementExtension;
  function requestBody(request, photos) {
    if (!photos) return { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(request) };
    const body = new FormData();
    body.set('request', new Blob([JSON.stringify(request)], { type: 'application/json' }));
    // A generic part name strips the original filename, which can carry a student's name.
    let index = 0;
    for (const file of photos) {
      const statement = statementExtension(file);
      const suffix = statement || {'image/jpeg':'jpg','image/png':'png','image/webp':'webp','application/pdf':'pdf'}[file.type] || 'bin';
      body.append('photos', file, (statement ? 'statement-' : 'photo-') + (++index) + '.' + suffix);
    }
    return { body };
  }
  async function preparePhoto(file) {
    if (file.type === 'application/pdf' || /\.pdf$/i.test(file.name) || statementExtension(file)) return file;
    const bitmap = await createImageBitmap(file);
    try {
      const scale = Math.min(1, 2000 / Math.max(bitmap.width, bitmap.height));
      const maxBytes = 5 * 1024 * 1024;
      if (scale === 1 && file.size <= maxBytes) {
        // EXIF orientation must be baked into the pixels before the server removes metadata.
        const tags = new TextDecoder('latin1').decode(await file.arrayBuffer());
        if (!/Exif|EXIF|eXIf/.test(tags)) return file;
      }
      const canvas = document.createElement('canvas');
      canvas.width = Math.max(1, Math.round(bitmap.width * scale));
      canvas.height = Math.max(1, Math.round(bitmap.height * scale));
      const drawing = canvas.getContext('2d');
      drawing.fillStyle = 'white';
      drawing.fillRect(0, 0, canvas.width, canvas.height);
      drawing.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
      const encode = (type, quality) => new Promise((resolve, reject) => canvas.toBlob(blob =>
        blob ? resolve(blob) : reject(new Error('사진을 준비하지 못했습니다.')), type, quality));
      const lossless = await encode('image/png');
      return lossless.size <= maxBytes ? lossless : await encode('image/jpeg', 0.95);
    } finally { bitmap.close(); }
  }
  async function readAnswer(response, preview, onTool = () => {}) {
    if (!response.headers.get('Content-Type')?.includes('application/x-ndjson')) return response.json();
    const reader = response.body.getReader(), decoder = new TextDecoder();
    let pending = '', answer;
    try {
      while (true) {
        const {value, done} = await reader.read();
        pending += decoder.decode(value, {stream: !done});
        const lines = pending.split('\n');
        pending = lines.pop();
        for (const line of lines) {
          const frame = JSON.parse(line);
          if (frame.error) throw new Error(frame.error);
          if (typeof frame.text === 'string') preview(frame.text);
          if (frame.tool) onTool(frame.tool);
          if (frame.answer) answer = frame.answer;
        }
        if (done) break;
      }
    } finally { reader.releaseLock(); }
    // 답 없이 끝난 스트림은 연결이 끊긴 것이다. 서버는 같은 턴을 계속 처리하므로 화면은 다시 붙는다(lost).
    if (!answer || pending.trim()) throw Object.assign(new Error(failure()), { lost: true });
    return answer;
  }
  function failure(status, code) {
    if (status === 403 && code === 'CODI_APP_NOT_READY') return '이 학원의 코디 업무는 준비 중입니다.';
    return ({ 400: '연락처와 개인 식별 정보를 빼고 요청을 확인해 주세요.', 403: '원장·사업체 권한을 확인해 주세요.',
      409: '업무 상태가 달라졌습니다. 새 요청으로 다시 확인해 주세요.', 410: '학원 업무 대화가 만료됐습니다. 새 메시지로 시작해 주세요.',
      429: '지금은 AI 사용 한도에 도달했습니다. 잠시 후 다시 확인해 주세요.',
      502: '코디를 새로 고치는 중일 수 있습니다. 몇 초 뒤 같은 요청으로 다시 확인해 주세요.',
      503: '학원 업무 서비스가 아직 연결되지 않았습니다.' })[status] || '연결을 확인하고 같은 요청을 다시 확인해 주세요.';
  }
  // 휴대폰 카드(PHONE_ACTION, 공유 방식과 공용 형식 phone={app,action,target,message,record})의 버튼.
  // 카드가 와도 아무것도 실행하지 않는다. [휴대폰에서 직접 실행]은 시연 앱 + 직접 조작 준비일 때만 보이고,
  // [공유로 보내기]는 항상 보인다. 먼저 권할 방식은 서버 상태(phone_direct / phone_share / phone_share_only)를 따른다.
  // 휴대폰 기본 기능(알람·타이머·일정·지도·전화·문자·메일): 코디 앱이 공식 방법으로 기본 앱을 연다. 시연·스토어 앱 공통.
  const INTENT_APPS = new Set(['ALARM', 'TIMER', 'CALENDAR', 'NAVIGATE', 'PHONE', 'SMS', 'EMAIL']);
  function phoneButtons(card, ready, intents) {
    if (card?.type !== 'PHONE_ACTION' || !card.phone?.app) return null;
    // 기본 기능: 코디 앱(CodiIntents)이 있을 때만 [휴대폰에서 직접 실행]. 공유는 쓰지 않는다.
    if (INTENT_APPS.has(card.phone.app)) return { direct: intents === true, share: false, primary: 'direct', intent: true };
    const direct = card.phone.action !== 'DELEGATE' && ready === true && card.status !== 'phone_share_only';
    const share = card.phone.app !== 'ROBOT'; // 로봇청소기는 공유할 수 없다.
    return { direct, share, primary: direct && card.status === 'phone_direct' ? 'direct' : 'share' };
  }
  // 휴대폰 카드를 한 번 열었는지(이 기기에만, 카드 id별). 앱이 다른 앱에 갔다 돌아와 대화를 서버 기준으로 다시 그려도
  // 카드·버튼은 그대로 두고 「열었음」 상태만 이어 보인다. 저장소를 못 쓰면 열지 않은 것으로 본다(카드는 그대로 보임).
  const PHONE_OPENED = 'codi-phone-opened:';
  /** 진단 정보의 모델 표시. 관리자에게는 실제 모델 이름(예: gpt-6.1-sol)까지 보인다. */
  function modelLabel(model, admin) {
    const family = model.startsWith('claude-') ? 'Claude' : /^gpt-|^o[1-9]/.test(model) ? 'ChatGPT' : model;
    return '처리한 AI · ' + family + (admin && family !== model ? ' (' + model + ')' : '');
  }
  function phoneCardOpened(id, storage = globalThis.localStorage) {
    try { return Boolean(id) && storage?.getItem(PHONE_OPENED + id) === '1'; } catch (_) { return false; }
  }
  function markPhoneCardOpened(id, storage = globalThis.localStorage) {
    try { if (id) storage?.setItem(PHONE_OPENED + id, '1'); } catch (_) { /* 표시만 못 남긴다 */ }
  }
  // 휴대폰 카드 아래 한 줄. opened면 이미 연 상태를 알린다(버튼은 남아 다시 열 수 있다).
  function phoneHint(card, phone, opened) {
    if (phone.intent) {
      if (!phone.direct) return '휴대폰 코디 앱에서 열 수 있어요';
      return opened ? '열었음 · 저장·통화·전송은 열린 앱에서 직접 눌러 주세요'
        : '아직 열지 않음 · 저장·통화·전송은 열린 앱에서 직접 눌러 주세요';
    }
    if (card.phone.action === 'DELEGATE') return handoffHint(null);
    if (opened) return '열었음 · 받을 앱에서 직접 보내 주세요. 다시 열려면 버튼을 누르세요.';
    return phone.share && !phone.direct
      ? '공유창에서 받을 앱과 대상을 고른 뒤 직접 보내 주세요.'
      : '아직 보내지 않음 · 방식을 고르고 승인해 주세요';
  }
  // 외부 AI 비서에게 넘기기: 위임 카드의 대상(비서 A·B·둘 다) 중 기기에 설치·설정된 비서만 버튼이 된다. 넘기는 길은 그 앱의
  // 공식 공유 화면(ACTION_SEND)뿐이고, 보내기는 원장이 그 앱에서 직접 누른다.
  // 외부 비서 칸 수(기기 비서 설정과 같다). 1~5는 예전 뜻 그대로다.
  const MAX_ASSISTANTS = 10;
  // 카드 대상 → 칸 번호: ASSISTANT_A=1, ASSISTANT_B=2, ASSISTANT_n=n(3~10). 그 밖은 0.
  function assistantSlot(app) {
    if (app === 'ASSISTANT_A') return 1;
    if (app === 'ASSISTANT_B') return 2;
    const n = Number(/^ASSISTANT_(\d+)$/.exec(app || '')?.[1]);
    return Number.isInteger(n) && n >= 1 && n <= MAX_ASSISTANTS ? n : 0;
  }
  function handoffTargets(plan, available) {
    if (plan?.action !== 'DELEGATE' || !Array.isArray(available)) return [];
    const wanted = { ASSISTANT_A: ['비서 A'], ASSISTANT_B: ['비서 B'], ASSISTANTS: ['비서 A', '비서 B'] }[plan.app] || [];
    const numbered = available.filter(a => Number.isInteger(a.slot));
    if (numbered.length) {
      if (plan.app === 'ASSISTANTS') return numbered;
      const slot = assistantSlot(plan.app);
      return numbered.filter(a => a.slot === slot);
    }
    return available.filter(a => wanted.includes(a?.source));
  }
  // 넘기기 카드 단추 배치: 사용자가 부른 비서(카드 대상) 하나만 큰 단추, 기기에 등록된 나머지 비서는 「다른 비서」 접기 안에.
  // ASSISTANTS(두 곳)는 대상 중 첫 비서가 큰 단추다. 대상이 기기에 없으면 큰 단추 없이 모두 접기 안에 둔다.
  function handoffLayout(plan, available) {
    const list = Array.isArray(available) ? available.filter(a => Number.isInteger(a?.slot) || a?.source) : [];
    const main = handoffTargets(plan, list)[0] || null;
    return { main, others: list.filter(a => a !== main) };
  }
  // 넘기기 카드 안내는 한 줄. 단추가 그 앱을 열고 지시를 채우므로 앱·대상을 고르라고 하지 않는다.
  // Claude로 넘기면 그 일은 사용자의 Claude 요금제로 처리된다(F2R API가 아님).
  function handoffHint(mainLabel) {
    if (mainLabel == null) return '공유창에서 비서 앱을 고르면 지시가 채워져요.';
    if (/claude/i.test(String(mainLabel))) return 'Claude에서 이어서 합니다 · 내 Claude 요금제로 처리';
    return '누르면 ' + mainLabel + '에 지시가 채워져요 · 보내기만 눌러 주세요';
  }
  // 배포로 서버가 몇 초 재시작되는 동안 오는 502·503·504는 한 번만 잠시 뒤 다시 보낸다.
  // 같은 requestId라 서버가 이미 처리했다면 「이미 처리한 요청」(409)으로 막혀 두 번 실행되지 않는다.
  async function fetchAfterRestart(send, wait = ms => new Promise(resolve => setTimeout(resolve, ms)), delayMs = 4000) {
    const first = await send();
    if (![502, 503, 504].includes(first.status)) return first;
    await wait(delayMs);
    return send();
  }
  // 원장이 비서 설정에서 붙인 이름(별칭). 기본값 「비서 N」이나 빈 이름은 이름이 없는 것으로 본다. 앱 패키지는 쓰지 않는다.
  function assistantName(label) {
    // 공유 화면 이름(「Muse에게 질문하기」)은 앱 이름만 남긴다.
    const name = String(label ?? '').replace(/[\u0000-\u001f\u007f-\u009f]/g, '').trim()
      .replace(/\s*(?:에게|한테|에)\s*(?:질문하기|물어보기|보내기|공유하기|공유|묻기)$/, '').trim().slice(0, 20).trim();
    return !name || /^비서\s*(?:10|[1-9AB])$/.test(name) ? '' : name;
  }
  // 서버로 보내는 비서 목록: 번호(1~10)와 원장이 붙인 이름만. 이름이 없는 비서는 번호만 assistantSlots로 간다.
  function assistantNames(list) {
    if (!Array.isArray(list)) return [];
    return list.filter(a => Number.isInteger(a?.slot) && a.slot >= 1 && a.slot <= MAX_ASSISTANTS)
      .map(a => ({ slot: a.slot, name: assistantName(a.label) })).filter(a => a.name);
  }
  // 답 아래 [공유]: 내용이 있는 답에만. 승인·취소·선택 버튼의 결과(「기록했어요」 같은 확인 글)나 빈 답에는 붙이지 않는다 —
  // 입력창 바로 위에 「공유」 한 줄만 덩그러니 남던 일(2026-12-11).
  function shareRowWanted(answer, fromAction = false) {
    if (fromAction || typeof answer?.message !== 'string' || !answer.message.trim()) return false;
    return !answer.cards?.some(card => ['PHONE_ACTION', 'DEVICE_CONSENT'].includes(card.type) || card.status === 'review_required');
  }
  // 실패한 승인·선택이 있어도 입력창은 잠그지 않는다. 다시 확인 버튼은 남고, 새 말은 바로 보낼 수 있다.
  function composerBlocked(state) {
    return !state.principal || Boolean(state.restoring) || Boolean(state.pending);
  }
  // 보낸 뒤 답을 기다리는 동안 ↑ 는 ■ 정지로 바뀐다. 누르면 코디가 하던 대화 답과 휴대폰 작업을 멈춘다(원장 2026-12-16).
  function sendButtonMode(state) {
    return state.principal && state.pending ? 'stop' : 'send';
  }
  // 다시 붙기(보낸 턴의 상태 읽기)에서 다시 시도해도 되는 실패: 연결 없음(앱이 막 돌아와 망이 아직 안 붙음)과 서버 재시작 중.
  // 이 실패로는 서버가 돌리는 턴을 포기하지 않는다.
  function transientPoll(response) {
    return !response || [502, 503, 504].includes(response.status);
  }
  // 일시 실패가 이어질수록 상태 읽기 간격을 늘린다(최대 10초).
  function pollDelay(transient, everyMs) {
    return Math.min(everyMs * 2 ** Math.min(transient, 4), 10000);
  }
  // 보낸 턴(기기 기록)을 아직 서버가 받지 못했으면 입력창 초안으로 되돌리지 않는다. 다시 붙기가 이 턴을 맡는다.
  function draftHeldByTurn(draft, turn) {
    return Boolean(draft?.pendingId) && turn?.requestId === draft.pendingId;
  }
  // 서버가 모르는 턴(404): 서버가 받은 적이 없으면 같은 requestId로 다시 보낸다(서버가 같은 턴을 두 번 돌리지 않음).
  // 서버가 받은 뒤 잃었으면(재시작) 같은 일을 몰래 다시 돌리지 않고 원장이 「같은 요청 다시 확인」으로 고른다.
  function missingTurnAction(turn) {
    return turn?.accepted ? 'ask' : 'resend';
  }
  // 서버가 받은 턴을 잃었을 때(배포로 서버가 다시 켜짐 등)의 안내. 실패가 아니라 멈춘 일이므로 「다시 이어서」로 고르게 한다.
  const LOST_TURN = { message: '서버를 새로 고치는 동안 이 일이 멈췄어요. 같은 요청으로 이어서 할까요?', label: '다시 이어서' };
  // 연결이 끊긴 뒤 다시 붙기(followTurn)의 결과로 화면이 할 일. 서버가 실패라고 말했을 때만 실패 안내를 보인다.
  // answer: 답을 그린다 · resend: 서버가 받은 적 없는 턴이라 같은 requestId로 한 번 다시 보낸다
  // · lost: 서버가 받은 뒤 잃었다(「다시 이어서」) · error: 서버가 실패라고 했다 · stop: 화면이 떠나 멈췄다(돌아오면 다시 붙음)
  function followOutcome(outcome, { accepted = false, resent = false } = {}) {
    if (!outcome) return 'stop';
    if (outcome.answer) return 'answer';
    if (outcome.missing) return accepted || resent ? 'lost' : 'resend';
    return 'error';
  }
  // 승인 카드(review_required)의 안내 줄·승인·취소 단추 글. 휴대폰 단추 누르기(PHONE_TAP)는 장부 기록이 아니므로 「기록·미기록」 말이 없다.
  const REVIEW_LABELS = {
    PERSON_MEMORY: '기억하기', DEMO_EXAM: '5문항 게시', DEMO_PAYMENT: '시험 결제 안내 만들기', DEMO_HOMETAX: '학원 PC에 맡기기',
    NOTICE: '승인하고 저장', GRADING: '승인하고 저장',
    PHONE_CANCEL: '진행 중인 작업 멈추기', PHONE_TAP: '눌러도 돼요'
  };
  function reviewLabels(type, batch) {
    if (type === 'PHONE_TAP') return { hint: '휴대폰에서 누르기 전이에요', approve: REVIEW_LABELS.PHONE_TAP, discard: '취소' };
    // 다른 비서의 글을 읽은 뒤 요청한 휴대폰 작업은 원장이 눌러야 시작한다. 다른 AI가 기록한 일은 10분 안에 여기서 취소한다.
    if (type === 'PHONE_START') return { hint: '다른 비서의 글을 읽은 뒤의 요청이에요', approve: '휴대폰에서 시작', discard: '취소' };
    // 비서들에게 묻기: 카드에 보낼 앱과 지시문이 보인다. 누르면 코디 도우미가 차례로 보내고, 그 뒤로는 카드를 더 띄우지 않는다.
    if (type === 'ASK_ASSISTANTS') return { hint: '비서 앱에 보내기 전이에요', approve: '비서들에게 묻기', discard: '취소' };
    if (type === 'UNDO') return { hint: '10분 안에 취소할 수 있어요', approve: '기록 취소', discard: '그대로 두기' };
    return { hint: '승인 전 · 미기록', approve: REVIEW_LABELS[type] || (batch ? '모두 기록 승인' : '승인하고 기록'), discard: '초안 취소' };
  }
  // 「기억했어요」 카드(턴과 함께 저장돼 다시 그려도 남는다). 다시 그릴 때 서버가 지금 기억과 맞춘 status를 준다:
  // saved = [취소] 가능, cancelled = 이미 취소(지움·되돌림), changed = 그 뒤 고친 기억(되돌리면 고친 값을 덮으므로 [취소] 없음).
  function memoryCardState(card) {
    if (card?.status === 'cancelled') return { cancellable: false, note: '취소됨' };
    if (card?.status === 'changed') return { cancellable: false, note: '그 뒤 고친 기억이라 여기서는 취소할 수 없어요' };
    return { cancellable: Boolean(card?.choices?.[0]?.id), note: '' };
  }
  // 기기에 적어 둔 턴으로 같은 요청을 다시 만든다. 예전 기록(요청 본문 없음)은 글·첨부 출처로 만든다.
  function resendSubmission(turn, files) {
    const request = turn.request ? { ...turn.request } : payload(turn.requestId, null, turn.text || '');
    request.requestId = turn.requestId;
    if (files.length && !request.attachmentSources) request.attachmentSources = (turn.files || []).map(entry => entry.source || null);
    return { request, photos: files.length ? files : null, originals: files };
  }
  // 진행 줄 한 개를 「일하는 중」 카드에 붙일 글로(생각 중이면 생각 제목까지). 끝난 줄은 빈 글.
  function stepLine(step) {
    if (!step || step.status !== 'running' || typeof step.label !== 'string') return '';
    return step.label + (step.summary ? ' · ' + step.summary : '');
  }
  // 글 조각이 올 때마다 다시 그리지 않고 한 화면 그리기(frame)에 한 번만 그린다. cancel: 기다리던 그리기를 버린다.
  function frameBatcher(draw, schedule = globalThis.requestAnimationFrame ? fn => globalThis.requestAnimationFrame(fn) : fn => setTimeout(fn, 16)) {
    let queued = false;
    const request = () => {
      if (queued) return;
      queued = true;
      schedule(() => { if (!queued) return; queued = false; draw(); });
    };
    request.cancel = () => { queued = false; };
    return request;
  }
  if (typeof module !== 'undefined' && module.exports) module.exports = { stepLine, frameBatcher, modelLabel, readAnswer, payload, sessionUrl, requestBody, failure, phoneButtons, phoneHint, phoneCardOpened, markPhoneCardOpened, handoffTargets, handoffLayout, handoffHint, assistantSlot, shareRowWanted, composerBlocked, sendButtonMode, assistantName, assistantNames, fetchAfterRestart, transientPoll, pollDelay, draftHeldByTurn, missingTurnAction, resendSubmission, followOutcome, reviewLabels, memoryCardState, LOST_TURN };
  if (typeof document === 'undefined') return;
  window.codiPhotoRequest = async (request, file) => requestBody(request, [await preparePhoto(file)]);
  const $ = id => document.getElementById(id);
  const app = $('codiChat'), log = $('codiWorkLog'), input = $('codiWorkCommand'), status = $('codiWorkStatus');
  const photoPanel = $('codiGradingPhotos'), photoToggle = $('codiPhotoToggle');
  const photoInput = $('codiPhotoInput'), photoList = $('codiPhotoList');
  const maxPhotoBytes = 12 * 1024 * 1024, maxPhotos = 20, maxStatementBytes = 10 * 1024 * 1024;
  let attachments = [], agentEngine = false;
  const presence = $('codiPresence');
  // 입력창 위 다음 지시 추천. 누르면 입력창만 채운다(codi_next_steps.js).
  let personal = false;
  const memberChat = () => $('codiChat')?.dataset?.member === 'true';
  function nextSteps(list, useDefaults = false) {
    const steps = window.codiNextSteps;
    if (!steps) return;
    // 빈 대화의 첫 화면 추천은 starters(학원이면 「회의 녹음해서 정리」 포함), 답 뒤 추천은 그 답의 것만.
    steps.render($('codiNextSteps'), useDefaults && steps.starters ? steps.starters(list, personal, memberChat()) : steps.pick(list, []), input);
  }
  let currentTurn;
  function resetLog() {
    presence.hidden = true;
    log.before(presence);
    currentTurn = null;
    window.codiAttachments.close();
    window.codiAttachments.release(log);
    log.replaceChildren();
  }
  let principal = null, conversationId = null, pending = null, failed = null;
  // 메뉴 「새 대화」를 누른 뒤 첫 요청에만 newChat:true를 붙인다. 서버가 새 대화를 만들고 앞 대화의 턴·요약을 모델에 보내지 않는다.
  // 그 요청의 답을 받을 때까지 유지한다(실패 뒤 다시 보내도 새 대화로 간다).
  let freshChat = false;
  let composing = false, compositionEnded = -Infinity, usageEpoch = 0, sessionEpoch = 0, restoring = false;
  const LONG_WORK_MS = 2500; let runTick = 0;
  function pose(value) { window.dispatchEvent(new CustomEvent('codi-work-pose', { detail: value })); }
  const local = window.codiLocalAttachments;
  const inboxIds = new WeakMap();
  let draftRevision = 0, restoredPending = null;
  // 응답 머리를 아직 받지 못한 전송(사진 올리는 중). 서버가 아직 이 턴을 모를 수 있으므로 다시 붙을 때 기다린다.
  const sending = new Set();
  // 서버가 일하는 중이라고 확인한 턴. 입력창 초안으로 되돌리지 않는다.
  const following = new Set();
  function draftWarning() { status.textContent = '기기에 임시 저장할 수 없습니다. 화면을 닫기 전에 확인해 주세요.'; }
  function persistDraft(discard = false, pendingId = null) {
    restoredPending = null;
    draftRevision++;
    if (!principal) return;
    const value = discard || (!input.value && !attachments.length) ? null : {
      text:input.value, pendingId, voiceDraft:input.dataset.voiceDraft === 'true',
      files:attachments.map(file => ({file,name:file.name,source:inboxIds.get(file)}))
    };
    return local.draft(principal,value).catch(draftWarning);
  }
  async function restoreDraft(owner, revision) {
    try {
      await local.activate(owner);
      const draft = await local.read(owner,'draft');
      if (!draft || principal !== owner || revision !== draftRevision) return;
      if (draft.pendingId && (acceptedRequests.has(draft.pendingId) || following.has(draft.pendingId))) return;
      // 보낸 뒤 답을 받지 못한 턴이면 초안이 아니다. 다시 붙기(resumeTurn)가 서버의 턴을 이어 보이거나 다시 보낸다.
      const turn = draft.pendingId ? await local.read(owner,'turn').catch(() => null) : null;
      if (principal !== owner || revision !== draftRevision || draftHeldByTurn(draft, turn)) return;
      restoredPending = draft.pendingId;
      input.value = draft.text;
      if (draft.voiceDraft) input.dataset.voiceDraft = 'true';
      else delete input.dataset.voiceDraft;
      attachments = draft.files.map(entry => {
        const file = new File([entry.file],entry.name,{type:entry.file.type});
        if (entry.source) inboxIds.set(file,entry.source);
        return file;
      });
      renderPhotos(); controls();
    } catch (_) { if (principal === owner) draftWarning(); }
  }
  async function inboxFile(id) {
    if (!/^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(id)) return null;
    const response = await fetch('/codi/inbox/' + id + '/file?grading=true',{credentials:'same-origin',cache:'no-store'});
    if (!response.ok) return null;
    const blob = await response.blob();
    const encoded = response.headers.get('Content-Disposition')?.match(/filename\*=UTF-8''([^;]+)/i)?.[1];
    const name = encoded ? decodeURIComponent(encoded) : '자료함 첨부';
    const file = new File([blob],name,{type:/\.pdf$/i.test(name) ? 'application/pdf' : blob.type});
    inboxIds.set(file,id);
    return file;
  }
  async function restoreAttachments(question, owner, turn) {
    const sources = turn.attachmentSources;
    if (!sources?.length) return;
    const saved = await local.read(owner,'sent/' + turn.requestId).catch(() => null);
    if (!question.isConnected || principal !== owner) return;
    const files = await Promise.all(sources.map((id,i) => id ? inboxFile(id).catch(() => null)
      : window.codiAttachments.fromThumbnail(saved?.[i])));
    if (question.isConnected && principal === owner) showAttachments(question,files);
  }
  async function thumbnailRecords(files) {
    const previews = [];
    for (const file of files) previews.push(inboxIds.has(file) ? null : await window.codiAttachments.thumbnail(file));
    return previews;
  }
  function photoFiles() { return attachments; }
  function renderPhotos() {
    window.codiAttachments.render(photoList, attachments, index => {
      attachments.splice(index, 1); renderPhotos(); controls(); persistDraft(!attachments.length);
    });
    photoToggle.setAttribute('aria-pressed', attachments.length ? 'true' : 'false');
  }
  function addPhotos(fileList) {
    for (const file of Array.from(fileList || [])) {
      // 영상은 모델에 보내지 않고 「비서방에 올릴까요?」 카드로 넘긴다(codi_video_to_room.js).
      if (window.codiAssistantRoom?.isVideoFile(file) && window.codiVideoToRoom?.offer(file)) continue;
      if (attachments.length >= maxPhotos) { status.textContent = '사진은 한 번에 ' + maxPhotos + '장까지 올릴 수 있습니다.'; break; }
      if (statementExtension(file) && file.size > maxStatementBytes) { status.textContent = '거래내역 파일은 10MB까지 읽을 수 있습니다. 기간을 나눠 주세요.'; continue; }
      if (file.size > maxPhotoBytes) { status.textContent = '사진은 한 장에 12MB까지 올릴 수 있습니다.'; continue; }
      attachments.push(file);
    }
    photoPanel.hidden = true;
    photoToggle.setAttribute('aria-expanded','false');
    renderPhotos();
  }
  // 코디 통화 중 떠 있는 코디의 「화면 보여주기」 한 장(codi_voice_talk.js): 다음에 말하는 턴과 함께 보낸다.
  // 다른 앱에서 공유받은 거래내역 파일(codi_share_receive.js): 입력창 첨부에 붙여 두고, 원장이 한마디와 함께 보낸다.
  window.codiAttachFile = file => {
    if (!principal) return false;
    const before = attachments.length;
    addPhotos([file]); controls(); persistDraft();
    return attachments.length > before;
  };
  window.codiAttachScreen = file => {
    if (!principal) return false;
    const before = attachments.length;
    addPhotos([file]); controls(); persistDraft();
    return attachments.length > before;
  };
  // 「보여 주며 묻기」(codi_show_ask.js): 이미 붙인 첨부가 있으면 장면을 더 붙이지 않는다.
  window.codiAttachmentCount = () => attachments.length;
  function resetPhotos() {
    attachments = [];
    if (photoInput) photoInput.value = '';
    renderPhotos();
    photoToggle.setAttribute('aria-expanded', 'false');
    photoPanel.hidden = true;
    input.placeholder = memberChat() ? '지피지기에게 묻기' : '코디에게 말하기';
  }
  // elapsedMs: 서버가 알려 준 이 턴의 경과 시간(다시 붙을 때). step: 지금 하는 단계 이름(서버 고정 문구).
  function runCard(on, elapsedMs = 0, step = '') {
    const card = $('codiWorkRun'), label = $('codiWorkRunText');
    clearInterval(runTick);
    if (!card || !label) return;
    card.classList.toggle('long', on);
    if (!on) return;
    const start = Date.now() - Math.max(LONG_WORK_MS, elapsedMs);
    const draw = () => { label.textContent = '코디가 일하는 중 · ' + Math.round((Date.now() - start) / 1000) + '초' + (step ? ' · ' + step : ''); };
    draw(); runTick = setInterval(draw, 1000);
  }
  function controls() {
    const progress = $('codiWorkProgress');
    if (progress) progress.hidden = !pending;
    if (!pending) runCard(false);
    input.readOnly = !principal;
    input.style.height = 'auto'; input.style.height = input.scrollHeight + 'px';
    const blocked = composerBlocked({principal, restoring, pending});
    $('codiCapture').disabled = blocked;
    photoToggle.disabled = blocked;
    for (const field of [photoInput,$('codiPdf'),$('codiVideoInput')].filter(Boolean)) field.disabled = blocked;
    for (const remove of photoList.querySelectorAll('.codi-photo-remove')) remove.disabled = blocked;
    // 받아쓰는 중(입력창은 아직 비어 있음)에도 ↑ 로 녹음을 끝내 받아쓰고 바로 보낼 수 있다.
    // 전화로 듣는 중에도 ↑ 로 그 차례를 끝낼 수 있다(codi_voice_talk.js).
    const sendButton = $('codiWorkSend'), mode = sendButtonMode({principal, pending});
    if (sendButton.dataset.mode !== mode) {
      sendButton.dataset.mode = mode;
      sendButton.classList.toggle('codi-stop', mode === 'stop');
      sendButton.setAttribute('aria-label', mode === 'stop' ? '코디가 하던 일 멈추기' : '학원 업무 메시지 보내기');
      sendButton.innerHTML = mode === 'stop' ? STOP_ICON : SEND_ICON;
    }
    sendButton.disabled = mode === 'stop' ? !pending.requestId : blocked || (!input.value.trim() && !attachments.length && !app.classList.contains('voice-active') && !app.classList.contains('talk-active'));
    for (const button of log.querySelectorAll('button:not(.codi-attachment-tile)')) {
      button.disabled = !principal || restoring || Boolean(pending) || Boolean(failed) || button.dataset.stale === 'true';
    }
  }
  // ■ 정지: 서버에 이 턴과 휴대폰 작업을 멈추라고 알리고, 화면은 기다림을 바로 놓는다(답은 오지 않는다).
  function stopTurn() {
    const controller = pending;
    if (!controller?.requestId || controller.stopped) return;
    controller.stopped = true;
    void fetch(endpoint + '/turns/' + encodeURIComponent(controller.requestId) + '/stop', { method: 'POST',
      credentials: 'same-origin', cache: 'no-store', keepalive: true }).catch(() => {});
    controller.follow?.abort();
    controller.abort();
    window.dispatchEvent(new Event('codi-turn-stopped'));
  }
  function clear() {
    // 보낸 요청은 끊지 않는다. 다른 앱으로 넘어가도 사진 올리기와 서버 작업이 이어지고, 돌아오면 다시 붙는다.
    // 상태 읽기(다시 붙기)만 멈춘다. 다른 계정의 화면에는 owner 확인으로 그리지 않는다.
    pending?.follow?.abort();
    restoredPending = null; acceptedRequests.clear();
    agentEngine=false; pending = null; failed = null; conversationId = null; usageEpoch++; sessionEpoch++; restoring = false; freshChat = false;
    if($('codiAgentConnect')) $('codiAgentConnect').hidden=true;
    if($('codiWorkspace')) { $('codiWorkspace').hidden=true; $('codiWorkspaceName').textContent=''; }
    pose('idle'); personal = false; nextSteps([]);
    resetPhotos(); input.value = ''; delete input.dataset.voiceDraft; resetLog(); status.replaceChildren(); $('codiWorkUsage').textContent = '';
    controls();
  }
  function auth(response) {
    let url = null;
    if (response.status === 401) url = '/?login=required&returnUrl=%2Fcodi';
    if (response.status === 403 && response.headers.get('X-Password-Change-Required') === 'true') url = '/account/password-change';
    if (url) { clear(); void local.activate(null).catch(() => {}).finally(() => location.replace(url)); return true; }
    return false;
  }
  function bubble(question, text) {
    const row = document.createElement('article'); row.className = question ? 'codi-question' : 'codi-answer';
    if (!question && window.codiMessageMarkup) window.codiMessageMarkup(row,text,{quoteActions});
    else { const p=document.createElement('p'); p.textContent=question ? text : text.replaceAll('**',''); row.append(p); }
    (currentTurn || log).append(row);
    return row;
  }
  // 답 속 인용 상자(「>」 줄): [복사]와 [카톡으로 보내기]. 보내기는 기존 공유 버튼 그대로 — 받는 사람과 전송은 원장이 고른다.
  function quoteActions(box, text) {
    const actions = document.createElement('div');
    actions.className = 'codi-share-row codi-quote-actions';
    const copy = document.createElement('button');
    copy.type = 'button'; copy.className = 'codi-share-button'; copy.textContent = '복사';
    copy.onclick = async () => {
      try {
        await navigator.clipboard.writeText(text);
        status.textContent = '인용한 글을 복사했어요.';
      } catch (_) {
        status.textContent = '복사하지 못했어요. 글을 길게 눌러 복사해 주세요.';
      }
    };
    actions.append(copy);
    shareButton(actions, '카톡으로 보내기', text);
    box.append(actions);
  }
  function showAttachments(question, files) {
    const list = document.createElement('ul');
    list.className = 'codi-photo-list'; list.setAttribute('aria-label', '보낸 첨부');
    question.append(list);
    window.codiAttachments.render(list, files);
  }
  function button(card, label, action, box) {
    const element = document.createElement('button'); element.type = 'button'; element.textContent = label;
    element.dataset.action = action.type;
    element.addEventListener('click', () => {
      const decision = { ...action, cardId: card.id };
      if (action.type === 'APPROVE' && card.type === 'ATTENDANCE_BATCH') {
        decision.excluded = Array.from(box.querySelectorAll('input[data-student]:not(:checked)'), input => Number(input.dataset.student));
      }
      void send(null, decision, null, box.dataset.conversation);
    });
    box.append(element);
    return element;
  }
  function attendanceTable(card) {
    const table = document.createElement('table');
    table.className = 'codi-attendance-table';
    table.setAttribute('aria-label', '학생별 출결');
    const header = table.createTHead().insertRow();
    for (const title of ['학생', '학년', '구분', '시각']) {
      const th = document.createElement('th'); th.scope = 'col'; th.textContent = title; header.append(th);
    }
    const body = table.createTBody();
    const types = { CHECK_IN: '출석', ABSENT: '결석', LATE: '지각', EARLY_LEAVE: '조퇴' };
    for (const row of card.rows || []) {
      const tr = body.insertRow();
      const student = tr.insertCell();
      if (card.status === 'review_required' && !row.recorded) {
        const input = document.createElement('input'); input.type = 'checkbox'; input.checked = true;
        input.dataset.student = row.studentId;
        input.setAttribute('aria-label', row.displayName + ' 기록에 포함'); student.append(input);
      }
      student.append(row.displayName);
      tr.insertCell().textContent = StudentGrade.label(null, row.grade) || '—';
      tr.insertCell().textContent = types[row.eventType] + (row.recorded ? ' · 이미 기록됨' : '');
      const time = document.createElement('time');
      time.dateTime = row.occurredAt;
      time.textContent = row.occurredAt.slice(5, 10).replace('-', '/') + ' ' + row.occurredAt.slice(11, 16);
      tr.insertCell().append(time);
    }
    return table;
  }
  // 넘기기 카드: 큰 단추 하나(부른 비서) + 「다른 비서」 접기(나머지 등록 비서·공유창). 단추는 그 앱을 열고 지시를 채운다(보내기는 사용자).
  async function assistantButtons(box, plan, text, room, cardId, hint, share, fold) {
    const native = window.Capacitor;
    if (!native?.isPluginAvailable?.('CodiShare')) return;
    const owner = principal;
    const list = (await native.Plugins.CodiShare.assistants().catch(() => ({}))).list || [];
    if (owner !== principal || !box.isConnected) return;
    const {main, others} = handoffLayout(plan, list);
    const add = (assistant, into) => {
      const slot = assistant.slot || (assistant.source === '비서 A' ? 1 : 2);
      const name = assistantName(assistant.label);
      const b = shareButton(into, (name || '비서 ' + slot) + '에 맡기기', text, null, async () => {
        await window.codiDelegations.open({owner, room, cardId, slot, name, source:assistant.source, text,durableReceipt:assistant.durableReceipt});
      });
      b.title = assistant.label;
      b.classList.add('codi-phone-run');
      return {b, name: name || '비서 ' + slot};
    };
    if (main) {
      const {b, name} = add(main, box);
      b.classList.add('codi-primary');
      box.insertBefore(b, fold);
      hint.textContent = handoffHint(name);
      share.classList.remove('codi-primary');
      fold.querySelector('.codi-handoff-more').prepend(share);
      fold.hidden = false;
    }
    for (const assistant of others) { add(assistant, fold.querySelector('.codi-handoff-more')); fold.hidden = false; }
  }
  function shareButton(box, label, text, onOpened, openWith) {
    const element = document.createElement('button');
    element.type = 'button';
    element.textContent = label;
    element.className = 'codi-share-button';
    const owner = principal;
    const retryMessage = '공유창을 열지 못했어요. 다시 눌러 주세요.';
    let opening = false;
    element.onclick = async () => {
      if (opening || owner !== principal) return;
      opening = element.disabled = true;
      if (status.textContent === retryMessage) status.textContent = '';
      try {
        const native = window.Capacitor;
        if (openWith) {
          await openWith();
        } else if (native?.getPlatform?.() === 'android' && native.isPluginAvailable?.('CodiShare')) {
          await native.Plugins.CodiShare.open({text});
        } else if (navigator.share) {
          await navigator.share({text});
        } else {
          status.textContent = '이 브라우저에서는 공유창을 열 수 없어요.';
          return;
        }
        if (owner === principal && onOpened) await onOpened().catch(draftWarning);
      } catch (error) {
        if (owner === principal && error?.name === 'CodiBlocked') status.textContent = error.message;
        else if (owner === principal && error?.name !== 'AbortError') status.textContent = retryMessage;
      } finally {
        opening = element.disabled = false;
      }
    };
    box.append(element);
    return element;
  }
  function stalePrompts(token = conversationId) {
    for (const b of log.querySelectorAll('button:not(.codi-share-button):not([data-action=UNDO])')) {
      if (b.closest('[data-conversation]')?.dataset.conversation === token) { b.dataset.stale = 'true'; b.disabled = true; }
    }
  }
  function toolCard(steps) {
    const card = document.createElement('details');
    card.className = 'codi-tool-trace';
    const title = document.createElement('summary'), list = document.createElement('ul');
    title.textContent = '처리 내역';
    card.append(title,list);
    const latest = new Map();
    function update(step) {
      if (!Number.isSafeInteger(step.index) || step.index < 1) return;
      const labels = {running:['⏳','처리 중'], done:['✓','완료'], failed:['!','실패']};
      const outcome = labels[step.status];
      if (!outcome) return;
      let item = list.querySelector('[data-step="' + step.index + '"]');
      if (!item) { item = document.createElement('li'); item.dataset.step = step.index; list.append(item); }
      latest.set(step.index, step);
      const heading = outcome[0] + ' ' + step.label + ' · ' + outcome[1];
      item.textContent = heading;
      if (step.summary) {
        const description = document.createElement('small');
        description.textContent = step.summary;
        item.append(description);
      }
    }
    for (const step of steps) update(step);
    return {card, update, failOpen() {
      for (const step of latest.values()) if (step.status === 'running') {
        update({...step,status:'failed',summary:'결과를 받지 못했습니다.'});
      }
    }};
  }
  function render(answer, replay = false, liveTrace, approved = false, fromAction = false) {
    if (!replay && !agentEngine) stalePrompts(answer.conversationId);
    const row = bubble(false, answer.message);
    if (answer.compacted) {
      // 자동 압축 표시. 원문 대화는 그대로 남고 모델에 넣는 앞부분만 요약으로 바뀌었다.
      const note = document.createElement('p');
      note.className = 'codi-compact-note';
      note.textContent = '이전 대화를 정리했어요';
      row.before(note);
    }
    if (approved) {
      // The saved receipt is also used on reload. The repeatable action is navigation only.
      for (const link of row.querySelectorAll('a')) {
        const url = new URL(link.href, location.href);
        if (url.origin !== location.origin) continue;
        const notice = url.pathname === '/dashboard/parent-notices' && url.searchParams.has('draft');
        if (!notice && !/^\/easy\/billing\/(?:demo|send)\/[a-zA-Z0-9-]+$/.test(url.pathname)) continue;
        const card = document.createElement('section');
        card.className = 'codi-work-card';
        card.setAttribute('aria-label','승인된 카톡 공유');
        link.replaceWith(card);
        link.removeAttribute('target');
        link.textContent = '카톡으로 보내기';
        card.append(link);
      }
    }
    row.dataset.complete = 'true';
    row.toggleAttribute('data-asks-question', /[?？]\s*$/u.test(answer.message));
    const details = liveTrace || toolCard([]);
    for (const step of answer.tools || []) details.update(step);
    if (answer.model) {
      const label = document.createElement('small');
      const model = answer.model;
      label.className = 'codi-model-info';
      label.textContent = modelLabel(model, principal?.startsWith('ADMIN/'));
      details.card.append(label);
      if (answer.usage && principal?.startsWith('ADMIN/')) {
        const usage = document.createElement('small');
        const {input: sent, output, cacheRead, cacheWrite} = answer.usage;
        usage.className = 'codi-model-usage';
        usage.textContent = '입력 ' + sent + ' · 출력 ' + output + ' · 캐시 읽기 ' + cacheRead + ' · 캐시 쓰기 ' + cacheWrite + ' 토큰';
        details.card.append(usage);
      }
    }
    for (const view of answer.views || []) {
      const box = window.codiVideoToRoom?.viewCard(view) || window.CodiViewCards.render(view,input);
      if (box) row.append(box);
    }
    // 카드 단추는 주·보조 두 개까지. 초안 「공유」는 카드 밖 답 아래 줄(복사와 같은 작은 글 단추)로 둔다.
    const draftShares = [];
    for (const card of Array.isArray(answer.cards) ? answer.cards : []) {
      for (const old of log.querySelectorAll('[data-card]')) if (old.dataset.card === card.id) old.remove();
      for (const old of log.querySelectorAll('.codi-draft-share')) if (old.dataset.shareCard === card.id) old.remove();
      const box = document.createElement('section'); box.className = 'codi-work-card'; box.dataset.card = card.id; box.dataset.conversation = answer.conversationId;
      box.setAttribute('aria-label', '코디 업무 확인');
      if (card.type === 'SCREEN') {
        // 「비서방 열어줘」: 주소 글 없이 「○○ 열기」 단추 하나(codi_screens.js). 모르는 화면은 그리지 않는다.
        const open = window.codiScreens?.cardButton(card);
        if (open) { box.classList.add('codi-screen-card'); box.setAttribute('aria-label', '화면 열기'); box.append(open); row.append(box); }
        continue;
      }
      const summary = document.createElement('p');
      if (card.type === 'NOTICE') {
        const [title, ...body] = card.summary.split('\n');
        const heading = document.createElement('strong');
        heading.textContent = title;
        summary.className = 'codi-notice-preview';
        summary.append(heading, document.createTextNode('\n' + body.join('\n')));
      } else summary.textContent = card.summary;
      box.append(summary);
      const phone = phoneButtons(card, globalThis.codiPhoneReady, globalThis.codiIntentsReady);
      if (phone) {
        const hint = document.createElement('p');
        hint.className = 'codi-phone-hint';
        const opened = () => {
          markPhoneCardOpened(card.id);
          box.dataset.phoneOpened = 'true';
          hint.textContent = phoneHint(card, phone, true);
        };
        if (phoneCardOpened(card.id)) box.dataset.phoneOpened = 'true';
        hint.textContent = phoneHint(card, phone, phoneCardOpened(card.id));
        box.append(hint);
        const add = (label, primary, run) => {
          const b = document.createElement('button');
          b.type = 'button'; b.textContent = label;
          b.className = primary ? 'codi-phone-run codi-primary' : 'codi-phone-run';
          // 기본 앱 열기는 다시 눌러도 되므로 연 뒤에 다시 누를 수 있게 둔다. 실패하면 그대로 다시 누를 수 있다.
          b.addEventListener('click', async () => {
            b.disabled = true;
            try { if (await run()) opened(); } finally { b.disabled = false; }
          });
          box.append(b);
        };
        // 직접 실행: 기기로 구조화된 값만 넘긴다. 보내기·위임은 기기에서 다시 승인(대상+문장 전체+1회).
        if (phone.direct) add('휴대폰에서 직접 실행', phone.primary === 'direct', () => phone.intent
          ? globalThis.codiIntentAction?.(card.phone, card.id)
          : globalThis.codiPhoneAction?.(card.phone, card.id));
        if (phone.share) {
          const plan = card.phone, delegate = plan.action === 'DELEGATE';
          const text = delegate ? '[코디 위임] ' + plan.message : plan.message || plan.target;
          const share = shareButton(box, '공유로 보내기', text, delegate ? null : async () => opened(), delegate ? async () => {
            const available = await window.codiDelegations.slots(plan,principal,answer.conversationId,card.id);
            if (!available.length) throw Object.assign(Error('이 카드로 맡긴 일은 진행 카드에서 확인해 주세요.'),{name:'CodiBlocked'});
            const slot = available[0];
            await window.codiDelegations.open({owner:principal,room:answer.conversationId,cardId:card.id,slot,text});
          } : null);
          share.classList.add('codi-phone-run');
          if (phone.primary === 'share') share.classList.add('codi-primary');
          if (delegate) {
            // 「다른 비서」 접기: 큰 단추가 생기면 공유창 단추와 나머지 비서가 이 안으로 들어간다.
            const fold = document.createElement('details'), title = document.createElement('summary'), more = document.createElement('div');
            fold.className = 'codi-handoff-fold'; title.textContent = '다른 비서'; more.className = 'codi-handoff-more';
            fold.append(title, more); fold.hidden = true; box.append(fold);
            void assistantButtons(box, plan, text, answer.conversationId, card.id, hint, share, fold);
          }
        }
      }
      if (card.type === 'NOTICE' && card.status !== 'review_required') {
        const kakao = document.createElement('button');
        kakao.type = 'button'; kakao.className = 'codi-kakao-send'; kakao.textContent = '카톡으로 보내기';
        kakao.addEventListener('click', () => {
          input.value = '방금 저장한 안내문을 카톡 단체방에 보내 줘';
          input.dispatchEvent(new Event('input', { bubbles: true }));
          input.focus();
        });
        box.append(kakao);
      }
      if (card.type === 'MEMORY_SAVED') {
        // 자동 압축이 바로 저장한 기억. [취소]: 새 카드는 물리 삭제, 기존 카드를 갱신했으면 previous 값으로 되돌린다.
        // 기억 화면에서도 언제든 고치고 지울 수 있다.
        box.setAttribute('aria-label', '코디가 기억한 내용');
        const category = card.choices?.[0]?.id;
        const state = memoryCardState(card);
        if (state.note) {
          const note = document.createElement('small');
          note.className = 'codi-memory-state';
          note.textContent = state.note;
          box.dataset.memoryState = card.status;
          box.append(note);
        }
        const cancel = document.createElement('button');
        cancel.type = 'button';
        cancel.textContent = '취소';
        cancel.addEventListener('click', async () => {
          cancel.disabled = true;
          try {
            const memories = '/api/dashboard/codi-agent/memories/cards/';
            const before = card.previous;
            const response = before
              ? await fetch(memories + encodeURIComponent(card.id), { method: 'PUT', credentials: 'same-origin', cache: 'no-store',
                  headers: { 'Content-Type': 'application/json' },
                  body: JSON.stringify({ category: before.category, subject: before.subject, note: before.note }) })
              : await fetch(memories + encodeURIComponent(category) + '/' + encodeURIComponent(card.id),
                  { method: 'DELETE', credentials: 'same-origin', cache: 'no-store' });
            if (!response.ok && (before || response.status !== 404)) throw new Error();
            summary.textContent = before ? '이전 기억으로 되돌렸어요.' : '기억을 취소했어요.';
            cancel.remove();
          } catch {
            cancel.disabled = false;
            status.textContent = '기억을 취소하지 못했어요. 기억 화면에서 지워 주세요.';
          }
        });
        if (state.cancellable) box.append(cancel);
        row.append(box);
        continue;
      }
      if (card.type === 'DEVICE_CONSENT') {
        const connect = document.createElement('button');
        connect.type = 'button';
        connect.textContent = '기기 제어 동의';
        connect.addEventListener('click', () => window.openCodiLgConsent?.());
        box.append(connect);
        row.append(box);
        continue;
      }
      const batch = card.type === 'ATTENDANCE_BATCH';
      if (batch && card.rows?.length) box.append(attendanceTable(card));
      if (card.status === 'choice_required') {
        for (const choice of card.choices || []) button(card, choice.label, { type: card.type, choiceId: choice.id }, box);
      } else if (card.status === 'review_required') {
        const words = reviewLabels(card.type, batch);
        box.dataset.codiReview = '';
        const hint = document.createElement('p'); hint.textContent = words.hint; box.append(hint);
        button(card, words.approve, { type: 'APPROVE' }, box);
        button(card, words.discard, { type: 'DISCARD' }, box);
        if (card.summary) draftShares.push(card);
      } else if (!phone) {
        const receipt = document.createElement('p');
        receipt.textContent = card.status === 'cancelled' ? '취소됨 · 원본 기록 보존' : card.status === 'ALREADY_RECORDED' ? '중복 · 추가 기록 없음' : '서버 확인 완료';
        box.append(receipt);
        if (card.undoable && batch) {
          const select = document.createElement('select');
          select.setAttribute('aria-label', '출결 취소 대상');
          select.add(new Option('기록한 학생 전체', ''));
          for (const row of card.rows) {
            const label = [row.displayName, StudentGrade.label(null, row.grade)].filter(Boolean).join(' · ');
            select.add(new Option(label, String(row.studentId)));
          }
          box.append(select);
          const action = { type: 'UNDO' };
          const undo = button(card, '모두 취소', action, box);
          select.addEventListener('change', () => {
            if (select.value) action.choiceId = select.value;
            else delete action.choiceId;
            undo.textContent = select.value ? '이 학생 취소' : '모두 취소';
          });
        } else if (card.undoable) button(card, '10분 내 출결 취소', { type: 'UNDO' }, box);
      }
      row.append(box);
    }
    if (liveTrace || answer.tools?.length || answer.model) row.append(details.card);
    for (const card of draftShares.reverse()) {
      const actions = document.createElement('div');
      actions.className = 'codi-share-row codi-draft-share';
      actions.dataset.shareCard = card.id;
      actions.setAttribute('aria-label', '초안 공유');
      shareButton(actions, '공유', card.summary);
      row.after(actions);
    }
    if (shareRowWanted(answer, fromAction)) {
      const actions = document.createElement('div');
      actions.className = 'codi-share-row';
      shareButton(actions, '공유', answer.message);
      row.after(actions);
    }
    if (Number.isSafeInteger(answer.monthlyConfirmed) && answer.monthlyConfirmed >= 0) {
      usageEpoch++; $('codiWorkUsage').textContent = answer.monthlyConfirmed > 0 ? '이번 달 안내문 ' + answer.monthlyConfirmed + '건' : '';
    }
    return row;
  }
  async function send(message, action, retry, token = conversationId) {
    if (!principal || restoring || pending || (!action && !retry && !message?.trim() && !attachments.length)) return;
    if (!agentEngine && !action && !retry && !attachments.length && message && window.codiLgConnect?.(message)) {
      input.value = ''; persistDraft();
      controls();
      return;
    }
    if (window.codiChatPrivacy.hasMobileNumber(message)) {
      input.value = ''; persistDraft();
      status.textContent = window.codiChatPrivacy.notice;
      pose('result'); controls(); return;
    }
    const owner = principal, controller = new AbortController();
    const attached = !action && !retry ? photoFiles().slice() : [];
    if (attached.some(file => file.size > maxPhotoBytes)) {
      status.textContent = '사진은 한 장에 12MB까지 올릴 수 있습니다.'; return;
    }
    const submission = retry || { request: payload(crypto.randomUUID(), token, message, action),
      photos: attached.length ? attached : null, originals: attached };
    const request = submission.request;
    if (!retry && !action && agentEngine) request.brain = $('codiBrain')?.value || 'auto';
    if (!retry && !action && freshChat) request.newChat = true;
    if (!retry && !action) {
      // 「먼저 알리기」 단추(보강 안내문 만들기)로 채운 요청이면 그 결석 연결값을 숨겨 붙인다.
      const alertRef = window.codiAlerts?.takeRef?.(message);
      if (alertRef) request.alertRef = alertRef;
    }
    if (!action && !retry) persistDraft(false,request.requestId);
    if (submission.photos && !retry) request.attachmentSources = attached.map(file => inboxIds.get(file) || null);
    // 답을 받기 전에 화면을 떠나도 돌아와 이 턴에 다시 붙도록 턴 id·글·첨부·요청을 기기에 적어 둔다(같은 요청 다시 확인 포함).
    if (!request.action) void rememberTurn(owner, request, submission.originals || []);
    // 사진 준비·올리기가 끝나 서버가 이 턴을 받을 때까지는 「보내는 중」이다. 그동안 다시 붙는 화면은 서버의 404를 기다린다.
    sending.add(request.requestId);
    if (!retry && !action && message === input.value.trim() && input.dataset.voiceDraft === 'true') request.voiceInput = true;
    delete input.dataset.voiceDraft;
    if (!retry && message && token && !submission.photos) {
      // Bind a reply to the prompt on this screen even if another tab advances the conversation.
      const prompt = Array.from(log.querySelectorAll('[data-card]')).find(box =>
        box.dataset.conversation === token && box.querySelector('button:not(.codi-share-button):not([data-action="UNDO"]):not([data-stale="true"])'));
      request.replyToCardId = prompt?.dataset.card || '';
    }
    const readReply = window.codiReadAloud?.(request.message, token);
    controller.requestId = request.requestId;
    pending = controller; failed = null; status.replaceChildren(); nextSteps([]);
    if (!retry && (message || submission.photos)) {
      log.querySelector('.codi-first-message')?.remove();
      currentTurn?.classList.remove('current');
      currentTurn = document.createElement('div');
      currentTurn.className = 'codi-turn current';
      log.append(currentTurn);
      const question = bubble(true, submission.photos ? '첨부 · ' + submission.photos.length + '개' : message);
      if (submission.photos) showAttachments(question, submission.photos);
      input.value = ''; if (!agentEngine) stalePrompts();
    }
    // 짧은 일은 「확인 중」만 보이고, 2.5초를 넘기면 달리는 코디와 진행 카드가 나온다.
    (currentTurn || log).append(presence);
    presence.hidden = false;
    pose('read'); controls();
    if (!retry && !action && currentTurn) currentTurn.scrollIntoView({block: 'start', behavior: 'instant'});
    let preview, trace, streamingText = '', resend = null, liveStep = '';
    const sentAt = Date.now();
    const timer = setTimeout(() => controller.abort(), 240000);
    const longWork = setTimeout(() => { if (pending === controller) { pose('work'); runCard(true, Date.now() - sentAt, liveStep); } }, LONG_WORK_MS);
    const drawNow = () => {
      if (pending !== controller) return;
      if (!preview) preview = bubble(false, '');
      preview.replaceChildren();
      const shown = window.codiNextSteps ? window.codiNextSteps.visibleText(streamingText) : streamingText;
      if (window.codiMessageMarkup) window.codiMessageMarkup(preview, shown);
      else preview.textContent = shown;
    };
    const drawPreview = frameBatcher(drawNow);
    const complete = async answer => {
      if (principal !== owner || pending !== controller) return;
      if (!answer.conversationId || typeof answer.message !== 'string') throw new Error(failure());
      if (submission.photos) {
        resetPhotos();
      }
      if (!request.action) {
        await local.sent(owner,request.requestId,submission.previews || []).catch(draftWarning);
        void forgetTurn(owner, request.requestId);
        if (pending === controller && principal === owner) await persistDraft();
      }
      if (pending !== controller || principal !== owner) return;
      if(agentEngine && request.action) {
        for(const old of log.querySelectorAll('[data-card]')) if(old.dataset.card===request.action.cardId) old.remove();
      }
      conversationId = answer.conversationId;
      if (request.newChat) freshChat = false;
      const row = render(answer, false, trace, request.action?.type === 'APPROVE', Boolean(request.action));
      nextSteps(answer.suggestions);
      readReply?.(conversationId, row);
      if (request.action?.type === 'APPROVE') window.dispatchEvent(new Event('codi-approval-completed'));
      pose('result');
    };
    try {
      if (!action && !retry && window.Capacitor?.isPluginAvailable?.('CodiShare')) {
        const plugin = window.Capacitor.Plugins.CodiShare;
        const result = plugin.assistants ? await plugin.assistants().catch(() => null) : null;
        if (result?.list?.length) {
          request.assistantSlots = result.list.map(a => a.slot)
            .filter(slot => Number.isInteger(slot) && slot >= 1 && slot <= MAX_ASSISTANTS);
          const named = assistantNames(result.list);
          if (named.length) request.assistants = named;
        }
      }
      if (submission.photos && !submission.prepared) {
        submission.previews = await thumbnailRecords(submission.originals);
        const prepared = [];
        for (const file of submission.photos) prepared.push(await preparePhoto(file));
        submission.photos = prepared;
        submission.prepared = true;
      }
      // 사진 준비 중에 다른 앱으로 넘어가 화면이 잠시 세션을 내려놓아도(principal=null) 보내기는 이어 간다.
      // 이 자리에서 멈추면 서버는 턴을 모르는데 화면은 「보냈다」고 적어 두어, 돌아왔을 때 요청이 초안으로 돌아왔다.
      // 다른 계정으로 바뀐 경우에만 멈춘다.
      if (controller.signal.aborted || (principal && principal !== owner)) return;
      let response;
      try {
        response = await fetchAfterRestart(() => fetch(agentEngine ? endpoint + '?stream' : endpoint, { method: 'POST', credentials: 'same-origin', cache: 'no-store',
          signal: controller.signal, ...requestBody(request, submission.photos) }));
      } finally { sending.delete(request.requestId); }
      if (pending !== controller || principal !== owner) {
        // 화면을 떠난 동안 서버에 닿은 턴: 돌아온 화면이 상태 읽기로 이어 붙는다. 남은 스트림만 닫는다(서버 작업은 계속).
        if (response.ok) markAccepted(owner, request.requestId);
        controller.abort();
        return;
      }
      if (auth(response)) return;
      if (response.ok) markAccepted(owner, request.requestId);
      if (!response.ok) {
        if ([400, 403, 409, 410, 413, 415].includes(response.status)) {
          const denial = [400, 403].includes(response.status) ? await response.json().catch(() => null) : null;
          if (pending !== controller || principal !== owner) return;
          void forgetTurn(owner, request.requestId);
          if (denial?.message === window.codiChatPrivacy.notice) {
            status.textContent = window.codiChatPrivacy.notice;
            pose('result'); return;
          }
          if (submission.photos) input.value = request.message;
          if (response.status === 410) { conversationId = null; stalePrompts(); }
          status.textContent = submission.photos && response.status === 400
            ? 'JPG·PNG·WebP·PDF 또는 엑셀·CSV 파일을 확인해 주세요.'
            : response.status === 413 ? '한 번에 읽을 수 있는 분량을 넘었습니다. 글이나 첨부를 나눠 주세요.' : failure(response.status, denial?.code);
          pose('error'); return;
        }
        throw new Error(failure(response.status));
      }
      const answer = await readAnswer(response, text => {
        if (principal !== owner || pending !== controller) return;
        streamingText += text;
        drawPreview();
      }, step => {
        if (principal !== owner || pending !== controller) return;
        if (!trace) trace = toolCard([]);
        trace.update(step);
        // 생각 중·도구 준비 같은 진행 줄은 「일하는 중」 카드에 바로 보인다(짧은 일은 2.5초 뒤부터).
        liveStep = stepLine(step);
        if (Date.now() - sentAt >= LONG_WORK_MS) runCard(true, Date.now() - sentAt, liveStep);
      });
      await complete(answer);
    } catch (caught) {
      let error = caught, keep = false;
      if (pending !== controller || principal !== owner) return;
      if (controller.stopped) { trace?.failOpen(); void forgetTurn(owner, request.requestId); status.textContent = STOPPED_NOTE; pose('result'); return; }
      // 연결이 끊기거나(다른 앱·네트워크) 오래 걸려 화면이 기다림을 멈춰도 서버는 같은 턴을 끝까지 처리한다.
      // 다시 보내지 않고 같은 requestId의 상태만 읽어 이어 붙는다. 서버가 모르는 턴이면 아래 안내로 간다.
      if (error instanceof TypeError || error.name === 'AbortError' || error.lost) {
        const follow = new AbortController();
        controller.follow = follow;
        const outcome = await followTurn(request.requestId, owner, follow.signal, turn => {
          if (principal !== owner || pending !== controller) return;
          showProgress(turn);
          if (turn.tools?.length) { if (!trace) trace = toolCard([]); for (const step of turn.tools) trace.update(step); }
          if (turn.text && turn.text !== streamingText) { streamingText = turn.text; drawPreview(); }
        });
        if (pending !== controller || principal !== owner || !outcome) return;
        const next = followOutcome(outcome, { accepted: acceptedTurns.has(request.requestId), resent: Boolean(submission.resent) });
        if (next === 'resend') {
          // 서버가 받은 적 없는 턴(보내는 중 끊김): 같은 requestId로 한 번만 다시 보낸다. 서버는 같은 턴을 두 번 돌리지 않는다.
          submission.resent = true; resend = submission; return;
        }
        if (next === 'lost') {
          // 서버가 받은 뒤 잃었다(배포로 다시 켜짐 등): 실패가 아니라 멈춘 일. 턴 기록은 남겨 돌아와도 같은 안내를 보인다.
          trace?.failOpen(); failed = submission;
          offerRetry(submission, LOST_TURN.message, LOST_TURN.label);
          pose('error'); return;
        }
        try {
          if (next === 'answer') { await complete(outcome.answer); return; }
        } catch (unexpected) { error = unexpected; }
        if (outcome.error) error = new Error(outcome.error);
        if (outcome.keep) keep = true;
      }
      if (pending !== controller || principal !== owner) return;
      trace?.failOpen();
      if (!keep) void forgetTurn(owner, request.requestId);
      failed = submission;
      offerRetry(submission, error instanceof TypeError || error instanceof SyntaxError || error.name === 'AbortError' ? failure() : error.message);
      pose('error');
    } finally {
      sending.delete(request.requestId);
      drawPreview.cancel();
      preview?.remove();
      clearTimeout(timer); clearTimeout(longWork);
      if (pending === controller) {
        pending = null;
        presence.hidden = true;
        log.before(presence);
        controls();
      }
      if (resend && principal === owner) void send(null, null, resend);
    }
  }
  function rememberTurn(owner, request, originals) {
    const files = originals.map(file => ({file,name:file.name,source:inboxIds.get(file)}));
    acceptedTurns.delete(request.requestId); // 다시 보내는 턴은 새 기록이므로 서버가 받았는지 다시 적는다.
    return local.turn(owner, {requestId:request.requestId, text:request.message || '', files, request:{...request}}).catch(draftWarning);
  }
  // 서버가 이 턴을 받았다(응답이 왔거나 상태 읽기가 RUNNING). 뒤에 서버가 이 턴을 모르면 몰래 다시 돌리지 않는다.
  const acceptedTurns = new Set();
  function markAccepted(owner, requestId) {
    if (acceptedTurns.has(requestId)) return;
    acceptedTurns.add(requestId);
    void local.acceptTurn(owner, requestId).catch(() => {});
  }
  function offerRetry(submission, message, label = '같은 요청 다시 확인') {
    status.textContent = message;
    const retryButton = document.createElement('button'); retryButton.type = 'button'; retryButton.textContent = label;
    retryButton.addEventListener('click', () => void send(null, null, submission)); status.append(retryButton);
  }
  function forgetTurn(owner, requestId) {
    return local.read(owner,'turn').then(turn => turn?.requestId === requestId ? local.turn(owner,null) : null).catch(() => {});
  }
  function showProgress(turn) {
    const steps = Array.isArray(turn.tools) ? turn.tools : [];
    const running = steps.filter(step => step.status === 'running').pop();
    pose('work');
    runCard(true, Number.isFinite(turn.elapsedSeconds) ? turn.elapsedSeconds * 1000 : 0, running?.label || '');
  }
  const wait = (ms, signal) => new Promise(resolve => {
    const timer = setTimeout(resolve, ms);
    signal.addEventListener('abort', () => { clearTimeout(timer); resolve(); }, { once: true });
  });
  // 보낸 턴(requestId)에 다시 붙는다. 다시 보내지 않고 서버의 상태만 읽는다.
  // 결과: {answer} · {error, keep?} · {missing} · null(멈춤). keep=true면 턴 기록을 지우지 않는다(다음에 돌아오면 다시 붙음).
  async function followTurn(requestId, owner, signal, onProgress, everyMs = 2000) {
    let misses = 0, transient = 0;
    while (!signal.aborted && principal === owner) {
      let response = null;
      try {
        response = await fetch(endpoint + '/turns/' + encodeURIComponent(requestId), { credentials: 'same-origin', cache: 'no-store', signal });
      } catch (_) {
        if (signal.aborted) return null;
      }
      if (signal.aborted || principal !== owner) return null;
      if (response && auth(response)) return null;
      if (response?.ok) {
        const turn = await response.json().catch(() => null);
        if (signal.aborted || principal !== owner) return null;
        if (turn?.state === 'DONE' && turn.answer) return { answer: turn.answer };
        if (turn?.state === 'FAILED') return { error: turn.message || failure() };
        if (turn?.state === 'STOPPED') return { error: turn.message || STOPPED_NOTE };
        if (turn?.state === 'RUNNING') { misses = transient = 0; markAccepted(owner, requestId); onProgress(turn); }
      } else if (response?.status === 404) {
        // 사진을 아직 준비·올리는 중이면 서버가 이 턴을 모를 수 있다. 보내기가 끝날 때까지 기다린다.
        if (!sending.has(requestId)) return { missing: true };
      } else if (transientPoll(response)) {
        // 앱이 막 돌아와 망이 아직 안 붙었거나 서버가 재시작 중: 서버의 턴은 그대로 돌고 있으니 포기하지 않고 간격을 늘려 다시 읽는다.
        if (++transient >= 60) return { error: failure(response?.status), keep: true };
      } else if (++misses >= 3) {
        return { error: failure(response?.status) };
      }
      await wait(pollDelay(transient, everyMs), signal);
    }
    return null;
  }
  // 앱이 다른 앱에서 돌아오거나 새로 열렸을 때: 답을 받지 못한 턴이 있으면 서버에 다시 붙어 「일하는 중」이나 끝난 답을 보인다.
  // 서버가 받은 적 없는 턴은 같은 requestId로 다시 보낸다. 보낸 요청을 입력창 초안으로 되돌리지 않는다.
  async function resumeTurn(saved, owner, epoch) {
    if (pending || !saved?.requestId || principal !== owner) return;
    const controller = new AbortController();
    controller.follow = controller;
    controller.requestId = saved.requestId;
    pending = controller; controls();
    const files = (saved.files || []).map(entry => {
      const file = new File([entry.file],entry.name,{type:entry.file.type});
      if (entry.source) inboxIds.set(file,entry.source);
      return file;
    });
    let shown = false, trace, preview, resend = null;
    const show = () => {
      if (shown) return;
      shown = true;
      following.add(saved.requestId);
      if (restoredPending === saved.requestId || (input.value === saved.text && attachments.length === files.length)) {
        resetPhotos(); input.value = ''; delete input.dataset.voiceDraft; restoredPending = null;
      }
      log.querySelector('.codi-first-message')?.remove();
      currentTurn?.classList.remove('current');
      currentTurn = document.createElement('div');
      currentTurn.className = 'codi-turn current';
      log.append(currentTurn);
      const question = bubble(true, files.length && !saved.text ? '첨부 · ' + files.length + '개' : saved.text);
      if (files.length) showAttachments(question, files);
      currentTurn.append(presence);
      presence.hidden = false;
      currentTurn.scrollIntoView({block: 'start', behavior: 'instant'});
    };
    try {
      const outcome = await followTurn(saved.requestId, owner, controller.signal, turn => {
        if (pending !== controller || principal !== owner || epoch !== sessionEpoch) return;
        show(); showProgress(turn);
        if (turn.tools?.length) { if (!trace) trace = toolCard([]); for (const step of turn.tools) trace.update(step); }
        if (turn.text) {
          if (!preview) preview = bubble(false, '');
          const text = window.codiNextSteps ? window.codiNextSteps.visibleText(turn.text) : turn.text;
          preview.replaceChildren();
          if (window.codiMessageMarkup) window.codiMessageMarkup(preview, text); else preview.textContent = text;
        }
      });
      if (controller.stopped && pending === controller && principal === owner) {
        show(); void forgetTurn(owner, saved.requestId); status.textContent = STOPPED_NOTE; pose('result'); return;
      }
      if (pending !== controller || principal !== owner || epoch !== sessionEpoch || !outcome) return;
      show();
      if (outcome.missing) {
        // 서버가 이 턴을 모른다. 받은 적이 없으면(사진 올리는 중 끊김 등) 같은 요청을 그대로 다시 보낸다.
        // 받은 뒤 잃었으면(서버 재시작) 몰래 다시 돌리지 않고 「다시 이어서」를 보인다(실패가 아니라 멈춘 일). 턴 기록은 남긴다.
        if (missingTurnAction(saved) === 'resend') { resend = resendSubmission(saved, files); return; }
        trace?.failOpen();
        offerRetry(resendSubmission(saved, files), LOST_TURN.message, LOST_TURN.label);
        pose('error'); return;
      }
      if (outcome.error) {
        trace?.failOpen();
        if (!outcome.keep) void forgetTurn(owner, saved.requestId);
        offerRetry(resendSubmission(saved, files), outcome.error);
        pose('error'); return;
      }
      const answer = outcome.answer;
      if (!answer.conversationId || typeof answer.message !== 'string') return;
      acceptedRequests.add(saved.requestId);
      const previews = [];
      for (const entry of saved.files || []) previews.push(entry.source ? null : await window.codiAttachments.thumbnail(entry.file));
      await local.sent(owner, saved.requestId, previews).catch(draftWarning);
      void forgetTurn(owner, saved.requestId);
      if (pending !== controller || principal !== owner) return;
      preview?.remove(); preview = null;
      conversationId = answer.conversationId;
      render(answer, false, trace);
      nextSteps(answer.suggestions);
      pose('result');
    } catch (_) {
      if (pending === controller && principal === owner) status.textContent = '진행 상태를 불러오지 못했습니다. 잠시 뒤 다시 열어 주세요.';
    } finally {
      preview?.remove();
      following.delete(saved.requestId);
      if (pending === controller) {
        pending = null;
        presence.hidden = true;
        log.before(presence);
        controls();
      }
      // 서버가 받지 못한 턴: 같은 requestId로 다시 보낸다(질문 말풍선은 위 show()가 이미 그렸다).
      if (resend && principal === owner && epoch === sessionEpoch) void send(null, null, resend);
    }
  }
  // 답을 받지 못한 턴이 기기에 있으면 다시 붙는다. 이전 대화 읽기가 실패해도 이 턴은 놓치지 않는다.
  async function resumeUnanswered(owner, epoch) {
    const unanswered = await local.read(owner,'turn').catch(() => null);
    if (epoch !== sessionEpoch || principal !== owner || pending || !unanswered?.requestId || acceptedRequests.has(unanswered.requestId)) return;
    void resumeTurn(unanswered, owner, epoch);
  }
  async function greet(epoch) {
    const owner = principal;
    if (log.querySelector('.codi-question')) return;
    try {
      const response = await fetch('/api/dashboard/codi-agent/greeting', { credentials: 'same-origin', cache: 'no-store' });
      if (!response.ok) return;
      const greeting = await response.json();
      if (epoch !== sessionEpoch || owner !== principal || !greeting.lines?.length || log.querySelector('.codi-question') || pending) return;
      const row = document.createElement('article');
      row.className = 'codi-answer codi-first-message';
      row.setAttribute('aria-label', '코디의 오늘 안내');
      for (const line of greeting.lines) {
        const text = document.createElement('p');
        text.textContent = line;
        row.append(text);
      }
      log.append(row);
      // 첫 화면은 인사와 추천 말 칩만(Claude 앱처럼). 맡길 수 있는 일 목록은 코디의 「맡길 수 있는 일 보기」 카드로 연다.
      nextSteps(greeting.suggestions, true);
      controls();
    } catch (_) {
      // Conversation remains available when the optional read fails.
    }
  }

  const acceptedRequests = new Set();
  // opened: 지난 대화 목록에서 연 대화 id(없으면 서버의 지금 대화). 화면이 서버 대화를 다시 그리므로 「새 대화」 표시는 지운다.
  async function restoreSession(opened) {
    const epoch = ++sessionEpoch;
    // 대화를 서버 기준으로 다시 그리면 지난 실패의 다시 확인 버튼도 사라지므로 실패 상태를 함께 비운다.
    failed = null; restoring = true; freshChat = false; controls();
    const owner = principal;
    let resumeChecked = false;
    try {
      const response = await fetch(sessionUrl(opened), { credentials: 'same-origin', cache: 'no-store' });
      if (epoch !== sessionEpoch || auth(response) || !response.ok) return;
      const session = await response.json();
      if (epoch !== sessionEpoch) return;
      agentEngine=Boolean(session.agentEngine);
      // 학원 이름은 위쪽 제목에 두지 않고 메뉴 맨 위 「내 업무 공간」에만. 개인 비서(업무 공간 없음)는 학원 도구를 숨긴다.
      const workspace=$('codiWorkspace');
      if(workspace) { workspace.hidden=!session.academyName; $('codiWorkspaceName').textContent=session.academyName || ''; }
      for (const el of document.querySelectorAll('[data-academy-only]')) if (session.personal) el.hidden = true;
      for (const el of document.querySelectorAll('[data-personal-only]')) if (session.personal) el.hidden = false;
      personal = Boolean(session.personal);
      const connect=$('codiAgentConnect'), memory=$('codiMemory');
      if(connect) connect.hidden = !session.agentEngine || session.toolsConnected || Boolean(session.personal);
      if(memory) {
        const key='codi-history-tip:'+principal;
        let seen=false;
        try { seen=localStorage.getItem(key)==='1'; localStorage.setItem(key,'1'); } catch (_) {}
        memory.hidden=seen; memory.textContent=session.agentEngine ? '이 대화는 다시 열어도 이어집니다.' : '대화는 최대 24시간 기억하며 서버가 재시작되면 사라집니다.'; }
      resetLog(); nextSteps([]);
      acceptedRequests.clear();
      for (const conversation of session.conversations)
        for (const turn of conversation.turns) if (turn.requestId) acceptedRequests.add(turn.requestId);
      // The server may have accepted a send while Android was replacing the WebView.
      const saved = await local.read(owner,'draft').catch(() => null);
      const unanswered = await local.read(owner,'turn').catch(() => null);
      if (epoch !== sessionEpoch) return;
      if (unanswered?.requestId && acceptedRequests.has(unanswered.requestId)) void forgetTurn(owner, unanswered.requestId);
      if (saved?.pendingId && acceptedRequests.has(saved.pendingId)) {
        const previews = [];
        for (const entry of saved.files) previews.push(entry.source ? null : await window.codiAttachments.thumbnail(entry.file));
        if (epoch !== sessionEpoch) return;
        await local.sent(owner,saved.pendingId,previews).catch(draftWarning);
        if (epoch !== sessionEpoch) return;
        if (restoredPending === saved.pendingId) {
          resetPhotos(); input.value = ''; delete input.dataset.voiceDraft; restoredPending = null;
        }
      }
      for (const conversation of session.conversations) {
        conversationId = conversation.conversationId;
        for (const turn of conversation.turns) {
          if (turn.question || turn.attachmentSources?.length) {
            const question = bubble(true, turn.question || '');
            void restoreAttachments(question, principal, turn);
          }
          if (turn.reply || turn.cards.length) render({ conversationId, message: turn.reply || '', cards: turn.cards, model: turn.model, tools:turn.tools, views:turn.views }, true, null, turn.question === '승인');
        }
      }
      window.codiDelegations?.restore(principal,conversationId);
      // 답을 받지 못하고 화면을 떠났던 턴: 다시 보내지 않고 서버에 다시 붙는다(일하는 중이면 진행, 끝났으면 답).
      resumeChecked = true;
      // 지난 대화를 연 화면에는 붙지 않는다(그 턴은 지금 대화를 다시 열 때 붙는다).
      if (!opened && unanswered?.requestId && !acceptedRequests.has(unanswered.requestId) && !pending) void resumeTurn(unanswered, owner, epoch);
      if (!log.querySelector('.codi-question')) nextSteps([], true);
      if (conversationId) pose('result');
      void greet(epoch);
      // 들어올 때마다 「코디가 먼저 찾은 일」을 다시 읽는다(codi_proactive_alerts.js).
      void window.codiAlerts?.refresh?.();
    } catch (_) {
      if (epoch === sessionEpoch) status.textContent = '이전 대화를 불러오지 못했습니다.';
    } finally {
      if (epoch === sessionEpoch) {
        restoring = false; controls();
        // 이전 대화 읽기가 실패해도(앱이 막 돌아와 망이 불안정 등) 보낸 턴에는 다시 붙는다. 초안으로 되돌리지 않는다.
        if (!opened && !resumeChecked && owner && principal === owner) void resumeUnanswered(owner, epoch);
      }
    }
  }
  async function usage() {
    const epoch = ++usageEpoch, owner = principal;
    try {
      const response = await fetch('/api/dashboard/parent-notices/monthly-confirmed', { credentials: 'same-origin', cache: 'no-store' });
      if (epoch !== usageEpoch || owner !== principal || !principal || auth(response) || !response.ok) return;
      const data = await response.json();
      if (epoch === usageEpoch && owner === principal && Number.isSafeInteger(data.monthlyConfirmed) && data.monthlyConfirmed >= 0) {
        $('codiWorkUsage').textContent = data.monthlyConfirmed > 0 ? '이번 달 안내문 ' + data.monthlyConfirmed + '건' : '';
      }
    } catch (_) { /* A usage read must not hide a verified write receipt. */ }
  }
  let loadingAttachment = false;
  async function restoreGradingAttachment() {
    if (!window.location?.search) return;
    const url = new URL(window.location.href);
    const id = url.searchParams.get('gradingAttachment');
    if (!id || !/^[a-f0-9-]{36}$/.test(id) || loadingAttachment) return;
    const owner = principal;
    loadingAttachment = true;
    try {
      const file = await inboxFile(id);
      if (!file) throw Error();
      if (principal !== owner) return;
      addPhotos([file]); persistDraft();
      controls();
      url.searchParams.delete('gradingAttachment');
      history.replaceState(null, '', url);
    } catch {
      status.textContent = '첨부를 불러오지 못했습니다. 받은 자료함에서 다시 열어 주세요.';
    } finally {
      loadingAttachment = false;
    }
  }
  // 메뉴는 왼쪽 서랍(codi_drawer.js)이 열고 닫는다. 여기서는 로그아웃 등으로 메뉴를 닫을 때만 쓴다.
  const drawer = $('codiDrawer');
  function showMenu(open) {
    if (!open && drawer?.open) drawer.close();
  }
  // 메뉴 「새 대화」: 화면을 비우고 첫 화면 추천을 다시 보인다. 다음 요청이 서버에 새 대화를 만든다.
  // 앞 대화는 지우지 않고 「지난 대화」에 남으며, 거기서 열면 그 대화를 이어 간다.
  $('codiNewChat')?.addEventListener('click', () => {
    showMenu(false);
    if (!principal || pending || restoring) return;
    resetLog(); resetPhotos(); input.value = ''; delete input.dataset.voiceDraft; persistDraft();
    freshChat = true; conversationId = null;
    status.replaceChildren(); pose('idle'); nextSteps([], true); controls(); input.focus();
  });
  const brain = $('codiBrain');
  brain?.addEventListener('change', () => {
    if (!principal) return;
    try { localStorage.setItem('codi-brain:' + principal, brain.value); } catch (_) {}
  });
  $('codiDebug').addEventListener('change',event => app.classList.toggle('debug-model',principal?.startsWith('ADMIN/') && event.target.checked));
  $('codiConsent')?.addEventListener('click', async event => {
    const owner = principal, button = event.currentTarget;
    button.disabled = true;
    try {
      const res = await fetch('/codi/agent/connect', {method:'POST',credentials:'same-origin',
        headers:{'Content-Type':'application/json'},body:JSON.stringify({accepted:true})});
      if (owner !== principal) return;
      if (!res.ok || !(await res.json()).connected) throw new Error();
      await restoreSession();
    } catch (_) {
      if (principal===owner) $('codiConsentStatus').textContent='연결을 완료하지 못했습니다. 다시 눌러 주세요.';
    } finally { button.disabled=false; }
  });
  log.addEventListener('click',event => {
    if (event.target.closest('a')?.getAttribute('href') !== '/codi/agent/connect' || !$('codiAgentConnect')) return;
    event.preventDefault(); $('codiAgentConnect').hidden=false; $('codiConsent').focus();
  });
  let menuOwner = null;
  window.addEventListener('codi-session', event => {
    const next = event.detail?.principal || null;
    if (next !== principal) {
      // 돌아올 때마다 null → 같은 사용자로 다시 확인한다. 그 사이 열린 서랍은 같은 사용자면 닫지 않는다.
      if (!next || next !== menuOwner) showMenu(false);
      if (next) menuOwner = next;
      clear(); if ($('codiAdvanced')) $('codiAdvanced').open = false; $('codiDebug').checked=false; app.classList.remove('debug-model');
      $('codiDebugOption').hidden=!next?.startsWith('ADMIN/');
    }
    principal = next;
    if (brain) {
      let stored = '';
      try { if (next) stored = localStorage.getItem('codi-brain:' + next); } catch (_) {}
      brain.value = ['claude', 'chatgpt'].includes(stored) ? stored : 'auto';
      brain.disabled = !next;
    }
    controls();
    const revision = ++draftRevision;
    if (next) {
      void restoreDraft(next,revision).then(() => {
        if (principal === next && revision === draftRevision) void restoreGradingAttachment();
      });
      void restoreSession();
      void usage();
    }
  });
  photoToggle.addEventListener('click', () => {
    if (photoPanel.hidden) {
      photoPanel.hidden = false;
      photoToggle.setAttribute('aria-expanded', 'true');
      input.placeholder = '사진·파일·영상을 먼저 보내도 돼요';
    } else {
      photoPanel.hidden = true;
      photoToggle.setAttribute('aria-expanded', 'false');
    }
    controls();
  });
  // A system picker hides the WebView. Hold the selection until /me verifies the same owner.
  let selection = null;
  function beginPicker() {
    if (!principal || pending || restoring) return false;
    selection = {owner:principal, files:attachments.slice(), text:input.value, voice:input.dataset.voiceDraft, completed:false};
    return true;
  }
  function finishPicker(files) {
    if (!selection) return;
    selection.files.push(...files);
    selection.completed=true;
    restoreSelection();
  }
  function restoreSelection() {
    if (!selection || !principal) return;
    if (selection.owner !== principal) { selection=null; return; }
    if (!selection.completed) return;
    const files=selection.files;
    if (!input.value && selection.text) {
      input.value = selection.text;
      if (selection.voice) input.dataset.voiceDraft = selection.voice;
    }
    selection=null;
    attachments=[];
    addPhotos(files); controls(); persistDraft();
  }
  window.addEventListener('codi-session', restoreSelection);
  // 「내 폰 연결」을 마치고 돌아오면(codi_phone_offer.js) 연결 전에 시킨 휴대폰 일을 이어서 보낸다. 대화를 불러오는 동안은 기다린다.
  window.codiSendWhenReady = (text, tries = 40) => {
    if (!text) return;
    if (principal && !restoring && !pending) { void send(text); return; }
    if (tries > 0) setTimeout(() => window.codiSendWhenReady(text, tries - 1), 500);
  };
  // 코디 손 첫 화면에서 대화창으로 넘어오면(codi_hands_home.js) 숨어 있던 동안 온 승인 카드까지 서버에서 다시 불러온다(2026-12-19).
  window.addEventListener('codi-reload-conversation', () => { if (principal && !pending && !restoring) void restoreSession(); });
  // 지난 대화를 지우면(codi_conversation_history.js) 화면 대화도 서버 기준으로 다시 불러온다.
  window.addEventListener('codi-conversations-deleted', () => { if (principal && !pending) void restoreSession(); });
  // 지난 대화 「열기」(codi_conversation_history.js): 그 대화를 서버에서 읽어 그리고, 다음 요청은 그 대화로 이어 간다.
  window.addEventListener('codi-open-conversation', event => {
    if (!principal || pending || restoring || typeof event.detail !== 'string') return;
    void restoreSession(event.detail);
  });
  window.setInterval(() => { if (principal) void local.purge().catch(() => {}); },60000);
  for (const field of [photoInput,$('codiPdf'),$('codiVideoInput'),$('codiWebCapture')].filter(Boolean)) {
    field.addEventListener('click', beginPicker);
    field.addEventListener('cancel', () => finishPicker([]));
    field.addEventListener('change', () => {
      if(!selection) beginPicker();
      finishPicker(Array.from(field.files)); field.value='';
    });
  }
  $('codiCapture')?.addEventListener('click', async () => {
    if(!beginPicker()) return;
    const camera=window.Capacitor?.Plugins?.Camera;
    if(!camera || !window.Capacitor.isNativePlatform?.()) { $('codiWebCapture').click(); return; }
    try {
      const image=await camera.getPhoto({source:'CAMERA',resultType:'base64',quality:95,
        width:2000,height:2000,saveToGallery:false,correctOrientation:true});
      const bytes=Uint8Array.from(atob(image.base64String), c=>c.charCodeAt(0));
      finishPicker([new File([bytes],'camera.jpg',{type:'image/jpeg'})]);
    } catch(error) {
      finishPicker([]);
      if(!/cancel/i.test(String(error?.message))) status.textContent='카메라를 열 수 없습니다. 앨범에서 사진을 골라 주세요.';
    }
  });
  // ■ 정지일 때는 보내기(submit)로 가지 않는다(받아쓰기·전화의 ↑ 처리보다 먼저 막는다).
  $('codiWorkSend').addEventListener('click', event => {
    if ($('codiWorkSend').dataset.mode !== 'stop') return;
    event.preventDefault(); event.stopImmediatePropagation();
    stopTurn();
  }, true);
  $('codiWorkForm').addEventListener('submit', event => {
    event.preventDefault();
    if (composing) { input.blur(); setTimeout(() => void send(input.value.trim()), 0); }
    else void send(input.value.trim());
  });
  input.addEventListener('input', () => {
    persistDraft();
    if (!pending) pose(input.value ? 'input' : 'idle');
    controls();
  });
  input.addEventListener('compositionstart', () => { composing = true; });
  input.addEventListener('compositionend', () => { composing = false; compositionEnded = performance.now(); });
  input.addEventListener('keydown', event => {
    if (event.key !== 'Enter' || event.shiftKey || event.isComposing || composing || event.keyCode === 229 || performance.now() - compositionEnded < 45) return;
    if (!window.matchMedia('(hover: hover) and (pointer: fine)').matches) return;
    event.preventDefault(); $('codiWorkForm').requestSubmit();
  });
  window.addEventListener('pagehide', clear);
  window.visualViewport?.addEventListener('resize', controls);
  window.addEventListener('codi-voice-state', controls);
  controls();
})();
