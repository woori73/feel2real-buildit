package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.service.NewStartEntitlementService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 카페 회원(전자책 구매 = 감사회원)에게 코디를 여는 문(원장 지시 2026-12-22 「회원용 연결 만들기」).
 *
 * <p>확인은 NewStart 감사회원 권한 하나만 쓴다: 권한을 회수하면 다음 요청부터 바로 닫힌다. 회원은 개인 비서(대화)만 쓰고
 * 학원 업무·비서방·금고는 열리지 않는다. 재원생처럼 감사회원이 아닌 일반 계정은 지금처럼 닫혀 있다.
 */
@Component("codiMemberGate")
public class CodiMemberGate {
  private final ObjectProvider<NewStartEntitlementService> entitlements;
  private final boolean enabled;

  public CodiMemberGate(ObjectProvider<NewStartEntitlementService> entitlements,
      @Value("${buildit.codi-app.members-enabled:true}") boolean enabled) {
    this.entitlements = entitlements;
    this.enabled = enabled;
  }

  /** 감사회원인 일반 회원이면 true. 원장·관리자는 자기 길로 들어오므로 false. */
  public boolean allows(Object principal) {
    if (!enabled || !(principal instanceof AuthenticatedPrincipal p) || !"STUDENT".equals(p.role())) return false;
    var service = entitlements.getIfAvailable();
    return service != null && service.isThanksMember(p);
  }
}
