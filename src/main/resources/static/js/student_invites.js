(function () {
  'use strict';

  const key = document.body.dataset.kakaoKey;
  const feedback = document.getElementById('invite-feedback');
  const read = id => document.getElementById(id)?.textContent.trim();

  function message() {
    const intro = read('invite-exam') ? '시험이 배정됐어요.' : '학생 시험 앱에 초대합니다.';
    return [
      '[' + read('invite-business') + '] ' + intro + ' 아래 링크를 누르면 바로 들어갈 수 있어요.',
      "처음 한 번 '홈 화면에 추가'를 해 두면 다음 시험부터는 아이콘만 누르면 됩니다.",
      '한 달 동안 이 링크로 다시 들어올 수 있어요. 이 링크는 본인 전용입니다.',
      read('invite-exam'),
      read('invite-close')
    ].filter(Boolean).join('\n');
  }

  document.querySelectorAll('[data-invite-url]').forEach(row => {
    const link = row.dataset.inviteUrl;
    row.querySelector('[data-kakao-share]').addEventListener('click', () => {
      try {
        if (!key || !window.Kakao) throw new Error();
        if (!window.Kakao.isInitialized()) window.Kakao.init(key);
        window.Kakao.Share.sendDefault({
          objectType: 'text', text: message(),
          link: { mobileWebUrl: link, webUrl: link }, buttonTitle: '시험 앱 열기'
        });
        feedback.textContent = '카카오톡에서 보낼 사람을 선택하고 공유를 완료하세요.';
      } catch (_) {
        feedback.textContent = '카카오톡을 열지 못했습니다. 링크 복사를 이용하세요.';
      }
    });
    row.querySelector('[data-copy-invite]').addEventListener('click', async () => {
      try {
        await navigator.clipboard.writeText(link);
        feedback.textContent = '학생 링크를 복사했습니다. 개인 카톡에 붙여 넣으세요.';
      } catch (_) {
        const field = document.createElement('input');
        field.readOnly = true;
        field.value = link;
        field.setAttribute('aria-label', '학생 링크');
        row.querySelector('input[readonly]')?.remove();
        row.append(field);
        field.select();
        feedback.textContent = '선택한 학생 링크를 복사해 주세요.';
      }
    });
  });
})();
