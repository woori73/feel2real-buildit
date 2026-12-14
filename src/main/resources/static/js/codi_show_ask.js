(function () {
  'use strict';
  // 「보여 주며 묻기」(원장 2026-12-13): 코디 화면 안에서 뒷카메라를 켜 두고, 물건을 비추며 말하거나 적으면
  // 물을 때마다 지금 장면 한 장을 그 질문과 함께 보낸다. 무엇인지 알아보고 사용법을 찾는 판단(웹 검색 포함)은 모델이 한다.
  // 장면은 일반 사진 첨부와 같은 길로 간다(입력창 첨부 → 보낼 때 크기 맞춤 → 서버의 최근 사진 보관 규칙). 따로 저장하지 않는다.

  /** 장면 한 장의 크기. 긴 변을 max 이하로 줄인다(일반 사진 첨부와 같은 2000). 값이 없으면 null. */
  function frameSize(width, height, max = 2000) {
    if (!(width > 0) || !(height > 0)) return null;
    const scale = Math.min(1, max / Math.max(width, height));
    return { width: Math.max(1, Math.round(width * scale)), height: Math.max(1, Math.round(height * scale)) };
  }

  /**
   * 이번 보내기에 지금 장면을 붙일지. 카메라가 켜져 화면이 나오고, 보낼 글이 있고, 입력창이 막혀 있지 않고,
   * 아직 붙인 첨부가 없을 때만(직접 고른 사진이나 보내지 못한 장면이 있으면 그것을 그대로 보낸다).
   */
  function shouldAttachFrame({ open, ready, text, attached, blocked }) {
    return Boolean(open && ready && !blocked && !attached && String(text || '').trim());
  }

  /** canvas.toDataURL 결과를 첨부 파일로(동기). 보내기 직전에 바로 붙여야 해서 비동기 toBlob 대신 쓴다. */
  function dataUrlFile(dataUrl, now = Date.now()) {
    const match = /^data:([^;,]+);base64,(.+)$/.exec(String(dataUrl || ''));
    if (!match || match[1] !== 'image/jpeg') return null;
    const bytes = Uint8Array.from(atob(match[2]), c => c.charCodeAt(0));
    return new File([bytes], 'camera-' + now + '.jpg', { type: 'image/jpeg' });
  }

  // 「넘기며 찍기」(원장 2026-12-14): 카메라를 켠 채 시험지·교재를 한 장씩 넘기면, 화면이 움직였다가 멈춘 순간 코디가 알아서 찍어 첨부에 쌓는다.
  // 다 넘긴 뒤 「채점해 줘」라고 한 번 말하면 찍힌 장이 모두 함께 간다. 판단은 작은 흑백 견본(32×24)의 밝기 차이만 본다.
  const AUTO = { sampleMs: 250, move: 18, still: 6, stillSamples: 3, duplicate: 10, limit: 20 };

  /** 두 견본(같은 길이의 밝기 배열)의 평균 밝기 차이(0~255). 견본이 없거나 길이가 다르면 255(완전히 다름). */
  function diffScore(a, b) {
    if (!a || !b || a.length !== b.length || a.length === 0) return 255;
    let sum = 0;
    for (let i = 0; i < a.length; i++) sum += Math.abs(a[i] - b[i]);
    return sum / a.length;
  }

  /**
   * 넘기며 찍기의 다음 상태. state = {moving, still}. diff는 직전 견본과의 차이, sinceShot은 마지막으로 찍은 장과의 차이.
   * 화면이 크게 움직인 뒤(moving) stillSamples번 이어 멈추면 한 장 찍는다. 마지막 장과 거의 같으면(같은 쪽) 찍지 않는다.
   */
  function nextAutoState(state, diff, sinceShot, opts = AUTO) {
    const moving = state.moving || diff >= opts.move;
    if (!moving) return { state: { moving: false, still: 0 }, capture: false };
    const still = diff <= opts.still ? state.still + 1 : 0;
    if (still < opts.stillSamples) return { state: { moving: true, still }, capture: false };
    return { state: { moving: false, still: 0 }, capture: sinceShot >= opts.duplicate };
  }

  /** 찍은 장 수 안내 한 줄. */
  function autoNote(count, attached = count) {
    if (attached >= AUTO.limit) return AUTO.limit + '장이 찼어요. 「채점해 줘」로 먼저 보낸 뒤 이어서 넘겨 주세요.';
    if (count <= 0) return '한 장씩 넘겨 주세요. 넘긴 뒤 멈추면 코디가 찍어요.';
    return count + '장 찍었어요. 다 넘겼으면 「채점해 줘」처럼 말해 주세요.';
  }

  /** 카메라를 켜지 못한 이유(사람이 할 일만 짧게). */
  function cameraMessage(error) {
    const name = error?.name || '';
    if (name === 'NotAllowedError' || name === 'SecurityError')
      return '카메라 사용이 허용되지 않았어요. 휴대폰 설정 → 코디 → 권한에서 카메라를 허용해 주세요.';
    if (name === 'NotFoundError' || name === 'OverconstrainedError') return '이 기기에서 카메라를 찾지 못했어요. 「사진 찍기」로 찍어 보내 주세요.';
    if (name === 'NotReadableError') return '다른 앱이 카메라를 쓰고 있어요. 그 앱을 닫고 다시 눌러 주세요.';
    if (name === 'Unsupported') return '이 화면에서는 카메라를 켤 수 없어요. 「사진 찍기」로 찍어 보내 주세요.';
    return '카메라를 켜지 못했어요. 잠시 뒤 다시 눌러 주세요.';
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { frameSize, shouldAttachFrame, dataUrlFile, cameraMessage, diffScore, nextAutoState, autoNote, AUTO };
  if (typeof document === 'undefined') return;

  const $ = id => document.getElementById(id);
  const app = $('codiChat'), panel = $('codiShowAsk'), openButton = $('codiShowAskOpen'),
    closeButton = $('codiShowAskClose'), note = $('codiShowAskNote'), form = $('codiWorkForm'), input = $('codiWorkCommand'),
    sendButton = $('codiWorkSend'), photoPanel = $('codiGradingPhotos'), photoToggle = $('codiPhotoToggle'),
    shutter = $('codiShowAskShot'), autoButton = $('codiShowAskAuto');
  if (!panel || !openButton || !form || !input) return;
  let stream = null, video = null, principal = null, owner = null, starting = 0;
  let autoTimer = null, autoState = { moving: false, still: 0 }, lastSample = null, lastShot = null, shots = 0;

  function stop() {
    starting++;
    stopAuto();
    stream?.getTracks().forEach(track => track.stop());
    stream = null;
    // 카메라 화면은 켤 때만 만든다(평소 화면에는 영상 요소가 코디 얼굴 하나뿐).
    video?.remove(); video = null;
    panel.hidden = true;
    if (app?.classList.contains('show-ask-active')) input.placeholder = '코디에게 말하기';
    app?.classList.remove('show-ask-active');
    openButton.setAttribute('aria-pressed', 'false');
  }

  async function start() {
    if (!principal || stream) return;
    const turn = ++starting;
    if (photoPanel) photoPanel.hidden = true;
    photoToggle?.setAttribute('aria-expanded', 'false');
    panel.hidden = false;
    note.textContent = '카메라를 켜는 중…';
    try {
      if (!navigator.mediaDevices?.getUserMedia) throw Object.assign(new Error('unsupported'), { name: 'Unsupported' });
      const opened = await navigator.mediaDevices.getUserMedia({ audio: false,
        video: { facingMode: { ideal: 'environment' }, width: { ideal: 1920 }, height: { ideal: 1080 } } });
      if (turn !== starting) { opened.getTracks().forEach(track => track.stop()); return; }
      stream = opened;
      video = document.createElement('video');
      video.id = 'codiShowAskVideo';
      video.muted = true; video.playsInline = true; video.autoplay = true;
      video.setAttribute('playsinline', ''); video.setAttribute('aria-label', '카메라 화면');
      video.disablePictureInPicture = true;
      video.srcObject = stream;
      panel.prepend(video);
      await video.play().catch(() => {});
      app?.classList.add('show-ask-active');
      input.placeholder = '보이는 물건에 대해 물어보세요';
      openButton.setAttribute('aria-pressed', 'true');
      note.textContent = '물건을 비추고 말하거나 적어 주세요. 물을 때마다 지금 장면을 함께 보내요.';
    } catch (error) {
      if (turn !== starting) return;
      stop();
      const status = $('codiWorkStatus');
      if (status) status.textContent = cameraMessage(error);
    }
  }

  /** 지금 장면 한 장(JPEG 파일). 화면이 아직 없으면 null. */
  function frame() {
    const size = video && frameSize(video.videoWidth, video.videoHeight);
    if (!size) return null;
    const canvas = document.createElement('canvas');
    canvas.width = size.width; canvas.height = size.height;
    canvas.getContext('2d').drawImage(video, 0, 0, size.width, size.height);
    return dataUrlFile(canvas.toDataURL('image/jpeg', 0.92));
  }

  /** 작은 흑백 견본(32×24 밝기 배열). 화면이 없으면 null. */
  function sample() {
    if (!video || !(video.videoWidth > 0)) return null;
    const canvas = document.createElement('canvas');
    canvas.width = 32; canvas.height = 24;
    const context = canvas.getContext('2d', { willReadFrequently: true });
    context.drawImage(video, 0, 0, 32, 24);
    const rgba = context.getImageData(0, 0, 32, 24).data, gray = new Array(32 * 24);
    for (let i = 0; i < gray.length; i++) gray[i] = (rgba[i * 4] * 3 + rgba[i * 4 + 1] * 6 + rgba[i * 4 + 2]) / 10;
    return gray;
  }

  /** 지금 장면을 첨부에 한 장 더한다(보내지 않음). 붙였으면 true. */
  function shoot(signature) {
    const file = frame();
    if (!file || !window.codiAttachScreen?.(file)) return false;
    lastShot = signature || sample();
    shots++;
    const attached = window.codiAttachmentCount?.() || shots;
    note.textContent = autoNote(shots, attached);
    if (attached >= AUTO.limit) stopAuto();
    return true;
  }

  function tick() {
    const current = sample();
    if (!current) return;
    const step = nextAutoState(autoState, diffScore(lastSample, current), diffScore(lastShot, current));
    autoState = step.state; lastSample = current;
    if (step.capture) shoot(current);
  }

  function startAuto() {
    if (autoTimer || !stream) return;
    autoState = { moving: true, still: 0 }; lastSample = null; lastShot = null; shots = 0;
    autoTimer = setInterval(tick, AUTO.sampleMs);
    autoButton?.setAttribute('aria-pressed', 'true');
    note.textContent = autoNote(0);
  }

  function stopAuto() {
    if (autoTimer) clearInterval(autoTimer);
    autoTimer = null;
    autoButton?.setAttribute('aria-pressed', 'false');
  }

  // 대화 화면의 보내기(↑ 단추·Enter·전화 모드의 자동 보내기)보다 먼저 장면을 붙인다. 붙인 뒤 보내기는 평소대로 한다.
  document.addEventListener('submit', event => {
    if (event.target !== form) return;
    const attach = shouldAttachFrame({ open: Boolean(stream), ready: (video?.videoWidth || 0) > 0, text: input.value,
      attached: (window.codiAttachmentCount?.() || 0) > 0, blocked: Boolean(sendButton?.disabled) });
    if (!attach) return;
    const file = frame();
    if (file) window.codiAttachScreen?.(file);
  }, true);

  openButton.addEventListener('click', () => { if (stream) stop(); else void start(); });
  closeButton?.addEventListener('click', stop);
  shutter?.addEventListener('click', () => { if (stream) shoot(); });
  autoButton?.addEventListener('click', () => { if (autoTimer) { stopAuto(); note.textContent = autoNote(shots); } else startAuto(); });
  // 보내면(채점해 줘 등) 찍은 장은 그 질문과 함께 갔으니 넘기며 찍기를 멈춘다.
  form.addEventListener('submit', () => { if (autoTimer) stopAuto(); });
  // 다른 앱으로 가거나 화면을 떠나면 카메라를 끈다(돌아와서 다시 켜는 것은 사람).
  document.addEventListener('visibilitychange', () => { if (document.hidden && stream) stop(); });
  window.addEventListener('pagehide', stop);
  // 권한 창이 닫히고 앱이 다시 보이면 로그인을 다시 확인하느라 잠깐 세션이 비었다가(null) 같은 계정으로 돌아온다.
  // 그때는 켜던 카메라를 그대로 두고, 다른 계정으로 바뀌었을 때만 끈다.
  window.addEventListener('codi-session', event => {
    const next = event.detail?.principal || null;
    if (next && owner && next !== owner) stop();
    if (next) owner = next;
    principal = next;
    openButton.disabled = !principal;
  });
  openButton.disabled = true;
})();
