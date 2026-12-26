// 원장 앱 「화면 공유」(아이폰): 켠 동안 보던 화면을 몇 초마다 F2R로 보내, 연결한 AI가 보고 다음에 누를 곳을 알려 준다. 보기만 한다.
// 안드로이드는 코디 손이 화면을 보고 누르기까지 하므로 이 단추를 보이지 않는다.
(function () {
  'use strict';
  const VIEW = '/api/codi/phone/view', EVERY = 2000, LONG = 1280, COLS = 16, ROWS = 32;

  const isApple = (nav) => /iPhone|iPad|iPod/.test(nav.userAgent) || (nav.platform === 'MacIntel' && nav.maxTouchPoints > 1);

  /** 화면이 얼마나 바뀌었나: 'none' 그대로, 'some' 조금(글 입력 등), 'new' 다른 화면. */
  function change(before, after) {
    if (!before) return 'new';
    let moved = 0;
    for (let i = 0; i < after.length; i += 4) {
      if (Math.abs(after[i] - before[i]) + Math.abs(after[i + 1] - before[i + 1]) + Math.abs(after[i + 2] - before[i + 2]) > 45) moved++;
    }
    const part = moved / (after.length / 4);
    return part === 0 ? 'none' : part < 0.25 ? 'some' : 'new';
  }

  function wire(doc, nav, http, clock) {
    const button = doc.getElementById('taShare');
    if (!button || !isApple(nav)) return null;
    const name = doc.getElementById('taShareName'), line = doc.getElementById('taShareLine');
    const say = (text) => { line.textContent = text; };
    button.hidden = false;
    let stream = null, video = null, timer = null, last = null, busy = false, away = 0;

    async function send() {
      if (busy || !stream || !video.videoWidth) return;
      busy = true;
      try {
        const small = doc.createElement('canvas');
        small.width = COLS; small.height = ROWS;
        const pen = small.getContext('2d', { willReadFrequently: true });
        pen.drawImage(video, 0, 0, COLS, ROWS);
        const now = pen.getImageData(0, 0, COLS, ROWS).data, kind = change(last, now);
        if (kind === 'none') return;
        const scale = Math.min(1, LONG / Math.max(video.videoWidth, video.videoHeight));
        const big = doc.createElement('canvas');
        big.width = Math.round(video.videoWidth * scale); big.height = Math.round(video.videoHeight * scale);
        big.getContext('2d').drawImage(video, 0, 0, big.width, big.height);
        const body = await new Promise((done) => big.toBlob(done, 'image/jpeg', 0.7));
        const ok = body && stream && await http(VIEW + '?same=' + (kind === 'some'), { method: 'POST', headers: { 'Content-Type': 'image/jpeg' }, body });
        if (ok) { last = now; if (doc.hidden) away++; }
      } finally { busy = false; }
    }

    function stop(text) {
      if (!stream) return;
      clock.clearInterval(timer);
      stream.getTracks().forEach((track) => track.stop());
      stream = null; last = null;
      name.textContent = '화면 공유';
      say(text);
      http(VIEW, { method: 'DELETE' });
    }

    button.addEventListener('click', async () => {
      if (stream) { stop('화면 공유를 멈췄어요.'); return; }
      if (!nav.mediaDevices || !nav.mediaDevices.getDisplayMedia) {
        say('사파리에서 이 화면을 열면 쓸 수 있어요. 그래도 안 되면 아이폰을 iOS 27로 올려 주세요.');
        return;
      }
      try { stream = await nav.mediaDevices.getDisplayMedia({ video: true, audio: false }); }
      catch (e) { say('화면 공유를 시작하지 않았어요. 다시 누르면 시작해요.'); return; }
      video = doc.createElement('video');
      video.muted = true; video.playsInline = true; video.srcObject = stream;
      stream.getVideoTracks()[0].addEventListener('ended', () => stop('화면 공유가 끝났어요. 다시 누르면 시작해요.'));
      away = 0;
      name.textContent = '화면 공유 멈추기';
      say('공유 중이에요. 물어볼 화면을 본 뒤 클로드 앱에서 「내 화면 봐 줘」라고 하세요.');
      await Promise.resolve(video.play()).catch(() => {});
      timer = clock.setInterval(send, EVERY);
      send();
    });

    // 아이폰이 다른 앱에 있는 동안에도 보내게 두는지는 기기마다 확인해야 해서, 돌아왔을 때 사실대로 보여 준다.
    doc.addEventListener('visibilitychange', () => {
      if (!stream) return;
      if (doc.hidden) { away = 0; return; }
      say(away ? '공유 중이에요. 다른 앱에 있는 동안 화면을 ' + away + '번 보냈어요.' : '다른 앱에 있는 동안에는 화면을 보내지 못했어요.');
    });
    return { send };
  }

  if (typeof module !== 'undefined' && module.exports) { module.exports = { wire, change }; return; }
  wire(document, navigator, (url, options) => fetch(url, Object.assign({ credentials: 'same-origin', cache: 'no-store' }, options))
    .then((r) => r.ok).catch(() => false), window);
})();
