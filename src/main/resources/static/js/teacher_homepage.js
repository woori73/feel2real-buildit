// 원장 앱 「홈페이지 만들기」(/teacher/homepage): 말하기 → 미리 보기 → 모양·색·사진·말로 고치기 → 발행.
(function () {
  'use strict';
  const LOOKS = [['NOTE', '공책'], ['POSTER', '포스터'], ['CALM', '책']];
  const COLORS = [['NAVY', '남색', '#1f2a9a'], ['GREEN', '초록', '#14624a'], ['CORAL', '주황', '#b93d26'], ['INK', '검정', '#1d2024']];
  const won = n => Number(n).toLocaleString('ko-KR');

  /** 지금 무엇을 보여야 하는지. */
  function screen(v, again) {
    const writing = !!v.job && v.job.status === 'WRITING', page = !!v.page, form = !writing && !!v.academy && (!page || !!again), done = page && !writing && !again;
    return { noAcademy: !v.academy, writing, form, view: done, publish: done && v.changed, again: done,
      photos: !!v.academy && !writing, address: !v.ownAddress, replace: v.published };
  }
  /** 끝난 일 뒤에 한 줄로 알릴 말. */
  function said(job) {
    if (!job) return '';
    if (job.status === 'FAILED') return '만들지 못했어요. 쓴 포인트는 돌려 드렸어요. 한 번 더 눌러 주세요.';
    return '';
  }
  const cleanAddress = s => String(s || '').toLowerCase().replace(/\s/g, '').replace(/\.feel2real\.co\.kr.*$/, '');
  if (typeof module !== 'undefined' && module.exports) { module.exports = { screen, said, cleanAddress }; return; }

  const $ = id => document.getElementById(id), API = '/api/tutor/easy/homepage';
  let now = null, again = false, timer = null, request = null, shown = '', force = false, busy = false;
  const status = text => { $('hpStatus').hidden = !text; $('hpStatus').textContent = text || ''; if (text) $('hpStatus').scrollIntoView({ block: 'nearest' }); };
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

  function choices(box, rows, name, picked, make) {
    box.replaceChildren(box.querySelector('legend'), ...rows.map(row => {
      const label = el('label'), input = el('input'), face = el('span');
      input.type = 'radio'; input.name = name; input.value = row[0]; input.checked = row[0] === picked; input.setAttribute('aria-label', row[1]);
      make(face, row); input.addEventListener('change', () => run(() => call('/dress', 'POST', { [name]: row[0] })));
      label.append(input, face); return label;
    }));
  }

  function draw(v) {
    clearTimeout(timer);
    const before = now; now = v; force = false;
    const s = screen(v, again);
    $('hpNoAcademy').hidden = !s.noAcademy; $('hpWait').hidden = !s.writing; $('hpForm').hidden = !s.form; $('hpMakeBox').hidden = !s.form; $('hpView').hidden = !s.view;
    $('hpPublish').hidden = !s.publish; $('hpAgain').hidden = !s.again; $('hpPhotosCard').hidden = !s.photos; $('hpAddressBox').hidden = !s.address; $('hpReplace').hidden = !s.replace;
    $('hpPoints').hidden = s.noAcademy || s.writing; $('hpPoints').textContent = '지금 ' + won(v.points) + '포인트 있어요. 모양, 색, 사진을 바꾸고 발행하는 것은 무료예요.';
    $('hpWaitText').textContent = v.job && v.job.kind === 'EDIT' ? '고치고 있어요. 1분쯤 걸려요.' : '홈페이지를 만들고 있어요. 1~2분 걸려요. 앱을 닫아도 계속 만들어요.';
    $('hpMake').textContent = won(v.makePrice) + '포인트로 만들기'; $('hpFixBtn').textContent = won(v.editPrice) + '포인트로 고치기';
    $('hpMake').disabled = $('hpFixBtn').disabled = !v.open;
    if (!v.open) status('지금은 새로 만들 수 없어요.');
    if (before && before.job && before.job.status === 'WRITING' && !s.writing) { status(said(v.job)); if (v.job.status === 'DONE') { $('hpAsk').value = ''; $('hpFix').value = ''; window.scrollTo(0, 0); } }
    if (s.view) {
      $('hpNote').hidden = !(v.job && v.job.status === 'DONE' && v.job.note); $('hpNote').textContent = (v.job && v.job.note) || '';
      const key = JSON.stringify(v.page); if (key !== shown) { shown = key; $('hpFrame').src = '/tutor/academy/preview?r=' + Date.now(); }
      choices($('hpLooks'), LOOKS, 'look', v.page.look, (f, r) => { f.textContent = r[1]; }); choices($('hpColors'), COLORS, 'color', v.page.color, (f, r) => { f.style.background = r[2]; });
      $('hpUndo').hidden = !v.undo;
    }
    if (s.publish && !$('hpAddress').value) $('hpAddress').value = v.address;
    $('hpGo').textContent = '발행하기';
    $('hpDone').hidden = !(s.view && v.published && !v.changed);
    if (v.url) { $('hpUrl').href = v.url; $('hpUrl').textContent = v.url.replace(/^https?:\/\//, '').replace(/\/$/, ''); $('hpShare').hidden = !navigator.share; }
    $('hpPhotos').replaceChildren(...v.photos.map((t, i) => {
      const li = el('li'), img = el('img'), b = el('button'); img.src = '/api/academies/page-photos/' + t; img.alt = (i + 1) + '번째 사진'; b.type = 'button'; b.setAttribute('aria-label', (i + 1) + '번째 사진 빼기');
      b.addEventListener('click', () => run(() => call('/photos/' + t, 'DELETE'))); li.append(img, b); return li;
    }));
    if (s.writing) timer = setTimeout(load, 4000);
  }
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
    for (const id of ['hpAsk', 'hpFix']) $(id).addEventListener('input', () => { request = null; });
    $('hpForm').addEventListener('submit', e => { e.preventDefault(); ask(true, $('hpAsk').value); });
    $('hpEdit').addEventListener('submit', e => { e.preventDefault(); ask(false, $('hpFix').value); });
    $('hpUndo').addEventListener('click', () => run(() => call('/undo', 'POST')));
    $('hpAgain').addEventListener('click', () => { again = true; draw(now); window.scrollTo(0, 0); $('hpAsk').focus(); });
    $('hpFile').addEventListener('change', async () => {
      const files = Array.from($('hpFile').files); if (!files.length) return;
      $('hpFileLabel').textContent = '사진을 넣는 중…';
      await run(async () => { let v; for (const f of files) { const form = new FormData(); form.append('photos', f); v = await call('/photos', 'POST', form); } return v; });
      $('hpFile').value = ''; $('hpFileLabel').textContent = '사진 넣기'; load();
    });
    $('hpGo').addEventListener('click', async () => {
      $('hpAddress').value = cleanAddress($('hpAddress').value);
      if (await run(() => call('/publish', 'POST', { revision: now.revision, address: $('hpAddress').value, force }))) { window.scrollTo(0, 0); $('hpDoneTitle').focus({ preventScroll: true }); }
    });
    $('hpShare').addEventListener('click', () => navigator.share({ title: now.academy, url: now.url }).catch(() => {}));
    load();
  });
})();
