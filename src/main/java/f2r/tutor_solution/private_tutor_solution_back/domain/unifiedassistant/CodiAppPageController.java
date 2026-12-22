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
  @Value("${app.mcp.public-base-url:https://feel2real.co.kr}")
  private String mcpBase = "https://feel2real.co.kr";

  @GetMapping("/codi")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response,
      @CookieValue(name="codi_setup_later", defaultValue="") String later, Model model) {
    response.setHeader("Cache-Control", "no-store");
    Long workspace = access.workspace(principal);
    if (workspace == null) {
      if (access.seatTakenByOther(principal)) model.addAttribute("seatTaken", CodiPhoneSeat.TAKEN);
      return "codi_start";
    }
    model.addAttribute("kakaoKey", kakaoKey.strip());
    model.addAttribute("lgPilot", f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ.pilotAcademy(workspace));
    if (workspace == CodiAppAccess.PERSONAL) {
      // 업무 공간 없는 개인 비서: 학원 세팅·학원 도구 없이 대화·기억만.
      model.addAttribute("personal", true);
      model.addAttribute("member", access.member(principal));
      model.addAttribute("mcpUrl", mcpBase + "/mcp");
      return "codi_chat";
    }
    var progress = setup.progress(principal.forCodiAcademy(workspace));
    model.addAttribute("personal", false);
    return progress.ready() || later.equals(principal.userId() + "-" + workspace) ? "codi_chat" : "codi_setup";
  }

  @GetMapping("/codi/setup")
  String setup(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    access.requireAcademy(principal);
    return "codi_setup";
  }
}
