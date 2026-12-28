package f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth;

import f2r.tutor_solution.private_tutor_solution_back.program.NaverLoginStartController;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.web.util.WebUtils;

/** 네이버 로그인이 안 됐을 때 사람이 보는 화면(카페 회원 제보 2026-12-29: 흰 화면에 글자만 보였다). 까닭은 서버 기록에만 남긴다. */
public final class NaverLoginFailurePage {
  private static final String START = "/auth/naver/start";

  private NaverLoginFailurePage() {}

  public static void write(HttpServletRequest request, HttpServletResponse response, int status) throws IOException {
    response.setStatus(status);
    response.setContentType("text/html;charset=UTF-8");
    response.setHeader("Cache-Control", "no-store");
    response.getWriter().write("""
        <!doctype html>
        <html lang="ko">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
          <meta name="robots" content="noindex,nofollow">
          <title>네이버 로그인</title>
          <link rel="stylesheet" href="/css/codi_member_consent.css?v=4">
          <link rel="stylesheet" href="/css/account_menu.css">
        </head>
        <body>
          <main>
            <h1>로그인을 마치지 못했습니다</h1>
            <p>아래 단추를 눌러 한 번 더 로그인해 주세요.</p>
            <a class="login-modal-naver" href="%s"><span>네이버로 다시 로그인</span></a>
          </main>
        </body>
        </html>
        """.formatted(retry(request)));
  }

  /** 처음 가려던 화면을 잇는다. 쿠키 값은 우리 사이트 화면일 때만 쓴다. */
  private static String retry(HttpServletRequest request) {
    var cookie = WebUtils.getCookie(request, NaverOAuth2LoginSuccessHandler.RETURN_URL_COOKIE);
    if (cookie == null) return START;
    try {
      String url = URLDecoder.decode(cookie.getValue(), StandardCharsets.UTF_8);
      return NaverLoginStartController.isAllowedReturnUrl(url) ? START + "?returnUrl=" + URLEncoder.encode(url, StandardCharsets.UTF_8) : START;
    } catch (IllegalArgumentException broken) {
      return START;
    }
  }
}
