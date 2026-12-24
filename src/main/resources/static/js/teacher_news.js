// 원장용 앱 첫 화면의 새 기능 소식: 열어 보거나 닫으면 이 휴대폰에서는 다시 보이지 않는다.
(function () {
  'use strict';
  const KEY = 'taNewsSeen';
  /** 아직 안 본 소식인가. 저장소를 못 쓰면 보인다. */
  function fresh(id, store) {
    try { return store.getItem(KEY) !== id; } catch (e) { return true; }
  }
  function seen(id, store) {
    try { store.setItem(KEY, id); } catch (e) { /* 다음에 또 보일 뿐이다 */ }
  }
  if (typeof module !== 'undefined' && module.exports) { module.exports = { fresh, seen }; return; }

  const box = document.getElementById('taNews');
  if (!box || !fresh(box.dataset.news, window.localStorage)) return;
  box.hidden = false;
  document.getElementById('taNewsOpen').addEventListener('click', () => seen(box.dataset.news, window.localStorage));
  document.getElementById('taNewsClose').addEventListener('click', () => { seen(box.dataset.news, window.localStorage); box.hidden = true; });
})();
