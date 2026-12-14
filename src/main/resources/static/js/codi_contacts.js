// 코디 연락처: 휴대폰 주소록 → 번호 정규화·SHA-256 해시(휴대폰 안) → 서버에서 코디 사용자와 맞추기 → 「코디 사용 중」/「초대」 목록.
// 이름·번호 원본은 서버로 보내지 않는다. 정규화 규칙은 서버 CodiContactMatch.normalize와 같다.
(() => {
  const MATCH_API = '/api/dashboard/codi-agent/contacts/match';
  const DISCOVERABLE_API = '/api/dashboard/codi-agent/contacts/discoverable';
  const MAX = 3000;
  const inviteText = '학원 일을 말로 맡기는 AI 비서 「코디」를 같이 써 봐요. 출결·채점·수강료·학부모 안내를 대신 정리해 줘요.';
  // 나만의 초대 링크(/i/{code}). 못 받으면 기본 소개 화면 주소를 쓴다.
  let personalLink = null;
  fetch('/api/dashboard/codi-agent/invite', { credentials: 'same-origin' })
    .then(r => (r.ok ? r.json() : null)).then(v => { if (v?.path) personalLink = location.origin + v.path; }).catch(() => {});
  const inviteLink = () => personalLink || location.origin + '/?from=codi-invite';

  function normalize(raw) {
    let digits = String(raw || '').replace(/[^0-9]/g, '');
    if (digits.startsWith('82')) digits = '0' + digits.slice(2);
    return /^01[016789][0-9]{7,8}$/.test(digits) ? digits : null;
  }
  async function sha256(text) {
    const bytes = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text)));
    return Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
  }
  // 같은 번호가 여러 연락처에 있으면 한 번만 보낸다. 연락처 하나에 번호가 여러 개면 그중 하나라도 맞으면 「사용 중」.
  async function prepare(contacts) {
    const people = [];
    for (const contact of contacts) {
      const phones = [...new Set((contact.phones || []).map(normalize).filter(Boolean))];
      if (!phones.length) continue;
      people.push({ name: String(contact.name || '').trim() || phones[0], phones, hashes: await Promise.all(phones.map(sha256)) });
    }
    return people;
  }

  async function readContacts() {
    const plugin = window.Capacitor?.Plugins?.CodiContacts;
    if (plugin) return (await plugin.list()).contacts || [];
    if (navigator.contacts?.select) {
      const picked = await navigator.contacts.select(['name', 'tel'], { multiple: true });
      return picked.map(p => ({ name: (p.name || [])[0] || '', phones: p.tel || [] }));
    }
    throw Object.assign(new Error('unsupported'), { code: 'unsupported' });
  }

  async function match(hashes) {
    const matched = new Set();
    for (let i = 0; i < hashes.length; i += MAX) {
      const response = await fetch(MATCH_API, { method: 'POST', credentials: 'same-origin', cache: 'no-store',
        headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ hashes: hashes.slice(i, i + MAX) }) });
      if (response.status === 401) { location.replace('/?login=required&returnUrl=%2Fcodi%2Fcontacts'); return matched; }
      if (!response.ok) throw Object.assign(new Error('match'), { status: response.status });
      for (const hash of (await response.json()).matched || []) matched.add(hash);
    }
    return matched;
  }

  function kakaoInvite(say) {
    const key = document.body.dataset.kakaoKey, link = inviteLink();
    try {
      if (!key || !window.Kakao) throw new Error();
      if (!window.Kakao.isInitialized()) window.Kakao.init(key);
      window.Kakao.Share.sendDefault({ objectType: 'text', text: inviteText, link: { mobileWebUrl: link, webUrl: link }, buttonTitle: '코디 보러 가기' });
      say('카카오톡에서 초대할 친구를 고르세요. 여러 명을 함께 고를 수 있어요.');
    } catch (_) {
      say('카카오톡을 열지 못했어요. 사람마다 「문자 초대」를 눌러 보내 주세요.');
    }
  }
  const smsHref = phone => 'sms:' + phone + '?body=' + encodeURIComponent(inviteText + '\n' + inviteLink());

  function row(person, using) {
    const item = document.createElement('li');
    item.dataset.name = person.name;
    const name = document.createElement('span'); name.className = 'cc-name'; name.textContent = person.name;
    item.append(name);
    if (using) {
      const badge = document.createElement('span'); badge.className = 'cc-badge'; badge.textContent = '코디 사용 중';
      item.append(badge);
    } else {
      const invite = document.createElement('a'); invite.className = 'cc-invite'; invite.href = smsHref(person.phones[0]);
      invite.textContent = '문자 초대'; invite.setAttribute('aria-label', person.name + '님에게 문자로 초대');
      item.append(invite);
    }
    return item;
  }

  function api() {
    const $ = id => document.getElementById(id);
    const say = text => { $('ccStatus').textContent = text; };
    let people = [];

    function render(matched) {
      const using = people.filter(p => p.hashes.some(h => matched.has(h)));
      const others = people.filter(p => !using.includes(p));
      $('ccUsing').replaceChildren(...using.map(p => row(p, true)));
      $('ccOthers').replaceChildren(...others.map(p => row(p, false)));
      $('ccUsingCount').textContent = using.length;
      $('ccOthersCount').textContent = others.length;
      $('ccLists').hidden = false;
    }

    async function load() {
      $('ccLoad').disabled = true;
      say('연락처를 불러오는 중이에요…');
      try {
        people = await prepare(await readContacts());
        if (!people.length) { say('휴대폰 번호가 있는 연락처가 없어요.'); return; }
        say('코디를 쓰는 분을 찾는 중이에요…');
        const matched = await match([...new Set(people.flatMap(p => p.hashes))]);
        render(matched);
        $('ccConsent').hidden = true;
        say('연락처 ' + people.length + '명 중 코디 사용 중 ' + $('ccUsingCount').textContent + '명');
      } catch (error) {
        if (error.code === 'unsupported') say('연락처는 코디 앱(안드로이드)에서 불러올 수 있어요.');
        else if (error.code === 'denied' || /권한/.test(error.message)) say('연락처 권한을 허용하지 않아 불러오지 못했어요. 휴대폰 설정에서 바꿀 수 있어요.');
        else if (error.status === 429) say('잠시 뒤에 다시 시도해 주세요.');
        else if (error.status === 503) say(closedText());
        else say('연락처를 맞춰 보지 못했어요. 다시 시도해 주세요.');
      } finally {
        $('ccLoad').disabled = false;
      }
    }

    // 처리방침 시행일 전에는 서버가 맞추기를 열지 않는다(서버 설정 codi.contacts.match-from).
    const closedText = () => '연락처 맞추기는 ' + (document.body.dataset.matchFrom || '처리방침 시행일') + '부터 쓸 수 있어요.';
    if (document.body.dataset.matchOpen === 'false') { $('ccLoad').disabled = true; say(closedText()); }

    async function setDiscoverable(box) {
      const wanted = box.checked;
      box.disabled = true;
      try {
        const response = await fetch(DISCOVERABLE_API, { method: 'POST', credentials: 'same-origin', cache: 'no-store',
          headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ enabled: wanted }) });
        if (!response.ok) throw new Error('discoverable');
        box.checked = Boolean((await response.json()).discoverable);
        say(box.checked ? '이제 내 번호를 저장한 원장·강사가 연락처에서 나를 찾을 수 있어요.' : '연락처로 나를 찾을 수 없게 껐어요.');
      } catch (_) {
        box.checked = !wanted;
        say('설정을 바꾸지 못했어요. 다시 시도해 주세요.');
      } finally {
        box.disabled = false;
      }
    }

    $('ccLoad').addEventListener('click', () => { if (document.body.dataset.matchOpen !== 'false') void load(); });
    $('ccDiscoverable').addEventListener('change', event => void setDiscoverable(event.target));
    $('ccKakao').addEventListener('click', () => kakaoInvite(say));
    $('ccSearch').addEventListener('input', event => {
      const query = event.target.value.trim();
      for (const item of document.querySelectorAll('.cc-list li')) item.hidden = Boolean(query) && !item.dataset.name.includes(query);
    });
  }

  window.codiContacts = { normalize, sha256, prepare };
  if (document.getElementById('codiContacts')) api();
})();
