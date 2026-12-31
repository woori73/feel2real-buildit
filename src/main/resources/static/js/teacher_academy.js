// 학원 이름 등록(/teacher/academy). 저장하면 앱 첫 화면으로 돌아간다.
(function () {
  'use strict';
  async function save(name, send) {
    let res;
    try { res = await send('/api/tutor/easy/academy-name', { method: 'PUT', credentials: 'same-origin', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ name }) }); }
    catch (e) { return { note: '인터넷 연결을 확인하고 다시 눌러 주세요.' }; }
    if (res.ok) return { go: '/teacher' };
    if (res.status === 401) return { go: '/teacher?app=1' };
    const got = await res.json().catch(() => null);
    return { note: (got && got.message) || '잠시 뒤 다시 눌러 주세요. (' + res.status + ')' };
  }
  if (typeof module !== 'undefined' && module.exports) { module.exports = { save }; return; }
  const $ = id => document.getElementById(id);
  $('tmForm').addEventListener('submit', async e => {
    e.preventDefault();
    $('tmSave').disabled = true;
    const done = await save($('tmName').value.trim(), fetch);
    if (done.go) { location.replace(done.go); return; }
    $('tmState').hidden = false; $('tmState').textContent = done.note; $('tmSave').disabled = false;
  });
})();
