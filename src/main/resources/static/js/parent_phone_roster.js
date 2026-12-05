(() => {
  const page = document.getElementById('roster');
  const lines = document.getElementById('lines');
  const save = document.getElementById('save');
  const result = document.getElementById('result');
  const message = document.getElementById('message');
  let ids = [];
  async function post(path, body) {
    const url = location.pathname + '/' + path + '?businessId=' + encodeURIComponent(page.dataset.business);
    const response = await fetch(url, {method: 'POST', cache: 'no-store',
      headers: {'Content-Type': 'application/json', 'X-F2R-CSRF': page.dataset.csrf},
      body: JSON.stringify(body)});
    if (!response.ok) throw new Error();
    return response;
  }
  page.addEventListener('click', async event => {
    const action = event.target.dataset.action;
    if (!action) return;
    const row = event.target.closest('[data-id]');
    try {
      await post(row.dataset.id, {action, phone: action === 'SAVE' ? row.querySelector('input').value : undefined});
      location.reload();
    } catch { message.textContent = '저장하지 못했습니다. 번호와 접근 권한을 확인해 주세요.'; }
  });
  if (!lines) return;
  function reset() {
    ids = [];
    result.replaceChildren();
    save.disabled = true;
  }
  lines.addEventListener('input', reset);
  document.getElementById('preview').addEventListener('click', async () => {
    reset();
    const input = lines.value;
    try {
      const rows = await (await post('preview', {lines: input})).json();
      if (input !== lines.value) return;
      ids = rows.map(row => row.studentId);
      result.replaceChildren(...rows.map(row => {
        const item = document.createElement('li');
        item.textContent = row.studentId ? row.maskedName + ' · ****' + row.last4 : '확인 필요';
        return item;
      }));
      save.disabled = !ids.some(Boolean);
    } catch { message.textContent = '명단을 확인해 주세요. 한 번에 300줄까지 등록할 수 있습니다.'; }
  });
  save.addEventListener('click', async () => {
    save.disabled = true;
    try {
      await post('save', {lines: lines.value, ids});
      lines.value = '';
      location.reload();
    } catch { reset(); message.textContent = '미리보기를 다시 확인해 주세요.'; }
  });
})();
