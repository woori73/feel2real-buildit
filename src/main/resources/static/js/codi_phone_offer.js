// 코디 앱 첫 실행(그리고 연결 전까지): 「휴대폰 조작 도우미도 같이 설치할까요?」 카드 하나.
// 건너뛰면 다시 묻지 않다가, 휴대폰 작업이 필요해진 순간(서버 needed: 연결 전·접속 끊김)에 한 번 더 묻는다.
// 버튼 하나 → 「내 폰 연결」이 설치·연결·접근성까지 이어 가고(?auto=1), 끝나면 대화로 돌아와 하던 일을 이어서 보낸다(?phoneReady=1).
(() => {
  'use strict';
  const SKIP = 'codiPhoneOfferSkipped';
  const TOKEN_KEY = 'codiPhoneToken';
  const RESUME_KEY = 'codiPhoneResume';
  const helper = () => (window.Capacitor?.isPluginAvailable?.('CodiHelper') ? window.Capacitor.Plugins.CodiHelper : null);
  let shown = false;

  const skipped = () => { try { return localStorage.getItem(SKIP) === '1'; } catch (_) { return false; } };
  const remember = (key, value, store) => { try { store.setItem(key, value); } catch (_) { /* 저장 못 해도 화면은 동작 */ } };

  // 방금까지 붙어 있던 도우미가 다시 붙는 중이면(배포·다른 앱에 갔다 옴) 카드는 「다시 연결 중」으로 보이고,
  // 붙으면 저절로 닫고 하던 일을 이어서 보낸다. 사람이 아무것도 누르지 않아도 된다.
  const WATCH_MS = 5000;
  const WATCH_LIMIT = 36; // 3분
  function watchReconnect(box, offer) {
    let tries = 0;
    const timer = setInterval(async () => {
      if (!box.isConnected || ++tries > WATCH_LIMIT) { clearInterval(timer); return; }
      try {
        const res = await fetch('/api/codi/phone', {credentials: 'same-origin', cache: 'no-store'});
        if (!res.ok || !(await res.json()).online) return;
        clearInterval(timer);
        box.remove(); shown = false;
        if (offer.resume) window.codiSendWhenReady?.(offer.resume);
      } catch (_) { /* 다음 확인 때 */ }
    }, WATCH_MS);
  }

  // 연결은 돼 있는데 화면 조작 권한(접근성)이 꺼짐: [켜기] 한 번으로 접근성 화면을 열고, 켜지면 저절로 닫고 하던 일을 잇는다.
  const A11Y_DISMISS = 'codiPhoneA11yLater';
  const a11yBlocked = (state) => state === 'off' || state === 'not_running';
  function watchAccessibility(box, offer) {
    let tries = 0;
    const timer = setInterval(async () => {
      if (!box.isConnected || ++tries > WATCH_LIMIT) { clearInterval(timer); return; }
      try {
        const res = await fetch('/api/codi/phone', {credentials: 'same-origin', cache: 'no-store'});
        if (!res.ok) return;
        const now = await res.json();
        if (!now.online || a11yBlocked(now.accessibility)) return;
        clearInterval(timer);
        box.remove(); shown = false;
        if (offer.resume) window.codiSendWhenReady?.(offer.resume);
      } catch (_) { /* 다음 확인 때 */ }
    }, WATCH_MS);
  }

  function accessibilityCard(offer) {
    const who = offer.builtin ? '코디 손' : '코디 도우미';
    const stopped = offer.accessibility === 'not_running';
    const box = document.createElement('section');
    box.className = 'codi-vault-offer';
    box.setAttribute('role', 'alert');
    box.setAttribute('aria-label', '화면 조작 권한');
    const q = document.createElement('p');
    q.className = 'codi-vault-offer-q';
    q.textContent = '휴대폰의 「' + who + '」 화면 조작 권한이 ' + (stopped ? '멈춰 있어요.' : '꺼져 있어요.');
    const note = document.createElement('p');
    note.className = 'codi-vault-offer-note';
    note.textContent = (stopped
      ? '[켜기]를 누르면 접근성 화면이 열려요. 「' + who + '」를 한 번 껐다가 다시 「사용 중」으로 켜 주세요.'
      : '[켜기]를 누르면 접근성 화면이 열려요. 「' + who + '」의 맨 위 스위치를 켜 주세요.')
      + ' 켜지면 이 카드는 저절로 닫히고 하던 일을 바로 이어 가요.';
    const row = document.createElement('div');
    row.className = 'codi-vault-offer-actions';
    const status = document.createElement('p');
    status.className = 'codi-vault-offer-status';
    status.setAttribute('role', 'status');
    const on = document.createElement('button');
    on.type = 'button';
    on.dataset.answer = 'YES';
    on.textContent = '켜기';
    const later = document.createElement('button');
    later.type = 'button';
    later.textContent = '나중에';
    on.addEventListener('click', async () => {
      try { await helper().openAccessibility(); status.textContent = ''; }
      catch (_) { status.textContent = '휴대폰 설정 → 접근성 → ' + who + '의 맨 위 스위치를 켜 주세요.'; }
    });
    later.addEventListener('click', () => { remember(A11Y_DISMISS, '1', sessionStorage); box.remove(); shown = false; });
    row.append(on, later);
    box.append(q, note, row, status);
    watchAccessibility(box, offer);
    return box;
  }

  function card(offer) {
    if (offer.reason === 'accessibility') return accessibilityCard(offer);
    const again = offer.reason === 'offline';
    const back = again && offer.reconnecting;
    const who = offer.builtin ? '코디 손' : '코디 도우미';
    const box = document.createElement('section');
    box.className = 'codi-vault-offer';
    box.setAttribute('role', 'dialog');
    box.setAttribute('aria-label', '코디 도우미 설치');
    const q = document.createElement('p');
    q.className = 'codi-vault-offer-q';
    q.textContent = back ? '휴대폰의 ' + who + (offer.builtin ? '이' : '가') + ' 다시 연결하는 중이에요.'
      : again ? '휴대폰의 ' + who + (offer.builtin ? '이' : '가') + ' 지금 서버와 이어져 있지 않아요.' : '휴대폰 조작 도우미(코디 도우미)도 같이 설치할까요?';
    const note = document.createElement('p');
    note.className = 'codi-vault-offer-note';
    note.textContent = back ? '잠시 뒤 저절로 이어지고, 연결되면 하던 일을 바로 이어 가요. 오래 걸리면 아래 버튼을 눌러 주세요.'
      : again ? '아래 버튼을 누르면 다시 이어 주고, 연결되면 하던 일을 바로 이어 가요.'
      : '설치하면 「카톡 열어서 사진 보내 줘」처럼 말만 해도 코디가 휴대폰에서 직접 해요. 일을 시켰을 때만 화면을 보고, '
      + '결제·송금·삭제·보내기·로그인은 누르기 전에 꼭 물어요. 비밀번호는 넣지 않아요. 버튼을 누르면 이 내용에 동의한 것으로 하고 '
      + '설치부터 연결까지 이어서 해요. 휴대폰이 묻는 「설치」·「연결」·「허용」만 직접 눌러 주세요.';
    const row = document.createElement('div');
    row.className = 'codi-vault-offer-actions';
    const status = document.createElement('p');
    status.className = 'codi-vault-offer-status';
    status.setAttribute('role', 'status');
    const install = document.createElement('button');
    install.type = 'button';
    install.dataset.answer = 'YES';
    install.textContent = again ? (offer.builtin ? '코디 손 다시 잇기' : '코디 도우미 연결') : offer.builtin ? '내 폰 연결하기' : '코디 도우미 설치하고 연결';
    const later = document.createElement('button');
    later.type = 'button';
    later.textContent = '나중에';
    install.addEventListener('click', async () => {
      install.disabled = later.disabled = true;
      try {
        if (!again) {
          const res = await fetch('/api/codi/phone/token', {method: 'POST', credentials: 'same-origin',
            headers: {'Content-Type': 'application/json'}, body: JSON.stringify({consent: true})});
          if (!res.ok) throw new Error(String(res.status));
          const body = await res.json();
          remember(TOKEN_KEY, body.token || '', sessionStorage);
        }
        if (offer.resume) remember(RESUME_KEY, offer.resume, sessionStorage);
        location.href = '/codi/phone?auto=1';
      } catch (_) {
        status.textContent = '지금은 시작하지 못했어요. 설정의 「내 폰 연결」에서 다시 해 주세요.';
        install.disabled = later.disabled = false;
      }
    });
    later.addEventListener('click', () => { remember(SKIP, '1', localStorage); box.remove(); shown = false; });
    row.append(install, later);
    box.append(q, note, row, status);
    if (again) watchReconnect(box, offer);
    return box;
  }

  async function check() {
    if (shown || !helper() || document.visibilityState !== 'visible') return;
    try {
      const res = await fetch('/api/codi/phone/offer', {credentials: 'same-origin', cache: 'no-store'});
      if (!res.ok) return;
      const offer = await res.json();
      if (!offer.show) return;
      // 코디 앱 안 「코디 손」이면 카드 글도 코디 손으로(옛 코디 도우미 앱 이름을 쓰지 않는다).
      try { offer.builtin = !!(await helper().status())?.builtin; } catch (_) { offer.builtin = false; }
      if (offer.reason === 'accessibility') {
        // 「나중에」는 이 창에서만(다음에 휴대폰 일이 막히면 needed로 다시 뜬다).
        let later = false;
        try { later = sessionStorage.getItem(A11Y_DISMISS) === '1'; } catch (_) { /* 없음 */ }
        if (later && !offer.needed) return;
      } else if (skipped() && !offer.needed) return;
      const host = document.getElementById('codiWorkArea') || document.getElementById('codiChat') || document.body;
      host.prepend(card(offer));
      shown = true;
    } catch (_) { /* 다음 확인 때 */ }
  }

  // 「내 폰 연결」이 끝나 돌아왔으면 연결 전에 시킨 휴대폰 일을 한 번만 이어서 보낸다.
  function resumeAfterConnect() {
    const params = new URLSearchParams(location.search);
    if (params.get('phoneReady') !== '1') return;
    params.delete('phoneReady');
    history.replaceState(null, '', location.pathname + (params.toString() ? '?' + params : '') + location.hash);
    let text = '';
    try { text = sessionStorage.getItem(RESUME_KEY) || ''; sessionStorage.removeItem(RESUME_KEY); } catch (_) { /* 없음 */ }
    if (text) window.codiSendWhenReady?.(text);
  }

  document.addEventListener('visibilitychange', check);
  // 답이 끝나면 바로 본다(휴대폰 작업이 연결 때문에 멈췄으면 카드가 곧장 뜬다).
  window.addEventListener('codi-work-pose', (event) => { if (event.detail === 'result') setTimeout(check, 300); });
  setInterval(check, 20000);
  resumeAfterConnect();
  check();
})();
