"use strict";

(function () {
  const SI = {
    /** 카카오톡 안에서 열렸는가. 여기서 입장하면 한 번뿐인 링크만 쓰고 홈 화면 설치를 못 한다. */
    inKakao(ua) { return /KAKAOTALK/i.test(String(ua || "")); },
    /** 같은 링크를 기본 브라우저(크롬·사파리)로 다시 여는 카카오톡 공식 주소. */
    externalUrl(href) { return "kakaotalk://web/openExternal?url=" + encodeURIComponent(String(href || "")); }
  };
  if (typeof module !== "undefined" && module.exports) { module.exports = SI; return; }

  function enterStudentApp() {
    if (document.prerendering || document.visibilityState !== "visible") return;
    document.removeEventListener("visibilitychange", enterStudentApp);
    document.removeEventListener("prerenderingchange", enterStudentApp);
    if (SI.inKakao(navigator.userAgent)) {
      // 링크를 쓰지 않은 채 밖에서 연다. 안 열리면 학생이 버튼으로 다시 열거나 여기서 바로 들어간다.
      const box = document.getElementById("student-invite-kakao");
      const open = document.getElementById("student-invite-external");
      box.hidden = false;
      open.href = SI.externalUrl(location.href);
      location.href = open.href;
      return;
    }
    document.getElementById("student-invite-entry").requestSubmit();
  }

  document.addEventListener("visibilitychange", enterStudentApp);
  document.addEventListener("prerenderingchange", enterStudentApp);
  enterStudentApp();
})();
