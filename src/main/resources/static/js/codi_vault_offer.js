// 「다음부터 코디가 로그인할까요?」 — 학원 PC가 사이트 로그인에 성공하면 한 번만 묻는다. 서버가 한 번 준 제안은 다시 주지 않는다.
(() => {
  'use strict';
  const API = '/api/codi/vault';
  let busy = false;

  async function post(path, body) {
    const res = await fetch(API + path, {
      method: 'POST', credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body || {})
    });
    if (!res.ok) throw new Error('offer ' + res.status);
    return res.json();
  }

  function card(offer) {
    const box = document.createElement('section');
    box.className = 'codi-vault-offer';
    box.setAttribute('role', 'dialog');
    box.setAttribute('aria-label', '로그인 유지 제안');
    const q = document.createElement('p');
    q.className = 'codi-vault-offer-q';
    q.textContent = offer.question;
    const note = document.createElement('p');
    note.className = 'codi-vault-offer-note';
    note.textContent = '로그인 상태는 암호화해 두고 학원 PC 작업만 씁니다. 최대 90일, 「코디 금고」에서 언제든 끄거나 지울 수 있어요.';
    const row = document.createElement('div');
    row.className = 'codi-vault-offer-actions';
    const status = document.createElement('p');
    status.className = 'codi-vault-offer-status';
    status.setAttribute('role', 'status');
    for (const [answer, text] of [['YES', '예, 다음부터 맡길게요'], ['NO', '아니요']]) {
      const b = document.createElement('button');
      b.type = 'button';
      b.dataset.answer = answer;
      b.textContent = text;
      b.addEventListener('click', async () => {
        row.querySelectorAll('button').forEach((x) => { x.disabled = true; });
        try {
          const site = await post('/offers', { site: offer.site, answer });
          status.textContent = answer === 'YES' ? '다음부터 코디가 로그인할게요.'
            : (site && site.dropAfterJob ? '지금 작업이 끝나면 로그인 상태를 지울게요.' : '저장한 로그인 상태를 지웠어요.') + ' 다음에도 묻지 않을게요.';
          setTimeout(() => box.remove(), 2500);
        } catch (e) {
          status.textContent = '저장하지 못했어요. 「코디 금고」에서 다시 골라 주세요.';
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
      const offers = await post('/offers/take');
      const host = document.getElementById('codiWorkArea') || document.body;
      for (const offer of offers) host.prepend(card(offer));
    } catch (e) { /* 금고 권한이 없거나 오프라인이면 조용히 넘긴다 */ }
    busy = false;
  }

  document.addEventListener('visibilitychange', check);
  setInterval(check, 60000);
  check();
})();
