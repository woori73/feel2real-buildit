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

  // One controller per visible account and input. Only the two switches persist.
  function createVoiceInput({ plugin, current, readDraft, writeDraft, state, message, preview = () => {},
    segmented = () => false, trace = () => {}, maxLength = 2000, schedule = setTimeout, unschedule = clearTimeout }) {
    let generation = 0, running = false, stopPending, preparing, capability, streamingListener;
    let activeEvent, silenceTimer, timer, legacyListener;
    const controllerId = Math.random().toString(36).slice(2);

    function cancel() {
      generation++;
      activeEvent = null;
      unschedule(timer);
      unschedule(silenceTimer);
      if (legacyListener) { void legacyListener.remove(); legacyListener = null; }
      if (running) {
        running = false;
        if (plugin) stopPending = Promise.resolve(plugin.stop()).catch(() => {});
        preview('');
        state('idle');
      }
    }

    async function prepare() {
      const info = await plugin.available();
      if (!info.available) throw Error('Unavailable');
      let permission = await plugin.checkPermissions();
      if (permission.speechRecognition !== 'granted') permission = await plugin.requestPermissions();
      if (permission.speechRecognition !== 'granted') throw Error('Missing permission');
      if (info.codiStreaming) {
        streamingListener = await plugin.addListener('codiSpeech', event => activeEvent?.(event));
      }
      return info;
    }

    async function dispose() {
      cancel();
      await preparing?.catch(() => {});
      if (streamingListener) await streamingListener.remove();
      capability = streamingListener = null;
    }

    async function start() {
      if (running) { cancel(); return; }
      if (!current()) return;
      const turn = ++generation, draft = readDraft();
      const valid = () => running && turn === generation && current();
      let expected = draft.value, transcript = '', attempt = 0, failures = 0, busyRetries = 0;
      const modeA = segmented();
      running = true;
      trace('누름', modeA ? 'A' : '기본');
      state('requesting');
      function timeout() {
        if (!valid()) return;
        trace('시간 종료'); cancel(); message('음성 입력 시간이 끝났습니다. 받아쓴 내용을 확인해 주세요.');
      }
      function activity() {
        unschedule(silenceTimer);
        silenceTimer = schedule(timeout, 30000);
      }
      function accept(phrase) {
        if (readDraft().value !== expected) {
          cancel(); message('입력 내용이 바뀌어 음성 결과를 넣지 않았습니다. 다시 눌러 주세요.');
          return;
        }
        const next = transcript ? transcript + ' ' + phrase : phrase;
        const value = insertTranscript(draft, [next], maxLength);
        if (value !== null) {
          transcript = next; expected = value;
          writeDraft(value); preview(''); failures = busyRetries = 0; activity();
        }
        if (value === null || value.length === maxLength) {
          cancel(); message('입력은 2,000자까지 가능합니다. 지금까지 받아쓴 내용을 확인해 주세요.');
        }
      }
      try {
        if (!plugin) { message(reinstall); return; }
        await stopPending;
        if (!valid()) return;
        if (!capability) {
          preparing ??= prepare();
          try { capability = await preparing; } finally { preparing = null; }
        }
        if (!valid()) return;
        const streaming = capability.codiStreaming === true;
        if (!streaming) {
          const handle = await plugin.addListener('listeningState', event => activeEvent?.(event));
          if (!valid()) { await handle.remove(); return; }
          legacyListener = handle;
        }
        timer = schedule(timeout, 120000);
        activity();
        while (valid()) {
          attempt++;
          const session = controllerId + '-' + turn + '-' + attempt;
          let firstPartial = true, segments = 0;
          activeEvent = event => {
            if (!valid() || (streaming && event.session !== session)) return;
            if (event.status === 'ready') {
              trace(attempt === 1 ? '인식 준비' : '재시작 준비');
            } else if (event.status === 'started') {
              trace('듣기 시작'); activity(); state('listening');
            } else if (event.status === 'stopped') {
              trace('발화 종료'); state('converting');
            } else if (event.status === 'partial' || event.status === 'segment') {
              const text = event.matches?.[0]?.trim();
              if (!text) return;
              activity();
              if (event.status === 'segment') {
                trace('구간 확정', text.length); segments++; accept(text);
              } else {
                if (firstPartial) trace('첫 중간 결과', text.length);
                firstPartial = false; preview(text);
              }
            }
          };
          state('listening');
          let result, kind;
          try {
            result = await plugin.start({ language: 'ko-KR', maxResults: 1, partialResults: streaming, popup: false,
              ...(streaming ? { codiStreaming: true, segmentedSession: modeA && capability.segmentedSession, session } : {}) });
          } catch (error) {
            if (!valid()) return;
            kind = error?.message;
            if (['Missing permission', 'Insufficient permissions', 'CANCELLED'].includes(kind)) throw error;
            trace('오류', ['RecognitionService busy', 'No match', 'No speech input'].includes(kind) ? kind : '기타');
          }
          if (!valid()) return;
          activeEvent = null;
          preview('');
          trace('세션 종료');
          const phrase = result?.matches?.[0]?.trim();
          if (phrase) {
            trace('최종 수신', phrase.length); accept(phrase);
          } else if (result?.segmentedEnd && segments > 0) {
            trace('연속 세션 완료');
          } else if (kind === 'RecognitionService busy' && busyRetries++ < 3) {
            await new Promise(resolve => schedule(resolve, 100));
          } else if (++failures >= 2 || kind === 'RecognitionService busy') {
            message(!kind || ['No match', 'No speech input'].includes(kind)
              ? '음성을 두 번 연속 듣지 못했습니다. 받아쓴 내용은 그대로입니다. 다시 눌러 주세요.' : fallback);
            return;
          }
          // The patched stop resolves after Android has released the previous recognizer.
          if (streaming && valid()) await plugin.stop();
        }
      } catch (error) {
        if (valid()) {
          if (['Missing permission', 'Insufficient permissions'].includes(error?.message)) {
            if (streamingListener) await streamingListener.remove();
            capability = streamingListener = null;
            message(permissionDenied);
          } else message(error?.message === 'Unavailable' ? unavailable : fallback);
        }
      } finally {
        if (turn === generation) cancel();
      }
    }
    return { start, cancel, dispose, isRunning: () => running };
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
    for (const id of ['voiceTrace', 'voiceSegmented']) if ($(id)) $(id).disabled = busy;
    controls();
  }
  function controllerFor(mode) {
      const owner = principal;
      const cap = window.Capacitor;
      const plugin = cap?.getPlatform?.() === 'android' ? cap.Plugins?.SpeechRecognition : null;
      return createVoiceInput({ plugin,
        current: () => owner === principal && available(mode),
        readDraft: () => ({ value: mode.input.value, start: mode.input.selectionStart, end: mode.input.selectionEnd }),
        writeDraft: value => {
          mode.input.value = value;
          mode.input.dispatchEvent(new Event('input', { bubbles: true }));
          mode.input.focus();
        },
        segmented: () => Boolean($('voiceSegmented')?.checked),
        preview: text => {
          if (text) mode.status.textContent = '듣는 중… ' + text;
          else if (mode.status.textContent.startsWith('듣는 중… ')) mode.status.textContent = '';
        },
        trace: (label, detail) => {
          if (!$('voiceTrace')?.checked) return;
          const now = performance.now();
          if (label === '누름') { mode.began = now; $('voiceReport').textContent = ''; }
          const line = Math.round(now - mode.began) + 'ms ' + label + (detail === undefined ? '' : ' ' + detail);
          console.info('[코디 계측]', line);
          $('voiceReport').textContent += line + '\n';
        },
        state: value => setState(mode, value),
        message: value => { mode.status.textContent = value; }
      });
  }
  for (const mode of modes) {
    mode.mic.addEventListener('click', () => {
      if (!available(mode)) return;
      if (recording) {
        cancel(); mode.status.textContent = '받아쓰기를 멈췄습니다. 입력 내용을 확인해 주세요.'; return;
      }
      const controller = mode.controller ??= controllerFor(mode);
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
    cancel();
    for (const mode of modes) { void mode.controller?.dispose(); mode.controller = null; }
    principal = event.detail?.principal || null;
    for (const mode of modes) mode.status.textContent = '';
    controls();
  });
  for (const id of ['voiceTrace', 'voiceSegmented']) {
    const box = $(id);
    if (!box) continue;
    try { box.checked = localStorage.getItem(id) === 'true'; } catch (_) {}
    box.addEventListener('change', () => {
      try { localStorage.setItem(id, String(box.checked)); } catch (_) {}
      if (id === 'voiceTrace' && !box.checked) $('voiceReport').textContent = '';
    });
  }
  window.addEventListener('pagehide', cancel);
  document.addEventListener('visibilitychange', () => { if (document.hidden) cancel(); });
  // Session refresh removes .checking after its event; observe that exact transition.
  new MutationObserver(controls).observe(app, { attributes: true, attributeFilter: ['class'] });
  controls();
})();
