// 코디 앱 첫 실행(그리고 연결 전까지): 「휴대폰 조작 도우미도 같이 설치할까요?」 카드 하나.
// 건너뛰면 다시 묻지 않다가, 휴대폰 작업이 처음 필요해진 순간(서버 needed)에 한 번 더 묻는다.
(() => {
  'use strict';
  const SKIP = 'codiPhoneOfferSkipped';
  const TOKEN_KEY = 'codiPhoneToken';
  const helper = () => (window.Capacitor?.isPluginAvailable?.('CodiHelper') ? window.Capacitor.Plugins.CodiHelper : null);
  let shown = false;

  const skipped = () => { try { return localStorage.getItem(SKIP) === '1'; } catch (_) { return false; } };
  const remember = (key, value, store) => { try { store.setItem(key, value); } catch (_) { /* 저장 못 해도 화면은 동작 */ } };

  function card() {
    const box = document.createElement('section');
    box.className = 'codi-vault-offer';
    box.setAttribute('role', 'dialog');
    box.setAttribute('aria-label', '코디 도우미 설치');
    const q = document.createElement('p');
    q.className = 'codi-vault-offer-q';
    q.textContent = '휴대폰 조작 도우미(코디 도우미)도 같이 설치할까요?';
    const note = document.createElement('p');
    note.className = 'codi-vault-offer-note';
    note.textContent = '설치하면 「카톡 열어서 사진 보내 줘」처럼 말만 해도 코디가 휴대폰에서 직접 해요. 일을 시켰을 때만 화면을 보고, '
      + '결제·송금·삭제·보내기·로그인은 누르기 전에 꼭 물어요. 비밀번호는 넣지 않아요. 「설치」를 누르면 이 내용에 동의한 것으로 하고 연결을 시작해요.';
    const row = document.createElement('div');
    row.className = 'codi-vault-offer-actions';
    const status = document.createElement('p');
    status.className = 'codi-vault-offer-status';
    status.setAttribute('role', 'status');
    const install = document.createElement('button');
    install.type = 'button';
    install.dataset.answer = 'YES';
    install.textContent = '설치';
    const later = document.createElement('button');
    later.type = 'button';
    later.textContent = '나중에';
    install.addEventListener('click', async () => {
      install.disabled = later.disabled = true;
      try {
        const res = await fetch('/api/codi/phone/token', {method: 'POST', credentials: 'same-origin',
          headers: {'Content-Type': 'application/json'}, body: JSON.stringify({consent: true})});
        if (!res.ok) throw new Error(String(res.status));
        const body = await res.json();
        remember(TOKEN_KEY, body.token || '', sessionStorage);
        const h = helper();
        if (h) await h.openInstall({url: body.installUrl}).catch(() => window.open(body.installUrl, '_blank', 'noopener'));
        else window.open(body.installUrl, '_blank', 'noopener');
        location.href = '/codi/phone';
      } catch (_) {
        status.textContent = '지금은 시작하지 못했어요. 설정의 「내 폰 연결」에서 다시 해 주세요.';
        install.disabled = later.disabled = false;
      }
    });
    later.addEventListener('click', () => { remember(SKIP, '1', localStorage); box.remove(); shown = false; });
    row.append(install, later);
    box.append(q, note, row, status);
    return box;
  }

  async function check() {
    if (shown || !helper() || document.visibilityState !== 'visible') return;
    try {
      const res = await fetch('/api/codi/phone/offer', {credentials: 'same-origin', cache: 'no-store'});
      if (!res.ok) return;
      const offer = await res.json();
      if (!offer.show || (skipped() && !offer.needed)) return;
      const host = document.getElementById('codiWorkArea') || document.getElementById('codiChat') || document.body;
      host.prepend(card());
      shown = true;
    } catch (_) { /* 다음 확인 때 */ }
  }

  document.addEventListener('visibilitychange', check);
  setInterval(check, 20000);
  check();
})();
