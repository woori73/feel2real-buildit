// 지난 대화(대화마다 한국 날짜별) 목록·열기·삭제. 대화 글만 지우고 승인된 기록·기억 카드는 서버에 남는다.
// 「새 대화」를 누를 때마다 서버 대화가 새로 생기므로, 같은 날에도 대화마다 한 줄이다. 「열기」는 그 대화를 이어 간다.
(function (root) {
  'use strict';
  const BASE = '/api/dashboard/codi-agent/conversations';
  const KEEP_NOTE = '대화만 지워지고 승인된 기록·기억은 남습니다';

  function dayLabel(day) {
    const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(day || '');
    return match ? Number(match[2]) + '월 ' + Number(match[3]) + '일' : '';
  }
  const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
  // conversation: 그 줄의 대화 id(있으면 그 대화의 그날 글만 지운다).
  function deleteUrl(day, conversation) {
    if (day == null) return BASE;
    if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) throw new Error('invalid day');
    if (conversation && !UUID.test(conversation)) throw new Error('invalid conversation');
    return BASE + '/' + day + (conversation ? '?conversation=' + conversation : '');
  }
  function confirmText(day) {
    return (day == null ? '대화를 모두 지울까요?' : dayLabel(day) + ' 대화를 지울까요?') + '\n' + KEEP_NOTE + '.';
  }

  const api = { dayLabel, deleteUrl, confirmText, KEEP_NOTE, CURRENT_LABEL: '지금 대화' };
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
        text.append(when, document.createTextNode(' · ' + day.title + ' (' + day.turns + ')' + (day.current ? ' · ' + api.CURRENT_LABEL : '')));
        item.append(text);
        if (day.conversationId && UUID.test(day.conversationId)) {
          // 열기: 그 대화를 화면에 불러와 이어 간다(codi_work_agent.js가 서버에서 그 대화만 읽는다).
          const reopen = document.createElement('button');
          reopen.type = 'button';
          reopen.textContent = '열기';
          reopen.setAttribute('aria-label', dayLabel(day.day) + ' ' + day.title + ' 대화 열기');
          reopen.addEventListener('click', () => {
            dialog.close();
            root.dispatchEvent(new CustomEvent('codi-open-conversation', { detail: day.conversationId }));
          });
          item.append(reopen);
        }
        const remove = document.createElement('button');
        remove.type = 'button';
        remove.textContent = '지우기';
        remove.setAttribute('aria-label', dayLabel(day.day) + ' 대화 지우기');
        remove.addEventListener('click', () => void erase(day.day, day.conversationId));
        item.append(remove);
        list.append(item);
      }
      clearAll.hidden = !list.childElementCount;
      status.textContent = list.childElementCount ? '' : '지난 대화가 없습니다.';
    } catch (_) {
      status.textContent = '지난 대화를 불러오지 못했습니다.';
    }
  }

  async function erase(day, conversation) {
    if (!root.confirm(confirmText(day))) return;
    status.textContent = '지우는 중…';
    try {
      const response = await fetch(deleteUrl(day, conversation && UUID.test(conversation) ? conversation : null), { method: 'DELETE', credentials: 'same-origin', cache: 'no-store' });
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
})(typeof window !== 'undefined' ? window : null);
