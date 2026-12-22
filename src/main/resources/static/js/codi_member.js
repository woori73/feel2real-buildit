// 카페 감사회원 코디: 지피지기 연결 주소 복사.
(function () {
  'use strict';

  /** 주소를 클립보드에 넣고 안내 글을 돌려준다. 막히면 주소를 골라 두고 직접 복사하게 한다. */
  async function copyAddress(input, clipboard) {
    try {
      await clipboard.writeText(input.value);
      return '주소를 복사했어요.';
    } catch (_) {
      input.focus();
      input.select();
      return '주소를 길게 눌러 복사해 주세요.';
    }
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { copyAddress };
  if (typeof document === 'undefined') return;
  const button = document.getElementById('codiMcpCopy');
  button?.addEventListener('click', async () => {
    document.getElementById('codiMcpCopied').textContent =
      await copyAddress(document.getElementById('codiMcpUrl'), navigator.clipboard);
  });
})();
