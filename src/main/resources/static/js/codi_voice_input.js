(function () {
  'use strict';
  // 코디 음성 입력 — ChatGPT 앱과 같은 방식(원장 2026-12-14).
  // 마이크를 누르면 말소리를 통째로 녹음하고, 다시 누르거나 ↑ 를 누르면 그 녹음을 서버(OpenAI 받아쓰기)에 한 번 보내
  // 받아쓴 글 전체를 입력창에 한 번 넣는다. 휴대폰 음성 인식기의 중간 결과를 이어 붙이지 않고, 말 길이 상한도 두지 않는다.
  // 전화(음성 대화)도 같은 녹음·받아쓰기를 쓰고, 말이 끝난 것(조용해짐)만 화면에서 잰다(recordTurn).
  const unsupported = '이 화면에서는 마이크 녹음을 쓸 수 없습니다. 코디 앱을 최신 버전으로 업데이트해 주세요.';
  const permissionDenied = '마이크 권한을 허용해 주세요(설정 → 앱 → 코디 → 권한).';
  const failed = '받아쓰지 못했습니다. 다시 말씀해 주세요.';
  const noSound = '녹음된 소리가 없습니다. 마이크를 누르고 말한 뒤 다시 눌러 주세요.';
  const switchedOff = '받아쓰기가 꺼져 있습니다. 입력창에 직접 써 주세요.';

  /** 받아쓴 글을 선택 영역(커서) 자리에 넣은 입력창 값. 글이 없으면 null. */
  function insertTranscript(draft, text) {
    const said = String(text || '').trim();
    if (!said) return null;
    const before = draft.value.slice(0, draft.start), after = draft.value.slice(draft.end);
    return before + (before && !/\s$/.test(before) ? ' ' : '') + said + (after && !/^\s/.test(after) ? ' ' : '') + after;
  }

  const TYPES = ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4', 'audio/ogg;codecs=opus'];
  function recorderType(Recorder) {
    return TYPES.find(type => Recorder?.isTypeSupported?.(type)) || '';
  }

  /** 녹음 한 번. start()가 마이크를 열고, stop()이 녹음 전체(Blob, 없으면 null)를 돌려주고, cancel()은 버린다. */
  function createRecording({ getStream, Recorder }) {
    let recorder = null, stream = null, chunks = [], cancelled = false;
    function release() {
      stream?.getTracks().forEach(track => track.stop());
      stream = null; recorder = null;
    }
    return {
      async start() {
        const opened = await getStream();
        if (cancelled) { opened.getTracks().forEach(track => track.stop()); return null; }
        stream = opened;
        const type = recorderType(Recorder);
        recorder = new Recorder(stream, type ? { mimeType: type } : undefined);
        chunks = [];
        recorder.ondataavailable = event => { if (event.data && event.data.size) chunks.push(event.data); };
        recorder.start(1000);
        return stream;
      },
      stop() {
        const current = recorder;
        if (!current) return Promise.resolve(null);
        return new Promise(resolve => {
          current.onstop = () => {
            const blob = chunks.length ? new Blob(chunks, { type: current.mimeType || chunks[0].type || 'audio/webm' }) : null;
            chunks = []; release(); resolve(blob);
          };
          current.stop();
        });
      },
      cancel() {
        cancelled = true;
        const current = recorder;
        if (current) { current.onstop = null; try { current.stop(); } catch (_) { /* 이미 멈춤 */ } }
        chunks = []; release();
      }
    };
  }

  /** 녹음 한 번을 서버에 보내 받아쓴 글을 받는다. */
  async function transcribe(blob, fetchImpl = fetch) {
    const response = await fetchImpl('/api/codi/dictation', { method: 'POST', credentials: 'same-origin', cache: 'no-store',
      headers: { 'Content-Type': blob.type || 'audio/webm' }, body: blob });
    if (!response.ok) throw Object.assign(new Error('dictation ' + response.status), { status: response.status });
    return String((await response.json()).text || '').trim();
  }

  /** 오류를 사용자에게 보일 한 줄로. */
  function voiceError(error) {
    if (error?.name === 'NotAllowedError' || error?.name === 'SecurityError') return permissionDenied;
    if (error?.name === 'NotFoundError' || error?.name === 'NotSupportedError' || error?.name === 'TypeError') return unsupported;
    if (error?.status === 503) return switchedOff;
    // 서버가 거절한 번호를 붙여 둔다(화면 사진 한 장으로 원인을 찾게).
    return error?.status ? failed + ' (' + error.status + ')' : failed;
  }

  // 전화 차례의 끝: 말소리가 난 뒤 TURN_QUIET_MS 동안 조용하면 끝이다. 말 길이에는 상한이 없다.
  // 「말소리」는 주변 소음(조용한 동안의 평균)보다 확실히 큰 소리다.
  const TURN_QUIET_MS = 1500, FRAME_MS = 100;
  function createTurnDetector({ quietMs = TURN_QUIET_MS } = {}) {
    let floor = 0.01, spoke = false, quietFor = 0;
    return {
      /** level = 한 토막(FRAME_MS)의 소리 크기(RMS, 0~1). 차례가 끝났으면 true. */
      frame(level, ms = FRAME_MS) {
        if (level > Math.max(0.02, floor * 3)) { spoke = true; quietFor = 0; return false; }
        floor = floor * 0.9 + level * 0.1;
        if (!spoke) return false;
        quietFor += ms;
        return quietFor >= quietMs;
      },
      spoke: () => spoke
    };
  }

  /**
   * 전화 한 차례 녹음: 말이 시작되고 조용해질 때까지 녹음해 그 녹음을 돌려준다. { result: Promise<Blob|null>, cancel }.
   */
  function recordTurn({ getStream, Recorder, Context, every = setInterval, unevery = clearInterval, quietMs } = {}) {
    const recording = createRecording({ getStream, Recorder });
    let timer = null, context = null, done = false, settle, fail;
    const result = new Promise((resolve, reject) => { settle = resolve; fail = reject; });
    function close() {
      if (timer !== null) unevery(timer);
      timer = null;
      try { context?.close?.(); } catch (_) { /* 이미 닫힘 */ }
      context = null;
    }
    function cancel() {
      if (done) return;
      done = true; close(); recording.cancel(); settle(null);
    }
    /** 지금 차례를 끝낸다(↑ 한 번). 주변이 시끄러워 조용함을 못 알아채도 사람이 끝낼 수 있다. 녹음 전에 누르면 녹음 없이 끝. */
    function finish() {
      if (done) return;
      done = true; close();
      recording.stop().then(settle, fail);
    }
    recording.start().then(stream => {
      if (done || !stream) return;
      context = new Context();
      // 휴대폰 WebView는 소리 분석기를 멈춘 채(suspended) 만들 수 있다. 멈춰 있으면 말소리 크기가 늘 0이라 차례가 끝나지 않는다.
      if (context.state === 'suspended') void context.resume?.()?.catch?.(() => {});
      const analyser = context.createAnalyser();
      analyser.fftSize = 2048;
      context.createMediaStreamSource(stream).connect(analyser);
      const samples = new Float32Array(analyser.fftSize), turn = createTurnDetector({ quietMs });
      timer = every(() => {
        analyser.getFloatTimeDomainData(samples);
        let sum = 0;
        for (const sample of samples) sum += sample * sample;
        if (!turn.frame(Math.sqrt(sum / samples.length)) || done) return;
        done = true; close();
        recording.stop().then(settle, fail);
      }, FRAME_MS);
    }, error => { if (done) return; done = true; close(); recording.cancel(); fail(error); });
    return { result, cancel, finish };
  }

  // 0.4.25 이하 코디 앱은 WebView 녹음 권한(MODIFY_AUDIO_SETTINGS)이 없어 getUserMedia가 거절된다. 그 앱에서는 같은 일을
  // 네이티브 받아쓰기 녹음(DictationRecorder: 탭 하나의 소리 전체를 WAV로)이 한다. 녹음기가 소리를 받으려면 인식기를 켜야
  // 하지만, 인식기의 글은 쓰지 않고 녹음 전체를 같은 받아쓰기에 한 번 보낸다.
  const NATIVE_START = { language: 'ko-KR', maxResults: 1, partialResults: true, waitForFinal: true, popup: false, record: true };
  function nativeBlob(recording) {
    const bytes = Uint8Array.from(atob(recording.audio), c => c.charCodeAt(0));
    return new Blob([bytes], { type: recording.mime || 'audio/wav' });
  }
  async function nativeReady(plugin) {
    const availability = await plugin.available();
    if (!availability?.recording) throw Object.assign(new Error('no native recording'), { name: 'NotSupportedError' });
    let permission = await plugin.checkPermissions();
    if (permission.speechRecognition !== 'granted') permission = await plugin.requestPermissions();
    if (permission.speechRecognition !== 'granted') throw Object.assign(new Error('denied'), { name: 'NotAllowedError' });
    await plugin.stop().catch(() => {});
    await plugin.takeRecording().catch(() => {}); // 지난 녹음은 버린다.
  }
  /** 인식기를 멈추고 녹음 전체(WAV Blob, 없으면 null)를 꺼낸다. 녹음기는 인식기 한 번이 끝나도 탭이 끝날 때까지 계속 녹음한다. */
  async function nativeTake(plugin) {
    await plugin.stop().catch(() => {});
    const recording = await plugin.takeRecording().catch(() => null);
    return recording?.audio ? nativeBlob(recording) : null;
  }
  /** 마이크 받아쓰기용 네이티브 녹음. createRecording과 같은 모양. */
  function createNativeRecording(plugin) {
    let over = false;
    return {
      async start() {
        await nativeReady(plugin);
        if (over) return null;
        // 쉼에도 끊기지 않는 연속 세션. 끝나는 것은 인식기뿐이고 녹음은 이어진다.
        plugin.start({ ...NATIVE_START, segmented: true, quiet: true }).catch(() => {});
        return true;
      },
      async stop() { if (over) return null; over = true; return nativeTake(plugin); },
      cancel() { if (over) return; over = true; void nativeTake(plugin); }
    };
  }
  /**
   * 전화 한 차례용 네이티브 녹음. 인식기가 말이 끝났다고 답하면(쉼 2.5초) 그때까지의 녹음 전체를 돌려준다. 말이 없던 회차는
   * 녹음을 비우고 다시 듣는다. 녹음이 없으면(인식기가 마이크를 가져간 휴대폰) 인식기의 그 한 번의 최종 글을 { text }로 준다.
   */
  function nativeTurn(plugin, { pause = ms => new Promise(resolve => setTimeout(resolve, ms)), now = Date.now, onPartial } = {}) {
    let done = false, settle, fail, live = null;
    const result = new Promise((resolve, reject) => { settle = resolve; fail = reject; });
    // 말하는 동안 인식기가 알아들은 글을 바로 보여 준다(Claude 앱처럼). 최종 글은 녹음 전체를 서버가 받아쓴 것으로 바뀐다.
    if (onPartial && plugin.addListener) {
      Promise.resolve(plugin.addListener('partialResults', event => {
        const heard = String(event?.matches?.[0] || '').trim();
        if (!done && heard) onPartial(heard);
      })).then(handle => { if (done) handle?.remove?.(); else live = handle; }, () => {});
    }
    void result.then(() => live?.remove?.(), () => live?.remove?.());
    (async () => {
      await nativeReady(plugin);
      let quick = 0;
      while (!done) {
        const began = now();
        let said = '';
        try {
          said = String((await plugin.start(NATIVE_START)).matches?.[0] || '').trim();
        } catch (error) {
          if (done || error?.message === 'CANCELLED') return;
          if (['Missing permission', 'Insufficient permissions'].includes(error?.message)) throw Object.assign(error, { name: 'NotAllowedError' });
          if (now() - began < 1000 && ++quick > 5) throw error; // 곧바로 끝나기만 반복하면 멈춘다.
        }
        if (done) return;
        if (now() - began >= 1000) quick = 0;
        if (!said) { await plugin.takeRecording().catch(() => {}); await pause(300); continue; }
        done = true;
        const blob = await nativeTake(plugin);
        settle(blob || { text: said });
        return;
      }
    })().catch(error => { if (done) return; done = true; void nativeTake(plugin); fail(error); });
    return {
      result,
      cancel() { if (done) return; done = true; void nativeTake(plugin); settle(null); },
      /** ↑ 한 번: 인식기가 말 끝을 못 알아채도 그때까지의 녹음 전체로 차례를 끝낸다. */
      finish() { if (done) return; done = true; nativeTake(plugin).then(settle, fail); }
    };
  }
  function nativePlugin() {
    const cap = typeof window !== 'undefined' ? window.Capacitor : null;
    const plugin = cap?.getPlatform?.() === 'android' ? cap.Plugins?.SpeechRecognition : null;
    return typeof plugin?.takeRecording === 'function' ? plugin : null;
  }
  // 이 화면에서 브라우저 녹음이 한 번 거절되면(0.4.25 이하 앱) 그 뒤로는 바로 네이티브 녹음을 쓴다.
  let webMicBlocked = false;

  function browserMedia() {
    const media = typeof navigator !== 'undefined' ? navigator.mediaDevices : null;
    const Recorder = typeof window !== 'undefined' ? window.MediaRecorder : null;
    const Context = typeof window !== 'undefined' ? window.AudioContext || window.webkitAudioContext : null;
    if (!media?.getUserMedia || !Recorder) return null;
    return { getStream: () => media.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } }), Recorder, Context };
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { insertTranscript, createRecording, createNativeRecording, nativeTurn, transcribe, voiceError, createTurnDetector, recordTurn, recorderType, TURN_QUIET_MS, unsupported, permissionDenied, failed, noSound, switchedOff };
  if (typeof window !== 'undefined') {
    window.codiSpeech = {
      /** 녹음 한 번을 받아쓴다. 네이티브 녹음이 없어 인식기의 최종 글만 있으면({text}) 그 글. */
      transcribe: got => (typeof got?.text === 'string' ? Promise.resolve(got.text) : transcribe(got)),
      voiceError,
      /**
       * 전화 한 차례. 코디 앱(안드로이드)은 휴대폰 음성 인식기로 말 끝을 알아채고 말하는 동안 글을 보여 준다(onPartial).
       * 브라우저 소리 크기로는 휴대폰에서 말 끝을 못 잡아 듣는 중에 멈췄다(원장 2026-12-15). 앱이 아니면 브라우저 녹음.
       */
      recordTurn: ({ onPartial } = {}) => {
        const plugin = nativePlugin();
        if (plugin) return nativeTurn(plugin, { onPartial });
        const media = webMicBlocked ? null : browserMedia();
        return media?.Context ? recordTurn(media) : null;
      }
    };
  }
  if (typeof document === 'undefined') return;

  const $ = id => document.getElementById(id), app = $('codiChat');
  if (!app) return;
  const input = $('codiWorkCommand'), mic = $('codiWorkMic'), status = $('codiWorkVoiceStatus'),
    form = $('codiWorkForm'), footer = $('codiWorkComposer');
  if (!input || !mic || !form || !footer) return;
  let principal = null, active = null, asking = false;
  const placeholder = input.placeholder;
  const hints = { listening: '듣고 있어요. 다 말하면 마이크나 ↑ 를 누르세요', converting: '받아쓰는 중…' };

  function available() { return Boolean(principal) && !app.classList.contains('checking') && !footer.hidden; }
  function controls() {
    mic.disabled = !available() || app.classList.contains('talk-active') || active?.state === 'converting';
  }
  // 듣는 상태는 입력창 안(안내 문구·눌린 마이크)에만 보인다(Claude 앱처럼, 대화가 위아래로 밀리지 않게).
  function setState(value) {
    const busy = value !== 'idle';
    mic.setAttribute('aria-pressed', String(busy));
    mic.setAttribute('aria-label', '학원 업무 ' + (busy ? '음성 입력 멈추기' : '음성 입력'));
    input.placeholder = busy ? hints[value] : placeholder;
    app.classList.toggle('voice-active', busy);
    window.dispatchEvent(new Event('codi-voice-state')); // ↑ 단추가 받아쓰는 중에도 눌리게(codi_work_agent.js)
    window.dispatchEvent(new CustomEvent('codi-voice-pose', { detail: busy ? (value === 'converting' ? 'read' : 'input') : input.value ? 'read' : 'idle' }));
    controls();
  }
  function cancel() {
    if (!active) return;
    active.recording.cancel(); active = null;
    setState('idle');
  }
  async function start() {
    const media = webMicBlocked ? null : browserMedia(), plugin = nativePlugin();
    if (!media && !plugin) { status.textContent = unsupported; return; }
    status.textContent = '';
    const owner = principal;
    const draft = { value: input.value, start: input.selectionStart ?? input.value.length, end: input.selectionEnd ?? input.value.length };
    const mine = active = { recording: media ? createRecording(media) : createNativeRecording(plugin), draft, owner, state: 'listening' };
    setState('listening');
    asking = true; // 처음 권한 창이 화면을 가려도 이 녹음을 취소하지 않는다.
    try {
      try {
        await mine.recording.start();
      } catch (error) {
        // 0.4.25 이하 앱: 브라우저 녹음이 거절되면 네이티브 녹음으로 같은 탭을 이어 간다.
        if (!media || !plugin || active !== mine) throw error;
        webMicBlocked = true;
        mine.recording = createNativeRecording(plugin);
        await mine.recording.start();
      }
    } catch (error) {
      if (active === mine) { active = null; setState('idle'); status.textContent = voiceError(error); }
    } finally { asking = false; }
  }
  /** 녹음을 끝내고 받아쓴 글 전체를 입력창에 한 번 넣는다. 넣었으면 true. */
  async function finish() {
    const mine = active;
    if (!mine || mine.state !== 'listening') return false;
    mine.state = 'converting';
    setState('converting');
    let text = '';
    try {
      const blob = await mine.recording.stop();
      if (blob) text = await window.codiSpeech.transcribe(blob);
      else status.textContent = noSound;
    } catch (error) {
      status.textContent = voiceError(error);
    }
    if (active !== mine) return false;
    active = null;
    // 받아쓰는 동안 입력창이 바뀌지 않았으면 처음 커서 자리에, 바뀌었으면 끝에 넣는다.
    const base = input.value === mine.draft.value ? mine.draft : { value: input.value, start: input.value.length, end: input.value.length };
    const value = principal === mine.owner ? insertTranscript(base, text) : null;
    if (value !== null) {
      input.value = value;
      input.dataset.voiceDraft = 'true';
      input.dispatchEvent(new Event('input', { bubbles: true }));
      input.scrollTop = input.scrollHeight;
    }
    setState('idle');
    return value !== null;
  }

  mic.addEventListener('click', () => {
    if (active) { void finish(); return; }
    if (!available() || app.classList.contains('talk-active')) return;
    void start();
  });
  input.addEventListener('beforeinput', () => {
    delete input.dataset.voiceDraft;
    if (!active) return;
    cancel();
    status.textContent = '직접 입력을 시작해 받아쓰기를 멈췄습니다.';
  });
  // 듣는 중 ↑ 한 번: 녹음을 끝내 받아쓰고, 입력창에 들어간 글을 그대로 보낸다.
  form.addEventListener('submit', async event => {
    if (!active) return;
    event.preventDefault(); event.stopImmediatePropagation();
    const owner = principal;
    if (!(await finish())) return;
    await new Promise(resolve => setTimeout(resolve, 0)); // submit 처리 안에서 다시 보내면 브라우저가 무시한다.
    if (principal === owner && !document.hidden && !active && input.value.trim()) form.requestSubmit();
  }, true);
  window.addEventListener('codi-session', event => {
    cancel(); principal = event.detail?.principal || null;
    status.textContent = '';
    controls();
  });
  window.addEventListener('pagehide', cancel);
  document.addEventListener('visibilitychange', () => { if (document.hidden && !asking) cancel(); });
  // 세션 확인이 끝나면 .checking 이 빠진다. 그 변화를 본다.
  new MutationObserver(controls).observe(app, { attributes: true, attributeFilter: ['class'] });
  controls();
})();
