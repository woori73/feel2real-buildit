// 원장 앱 「광고 영상 만들기」(/teacher/ads): 요청 → 대본 → 장면 고치기 → 영상.
(function () {
  'use strict';
  const COLORS = [['BLUE', '파랑', '#2f6bff'], ['GREEN', '초록', '#12946f'], ['CORAL', '주황', '#f2664b'], ['NIGHT', '남색', '#141b2d']];
  const won = n => Number(n).toLocaleString('ko-KR');

  /** 목록 한 줄의 상태. */
  function stateText(r) {
    return { WRITING: '대본 쓰는 중', WRITE_FAILED: '대본을 쓰지 못했어요', DRAFT: '대본', QUEUED: '영상 만드는 중', MAKING: '영상 만드는 중', FAILED: '영상을 만들지 못했어요' }[r.status]
      || (r.changed ? '고친 글이 있어요' : '완성');
  }
  const busy = r => r.status === 'WRITING' || r.status === 'QUEUED' || r.status === 'MAKING';
  /** 맨 아래 단추에 쓸 글. 이미 낸 광고는 다시 만들어도 포인트가 들지 않는다. */
  function makeText(r, price) {
    if (!r.paid) return won(price) + '포인트로 영상 만들기';
    return r.video ? '고친 글로 다시 만들기 (무료)' : '다시 만들기 (무료)';
  }
  /** 장면의 어느 칸을 보일지: [칸, 이름, 가장 긴 글자 수]. */
  function fields(scene) {
    const out = [['big', scene.kind === 'BIG' ? '가운데 큰 글자' : '큰 글자', 60]];
    if (scene.kind === 'LIST' || scene.kind === 'STEPS') for (let i = 0; i < 3; i++) out.push(['item' + i, (i + 1) + '번 줄', 44]);
    out.push(['sub', scene.kind === 'CALL' ? '단추 글' : '작은 글', 60], ['say', '읽어 줄 말', 60]);
    return out;
  }
  const read = (scene, key) => (key.startsWith('item') ? (scene.items || [])[Number(key.slice(4))] : scene[key]) || '';
  /** 화면에 적힌 글로 장면을 새로 만든다. */
  function written(scene, value) {
    const items = [0, 1, 2].map(i => value('item' + i) || '').map(s => s.trim()).filter(Boolean);
    return { kind: scene.kind, big: value('big'), items: scene.kind === 'LIST' || scene.kind === 'STEPS' ? items : [], sub: value('sub'), say: value('say') };
  }
  /** 인스타그램 칸에 보일 글과 단추. 단추가 비면 감춘다. */
  function insta(s) {
    if (!s.username) return [s.reason || '내 인스타그램을 연결하면 이 영상을 바로 올릴 수 있어요. 비즈니스나 크리에이터 계정이어야 해요.', '인스타그램 연결하기'];
    const who = '@' + s.username;
    if (s.status === 'SENDING') return [who + '에 올리는 중이에요. 몇 분 걸려요. 앱을 닫아도 계속 올려요.', ''];
    if (s.status === 'DONE') return [who + '에 올렸어요.', '한 번 더 올리기'];
    if (s.status === 'FAILED') return [s.reason, '다시 올리기'];
    return [who + '에 연결돼 있어요.', '인스타그램에 올리기'];
  }
  if (typeof module !== 'undefined' && module.exports) { module.exports = { stateText, busy, makeText, fields, read, written, insta }; return; }

  const $ = id => document.getElementById(id);
  const API = '/api/tutor/easy/ad-reels', price = Number(document.body.dataset.price);
  let open = null, dirty = false, timer = null, instaTimer = null, linked = null, saving = Promise.resolve(), points = 0, speaks = false;
  const status = text => { $('adStatus').hidden = !text; $('adStatus').textContent = text || ''; if (text) $('adStatus').scrollIntoView({ block: 'nearest' }); };
  async function call(path, method, body) {
    let res;
    try { res = await fetch(API + path, { method: method || 'GET', credentials: 'same-origin', headers: body ? { 'Content-Type': 'application/json' } : {}, body: body && JSON.stringify(body) }); }
    catch (e) { throw new Error('인터넷 연결을 확인하고 다시 눌러 주세요.'); }
    if (res.status === 401) { location.href = '/teacher'; throw new Error('다시 로그인해 주세요.'); }
    if (!res.ok) { const b = await res.json().catch(() => null); throw new Error((b && b.message) || '잠시 뒤 다시 눌러 주세요. (' + res.status + ')'); }
    return res.status === 204 ? null : res.json();
  }
  const el = (tag, text, cls) => { const e = document.createElement(tag); if (text != null) e.textContent = text; if (cls) e.className = cls; return e; };

  async function home() {
    clearTimeout(timer); clearTimeout(instaTimer); open = null;
    const got = await call('');
    points = got.points; speaks = got.voice;
    $('adOne').hidden = true; $('adHome').hidden = false;
    $('adPoints').textContent = '대본은 무료예요. 영상은 ' + won(price) + '포인트, 만든 뒤 글을 고쳐 다시 만드는 것은 무료예요. 지금 ' + won(points) + '포인트 있어요.';
    if (!got.open) status('지금은 새 광고를 만들 수 없어요.');
    $('adWrite').disabled = !got.open;
    const last = got.reels.find(r => r.spec);
    if (last && !$('adAcademy').value) { $('adAcademy').value = last.spec.academy; $('adLegal').value = last.spec.legal; }
    $('adListTitle').hidden = !got.reels.length;
    $('adList').replaceChildren(...got.reels.map(r => {
      const li = el('li'), b = el('button', null, 'sc-person');
      b.type = 'button'; b.append(el('strong', r.ask), el('small', stateText(r)));
      b.addEventListener('click', () => show(r)); li.append(b); return li;
    }));
    if (got.reels.some(busy)) timer = setTimeout(() => home().catch(() => {}), 6000);
  }

  function show(r) {
    clearTimeout(timer); status('');
    const first = !open || open.id !== r.id;
    open = r; dirty = false;
    $('adHome').hidden = true; $('adOne').hidden = false;
    $('adOneTitle').textContent = r.ask;
    const working = busy(r);
    $('adWait').hidden = !working;
    $('adWaitText').textContent = r.status === 'WRITING' ? '대본을 쓰고 있어요. 1분쯤 걸려요.' : '영상을 만들고 있어요. 몇 분 걸릴 수 있어요. 앱을 닫아도 계속 만들어요.';
    $('adDone').hidden = !r.video || working;
    if (r.video && !working) {
      const url = API + '/' + r.id + '/video';
      if (first || !$('adVideo').src.includes(r.version)) $('adVideo').src = url + '?v=' + r.version;
      $('adVideo').poster = API + '/' + r.id + '/scenes/0.jpg?v=' + r.version;
      $('adSave').href = url + '?save=true';
      $('adShare').hidden = !(navigator.canShare && navigator.canShare({ files: [new File([''], 'a.mp4', { type: 'video/mp4' })] }));
      instagram();
    } else { $('adVideo').removeAttribute('src'); $('adInsta').hidden = true; }
    $('adEdit').hidden = working || !r.spec;
    if (r.status === 'WRITE_FAILED') status('대본을 쓰지 못했어요. 처음으로 돌아가 다시 눌러 주세요. 포인트는 쓰지 않았어요.');
    if (r.status === 'FAILED') status(r.paid ? '영상을 다시 만들지 못했어요. 한 번 더 눌러 주세요.' : '영상을 만들지 못했어요. 쓴 포인트는 돌려 드렸어요. 한 번 더 눌러 주세요.');
    if (r.spec && !working) editor(r);
    if (working) timer = setTimeout(again, 4000);
    if (first) { window.scrollTo(0, 0); $('adOneTitle').focus({ preventScroll: true }); }
  }
  async function instagram() {
    clearTimeout(instaTimer);
    const id = open.id;
    let s;
    try { s = await call('/' + id + '/instagram'); } catch (e) { return; }
    if (open && open.id === id) showInsta(s);
  }
  function showInsta(s) {
    linked = s.username;
    $('adInsta').hidden = !s.open;
    const [text, button] = insta(s);
    $('adInstaText').textContent = text;
    $('adInstaGo').hidden = !button; $('adInstaGo').textContent = button;
    $('adInstaSee').hidden = s.status !== 'DONE' || !s.link; if (s.link) $('adInstaSee').href = s.link;
    $('adInstaOff').hidden = !linked || s.status === 'SENDING';
    clearTimeout(instaTimer);
    if (s.status === 'SENDING') instaTimer = setTimeout(instagram, 6000);
  }
  async function again() {
    try { const r = await call('/' + open.id); if (open && open.id === r.id) show(r); }
    catch (e) { timer = setTimeout(again, 8000); }
  }

  const button = () => { $('adMake').textContent = makeText(open, price); $('adMake').parentElement.hidden = open.status === 'DONE' && !open.changed && !dirty; };
  function editor(r) {
    $('adHow').textContent = r.video ? '글을 고치면 다시 만들 수 있어요.' : '그림을 보고 글을 고친 뒤 영상을 만드세요.';
    $('adColors').replaceChildren($('adColors').querySelector('legend') || el('legend', '색'), ...COLORS.map(([id, name, color]) => {
      const label = el('label'), input = el('input'), dot = el('span');
      input.type = 'radio'; input.name = 'color'; input.value = id; input.checked = r.spec.theme === id; input.setAttribute('aria-label', name);
      dot.style.background = color; input.addEventListener('change', save); label.append(input, dot); return label;
    }));
    $('adScenes').replaceChildren(...r.spec.scenes.map((scene, i) => {
      const li = el('li', null, 'na-card'), img = el('img'), form = el('div', null, 'ad-form');
      img.alt = (i + 1) + '번 장면'; img.loading = 'lazy'; img.src = API + '/' + r.id + '/scenes/' + i + '.jpg?v=' + r.version;
      for (const [key, name, max] of fields(scene)) {
        const id = 'adS' + i + key, label = el('label', name), box = el(key === 'big' || key === 'say' ? 'textarea' : 'input');
        label.htmlFor = id; box.id = id; box.maxLength = max; box.value = read(scene, key); if (box.tagName === 'TEXTAREA') box.rows = key === 'say' ? 4 : 2; if (key === 'say') label.className = box.className = 'ad-say';
        box.addEventListener('input', key === 'say' ? touched : () => { touched(); if (speaks) $('adSayHint').hidden = false; }); box.addEventListener('change', save); form.append(label, box);
      }
      li.append(img, form); return li;
    }));
    $('adVoice').hidden = !speaks; $('adSayHint').hidden = true;
    for (const v of document.querySelectorAll('input[name=voice]')) v.checked = v.value === r.spec.voice;
    quiet();
    $('adLast').value = r.spec.legal; $('adCaption').value = r.spec.caption;
    button();
  }
  /** 목소리를 쓰지 않으면 「읽어 줄 말」 칸을 감춘다. */
  const quiet = () => { $('adScenes').classList.toggle('is-quiet', !speaks || $('adVoiceNone').checked); };
  function touched() { if (!dirty) { dirty = true; button(); } }
  /** 칸을 벗어나면 저장하고 그 장면의 그림을 새로 받는다. */
  function save() {
    dirty = true; button();
    const id = open.id;
    saving = saving.catch(() => {}).then(async () => {
      if (!open || open.id !== id) return;
      const spec = { academy: open.spec.academy, theme: document.querySelector('input[name=color]:checked').value, voice: document.querySelector('input[name=voice]:checked').value, legal: $('adLast').value, caption: $('adCaption').value,
        scenes: open.spec.scenes.map((s, i) => written(s, key => { const b = $('adS' + i + key); return b ? b.value : ''; })) };
      const r = await call('/' + id, 'PUT', spec);
      if (!open || open.id !== id) return;
      open = r; status('');
      $('adScenes').querySelectorAll('img').forEach((img, i) => { img.src = API + '/' + id + '/scenes/' + i + '.jpg?v=' + r.version; });
      button();
    });
    saving.catch(e => status(e.message));
    return saving;
  }

  document.addEventListener('DOMContentLoaded', () => {
    $('adBack').addEventListener('click', e => { if (open) { e.preventDefault(); $('adVideo').pause(); saving.catch(() => {}).then(home).catch(x => status(x.message)); } });
    let request = null; // 같은 글로 다시 눌러도 대본은 한 번만 쓴다.
    $('adForm').addEventListener('input', () => { request = null; });
    $('adForm').addEventListener('submit', async e => {
      e.preventDefault();
      if ($('adWrite').disabled) return;
      $('adWrite').disabled = true; status('');
      request = request || (crypto.randomUUID ? crypto.randomUUID() : Date.now() + '-' + Math.random().toString(36).slice(2, 12));
      try { const r = await call('', 'POST', { requestId: request, academy: $('adAcademy').value, legal: $('adLegal').value, ask: $('adAsk').value }); $('adAsk').value = ''; request = null; show(r); }
      catch (x) { status(x.message); }
      finally { $('adWrite').disabled = false; }
    });
    for (const v of document.querySelectorAll('input[name=voice]')) v.addEventListener('change', () => { quiet(); save(); });
    for (const id of ['adLast', 'adCaption']) { $(id).addEventListener('input', touched); $(id).addEventListener('change', save); }
    $('adMake').addEventListener('click', async () => {
      const b = $('adMake');
      if (b.disabled) return;
      b.disabled = true;
      try { if (document.activeElement) document.activeElement.blur(); await saving; show(await call('/' + open.id + '/video', 'POST')); }
      catch (e) { status(e.message); }
      finally { b.disabled = false; }
    });
    $('adCopy').addEventListener('click', async () => {
      try { await navigator.clipboard.writeText($('adCaption').value); $('adCopy').textContent = '복사했어요'; setTimeout(() => { $('adCopy').textContent = '글 복사'; }, 2000); }
      catch (e) { $('adCaption').select(); status('글을 길게 눌러 복사해 주세요.'); }
    });
    $('adShare').addEventListener('click', async () => {
      const b = $('adShare');
      b.disabled = true;
      try {
        const res = await fetch(API + '/' + open.id + '/video', { credentials: 'same-origin' });
        if (!res.ok) throw new Error('영상을 불러오지 못했어요. 다시 눌러 주세요.');
        await navigator.share({ files: [new File([await res.blob()], '학원 광고.mp4', { type: 'video/mp4' })] });
      } catch (e) { if (e.name !== 'AbortError') status(e.name === 'NotAllowedError' ? '한 번 더 눌러 주세요.' : e.message); }
      finally { b.disabled = false; }
    });
    $('adRemove').addEventListener('click', async () => {
      if (!window.confirm('이 광고를 지울까요? 만든 영상도 함께 지워져요.')) return;
      try { await call('/' + open.id, 'DELETE'); await home(); } catch (e) { status(e.message); }
    });
    $('adInstaGo').addEventListener('click', async () => {
      const b = $('adInstaGo');
      if (!linked) { location.href = '/teacher/instagram/connect?reel=' + open.id; return; }
      if (dirty || open.changed) { if (!window.confirm('고친 글은 아직 영상에 들어가지 않았어요. 지금 보이는 영상을 올릴까요?')) return; }
      else if (!window.confirm('@' + linked + ' 인스타그램에 이 영상을 올릴까요? 누구나 볼 수 있어요.')) return;
      b.disabled = true; status('');
      try { await saving.catch(() => {}); showInsta(await call('/' + open.id + '/instagram', 'POST', { caption: $('adCaption').value })); }
      catch (e) { status(e.message); }
      finally { b.disabled = false; }
    });
    $('adInstaOff').addEventListener('click', async () => {
      if (!window.confirm('@' + linked + ' 연결을 끊을까요? 이미 올린 영상은 그대로 있어요.')) return;
      try {
        const res = await fetch('/api/tutor/easy/instagram', { method: 'DELETE', credentials: 'same-origin' });
        if (!res.ok) throw new Error('잠시 뒤 다시 눌러 주세요.');
        await instagram();
      } catch (e) { status(e.message); }
    });
    // 인스타그램에서 허용하고 돌아오면 보던 광고를 다시 연다.
    const back = new URLSearchParams(location.search), came = back.get('instagram');
    if (came) history.replaceState(null, '', '/teacher/ads');
    const first = came && /^\d+$/.test(back.get('reel') || '') ? call('/' + back.get('reel')).then(show) : home();
    first.then(() => { if (came === 'ok') status('인스타그램을 연결했어요. 「인스타그램에 올리기」를 누르세요.'); else if (came) status('인스타그램을 연결하지 못했어요. 비즈니스나 크리에이터 계정인지 보고 다시 눌러 주세요.'); })
      .catch(e => status(e.message));
  });
})();
