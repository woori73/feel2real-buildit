(function () {
  'use strict';
  // 코디 목소리: 「읽어 줘」 요청 때 답 읽기, 통화처럼 말하는 음성 대화, 전화 비서 통화 요약 카드.
  // 대화 엔진(codi_work_agent.js)은 건드리지 않고, 입력창에 넣고 보내는 화면 동작만 이어 붙인다.

  /** 답 글에서 읽을 텍스트만 뽑는다(굵게 표시 제거, 공백 정리). */
  function speakableText(text) {
    return String(text || '').replaceAll('**', '').replace(/\s+/g, ' ').trim().slice(0, 5000);
  }

  /**
   * 소리로 읽을 글을 첫 문장과 나머지로 나눈다. 첫 문장 소리만 먼저 만들어 바로 들려주고, 그동안 나머지를 만든다
   * (전체 글의 소리를 다 만들 때까지 기다리지 않는다). 첫 문장은 8자 이상(「네.」만 따로 읽지 않게)이고, 문장 끝이 없으면 한 덩어리.
   */
  function speechParts(text) {
    const clean = speakableText(text);
    if (!clean) return [];
    const first = /^(.{8,}?[.?!。？！])\s+(?=\S)/u.exec(clean);
    return first ? [first[1], clean.slice(first[0].length)] : [clean];
  }

  /**
   * 나눈 글을 차례로 소리 낸다. 다음 덩어리는 앞 덩어리를 들려주는 동안 만든다.
   * 코디 목소리를 만들거나 틀지 못하면 남은 글 전체를 휴대폰 기본 목소리로 이어 읽는다(첫 문장만 나오고 끊기지 않게, 원장 2026-12-14).
   */
  async function playParts(parts, { clip, play, fallback, aborted, release = () => {} }) {
    let next = clip(parts[0]);
    for (let i = 0; i < parts.length; i++) {
      let got;
      try { got = await next; } catch (_) { return fallback(parts.slice(i).join(' ')); }
      if (!got || aborted()) { if (got?.url) release(got.url); return; }
      if (got.device) return fallback(parts.slice(i).join(' '));
      next = i + 1 < parts.length ? clip(parts[i + 1]) : null;
      next?.catch(() => {}); // 실패는 그 차례에 받는다.
      try { await play(got.url); } catch (_) { if (aborted()) return; return fallback(parts.slice(i).join(' ')); }
      if (aborted()) return;
    }
  }

  /** 통화 요약 카드 한 장의 표시 문구. 값이 없으면 「확인 필요」. */
  function callCardLines(card) {
    const missing = '확인 필요';
    const when = card.callStartedAt || card.receivedAt;
    const time = when ? new Date(when).toLocaleString('ko-KR', { month: 'numeric', day: 'numeric', hour: 'numeric', minute: '2-digit' }) : '';
    return {
      title: (card.callerName || '이름 미확인') + (card.callerLast4 ? ' (뒷자리 ' + card.callerLast4 + ')' : ''),
      purpose: '용건: ' + (card.purpose || missing),
      callback: '회신 희망: ' + (card.callbackTime || missing),
      time
    };
  }

  function readCommand(message) {
    const text = String(message || '').trim().replace(/[.!?。！？~]+$/u, '').trimEnd();
    const compact = text.replace(/\s+/g, '');
    if (/(?:그만읽어|글로만(?:답변|대답|답|말)?(?:해|하)?|(?:음성|소리|읽기|자동재생)(?:를|을)?(?:꺼|끄기|끄|그만|중지)|(?:읽|읽어주|소리내|소리로(?:대답|답변|답|말)?하)지(?:마|말아))(?:줘|주세요|세요|요)?$/.test(compact)) return 'off';
    const audible = /(?:소리로|음성으로|(?<!정)말로)(?:대답|답변|답|말)?(?:을|를)?(?:해|하|읽어|알려)?(?:줘|주세요|세요|요)?$|읽어(?:줘|주세요|봐|줄래|줄래요)$/.exec(compact);
    if (!audible) return null;
    return /(?:계속|앞으로|이제부터|항상|매번)(?:(?:답변|대답|답)(?:은|을|는)?)?$/.test(compact.slice(0, audible.index)) ? 'always' : 'once';
  }

  class RecognitionNotice extends Error {}

  /**
   * 통화처럼 말하기: 듣기 → 보내기 → 답 기다리기 → 소리로 답하기를 멈출 때까지 반복한다.
   * 의존성을 모두 주입받아 테스트에서 화면·마이크 없이 돌린다.
   */
  /**
   * 전화 중 [같이 듣기]로 바꿀 때: 진행 중인 보통 차례(받아쓰기)는 끊어야 다음 차례부터 줄 단위 듣기가 켜진다
   * (2026-12-15 3차 훈련 A7: 보통 차례가 계속 입력창에만 글을 써서 0줄). 그새 입력창에 받아 적힌 말은 첫 줄로 남긴다.
   */
  function meetingSwitch(turn, draft) {
    const line = speakableText(draft);
    return { cancelTurn: Boolean(turn) && !turn.meeting, line: turn && !turn.meeting && line ? line : '' };
  }

  /** 같이 듣기에서 말소리 없이 기다리는 시간(원장 2026-12-15: 20번 → 50분). */
  const PATIENT_SILENCE_MS = 50 * 60 * 1000;

  function createTalkLoop({ listen, send, speak, state, message, maxMisses = 2,
    prepare = async () => {}, patient = () => false, now = Date.now, patientMs = PATIENT_SILENCE_MS }) {
    // patient(): 같이 듣기 중에는 조용한 차례나 답 없는 차례(기록만 함)에도 멈추지 않고 계속 듣는다.
    let running = false, generation = 0;
    async function run(turn) {
      let misses = 0, notice = '', lastHeard = now();
      // 전화 시작 전에 재생 중인 소리를 멈추고 스피커·마이크가 풀릴 때까지 기다린다.
      try { await prepare(); } catch (error) { /* 소리 정리가 실패해도 듣기는 시도한다 */ }
      if (!running || turn !== generation) return;
      while (running && turn === generation) {
        state('listening');
        let heard = '';
        try { heard = speakableText(await listen()); } catch (error) {
          notice = error instanceof RecognitionNotice ? error.message : '음성 연결이 끊겼어요. 입력 내용을 확인해 주세요.';
          break;
        }
        if (!running || turn !== generation) return;
        // 한국어는 한두 어절도 온전한 대답이다(「관악캠퍼스가 맞다」「응」). 글자가 있으면 보내고 판단은 코디가 한다.
        if (!heard.replace(/[\p{P}\s]+/gu, '')) {
          // 같이 듣기 중에는 횟수 대신 시간으로 본다: 마지막 말소리 뒤 50분 동안 계속 듣는다(원장 2026-12-15).
          // 듣기만 하는 동안은 모델 토큰이 들지 않는다(받아쓰기만).
          if (patient()) {
            if (now() - lastHeard >= patientMs) { notice = '50분 동안 말소리가 없어 같이 듣기를 멈췄습니다.'; break; }
            continue;
          }
          if (++misses >= maxMisses) { notice = '말소리를 두 번 듣지 못해 음성 대화를 멈췄습니다.'; break; }
          continue;
        }
        misses = 0; lastHeard = now();
        state('thinking');
        let answer = '';
        try { answer = speakableText(await send(heard, () => running && turn === generation)); } catch (error) { answer = ''; }
        if (!running || turn !== generation) return;
        if (!answer && patient()) continue;
        if (!answer) { notice = '코디 답을 받지 못해 음성 대화를 멈췄습니다.'; break; }
        state('speaking');
        try { await speak(answer); } catch (error) { /* 소리가 실패해도 글 답은 화면에 있다 */ }
      }
      if (turn === generation) {
        running = false; state('idle');
        if (notice) message(notice);
      }
    }
    return {
      start() { if (running) return; running = true; void run(++generation); },
      stop() { if (!running) return; running = false; generation++; state('idle'); },
      isRunning: () => running
    };
  }

  /**
   * 전화(음성 대화)와 답 읽기가 스피커·마이크를 동시에 쓰지 않게 하는 문지기.
   * 전화가 시작되면 재생 중인 소리를 멈추고(오디오 포커스를 놓게) 잠깐 기다린 뒤 듣기를 시작하고,
   * 전화 중에는 답 읽기를 하지 않는다.
   */
  function createAudioGate({ stopPlayback, settle = ms => new Promise(resolve => setTimeout(resolve, ms)), settleMs = 400 }) {
    let calling = false;
    return {
      async beginCall() {
        calling = true;
        if (stopPlayback()) await settle(settleMs);
      },
      endCall() { calling = false; },
      canListenAloud: () => !calling,
      isCalling: () => calling
    };
  }

  /** 전화 버튼을 눌렀는데 시작할 수 없을 때 이유를 알려 준다(조용히 무시하지 않는다). */
  function talkBlockedReason({ signedIn, dictating, draft, voiceDraft = false }) {
    if (!signedIn) return '로그인을 확인한 뒤 전화 버튼을 눌러 주세요.';
    if (dictating) return '받아쓰기를 끝낸 뒤 전화 버튼을 눌러 주세요.';
    // 지난 통화에서 듣고 못 보낸 말(다른 앱에 갔다 온 경우 등)은 막지 않는다: 새 통화가 지우고 다시 듣는다(원장 2026-12-14).
    if (String(draft || '').trim() && !voiceDraft) return '입력창의 글을 보내거나 지운 뒤 전화 버튼을 눌러 주세요.';
    return '';
  }

  /**
   * 화면이 숨겨질 때(다른 앱으로 감) 통화를 끝낼지. 앱의 통화 알림(마이크 서비스)이 켜져 있으면 다른 앱에서도 이어 가고,
   * 그런 장치가 없는 브라우저에서는 예전처럼 끝낸다.
   */
  function endsWhenHidden({ calling, background }) {
    return Boolean(calling) && !background;
  }

  const overlayQuestion = '코디 통화 중에 다른 앱을 쓰면 화면 가장자리에 작은 코디가 떠 있어요. ' +
    '누르면 코디로 돌아오고, 「끝내기」로 통화를 끝내고, 「화면 보여주기」로 지금 화면 한 장을 코디에게 보여 줄 수 있어요.\n\n' +
    '다음 화면에서 코디의 「다른 앱 위에 표시」를 켜 주세요. 켜지 않아도 통화는 알림으로 계속됩니다.';
  const overlayLater = '「다른 앱 위에 표시」를 켠 뒤 돌아와 전화 버튼을 다시 눌러 주세요.';

  /** 앱이 보낸 화면 한 장(JPEG Base64)을 입력창에 붙일 사진 파일로 만든다. */
  function screenFile(image, mime = 'image/jpeg', now = Date.now()) {
    const text = typeof image === 'string' ? image : '';
    if (!text) return null;
    const bytes = Uint8Array.from(atob(text), c => c.charCodeAt(0));
    return new File([bytes], 'screen-' + now + '.jpg', { type: mime || 'image/jpeg' });
  }

  /**
   * 앱의 코디 통화(「코디 통화 중」 알림·떠 있는 코디)와 대화 루프를 잇는다. 플러그인이 없으면(브라우저) 아무것도 하지 않는다.
   * - 듣기를 시작할 때마다 start: 처음이면 알림을 띄우고, 마이크 권한을 막 받았으면 마이크 사용을 더한다.
   * - 루프가 멈추면 stop: 알림·떠 있는 코디·화면 공유를 모두 거둔다.
   * - 알림이나 떠 있는 코디의 「끝내기」는 hangUp, 「화면 보여주기」 한 장은 screen 으로 전한다(통화 중일 때만).
   */
  function createCallBridge(plugin, { hangUp, screen, send = () => {}, confirm = () => false, asked = () => true, remember = () => {} }) {
    let active = false;
    if (plugin) {
      void plugin.addListener?.('hangup', () => { if (active) hangUp(); });
      void plugin.addListener?.('screen', event => { if (active && event?.image) screen(event); });
      // 다른 앱 위 떠 있는 코디·통화 알림의 「말 보내기」(0.4.28+): 코디 화면의 ↑ 와 같다.
      void plugin.addListener?.('send', () => { if (active) send(); });
    }
    return {
      available: Boolean(plugin),
      isActive: () => active,
      /** 전화 버튼을 누른 직후. 떠 있는 코디 권한을 처음 한 번만 설명하고 묻는다. 설정으로 갔으면 false(통화는 돌아와서). */
      async prepare() {
        if (!plugin || asked()) return true;
        remember();
        let status = null;
        try { status = await plugin.overlayStatus(); } catch (_) { return true; }
        if (!status || status.overlay) return true;
        if (!confirm(overlayQuestion)) return true;
        try { await plugin.openOverlaySettings(); } catch (_) { return true; }
        return false;
      },
      async state(value) {
        if (!plugin) return;
        if (value === 'idle') {
          if (!active) return;
          active = false;
          try { await plugin.stop(); } catch (_) { /* 이미 끝남 */ }
          return;
        }
        if (value !== 'listening') return;
        active = true;
        try { await plugin.start(); } catch (_) { return; /* 알림 없이도 앱 안에서는 통화가 된다 */ }
        if (!active) { try { await plugin.stop(); } catch (_) { /* 이미 끝남 */ } }
      }
    };
  }

  /**
   * 통화 중 다른 앱으로 가면 「코디 도우미」에게 떠 있는 코디를 부탁하고(원장 2026-12-12), 통화가 끝나면 거둔다.
   * - 코디로 돌아오면 도우미가 스스로 숨긴다(woori73/codi-helper #7). 그래서 돌아올 때는 거두라고 보내지 않고 기억만 지운다(forget):
   *   다시 다른 앱으로 가면 또 띄운다.
   * - 코디 자신의 떠 있는 코디(「다른 앱 위에 표시」 허용)가 이미 뜨면 도우미에게는 부탁하지 않고, 남아 있을 수 있는 도우미 것은 거둔다
   *   (두 개가 겹치지 않게 — 2026-12-13 폴드6에서 큰 카드와 작은 동그라미가 함께 카카오톡 목록을 가렸다).
   * - 도우미가 없거나 오래된 코디 앱(showBubble 없음)이면 아무것도 하지 않는다.
   * 다음 할 일: show · hide · forget · null.
   */
  function bubbleStep({ calling, hidden, shown, ownBubble }) {
    if (shown) return !calling ? 'hide' : hidden ? null : 'forget';
    if (!calling || !hidden) return null;
    return ownBubble ? 'hide' : 'show';
  }

  function createHelperBubble(plugin, { ownBubble = async () => false } = {}) {
    let shown = false, busy = Promise.resolve();
    const usable = Boolean(plugin && typeof plugin.showBubble === 'function' && typeof plugin.hideBubble === 'function');
    async function step(view) {
      if (!usable) return null;
      let own = false;
      if (!shown && view.calling && view.hidden) { try { own = Boolean(await ownBubble()); } catch (_) { own = false; } }
      const next = bubbleStep({ ...view, shown, ownBubble: own });
      if (next === 'show') {
        try { shown = Boolean((await plugin.showBubble({ reason: 'call' }))?.sent); } catch (_) { shown = false; }
      } else if (next === 'forget') {
        shown = false;
      } else if (next === 'hide') {
        shown = false;
        try { await plugin.hideBubble(); } catch (_) { /* 도우미가 없으면 그대로 */ }
      }
      return next;
    }
    return {
      available: usable,
      isShown: () => shown,
      /** 화면 숨김·통화 상태가 바뀔 때마다 부른다. 차례대로 하나씩(빠르게 오가도 순서가 섞이지 않게). */
      sync(view) { busy = busy.then(() => step(view)); return busy; }
    };
  }

  // ---------- 같이 듣기(원장 2026-12-15): 상담·영업 담당과의 대화를 통째로 듣고 기록만 한다 ----------
  // 들은 말은 코디에게 보내지 않고 기록한다. 「코디야 …」로 부를 때만 새 기록과 질문을 함께 보내고, 정리 때 전체 기록을 보낸다.
  const meetingNotice = '상대방에게 기록한다고 알려 주세요.';
  const meetingSummaryRequest = '질문별로 정리해서 기억해 두고, 내가 확인하면 비서방에 올려 조언 받아 줘';
  const MEETING_MAX_CHARS = 40000; // 서버 글 길이 제한은 없지만(MEDIUMTEXT) 한 번에 보낼 기록의 상한. 넘으면 앞부분을 뺀다.

  /** 같이 듣기를 시작하는 말인지. 「KICC 담당님 오셨는데 물어봐」「손님 왔어 들어 줘」「같이 들어 줘」「상담 기록해 줘」. */
  function meetingStartCommand(text) {
    const value = String(text || '').replace(/\s+/g, ' ');
    if (value.startsWith('[같이 듣기')) return false;
    return /(담당|손님|상담|영업|고객|대표).{0,20}(오셨|왔|와 ?있|계셔|계시).{0,30}(물어|들어|듣고|기록)/u.test(value)
      || /같이 ?들어|같이 ?듣기|(상담|회의|미팅) ?(내용 ?)?(기록|받아 ?적)/u.test(value);
  }

  /** 「코디야 …」로 부른 말이면 부름말을 뺀 질문(빈 글일 수 있음), 아니면 null. 받아쓰기 오타 「고디야」「꼬디야」도 받는다. */
  function wakeQuestion(text) {
    const match = /^[\s\p{P}]*(?:코디|고디|꼬디)\s*(?:야|아|[,，!.])\s*/u.exec(String(text || ''));
    return match ? String(text).slice(match[0].length).replace(/^[\s,，.!]+/u, '').trim() : null;
  }

  /** 부른 말이 「정리해 줘」 요청인지. */
  function wantsMeetingSummary(question) {
    return /정리/u.test(String(question || ''));
  }

  /** 휴대폰 번호·주민등록번호는 코디가 받지 않으므로(보내면 거절) 기록에서 가린다. */
  function maskMeetingText(text) {
    return String(text || '')
      .replace(/(?<![0-9])[0-9](?:[\s.‐‑–—-]*[0-9]){5}[\s.‐‑–—-]*[1-8](?:[\s.‐‑–—-]*[0-9]){6}(?![0-9])/gu, '[주민번호 가림]')
      .replace(/(?<![0-9])01[0-9](?:[.\s-]*[0-9]){7,8}(?![0-9])/gu, '[전화번호 가림]');
  }

  function clockText(date) {
    return String(date.getHours()).padStart(2, '0') + ':' + String(date.getMinutes()).padStart(2, '0');
  }

  /** 빈 기록장. sent = 코디에게 이미 보낸 줄 수, summarized = 정리를 보냈는지. */
  function emptyMeeting() {
    return { active: false, lines: [], sent: 0, summarized: false };
  }

  /** 들은 말 한 줄을 「HH:MM 말」로 더한 새 기록장. 빈 말은 그대로. */
  function appendMeetingLine(meeting, text, now = new Date()) {
    const clean = maskMeetingText(speakableText(text));
    if (!clean) return meeting;
    return { ...meeting, lines: [...meeting.lines, clockText(now) + ' ' + clean], summarized: false };
  }

  function lineRange(lines) {
    const time = line => line.slice(0, 5);
    return lines.length ? time(lines[0]) + '~' + time(lines.at(-1)) : '';
  }

  /** 앞에서부터 줄을 빼서 글자 수 상한 안에 맞춘다. 뺀 줄이 있으면 맨 앞에 알린다. */
  function fitLines(lines, maxChars = MEETING_MAX_CHARS) {
    let start = 0, total = lines.reduce((sum, line) => sum + line.length + 1, 0);
    while (start < lines.length - 1 && total > maxChars) total -= lines[start++].length + 1;
    return start ? ['(앞부분 ' + start + '줄은 길어서 뺐어요)', ...lines.slice(start)] : lines;
  }

  /** 「코디야 …」 질문 메시지: 지난번 보낸 뒤 새로 들은 줄 + 원장 질문. { message, meeting(보낸 줄 표시) }. */
  function meetingQuestionMessage(meeting, question, maxChars = MEETING_MAX_CHARS) {
    const fresh = meeting.lines.slice(meeting.sent);
    const head = fresh.length ? '[같이 듣기 기록 ' + lineRange(fresh) + ']\n' + fitLines(fresh, maxChars).join('\n')
      : '[같이 듣기 기록 — 새로 들은 말 없음]';
    return { message: head + '\n\n[원장 질문] ' + (question || '코디야'), meeting: { ...meeting, sent: meeting.lines.length } };
  }

  /** 정리 메시지: 전체 기록 + 원장 요청(원장이 한 말이 있으면 그 말). */
  function meetingSummaryMessage(meeting, request, maxChars = MEETING_MAX_CHARS) {
    const lines = meeting.lines;
    const head = lines.length ? '[같이 듣기 전체 기록 ' + lineRange(lines) + ']\n' + fitLines(lines, maxChars).join('\n')
      : '[같이 듣기 전체 기록 — 들은 말 없음]';
    const ask = String(request || '').trim();
    return head + '\n\n[원장 요청] ' + (ask && ask !== '정리' && ask !== '정리해 줘' ? ask + '\n' + meetingSummaryRequest : meetingSummaryRequest);
  }

  /** 같이 듣기 중 들은 말 한 번을 어떻게 할지: record(기록만) · ask(코디에게 질문) · summary(정리). */
  function meetingRoute(heard) {
    const question = wakeQuestion(heard);
    if (question === null) return { kind: 'record' };
    return { kind: wantsMeetingSummary(question) ? 'summary' : 'ask', question };
  }

  /** 기록 카드의 「지금 듣는 말」 한 줄: 번호를 가리고, 길면 끝부분만(방금 들은 말이 보이게). 없으면 ''. */
  function meetingLiveText(text, keep = 60) {
    const clean = maskMeetingText(speakableText(text));
    if (!clean) return '';
    return '… ' + (clean.length > keep ? clean.slice(-keep) : clean);
  }

  /** 기록 카드 표시: 마지막 줄 몇 개와 줄 수. */
  function meetingCardView(meeting, keep = 3) {
    return { title: (meeting.active ? '듣고 기록 중' : '같이 듣기 기록') + ' · ' + meeting.lines.length + '줄',
      recent: meeting.lines.slice(-keep) };
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { speakableText, speechParts, playParts, callCardLines, createTalkLoop, createAudioGate, talkBlockedReason, readCommand, endsWhenHidden, screenFile, createCallBridge, bubbleStep, createHelperBubble, overlayQuestion, overlayLater,
    meetingNotice, meetingSummaryRequest, meetingStartCommand, wakeQuestion, wantsMeetingSummary, maskMeetingText, emptyMeeting, appendMeetingLine, fitLines, meetingQuestionMessage, meetingSummaryMessage, meetingRoute, meetingCardView, meetingLiveText, meetingSwitch };
  if (typeof document === 'undefined') return;

  const $ = id => document.getElementById(id);
  const app = $('codiChat'), log = $('codiWorkLog'), form = $('codiWorkForm'), input = $('codiWorkCommand'),
    area = $('codiWorkArea'), sendButton = $('codiWorkSend'), voiceStatus = $('codiWorkVoiceStatus');
  if (!app || !log || !form || !input) return;
  let principal = null, audio = null, stopAudio = null;

  // ---------- 목소리 고르기: female = 평소 Supertonic F1, 시연 모드 미나(ElevenLabs), male = Supertonic M1 ----------
  let voice = 'female';
  try { if (localStorage.getItem('codiVoice') === 'male') voice = 'male'; } catch (error) { /* 기본 여성 */ }
  // 설정 시트의 한 줄: 「목소리」 + 오른쪽 회색 값(여성·남성). 누르면 바뀐다.
  const voicePick = document.createElement('button');
  voicePick.type = 'button'; voicePick.className = 'codi-voice-pick codi-row';
  const voiceName = document.createElement('span'), voiceValue = document.createElement('span');
  voiceName.className = 'codi-row-label'; voiceName.textContent = '목소리';
  voiceValue.className = 'codi-row-value';
  voicePick.append(voiceName, voiceValue);
  function showVoice() {
    voiceValue.textContent = voice === 'male' ? '남성' : '여성';
    voicePick.setAttribute('aria-label', '코디 목소리 바꾸기, 지금 ' + (voice === 'male' ? '남성' : '여성'));
  }
  voicePick.addEventListener('click', () => {
    voice = voice === 'male' ? 'female' : 'male'; showVoice();
    try { localStorage.setItem('codiVoice', voice); } catch (error) { /* 저장 못 해도 이번 화면에서는 적용 */ }
  });
  showVoice();
  ($('codiSettingsMain') || form).append(voicePick);

  // ---------- 소리 내기 ----------
  function deviceSpeak(text) {
    return new Promise(resolve => {
      if (!('speechSynthesis' in window)) return resolve();
      const utterance = new SpeechSynthesisUtterance(text);
      const done = () => { if (stopAudio === stop) stopAudio = null; resolve(); };
      const stop = () => { window.speechSynthesis.cancel(); done(); };
      utterance.lang = 'ko-KR'; utterance.onend = done; utterance.onerror = done;
      stopAudio = stop;
      window.speechSynthesis.speak(utterance);
    });
  }
  let loadingAudio = null;
  /** 한 덩어리의 코디 목소리. 서버 목소리가 꺼져 있으면(503) {device:true}, 멈췄으면 null. */
  async function voiceClip(text, signal) {
    try {
      const response = await fetch('/api/codi/tts', { method: 'POST', credentials: 'same-origin', cache: 'no-store',
        headers: { 'Content-Type': 'application/json' }, signal, body: JSON.stringify({ text, voice }) });
      if (signal.aborted) return null;
      if (response.status === 503) return { device: true };
      if (!response.ok) throw new Error('tts ' + response.status);
      const blob = await response.blob();
      return signal.aborted ? null : { url: URL.createObjectURL(blob) };
    } catch (error) {
      if (signal.aborted) return null;
      throw error;
    }
  }
  // 첫 문장 소리를 받자마자 들려주고, 들려주는 동안 나머지 소리를 만든다. 멈추면(stopPlayback) 남은 것도 모두 멈춘다.
  async function speak(text) {
    stopPlayback();
    const parts = speechParts(text);
    if (!parts.length) return;
    const loading = new AbortController();
    loadingAudio = loading;
    try {
      await playParts(parts, { clip: part => voiceClip(part, loading.signal), play: playClip, fallback: deviceSpeak,
        aborted: () => loading.signal.aborted, release: url => URL.revokeObjectURL(url) });
    } finally {
      if (loadingAudio === loading) loadingAudio = null;
    }
  }
  function playClip(url) {
    return new Promise((resolve, reject) => {
      const player = new Audio(url);
      audio = player;
      let finished = false;
      const done = error => {
        if (finished) return; finished = true;
        URL.revokeObjectURL(url);
        if (audio === player) audio = null;
        if (stopAudio === stop) stopAudio = null;
        if (error) reject(error); else resolve();
      };
      // 멈출 때 소스를 비워 WebView가 미디어 세션(오디오 포커스)을 놓게 한다.
      const stop = () => { player.pause(); player.removeAttribute('src'); try { player.load(); } catch (error) { /* 무시 */ } done(); };
      stopAudio = stop;
      audio.onended = () => done(); audio.onerror = () => done(new Error('audio'));
      audio.play().catch(done);
    });
  }

  /** 재생 중인 소리를 모두 멈춘다. 멈춘 것이 있었으면 true. */
  function stopPlayback() {
    const synth = 'speechSynthesis' in window ? window.speechSynthesis : null;
    const playing = Boolean(loadingAudio || stopAudio) || Boolean(synth && (synth.speaking || synth.pending));
    loadingAudio?.abort();
    if (stopAudio) stopAudio();
    if (synth) synth.cancel();
    return playing;
  }
  const gate = createAudioGate({ stopPlayback });
  // ---------- 답 읽기(「읽어 줘」라고 말했을 때만) ----------
  // 답 아래 「소리로 듣기」 단추는 없앴다(원장 2026-12-11). 사용자가 읽어 달라고 하면 그 답을 바로 읽는다.
  function answerText(node) {
    return Array.from(node.children).filter(el => el.matches('p,ul,ol,.codi-table-scroll'))
      .map(el => el.innerText || el.textContent).join('\n');
  }
  async function readAnswer(node) {
    if (!(node instanceof HTMLElement) || !node.matches('article.codi-answer[data-complete], article.codi-first-message')) return;
    if (!gate.canListenAloud()) return;
    window.dispatchEvent(new CustomEvent('codi-speaking', { detail: true }));
    try { await speak(answerText(node)); } catch (error) { if (voiceStatus) voiceStatus.textContent = '소리를 내지 못했습니다. 잠시 뒤 다시 말씀해 주세요.'; }
    finally { window.dispatchEvent(new CustomEvent('codi-speaking', { detail: false })); }
  }

  // 다음 코디 답을 기다린다(글 답 또는 승인 카드).
  function nextAnswer(timeoutMs = 110000) {
    return new Promise(resolve => {
      const observer = new MutationObserver(records => {
        for (const record of records) for (const node of record.addedNodes) {
          if (!(node instanceof HTMLElement)) continue;
          if (node.matches('article.codi-answer[data-complete]')) return finish(answerText(node));
          if (node.matches('section.codi-work-card')) return finish(node.querySelector(':scope > p')?.textContent || '');
        }
      });
      const timer = setTimeout(() => finish(''), timeoutMs);
      function finish(text) { observer.disconnect(); clearTimeout(timer); resolve(text); }
      observer.observe(log, { childList: true, subtree: true });
    });
  }

  // ---------- 듣기(받아쓰기) ----------
  // ChatGPT 앱처럼: 말 한 차례를 통째로 녹음하고(조용해지면 끝) 서버 받아쓰기로 한 번에 글로 바꾼다. 말 길이 상한 없음.
  let turnInput;
  async function listen() {
    // 같이 듣기(코디 앱): 인식기를 켜 둔 채 줄 단위로 바로 기록한다(listenMeeting). 평소 음성 대화는 아래 그대로.
    if (!meeting.active) keepMeetingRest();
    else {
      meetingListen ||= window.codiSpeech?.meetingStream?.({ onPartial: showMeetingLive }) || null;
      if (meetingListen) return listenMeeting(meetingListen);
    }
    const owner = principal;
    const turn = window.codiSpeech?.recordTurn({ onPartial: heard => {
      // 말하는 동안 알아들은 글을 입력창에 보여 준다. 보내는 글은 녹음 전체를 받아쓴 최종 글이다.
      if (turnInput !== turn || principal !== owner || !loop.isRunning()) return;
      input.value = heard;
      input.dispatchEvent(new Event('input', {bubbles: true}));
    } });
    if (!turn) throw new RecognitionNotice('이 화면에서는 음성 대화를 쓸 수 없습니다. 코디 앱을 최신 버전으로 업데이트해 주세요.');
    turnInput = turn;
    let text = '';
    try {
      const blob = await turn.result;
      if (!blob || turnInput !== turn || principal !== owner || !loop.isRunning()) return '';
      if (voiceStatus) voiceStatus.textContent = '🎙 음성 대화 · 받아쓰는 중…';
      text = await window.codiSpeech.transcribe(blob);
    } catch (error) {
      throw new RecognitionNotice(window.codiSpeech.voiceError(error));
    } finally {
      if (turnInput === turn) turnInput = null;
    }
    if (principal !== owner || !loop.isRunning()) return '';
    input.value = text;
    input.dataset.voiceDraft = 'true';
    input.dispatchEvent(new Event('input', {bubbles: true}));
    return text;
  }
  function stopListening() { turnInput?.cancel(); turnInput=null; keepMeetingRest(); }

  // ---------- 같이 듣기: 줄 단위 듣기 ----------
  // 줄은 휴대폰 인식기의 글로 만든다(서버 받아쓰기·모델 호출 없음). 「코디야 …」 줄만 지금처럼 코디에게 보낸다.
  let meetingListen = null, meetingLive = '', liveLine = null;
  /** 듣기 흐름을 멈추고, 아직 기록하지 않은 줄을 기록장에 남긴다(끊어도·정리해도 들은 말은 버리지 않는다). */
  function keepMeetingRest() {
    const stream = meetingListen;
    meetingListen = null;
    for (const line of stream ? stream.close() : []) saveMeeting(appendMeetingLine(meeting, line));
    showMeetingLive('');
  }
  /** 지금 듣고 있는 말(아직 줄이 안 된 것)을 카드에 바로 보여 준다. 카드 전체를 다시 그리지 않는다(단추 누름이 끊기지 않게). */
  function showMeetingLive(text) {
    meetingLive = meetingLiveText(text);
    if (!liveLine?.isConnected) return;
    liveLine.textContent = meetingLive;
    liveLine.hidden = !meetingLive;
  }
  async function listenMeeting(stream) {
    const owner = principal;
    const turn = { meeting: true, cancel: keepMeetingRest, finish: () => stream.flush() }; // ↑ 한 번: 지금까지 들은 말을 바로 한 줄로
    turnInput = turn;
    let text = '';
    try {
      text = await stream.next();
    } catch (error) {
      keepMeetingRest(); // 멈춘 흐름은 버리고(다음 전화에서 새로 켠다) 듣던 말은 기록에 남긴다.
      throw new RecognitionNotice(window.codiSpeech.voiceError(error));
    } finally {
      if (turnInput === turn) turnInput = null;
    }
    if (!text || principal !== owner || !loop.isRunning()) return '';
    input.value = text;
    input.dataset.voiceDraft = 'true';
    input.dispatchEvent(new Event('input', {bubbles: true}));
    return text;
  }
  /** 전화로 듣는 중 ↑ 한 번: 지금까지 말한 것으로 차례를 끝내 받아쓰고 보낸다. 끝낼 차례가 있었으면 true. */
  function finishListening() {
    if (!turnInput || !loop.isRunning() || typeof turnInput.finish !== 'function') return false;
    turnInput.finish();
    return true;
  }

  // ---------- 같이 듣기: 기록장·기록 카드 ----------
  // 기록은 원장 휴대폰(이 화면)에만 둔다. 화면을 다시 불러도 이어지게 localStorage에 원장별로 저장한다.
  let meeting = emptyMeeting();
  const meetingKey = () => 'codiMeetingListen:' + principal;
  function loadMeeting() {
    meeting = emptyMeeting();
    try {
      const saved = principal ? JSON.parse(localStorage.getItem(meetingKey())) : null;
      if (saved && Array.isArray(saved.lines)) meeting = { ...emptyMeeting(), ...saved, lines: saved.lines.filter(line => typeof line === 'string') };
    } catch (_) { /* 기록 없이 시작 */ }
    renderMeeting();
  }
  function saveMeeting(next) {
    meeting = next;
    try { if (principal) localStorage.setItem(meetingKey(), JSON.stringify(meeting)); } catch (_) { /* 이번 화면에서만 기록 */ }
    renderMeeting();
  }
  const meetingCard = document.createElement('section');
  meetingCard.id = 'codiMeeting'; meetingCard.className = 'codi-meeting'; meetingCard.hidden = true;
  meetingCard.setAttribute('aria-label', '같이 듣기 기록');
  meetingCard.setAttribute('aria-live', 'polite');
  form.parentNode.insertBefore(meetingCard, form);
  function meetingButton(label, onClick) {
    const button = document.createElement('button');
    button.type = 'button'; button.textContent = label;
    button.addEventListener('click', onClick);
    return button;
  }
  function renderMeeting() {
    meetingCard.replaceChildren();
    liveLine = null;
    const running = loop.isRunning();
    const hasRecord = meeting.lines.length > 0 && !meeting.summarized;
    if (!principal || (!meeting.active && !hasRecord && !running)) { meetingCard.hidden = true; return; }
    if (!meeting.active && !hasRecord) {
      // 음성 대화 중: 「같이 듣기」로 바꾸는 작은 단추만.
      meetingCard.append(meetingButton('같이 듣기', startMeetingInCall));
      meetingCard.hidden = false; return;
    }
    const view = meetingCardView(meeting);
    const title = document.createElement('strong'); title.textContent = view.title;
    meetingCard.append(title);
    if (meeting.active) {
      const notice = document.createElement('p'); notice.className = 'codi-meeting-notice';
      notice.textContent = running ? meetingNotice + ' 「코디야 …」로 부르면 답해요.' : '전화 버튼을 누르면 이어서 들어요.';
      meetingCard.append(notice);
    }
    for (const line of view.recent) { const p = document.createElement('p'); p.textContent = line; meetingCard.append(p); }
    if (meeting.active) {
      liveLine = document.createElement('p'); liveLine.className = 'codi-meeting-live';
      liveLine.textContent = meetingLive; liveLine.hidden = !meetingLive;
      meetingCard.append(liveLine);
    }
    const actions = document.createElement('div'); actions.className = 'codi-meeting-actions';
    actions.append(meetingButton('정리', summarizeMeeting));
    if (meeting.active) actions.append(meetingButton('그만', stopMeeting));
    meetingCard.append(actions);
    meetingCard.hidden = false;
  }
  /** 같이 듣기 시작. 정리를 아직 안 보낸 기록이 있으면 그 뒤에 이어 적는다. */
  function startMeeting() {
    saveMeeting({ ...(meeting.summarized ? emptyMeeting() : meeting), active: true, summarized: false });
  }
  /** 전화 중 [같이 듣기]: 모드를 바꾸고, 진행 중인 보통 차례를 끊어 바로 줄 단위 듣기로 넘어간다. */
  function startMeetingInCall() {
    const change = meetingSwitch(turnInput, input.value);
    startMeeting();
    if (change.line) saveMeeting(appendMeetingLine(meeting, change.line));
    if (change.cancelTurn) {
      const turn = turnInput;
      turnInput = null;
      clearVoiceDraft();
      turn.cancel();
    }
  }
  /** [그만]: 듣기를 끝낸다(기록은 정리를 보낼 때까지 남긴다). 끝난 뒤 말이 코디에게 가지 않게 음성 대화도 끝낸다. */
  function stopMeeting() {
    keepMeetingRest();
    saveMeeting({ ...meeting, active: false });
    endTalk();
  }
  /** [정리]: 전체 기록을 코디에게 보낸다. */
  function summarizeMeeting() {
    keepMeetingRest();
    const message = meetingSummaryMessage(meeting, '');
    const running = loop.isRunning();
    saveMeeting({ ...meeting, active: false, sent: meeting.lines.length, summarized: true });
    endTalk();
    if (running && input.value) { input.value = ''; delete input.dataset.voiceDraft; input.dispatchEvent(new Event('input', {bubbles: true})); }
    window.codiSendWhenReady?.(message);
  }
  function clearVoiceDraft() {
    input.value = ''; delete input.dataset.voiceDraft;
    input.dispatchEvent(new Event('input', {bubbles: true}));
  }

  // ---------- 음성 대화 버튼 ----------
  const talk = document.createElement('button');
  talk.type = 'button'; talk.id = 'codiTalk'; talk.className = 'codi-mic codi-talk';
  talk.setAttribute('aria-pressed', 'false'); talk.setAttribute('aria-label', '코디와 음성 대화 시작');
  talk.innerHTML = '<svg aria-hidden="true" viewBox="0 0 24 24"><path d="M6.6 10.8a15 15 0 0 0 6.6 6.6l2.2-2.2a1 1 0 0 1 1-.25 11.4 11.4 0 0 0 3.6.6 1 1 0 0 1 1 1V20a1 1 0 0 1-1 1A17 17 0 0 1 3 4a1 1 0 0 1 1-1h3.5a1 1 0 0 1 1 1c0 1.25.2 2.45.6 3.6a1 1 0 0 1-.25 1z"/></svg>';
  form.insertBefore(talk, sendButton || null);
  const labels = { listening: '듣는 중… 말을 멈추면 자동으로 보내요.', thinking: '코디가 생각 중…', speaking: '코디가 답하는 중…' };
  const loop = createTalkLoop({
    listen,
    patient: () => meeting.active,
    prepare: () => gate.beginCall(),
    send: async (text, sameTurn) => {
      const owner=principal;
      // 앱의 통화 알림이 켜져 있으면 다른 앱 위에서도 보낸다.
      if (!sameTurn() || owner!==principal || (document.hidden && !call.isActive()) || speakableText(input.value)!==text) return '';
      if (meeting.active) {
        // 같이 듣기: 들은 말은 기록만. 「코디야 …」면 새 기록과 질문을, 「코디야 정리해 줘」면 전체 기록을 보낸다.
        const route = meetingRoute(text);
        if (route.kind === 'record') { saveMeeting(appendMeetingLine(meeting, text)); clearVoiceDraft(); return ''; }
        // 질문·정리: 듣기를 멈춰 코디의 답 소리가 기록되지 않게 한다(답한 뒤 다음 듣기에서 다시 켠다). 그새 들은 말은 기록에 남긴다.
        keepMeetingRest();
        const question = maskMeetingText(route.question);
        let message;
        if (route.kind === 'summary') {
          message = meetingSummaryMessage(meeting, question);
          saveMeeting({ ...meeting, active: false, sent: meeting.lines.length, summarized: true });
        } else {
          const asked = meetingQuestionMessage(meeting, question);
          message = asked.message; saveMeeting(asked.meeting);
        }
        input.value = message;
        input.dispatchEvent(new Event('input', {bubbles: true}));
      }
      const answer = nextAnswer();
      form.requestSubmit();
      return answer;
    },
    speak,
    state: value => {
      const on = value !== 'idle';
      talk.setAttribute('aria-pressed', String(on));
      talk.setAttribute('aria-label', on ? '음성 대화 끝내기' : '코디와 음성 대화 시작');
      app.classList.toggle('talk-active', on);
      window.dispatchEvent(new Event('codi-voice-state')); // ↑ 단추를 전화 중에도 눌리게(codi_work_agent.js)
      if (!on) gate.endCall();
      void call.state(value);
      // 코디 얼굴: 통화 내내 크게, 말할 때 조금 더(codi_character.js). 대화 내용은 싣지 않는다.
      window.dispatchEvent(new CustomEvent('codi-voice-call', { detail: value }));
      if (!on) void bubble.sync({ calling: false, hidden: document.hidden });
      const label = meeting.active && value === 'listening' ? '듣고 기록 중… 「코디야」로 부르면 답해요.' : labels[value];
      if (voiceStatus) voiceStatus.textContent = on ? '🎙 ' + (meeting.active ? '같이 듣기' : '음성 대화') + ' · ' + label + ' (전화 버튼을 다시 누르면 끝)' : '';
      renderMeeting();
      window.dispatchEvent(new CustomEvent('codi-voice-pose', { detail: value === 'listening' ? 'input' : value === 'thinking' ? 'read' : 'idle' }));
    },
    message: text => { if (voiceStatus) voiceStatus.textContent = text; }
  });
  function endTalk() { loop.stop(); stopListening(); stopPlayback(); }
  // 앱(코디 통화 알림·떠 있는 코디)과 잇기. 브라우저에서는 플러그인이 없어 예전 그대로다.
  const callPlugin = window.Capacitor?.isPluginAvailable?.('CodiCall') ? window.Capacitor.Plugins.CodiCall : null;
  const askedKey = 'codiBubbleAsked';
  const call = createCallBridge(callPlugin, {
    hangUp: endTalk,
    send: () => { finishListening(); },
    screen: event => {
      const file = screenFile(event.image, event.mime);
      if (file && window.codiAttachScreen?.(file)) {
        if (voiceStatus) voiceStatus.textContent = '화면 1장을 붙였어요. 이어서 말씀하시면 함께 보냅니다.';
        void callPlugin.screenAttached().catch(() => {});
      }
    },
    confirm: text => window.confirm(text),
    asked: () => { try { return localStorage.getItem(askedKey) === '1'; } catch (_) { return false; } },
    remember: () => { try { localStorage.setItem(askedKey, '1'); } catch (_) { /* 이번 화면만 */ } }
  });
  window.codiCallActive = () => loop.isRunning() && call.isActive();
  // 통화 중 다른 앱으로 가면 도우미의 떠 있는 코디(코디 자신의 떠 있는 코디가 없을 때만).
  const helperPlugin = window.Capacitor?.isPluginAvailable?.('CodiHelper') ? window.Capacitor.Plugins.CodiHelper : null;
  const bubble = createHelperBubble(helperPlugin, {
    ownBubble: async () => Boolean(callPlugin && (await callPlugin.overlayStatus())?.overlay)
  });
  const syncBubble = hidden => void bubble.sync({ calling: window.codiCallActive(), hidden });

  // Bind to a submitted turn. A history render, greeting or streaming preview never requests playback.
  let readRoom = null;
  const preferenceKey = 'codiReadAloudRoom';
  function remember(room) {
    readRoom = room;
    try {
      if (room) sessionStorage.setItem(preferenceKey, JSON.stringify([principal, room]));
      else sessionStorage.removeItem(preferenceKey);
    } catch (_) { /* Current page still remembers the preference. */ }
  }
  window.codiReadAloud = (message, room) => {
    const command = readCommand(message);
    const phoneTurn = loop.isRunning();
    if (command === 'off') {
      remember(null);
      endTalk();
      return;
    }
    const read = command || (room && readRoom === room);
    return (completedRoom, row) => {
      if (command === 'always') remember(completedRoom);
      if (read && !phoneTurn && gate.canListenAloud() && !document.hidden) void readAnswer(row);
    };
  };
  talk.addEventListener('click', () => {
    if (loop.isRunning()) { endTalk(); return; }
    const voiceDraft = input.dataset.voiceDraft === 'true';
    const blocked = talkBlockedReason({ signedIn: Boolean(principal), dictating: app.classList.contains('voice-active'), draft: input.value, voiceDraft });
    if (blocked) { if (voiceStatus) voiceStatus.textContent = blocked; return; }
    if (voiceDraft && input.value) { input.value = ''; delete input.dataset.voiceDraft; input.dispatchEvent(new Event('input', {bubbles: true})); }
    // 답을 읽는 중이면 prepare 에서 멈추고 전화를 시작한다. 앱에서는 처음 한 번 떠 있는 코디 권한을 설명한다.
    void call.prepare().then(start => {
      if (start) loop.start();
      else if (voiceStatus) voiceStatus.textContent = overlayLater;
    });
  });
  input.addEventListener('beforeinput', () => { if (loop.isRunning()) endTalk(); });
  // 전화로 듣는 중 ↑: 차례를 끝내 받아쓰기로 넘긴다. 그 뒤 보내기는 전화가 한다.
  // 「담당님 오셨는데 물어봐」「같이 들어 줘」: 그 말은 코디에게 그대로 보내고(인사·질문 시작), 이어서 같이 듣기로 바꾼다.
  form.addEventListener('submit', () => {
    if (!principal || meeting.active || !meetingStartCommand(input.value.trim())) return;
    startMeeting();
    if (loop.isRunning()) return;
    // 글로 시킨 경우: 코디 답이 온 뒤 듣기를 시작한다.
    void nextAnswer().then(() => {
      if (!meeting.active || !principal || loop.isRunning()) return;
      void call.prepare().then(start => { if (start) loop.start(); });
    });
  }, true);
  // 입력창에 보이는 글은 말하는 동안의 중간 글이다. 그 글을 그대로 보내지 않고(앞부분이 빠지고 답 소리도 안 났다,
  // 원장 실사용 2026-12-16) 녹음 전체를 받아쓴 글을 전화가 보낸다.
  form.addEventListener('submit', event => {
    if (!finishListening()) return;
    event.preventDefault(); event.stopImmediatePropagation();
  }, true);
  // ■ 정지로 코디 일을 멈추면 전화도 끝낸다(답을 기다리며 듣기로 돌아가지 않는다).
  window.addEventListener('codi-turn-stopped', () => { if (loop.isRunning()) endTalk(); });
  window.addEventListener('pagehide', endTalk);
  document.addEventListener('visibilitychange', () => {
    if (document.hidden && endsWhenHidden({ calling: loop.isRunning(), background: call.isActive() })) endTalk();
    syncBubble(document.hidden);
  });
  // 코디 앱의 멈춤·다시 열림(앱 수명 이벤트). 화면 숨김 이벤트가 늦거나 빠지는 휴대폰도 같은 규칙으로.
  document.addEventListener('pause', () => syncBubble(true));
  document.addEventListener('resume', () => syncBubble(false));

  // ---------- 전화 비서 통화 요약 카드 ----------
  const calls = document.createElement('section');
  calls.id = 'codiCalls'; calls.className = 'codi-calls'; calls.hidden = true;
  calls.setAttribute('aria-label', '전화 비서 통화 요약');
  area.insertBefore(calls, area.firstChild);
  let callTimer = null;
  function renderCalls(cards) {
    calls.replaceChildren();
    if (!Array.isArray(cards) || cards.length === 0) { calls.hidden = true; return; }
    const heading = document.createElement('h2'); heading.textContent = '📞 전화 비서가 받은 전화'; calls.append(heading);
    for (const card of cards.slice(0, 5)) {
      const lines = callCardLines(card);
      const box = document.createElement('article'); box.className = 'codi-call-card';
      const title = document.createElement('strong'); title.textContent = lines.title;
      const time = document.createElement('time'); time.textContent = lines.time;
      const purpose = document.createElement('p'); purpose.textContent = lines.purpose;
      const callback = document.createElement('p'); callback.textContent = lines.callback;
      box.append(title, time, purpose, callback);
      calls.append(box);
    }
    calls.hidden = false;
  }
  async function loadCalls() {
    if (!principal || document.hidden) return;
    const owner = principal;
    try {
      const response = await fetch('/api/codi/calls', { credentials: 'same-origin', cache: 'no-store' });
      if (owner !== principal) return;
      renderCalls(response.ok ? await response.json() : []);
    } catch (error) { /* 다음 주기에 다시 읽는다 */ }
  }

  window.addEventListener('codi-session', event => {
    const next = event.detail?.principal || null;
    if (next !== principal) {
      endTalk(); renderCalls([]); readRoom = null;
      try {
        const saved = JSON.parse(sessionStorage.getItem(preferenceKey));
        if (next && saved?.[0] === next) readRoom = saved[1];
        else if (next) remember(null);
      } catch (_) { remember(null); }
    }
    principal = next;
    talk.disabled = !principal;
    loadMeeting();
    clearInterval(callTimer);
    if (principal) { void loadCalls(); callTimer = setInterval(loadCalls, 30000); }
  });
  document.addEventListener('visibilitychange', () => { if (!document.hidden) void loadCalls(); });
  talk.disabled = true;

})();
