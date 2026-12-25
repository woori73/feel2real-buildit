// 카페 회원 링크의 첫 화면: 홈 화면에 설치하기.
(function () {
  'use strict';

  /** 지금 어떤 화면에서 열렸는지. 카카오톡·네이버 앱 안에서는 설치가 안 되어 바깥 브라우저로 보내야 한다. */
  function place(ua, standalone) {
    const u = String(ua || '');
    if (standalone) return 'installed';
    const ios = /iPhone|iPad|iPod/i.test(u) || (/Macintosh/i.test(u) && /Mobile\//i.test(u));
    if (/KAKAOTALK/i.test(u)) return 'kakao';
    if (/NAVER\(inapp/i.test(u)) return ios ? 'naver-ios' : 'naver-android';
    return ios ? 'ios' : /Android/i.test(u) ? 'android' : 'other';
  }

  /** 화면에 보일 안내와 단추 글. ready = 브라우저가 설치 창을 띄울 수 있는지. button이 비면 단추를 감춘다. */
  function guide(where, ready) {
    if (where === 'kakao' || where === 'naver-android') {
      return { how: '여기서는 설치가 안 됩니다. 아래 단추로 인터넷 앱에서 열어 주세요.', button: '인터넷 앱에서 열기' };
    }
    if (where === 'naver-ios') return { how: '네이버 앱에서는 설치가 안 됩니다. 메뉴에서 「Safari로 열기」를 눌러 주세요.', button: '' };
    if (where === 'ios') {
      return { how: '공유 단추(□↑)를 누르고 「홈 화면에 추가」 → 「추가」를 누르세요. 그다음 홈 화면의 「F2R 채무조정」를 여세요.', button: '' };
    }
    if (ready) return { how: '휴대폰 홈 화면에 설치해 두고 쓰세요.', button: '설치하기' };
    return { how: '브라우저 메뉴(⋮)에서 「홈 화면에 추가」나 「앱 설치」를 누르세요.', button: '' };
  }

  /** 바깥 브라우저로 여는 주소. */
  function outside(where, href) {
    if (where === 'kakao') return 'kakaotalk://web/openExternal?url=' + encodeURIComponent(href);
    return 'intent://' + href.replace(/^https?:\/\//, '') + '#Intent;scheme=https;package=com.android.chrome;end';
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { place, guide, outside };
  if (typeof document === 'undefined') return;
  const el = (id) => document.getElementById(id);
  const where = place(navigator.userAgent, navigator.standalone === true || matchMedia('(display-mode: standalone)').matches);
  if (where === 'installed') { location.replace(el('cmStart').href); return; }
  let prompt = null;

  function show() {
    const now = guide(where, !!prompt);
    el('cmHow').textContent = now.how;
    el('cmInstall').hidden = !now.button;
    el('cmInstall').textContent = now.button;
  }

  window.addEventListener('beforeinstallprompt', (event) => { event.preventDefault(); prompt = event; show(); });
  window.addEventListener('appinstalled', () => {
    prompt = null;
    el('cmInstall').hidden = true;
    el('cmHow').textContent = '설치했습니다. 홈 화면의 「F2R 채무조정」를 누르세요.';
  });
  el('cmInstall').addEventListener('click', async () => {
    if (!prompt) { location.href = outside(where, location.href); return; }
    const asked = prompt;
    prompt = null;
    await asked.prompt();
    const choice = await asked.userChoice;
    if (choice.outcome !== 'accepted') show();
    else { el('cmInstall').hidden = true; el('cmHow').textContent = '설치하고 있습니다. 잠시 뒤 홈 화면의 「F2R 채무조정」를 누르세요.'; }
  });
  show();
})();
