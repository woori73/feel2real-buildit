// Only an explicit button click opens the picker. Returning from it never means a message was sent.
(function () {
  'use strict';
  const native = () => window.Capacitor?.isPluginAvailable?.('CodiKakaoShare');
  async function open(payload) {
    if (native()) {
      return window.Capacitor.Plugins.CodiKakaoShare.open({text:payload.text, url:payload.link.mobileWebUrl});
    }
    if (window.Capacitor?.getPlatform?.() !== 'android' && !/Android.*; wv\)/.test(navigator.userAgent || '')) {
      return window.Kakao.Share.sendDefault(payload);
    }
    // Older Android shells may silently consume the SDK's intent:// navigation.
    // Keep the approved content on screen unless the OS actually takes focus.
    let timer, changed;
    const leftPage = new Promise((resolve, reject) => {
      changed = () => { if (document.hidden) resolve(); };
      document.addEventListener('visibilitychange', changed);
      timer = setTimeout(() => reject(new Error('카톡 열기를 다시 눌러 주세요.')), 4500);
    });
    try {
      await Promise.all([leftPage, window.Kakao.Share.sendDefault(payload)]);
    } finally {
      clearTimeout(timer);
      document.removeEventListener('visibilitychange', changed);
    }
  }
  window.codiKakaoShare = {native, open};
})();
