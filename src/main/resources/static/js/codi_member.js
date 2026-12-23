// 카페 감사회원 코디: 지피지기 연결 주소 복사.
(function () {
  'use strict';

  /** 주소를 클립보드에 넣고 안내 글을 돌려준다. 막히면 직접 복사하게 한다. */
  async function copyAddress(address, clipboard, done = '주소를 복사했어요.') {
    try {
      await clipboard.writeText(address.textContent);
      return done;
    } catch (_) {
      return '글을 길게 눌러 복사해 주세요.';
    }
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { copyAddress };
  if (typeof document === 'undefined') return;
  const wire = (button, source, done) => document.getElementById(button)?.addEventListener('click', async () => {
    document.getElementById('codiMcpCopied').textContent =
      await copyAddress(document.getElementById(source), navigator.clipboard, done);
  });
  wire('codiMcpCopy', 'codiMcpUrl');
  wire('codiMuseCopy', 'codiMuseAsk', '뮤즈에게 보낼 글을 복사했어요.');
  wire('codiMuseIdCopy', 'codiMuseId', '클라이언트 ID를 복사했어요.');
})();
