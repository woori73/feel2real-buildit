(function () {
  'use strict';
  // 코디 목소리: 「소리로 듣기」, 통화처럼 말하는 음성 대화, 전화 비서 통화 요약 카드.
  // 대화 엔진(codi_work_agent.js)은 건드리지 않고, 입력창에 넣고 보내는 화면 동작만 이어 붙인다.

  /** 답 글에서 읽을 텍스트만 뽑는다(굵게 표시 제거, 공백 정리). */
  function speakableText(text) {
    return String(text || '').replaceAll('**', '').replace(/\s+/g, ' ').trim().slice(0, 5000);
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

  const shortReplies = new Set(['네', '응', '예', '맞아', '맞아요', '그래', '아니', '아니요', '아니오', '아냐', '취소']);

  /**
   * 통화처럼 말하기: 듣기 → 보내기 → 답 기다리기 → 소리로 답하기를 멈출 때까지 반복한다.
   * 의존성을 모두 주입받아 테스트에서 화면·마이크 없이 돌린다.
   */
  function createTalkLoop({ listen, send, speak, state, message, expectsReply = () => false, maxMisses = 2 }) {
    let running = false, generation = 0;
    async function run(turn) {
      let misses = 0;
      while (running && turn === generation) {
        state('listening');
        let heard = '';
        try { heard = speakableText(await listen()); } catch (_) {
          if (running && turn === generation) message('음성 연결이 끊겼어요. 입력 내용을 확인해 주세요.');
          break;
        }
        if (!running || turn !== generation) return;
        if (!heard) {
          if (++misses >= maxMisses) { message('말소리를 두 번 듣지 못해 음성 대화를 멈췄습니다.'); break; }
          continue;
        }
        const words = heard.replace(/[\p{P}\s]+$/gu, '');
        if (!words || (words.split(/\s+/).length <= 2 && !shortReplies.has(words) && !expectsReply())) {
          message('짧게 들렸어요. 입력 내용을 확인해 주세요.');
          break;
        }
        misses = 0;
        state('thinking');
        let answer = '';
        try { answer = speakableText(await send(heard, () => running && turn === generation)); } catch (error) { answer = ''; }
        if (!running || turn !== generation) return;
        if (!answer) { message('코디 답을 받지 못해 음성 대화를 멈췄습니다.'); break; }
        state('speaking');
        try { await speak(answer); } catch (error) { /* 소리가 실패해도 글 답은 화면에 있다 */ }
      }
      if (turn === generation) { running = false; state('idle'); }
    }
    return {
      start() { if (running) return; running = true; void run(++generation); },
      stop() { if (!running) return; running = false; generation++; state('idle'); },
      isRunning: () => running
    };
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { speakableText, callCardLines, createTalkLoop };
  if (typeof document === 'undefined') return;

  const $ = id => document.getElementById(id);
  const app = $('codiChat'), log = $('codiWorkLog'), form = $('codiWorkForm'), input = $('codiWorkCommand'),
    area = $('codiWorkArea'), sendButton = $('codiWorkSend'), voiceStatus = $('codiWorkVoiceStatus');
  if (!app || !log || !form || !input) return;
  let principal = null, audio = null, speechPlugin = null, webRecognizer = null, stopAudio = null;

  // ---------- 목소리 고르기: female = 평소 Supertonic F1, 시연 모드 미나(ElevenLabs), male = Supertonic M1 ----------
  let voice = 'female';
  try { if (localStorage.getItem('codiVoice') === 'male') voice = 'male'; } catch (error) { /* 기본 여성 */ }
  const voicePick = document.createElement('button');
  voicePick.type = 'button'; voicePick.className = 'codi-voice-pick';
  function showVoice() {
    voicePick.textContent = voice === 'male' ? '목소리: 남성' : '목소리: 여성';
    voicePick.setAttribute('aria-label', '코디 목소리 바꾸기, 지금 ' + (voice === 'male' ? '남성' : '여성'));
  }
  voicePick.addEventListener('click', () => {
    voice = voice === 'male' ? 'female' : 'male'; showVoice();
    try { localStorage.setItem('codiVoice', voice); } catch (error) { /* 저장 못 해도 이번 화면에서는 적용 */ }
  });
  showVoice();
  ($('codiMenu') || form).append(voicePick);

  // ---------- 소리 내기 ----------
  function deviceSpeak(text) {
    return new Promise(resolve => {
      if (!('speechSynthesis' in window)) return resolve();
      const utterance = new SpeechSynthesisUtterance(text);
      utterance.lang = 'ko-KR'; utterance.onend = resolve; utterance.onerror = resolve;
      stopAudio = () => { window.speechSynthesis.cancel(); resolve(); };
      window.speechSynthesis.speak(utterance);
    });
  }
  async function speak(text) {
    if (stopAudio) stopAudio();
    const clean = speakableText(text);
    if (!clean) return;
    const response = await fetch('/api/codi/tts', { method: 'POST', credentials: 'same-origin', cache: 'no-store',
      headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ text: clean, voice }) });
    if (!response.ok) {
      // 코디 목소리가 꺼져 있으면(503 데모) 기기 목소리로 대신 읽는다.
      if (response.status === 503) return deviceSpeak(clean);
      throw new Error('tts ' + response.status);
    }
    const url = URL.createObjectURL(await response.blob());
    return new Promise(resolve => {
      audio = new Audio(url);
      const done = () => { URL.revokeObjectURL(url); audio = null; stopAudio = null; resolve(); };
      stopAudio = () => { if (audio) audio.pause(); done(); };
      audio.onended = done; audio.onerror = done;
      audio.play().catch(done);
    });
  }

  // ---------- 「소리로 듣기」 버튼 ----------
  // 답 글 안에 넣으면 답 텍스트가 바뀌므로, 답 바로 아래 줄에 따로 둔다.
  function addListenButton(node) {
    if (!(node instanceof HTMLElement) || !node.matches('article.codi-answer[data-complete], article.codi-first-message')) return;
    if (node.nextElementSibling?.classList.contains('codi-listen-row')) return;
    const row = document.createElement('div'); row.className = 'codi-listen-row';
    const button = document.createElement('button');
    button.type = 'button'; button.className = 'codi-listen'; button.textContent = '🔊 소리로 듣기';
    button.addEventListener('click', async () => {
      const text = node.querySelector(':scope > p')?.textContent || '';
      button.textContent = '🔊 읽는 중…';
      try { await speak(text); } catch (error) { if (voiceStatus) voiceStatus.textContent = '소리를 내지 못했습니다. 잠시 뒤 다시 눌러 주세요.'; }
      button.textContent = '🔊 소리로 듣기';
    });
    const suggestions = node.querySelector('.codi-answer-actions');
    if (suggestions) suggestions.prepend(button);
    else { row.append(button); node.after(row); }
  }

  // 다음 코디 답을 기다린다(글 답 또는 승인 카드).
  function nextAnswer(timeoutMs = 110000) {
    return new Promise(resolve => {
      const observer = new MutationObserver(records => {
        for (const record of records) for (const node of record.addedNodes) {
          if (!(node instanceof HTMLElement)) continue;
          if (node.matches('article.codi-answer[data-complete]')) return finish(node.querySelector(':scope > p')?.textContent || '');
          if (node.matches('section.codi-work-card')) return finish(node.querySelector(':scope > p')?.textContent || '');
        }
      });
      const timer = setTimeout(() => finish(''), timeoutMs);
      function finish(text) { observer.disconnect(); clearTimeout(timer); resolve(text); }
      observer.observe(log, { childList: true, subtree: true });
    });
  }

  // ---------- 듣기(받아쓰기) ----------
  function androidPlugin() {
    const cap = window.Capacitor;
    return cap?.getPlatform?.() === 'android' ? cap.Plugins?.SpeechRecognition : null;
  }
  let turnInput;
  function listen() {
    return new Promise((resolve,reject) => {
      const plugin = androidPlugin() || window.codiSpeech.browserPlugin(window.SpeechRecognition || window.webkitSpeechRecognition);
      let finalText='';
      const owner=principal;
      turnInput=window.codiSpeech.createVoiceInput({plugin, current:()=>principal===owner && loop.isRunning(),
        maxLength:Infinity, readDraft:()=>({value:input.value,start:input.value.length,end:input.value.length}),
        writeDraft:text=>{ input.value=text; input.dispatchEvent(new Event('input',{bubbles:true})); },
        onFinalized:text=>{ finalText=text; }, onFailure:()=>reject(new Error('recognition failed')),
        interim:text=>{ if (voiceStatus) voiceStatus.textContent=text; }, message:()=>{},
        state:value=>{ if(value==='idle') { turnInput=null; if (!finalText && input.value.trim()) reject(new Error('incomplete dictation')); else resolve(finalText); } }
      });
      void turnInput.start();
    });
  }
  function stopListening() { turnInput?.cancel(); turnInput=null; }

  // ---------- 음성 대화 버튼 ----------
  const talk = document.createElement('button');
  talk.type = 'button'; talk.id = 'codiTalk'; talk.className = 'codi-mic codi-talk';
  talk.setAttribute('aria-pressed', 'false'); talk.setAttribute('aria-label', '코디와 음성 대화 시작');
  talk.innerHTML = '<svg aria-hidden="true" viewBox="0 0 24 24"><path d="M6.6 10.8a15 15 0 0 0 6.6 6.6l2.2-2.2a1 1 0 0 1 1-.25 11.4 11.4 0 0 0 3.6.6 1 1 0 0 1 1 1V20a1 1 0 0 1-1 1A17 17 0 0 1 3 4a1 1 0 0 1 1-1h3.5a1 1 0 0 1 1 1c0 1.25.2 2.45.6 3.6a1 1 0 0 1-.25 1z"/></svg>';
  form.insertBefore(talk, sendButton || null);
  const labels = { listening: '듣는 중… 말씀하세요.', thinking: '코디가 생각 중…', speaking: '코디가 답하는 중…' };
  const loop = createTalkLoop({
    listen,
    expectsReply: () => {
      const answers = log.querySelectorAll('article.codi-answer[data-complete]');
      if (answers[answers.length - 1]?.hasAttribute('data-asks-question')) return true;
      return Array.from(log.querySelectorAll('.codi-work-card button[data-action="APPROVE"]:enabled:not([data-stale="true"])'))
        .some(button => button.getClientRects().length > 0);
    },
    send: async (text, sameTurn) => {
      const owner=principal;
      await new Promise(resolve=>setTimeout(resolve,1500));
      if (!sameTurn() || owner!==principal || document.hidden || speakableText(input.value)!==text) return '';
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
      if (voiceStatus) voiceStatus.textContent = on ? '🎙 음성 대화 · ' + labels[value] + ' (전화 버튼을 다시 누르면 끝)' : '';
      window.dispatchEvent(new CustomEvent('codi-voice-pose', { detail: value === 'listening' ? 'input' : value === 'thinking' ? 'read' : 'idle' }));
    },
    message: text => { if (voiceStatus) setTimeout(() => { voiceStatus.textContent = text; }, 0); }
  });
  function endTalk() { loop.stop(); stopListening(); if (stopAudio) stopAudio(); }
  talk.addEventListener('click', () => {
    if (loop.isRunning()) { endTalk(); return; }
    if (!principal || input.value.trim()) return;
    loop.start();
  });
  input.addEventListener('beforeinput', () => { if (loop.isRunning()) endTalk(); });
  window.addEventListener('pagehide', endTalk);
  document.addEventListener('visibilitychange', () => { if (document.hidden) endTalk(); });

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
    if (next !== principal) { endTalk(); renderCalls([]); }
    principal = next;
    talk.disabled = !principal;
    clearInterval(callTimer);
    if (principal) { void loadCalls(); callTimer = setInterval(loadCalls, 30000); }
  });
  document.addEventListener('visibilitychange', () => { if (!document.hidden) void loadCalls(); });
  talk.disabled = true;

  for (const node of log.children) addListenButton(node);
  new MutationObserver(records => {
    for (const record of records) for (const node of record.addedNodes) addListenButton(node);
  }).observe(log, { childList: true, subtree: true });
})();
