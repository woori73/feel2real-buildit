// 코디 앱에서 F2R 화면 열기가 실패했을 때(앱이 이 화면을 연다): 「다시 시도」는 실패한 우리 서버 화면만 다시 열고,
// 「코디로 돌아가기」는 코디 대화로 간다. 다른 사이트 주소는 다시 열지 않는다.
(function () {
  const entry = new URL(codiEntry);
  let retry = null;
  try {
    const value = new URLSearchParams(window.location.search).get('retry');
    const url = value ? new URL(value) : null;
    if (url && url.protocol === 'https:' && url.origin === entry.origin && !url.username && !url.password) retry = url.href;
  } catch (_) { retry = null; }
  const retryButton = document.getElementById('retry');
  if (retry) retryButton.addEventListener('click', () => window.location.replace(retry));
  else retryButton.hidden = true;
  document.getElementById('back').addEventListener('click', () => window.location.replace(entry.href));
})();
