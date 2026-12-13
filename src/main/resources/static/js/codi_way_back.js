// 코디 앱(휴대폰 앱) 안에서 F2R 화면(학원 관리 홈·승인함·학생부 등)을 열면 맨 위에 「‹ 코디로 돌아가기」를 붙인다.
// 코디 앱은 안드로이드 뒤로 가기로 앞 화면에 돌아가지 못하므로, 이 줄이 없으면 앱을 껐다 켜야만 코디 대화로 돌아왔다.
// 브라우저·홈 화면 웹앱에서는 아무것도 바꾸지 않는다.
(function (root) {
  'use strict';
  const CODI = '/codi';

  /** 코디 앱(Capacitor 안드로이드·아이폰) 안에서 열렸으면 true. */
  function inCodiApp(win) {
    const platform = win?.Capacitor?.getPlatform?.();
    return platform === 'android' || platform === 'ios';
  }

  /** 코디 대화로 돌아가는 줄을 한 번만 붙인다. 붙였으면 그 줄을, 붙일 필요가 없으면 null. */
  function mount(win, doc) {
    if (!inCodiApp(win) || !doc?.body || win.location?.pathname === CODI) return null;
    const found = doc.getElementById('codiWayBack');
    if (found) return found;
    const link = doc.createElement('a');
    link.id = 'codiWayBack';
    link.href = CODI;
    link.textContent = '‹ 코디로 돌아가기';
    link.style.cssText = 'display:flex;align-items:center;min-height:48px;padding:0 16px;background:#f3eee6;'
      + 'color:#1a202c;font-size:16px;font-weight:700;text-decoration:none;border-bottom:1px solid #e2d8c8';
    doc.body.prepend(link);
    return link;
  }

  const api = { inCodiApp, mount, CODI };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (!root || typeof document === 'undefined') return;
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', () => mount(root, document), { once: true });
  else mount(root, document);
})(typeof window !== 'undefined' ? window : null);
