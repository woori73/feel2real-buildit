// 원장 앱 「홈페이지 만들기」(/teacher/homepage): 말하기 → 미리 보기 → 코디에게 시켜 고치기 → 발행.
(function () {
  'use strict';
  const LOOKS = [['NOTE', '공책'], ['POSTER', '포스터'], ['CALM', '책']];
  const COLORS = [['NAVY', '남색', '#1f2a9a'], ['GREEN', '초록', '#14624a'], ['CORAL', '주황', '#b93d26'], ['INK', '검정', '#1d2024']];
  const won = n => Number(n).toLocaleString('ko-KR');

  /** 지금 무엇을 보여야 하는지. */
  function screen(v, again) {
    const busy = !!v.job && v.job.status === 'WRITING', page = !!v.page, fixing = busy && page && v.job.kind === 'EDIT', writing = busy && !fixing;
    const form = !busy && !!v.academy && (!page || !!again), done = page && !busy && !again;
    return { noAcademy: !v.academy, writing, fixing, form, view: done || fixing, publish: done && v.changed, again: done,
      photos: !!v.academy && !busy, address: !v.ownAddress, replace: v.published };
  }
  /** 끝난 일 뒤에 한 줄로 알릴 말. */
  function said(job) {
    if (!job) return '';
    if (job.status === 'FAILED') return (job.kind === 'EDIT' ? '고치지' : '만들지') + ' 못했어요. 쓴 포인트는 돌려 드렸어요. 한 번 더 눌러 주세요.';
    return '';
  }
  /** 코디가 지금 할 말. sent는 원장이 방금 시킨 말. */
  function codiSays(v, sent) {
    const job = v.job;
    if (job && job.status === 'WRITING') return (sent ? '「' + (sent.length > 40 ? sent.slice(0, 40) + '…' : sent) + '」 ' : '') + '고치고 있어요.';
    return said(job) || (job && job.status === 'DONE' && job.note) || '바꾸고 싶은 것을 말해 주세요. 바로 고칠게요.';
  }
  /** 글을 새로 쓰지 않아도 되는 말은 무료로 바로 한다. 그 밖의 말은 null. */
  function order(text) {
    const t = String(text || '').trim().replace(/[.!~]+$/, ''), end = '(?:으로|로)\\s*(?:바꿔|고쳐|해)\\s*(?:줘|주세요|줘요)?$';
    if (/^(?:방금\s*(?:고친|한|바꾼)\s*(?:거|것)\s*)?(?:되돌려|취소해)\s*(?:줘|주세요|줘요)?$/.test(t)) return { undo: true };
    if (/^(?:홈페이지\s*)?(?:발행|공개)\s*(?:해|하기)?\s*(?:줘|주세요|줘요)?$/.test(t)) return { publish: true };
    const pick = (rows, kind) => rows.find(r => new RegExp('^(?:(?:모양|스타일|색|색깔|색상)(?:을|를|은)?\\s*)?' + r[1] + '\\s*' + kind + '\\s*' + end).test(t));
    const look = pick(LOOKS, '(?:모양|스타일)?'), color = pick(COLORS, '(?:색|색깔|색상)?');
    return look ? { look: look[0], name: look[1] + ' 모양' } : color ? { color: color[0], name: color[1] } : null;
  }
  const cleanAddress = s => String(s || '').toLowerCase().replace(/\s/g, '').replace(/\.feel2real\.co\.kr.*$/, '');
  /** 고치기 전에 없던 첫 조각의 차례. 새 조각이 없거나 견줄 것이 없으면 -1. */
  const freshAt = (before, after) => (before.length ? after.findIndex(t => t && !before.includes(t)) : -1);
  if (typeof module !== 'undefined' && module.exports) { module.exports = { screen, said, cleanAddress, codiSays, order, freshAt }; return; }

  const $ = id => document.getElementById(id), API = '/api/tutor/easy/homepage';
  let now = null, again = false, timer = null, request = null, shown = '', force = false, busy = false, sent = '';
  /** 코디의 말과 얼굴. */
  const say = (text, face) => { $('hpSay').textContent = text; const src = '/img/agents/codi/' + (face || 'idle') + '.webp'; if (!$('hpFace').src.endsWith(src)) $('hpFace').src = src; };
  const status = text => {
    if (!$('hpCodi').hidden) { $('hpStatus').hidden = true; if (text) say(text, 'error'); return; } $('hpStatus').hidden = !text; $('hpStatus').textContent = text || ''; if (text) $('hpStatus').scrollIntoView({ block: 'nearest' });
  };
  const el = (tag, text, cls) => { const e = document.createElement(tag); if (text != null) e.textContent = text; if (cls) e.className = cls; return e; };
  const newId = () => (crypto.randomUUID ? crypto.randomUUID() : Date.now() + '-' + Math.random().toString(36).slice(2, 12));

  async function call(path, method, body) {
    let res;
    const form = body instanceof FormData;
    try { res = await fetch(API + path, { method: method || 'GET', credentials: 'same-origin', headers: body && !form ? { 'Content-Type': 'application/json' } : {}, body: body && (form ? body : JSON.stringify(body)) }); }
    catch (e) { throw new Error('인터넷 연결을 확인하고 다시 눌러 주세요.'); }
    if (res.status === 401) { location.href = '/teacher'; throw new Error('다시 로그인해 주세요.'); }
    if (!res.ok) { const b = await res.json().catch(() => null), e = new Error((b && b.message) || '잠시 뒤 다시 눌러 주세요. (' + res.status + ')'); e.code = b && b.code; throw e; }
    return res.json();
  }

  const dress = async (what, name) => { if (await run(() => call('/dress', 'POST', what))) say(name + withRo(name) + ' 바꿨어요.', 'result'); };
  const withRo = w => { const last = (w.charCodeAt(w.length - 1) - 0xac00) % 28; return last && last !== 8 ? '으로' : '로'; };

  function choices(box, rows, name, picked, fixing, make) {
    box.replaceChildren(box.querySelector('legend'), ...rows.map(row => {
      const label = el('label'), input = el('input'), face = el('span');
      input.type = 'radio'; input.name = name; input.value = row[0]; input.checked = row[0] === picked; input.setAttribute('aria-label', row[1]);
      make(face, row); input.disabled = fixing; input.addEventListener('change', () => dress({ [name]: row[0] }, row[1]));
      label.append(input, face); return label;
    }));
  }

  /** 미리 보기 안의 글 조각들. 미리 보기는 우리 주소라서 읽을 수 있다. */
  const pieces = () => { try { return Array.from($('hpFrame').contentDocument.querySelectorAll('.pg h1, .pg h2, .pg-hero p, .pg main li, .pg main dl > div, .pg main details, .pg-teacher p, .pg-foot p')); } catch (e) { return []; } };
  /** 고친 뒤 새로 그린 미리 보기에서 바뀐 곳으로 데려가 잠깐 표시한다. */
  function reveal(before) {
    let left = 40; const key = shown, old = $('hpFrame').contentDocument;
    const look = () => {
      if (key !== shown || !left--) return;
      const doc = $('hpFrame').contentDocument, now = doc === old ? [] : pieces();
      if (!now.length) { setTimeout(look, 150); return; }
      const piece = now[freshAt(before, now.map(e => e.textContent))]; if (!piece) return;
      if (piece.tagName === 'DETAILS') piece.open = true;
      const win = $('hpFrame').contentWindow, box = piece.getBoundingClientRect();
      win.scrollTo({ top: win.scrollY + box.top - Math.max(16, (win.innerHeight - 80 - box.height) / 2), behavior: 'instant' });
      piece.style.outline = '3px solid #f59e0b'; piece.style.outlineOffset = '6px'; setTimeout(() => { piece.style.outline = ''; }, 4000);
    };
    look();
  }

  function draw(v) {
    clearTimeout(timer);
    const before = now; now = v; force = false;
    const s = screen(v, again);
    $('hpNoAcademy').hidden = !s.noAcademy; $('hpWait').hidden = !s.writing; $('hpForm').hidden = !s.form; $('hpMakeBox').hidden = !s.form; $('hpView').hidden = !s.view;
    $('hpPublish').hidden = !s.publish; $('hpAgain').hidden = !s.again; $('hpPhotosCard').hidden = !s.photos; $('hpAddressBox').hidden = !s.address; $('hpReplace').hidden = !s.replace;
    $('hpPoints').hidden = s.noAcademy || s.writing; $('hpPoints').textContent = '지금 ' + won(v.points) + '포인트 있어요. 모양, 색, 사진을 바꾸고 발행하는 것은 무료예요.';
    $('hpWaitText').textContent = '홈페이지를 만들고 있어요. 앱을 닫아도 계속 만들어요.';
    $('hpCodi').hidden = !s.view; document.body.classList.toggle('has-codi', s.view); $('hpTopGo').hidden = !s.publish;
    $('hpMake').textContent = won(v.makePrice) + '포인트로 만들기'; $('hpPrice').textContent = '글 고치기 ' + won(v.editPrice) + '포인트 · 모양과 색은 무료 · ' + won(v.points) + '포인트 남음';
    $('hpMake').disabled = !v.open; $('hpFixBtn').disabled = $('hpMic').disabled = !v.open || s.fixing; $('hpFix').readOnly = s.fixing;
    if (!v.open) status('지금은 새로 만들 수 없어요.');
    if (before && before.job && before.job.status === 'WRITING' && !s.writing && !s.fixing) { if (!s.view) status(said(v.job)); if (v.job.status === 'DONE') { $('hpAsk').value = ''; $('hpFix').value = ''; grow(); window.scrollTo(0, 0); } }
    if (s.view) {
      say(codiSays(v, sent), s.fixing ? 'write' : said(v.job) ? 'error' : v.job && v.job.status === 'DONE' && v.job.note ? 'result' : 'idle'); if (!s.fixing) sent = '';
      const key = JSON.stringify(v.page); if (key !== shown) { const old = shown ? pieces().map(e => e.textContent) : []; shown = key; $('hpFrame').src = '/tutor/academy/preview?r=' + Date.now(); if (old.length) reveal(old); }
      choices($('hpLooks'), LOOKS, 'look', v.page.look, s.fixing, (f, r) => { f.textContent = r[1]; }); choices($('hpColors'), COLORS, 'color', v.page.color, s.fixing, (f, r) => { f.style.background = r[2]; });
      $('hpUndo').hidden = !v.undo || s.fixing;
    }
    if (s.publish && !$('hpAddress').value) $('hpAddress').value = v.address;
    $('hpGo').textContent = '발행하기';
    $('hpDone').hidden = !(s.view && v.published && !v.changed);
    if (v.url) { $('hpUrl').href = v.url; $('hpUrl').textContent = v.url.replace(/^https?:\/\//, '').replace(/\/$/, ''); $('hpShare').hidden = !navigator.share; }
    $('hpPhotos').replaceChildren(...v.photos.map((t, i) => {
      const li = el('li'), img = el('img'), b = el('button'); img.src = '/api/academies/page-photos/' + t; img.alt = (i + 1) + '번째 사진'; b.type = 'button'; b.setAttribute('aria-label', (i + 1) + '번째 사진 빼기');
      b.addEventListener('click', () => run(() => call('/photos/' + t, 'DELETE'))); li.append(img, b); return li;
    }));
    if (s.writing || s.fixing) timer = setTimeout(load, 2000);
  }
  /** 적은 만큼 칸이 커진다(다섯 줄까지). */
  const grow = () => { const b = $('hpFix'); b.style.height = 'auto'; b.style.height = Math.min(b.scrollHeight + 2, 150) + 'px'; };
  async function load() {
    try { draw(await call('')); } catch (e) { status(e.message); timer = setTimeout(load, 8000); }
  }
  /** 단추 하나를 끝낼 때까지 다른 단추를 받지 않는다. */
  async function run(job) {
    if (busy) return false;
    busy = true; status('');
    try { draw(await job()); return true; }
    catch (e) { status(e.message); if (e.code === 'LIVE_CHANGED') { force = true; $('hpGo').textContent = '그대로 발행하기'; } else if (now) { const f = force; draw(now); force = f; status(e.message); } return false; }
    finally { busy = false; }
  }
  const ask = (fresh, text) => { request = request || newId(); return run(async () => { const v = await call('', 'POST', { requestId: request, fresh, ask: text }); request = null; again = false; return v; }); };

  document.addEventListener('DOMContentLoaded', () => {
    const publish = async () => {
      $('hpAddress').value = cleanAddress($('hpAddress').value);
      if (await run(() => call('/publish', 'POST', { revision: now.revision, address: $('hpAddress').value, force }))) { say('발행했어요. 이제 누구나 볼 수 있어요.', 'result'); window.scrollTo(0, 0); $('hpDoneTitle').focus({ preventScroll: true }); }
    };
    const undo = async () => { if (await run(() => call('/undo', 'POST'))) say('되돌렸어요.', 'result'); };
    /** 발행은 주소를 보고 단추를 누르게 한다. */
    const toPublish = () => { if ($('hpPublish').hidden) { say('바꾼 것이 없어서 발행할 것이 없어요.'); return; } $('hpPublish').scrollIntoView({ block: 'center' }); say('주소를 확인하고 「발행하기」를 눌러 주세요.'); };
    const dictate = async blob => {
      const res = await fetch('/api/codi/dictation', { method: 'POST', credentials: 'same-origin', headers: { 'Content-Type': blob.type }, body: blob });
      if (!res.ok) throw new Error('말을 글로 바꾸지 못했어요. 다시 눌러 주세요.');
      return res.json();
    };
    const words = { listening: '듣고 있어요. 다 말했으면 마이크를 한 번 더 눌러 주세요.', writing: '글로 바꾸고 있어요…', again: '마이크를 한 번 더 눌러 주세요.', error: code => code === 'denied' || code === 'not-allowed' ? '마이크를 허용해 주세요. 글로 적어도 돼요.' : '잘 못 들었어요. 다시 눌러 말해 주세요.' };
    const hint = text => { $('hpAskHint').hidden = !text; $('hpAskHint').textContent = text || ''; };
    for (const [button, box, tell] of [['hpMic', 'hpFix', t => { if (t) say(t, 'input'); else say('적은 것을 보고 보내기를 눌러 주세요.'); }], ['hpAskMic', 'hpAsk', hint]]) {
      const mic = window.StudentCodi.mic(tell, dictate, words); $(button).hidden = !mic.usable;
      $(button).addEventListener('click', () => mic.listen($(button), $(box), t => { $(box).value = ($(box).value + ' ' + t).trim(); $(box).dispatchEvent(new Event('input')); }));
    }
    $('hpFix').addEventListener('input', grow);
    // 코디 말이 길어져도 맨 아래 단추를 가리지 않게 그 높이만큼 비워 둔다.
    if (window.ResizeObserver) new ResizeObserver(() => document.body.style.setProperty('--codi', $('hpCodi').offsetHeight + 24 + 'px')).observe($('hpCodi'));
    $('hpFix').addEventListener('keydown', e => { if (e.key === 'Enter' && !e.shiftKey && !e.isComposing && matchMedia('(pointer: fine)').matches) { e.preventDefault(); $('hpCodi').requestSubmit(); } });
    $('hpTopGo').addEventListener('click', toPublish);
    for (const id of ['hpAsk', 'hpFix']) $(id).addEventListener('input', () => { request = null; });
    $('hpForm').addEventListener('submit', e => { e.preventDefault(); ask(true, $('hpAsk').value); });
    $('hpCodi').addEventListener('submit', e => {
      e.preventDefault();
      const text = $('hpFix').value.trim(), free = order(text);
      if (!text || busy || $('hpFixBtn').disabled) return;
      if (!free) { sent = text; ask(false, text); return; }
      $('hpFix').value = ''; grow();
      if (free.undo) { if (now.undo) undo(); else say('되돌릴 것이 없어요.'); } else if (free.publish) toPublish(); else dress(free.look ? { look: free.look } : { color: free.color }, free.name);
    });
    $('hpUndo').addEventListener('click', undo);
    $('hpAgain').addEventListener('click', () => { again = true; draw(now); window.scrollTo(0, 0); $('hpAsk').focus(); });
    $('hpFile').addEventListener('change', async () => {
      const files = Array.from($('hpFile').files); if (!files.length) return;
      $('hpFileLabel').textContent = '사진을 넣는 중…';
      await run(async () => { let v; for (const f of files) { const form = new FormData(); form.append('photos', f); v = await call('/photos', 'POST', form); } return v; });
      $('hpFile').value = ''; $('hpFileLabel').textContent = '사진 넣기'; load();
    });
    $('hpGo').addEventListener('click', publish);
    $('hpShare').addEventListener('click', () => navigator.share({ title: now.academy, url: now.url }).catch(() => {}));
    load();
  });
})();
