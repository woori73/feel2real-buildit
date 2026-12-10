// 코디 연락처: 휴대폰 주소록 전체(이름·번호)를 휴대폰 화면에만 보여 주고, 「코디 사용 중」만 서버와 맞춘다.
// 맞출 때는 번호를 휴대폰 안에서 SHA-256 해시로 바꿔 그 값만 보낸다(서버는 맞춘 뒤 버린다). 이름·번호 원본·목록은 서버·로그·모델로 보내지 않는다.
// 해시는 번호로 되돌려질 수 있으므로 서버가 저장하지 않는 것이 보호 수단이다. 정규화 규칙은 서버 CodiContactMatch.normalize와 같다.
(() => {
  const MATCH_API = '/api/dashboard/codi-agent/contacts/match';
  const DISCOVERABLE_API = '/api/dashboard/codi-agent/contacts/discoverable';
  const MAX = 3000;
  const inviteText = '말로 일을 맡기는 AI 비서 「코디」를 같이 써 봐요.';

  function normalize(raw) {
    let digits = String(raw || '').replace(/[^0-9]/g, '');
    if (digits.startsWith('82')) digits = '0' + digits.slice(2);
    return /^01[016789][0-9]{7,8}$/.test(digits) ? digits : null;
  }
  // 화면에만 보이는 번호 모양(010-1234-5678).
  function formatPhone(digits) {
    return digits.length === 11 ? digits.replace(/^(\d{3})(\d{4})(\d{4})$/, '$1-$2-$3') : digits.replace(/^(\d{3})(\d{3})(\d{4})$/, '$1-$2-$3');
  }
  async function sha256(text) {
    const bytes = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text)));
    return Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
  }
  // 같은 번호가 여러 연락처에 있으면 한 번만 보낸다. 연락처 하나에 번호가 여러 개면 그중 하나라도 맞으면 「사용 중」. 가나다 순.
  async function prepare(contacts) {
    const people = [];
    for (const contact of contacts) {
      const phones = [...new Set((contact.phones || []).map(normalize).filter(Boolean))];
      if (!phones.length) continue;
      people.push({ name: String(contact.name || '').trim() || formatPhone(phones[0]), phones, hashes: await Promise.all(phones.map(sha256)) });
    }
    return people.sort((a, b) => a.name.localeCompare(b.name, 'ko'));
  }
  // 서버로 가는 요청 본문: 바꾼 번호(hashes)만.
  const matchBody = hashes => JSON.stringify({ hashes });
  const smsHref = (phone, text, link) => 'sms:' + phone + '?body=' + encodeURIComponent(text + '\n' + link);

  if (typeof module !== 'undefined' && module.exports) { module.exports = { normalize, formatPhone, sha256, prepare, matchBody, smsHref }; return; }

  // 나만의 초대 링크(/i/{code}). 못 받으면 기본 소개 화면 주소를 쓴다.
  let personalLink = null;
  fetch('/api/dashboard/codi-agent/invite', { credentials: 'same-origin' })
    .then(r => (r.ok ? r.json() : null)).then(v => { if (v?.path) personalLink = location.origin + v.path; }).catch(() => {});
  const inviteLink = () => personalLink || location.origin + '/?from=codi-invite';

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
        headers: { 'Content-Type': 'application/json' }, body: matchBody(hashes.slice(i, i + MAX)) });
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
      say('카카오톡을 열지 못했어요. 사람마다 「초대」를 눌러 문자로 보내 주세요.');
    }
  }
  // 한 사람 줄: 이름·번호(휴대폰 화면에만), 사용 중이면 칩, 아니면 「초대」(문자·카카오톡 중 고르기, 보내기는 사용자가).
  function row(person, using, choose) {
    const item = document.createElement('li');
    item.dataset.name = person.name;
    item.dataset.phone = person.phones.join(' ');
    const text = document.createElement('span'); text.className = 'cc-person';
    const name = document.createElement('span'); name.className = 'cc-name'; name.textContent = person.name;
    const phone = document.createElement('small'); phone.className = 'cc-phone'; phone.textContent = formatPhone(person.phones[0]);
    text.append(name, phone);
    item.append(text);
    if (using) {
      const badge = document.createElement('span'); badge.className = 'cc-badge'; badge.textContent = '코디 사용 중';
      item.append(badge);
    } else {
      const invite = document.createElement('button'); invite.type = 'button'; invite.className = 'cc-invite';
      invite.textContent = '초대'; invite.setAttribute('aria-label', person.name + '님 초대');
      invite.addEventListener('click', () => choose(person));
      item.append(invite);
    }
    return item;
  }

  function api() {
    const $ = id => document.getElementById(id);
    const say = text => { $('ccStatus').textContent = text; };
    let people = [];

    // 「초대」: 이 사람에게 문자(번호·링크가 채워진 문자 앱) 또는 카카오톡(친구는 카카오톡 안에서 고름).
    let chosen = null;
    function choose(person) {
      chosen = person;
      $('ccInviteName').textContent = person.name;
      $('ccInviteSheet').showModal();
    }
    $('ccInviteSms').addEventListener('click', () => {
      if (chosen) location.href = smsHref(chosen.phones[0], inviteText, inviteLink());
      $('ccInviteSheet').close();
    });
    $('ccInviteKakao').addEventListener('click', () => { $('ccInviteSheet').close(); kakaoInvite(say); });
    $('ccInviteClose').addEventListener('click', () => $('ccInviteSheet').close());

    function render(matched) {
      const using = people.filter(p => p.hashes.some(h => matched.has(h)));
      const others = people.filter(p => !using.includes(p));
      $('ccUsing').replaceChildren(...using.map(p => row(p, true, choose)));
      $('ccOthers').replaceChildren(...others.map(p => row(p, false, choose)));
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
        // 주소록 목록은 서버 없이 바로 보인다. 「코디 사용 중」 표시는 맞추기가 열린 뒤에만.
        if (document.body.dataset.matchOpen === 'false') {
          render(new Set());
          $('ccConsent').hidden = true;
          say('연락처 ' + people.length + '명 · ' + closedText());
          return;
        }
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
    const closedText = () => '「코디 사용 중」 표시는 ' + (document.body.dataset.matchFrom || '처리방침 시행일') + '부터 보여요.';

    async function setDiscoverable(box) {
      const wanted = box.checked;
      box.disabled = true;
      try {
        const response = await fetch(DISCOVERABLE_API, { method: 'POST', credentials: 'same-origin', cache: 'no-store',
          headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ enabled: wanted }) });
        if (!response.ok) throw new Error('discoverable');
        box.checked = Boolean((await response.json()).discoverable);
        say(box.checked ? '이제 내 번호를 저장한 코디 사용자가 연락처에서 나를 찾을 수 있어요.' : '연락처로 나를 찾을 수 없게 껐어요.');
      } catch (_) {
        box.checked = !wanted;
        say('설정을 바꾸지 못했어요. 다시 시도해 주세요.');
      } finally {
        box.disabled = false;
      }
    }

    $('ccLoad').addEventListener('click', () => void load());
    $('ccDiscoverable').addEventListener('change', event => void setDiscoverable(event.target));
    $('ccKakao').addEventListener('click', () => kakaoInvite(say));
    $('ccSearch').addEventListener('input', event => {
      const query = event.target.value.trim();
      const digits = query.replace(/[^0-9]/g, '');
      for (const item of document.querySelectorAll('.cc-list li'))
        item.hidden = Boolean(query) && !item.dataset.name.includes(query) && !(digits && item.dataset.phone.includes(digits));
    });
  }

  window.codiContacts = { normalize, sha256, prepare };
  if (document.getElementById('codiContacts')) api();
})();
