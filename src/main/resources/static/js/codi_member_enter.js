// 카페 회원 첫 입장: 닉네임 한 번 확인 → 코디 대화.
(function () {
  'use strict';
  const URL_BASE = '/api/newstart/thanks-verification';

  /** 서버 답을 화면이 할 일로 바꾼다: 바로 들어가기, 닉네임 칸 보이기, 네이버로 다시 로그인하기, 안내 글. */
  function next(status, outcome) {
    const state = outcome && outcome.state;
    if (status === 401) return { go: '/auth/naver/start?returnUrl=%2Fcodi%2Fin' };
    if (state === 'APPROVED' || state === 'ADMIN') return { go: '/codi/in?app=1' };
    const message = (outcome && outcome.message) || (status >= 400 ? '잠시 후 다시 시도해 주세요.' : '');
    return { form: state !== 'EXCEPTION', naver: message.includes('네이버 로그인'), message };
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { next };
  if (typeof document === 'undefined') return;
  const el = (id) => document.getElementById(id);

  function show(todo) {
    if (todo.go) { location.replace(todo.go); return; }
    el('cmForm').hidden = !todo.form;
    el('cmNaver').hidden = !todo.naver;
    el('cmMsg').textContent = todo.message;
  }

  async function ask(options) {
    try {
      const res = await fetch(options ? URL_BASE : `${URL_BASE}/status`, { credentials: 'same-origin', ...options });
      show(next(res.status, await res.json().catch(() => null)));
    } catch (_) {
      show(next(500, null));
    }
  }

  el('cmForm').addEventListener('submit', async (event) => {
    event.preventDefault();
    el('cmGo').disabled = true;
    await ask({ method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ nickname: el('cmName').value }) });
    el('cmGo').disabled = false;
  });
  ask();
})();
