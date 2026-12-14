// 「홈택스에 공동인증서로 들어갈까요?」 — 학원 PC가 홈택스·카드사·인증서를 쓰기 전 원장 [승인]/[거절].
// 그날 첫 승인은 앱에서 지문·얼굴 확인(생체인증 플러그인이 있을 때). 웹은 버튼만. 같은 날 같은 사이트는 서버가 자동 승인한다.
(() => {
  'use strict';
  const API = '/api/codi/vault/approvals';
  const shown = new Set();
  let busy = false;

  async function call(path, body) {
    const res = await fetch(API + path, body ? {
      method: 'POST', credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body)
    } : { credentials: 'same-origin' });
    if (!res.ok) {
      const text = await res.text();
      throw new Error(text || ('approval ' + res.status));
    }
    return res.json();
  }

  /** 앱(Capacitor)에 생체인증 플러그인이 있으면 지문·얼굴 확인. 없거나 웹이면 버튼만으로 승인한다. */
  async function biometric(question) {
    const cap = window.Capacitor;
    const plugin = cap && cap.isNativePlatform && cap.isNativePlatform() && cap.Plugins && cap.Plugins.BiometricAuth;
    if (!plugin) return true;
    try {
      await plugin.authenticate({ reason: question, cancelTitle: '취소' });
      return true;
    } catch (e) {
      return false;
    }
  }

  function card(a) {
    const box = document.createElement('section');
    box.className = 'codi-vault-offer codi-vault-approval';
    box.setAttribute('role', 'dialog');
    box.setAttribute('aria-label', '금고 사용 승인');
    const q = document.createElement('p');
    q.className = 'codi-vault-offer-q';
    q.textContent = a.question;
    const note = document.createElement('p');
    note.className = 'codi-vault-offer-note';
    const until = String(a.expiresAt || '').slice(11, 16);
    note.textContent = `${a.purposeLabel} · 학원 PC 작업${until ? ` · ${until}까지 답해 주세요` : ''}. 오늘 이 사이트는 다시 묻지 않아요. 간편인증·문자·제출 버튼은 원장님이 직접 해요.`;
    const row = document.createElement('div');
    row.className = 'codi-vault-offer-actions';
    const status = document.createElement('p');
    status.className = 'codi-vault-offer-status';
    status.setAttribute('role', 'status');
    for (const [decision, text] of [['APPROVE', '승인'], ['DENY', '거절']]) {
      const b = document.createElement('button');
      b.type = 'button';
      b.dataset.decision = decision;
      b.textContent = text;
      b.addEventListener('click', async () => {
        row.querySelectorAll('button').forEach((x) => { x.disabled = true; });
        if (decision === 'APPROVE' && a.needsBiometric && !(await biometric(a.question))) {
          status.textContent = '지문·얼굴 확인이 끝나지 않아 승인하지 않았어요.';
          row.querySelectorAll('button').forEach((x) => { x.disabled = false; });
          return;
        }
        try {
          await call('/' + encodeURIComponent(a.id), { decision });
          status.textContent = decision === 'APPROVE' ? '승인했어요. 코디가 이어서 할게요.' : '거절했어요. 작업을 멈출게요.';
          setTimeout(() => box.remove(), 2500);
        } catch (e) {
          status.textContent = '보내지 못했어요. 15분이 지났으면 작업을 다시 시작해 주세요.';
          row.querySelectorAll('button').forEach((x) => { x.disabled = false; });
        }
      });
      row.append(b);
    }
    box.append(q, note, row, status);
    return box;
  }

  async function check() {
    if (busy || document.visibilityState !== 'visible') return;
    busy = true;
    try {
      const pending = await call('/pending');
      const host = document.getElementById('codiWorkArea') || document.body;
      for (const a of pending) {
        if (shown.has(a.id)) continue;
        shown.add(a.id);
        host.prepend(card(a));
      }
    } catch (e) { /* 금고 권한이 없거나 오프라인이면 조용히 넘긴다 */ }
    busy = false;
  }

  document.addEventListener('visibilitychange', check);
  setInterval(check, 20000);
  check();
})();
