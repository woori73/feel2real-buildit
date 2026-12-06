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
  function createVoiceInput({ plugin, current, readDraft, writeDraft, state, message, maxLength = 2000,
    schedule = setTimeout, unschedule = clearTimeout }) {
    let generation = 0, running = false, listener = null, timer = null;
    function cleanup() {
      unschedule(timer); timer = null;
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
          if (valid()) state(event.status === 'stopped' ? 'converting' : 'listening');
        });
        if (!valid()) { await handle.remove(); return; }
        listener = handle;
        timer = schedule(() => {
          if (!valid()) return;
          cancel(); message('음성 입력 시간이 끝났습니다. 다시 누르거나 키보드 마이크를 이용해 주세요.');
        }, 30000);
        state('listening');
        const result = await plugin.start({ language: 'ko-KR', maxResults: 1, partialResults: false, popup: false });
        if (!valid()) return;
        const value = insertTranscript(draft, result.matches, maxLength);
        if (value === null) {
          message('음성을 확인하지 못했거나 2,000자를 넘었습니다. 기존 입력은 유지됩니다. 다시 누르거나 키보드 마이크를 이용해 주세요.');
        } else if (readDraft().value !== draft.value) {
          message('입력 내용이 바뀌어 음성 결과를 넣지 않았습니다. 다시 눌러 주세요.');
        } else {
          writeDraft(value);
          message('음성 입력 확인 후 보내세요. 자동으로 전송하지 않습니다.');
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
  const modes = ['codi', 'codiWork'].map(prefix => ({
    prefix, input: $(prefix + 'Command'), mic: $(prefix + 'Mic'), status: $(prefix + 'VoiceStatus'),
    form: $(prefix === 'codi' ? 'codiComposer' : 'codiWorkForm'),
    footer: $(prefix === 'codi' ? 'codiGeneralComposer' : 'codiWorkComposer')
  }));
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
    mode.mic.setAttribute('aria-label', (mode.prefix === 'codi' ? '자유대화 ' : '학원 업무 ') + (busy ? '음성 입력 취소' : '음성 입력'));
    if (busy) {
      app.classList.add('voice-active');
      mode.status.textContent = value === 'requesting' ? '음성 인식 준비 중…' : value === 'converting' ? '텍스트로 변환 중…' : '듣는 중… 마이크를 다시 누르면 취소합니다.';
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
      if (recording) { cancel(); return; }
      const owner = principal;
      const cap = window.Capacitor;
      const plugin = cap?.getPlatform?.() === 'android' ? cap.Plugins?.SpeechRecognition : null;
      const controller = createVoiceInput({ plugin,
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
    // A user pressing send always sends the visible draft, never a later STT result.
    mode.form.addEventListener('submit', () => { cancel(); mode.status.textContent = ''; }, true);
  }
  for (const id of ['codiGeneralTab', 'codiWorkTab']) $(id).addEventListener('click', cancel, true);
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
