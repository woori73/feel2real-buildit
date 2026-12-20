'use strict';
// 등·하원 학부모 알림: 원장이 누를 때만 카톡 공유 창을 연다. 공유 창이 열린 것이 전송을 뜻하지는 않는다.
(function () {
  const text = document.getElementById('noticeText');
  const feedback = document.getElementById('noticeFeedback');
  const kakao = document.getElementById('noticeKakao');
  const url = document.body.dataset.url || location.origin;
  kakao.addEventListener('click', async () => {
    if (kakao.disabled) return;
    if (!text.value.trim()) { feedback.textContent = '보낼 문구를 써 주세요.'; return; }
    kakao.disabled = true;
    try {
      const key = document.body.dataset.kakaoKey;
      if (!window.codiKakaoShare.native()) {
        if (!window.Kakao || !key) throw new Error();
        if (!Kakao.isInitialized()) Kakao.init(key);
      }
      await window.codiKakaoShare.open({ objectType: 'text', text: text.value.trim().slice(0, 200),
        link: { mobileWebUrl: url, webUrl: url }, buttonTitle: 'F2R 코디' });
      feedback.textContent = '카카오톡에서 학부모를 골라 「전송」을 눌러 주세요.';
    } catch (_) {
      feedback.textContent = '카톡을 열지 못했어요. 「문구 복사」를 눌러 카톡에 붙여 넣어 주세요.';
    } finally { kakao.disabled = false; }
  });
  document.getElementById('noticeCopy').addEventListener('click', async () => {
    if (!text.value.trim()) { feedback.textContent = '보낼 문구를 써 주세요.'; return; }
    try { await navigator.clipboard.writeText(text.value.trim()); feedback.textContent = '문구를 복사했어요.'; }
    catch (_) { text.select(); feedback.textContent = '문구를 길게 눌러 복사해 주세요.'; }
  });
})();
