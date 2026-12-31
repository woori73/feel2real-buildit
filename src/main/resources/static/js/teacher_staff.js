// 선생님 초대·권한(/teacher/staff, 원장만). 출결·수납은 처음에 꺼져 있고 원장이 켠다.
(function () {
  'use strict';
  /** 카톡이나 문자로 보내는 글. 링크는 한 사람만 쓴다. */
  const shareText = (academy, name, url) => '[' + academy + '] ' + name + ' 선생님, 학원 코디 앱에 초대해요.\n아래 링크를 누르고 로그인하면 바로 연결돼요. 선생님만 쓰는 링크예요.\n' + url;
  /** 선생님 한 줄: 들어왔는지. */
  const state = s => s.joined ? '함께 쓰는 중' : '아직 안 들어왔어요';
  if (typeof module !== 'undefined' && module.exports) { module.exports = { shareText, state }; return; }

  const $ = id => document.getElementById(id);
  const status = text => { $('tsStatus').hidden = !text; $('tsStatus').textContent = text || ''; };
  let business = null, academy = '', rows = [], link = null;
  async function call(method, url, body) {
    let res;
    try { res = await fetch(url, { method, credentials: 'same-origin', headers: body ? { 'Content-Type': 'application/json' } : {}, body: body ? JSON.stringify(body) : undefined }); }
    catch (e) { throw new Error('인터넷 연결을 확인하고 다시 눌러 주세요.'); }
    if (res.status === 401) { location.href = '/teacher?app=1'; throw new Error('다시 로그인해 주세요.'); }
    if (!res.ok) {
      const got = await res.json().catch(() => null);
      throw Object.assign(new Error((got && got.message) || '잠시 뒤 다시 눌러 주세요. (' + res.status + ')'), { status: res.status });
    }
    return res.json();
  }
  const api = (method, path, body) => call(method, '/api/tutor/easy/staff' + path + '?businessId=' + business, body);
  const make = (tag, cls, text) => { const el = document.createElement(tag); if (cls) el.className = cls; if (text) el.textContent = text; return el; };
  const button = (cls, text, onClick) => { const b = make('button', cls, text); b.type = 'button'; b.addEventListener('click', onClick); return b; };
  async function run(li, work) {
    li.querySelectorAll('button,input').forEach(b => { b.disabled = true; });
    try { await work(); status(''); } catch (e) { status(e.message); }
    draw();
  }
  function linkBox(s) {
    const box = make('div', 'sl-box ts-box'), btns = make('div', 'sl-btns'), said = make('p', 'sl-state'), text = shareText(academy, s.name, link.url);
    said.setAttribute('role', 'status');
    if (navigator.share) btns.append(button('sl-kakao', '카톡·문자로 보내기', () => navigator.share({ text }).catch(e => {
      if (e.name !== 'AbortError') said.textContent = '보내기 창을 열지 못했어요. 「링크 복사」를 눌러 붙여 넣어 주세요.'; })));
    btns.append(button('sl-copy', '링크 복사', async () => {
      try { await navigator.clipboard.writeText(text); said.textContent = '복사했어요. 카톡이나 문자에 붙여 넣으면 끝이에요.'; }
      catch (e) { const field = make('input'); field.readOnly = true; field.value = link.url; field.setAttribute('aria-label', '초대 링크'); said.replaceChildren(field); field.select(); }
    }));
    const qr = make('details', 'sl-qr'); qr.innerHTML = '<summary>옆에 있으면 QR로 열기</summary>' + link.qrSvg; // SVG는 서버가 만든다
    box.append(btns, said, qr);
    return box;
  }
  function row(s) {
    const li = make('li', 'td-row'), who = make('div', 'td-who');
    who.append(make('strong', '', s.name), make('small', '', state(s)));
    const out = button('na-link', s.joined ? '끊기' : '지우기', () => {
      if (confirm(s.joined ? s.name + ' 선생님을 끊을까요? 이 학원 학생과 기록을 더는 볼 수 없어요.' : s.name + ' 선생님 초대를 지울까요? 보낸 링크가 열리지 않아요.')) {
        run(li, async () => { rows = await api('DELETE', '/' + s.staffId); });
      }
    });
    who.append(out); li.append(who);
    for (const [key, label] of [['attendance', '출결'], ['tuition', '수납']]) {
      const line = make('label', 'ts-switch', label), box = make('input');
      box.type = 'checkbox'; box.setAttribute('role', 'switch'); box.checked = s[key];
      box.setAttribute('aria-label', s.name + ' 선생님 ' + label);
      box.addEventListener('change', () => run(li, async () => {
        rows = await api('PUT', '/' + s.staffId + '/rights', { attendance: s.attendance, tuition: s.tuition, [key]: box.checked });
      }));
      line.append(box); li.append(line);
    }
    if (link && link.staffId === s.staffId) li.append(linkBox(s));
    else if (!s.joined) li.append(button('td-act sc-wide', '링크 새로 만들어 보내기', () => run(li, async () => { link = await api('POST', '/' + s.staffId + '/link'); })));
    return li;
  }
  const draw = () => $('tsList').replaceChildren(...rows.map(row));
  const load = async () => { rows = await api('GET', ''); draw(); };
  const pick = b => { business = b.businessId; academy = b.name; link = null; return load(); };
  $('tsForm').addEventListener('submit', async e => {
    e.preventDefault();
    $('tsInvite').disabled = true;
    try { link = await api('POST', '', { name: $('tsName').value }); $('tsName').value = ''; await load(); status(''); $('tsList').lastElementChild.scrollIntoView({ block: 'center' }); }
    catch (err) { status(err.message); }
    $('tsInvite').disabled = false;
  });
  (async () => {
    let list;
    try { list = (await call('GET', '/api/tutor/easy/day/businesses')).filter(b => b.owner); }
    catch (e) { if (e.status !== 403) throw e; list = []; }
    if (!list.length) { $('tsNoAcademy').hidden = false; return; }
    $('tsBusiness').hidden = list.length < 2;
    $('tsBusiness').replaceChildren(...list.map(b => new Option(b.name, b.businessId)));
    $('tsBusiness').addEventListener('change', () => pick(list.find(b => b.businessId === Number($('tsBusiness').value))).catch(e => status(e.message)));
    $('tsBody').hidden = false;
    await pick(list[0]);
  })().catch(e => status(e.message));
})();
