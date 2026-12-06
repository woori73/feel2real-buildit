// Each upload must be a complete WebM file that Transcribe can open independently.
window.CodiLessonCapture = function ({upload, finished, tick, partMs = 300000}) {
  let stream, recorder, rotate, clock, started, pending = Promise.resolve();
  let stopping = false, reason = '', failed = false, sequence = 0, complete;
  const done = new Promise(resolve => { complete = resolve; });
  function background() { if (stream) stop('화면을 벗어나 녹음을 끝냈습니다.'); }
  function visibility() { if (document.hidden) background(); }
  function release() { stream?.getTracks().forEach(track => track.stop()); }
  async function finalize() {
    clearInterval(clock);
    clearTimeout(rotate);
    release();
    document.removeEventListener('visibilitychange', visibility);
    window.removeEventListener('pagehide', background);
    window.removeEventListener('codi-lesson-background', background);
    await pending;
    try { await finished(failed ? '전송이 끊겼습니다. 먼저 받은 부분까지 저장합니다.' : reason); }
    finally { complete(); }
  }
  function stop(message = '') {
    if (!stopping) {
      stopping = true;
      reason = message;
      clearTimeout(rotate);
      if (recorder?.state === 'recording') recorder.stop();
    }
    return done;
  }
  function next() {
    const chunks = [], index = sequence++;
    recorder = new MediaRecorder(stream, {mimeType:'audio/webm;codecs=opus', audioBitsPerSecond:48000});
    recorder.ondataavailable = e => { if (e.data.size) chunks.push(e.data); };
    recorder.onerror = () => stop('마이크 입력이 중단됐습니다.');
    recorder.onstop = () => {
      const blob = new Blob(chunks, {type:'audio/webm'});
      pending = pending.then(async () => {
        if (failed || !blob.size) { failed = true; stop(); return; }
        try { await upload(index, blob); }
        catch { failed = true; stop(); }
      });
      if (stopping || sequence >= 24) { stopping = true; void finalize(); }
      else {
        try { next(); }
        catch { stopping = true; reason = '녹음이 중단됐습니다.'; void finalize(); }
      }
    };
    recorder.start();
    rotate = setTimeout(() => { if (recorder.state === 'recording') recorder.stop(); }, partMs);
  }
  return {stop, async start() {
    document.addEventListener('visibilitychange', visibility);
    window.addEventListener('pagehide', background);
    window.addEventListener('codi-lesson-background', background);
    try {
      stream = await navigator.mediaDevices.getUserMedia({audio:true});
      if (stopping || document.hidden) { await finalize(); return false; }
      stream.getAudioTracks()[0].addEventListener('ended', () => stop('마이크 입력이 중단됐습니다.'));
      started = Date.now();
      next();
      tick(0);
      clock = setInterval(() => {
        const seconds = Math.floor((Date.now() - started) / 1000);
        tick(seconds);
        if (seconds >= 7200) stop('두 시간이 지나 녹음을 끝냈습니다.');
      }, 500);
      return true;
    } catch {
      stopping = true;
      reason = '녹음을 시작하지 못했습니다. 앱의 마이크 권한을 확인해 주세요.';
      await finalize();
      return false;
    }
  }};
};
