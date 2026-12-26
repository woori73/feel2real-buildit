package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.service.NewStartEntitlementService;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.util.WebUtils;

/**
 * 카페 회원(전자책 구매 = 감사회원)에게 코디를 여는 문(원장 지시 2026-12-22 「회원용 연결 만들기」).
 *
 * <p>감사회원 확인은 NewStart 감사회원 권한 하나만 쓴다: 권한을 회수하면 다음 요청부터 일반회원이 된다. 회원은 개인 비서(대화)만 쓰고
 * 학원 업무·비서방·금고는 열리지 않는다. 재원생 앱 로그인(STUDENT_APP)은 들어오지 않는다.
 */
@Component("codiMemberGate")
public class CodiMemberGate {
  /** 「F2R 채무조정」 앱으로 들어왔다는 표시(앱을 끄면 사라진다). */
  static final String VIEW = "codi_member_view";
  private final ObjectProvider<NewStartEntitlementService> entitlements;
  private final boolean enabled;
  private java.time.LocalDate generalFrom;

  public CodiMemberGate(ObjectProvider<NewStartEntitlementService> entitlements,
      @Value("${buildit.codi-app.members-enabled:true}") boolean enabled) {
    this.entitlements = entitlements;
    this.enabled = enabled;
  }

  /** 일반회원에게 여는 한국 날짜. 비우면 감사회원만 들어온다. */
  @org.springframework.beans.factory.annotation.Autowired
  void openGeneral(@Value("${buildit.codi-app.general-from:}") String from) {
    this.generalFrom = from.isBlank() ? null : java.time.LocalDate.parse(from.strip());
  }

  /** 회원 앱을 쓸 수 있는가: 감사회원, 그리고 여는 날부터는 홈페이지에 로그인한 일반회원(원장 지시 2026-12-26). */
  public boolean allows(Object principal) {
    return thanks(principal) || enabled && general(principal, java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")));
  }

  boolean general(Object principal, java.time.LocalDate todayKst) {
    return generalFrom != null && !todayKst.isBefore(generalFrom) && principal instanceof AuthenticatedPrincipal p
        && "STUDENT".equals(p.role()) && p.userId() != null && p.userId() > 0;
  }

  /**
   * 감사회원이면 true(하루 횟수, 다른 AI 비서 연결, 코디 손을 더 넓게 쓴다). 원장·관리자는 자기 길로 들어오므로 false지만, 「F2R 채무조정」 앱 안에서는 회원과 똑같은 화면을
   * 본다(원장 지시 2026-12-25 「내 네이버 로그인으로 받아서 기능 확인」).
   */
  public boolean thanks(Object principal) {
    if (!enabled || !(principal instanceof AuthenticatedPrincipal p) || !"STUDENT".equals(p.role()) && !viewing()) return false;
    var service = entitlements.getIfAvailable();
    return service != null && service.isThanksMember(p);
  }

  /** 운영자가 회원 앱을 여는 날 전에 미리 써 보는 중인가: 시작 날짜와 하루 횟수를 따지지 않는다. */
  boolean preview(Object principal) {
    return principal instanceof AuthenticatedPrincipal p && "ADMIN".equals(p.role()) && allows(p);
  }

  /** 지금 요청이 회원 앱에서 왔는가. 답을 만드는 뒤 작업에는 {@link CodiTurnJobs}가 표시를 옮겨 준다. */
  static boolean viewing() {
    if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) return false;
    var request = attrs.getRequest();
    return request.getAttribute(VIEW) != null || WebUtils.getCookie(request, VIEW) != null;
  }

  /** 회원 앱의 첫 화면(app=1)을 앱이 열었으면 표시를 남긴다. 로그인하고 돌아와도 남아 있다. */
  static void enter(HttpServletResponse response) {
    if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) return;
    var request = attrs.getRequest();
    if (!Objects.toString(request.getHeader("User-Agent"), "").contains("CodiApp/")) return;
    request.setAttribute(VIEW, true);
    response.addHeader("Set-Cookie", ResponseCookie.from(VIEW, "1").path("/").httpOnly(true).secure(request.isSecure())
        .sameSite("Lax").build().toString());
  }
}
