// 코디 화상 만남 화면: 동의 → (둘 다 동의하면) 내 마이크 받아쓰기 → 끝내기 → 요약 카드.
(() => {
  const root = document.getElementById('meeting');
  if (!root) return;
  const id = root.dataset.id, token = root.dataset.token;
  const api = `/api/codi/meetings/${encodeURIComponent(id)}`;
  const $ = (sel) => root.querySelector(sel);
  const card = (name, show) => { $(`[data-card="${name}"]`).hidden = !show; };
  const field = (name) => $(`[data-field="${name}"]`);
  const WHO = { HOST: '', GUEST: '', BOTH: '함께' };
  let state = null, mic = null, timer = null;

  const consentText = (v) => v === 'AGREED' ? '동의' : v === 'DECLINED' ? '거부' : '대기';
  const list = (el, items) => { el.replaceChildren(...items.map((t) => Object.assign(document.createElement('li'), { textContent: t }))); };

  function render(m) {
    state = m;
    const done = m.status === 'SUMMARIZED';
    const myConsent = m.myRole === 'HOST' ? m.hostConsent : m.guestConsent;
    card('consent', m.status === 'SCHEDULED');
    $('[data-action="agree"]').hidden = $('[data-action="decline"]').hidden = !!myConsent;
    field('consents').textContent = `${m.hostLabel}: ${consentText(m.hostConsent)} · ${m.guestLabel}: ${consentText(m.guestConsent)}`;
    card('declined', m.status === 'DECLINED');
    card('recording', m.status === 'RECORDING');
    card('summary', done);
    field('note').textContent = m.note || '';
    if (done && m.summary) {
      const s = m.summary;
      WHO.HOST = m.hostLabel; WHO.GUEST = m.guestLabel;
      field('oneLine').textContent = s.oneLine || '';
      list(field('keyPoints'), s.keyPoints || []);
      list(field('decisions'), s.decisions || []);
      list(field('todos'), (s.todos || []).map((t) => `${WHO[t.who] || '함께'}: ${t.task}${t.due ? ` (${t.due})` : ''}`));
      field('nextMeeting').textContent = s.nextMeeting || '정하지 않음';
      field('saved').textContent = m.lessonRecordId ? '학생부 수업 기록에 저장했습니다.' : '이 만남 기록에 저장했습니다.';
    }
    if (m.status !== 'RECORDING') stopMic();
    if (done || m.status === 'DECLINED' || m.status === 'ENDED') clearInterval(timer);
  }

  async function call(url, body) {
    const res = await fetch(url, body ? { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) } : {});
    const text = await res.text();
    let data = {};
    try { data = JSON.parse(text); } catch (_) { data = { message: text }; }
    if (!res.ok) throw new Error(data.message || '잠시 뒤 다시 해 주세요.');
    return data;
  }
  const refresh = () => call(`${api}?t=${encodeURIComponent(token)}`).then(render).catch((e) => { field('note').textContent = e.message; });

  async function startMic() {
    if (mic) return stopMic();
    const proto = location.protocol === 'https:' ? 'wss' : 'ws';
    const ws = new WebSocket(`${proto}://${location.host}/ws/codi-meetings?m=${encodeURIComponent(id)}&t=${encodeURIComponent(token)}`);
    ws.binaryType = 'arraybuffer';
    const stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } });
    const ctx = new AudioContext();
    const source = ctx.createMediaStreamSource(stream);
    const node = ctx.createScriptProcessor(4096, 1, 1);
    node.onaudioprocess = (e) => { if (ws.readyState === 1) ws.send(toPcm16k(e.inputBuffer.getChannelData(0), ctx.sampleRate)); };
    source.connect(node); node.connect(ctx.destination);
    ws.onmessage = (e) => { const li = document.createElement('li'); li.textContent = e.data; field('lines').append(li); li.scrollIntoView({ block: 'nearest' }); };
    ws.onclose = () => stopMic();
    mic = { ws, stream, ctx };
    $('[data-action="mic"]').textContent = '받아쓰기 멈춤';
  }

  function stopMic() {
    if (!mic) return;
    const m = mic; mic = null;
    try { m.ws.close(); } catch (_) {}
    m.stream.getTracks().forEach((t) => t.stop());
    m.ctx.close();
    $('[data-action="mic"]').textContent = '받아쓰기 시작';
  }

  // 마이크 샘플레이트(보통 48kHz) → 16kHz 16bit PCM(AWS Transcribe 형식).
  function toPcm16k(input, rate) {
    const ratio = rate / 16000, length = Math.floor(input.length / ratio), out = new Int16Array(length);
    for (let i = 0; i < length; i++) {
      const s = Math.max(-1, Math.min(1, input[Math.floor(i * ratio)]));
      out[i] = s < 0 ? s * 0x8000 : s * 0x7fff;
    }
    return out.buffer;
  }

  root.addEventListener('click', async (e) => {
    const action = e.target.dataset.action;
    if (!action) return;
    try {
      if (action === 'agree' || action === 'decline') render(await call(`${api}/consent`, { t: token, agree: action === 'agree' }));
      if (action === 'mic') await startMic();
      if (action === 'finish') {
        stopMic();
        field('note').textContent = '요약을 만들고 있어요…';
        render(await call(`${api}/finish`, { t: token }));
      }
    } catch (err) { field('note').textContent = err.message; }
  });

  field('startsAt').textContent = new Date(field('startsAt').textContent).toLocaleString('ko-KR', { dateStyle: 'medium', timeStyle: 'short' });
  refresh();
  timer = setInterval(refresh, 4000);
})();
