(function () {
  'use strict';
  const fallback = '음성 입력을 사용할 수 없습니다. 입력창을 누른 뒤 휴대폰 키보드의 마이크를 이용하거나 직접 입력해 주세요.';

  const reinstall = '앱을 최신 버전으로 다시 설치해 주세요';
  const unavailable = '이 휴대폰에서 음성 인식을 찾지 못했습니다. 키보드 마이크를 써 주세요';
  const permissionDenied = '설정 → 앱 → 코디 → 권한에서 마이크를 허용해 주세요';
  const offlineStop = '인터넷이 끊겨 받아쓰기를 멈췄어요. 받아쓴 글은 그대로예요.';

  // Android recognizer error codes the bridge sends as SPEECH_<n> / SPEECH_BEFORE_READY_<n> (older bridges: message only).
  // Busy (8) and client (5) clear up on a fresh recognizer (a restart right after the last one often hits them);
  // network (1, 2) and server (4) do not.
  const errorCode = error => Number((/_(\d+)$/.exec(String(error?.code || '')) || [])[1]) || null;
  function retryable(error) {
    const code = errorCode(error);
    return code ? [5, 8].includes(code) : ['RecognitionService busy', 'Client side error'].includes(error?.message);
  }
  function offline(error) {
    const code = errorCode(error);
    return code ? [1, 2, 4].includes(code) : ['Network error', 'Network timeout', 'error from server'].includes(error?.message);
  }

  function insertTranscript(draft, matches, maxLength) {
    const text = Array.isArray(matches) && typeof matches[0] === 'string' ? matches[0].trim() : '';
    if (!text) return null;
    const before = draft.value.slice(0, draft.start), after = draft.value.slice(draft.end);
    const value = before + (before && !/\s$/.test(before) ? ' ' : '') + text + (after && !/^\s/.test(after) ? ' ' : '') + after;
    return value.length <= maxLength ? value : null;
  }

  // A recognizer can end a segment (short pause, long utterance) with no final or a final that drops the
  // last words it already showed as a partial. Heard words are kept: the longer partial wins when the final is its
  // beginning or its end, so a final that corrected the partial is still used.
  // Long dictation (about ten words or a short pause inside one segment): the recognizer can restart its running
  // text, so later partials hold only the new words (chunks keeps the words heard before), and its final can carry
  // only the words after that point. The final then replaces nothing that was heard before it.
  const plain = text => text.replace(/[\s.,!?。]/g, '');
  function segmentText(final, partial, chunks = []) {
    const latest = typeof partial === 'string' ? partial.trim() : '';
    const said = typeof final === 'string' ? final.trim() : '';
    const head = chunks.join(' ').trim();
    const heard = head && latest ? head + ' ' + latest : head || latest;
    if (!said) return heard;
    const words = plain(said), shown = plain(heard);
    if (shown.length > words.length && (shown.startsWith(words) || shown.endsWith(words))) return heard;
    // A final that starts like the first heard words is the whole segment (possibly corrected); otherwise it is the
    // latest part only, and the earlier chunks stay in front of it.
    if (head && !words.startsWith(plain(head).slice(0, 2))) return head + ' ' + segmentText(said, latest);
    return head ? said : latest.length > said.length && plain(latest).startsWith(words) ? latest : said;
  }

  // Tracks the running partial of one segment. A partial that is much shorter and starts differently is a restart of
  // the recognizer's running text, not a correction: the words heard so far move to chunks. A shorter repeat of the
  // beginning keeps the longer text that was already heard.
  function trackPartial(chunks, heard, text) {
    const said = typeof text === 'string' ? text.trim() : '';
    const before = plain(heard || ''), now = plain(said);
    if (!now) return { chunks, heard };
    if (!before) return { chunks, heard: said };
    if (before.startsWith(now)) return { chunks, heard };
    if (!now.startsWith(before.slice(0, 2)) && now.length < before.length * 0.7) return { chunks: chunks.concat(heard), heard: said };
    return { chunks, heard: said };
  }

  // Android 13+ continuous dictation sends each segment once, while partials keep coming. Whatever the recognizer
  // repeats (a late partial of the segment just written, or a running text of the whole session) is cut to the new
  // words, so nothing is written twice. Word comparison ignores spaces and punctuation like segmentText.
  function sessionTail(written, last, text) {
    const said = typeof text === 'string' ? text.trim() : '';
    if (!said || !written) return said;
    const ignored = /[\s.,!?。]/, plain = value => value.replace(/[\s.,!?。]/g, '');
    const heard = plain(said), before = plain(written);
    if (!heard || plain(last).startsWith(heard)) return '';
    if (!heard.startsWith(before)) return said;
    let kept = 0, index = 0;
    while (index < said.length && kept < before.length) { if (!ignored.test(said[index])) kept++; index++; }
    return said.slice(index).replace(/^[\s.,!?。]+/, '').trim();
  }

  // Call (talk) mode end of speech. A turn that sounds finished (a Korean sentence ending or end punctuation) is sent
  // after TALK_END_MS of quiet; one that stops on a particle, connective or bare noun (「오늘」「수업은」「하고」) waits
  // TALK_PAUSE_MS, because Korean speakers pause mid-sentence. Both replace the old 2.5s window that came on top of the
  // recognizer's own 2.5s silence and a restart (about 5–6s before a call turn was sent).
  const TALK_END_MS = 1000, TALK_PAUSE_MS = 1800;
  const FINISHED = /(?:[다요까죠지네래자줘봐해야니냐어아나군걸게라응예음돼워때거뭐왜]|[.?!。？！])$/u;
  function soundsFinished(text) {
    return FINISHED.test(String(text || '').replace(/[\s~…]+$/u, ''));
  }
  function talkQuietMs(text) {
    return soundsFinished(text) ? TALK_END_MS : TALK_PAUSE_MS;
  }

  // The continuous session is used only for dictation on a bridge that offers it, and not after the recognizer
  // refused it once in this page.
  const refusedSegmented = new WeakSet();
  function useContinuous(plugin, availability, mode) {
    return mode === 'dictation' && Boolean(availability?.partialWithFinal && availability?.segmentedSession) &&
      !refusedSegmented.has(plugin);
  }

  // Interim events are previews. The controller writes one only when its segment ends without a longer final.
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
          // The preview carries the whole utterance so far, finished parts included.
          if (pending) notify('partialResults',{matches:[words.concat(partial).join(' ').trim()]});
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
    mode = 'dictation', onFinalized = () => {}, interim = () => {}, onFailure, schedule = setTimeout, unschedule = clearTimeout,
    now = Date.now, live = false, record = false }) {
    // record: the app also records the tap for the server's accuracy pass (polishDictation). Older APKs ignore it.
    // live: words appear in the draft itself as they are heard (like the Claude app), not only in a preview line.
    // The draft is then always what the user sees and what send sends; the end of a tap adds no status line.
    let generation = 0, running = false, handles = [], timer = null, silenceTimer = null;
    let waitingForReady = false, recognizing = false;
    // First tap after launch: the recognition service may be cold. 「듣는 중」 is shown only after Android says the
    // microphone is ready (speech before that is lost), and an error before ready retries once on the standard service.
    let micReady = false, sessionReady = false, onDevice = true, askingPermission = false;
    let release;
    let finishing = false, settled, pendingSpeech = false, hasFinal = false, quiet, deadline;
    // The last partial of the running segment (chunks: its words before the recognizer restarted its running text),
    // and the words of this tap already written to the draft.
    let heard = '', chunks = [], transcript = '';
    // Talk mode: everything heard in this turn so far (finished phrases and the running partial), for the quiet window.
    let latest = '';
    // Continuous session (Android 13+): words its segments already wrote, and the last segment.
    let continuous = false, segmentedSuspect = false, sessionText = '', lastSegment = '';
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
      deadline = live ? schedule(() => cancel(), 2000)
        : schedule(() => { if (keepHeard()) return; message('마지막 말을 확인하지 못했습니다. 입력 내용을 확인해 주세요.'); cancel(); }, 5000);
      return result;
    }
    // Call (talk) mode: words already confirmed in this turn are the user's answer. A later restart error, an
    // unconfirmed finish or silence ends the turn with them, so the call sends them instead of leaving them in the box.
    function keepHeard() {
      if (mode !== 'talk' || !running || !hasFinal) return false;
      pendingSpeech = false;
      completeFinal();
      return true;
    }
    function completeFinal() {
      if (running && hasFinal && !pendingSpeech) onFinalized(readDraft().value);
      if (settled) { settled(hasFinal && !pendingSpeech); settled=null; }
      cancel();
      if (!live) message('받아쓴 내용을 확인해 주세요.');
    }
    function armQuiet() {
      unschedule(quiet);
      if (mode === 'talk' && !finishing)
        quiet = schedule(() => { if (pendingSpeech) void finish(); else completeFinal(); }, talkQuietMs(latest));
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
        if (!valid() || keepHeard()) return;
        message('음성 입력 시간이 끝났습니다. 받아쓴 내용을 확인해 주세요.'); cancel();
      }
      function waitForSpeech() {
        unschedule(silenceTimer);
        if (mode === 'talk') silenceTimer = schedule(timeout, 30000);
      }
      finishing=false; hasFinal=false; pendingSpeech=false; waitingForReady=false; recognizing=false; latest='';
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
        continuous = useContinuous(plugin, availability, mode); segmentedSuspect = false;
        let expected = draft.value, failures = 0, restarts = 0;
        transcript = '';
        // Writes one finished phrase after the words of this tap. Returns the new draft, or null when it is too long.
        function append(phrase) {
          transcript = transcript ? transcript + ' ' + phrase : phrase;
          const value = insertTranscript(draft, [transcript], maxLength);
          if (value === null) {
            message(maxLength.toLocaleString('ko-KR') + '자까지 입력할 수 있습니다. 지금까지 받아쓴 내용을 확인해 주세요.');
            return null;
          }
          expected = value;
          writeDraft(value);
          latest = transcript;
          hasFinal=true; pendingSpeech=false; restarts=0;
          return value;
        }
        // Live mode: the words heard so far replace the last live text (a final later replaces them again).
        function show(text) {
          if (!live || readDraft().value !== expected) return;
          const value = insertTranscript(draft, [text], maxLength);
          if (value === null || value === expected) return;
          expected = value;
          writeDraft(value);
        }
        const full = value => {
          if (value.length < maxLength) return false;
          message(maxLength.toLocaleString('ko-KR') + '자까지 받아썼습니다. 내용을 확인해 주세요.');
          return true;
        };
        const registered = handles;
        await useBridge(plugin, async () => {
          if (!valid()) return;
          if (availability.partialWithFinal) {
            registered.push(await plugin.addListener('partialResults', event => {
              if (!valid() || !event.matches?.[0]) return;
              // In a continuous session only words its segments have not written yet are new.
              const said = continuous ? sessionTail(sessionText, lastSegment, event.matches[0]) : event.matches[0];
              if (!said) return;
              waitingForReady = false;
              unschedule(silenceTimer);
              silenceTimer = null;
              pendingSpeech = true;
              ({ chunks, heard } = trackPartial(chunks, heard, said));
              const spoken = segmentText('', heard, chunks);
              latest = transcript ? transcript + ' ' + spoken : spoken;
              armQuiet();
              // Show everything said in this tap, not only the running segment, so a restart does not look frozen.
              show(transcript ? transcript + ' ' + spoken : spoken);
              interim(transcript ? transcript + ' ' + spoken : spoken);
            }));
          }
          if (!valid()) return;
          if (continuous) {
            // A segment is final: write it now, so a later pause, error or restart cannot lose it.
            registered.push(await plugin.addListener('segmentResults', event => {
              if (!valid()) return;
              const phrase = segmentText(sessionTail(sessionText, lastSegment, event.matches?.[0]), heard, chunks);
              heard = ''; chunks = [];
              if (!phrase) return;
              if (readDraft().value !== expected) {
                message('입력 내용이 바뀌어 음성 결과를 넣지 않았습니다. 다시 눌러 주세요.');
                cancel();
                return;
              }
              sessionText = sessionText ? sessionText + ' ' + phrase : phrase;
              lastSegment = phrase;
              failures = 0;
              const value = append(phrase);
              if (value === null || full(value)) { cancel(); return; }
              interim(transcript);
            }));
          }
          if (!valid()) return;
          registered.push(await plugin.addListener('listeningState', event => {
            if (!valid()) return;
            if (event.status === 'ready') {
              micReady = true; sessionReady = true; restarts = 0;
              // The plain session worked right after the segmented one failed before ready: do not ask again.
              if (segmentedSuspect) { refusedSegmented.add(plugin); segmentedSuspect = false; }
            }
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
        waitForSpeech();
        while (valid()) {
          state(availability.readyEvents && !micReady ? 'requesting' : 'listening');
          let phrase, recognitionError, sessionEnded = false;
          const segmentStarted = now();
          try {
            recognizing=true; sessionReady=false; heard=''; chunks=[]; sessionText=''; lastSegment='';
            const result = await plugin.start({ language: 'ko-KR', maxResults: 1, partialResults: Boolean(availability.partialWithFinal), popup: false, ...(availability.partialWithFinal ? {waitForFinal:true} : {}), ...(onDevice ? {} : {preferOnDevice:false}), ...(continuous ? {segmented:true, quiet:true} : {}), ...(record ? {record:true} : {}) });
            sessionEnded = result.segmented === true;
            phrase = sessionTail(sessionText, lastSegment, result.matches?.[0]);
          } catch (error) {
            if (['Missing permission', 'Insufficient permissions', 'CANCELLED'].includes(error?.message)) throw error;
            recognitionError = error;
          } finally { if (turn === generation) recognizing=false; }
          if (!valid()) return;
          if (readDraft().value !== expected) {
            message('입력 내용이 바뀌어 음성 결과를 넣지 않았습니다. 다시 눌러 주세요.');
            return;
          }
          const noSpeech = !recognitionError || ['No match', 'No speech input'].includes(recognitionError.message);
          // A call turn that already has words ends with them on a recognizer error (often busy/client right after a
          // restart). Not when the network is down: sending would fail too, so the words stay in the box.
          if (!phrase && !noSpeech && !offline(recognitionError) && keepHeard()) return;
          if (!phrase && recognitionError && onDevice && !sessionReady && !finishing &&
              String(recognitionError.code || '').startsWith('SPEECH_BEFORE_READY_')) {
            // The microphone never opened (cold service, or a local model without the segmented session). Retry once
            // on the standard recognizer, still continuous: dropping the session first left every pause ending the tap.
            onDevice = false;
            continue;
          }
          if (!phrase && recognitionError && continuous && !sessionReady && !finishing && !sessionText &&
              String(recognitionError.code || '').startsWith('SPEECH_BEFORE_READY_')) {
            // The standard recognizer also refused the segmented session. Retry once with the plain segment loop.
            continuous = false; segmentedSuspect = true;
            continue;
          }
          if (phrase && continuous && onDevice && !sessionEnded && !finishing) {
            // A segmented session answers once with a final only when the local recognizer ignored the session and
            // ended on a short pause. Listen through pauses on the standard recognizer from the next start.
            onDevice = false;
          }
          // A turn that abandons on a real error (talk, onFailure) stays empty; dictation keeps every word it showed.
          if (noSpeech || (mode === 'dictation' && !onFailure)) phrase = segmentText(phrase, heard, chunks);
          heard = ''; chunks = [];
          if (!phrase && sessionEnded) {
            // The continuous session ended (long silence, cap or finish) after writing its segments.
            pendingSpeech = false;
            if (finishing) {
              if (hasFinal) completeFinal(); else if (!live) message('마지막 말을 확인하지 못했습니다. 입력 내용을 확인해 주세요.');
              return;
            }
            if (now() - segmentStarted < 1000) await new Promise(resolve => schedule(resolve, 300));
            continue;
          }
          if (!phrase) {
            if (!noSpeech) {
              unschedule(quiet);
              if (!onFailure && !finishing) {
                // A busy or restarting recognizer is retried quietly (the bridge opens a new one), so a hiccup in the
                // middle of speech does not end dictation or a call.
                if (retryable(recognitionError) && ++restarts <= 3) {
                  await new Promise(resolve => schedule(resolve, 300 * restarts));
                  continue;
                }
              }
              if (mode === 'talk' || onFailure || finishing || ++failures >= 2) {
                // Dictation that lost the network says so in one short line; the words already written stay.
                onFailure?.(); message(mode === 'dictation' && !onFailure && offline(recognitionError) ? offlineStop : fallback); return;
              }
              continue;
            }
            if (finishing) {
              if (!pendingSpeech && hasFinal) completeFinal();
              else if (!keepHeard() && !live) message('마지막 말을 확인하지 못했습니다. 입력 내용을 확인해 주세요.');
              return;
            }
            if (!pendingSpeech && (mode === 'dictation' || hasFinal) &&
                (recognitionError?.message === 'No speech input' || (availability.readyEvents && noSpeech))) {
              // Providers can time out an idle microphone. Only an immediate end can spin; after a normal listening
              // window restart at once, because speech before the next ready is lost.
              if (now() - segmentStarted < 1000) await new Promise(resolve => schedule(resolve, 300));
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
          const value = append(phrase);
          if (value === null) return;
          if (finishing) { completeFinal(); return; }
          // A call turn the recognizer ended on its own silence and that sounds finished is the answer: send it now
          // instead of restarting the recognizer and waiting again. An unfinished one keeps listening (TALK_PAUSE_MS).
          if (mode === 'talk' && soundsFinished(transcript)) { completeFinal(); return; }
          // On current bridges wait for the next session to actually hear speech.
          // Older APKs do not signal readiness; use the application timer after final.
          unschedule(quiet);
          waitingForReady = Boolean(availability.readyEvents);
          if (!waitingForReady) armQuiet();
          if (full(value)) return;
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

  // Accuracy pass: the Android 13+ app recorded the whole tap (no restart gaps) and the server transcribes it again with a
  // stronger model and Codi's names. Its text replaces the dictated words only when the box still shows exactly what
  // dictation left there (the user did not edit it), so the live words stay as the instant preview.
  async function polishDictation({ plugin, draft, written, readDraft, writeDraft, maxLength, transcribe }) {
    if (typeof plugin?.takeRecording !== 'function') return false;
    let recording, text;
    try { recording = await plugin.takeRecording(); } catch { return false; }
    if (!recording?.audio) return false;
    try { text = String(await transcribe(recording.audio, recording.mime) || '').trim(); } catch { return false; }
    if (!text || readDraft().value !== written) return false;
    const value = insertTranscript(draft, [text], maxLength);
    if (value === null || value === written) return false;
    writeDraft(value);
    return true;
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { createVoiceInput, soundsFinished, talkQuietMs, TALK_END_MS, TALK_PAUSE_MS, insertTranscript, segmentText, trackPartial, sessionTail, useContinuous, browserPlugin, polishDictation, fallback, offlineStop };
  if (typeof window !== 'undefined') window.codiSpeech = {createVoiceInput,browserPlugin,speechPlugin};
  if (typeof document === 'undefined') return;
  const $ = id => document.getElementById(id), app = $('codiChat');
  let principal = null, recording = null, dictationOff = false;
  const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
  // Server accuracy pass for one recorded tap. Off for this page once the server says it is switched off (503).
  async function transcribeRecording(audio, mime) {
    if (dictationOff) return '';
    const bytes = Uint8Array.from(atob(audio), c => c.charCodeAt(0));
    const response = await fetch('/api/codi/dictation', { method: 'POST', credentials: 'same-origin', cache: 'no-store',
      headers: { 'Content-Type': mime || 'audio/wav' }, body: bytes });
    if (response.status === 503) dictationOff = true;
    if (!response.ok) return '';
    return (await response.json()).text || '';
  }
  function startPolish(mode, active) {
    const task = active.polish().catch(() => false).finally(() => { if (mode.polishing === task) mode.polishing = null; });
    mode.polishing = task;
    return task;
  }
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
  // The listening state lives in the composer itself (placeholder + pressed mic), like the Claude app: no status line
  // appears or disappears around dictation, so the conversation above never shifts when it starts or ends.
  const listeningHint = { requesting: '마이크 준비 중…', listening: '듣고 있어요. 다 말하면 ↑ 를 누르세요', converting: '듣고 있어요. 다 말하면 ↑ 를 누르세요' };
  function setState(mode, value) {
    const busy = value !== 'idle';
    mode.mic.setAttribute('aria-pressed', String(busy));
    mode.mic.setAttribute('aria-label', '학원 업무 ' + (busy ? '음성 입력 멈추기' : '음성 입력'));
    if (mode.placeholder === undefined) mode.placeholder = mode.input.placeholder;
    mode.input.placeholder = busy ? listeningHint[value] || listeningHint.listening : mode.placeholder;
    if (busy) {
      app.classList.add('voice-active');
      mode.status.textContent = '';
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
        // Mic tap stops dictation; then the server's transcript of the recording replaces the live words.
        const active = recording;
        void active.controller.finish().then(() => { if (!mode.sending) startPolish(mode, active); });
        return;
      }
      const owner = principal;
      const plugin = speechPlugin();
      const maxLength = mode.input.maxLength > 0 ? mode.input.maxLength : Infinity;
      const readDraft = () => ({ value: mode.input.value, start: mode.input.selectionStart, end: mode.input.selectionEnd });
      const writeDraft = value => {
        mode.input.value = value;
        mode.input.dataset.voiceDraft = 'true';
        mode.input.dispatchEvent(new Event('input', { bubbles: true }));
        // No focus(): focusing opened the keyboard after the first pause, which resized the screen (the jump the
        // user saw when speech ended). Only the box's own text scrolls, to keep the newest words in view.
        mode.input.scrollTop = mode.input.scrollHeight;
      };
      const draft = readDraft();
      const controller = createVoiceInput({ plugin, live: true, record: !dictationOff, maxLength,
        current: () => owner === principal && available(mode),
        readDraft, writeDraft,
        state: value => setState(mode, value),
        message: value => { mode.status.textContent = value; }
      });
      const polish = () => polishDictation({ plugin, draft, written: mode.input.value, readDraft, writeDraft, maxLength,
        transcribe: transcribeRecording });
      recording = { mode, controller, polish }; void controller.start();
    });
    mode.input.addEventListener('beforeinput', () => {
      delete mode.input.dataset.voiceDraft;
      if (recording?.mode !== mode) return;
      cancel();
      mode.status.textContent = '직접 입력을 시작해 받아쓰기를 멈췄습니다.';
    });
    // Send while listening: one tap stops dictation and sends. The last words get a short moment to be confirmed, the
    // server's transcript of the recording gets a few seconds to replace them, then the visible draft is sent once.
    // A slow server leaves the live words; results after that are dropped.
    // A call (전화) turn never waits for the accuracy pass: the call sends the recognizer's words at once.
    mode.form.addEventListener('submit', async event => {
      if (app.classList.contains('talk-active') && recording?.mode !== mode) return;
      if (recording?.mode !== mode && !mode.sending && !mode.polishing) return;
      event.preventDefault(); event.stopImmediatePropagation();
      if (mode.sending) return;
      mode.sending = true;
      const owner = principal, active = recording?.mode === mode ? recording : null;
      try {
        if (active) {
          await Promise.race([active.controller.finish(), wait(1200)]);
          if (recording === active) cancel();
        }
        await Promise.race([active ? startPolish(mode, active) : mode.polishing, wait(8000)]);
      } finally {
        mode.sending = false;
        mode.polishing = null;
        if (active && recording === active) cancel();
      }
      // In a new task: a quick finish settles inside this submit's dispatch, where the browser ignores requestSubmit.
      await wait(0);
      if (principal === owner && !document.hidden && !recording && mode.input.value.trim()) mode.form.requestSubmit();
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
