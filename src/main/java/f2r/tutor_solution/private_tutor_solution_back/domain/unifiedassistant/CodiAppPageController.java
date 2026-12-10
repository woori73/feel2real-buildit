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
  // 「자동」이 실제로 쓰는 공급자(CodiBrain과 같은 설정). 고급 설정 선택 상자의 「자동」 글자에만 쓴다.
  @Value("${codi.default-brain:chatgpt}")
  private String defaultBrain = "chatgpt";

  /** 서버 기본이 ChatGPT면 「자동 (ChatGPT)」, 아니면 「자동」. */
  static String autoBrainLabel(String defaultBrain) {
    return CodiBrain.CHATGPT.equalsIgnoreCase(defaultBrain == null ? "" : defaultBrain.strip()) ? "자동 (ChatGPT)" : "자동";
  }

  @GetMapping("/codi")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response,
      @CookieValue(name="codi_setup_later", defaultValue="") String later, Model model) {
    response.setHeader("Cache-Control", "no-store");
    Long workspace = access.workspace(principal);
    if (workspace == null) return "codi_start";
    model.addAttribute("kakaoKey", kakaoKey.strip());
    model.addAttribute("autoBrainLabel", autoBrainLabel(defaultBrain));
    model.addAttribute("lgPilot", f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ.pilotAcademy(workspace));
    if (workspace == CodiAppAccess.PERSONAL) {
      // 업무 공간 없는 개인 비서: 학원 세팅·학원 도구 없이 대화·기억만.
      model.addAttribute("personal", true);
      return "codi_chat";
    }
    var progress = setup.progress(principal.forCodiAcademy(workspace));
    model.addAttribute("setupCount", progress.count());
    model.addAttribute("personal", false);
    return progress.ready() || later.equals(principal.userId() + "-" + workspace) ? "codi_chat" : "codi_setup";
  }

  /** ☰ 설정 「데이터와 개인 정보」: 코디가 실제로 하는 일만 쉬운 말로. 개인 비서면 학원용 줄(금고·연락처)은 숨긴다. */
  @GetMapping("/codi/privacy")
  String privacy(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response, Model model) {
    response.setHeader("Cache-Control", "private, no-store");
    model.addAttribute("personal", access.requireWorkspace(principal) == CodiAppAccess.PERSONAL);
    return "codi_privacy";
  }

  @GetMapping("/codi/setup")
  String setup(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    access.requireAcademy(principal);
    return "codi_setup";
  }
}
