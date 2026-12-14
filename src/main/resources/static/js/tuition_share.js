'use strict';
document.querySelectorAll('[data-url]').forEach(row => {
  const marker = 'tuition-sent:' + location.pathname + ':' + row.dataset.id;
  const status = row.querySelector('[data-sent]');
  const opened = '공유 창 열림';
  try { if (localStorage.getItem(marker)) status.textContent = opened; } catch (_) {}
  const button = row.querySelector('button');
  button.addEventListener('click', async () => {
    if (button.disabled) return;
    button.disabled = true;
    const feedback = document.getElementById('share-feedback');
    try {
      const key = document.body.dataset.kakaoKey;
      if (!window.codiKakaoShare.native()) {
        if (!window.Kakao || !key) throw new Error();
        if (!Kakao.isInitialized()) Kakao.init(key);
      }
      await window.codiKakaoShare.open({objectType: 'text', text: row.dataset.demo === 'true' ? '시연 학원 · 예시 금액 1,200원. 시험 결제이며 실제 돈이 이동하지 않습니다.' : '학원 수강료 청구서입니다. 금액과 입금 확인번호를 확인해 주세요.',
        link: {mobileWebUrl: row.dataset.url, webUrl: row.dataset.url}, buttonTitle: '청구서 열기'});
      status.textContent = opened;
      try { localStorage.setItem(marker, '1'); } catch (_) {}
      feedback.textContent = '카카오톡에서 학부모를 선택해 공유를 완료하세요.';
    } catch (_) {
      feedback.textContent = '카톡을 열지 못했어요. 카톡 열기를 다시 누르거나 청구서 주소를 복사해 주세요.';
      button.textContent = '카톡 열기';
      let field = row.querySelector('input');
      if (!field) {
        field = document.createElement('input');
        field.readOnly = true;
        field.setAttribute('aria-label', '청구서 주소');
        row.append(field);
      }
      field.value = row.dataset.url;
      field.select();
    } finally { button.disabled = false; }
  });
});
