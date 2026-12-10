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

  // Interim events are previews. Only a final result may edit the draft.
  function browserPlugin(Recognition) {
    if (!Recognition) return null;
    let recognizer;
    const listeners = new Map();
    const notify = (name, event) => listeners.get(name)?.(event);
    return {
      available: async () => ({available:true, partialWithFinal:true, readyEvents:true}),
      checkPermissions: async () => ({speechRecognition:'granted'}),
      addListener: async (name, callback) => {
        listeners.set(name,callback);
        return {remove(){ listeners.delete(name); }};
      },
      start: () => new Promise((resolve,reject) => {
        const r=new Recognition(); recognizer=r;
        r.lang='ko-KR'; r.interimResults=true; r.continuous=false;
        let final='', pending=false;
        r.onstart=()=>notify('listeningState',{status:'ready'});
        r.onspeechstart=()=>notify('listeningState',{status:'started'});
        r.onspeechend=()=>notify('listeningState',{status:'stopped'});
        r.onresult=e=>{
          const words=[], partial=[];
          for (const item of Array.from(e.results)) {
            (item.isFinal ? words : partial).push(item[0].transcript);
          }
          final=words.join(' ').trim(); pending=partial.length>0;
          if (pending) notify('partialResults',{matches:[partial.join(' ')]});
        };
        r.onend=()=>{ if(recognizer===r) recognizer=null; resolve({matches:pending ? [] : [final]}); };
        r.onerror=e=>reject(new Error(e.error==='not-allowed'?'Missing permission':e.error==='no-speech'?'No speech input':e.error));
        r.start();
      }),
      finish:async()=>recognizer?.stop(),
      stop:async()=>recognizer?.abort()
    };
  }

  function speechPlugin() {
    const cap = window.Capacitor;
    if (cap?.getPlatform?.() === 'android') return cap.Plugins?.SpeechRecognition;
    return browserPlugin(window.SpeechRecognition || window.webkitSpeechRecognition);
  }

  // The Android plugin is shared across both buttons. A new listen must wait for
  // pending listener registration and native microphone release from the last tap.
  const bridgeQueues = new WeakMap();
  function useBridge(plugin, operation) {
    const next = (bridgeQueues.get(plugin) || Promise.resolve()).then(operation);
    bridgeQueues.set(plugin, next.catch(() => {}));
    return next;
  }

  // This controller only edits a draft. It has no transport or approval capability.
  function createVoiceInput({ plugin, current, readDraft, writeDraft, state, message, maxLength,
    mode = 'dictation', onFinalized = () => {}, interim = () => {}, onFailure, schedule = setTimeout, unschedule = clearTimeout }) {
    let generation = 0, running = false, handles = [], timer = null, silenceTimer = null;
    let waitingForReady = false, recognizing = false;
    // First tap after launch: the recognition service may be cold. 「듣는 중」 is shown only after Android says the
    // microphone is ready (speech before that is lost), and an error before ready retries once on the standard service.
    let micReady = false, sessionReady = false, onDevice = true, askingPermission = false;
    let release;
    let finishing = false, settled, pendingSpeech = false, hasFinal = false, quiet, deadline;
    function finish() {
      if (!running || finishing) return Promise.resolve(false);
      finishing = true;
      const result = new Promise(resolve => { settled = resolve; });
      if (!recognizing && hasFinal && !pendingSpeech) {
        completeFinal();
        return result;
      }
      // On earlier APKs finish is unavailable. Keep the current recognition callback alive.
      if (plugin?.finish) Promise.resolve(plugin.finish()).catch(() => {});
      unschedule(quiet); // The current recognition must acknowledge finish, even if an earlier segment is final.
      deadline = schedule(() => { message('마지막 말을 확인하지 못했습니다. 입력 내용을 확인해 주세요.'); cancel(); }, 5000);
      return result;
    }
    function completeFinal() {
      if (running && hasFinal && !pendingSpeech) onFinalized(readDraft().value);
      if (settled) { settled(hasFinal && !pendingSpeech); settled=null; }
      cancel();
      message('받아쓴 내용을 확인해 주세요.');
    }
    function armQuiet() {
      unschedule(quiet);
      if (mode === 'talk' && !finishing)
        quiet = schedule(() => { if (pendingSpeech) void finish(); else completeFinal(); },2500);
    }
    function cleanup() {
      unschedule(quiet); unschedule(deadline);
      if (settled) { settled(false); settled=null; }
      unschedule(timer); unschedule(silenceTimer);
    }
    function cancel() {
      if (!running) return;
      generation++;
      running = false;
      cleanup();
      const registered = handles;
      handles = [];
      release = plugin && useBridge(plugin, async () => {
        try {
          await Promise.allSettled(registered.map(handle => Promise.resolve().then(() => handle.remove())));
        } finally {
          await plugin.stop();
        }
      }).catch(() => {}); // The next start also checks stop before acquiring the mic.
      state('idle');
      return release;
    }
    async function start() {
      if (running) { cancel(); message('음성 입력을 취소했습니다. 기존 입력은 유지됩니다.'); return; }
      if (!current()) return;
      const turn = ++generation, draft = readDraft();
      const valid = () => running && turn === generation && current();
      function timeout() {
        if (!valid()) return;
        message('음성 입력 시간이 끝났습니다. 받아쓴 내용을 확인해 주세요.'); cancel();
      }
      function waitForSpeech() {
        unschedule(silenceTimer);
        if (mode === 'talk') silenceTimer = schedule(timeout, 30000);
      }
      finishing=false; hasFinal=false; pendingSpeech=false; waitingForReady=false; recognizing=false;
      micReady=false; sessionReady=false; onDevice=true;
      running = true; state('requesting');
      if (mode === 'talk') timer = schedule(timeout, 120000);
      try {
        if (!plugin) { message(reinstall); return; }
        await useBridge(plugin, async () => {
          // A reloaded WebView no longer has handles from the previous document.
          await plugin.stop();
          await plugin.removeAllListeners?.();
        });
        if (!valid()) return;
        const availability = await plugin.available();
        if (!valid()) return;
        if (availability.available === false) { message(unavailable); return; }
        const permission = await plugin.checkPermissions();
        if (!valid()) return;
        let granted = permission;
        if (permission.speechRecognition !== 'granted') {
          askingPermission = true; // The system dialog hides the page; that is not leaving the app.
          try { granted = await plugin.requestPermissions(); } finally { askingPermission = false; }
        }
        if (!valid()) return;
        if (granted.speechRecognition !== 'granted') { message(permissionDenied); return; }
        const registered = handles;
        await useBridge(plugin, async () => {
          if (!valid()) return;
          if (availability.partialWithFinal) {
            registered.push(await plugin.addListener('partialResults', event => {
              if (!valid() || !event.matches?.[0]) return;
              waitingForReady = false;
              unschedule(silenceTimer);
              silenceTimer = null;
              pendingSpeech = true;
              armQuiet();
              interim(event.matches[0]);
            }));
          }
          if (!valid()) return;
          registered.push(await plugin.addListener('listeningState', event => {
            if (!valid()) return;
            if (event.status === 'ready') { micReady = true; sessionReady = true; }
            if (event.status === 'started') {
              pendingSpeech=true; waitingForReady=false; unschedule(quiet);
              unschedule(silenceTimer);
              silenceTimer = null;
            } else if (event.status === 'stopped') {
              // End-of-speech is a segment boundary, not a final transcript.
              if (pendingSpeech) armQuiet();
              waitForSpeech();
            } else if (event.status === 'ready' && waitingForReady && !pendingSpeech) {
              // The provider's startup interval was not listening time.
              waitingForReady = false;
              armQuiet();
            }
            state(event.status === 'stopped' ? 'converting' : 'listening');
          }));
        });
        if (!valid()) return;
        let expected = draft.value, transcript = '', failures = 0;
        waitForSpeech();
        while (valid()) {
          state(availability.readyEvents && !micReady ? 'requesting' : 'listening');
          let phrase, recognitionError;
          try {
            recognizing=true; sessionReady=false;
            const result = await plugin.start({ language: 'ko-KR', maxResults: 1, partialResults: Boolean(availability.partialWithFinal), popup: false, ...(availability.partialWithFinal ? {waitForFinal:true} : {}), ...(onDevice ? {} : {preferOnDevice:false}) });
            phrase = result.matches?.[0]?.trim();
          } catch (error) {
            if (['Missing permission', 'Insufficient permissions', 'CANCELLED'].includes(error?.message)) throw error;
            recognitionError = error;
          } finally { if (turn === generation) recognizing=false; }
          if (!valid()) return;
          if (readDraft().value !== expected) {
            message('입력 내용이 바뀌어 음성 결과를 넣지 않았습니다. 다시 눌러 주세요.');
            return;
          }
          if (!phrase && recognitionError && onDevice && !sessionReady && !finishing &&
              String(recognitionError.code || '').startsWith('SPEECH_BEFORE_READY_')) {
            // The microphone never opened (cold service). Retry once on the standard recognizer; not a failure.
            onDevice = false;
            continue;
          }
          if (!phrase) {
            const noSpeech = !recognitionError || ['No match', 'No speech input'].includes(recognitionError.message);
            if (!noSpeech) {
              unschedule(quiet);
              if (mode === 'talk' || onFailure || finishing || ++failures >= 2) {
                onFailure?.(); message(fallback); return;
              }
              continue;
            }
            if (finishing) {
              if (!pendingSpeech && hasFinal) completeFinal();
              else message('마지막 말을 확인하지 못했습니다. 입력 내용을 확인해 주세요.');
              return;
            }
            if (!pendingSpeech && (mode === 'dictation' || hasFinal) &&
                (recognitionError?.message === 'No speech input' || (availability.readyEvents && noSpeech))) {
              // Providers can time out an idle microphone. Avoid a tight retry loop.
              await new Promise(resolve => schedule(resolve, 300));
              continue;
            }
            if (++failures < 2) {
              if (silenceTimer === null) waitForSpeech();
              continue;
            }
            message('음성을 두 번 연속 듣지 못했습니다. 받아쓴 내용은 그대로입니다. 다시 눌러 주세요.');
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
          hasFinal=true; pendingSpeech=false;
          if (finishing) { completeFinal(); return; }
          // On current bridges wait for the next session to actually hear speech.
          // Older APKs do not signal readiness; use the application timer after final.
          unschedule(quiet);
          waitingForReady = Boolean(availability.readyEvents);
          if (!waitingForReady) armQuiet();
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
        if (turn === generation) cancel();
        await release;
      }
    }
    return { start, finish, cancel, isRunning: () => running, awaitingPermission: () => askingPermission };
  }

  // Android 0.5.0+: the CodiDictation plugin keeps one microphone session open across utterances and sends each final
  // sentence as a `text` event. This controller only places those sentences into the draft. It never sends.
  function createNativeDictation({ plugin, current, readDraft, writeDraft, state, message, maxLength,
    schedule = setTimeout, unschedule = clearTimeout }) {
    let generation = 0, running = false, handles = [], askingPermission = false;
    let finishing = false, settled = null, deadline = null, hasFinal = false, release;
    function settle(value) { if (settled) { settled(value); settled = null; } }
    function close(stopNative) {
      if (!running) return;
      generation++;
      running = false;
      unschedule(deadline);
      settle(false);
      const registered = handles;
      handles = [];
      release = useBridge(plugin, async () => {
        try {
          await Promise.allSettled(registered.map(handle => Promise.resolve().then(() => handle.remove())));
        } finally {
          if (stopNative) await plugin.stop();
        }
      }).catch(() => {});
      state('idle');
      return release;
    }
    const cancel = () => close(true);
    function finish() {
      if (!running || finishing) return Promise.resolve(false);
      finishing = true;
      const result = new Promise(resolve => { settled = resolve; });
      Promise.resolve(plugin.finish()).catch(() => {});
      deadline = schedule(() => { message('마지막 말을 확인하지 못했습니다. 입력 내용을 확인해 주세요.'); cancel(); }, 5000);
      return result;
    }
    async function start() {
      if (running) { cancel(); message('음성 입력을 취소했습니다. 기존 입력은 유지됩니다.'); return; }
      if (!current()) return;
      const turn = ++generation, draft = readDraft();
      const valid = () => running && turn === generation && current();
      const abandon = () => { if (turn === generation) cancel(); };
      running = true; finishing = false; hasFinal = false; state('requesting');
      try {
        await useBridge(plugin, async () => {
          // A reloaded WebView no longer has handles from the previous document.
          await plugin.stop();
          await plugin.removeAllListeners?.();
        });
        if (!valid()) return abandon();
        const availability = await plugin.available();
        if (!valid()) return abandon();
        if (availability.available === false) { message(unavailable); cancel(); return; }
        let permission = await plugin.checkPermissions();
        if (!valid()) return abandon();
        if (permission.microphone !== 'granted') {
          askingPermission = true; // The system dialog hides the page; that is not leaving the app.
          try { permission = await plugin.requestPermissions({ permissions: ['microphone'] }); } finally { askingPermission = false; }
        }
        if (!valid()) return abandon();
        if (permission.microphone !== 'granted') { message(permissionDenied); cancel(); return; }
        let expected = draft.value, transcript = '';
        const registered = handles;
        await useBridge(plugin, async () => {
          if (!valid()) return abandon();
          registered.push(await plugin.addListener('text', event => {
            if (!valid()) return;
            const phrase = typeof event?.text === 'string' ? event.text.trim() : '';
            if (!phrase) return;
            if (readDraft().value !== expected) {
              message('입력 내용이 바뀌어 음성 결과를 넣지 않았습니다. 다시 눌러 주세요.'); cancel(); return;
            }
            const next = transcript ? transcript + ' ' + phrase : phrase;
            const value = insertTranscript(draft, [next], maxLength);
            if (value === null) {
              message(maxLength.toLocaleString('ko-KR') + '자까지 입력할 수 있습니다. 지금까지 받아쓴 내용을 확인해 주세요.'); cancel(); return;
            }
            transcript = next; expected = value; hasFinal = true;
            writeDraft(value);
            if (value.length === maxLength) {
              message(maxLength.toLocaleString('ko-KR') + '자까지 받아썼습니다. 내용을 확인해 주세요.'); cancel();
            }
          }));
          if (!valid()) return abandon();
          registered.push(await plugin.addListener('state', event => {
            if (!valid()) return;
            if (event?.state === 'preparing') { state('requesting'); return; }
            if (event?.state === 'listening') { state('listening'); return; }
            if (event?.state !== 'stopped') return;
            const reason = String(event.reason || '');
            if (reason === 'user') message(hasFinal ? '받아쓴 내용을 확인해 주세요.' : '음성 입력을 멈췄습니다. 기존 입력은 유지됩니다.');
            else if (reason === 'silence') message('말이 없어 받아쓰기를 멈췄습니다. 받아쓴 내용을 확인해 주세요.');
            else if (reason === 'error:9') message(permissionDenied);
            else if (reason.startsWith('error:')) message(fallback);
            settle(hasFinal);
            close(false); // Android already released the microphone.
          }));
        });
        if (!valid()) return abandon();
        await plugin.start({ language: 'ko-KR' });
      } catch (error) {
        if (valid()) {
          const denied = error?.message === 'Missing permission';
          message(denied ? permissionDenied : fallback);
          cancel();
        }
      }
    }
    return { start, finish, cancel, isRunning: () => running, awaitingPermission: () => askingPermission };
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { createVoiceInput, createNativeDictation, insertTranscript, browserPlugin, fallback };
  if (typeof window !== 'undefined') window.codiSpeech = {createVoiceInput,browserPlugin,speechPlugin};
  if (typeof document === 'undefined') return;
  const $ = id => document.getElementById(id), app = $('codiChat');
  let principal = null, recording = null;
  const modes = [{ input: $('codiWorkCommand'), mic: $('codiWorkMic'), status: $('codiWorkVoiceStatus'),
    form: $('codiWorkForm'), footer: $('codiWorkComposer') }];
  function available(mode) { return Boolean(principal) && !app.classList.contains('checking') && !mode.footer.hidden; }
  function controls() {
    for (const mode of modes) {
      mode.mic.disabled = !available(mode) || app.classList.contains('talk-active') || Boolean(recording && recording.mode !== mode);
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
      if (!available(mode) || app.classList.contains('talk-active')) return;
      if (recording) {
        void recording.controller.finish();
        return;
      }
      const owner = principal;
      // Android 0.5.0+ keeps listening natively; older APKs and browsers use the segment loop below.
      const dictation = window.Capacitor?.isPluginAvailable?.('CodiDictation') ? window.Capacitor.Plugins?.CodiDictation : null;
      const plugin = dictation || speechPlugin();
      const controller = (dictation ? createNativeDictation : createVoiceInput)({ plugin, maxLength: mode.input.maxLength > 0 ? mode.input.maxLength : Infinity,
        current: () => owner === principal && available(mode),
        readDraft: () => ({ value: mode.input.value, start: mode.input.selectionStart, end: mode.input.selectionEnd }),
        writeDraft: value => {
          mode.input.value = value;
          mode.input.dataset.voiceDraft = 'true';
          mode.input.dispatchEvent(new Event('input', { bubbles: true }));
          mode.input.focus();
        },
        state: value => setState(mode, value),
        message: value => { mode.status.textContent = value; }
      });
      recording = { mode, controller }; void controller.start();
    });
    mode.input.addEventListener('beforeinput', () => {
      delete mode.input.dataset.voiceDraft;
      if (recording?.mode !== mode) return;
      cancel();
      mode.status.textContent = '직접 입력을 시작해 받아쓰기를 멈췄습니다.';
    });
    // A user pressing send always sends the visible draft, never a later STT result.
    mode.form.addEventListener('submit', async event => {
      if (recording?.mode !== mode) return;
      event.preventDefault(); event.stopImmediatePropagation();
      const owner = principal;
      if (!(await recording.controller.finish()) || owner !== principal || document.hidden) return;
      const finalText=mode.input.value;
      await new Promise(resolve => setTimeout(resolve,1500));
      if (principal===owner && !document.hidden && !recording && mode.input.value===finalText && finalText.trim()) mode.form.requestSubmit();
    }, true);
  }
  window.addEventListener('codi-session', event => {
    cancel(); principal = event.detail?.principal || null;
    for (const mode of modes) mode.status.textContent = '';
    controls();
  });
  window.addEventListener('pagehide', cancel);
  // The microphone permission dialog also hides the page; keep that tap alive so the first press works.
  document.addEventListener('visibilitychange', () => {
    if (document.hidden && !recording?.controller.awaitingPermission?.()) cancel();
  });
  // Session refresh removes .checking after its event; observe that exact transition.
  new MutationObserver(controls).observe(app, { attributes: true, attributeFilter: ['class'] });
  controls();
})();
