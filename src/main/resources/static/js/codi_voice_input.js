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

  /**
   * 녹음을 받아쓰되, 인식기가 말하는 동안 알아들은 글(blob.heard)이 있으면 서버가 빈 글을 주거나 실패해도 그 글을 쓴다.
   * 「유튜브 열어」가 보였다가 사라지는 일이 없게(원장 실사용 2026-12-17).
   */
  async function transcribeKeeping(blob, fetchImpl = fetch) {
    const heard = words(blob?.heard);
    try {
      return (await transcribe(blob, fetchImpl)) || heard;
    } catch (error) {
      if (heard) return heard;
      throw error;
    }
  }

  /** 오류를 사용자에게 보일 한 줄로. */
  function voiceError(error) {
    if (error?.name === 'NotAllowedError' || error?.name === 'SecurityError') return permissionDenied;
    if (error?.name === 'NotFoundError' || error?.name === 'NotSupportedError' || error?.name === 'TypeError') return unsupported;
    if (error?.status === 503) return switchedOff;
    // 서버가 거절한 번호를 붙여 둔다(화면 사진 한 장으로 원인을 찾게).
    return error?.status ? failed + ' (' + error.status + ')' : failed;
  }

  // ---------- 말하는 동안 알아들은 글 모으기(원장 실사용 2026-12-18 「길어지면 앞 부분은 없어짐」) ----------
  // 휴대폰 인식기는 길게 말하면 쉼에서 회차(또는 구간)를 끝내고, 다음 중간 글을 처음부터 새로 보낸다. 그 새 글로 화면 글을
  // 바꿔 끼우면 앞부분이 사라졌다. 끝난 회차의 글은 「모은 글」에 붙여 두고, 화면에는 모은 글 + 지금 듣는 글을 보인다.
  // 모은 글은 보내거나 취소할 때만 비운다(오류·끊김으로는 비우지 않는다).
  const words = text => String(text || '').replace(/\s+/g, ' ').trim();
  const firstWord = text => text.split(' ')[0];
  /** head 뒤에 tail을 잇는다. tail이 이미 head를 담고 있거나(인식기가 전체를 다시 줌) head 끝과 같으면 겹치지 않게. */
  function joinSpeech(head, tail) {
    if (!head) return tail;
    if (!tail) return head;
    if (tail.startsWith(head) || (firstWord(tail) === firstWord(head) && tail.length >= head.length)) return tail;
    if (head.endsWith(tail)) return head;
    return head + ' ' + tail;
  }
  /** 새 중간 글이 이어진 글이 아니라 처음부터 다시 시작한 글인가(첫 낱말이 다르고 더 짧다). */
  function restarted(previous, next) {
    return Boolean(previous) && firstWord(next) !== firstWord(previous) && next.length < previous.length;
  }
  /**
   * 말 한 번 동안 알아들은 글. partial(중간 글) · final(회차·구간이 끝난 글, 비면 마지막 중간 글을 쓴다) · text(지금까지 전체) ·
   * clear(보냄·취소). 안드로이드 쪽 SpeechJoin.java와 같은 규칙이다.
   */
  function speechJoin() {
    let kept = '', run = '';
    return {
      partial(text) {
        const next = words(text);
        if (!next) return;
        if (!run && kept.endsWith(next)) return; // 끝난 구간을 중간 글로 한 번 더 보낸 것
        if (restarted(run, next)) kept = joinSpeech(kept, run);
        run = next;
      },
      /** 최종 글이 중간 글의 뒷부분만 담았으면(긴 말에서 앞을 빼고 준 인식기) 중간 글 뒤에 잇는다. */
      final(text) {
        let got = words(text);
        if (!got) got = run;
        else if (restarted(run, got)) got = joinSpeech(run, got);
        kept = joinSpeech(kept, got);
        run = '';
      },
      text: () => joinSpeech(kept, run),
      clear() { kept = ''; run = ''; }
    };
  }

  // 전화 차례의 끝: 말소리가 난 뒤 TURN_QUIET_MS 동안 조용하면 끝이다. 말 길이에는 상한이 없다.
  // 「말소리」는 주변 소음(조용한 동안의 평균)보다 확실히 큰 소리다.
  const TURN_QUIET_MS = 1500, FRAME_MS = 100;
  // 앱(휴대폰 인식기) 전화 차례: 알아들은 글이 이만큼 그대로면 말이 끝난 것.
  const TURN_PARTIAL_QUIET_MS = 1800, TURN_TICK_MS = 250;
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
  // recording=false: 녹음이 필요 없는 같이 듣기(인식기 글만 씀)는 녹음기가 없는 앱에서도 시작한다.
  async function nativeReady(plugin, { recording = true } = {}) {
    const availability = await plugin.available();
    if (recording && !availability?.recording) throw Object.assign(new Error('no native recording'), { name: 'NotSupportedError' });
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
  /** 녹음에 인식기가 알아들은 글을 붙여 둔다: 서버 받아쓰기가 비거나 실패해도 그 글로 넣는다(들은 말은 버리지 않는다). */
  function withHeard(blob, text) {
    if (text) blob.heard = text;
    return blob;
  }
  /**
   * 마이크 받아쓰기용 네이티브 녹음. createRecording과 같은 모양. 말하는 동안 인식기가 알아들은 글을 onPartial로 계속 쌓아
   * 보여 주고(Claude 앱처럼, 원장 2026-12-18), 다 말하면 녹음 전체를 서버가 받아쓴 글로 바꾼다. 녹음이 비면(인식기가 마이크를
   * 가져감) 모은 글 { text }를 준다. 인식기 세션이 쉼(5초)·상한으로 끝나도 누른 동안은 다시 듣고, 앞 글은 그대로 둔다.
   */
  function createNativeRecording(plugin, { onPartial, pause = ms => new Promise(resolve => setTimeout(resolve, ms)), now = Date.now } = {}) {
    let over = false;
    const heard = speechJoin(), handles = [];
    function listen(name, take) {
      if (!plugin.addListener) return;
      Promise.resolve(plugin.addListener(name, event => {
        if (over) return;
        take(event?.matches?.[0]);
        onPartial?.(heard.text());
      })).then(handle => { if (over) handle?.remove?.(); else handles.push(handle); }, () => {});
    }
    function release() { handles.splice(0).forEach(handle => handle?.remove?.()); }
    async function keepListening() {
      let quick = 0;
      while (!over) {
        const began = now();
        let final = '';
        try {
          // 쉼에도 끊기지 않는 연속 세션. 끝나는 것은 인식기뿐이고 녹음은 이어진다.
          final = (await plugin.start({ ...NATIVE_START, segmented: true, quiet: true }))?.matches?.[0] || '';
        } catch (error) {
          if (over || error?.message === 'CANCELLED') return;
          if (now() - began < 1000 && ++quick > 5) return; // 곧바로 끝나기만 반복하면 글 보여 주기만 멈춘다(녹음은 계속).
        }
        if (over) return;
        if (now() - began >= 1000) quick = 0;
        heard.final(final);
        onPartial?.(heard.text());
        await pause(300);
      }
    }
    async function take() {
      over = true; release();
      const blob = await nativeTake(plugin);
      const text = heard.text();
      return blob ? withHeard(blob, text) : (text ? { text } : null);
    }
    return {
      async start() {
        await nativeReady(plugin);
        if (over) return null;
        listen('partialResults', text => heard.partial(text));
        listen('segmentResults', text => heard.final(text));
        void keepListening();
        return true;
      },
      /** 지금까지 알아들은 글(화면에 보이는 글). */
      heard: () => heard.text(),
      async stop() { if (over) return null; return take(); },
      cancel() { if (over) return; over = true; release(); heard.clear(); void nativeTake(plugin); }
    };
  }
  /**
   * 전화 한 차례용 네이티브 녹음. 인식기가 말이 끝났다고 답하면(쉼 2.5초) 그때까지의 녹음 전체를 돌려준다. 말이 없던 회차는
   * 녹음을 비우고 다시 듣는다. 녹음이 없으면(인식기가 마이크를 가져간 휴대폰) 인식기의 그 한 번의 최종 글을 { text }로 준다.
   */
  function nativeTurn(plugin, { pause = ms => new Promise(resolve => setTimeout(resolve, ms)), now = Date.now, onPartial,
    every = setInterval, unevery = clearInterval, quietMs = TURN_PARTIAL_QUIET_MS } = {}) {
    let done = false, settle, fail, live = null, timer = null, heardText = '', changedAt = 0, said = '';
    const heard = speechJoin(); // 회차가 바뀌어도 앞에서 알아들은 말을 지우지 않는다(heardText = 지금까지 전체).
    const result = new Promise((resolve, reject) => { settle = resolve; fail = reject; });
    // 말하는 동안 인식기가 알아들은 글을 바로 보여 준다(Claude 앱처럼). 최종 글은 녹음 전체를 서버가 받아쓴 것으로 바뀐다.
    // 그 글이 quietMs 동안 그대로면 말이 끝난 것으로 보고 차례를 끝낸다: 폴드6 등은 인식기가 말 끝(최종 글)을 알려 주지 않아
    // 전화 모드에서 ↑ 를 눌러야 넘어갔다(원장 실사용 2026-12-16).
    if (plugin.addListener) {
      Promise.resolve(plugin.addListener('partialResults', event => {
        if (done || !words(event?.matches?.[0])) return;
        heard.partial(event.matches[0]);
        const all = heard.text();
        if (all !== heardText) { heardText = all; changedAt = now(); }
        onPartial?.(all);
      })).then(handle => { if (done) handle?.remove?.(); else live = handle; }, () => {});
      timer = every(() => {
        if (!done && heardText && now() - changedAt >= quietMs) end(heardText);
      }, TURN_TICK_MS);
    }
    function end(text) {
      if (done) return;
      done = true;
      nativeTake(plugin).then(blob => settle(blob ? withHeard(blob, heard.text() || text) : { text: heard.text() || text }), fail);
    }
    void result.then(() => { live?.remove?.(); if (timer !== null) unevery(timer); },
      () => { live?.remove?.(); if (timer !== null) unevery(timer); });
    (async () => {
      await nativeReady(plugin);
      let quick = 0;
      while (!done) {
        const began = now();
        said = '';
        try {
          said = String((await plugin.start(NATIVE_START)).matches?.[0] || '').trim();
        } catch (error) {
          if (done || error?.message === 'CANCELLED') return;
          if (['Missing permission', 'Insufficient permissions'].includes(error?.message)) throw Object.assign(error, { name: 'NotAllowedError' });
          if (now() - began < 1000 && ++quick > 5) throw error; // 곧바로 끝나기만 반복하면 멈춘다.
        }
        if (done) return;
        if (now() - began >= 1000) quick = 0;
        heard.final(said); // 빈 최종 글이면 마지막 중간 글을 모은 글에 붙인다.
        if (!said) {
          // 최종 글이 비었어도 이번 차례에 알아들은 말이 있으면 녹음을 버리지 않고 이어서 듣는다(녹음은 차례 내내 하나로 이어진다).
          // 예전에는 여기서 녹음을 비워, 긴 말의 앞 절반이 사라지고 뒤 절반만 보내졌다(원장 실사용 2026-12-16).
          if (!heardText) await plugin.takeRecording().catch(() => {});
          await pause(300); continue;
        }
        end(heard.text());
        return;
      }
    })().catch(error => { if (done) return; done = true; void nativeTake(plugin); fail(error); });
    return {
      result,
      cancel() { if (done) return; done = true; void nativeTake(plugin); settle(null); },
      /** ↑ 한 번: 인식기가 말 끝을 못 알아채도 그때까지의 녹음 전체로 차례를 끝낸다. */
      finish() {
        if (done) return;
        done = true;
        nativeTake(plugin).then(blob => settle(blob ? withHeard(blob, heard.text()) : (heard.text() ? { text: heard.text() } : null)), fail);
      }
    };
  }
  // ---------- 같이 듣기(원장 2026-12-15): 긴 대화를 줄 단위로 바로바로 기록 ----------
  // 전화 차례(nativeTurn)는 인식기가 말 끝(쉼 2.5초)을 알려야 끝나고, 빈 회차의 녹음은 버린다. 스피커처럼 멀리서 쉬지 않고
  // 들리는 말은 끝이 안 나거나 빈 회차만 되어 3분 동안 0줄, ↑ 를 눌러야 마지막 토막(「이」)만 남았다(폴드6 실측).
  // 같이 듣기는 녹음·서버 받아쓰기 없이 휴대폰 인식기의 글(중간 글·최종 글)로 줄을 만든다(기록 줄마다 모델 비용 없음).
  // 줄은 말이 MEETING_PAUSE_MS 동안 멈추면 끊고, 쉬지 않아도 MEETING_MAX_MS마다 끊는다(5초 고정은 문장을 자른다).
  // 「코디야」가 들리면 그 앞의 말을 한 줄로 먼저 내고, 질문은 쉼에서 끊는다(질문이 8초에 잘리지 않게 MEETING_ASK_MAX_MS 상한).
  const MEETING_PAUSE_MS = 1500, MEETING_MAX_MS = 8000, MEETING_ASK_MAX_MS = 30000, MEETING_IDLE_MS = 60000, MEETING_TICK_MS = 250;
  // 쉼에도 끊기지 않는 연속 세션(안드로이드 13+). 녹음(record)은 하지 않는다: 50분 녹음이 앱 메모리에 쌓이지 않게.
  const MEETING_START = { language: 'ko-KR', maxResults: 1, partialResults: true, waitForFinal: true, popup: false, segmented: true, quiet: true };
  const WAKE_WORD = /^\p{P}*(?:코디|고디|꼬디)(?:야|아|[,，!.])/u, WAKE_NAME = /^\p{P}*(?:코디|고디|꼬디)\p{P}*$/u, WAKE_CALL = /^(?:야|아)(?!\p{L})/u;

  /** 낱말 목록에서 「코디야」(코디 야·고디야·꼬디야 포함)가 시작하는 자리. 없으면 -1. */
  function wakeAt(words) {
    return words.findIndex((word, i) => WAKE_WORD.test(word) || (WAKE_NAME.test(word) && WAKE_CALL.test(words[i + 1] || '')));
  }

  /**
   * 같이 듣기 듣기 흐름. 인식기를 계속 켜 두고 줄이 끊길 때마다 next()로 한 줄씩 준다.
   * next(): 다음 줄(Promise<string>). 오래(idleMs) 조용하면 ''를 줘서 듣기 고리가 50분 멈춤을 잴 수 있게 한다.
   * flush(): ↑ 한 번 — 지금까지 들은 말을 바로 한 줄로. close(): 인식기를 멈추고 아직 내지 않은 줄(배열)을 돌려준다.
   * onPartial(글): 아직 줄로 내지 않은, 지금 듣고 있는 말(카드에 바로 보여 줌). 줄을 내면 남은 말(대개 '')로 다시 부른다.
   */
  function meetingStream(plugin, { every = setInterval, unevery = clearInterval, now = Date.now, onPartial = () => {},
    pause = ms => new Promise(resolve => setTimeout(resolve, ms)), pauseMs = MEETING_PAUSE_MS, maxMs = MEETING_MAX_MS,
    askMaxMs = MEETING_ASK_MAX_MS, idleMs = MEETING_IDLE_MS } = {}) {
    // carry: 끝난 회차에서 아직 줄로 안 낸 낱말 · run: 지금 회차의 중간 글(낱말) · used: run 중 이미 줄로 낸 낱말 수.
    // 인식기는 한 회차 안에서 중간 글을 처음부터 다시 보내므로, 이미 낸 앞부분은 낱말 수로 건너뛴다(앞 글을 고쳐 써도 겹치지 않게).
    let closed = false, failure = null, carry = [], run = [], used = 0, firstAt = null, changedAt = 0, asking = false, quietSince = now();
    const lines = [], waiters = [], handles = [];
    const words = text => String(text || '').trim().split(/\s+/).filter(Boolean);
    const pending = () => carry.concat(run.slice(used));
    const show = () => { if (!closed) onPartial(pending().join(' ')); };
    function deliver(line) {
      const waiter = waiters.shift();
      if (waiter) waiter.resolve(line); else lines.push(line);
    }
    /** 앞에서 count 낱말을 한 줄로 낸다. */
    function cut(count = pending().length) {
      const take = pending().slice(0, count);
      if (!take.length) return;
      if (count <= carry.length) carry = carry.slice(count);
      else { used += count - carry.length; carry = []; }
      asking = false;
      firstAt = pending().length ? now() : null;
      deliver(take.join(' '));
    }
    /** 들은 글이 바뀌었다: 쉼 시계를 다시 재고, 「코디야」가 중간에 들리면 그 앞을 먼저 끊는다. */
    function changed() {
      const at = now();
      changedAt = quietSince = at;
      if (firstAt === null) firstAt = at;
      const wake = wakeAt(pending());
      if (wake > 0) { cut(wake); firstAt = at; }
      if (wake >= 0) asking = true;
      show();
    }
    function partial(text) {
      const next = words(text);
      if (closed || next.join(' ') === run.join(' ')) return;
      run = next;
      if (run.length > used) changed();
    }
    /** 인식기 회차(또는 구간)가 끝났다. 최종 글이 비면 마지막 중간 글을 그대로 쓴다(들은 말은 버리지 않는다). */
    function endRun(final) {
      const got = words(final);
      const before = run.slice(used).join(' '), fresh = (got.length ? got : run).slice(used);
      run = []; used = 0;
      if (!fresh.length) return;
      carry = carry.concat(fresh);
      if (fresh.join(' ') !== before) changed();
    }
    const timer = every(() => {
      if (closed) return;
      const at = now(), all = pending();
      if (all.length) {
        if (at - changedAt >= pauseMs) { cut(); show(); }
        // 쉬지 않고 이어지는 말: 상한에서 끊되, 아직 바뀌는 중일 수 있는 마지막 낱말은 다음 줄로 남긴다.
        else if (at - firstAt >= (asking ? askMaxMs : maxMs)) { cut(all.length > 1 ? all.length - 1 : 1); show(); }
      } else if (waiters.length && at - quietSince >= idleMs) { quietSince = at; waiters.shift().resolve(''); }
    }, MEETING_TICK_MS);
    if (plugin.addListener) {
      for (const [name, take] of [['partialResults', partial], ['segmentResults', endRun]]) {
        Promise.resolve(plugin.addListener(name, event => { if (!closed) take(event?.matches?.[0]); }))
          .then(handle => { if (closed) handle?.remove?.(); else handles.push(handle); }, () => {});
      }
    }
    /** 아직 줄로 안 낸 말을 비우고 그 글을 돌려준다. */
    function drain() {
      const rest = pending().join(' ');
      carry = []; run = []; used = 0;
      return rest;
    }
    function shut() {
      closed = true; unevery(timer);
      handles.splice(0).forEach(handle => handle?.remove?.());
      void plugin.stop().catch(() => {});
      onPartial('');
    }
    /** 멈추고, 아직 받아 가지 않은 줄과 듣던 말을 줄 배열로 돌려준다(전화를 끊어도 들은 말은 기록에 남게). */
    function close() {
      const rest = lines.splice(0);
      if (closed) return rest;
      const tail = drain();
      if (tail) rest.push(tail);
      shut();
      waiters.splice(0).forEach(waiter => waiter.resolve(''));
      return rest;
    }
    (async () => {
      await nativeReady(plugin, { recording: false });
      let quick = 0;
      while (!closed) {
        const began = now();
        let final = '';
        try {
          final = (await plugin.start(MEETING_START))?.matches?.[0] || '';
        } catch (error) {
          if (closed) return;
          if (['Missing permission', 'Insufficient permissions'].includes(error?.message)) throw Object.assign(error, { name: 'NotAllowedError' });
          if (now() - began < 1000 && ++quick > 5) throw error; // 곧바로 끝나기만 반복하면 멈춘다.
        }
        if (closed) return;
        if (now() - began >= 1000) quick = 0;
        endRun(final);
        await pause(300);
      }
    })().catch(error => {
      if (closed) return;
      failure = error;
      const tail = drain();
      if (tail) lines.push(tail); // 듣던 말은 close()가 돌려준다.
      shut();
      waiters.splice(0).forEach(waiter => waiter.reject(error));
    });
    return {
      next() {
        if (lines.length) return Promise.resolve(lines.shift());
        if (failure) return Promise.reject(failure);
        if (closed) return Promise.resolve('');
        return new Promise((resolve, reject) => waiters.push({ resolve, reject }));
      },
      flush() { if (closed) return; cut(); show(); },
      close
    };
  }

  function nativePlugin() {
    const cap = typeof window !== 'undefined' ? window.Capacitor : null;
    const plugin = cap?.getPlatform?.() === 'android' ? cap.Plugins?.SpeechRecognition : null;
    return typeof plugin?.takeRecording === 'function' ? plugin : null;
  }

  function browserMedia() {
    const media = typeof navigator !== 'undefined' ? navigator.mediaDevices : null;
    const Recorder = typeof window !== 'undefined' ? window.MediaRecorder : null;
    const Context = typeof window !== 'undefined' ? window.AudioContext || window.webkitAudioContext : null;
    if (!media?.getUserMedia || !Recorder) return null;
    return { getStream: () => media.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } }), Recorder, Context };
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { speechJoin, transcribeKeeping, insertTranscript, createRecording, createNativeRecording, nativeTurn, meetingStream, wakeAt, MEETING_PAUSE_MS, MEETING_MAX_MS, transcribe, voiceError, createTurnDetector, recordTurn, recorderType, TURN_QUIET_MS, TURN_PARTIAL_QUIET_MS, unsupported, permissionDenied, failed, noSound, switchedOff };
  if (typeof window !== 'undefined') {
    window.codiSpeech = {
      /** 녹음 한 번을 받아쓴다. 네이티브 녹음이 없어 인식기의 최종 글만 있으면({text}) 그 글. */
      transcribe: got => (typeof got?.text === 'string' ? Promise.resolve(got.text) : transcribeKeeping(got)),
      voiceError,
      /**
       * 전화 한 차례. 코디 앱(안드로이드)은 휴대폰 음성 인식기로 말 끝을 알아채고 말하는 동안 글을 보여 준다(onPartial).
       * 브라우저 소리 크기로는 휴대폰에서 말 끝을 못 잡아 듣는 중에 멈췄다(원장 2026-12-15). 앱이 아니면 브라우저 녹음.
       */
      recordTurn: ({ onPartial } = {}) => {
        const plugin = nativePlugin();
        if (plugin) return nativeTurn(plugin, { onPartial });
        const media = browserMedia();
        return media?.Context ? recordTurn(media) : null;
      },
      /** 같이 듣기 듣기 흐름(코디 앱). 앱이 아니면 null — 그때는 전화 차례(recordTurn)로 한 줄씩 듣는다. */
      meetingStream: ({ onPartial } = {}) => {
        const plugin = nativePlugin();
        return plugin ? meetingStream(plugin, { onPartial }) : null;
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
  /** 말하는 동안 알아들은 글을 입력창에 계속 쌓아 보인다(Claude 앱처럼, 원장 2026-12-18). 앞부분은 지우지 않는다. */
  function showLive(mine, text) {
    if (active !== mine || mine.state !== 'listening' || principal !== mine.owner) return;
    const value = insertTranscript(mine.draft, text) ?? mine.draft.value;
    if (input.value !== mine.shown && input.value !== mine.draft.value) return; // 사람이 고친 글은 덮지 않는다
    mine.shown = input.value = value;
    input.dispatchEvent(new Event('input', { bubbles: true }));
    input.scrollTop = input.scrollHeight;
  }
  async function start() {
    const media = browserMedia(), plugin = nativePlugin();
    if (!media && !plugin) { status.textContent = unsupported; return; }
    status.textContent = '';
    const owner = principal;
    const draft = { value: input.value, start: input.selectionStart ?? input.value.length, end: input.selectionEnd ?? input.value.length };
    const mine = active = { recording: null, draft, owner, state: 'listening', shown: input.value };
    const native = () => createNativeRecording(plugin, { onPartial: text => showLive(mine, text) });
    // 코디 앱은 휴대폰 녹음(인식기와 같은 소리)을 먼저 쓴다: 말하는 동안 글이 보이고, 끝나면 녹음 전체를 받아쓴다.
    mine.recording = plugin ? native() : createRecording(media);
    setState('listening');
    asking = true; // 처음 권한 창이 화면을 가려도 이 녹음을 취소하지 않는다.
    try {
      try {
        await mine.recording.start();
      } catch (error) {
        // 휴대폰 녹음이 없는 앱(안드로이드 12 이하): 브라우저 녹음으로 같은 탭을 이어 간다(글은 끝난 뒤 한 번에).
        if (active !== mine || !plugin || !media || error?.name !== 'NotSupportedError') throw error;
        mine.recording = createRecording(media);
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
    const live = mine.recording.heard?.() || '';
    try {
      const blob = await mine.recording.stop();
      if (blob) text = await window.codiSpeech.transcribe(blob);
      else status.textContent = noSound;
    } catch (error) {
      status.textContent = voiceError(error);
    }
    if (active !== mine) return false;
    active = null;
    // 서버 받아쓰기가 실패·비어도 말하는 동안 보인 글은 버리지 않는다.
    if (!String(text || '').trim() && live) { text = live; status.textContent = ''; }
    // 받아쓰는 동안 입력창이 바뀌지 않았으면(보여 주던 글 그대로) 처음 커서 자리에, 바뀌었으면 끝에 넣는다.
    const untouched = input.value === mine.draft.value || input.value === mine.shown;
    const base = untouched ? mine.draft : { value: input.value, start: input.value.length, end: input.value.length };
    const value = principal === mine.owner ? insertTranscript(base, text) : null;
    if (value === null && untouched && input.value !== mine.draft.value) {
      input.value = mine.draft.value; // 보여 주던 글을 걷는다(받아쓴 글이 없음)
      input.dispatchEvent(new Event('input', { bubbles: true }));
    }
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
