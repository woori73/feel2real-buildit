"use strict";

(function () {
  const SI = {
    /** 카카오톡 안에서 열렸는가. 여기서 입장하면 홈 화면 설치를 못 한다. */
    inKakao(ua) { return /KAKAOTALK/i.test(String(ua || "")); },
    /** 같은 링크를 기본 브라우저(크롬·사파리)로 다시 여는 카카오톡 공식 주소. */
    externalUrl(href) { return "kakaotalk://web/openExternal?url=" + encodeURIComponent(String(href || "")); },
    /** 카카오톡에서 설치가 되는 브라우저로 바로 넘긴다: 안드로이드는 크롬, 아이폰은 사파리. */
    installUrl(ua, href) {
      if (!/Android/i.test(String(ua || ""))) return SI.externalUrl(href);
      return "intent://" + String(href).replace(/^https?:\/\//, "") + "#Intent;scheme=https;package=com.android.chrome;end";
    }
  };
  if (typeof module !== "undefined" && module.exports) { module.exports = SI; return; }

  function enterStudentApp() {
    if (document.prerendering || document.visibilityState !== "visible") return;
    document.removeEventListener("visibilitychange", enterStudentApp);
    document.removeEventListener("prerenderingchange", enterStudentApp);
    if (SI.inKakao(navigator.userAgent)) {
      // 링크를 쓰지 않은 채 크롬·사파리로 바로 넘긴다. 저절로 안 넘어가면 버튼 하나만 보인다(여기서 들어가면 설치를 못 한다).
      const box = document.getElementById("student-invite-kakao");
      const open = document.getElementById("student-invite-external");
      box.hidden = false;
      open.href = SI.externalUrl(location.href);
      document.getElementById("student-invite-entry").hidden = true;
      location.href = SI.installUrl(navigator.userAgent, location.href);
      return;
    }
    document.getElementById("student-invite-entry").requestSubmit();
  }

  document.addEventListener("visibilitychange", enterStudentApp);
  document.addEventListener("prerenderingchange", enterStudentApp);
  enterStudentApp();
})();
