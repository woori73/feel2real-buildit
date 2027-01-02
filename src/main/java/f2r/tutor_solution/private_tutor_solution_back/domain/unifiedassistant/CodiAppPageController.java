package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTaxCalendar;
import f2r.tutor_solution.private_tutor_solution_back.domain.govsupport.SmallBizSupport2027;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequiredArgsConstructor
class CodiAppPageController {
  private static final EasyTaxCalendar TAX = new EasyTaxCalendar();
  private final CodiAppAccess access;
  private final CodiFirstSetup setup;
  private final CodiMemberConsentRepository consents;
  // 위쪽 「초대」 버튼이 카카오톡 공유 창을 열 때 쓰는 공개 JavaScript 키(비밀값 아님). 없으면 휴대폰 공유·링크 복사로 대신한다.
  @Value("${app.kakao.share.javascript-key:}")
  private String kakaoKey = "";
  @Value("${app.mcp.public-base-url:https://feel2real.co.kr}")
  private String mcpBase = "https://feel2real.co.kr";

  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private org.springframework.beans.factory.ObjectProvider<CodiMemberPhone> memberPhone;

  @org.springframework.beans.factory.annotation.Autowired(required = false) private CodiMemberChat memberChat;

  @org.springframework.beans.factory.annotation.Autowired(required = false) private CodiMemberNumbers numbers;

  @GetMapping("/codi")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response,
      @CookieValue(name="codi_setup_later", defaultValue="") String later,
      @RequestParam(name="consent", defaultValue="false") boolean changeConsent, Model model) {
    response.setHeader("Cache-Control", "no-store");
    Long workspace = access.workspace(principal);
    if (workspace == null) {
      if (access.seatTakenByOther(principal)) model.addAttribute("seatTaken", CodiPhoneSeat.TAKEN);
      return "codi_start";
    }
    boolean member = access.member(principal);
    if (member) {
      // 회원은 들어오면 바로 질문한다(원장 지시 2026-12-23: 첫 답까지 누르는 횟수 줄이기). 사용 기록 동의는 모두 선택이라
      // 회원이 대화 아래 링크로 열 때만 묻고, 답하기 전에는 동의하지 않은 것으로 둔다.
      var answer = consents.findFirstByUserIdOrderByIdDesc(principal.userId()).orElse(null);
      boolean current = answer != null && answer.noticeVersion == CodiMemberConsent.NOTICE_VERSION;
      if (changeConsent) {
        // 안내문이 바뀌었으면 예전에 고른 칸을 미리 체크하지 않는다.
        model.addAttribute("picked", current ? answer.picked() : null);
        model.addAttribute("noticeVersion", CodiMemberConsent.NOTICE_VERSION);
        return "codi_member_consent";
      }
    }
    model.addAttribute("operator", "ADMIN".equals(principal.role())); // 「회원 충전」 단추
    model.addAttribute("kakaoKey", kakaoKey.strip());
    model.addAttribute("lgPilot", f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ.pilotAcademy(workspace));
    if (workspace == CodiAppAccess.PERSONAL) {
      // 업무 공간 없는 개인 비서: 학원 세팅·학원 도구 없이 대화·기억만.
      model.addAttribute("personal", true);
      model.addAttribute("member", member);
      return "codi_chat";
    }
    var progress = setup.progress(principal.forCodiAcademy(workspace));
    model.addAttribute("personal", false);
    return progress.ready() || later.equals(principal.userId() + "-" + workspace) ? "codi_chat" : "codi_setup";
  }

  /**
   * 카페 회원에게 주는 링크 하나. 로그인 전이면 설치 화면을 먼저 보여 주고(아이폰은 설치한 앱의 로그인이 따로라서),
   * 설치한 앱(app=1)에서 열면 네이버 로그인으로 보낸다. 회원이면 회원 첫 화면, 원장은 코디로 간다. 일반회원에게 열기 전이거나 감사회원 확인(thanks)을 누르면 카페 닉네임 한 칸을 보여 준다.
   */
  @GetMapping("/codi/in")
  String enter(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam(name = "app", defaultValue = "false") boolean app,
      @RequestParam(name = "thanks", defaultValue = "false") boolean confirm,
      @RequestHeader(name = "User-Agent", defaultValue = "") String userAgent, HttpServletResponse response, Model model) {
    response.setHeader("Cache-Control", "no-store");
    if (app) CodiMemberGate.enter(response);
    // 회원 앱 0.4.75부터: 브라우저에 이미 된 네이버 로그인을 쓴다(비밀번호를 다시 넣지 않게). 예전 앱·홈 화면 설치는 앱 안 로그인.
    if (principal == null && app && userAgent.contains("F2RMember/")) return "codi_member_login";
    // 앱의 첫 화면(https://localhost)이 출발지로 네이버까지 넘어가면 네이버가 「서비스 설정에 오류」로 막는다(2026-12-25 실제 휴대폰).
    if (principal == null && app) response.setHeader("Referrer-Policy", "no-referrer");
    if (principal == null) return app ? "redirect:/auth/naver/start?returnUrl=%2Fcodi%2Fin" : "codi_member_start";
    if (!access.member(principal)) return "STUDENT".equals(principal.role()) ? "codi_member_enter" : "redirect:/codi";
    boolean thanks = access.thanks(principal);
    if (confirm && !thanks) return "codi_member_enter"; // 일반회원이 감사회원 확인을 누름
    model.addAttribute("thanks", thanks);
    model.addAttribute("left", memberChat == null ? "" : memberChat.left(principal, java.time.Instant.now()));
    model.addAttribute("closed", memberChat == null ? "" : memberChat.closed(principal, java.time.Instant.now()));
    var phone = memberPhone == null ? null : memberPhone.getIfAvailable();
    model.addAttribute("memberPhone", phone != null && phone.open(principal));
    model.addAttribute("mcpUrl", mcpBase + "/mcp/jipijigi");
    var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
    model.addAttribute("today", today);
    model.addAttribute("supports", SmallBizSupport2027.firstFor(SmallBizSupport2027.supports(), "희망리턴패키지"));
    model.addAttribute("loans", SmallBizSupport2027.firstFor(SmallBizSupport2027.loans(), "재도전 특별자금"));
    model.addAttribute("nextSupport", SmallBizSupport2027.next(today));
    model.addAttribute("loanNotice", SmallBizSupport2027.LOAN_NOTICE);
    model.addAttribute("supportNotice", SmallBizSupport2027.SUPPORT_NOTICE);
    model.addAttribute("taxDates", TAX.shop(today));
    if (numbers != null) numbers.record(principal.userId(), CodiMemberNumbers.OPEN);
    return "codi_member_home";
  }

  @GetMapping("/codi/setup")
  String setup(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    access.requireAcademy(principal);
    return "codi_setup";
  }
}
