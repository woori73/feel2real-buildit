(function () {
  'use strict';
  const fallback = '음성 입력을 사용할 수 없습니다. 입력창을 누른 뒤 휴대폰 키보드의 마이크를 이용하거나 직접 입력해 주세요.';

  const reinstall = '앱을 최신 버전으로 다시 설치해 주세요';
  const unavailable = '이 휴대폰에서 음성 인식을 찾지 못했습니다. 키보드 마이크를 써 주세요';
  const permissionDenied = '설정 → 앱 → 코디 → 권한에서 마이크를 허용해 주세요';

  function insertTranscript(draft, matches, maxLength) {
    const text = Array.isArray(matches) && typeof matches[0] === 'string' ? matches[0].trim() : '';
    if (!text) return null;
    const before = draft.value.slice(0, draft.start), after = draft.value.slice(draft.end);
    const value = before + (before && !/\s$/.test(before) ? ' ' : '') + text + (after && !/^\s/.test(after) ? ' ' : '') + after;
    return value.length <= maxLength ? value : null;
  }

  // This controller only edits a draft. It has no transport or approval capability.
  function createVoiceInput({ plugin, current, readDraft, writeDraft, state, message, maxLength,
    schedule = setTimeout, unschedule = clearTimeout }) {
    let generation = 0, running = false, listener = null, timer = null, silenceTimer = null;
    function cleanup() {
      unschedule(timer); unschedule(silenceTimer);
      if (listener) { Promise.resolve(listener.remove()).catch(() => {}); listener = null; }
    }
    function cancel() {
      const wasRunning = running;
      generation++; running = false; cleanup();
      // Stop also covers cancellation while start() is still awaiting its first result.
      if (wasRunning && plugin) Promise.resolve(plugin.stop()).catch(() => {});
      if (wasRunning) state('idle');
    }
    async function start() {
      if (running) { cancel(); message('음성 입력을 취소했습니다. 기존 입력은 유지됩니다.'); return; }
      if (!current()) return;
      const turn = ++generation, draft = readDraft();
      const valid = () => running && turn === generation && current();
      function timeout() {
        if (!valid()) return;
        cancel(); message('음성 입력 시간이 끝났습니다. 받아쓴 내용을 확인해 주세요.');
      }
      function waitForSpeech() {
        unschedule(silenceTimer);
        silenceTimer = schedule(timeout, 30000);
      }
      running = true; state('requesting');
      try {
        if (!plugin) { message(reinstall); return; }
        const availability = await plugin.available();
        if (!valid()) return;
        if (availability.available === false) { message(unavailable); return; }
        const permission = await plugin.checkPermissions();
        if (!valid()) return;
        const granted = permission.speechRecognition === 'granted' ? permission : await plugin.requestPermissions();
        if (!valid()) return;
        if (granted.speechRecognition !== 'granted') { message(permissionDenied); return; }
        const handle = await plugin.addListener('listeningState', event => {
          if (!valid()) return;
          if (event.status === 'started') {
            unschedule(silenceTimer);
            silenceTimer = null;
          } else if (event.status === 'stopped') waitForSpeech();
          state(event.status === 'stopped' ? 'converting' : 'listening');
        });
        if (!valid()) { await handle.remove(); return; }
        listener = handle;
        timer = schedule(timeout, 120000);
        let expected = draft.value, transcript = '', failures = 0;
        waitForSpeech();
        while (valid()) {
          state('listening');
          let phrase, recognitionError;
          try {
            const result = await plugin.start({ language: 'ko-KR', maxResults: 1, partialResults: false, popup: false });
            phrase = result.matches?.[0]?.trim();
          } catch (error) {
            if (['Missing permission', 'Insufficient permissions', 'CANCELLED'].includes(error?.message)) throw error;
            recognitionError = error;
          }
          if (!valid()) return;
          if (readDraft().value !== expected) {
            message('입력 내용이 바뀌어 음성 결과를 넣지 않았습니다. 다시 눌러 주세요.');
            return;
          }
          if (!phrase) {
            if (++failures < 2) {
              if (silenceTimer === null) waitForSpeech();
              continue;
            }
            const noSpeech = !recognitionError || ['No match', 'No speech input'].includes(recognitionError.message);
            message(noSpeech ? '음성을 두 번 연속 듣지 못했습니다. 받아쓴 내용은 그대로입니다. 다시 눌러 주세요.' : fallback);
            return;
          }
          failures = 0;
          transcript = transcript ? transcript + ' ' + phrase : phrase;
          const value = insertTranscript(draft, [transcript], maxLength);
          if (value === null) {
            message(maxLength.toLocaleString('ko-KR') + '자까지 입력할 수 있습니다. 지금까지 받아쓴 내용을 확인해 주세요.');
            return;
          }
          expected = value;
          writeDraft(value);
          if (value.length === maxLength) {
            message(maxLength.toLocaleString('ko-KR') + '자까지 받아썼습니다. 내용을 확인해 주세요.');
            return;
          }
          waitForSpeech();
        }
      } catch (error) {
        if (valid()) {
          // The Android permission may change between checkPermissions and start.
          const denied = error?.message === 'Missing permission' || error?.message === 'Insufficient permissions';
          message(denied ? permissionDenied : fallback);
        }
      } finally {
        if (turn === generation) {
          running = false; cleanup(); state('idle');
          // The Android recognizer is destroyed even after no-match/errors.
          if (plugin) Promise.resolve(plugin.stop()).catch(() => {});
        }
      }
    }
    return { start, cancel, isRunning: () => running };
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { createVoiceInput, insertTranscript, fallback };
  if (typeof document === 'undefined') return;
  const $ = id => document.getElementById(id), app = $('codiChat');
  let principal = null, recording = null;
  const modes = [{ input: $('codiWorkCommand'), mic: $('codiWorkMic'), status: $('codiWorkVoiceStatus'),
    form: $('codiWorkForm'), footer: $('codiWorkComposer') }];
  function available(mode) { return Boolean(principal) && !app.classList.contains('checking') && !mode.footer.hidden; }
  function controls() {
    for (const mode of modes) {
      mode.mic.disabled = !available(mode) || Boolean(recording && recording.mode !== mode);
    }
  }
  function cancel() {
    if (!recording) return;
    const previous = recording; recording = null; previous.controller.cancel();
    previous.mode.status.textContent = '';
    app.classList.remove('voice-active'); controls();
  }
  function setState(mode, value) {
    const busy = value !== 'idle';
    mode.mic.setAttribute('aria-pressed', String(busy));
    mode.mic.setAttribute('aria-label', '학원 업무 ' + (busy ? '음성 입력 취소' : '음성 입력'));
    if (busy) {
      app.classList.add('voice-active');
      mode.status.textContent = value === 'requesting' ? '음성 인식 준비 중…' : value === 'converting' ? '텍스트로 변환 중…' : '듣는 중… 마이크를 다시 누르면 멈춥니다. 자동으로 전송하지 않습니다.';
    } else {
      app.classList.remove('voice-active');
      if (recording?.mode === mode) recording = null;
    }
    // Reuse existing mascot states, without putting a transcript into the event bus.
    window.dispatchEvent(new CustomEvent('codi-voice-pose', { detail: busy ? (value === 'converting' ? 'read' : 'input') : mode.input.value ? 'read' : 'idle' }));
    controls();
  }
  for (const mode of modes) {
    mode.mic.addEventListener('click', () => {
      if (!available(mode)) return;
      if (recording) {
        cancel(); mode.status.textContent = '받아쓰기를 멈췄습니다. 입력 내용을 확인해 주세요.'; return;
      }
      const owner = principal;
      const cap = window.Capacitor;
      const plugin = cap?.getPlatform?.() === 'android' ? cap.Plugins?.SpeechRecognition : null;
      const controller = createVoiceInput({ plugin, maxLength: mode.input.maxLength > 0 ? mode.input.maxLength : Infinity,
        current: () => owner === principal && available(mode),
        readDraft: () => ({ value: mode.input.value, start: mode.input.selectionStart, end: mode.input.selectionEnd }),
        writeDraft: value => {
          mode.input.value = value;
          mode.input.dispatchEvent(new Event('input', { bubbles: true }));
          mode.input.focus();
        },
        state: value => setState(mode, value),
        message: value => { mode.status.textContent = value; }
      });
      recording = { mode, controller }; void controller.start();
    });
    mode.input.addEventListener('beforeinput', () => {
      if (recording?.mode !== mode) return;
      cancel();
      mode.status.textContent = '직접 입력을 시작해 받아쓰기를 멈췄습니다.';
    });
    // A user pressing send always sends the visible draft, never a later STT result.
    mode.form.addEventListener('submit', () => { cancel(); mode.status.textContent = ''; }, true);
  }
  window.addEventListener('codi-session', event => {
    cancel(); principal = event.detail?.principal || null;
    for (const mode of modes) mode.status.textContent = '';
    controls();
  });
  window.addEventListener('pagehide', cancel);
  document.addEventListener('visibilitychange', () => { if (document.hidden) cancel(); });
  // Session refresh removes .checking after its event; observe that exact transition.
  new MutationObserver(controls).observe(app, { attributes: true, attributeFilter: ['class'] });
  controls();
})();
