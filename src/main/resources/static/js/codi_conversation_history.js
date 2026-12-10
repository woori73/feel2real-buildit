// 지난 대화(한국 날짜별) 목록과 삭제. 대화 글만 지우고 승인된 기록·기억 카드는 서버에 남는다.
(function (root) {
  'use strict';
  const BASE = '/api/dashboard/codi-agent/conversations';
  const KEEP_NOTE = '대화만 지워지고 승인된 기록·기억은 남습니다';

  function dayLabel(day) {
    const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(day || '');
    return match ? Number(match[2]) + '월 ' + Number(match[3]) + '일' : '';
  }
  function deleteUrl(day) {
    if (day == null) return BASE;
    if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) throw new Error('invalid day');
    return BASE + '/' + day;
  }
  function confirmText(day) {
    return (day == null ? '대화를 모두 지울까요?' : dayLabel(day) + ' 대화를 지울까요?') + '\n' + KEEP_NOTE + '.';
  }

  // 「데이터와 개인 정보」 화면의 「지난 대화」 줄은 /codi#history 로 온다.
  function opensFromHash(hash) { return hash === '#history'; }

  const api = { dayLabel, deleteUrl, confirmText, opensFromHash, KEEP_NOTE };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (!root || typeof document === 'undefined') return;
  root.codiConversationHistory = api;

  const $ = id => document.getElementById(id);
  const dialog = $('codiHistory'), list = $('codiHistoryList'), status = $('codiHistoryStatus');
  const open = $('codiHistoryOpen'), clearAll = $('codiHistoryClear');
  if (!dialog || !list || !open) return;

  async function load() {
    status.textContent = '불러오는 중…';
    list.replaceChildren();
    try {
      const response = await fetch(BASE, { credentials: 'same-origin', cache: 'no-store' });
      if (!response.ok) throw new Error();
      const { days } = await response.json();
      for (const day of days || []) {
        const item = document.createElement('li');
        const text = document.createElement('span');
        const when = document.createElement('strong');
        when.textContent = dayLabel(day.day);
        text.append(when, document.createTextNode(' · ' + day.title + ' (' + day.turns + ')'));
        const remove = document.createElement('button');
        remove.type = 'button';
        remove.textContent = '지우기';
        remove.setAttribute('aria-label', dayLabel(day.day) + ' 대화 지우기');
        remove.addEventListener('click', () => void erase(day.day));
        item.append(text, remove);
        list.append(item);
      }
      clearAll.hidden = !list.childElementCount;
      status.textContent = list.childElementCount ? '' : '지난 대화가 없습니다.';
    } catch (_) {
      status.textContent = '지난 대화를 불러오지 못했습니다.';
    }
  }

  async function erase(day) {
    if (!root.confirm(confirmText(day))) return;
    status.textContent = '지우는 중…';
    try {
      const response = await fetch(deleteUrl(day), { method: 'DELETE', credentials: 'same-origin', cache: 'no-store' });
      if (response.status === 409) { status.textContent = '답변을 마친 뒤 다시 지워 주세요.'; return; }
      if (!response.ok) throw new Error();
      root.dispatchEvent(new Event('codi-conversations-deleted'));
      await load();
      status.textContent = '대화를 지웠습니다. ' + KEEP_NOTE + '.';
    } catch (_) {
      status.textContent = '지우지 못했습니다. 다시 눌러 주세요.';
    }
  }

  open.addEventListener('click', () => {
    const drawer = $('codiDrawer');
    if (drawer?.open) drawer.close();
    dialog.showModal();
    void load();
  });
  $('codiHistoryClose')?.addEventListener('click', () => dialog.close());
  clearAll.addEventListener('click', () => void erase(null));
  if (opensFromHash(root.location.hash)) {
    root.history.replaceState(null, '', root.location.pathname + root.location.search);
    open.click();
  }
})(typeof window !== 'undefined' ? window : null);
