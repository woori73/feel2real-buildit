package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
class CodiAppPageController {
  private final CodiAppAccess access;
  private final CodiFirstSetup setup;
  // 위쪽 「초대」 버튼이 카카오톡 공유 창을 열 때 쓰는 공개 JavaScript 키(비밀값 아님). 없으면 휴대폰 공유·링크 복사로 대신한다.
  @Value("${app.kakao.share.javascript-key:}")
  private String kakaoKey = "";

  @GetMapping("/codi")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response,
      @CookieValue(name="codi_setup_later", defaultValue="") String later, Model model) {
    response.setHeader("Cache-Control", "no-store");
    Long academy = access.enabledAcademy(principal);
    if (academy == null) return "codi_start";
    var progress = setup.progress(principal.forCodiAcademy(academy));
    model.addAttribute("setupCount", progress.count());
    model.addAttribute("kakaoKey", kakaoKey.strip());
    return progress.ready() || later.equals(principal.userId() + "-" + academy) ? "codi_chat" : "codi_setup";
  }

  @GetMapping("/codi/setup")
  String setup(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    access.requireAcademy(principal);
    return "codi_setup";
  }
}
