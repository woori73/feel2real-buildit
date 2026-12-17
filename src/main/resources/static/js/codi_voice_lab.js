/*
 * 코디 「듀플렉스 음성 대화」 시험 화면(/codi/voice-lab). 원장 지시 2026-12-17.
 * 서버가 대화 하나와 그 대화 전용 짧은 열쇠를 만들어 주면, 화면이 모델과 WebRTC로 바로 이어진다
 * (문서 권장 경로: 소리는 RTP 트랙, 그 밖의 사건은 "events" 데이터 채널의 JSON).
 * 음성·자막은 서버로 보내지 않는다. 끝나면 숫자 요약만 서버 로그로 보낸다.
 */
(function (root) {
  'use strict';

  const SIGNALING_BASE = 'https://generativelanguage.googleapis.com/v1beta/interactions/';
  const MAX_ROWS = 3;
  const SILENCE_SPLIT_MS = 900;
  const MAX_WORDS_PER_ROW = 13;
  /** 데이터 채널 한 메시지 상한(브라우저가 모르면 문서의 64 KiB). */
  const DEFAULT_MAX_MESSAGE = 65536;

  /** :webrtc SDP 교환 주소(문서 REST: ?auth_token=). */
  function signalingUrl(interactionId, authToken) {
    return SIGNALING_BASE + encodeURIComponent(interactionId) + ':webrtc?auth_token=' + encodeURIComponent(authToken);
  }

  /**
   * 겹치는 자막을 3줄로 보여 준다(문서 「Rolling Captions」). 같은 사람이 0.9초 안에 이어 말하고 줄이 13낱말 미만이면
   * 그 줄에 붙이고, 아니면 새 줄을 연다. interim(임시) 자막은 쓰지 않는다.
   */
  function createRollingCaptions(clock) {
    const now = clock || (() => Date.now());
    const openStreams = new Map();
    const lastBySpeaker = new Map();
    const rows = [];
    let nextRowId = 1;

    function appendText(source, text) {
      const t = now();
      const prev = lastBySpeaker.get(source);
      const row = prev && rows.find((r) => r.id === prev.rowId);
      const words = row ? row.text.trim().split(/\s+/).filter(Boolean).length : 0;
      if (row && t - prev.timestamp < SILENCE_SPLIT_MS && words < MAX_WORDS_PER_ROW) {
        row.text += text;
        prev.timestamp = t;
        return;
      }
      const fresh = { id: nextRowId++, source, text: text.replace(/^\s+/, '') };
      rows.push(fresh);
      while (rows.length > MAX_ROWS) rows.shift();
      lastBySpeaker.set(source, { rowId: fresh.id, timestamp: t });
    }

    return {
      handleEvent(event) {
        if (!event) return rows.map((r) => ({ ...r }));
        if (event.event_type === 'output.transcript.start') {
          openStreams.set(event.transcript_id, { source: event.source || 'model' });
        } else if (event.event_type === 'output.transcript.delta' && event.transcription_type !== 'interim' && event.text) {
          const stream = openStreams.get(event.transcript_id);
          if (stream) appendText(stream.source, event.text);
        } else if (event.event_type === 'output.transcript.stop') {
          openStreams.delete(event.transcript_id);
        }
        return rows.map((r) => ({ ...r }));
      },
    };
  }

  /**
   * 시험 숫자: 말한 횟수(자막 묶음 수)와 겹침 횟수. 이 모델은 끼어들기 사건(output.interrupted)을 따로 주지 않으므로
   * 「코디가 말하는 중에 원장님 자막이 시작됨」(맞장구 또는 끼어들기)과 그 반대를 센다. 과금 초는 status_update의 누적값.
   */
  function createTalkStats() {
    const open = new Map();
    const stats = { userTurns: 0, modelTurns: 0, userOverModel: 0, modelOverUser: 0, billedSeconds: 0 };
    const speaking = (source) => [...open.values()].some((s) => s === source);
    return {
      handleEvent(event) {
        if (!event) return { ...stats };
        if (event.event_type === 'output.transcript.start') {
          const source = event.source || 'model';
          if (source === 'user') {
            stats.userTurns++;
            if (speaking('model')) stats.userOverModel++;
          } else {
            stats.modelTurns++;
            if (speaking('user')) stats.modelOverUser++;
          }
          open.set(event.transcript_id, source);
        } else if (event.event_type === 'output.transcript.stop') {
          open.delete(event.transcript_id);
        }
        const usage = event.usage;
        if (usage && (event.event_type === 'interaction.status_update' || event.event_type === 'interaction.completed'
            || event.event_type === 'interaction.cancelled')) {
          const total = (Number(usage.total_audio_seconds) || 0) + (Number(usage.total_audio_video_seconds) || 0);
          if (total > stats.billedSeconds) stats.billedSeconds = total;
        }
        return { ...stats };
      },
      snapshot() {
        return { ...stats };
      },
    };
  }

  /** 서버로 보내는 요약(숫자와 고정 분류만). */
  function reportOf(stats, seconds, camera, error) {
    return {
      seconds: Math.max(0, Math.round(seconds || 0)),
      userTurns: stats.userTurns,
      modelTurns: stats.modelTurns,
      userOverModel: stats.userOverModel,
      modelOverUser: stats.modelOverUser,
      billedSeconds: Math.round(stats.billedSeconds || 0),
      camera: !!camera,
      error: error || null,
    };
  }

  /** 카메라 한 장(JSON 포장 포함)이 데이터 채널 한 메시지에 들어가는가. */
  function frameFits(base64Length, maxMessageSize) {
    const max = maxMessageSize > 0 ? maxMessageSize : DEFAULT_MAX_MESSAGE;
    return base64Length + 96 <= max;
  }

  /** 대화 열기 실패(HTTP 상태)를 화면 문구로. */
  function openFailure(status) {
    if (status === 429) return '무료 사용 한도에 걸렸어요. 잠시 뒤 다시 해 주세요.';
    if (status === 503) return '지금은 음성 대화 시험을 쓸 수 없어요.';
    if (status === 401 || status === 403) return '다시 로그인해 주세요.';
    return '음성 대화를 시작하지 못했어요. 잠시 뒤 다시 해 주세요.';
  }

  /** 서버 오류 사건을 화면용 고정 분류로. */
  function errorCode(event) {
    const code = event && event.error && (event.error.code || event.error.status);
    return code ? String(code).replace(/[^A-Za-z0-9_.:-]/g, '').slice(0, 40) || 'server_error' : 'server_error';
  }

  const api = { signalingUrl, createRollingCaptions, createTalkStats, reportOf, frameFits, errorCode, openFailure };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (typeof document === 'undefined') return;

  // ---------------- 화면 ----------------
  const $ = (id) => document.getElementById(id);
  const main = $('voiceLab');
  if (!main || main.dataset.available !== 'true') return;

  const button = $('talkButton');
  const statusEl = $('talkStatus');
  const timerEl = $('talkTimer');
  const captionsEl = $('captions');
  const cameraButton = $('cameraButton');
  const preview = $('cameraPreview');
  const audioEl = $('modelAudio');
  const pace = $('pace');

  let call = null;

  function setStatus(text) {
    statusEl.textContent = text;
  }

  function renderCaptions(rows) {
    captionsEl.replaceChildren(...rows.map((r) => {
      const p = document.createElement('p');
      p.className = r.source === 'user' ? 'me' : 'codi';
      const who = document.createElement('b');
      who.textContent = r.source === 'user' ? '원장님' : '코디';
      p.append(who, document.createTextNode(' ' + r.text));
      return p;
    }));
  }

  function backchannel() {
    const picked = document.querySelector('input[name="backchannel"]:checked');
    return picked ? picked.value : 'NORMAL';
  }

  async function openSession() {
    const res = await fetch('/api/dashboard/codi-agent/voice-lab/sessions', {
      method: 'POST', credentials: 'same-origin', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ backchannel: backchannel() }),
    });
    if (!res.ok) throw Object.assign(new Error(openFailure(res.status)), { code: 'open_' + res.status });
    return res.json();
  }

  /** RTCPeerConnection 하나를 열고 "events" 채널이 열릴 때까지 기다린다(SDK의 InteractionWebRTCTransport와 같은 순서). */
  async function connect(c) {
    const pc = new RTCPeerConnection();
    c.pc = pc;
    for (const track of c.mic.getAudioTracks()) pc.addTrack(track, c.mic);
    pc.addTransceiver('video', { direction: 'recvonly' });
    pc.ontrack = (e) => {
      if (e.track.kind !== 'audio') return;
      audioEl.srcObject = e.streams[0] || new MediaStream([e.track]);
      audioEl.play().catch(() => {});
    };
    pc.onconnectionstatechange = () => {
      if (pc === c.pc && pc.connectionState === 'failed') finish('connection_failed');
    };
    const dc = pc.createDataChannel('events');
    c.dc = dc;
    dc.onmessage = (e) => onEvent(c, e.data);
    const opened = new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(Object.assign(new Error('timeout'), { code: 'channel_timeout' })), 30000);
      dc.onopen = () => { clearTimeout(timer); resolve(); };
    });
    const offer = await pc.createOffer();
    await pc.setLocalDescription(offer);
    const res = await fetch(signalingUrl(c.session.interactionId, c.session.authToken), {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ offer_sdp: pc.localDescription.sdp }),
    });
    if (!res.ok) throw Object.assign(new Error('signaling'), { code: 'signaling_' + res.status });
    const answer = await res.json();
    if (!answer.answer_sdp) throw Object.assign(new Error('signaling'), { code: 'no_answer' });
    await pc.setRemoteDescription({ type: 'answer', sdp: answer.answer_sdp });
    await opened;
  }

  function onEvent(c, raw) {
    if (c !== call || typeof raw !== 'string') return;
    let event;
    try { event = JSON.parse(raw); } catch (_) { return; }
    renderCaptions(c.captions.handleEvent(event));
    c.stats.handleEvent(event);
    switch (event.event_type) {
      case 'interaction.requires_reconnection':
        reconnect(c);
        break;
      case 'interaction.completed':
      case 'interaction.cancelled':
        c.completed = true;
        if (c.onCompleted) c.onCompleted();
        else finish(null);
        break;
      case 'error':
        setStatus('연결에 문제가 생겼어요.');
        finish(errorCode(event));
        break;
      default:
        break;
    }
  }

  /** 서버가 연결을 갈아 끼울 때: 마이크는 그대로 두고 같은 대화·같은 열쇠로 새 SDP 교환(문서 재연결 안내). */
  async function reconnect(c) {
    if (c.reconnecting) return;
    c.reconnecting = true;
    const old = c.pc;
    c.pc = null;
    try { old.close(); } catch (_) { /* 닫힘 */ }
    try {
      await connect(c);
    } catch (e) {
      finish(e.code || 'reconnect_failed');
    } finally {
      c.reconnecting = false;
    }
  }

  async function start() {
    button.disabled = true;
    pace.disabled = true;
    setStatus('연결하는 중…');
    captionsEl.replaceChildren();
    const c = { captions: createRollingCaptions(), stats: createTalkStats(), startedAt: 0, camera: false };
    call = c;
    try {
      c.mic = await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
      });
      c.session = await openSession();
      await connect(c);
    } catch (e) {
      const denied = e && (e.name === 'NotAllowedError' || e.name === 'SecurityError');
      setStatus(denied ? '마이크를 허용해 주세요.' : (e.code && e.code.startsWith('open_') ? e.message : '연결하지 못했어요. 잠시 뒤 다시 해 주세요.'));
      await finish(denied ? 'mic_denied' : (e.code || 'start_failed'), true);
      return;
    }
    c.startedAt = Date.now();
    c.tick = setInterval(() => { timerEl.textContent = clockText((Date.now() - c.startedAt) / 1000); }, 500);
    button.textContent = '대화 끝';
    button.classList.add('on');
    button.disabled = false;
    cameraButton.hidden = false;
    setStatus('말씀하세요. 코디가 듣고 있어요.');
  }

  function clockText(seconds) {
    const s = Math.floor(seconds);
    return Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0');
  }

  /** 대화를 끝낸다: 서버에 완료를 알리고 잠깐 확인을 기다린 뒤 모두 닫고 숫자 요약을 보낸다. */
  async function finish(error, keepStatus) {
    const c = call;
    if (!c || c.finishing) return;
    c.finishing = true;
    if (c.dc && c.dc.readyState === 'open' && !c.completed) {
      try { c.dc.send(JSON.stringify({ event_type: 'interaction.complete' })); } catch (_) { /* 이미 닫힘 */ }
      await new Promise((resolve) => { c.onCompleted = resolve; setTimeout(resolve, 3000); });
    }
    call = null;
    stopCamera(c);
    clearInterval(c.tick);
    if (c.pc) try { c.pc.close(); } catch (_) { /* 닫힘 */ }
    if (c.mic) c.mic.getTracks().forEach((t) => t.stop());
    audioEl.srcObject = null;
    const seconds = c.startedAt ? (Date.now() - c.startedAt) / 1000 : 0;
    if (c.session) {
      fetch('/api/dashboard/codi-agent/voice-lab/reports', {
        method: 'POST', credentials: 'same-origin', keepalive: true, headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(reportOf(c.stats.snapshot(), seconds, c.cameraUsed, error)),
      }).catch(() => {});
    }
    button.textContent = '대화 시작';
    button.classList.remove('on');
    button.disabled = false;
    pace.disabled = false;
    cameraButton.hidden = true;
    if (!keepStatus && !error) setStatus('대화를 마쳤어요.');
    else if (!keepStatus) setStatus('대화가 끊겼어요. 다시 시작해 주세요.');
  }

  async function startCamera(c) {
    try {
      c.cam = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'environment', width: { ideal: 640 }, height: { ideal: 360 } },
      });
    } catch (_) {
      setStatus('카메라를 허용해 주세요.');
      return;
    }
    if (c !== call) { c.cam.getTracks().forEach((t) => t.stop()); return; }
    preview.srcObject = c.cam;
    preview.hidden = false;
    preview.play().catch(() => {});
    c.camera = true;
    c.cameraUsed = true;
    cameraButton.textContent = '카메라 끄기';
    const canvas = document.createElement('canvas');
    canvas.width = 640;
    canvas.height = 360;
    // 1초에 1장(문서: 더 빠르면 조용히 버려짐). 통화 중에 켜므로 영상 트랙 대신 데이터 채널로 JPEG를 보낸다(문서 안내).
    c.frames = setInterval(() => sendFrame(c, canvas), 1000);
  }

  function sendFrame(c, canvas) {
    if (!c.dc || c.dc.readyState !== 'open' || preview.readyState < 2) return;
    canvas.getContext('2d').drawImage(preview, 0, 0, canvas.width, canvas.height);
    const max = c.pc && c.pc.sctp && c.pc.sctp.maxMessageSize;
    for (const quality of [0.7, 0.5, 0.35]) {
      const data = canvas.toDataURL('image/jpeg', quality).split(',')[1] || '';
      if (frameFits(data.length, max)) {
        try { c.dc.send(JSON.stringify({ event_type: 'input.video.append', mime_type: 'image/jpeg', data })); } catch (_) { /* 닫힘 */ }
        return;
      }
    }
  }

  /** 끄기: 장면 보내기를 멈추고 카메라를 닫는다(문서: 끄기 사건은 아직 없고, 1초 뒤 음성 요금으로 돌아감). */
  function stopCamera(c) {
    clearInterval(c.frames);
    if (c.cam) c.cam.getTracks().forEach((t) => t.stop());
    c.cam = null;
    c.camera = false;
    preview.srcObject = null;
    preview.hidden = true;
    cameraButton.textContent = '카메라 켜기';
  }

  button.addEventListener('click', () => {
    if (call && call.startedAt) finish(null);
    else if (!call) start();
  });
  cameraButton.addEventListener('click', () => {
    if (!call || !call.startedAt) return;
    if (call.camera) stopCamera(call);
    else startCamera(call);
  });
  window.addEventListener('pagehide', () => { if (call) finish('page_closed', true); });
})(typeof window !== 'undefined' ? window : globalThis);
