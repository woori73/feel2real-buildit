'use strict';
for (const row of document.querySelectorAll('section[data-kind]')) {
  const toggle = row.querySelector('input');
  const erase = row.querySelector('button');
  const url = '/api/dashboard/codi-agent/memory/' + row.dataset.kind;
  const status = document.getElementById('status');
  async function save(method, body) {
    toggle.disabled = erase.disabled = true;
    try {
      const response = await fetch(url, {method, headers:{'Content-Type':'application/json'}, body:JSON.stringify(body)});
      if (!response.ok) throw Error();
      status.textContent = '반영했습니다.';
      return true;
    } catch {
      status.textContent = '반영하지 못했습니다. 다시 시도해 주세요.';
      return false;
    } finally { toggle.disabled = erase.disabled = false; }
  }
  toggle.addEventListener('change', async () => {
    const enabled = toggle.checked;
    if (enabled && !confirm(document.getElementById('notice').textContent + '. 동의하고 켤까요?')) {
      toggle.checked = false;
      return;
    }
    const remove = !enabled && confirm('지금까지 이 항목에 저장한 기억도 바로 지울까요? 취소하면 보관합니다.');
    if (!await save('POST', {enabled, consent:enabled, erase:remove})) toggle.checked = !enabled;
  });
  erase.addEventListener('click', () => {
    if (confirm('이 항목에 저장한 기억을 모두 지울까요?')) save('DELETE');
  });
}
