// 「전체 기능」 검색: 이름·하는 일·찾는 말·버튼에서 찾는다. 띄어 쓴 말은 모두 맞아야 보인다. ?q=로 바로 찾을 수 있다.
(() => {
  'use strict';
  const input = document.getElementById('featureSearch');
  if (!input) return;
  const norm = s => String(s || '').toLowerCase().replace(/[^\p{L}\p{N}]+/gu, '');
  const items = [...document.querySelectorAll('.sf-item')].map(a => ({ li: a.parentElement, text: norm(a.dataset.search) }));
  const groups = [...document.querySelectorAll('.sf-group')];
  const count = document.getElementById('featureCount');
  const empty = document.getElementById('featureEmpty');
  function apply() {
    const terms = input.value.split(/\s+/).map(norm).filter(Boolean);
    let shown = 0;
    for (const it of items) {
      const ok = terms.every(t => it.text.includes(t));
      it.li.hidden = !ok;
      if (ok) shown++;
    }
    for (const g of groups) g.hidden = ![...g.querySelectorAll('li')].some(li => !li.hidden);
    count.textContent = terms.length ? '찾은 기능 ' + shown + '개' : '기능 ' + items.length + '개';
    empty.hidden = shown > 0;
  }
  input.addEventListener('input', apply);
  apply();
  // 위쪽 검은 줄의 이름 칸(공통 메뉴)은 화면마다 채운다.
  const nameEl = document.getElementById('userName');
  if (nameEl) fetch('/api/auth/me', { credentials: 'same-origin' })
    .then(r => r.ok ? r.json() : null)
    .then(me => { if (me) nameEl.textContent = me.role === 'ADMIN' ? '관리자' : (me.name || me.nickname || '원장님'); })
    .catch(() => {});
})();
