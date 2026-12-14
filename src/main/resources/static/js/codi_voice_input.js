(function () {
  'use strict';
  // 코디 음성 입력 — ChatGPT 앱과 같은 방식(원장 2026-12-14).
  // 마이크를 누르면 말소리를 통째로 녹음하고, 다시 누르거나 ↑ 를 누르면 그 녹음을 서버(OpenAI 받아쓰기)에 한 번 보내
  // 받아쓴 글 전체를 입력창에 한 번 넣는다. 휴대폰 음성 인식기의 중간 결과를 이어 붙이지 않고, 말 길이 상한도 두지 않는다.
  // 전화(음성 대화)도 같은 녹음·받아쓰기를 쓰고, 말이 끝난 것(조용해짐)만 화면에서 잰다(recordTurn).
  const unsupported = '이 화면에서는 마이크 녹음을 쓸 수 없습니다. 코디 앱을 최신 버전으로 업데이트해 주세요.';
  const permissionDenied = '마이크 권한을 허용해 주세요(설정 → 앱 → 코디 → 권한).';
  const failed = '받아쓰지 못했습니다. 다시 말씀해 주세요.';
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
    return failed;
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
    recording.start().then(stream => {
      if (done || !stream) return;
      context = new Context();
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
    return { result, cancel };
  }

  function browserMedia() {
    const media = typeof navigator !== 'undefined' ? navigator.mediaDevices : null;
    const Recorder = typeof window !== 'undefined' ? window.MediaRecorder : null;
    const Context = typeof window !== 'undefined' ? window.AudioContext || window.webkitAudioContext : null;
    if (!media?.getUserMedia || !Recorder) return null;
    return { getStream: () => media.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } }), Recorder, Context };
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { insertTranscript, createRecording, transcribe, voiceError, createTurnDetector, recordTurn, recorderType, TURN_QUIET_MS, unsupported, permissionDenied, failed, switchedOff };
  if (typeof window !== 'undefined') {
    window.codiSpeech = {
      transcribe: blob => transcribe(blob),
      voiceError,
      /** 전화 한 차례. 마이크·녹음을 못 쓰는 화면이면 null. */
      recordTurn: () => { const media = browserMedia(); return media?.Context ? recordTurn(media) : null; }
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
    window.dispatchEvent(new CustomEvent('codi-voice-pose', { detail: busy ? (value === 'converting' ? 'read' : 'input') : input.value ? 'read' : 'idle' }));
    controls();
  }
  function cancel() {
    if (!active) return;
    active.recording.cancel(); active = null;
    setState('idle');
  }
  async function start() {
    const media = browserMedia();
    if (!media) { status.textContent = unsupported; return; }
    status.textContent = '';
    const owner = principal, recording = createRecording(media);
    const draft = { value: input.value, start: input.selectionStart ?? input.value.length, end: input.selectionEnd ?? input.value.length };
    active = { recording, draft, owner, state: 'listening' };
    setState('listening');
    const mine = active;
    asking = true; // 처음 권한 창이 화면을 가려도 이 녹음을 취소하지 않는다.
    try {
      await recording.start();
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
      if (blob) text = await transcribe(blob);
      else status.textContent = failed;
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
