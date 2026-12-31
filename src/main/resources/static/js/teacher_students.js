// 학생 초대(/teacher/students, 원장만). 링크는 학원마다 하나이고, 원장이 「받기」를 눌러야 연결된다.
(function () {
  'use strict';
  /** 카톡이나 문자로 보내는 글. 단체방에 올려도 된다. */
  const shareText = (academy, url) => '[' + academy + '] 학생 앱에 초대해요.\n아래 링크를 누르고 로그인한 뒤 연결을 신청해 주세요.\n' + url;
  /** 학생 한 줄: 학교와 학년. 이미 명단에 있는 학생이면 그 학생과 잇는다고 알린다. */
  const about = s => [s.school, s.gradeLabel].filter(Boolean).join(' ');
  const matched = s => (s.match ? '명단에 있는 ' + s.name + ' 학생과 이어요.' : '');
  if (typeof module !== 'undefined' && module.exports) { module.exports = { shareText, about, matched }; return; }

  const $ = id => document.getElementById(id);
  const status = text => { $('tuStatus').hidden = !text; $('tuStatus').textContent = text || ''; };
  let business = null, academy = '', rows = [];
  async function call(method, url) {
    let res;
    try { res = await fetch(url, { method, credentials: 'same-origin' }); }
    catch (e) { throw new Error('인터넷 연결을 확인하고 다시 눌러 주세요.'); }
    if (res.status === 401) { location.href = '/teacher?app=1'; throw new Error('다시 로그인해 주세요.'); }
    if (!res.ok) {
      const got = await res.json().catch(() => null);
      throw Object.assign(new Error((got && got.message) || '잠시 뒤 다시 눌러 주세요. (' + res.status + ')'), { status: res.status });
    }
    return res.json();
  }
  const api = (method, path) => call(method, '/api/tutor/easy/student-links' + path + '?businessId=' + business);
  const make = (tag, cls, text) => { const el = document.createElement(tag); if (cls) el.className = cls; if (text) el.textContent = text; return el; };
  const button = (cls, text, onClick) => { const b = make('button', cls, text); b.type = 'button'; b.addEventListener('click', onClick); return b; };

  function drawLink(link) {
    const box = make('div', 'sl-box ts-box'), btns = make('div', 'sl-btns'), said = make('p', 'sl-state'), text = shareText(academy, link.url);
    said.setAttribute('role', 'status');
    if (navigator.share) btns.append(button('sl-kakao', '카톡·문자로 보내기', () => navigator.share({ text }).catch(e => {
      if (e.name !== 'AbortError') said.textContent = '보내기 창을 열지 못했어요. 「링크 복사」를 눌러 붙여 넣어 주세요.'; })));
    btns.append(button('sl-copy', '링크 복사', async () => {
      try { await navigator.clipboard.writeText(text); said.textContent = '복사했어요. 카톡이나 문자에 붙여 넣으면 끝이에요.'; }
      catch (e) { const field = make('input'); field.readOnly = true; field.value = link.url; field.setAttribute('aria-label', '초대 링크'); said.replaceChildren(field); field.select(); }
    }));
    const qr = make('details', 'sl-qr'); qr.innerHTML = '<summary>옆에 있으면 QR로 열기</summary>' + link.qrSvg; // SVG는 서버가 만든다
    box.append(btns, said, qr);
    $('tuLink').replaceChildren(box);
  }
  function row(s) {
    const li = make('li', 'td-row'), who = make('div', 'td-who');
    const act = async (method) => {
      li.querySelectorAll('button').forEach(b => { b.disabled = true; });
      try { rows = await api(method, '/' + s.linkId); status(''); } catch (e) { status(e.message); }
      draw();
    };
    who.append(make('strong', '', s.name), make('small', '', about(s)));
    li.append(who);
    if (s.joined) {
      who.append(button('na-link', '끊기', () => {
        if (confirm(s.name + ' 학생 연결을 끊을까요? 출결과 수납 기록은 남고, 학생은 앱을 혼자 계속 쓸 수 있어요.')) act('DELETE');
      }));
      return li;
    }
    if (s.match) li.append(make('p', 'td-sum', matched(s)));
    const acts = make('div', 'td-acts');
    acts.append(button('na-btn', '받기', () => act('POST')), button('td-act', '받지 않기', () => {
      if (confirm(s.name + ' 학생의 신청을 받지 않을까요?')) act('DELETE');
    }));
    li.append(acts);
    return li;
  }
  function draw() {
    const waiting = rows.filter(s => !s.joined), joined = rows.filter(s => s.joined);
    $('tuNewTitle').hidden = !waiting.length;
    $('tuListTitle').hidden = !joined.length;
    $('tuListTitle').textContent = '연결된 학생 ' + joined.length + '명';
    $('tuNew').replaceChildren(...waiting.map(row));
    $('tuList').replaceChildren(...joined.map(row));
  }
  const pick = async b => {
    business = b.businessId; academy = b.name;
    const [link, list] = await Promise.all([api('POST', '/invite'), api('GET', '')]);
    rows = list; drawLink(link); draw();
  };
  const refresh = () => { if (!document.hidden && business) api('GET', '').then(list => { rows = list; draw(); }).catch(() => { /* 다음에 다시 읽는다 */ }); };
  (async () => {
    let list;
    try { list = (await call('GET', '/api/tutor/easy/day/businesses')).filter(b => b.owner); }
    catch (e) { if (e.status !== 403) throw e; list = []; }
    if (!list.length) { $('tuNoAcademy').hidden = false; return; }
    $('tuBusiness').hidden = list.length < 2;
    $('tuBusiness').replaceChildren(...list.map(b => new Option(b.name, b.businessId)));
    $('tuBusiness').addEventListener('change', () => pick(list.find(b => b.businessId === Number($('tuBusiness').value))).catch(e => status(e.message)));
    await pick(list[0]);
    $('tuBody').hidden = false;
    document.addEventListener('visibilitychange', refresh);
  })().catch(e => status(e.message));
})();
