(function () {
  'use strict';
  // 받아쓰기 비교 시험(/codi/voice-lab/stt, 원장 2026-12-18). 말 한 번을 녹음해(최대 1분) 서버에 한 번 보내면
  // 서버가 여러 받아쓰기 엔진에 동시에 보내고, 엔진마다 글·걸린 초를 돌려준다. 원장이 가장 정확한 것을 고른다.
  const API = '/api/dashboard/codi-agent/voice-lab/stt';
  const MAX_MS = 60 * 1000;
  const TYPES = ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4', 'audio/ogg;codecs=opus'];

  /** 이 브라우저가 녹음할 수 있는 첫 형식(없으면 빈 값 = 브라우저 기본). */
  function recorderType(Recorder) {
    return TYPES.find(type => Recorder?.isTypeSupported?.(type)) || '';
  }

  /** 「0:07 / 1:00」 */
  function clock(ms) {
    const s = Math.max(0, Math.min(MAX_MS, ms)) / 1000 | 0;
    return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')} / 1:00`;
  }

  /** 서버 결과를 화면용으로: 받아쓴 엔진(ok·error)은 카드, 열쇠 없는 엔진(skipped)은 아래 한 줄. */
  function splitResults(results) {
    const list = Array.isArray(results) ? results : [];
    return {
      cards: list.filter(r => r && r.status !== 'skipped'),
      skipped: list.filter(r => r && r.status === 'skipped').map(r => r.engine),
    };
  }

  /** 카드 한 장의 글: 성공이면 받아쓴 글(비었으면 안내), 실패면 짧은 사유. */
  function cardText(result) {
    if (result.status === 'ok') return result.text ? result.text : '(받아쓴 글이 없어요)';
    return `받아쓰지 못했어요 (${result.error || '알 수 없음'})`;
  }

  /** 「이게 제일 정확해요」 본문: 엔진 id·초·글자 수·후보 수만(글은 보내지 않는다). */
  function voteBody(result, candidates) {
    return { engine: result.engine, seconds: result.seconds ?? 0, chars: (result.text || '').length, candidates };
  }

  /** 응답 실패 문구. */
  function failure(status) {
    if (status === 403) return '이 시험은 학원 원장만 쓸 수 있어요.';
    if (status === 413) return '녹음이 너무 길어요. 1분 안으로 말씀해 주세요.';
    if (status === 415) return '이 휴대폰의 녹음 형식은 아직 받지 못해요.';
    return '받아쓰기 비교에 실패했어요. 다시 해 주세요.';
  }

  if (typeof module !== 'undefined' && module.exports) {
    module.exports = { recorderType, clock, splitResults, cardText, voteBody, failure, MAX_MS };
    return;
  }

  const root = document.getElementById('sttLab');
  const button = document.getElementById('recordButton');
  if (!root || !button) return;
  const timer = document.getElementById('recordTimer');
  const status = document.getElementById('recordStatus');
  const results = document.getElementById('results');
  let rec = null;

  function say(text) { status.textContent = text; }

  async function start() {
    if (!navigator.mediaDevices?.getUserMedia || !window.MediaRecorder) { say('이 화면에서는 녹음을 쓸 수 없어요.'); return; }
    let stream;
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } });
    } catch (e) {
      say('마이크 권한을 허용해 주세요.');
      return;
    }
    const type = recorderType(window.MediaRecorder);
    const recorder = new MediaRecorder(stream, type ? { mimeType: type } : undefined);
    const chunks = [];
    const began = Date.now();
    rec = { recorder, stream, chunks, tick: setInterval(() => {
      const ms = Date.now() - began;
      timer.textContent = clock(ms);
      if (ms >= MAX_MS) stop();
    }, 250) };
    recorder.ondataavailable = event => { if (event.data && event.data.size) chunks.push(event.data); };
    recorder.onstop = () => send(new Blob(chunks, { type: recorder.mimeType || chunks[0]?.type || 'audio/webm' }));
    recorder.start(1000);
    results.textContent = '';
    button.textContent = '녹음 끝';
    button.classList.add('on');
    say('듣고 있어요. 다 말하면 「녹음 끝」을 누르세요.');
  }

  function stop() {
    if (!rec) return;
    const { recorder, stream, tick } = rec;
    rec = null;
    clearInterval(tick);
    if (recorder.state !== 'inactive') recorder.stop();
    stream.getTracks().forEach(track => track.stop());
    button.classList.remove('on');
    button.textContent = '녹음 시작';
  }

  async function send(blob) {
    if (!blob.size) { say('녹음된 소리가 없어요. 다시 해 주세요.'); return; }
    button.disabled = true;
    say('엔진들이 동시에 받아쓰는 중이에요…');
    try {
      const res = await fetch(API, { method: 'POST', credentials: 'same-origin', cache: 'no-store',
        headers: { 'Content-Type': blob.type || 'audio/webm' }, body: blob });
      if (!res.ok) { say(failure(res.status)); return; }
      show(await res.json());
      say('가장 정확한 것을 하나 골라 주세요.');
    } catch (e) {
      say(failure(0));
    } finally {
      button.disabled = false;
    }
  }

  function show(list) {
    const { cards, skipped } = splitResults(list);
    results.textContent = '';
    for (const r of cards) {
      const card = document.createElement('article');
      card.className = 'result';
      const head = document.createElement('header');
      const name = document.createElement('h2');
      name.textContent = r.label;
      const secs = document.createElement('span');
      secs.className = 'secs';
      secs.textContent = r.seconds != null ? `${r.seconds.toFixed(1)}초` : '';
      head.append(name, secs);
      const said = document.createElement('p');
      said.className = 'said' + (r.status === 'ok' ? '' : ' fail');
      said.textContent = cardText(r);
      card.append(head, said);
      if (r.status === 'ok') {
        const vote = document.createElement('button');
        vote.type = 'button';
        vote.className = 'vote';
        vote.textContent = '이게 제일 정확해요';
        vote.addEventListener('click', () => pick(card, r, cards.length));
        card.append(vote);
      }
      const more = document.createElement('details');
      const summary = document.createElement('summary');
      summary.textContent = '어떤 엔진인가요?';
      more.append(summary, document.createTextNode(`${r.engine} · ${r.model}`));
      card.append(more);
      results.append(card);
    }
    if (skipped.length) {
      const note = document.createElement('p');
      note.className = 'skipped';
      note.textContent = `열쇠가 없어 빠진 엔진: ${skipped.join(', ')}`;
      results.append(note);
    }
  }

  async function pick(card, result, candidates) {
    results.querySelectorAll('.vote').forEach(b => { b.disabled = true; });
    card.classList.add('picked');
    try {
      const res = await fetch(API + '/votes', { method: 'POST', credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(voteBody(result, candidates)) });
      say(res.ok ? '기록했어요. 고맙습니다! 다른 말로 한 번 더 해 보셔도 좋아요.' : '기록하지 못했어요.');
    } catch (e) {
      say('기록하지 못했어요.');
    }
  }

  button.addEventListener('click', () => (rec ? stop() : start()));
})();
