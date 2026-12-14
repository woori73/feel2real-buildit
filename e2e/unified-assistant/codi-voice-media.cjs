// 가짜 마이크(getUserMedia)·녹음기(MediaRecorder)·소리 분석(AudioContext)과 가짜 받아쓰기 서버.
// 녹음 토막에는 말한 글을 그대로 담고, 받아쓰기 서버는 받은 녹음을 글로 돌려준다(녹음 전체가 한 번에 갔는지 볼 수 있다).
async function fakeMicrophone(page, { denied = false, unsupported = false } = {}) {
  await page.addInitScript(({ denied, unsupported }) => {
    const probe = window.mediaProbe = {
      opened: 0, stopped: 0, level: 0, recorder: null,
      say(text) { probe.level = 0.3; probe.recorder?.ondataavailable?.({ data: new Blob([text], { type: 'audio/webm' }) }); },
      silence() { probe.level = 0; }
    };
    if (unsupported) {
      Object.defineProperty(navigator, 'mediaDevices', { configurable: true, value: undefined });
      delete window.MediaRecorder;
      return;
    }
    Object.defineProperty(navigator, 'mediaDevices', { configurable: true, value: { async getUserMedia() {
      if (denied) throw new DOMException('denied', 'NotAllowedError');
      probe.opened++;
      const track = { stop: () => { probe.stopped++; } };
      return { getTracks: () => [track] };
    } } });
    window.MediaRecorder = class {
      static isTypeSupported(type) { return type === 'audio/webm'; }
      constructor(stream, options) { this.mimeType = options?.mimeType || 'audio/webm'; probe.recorder = this; }
      start() {}
      stop() { if (probe.recorder === this) probe.recorder = null; setTimeout(() => this.onstop?.(), 0); }
    };
    window.AudioContext = class {
      createAnalyser() { return { fftSize: 32, getFloatTimeDomainData: out => out.fill(probe.level) }; }
      createMediaStreamSource() { return { connect() {} }; }
      close() {}
    };
  }, { denied, unsupported });
}

async function fakeDictation(page) {
  const posts = [];
  await page.route('**/api/codi/dictation', route => {
    const text = route.request().postDataBuffer()?.toString('utf8') || '';
    posts.push({ text, type: route.request().headers()['content-type'] });
    return route.fulfill({ json: { text } });
  });
  return posts;
}

module.exports = { fakeMicrophone, fakeDictation };
