package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 학원 업무 도구 권한. 모든 학원 원장(TUTOR)이 자기 학원 데이터로 쓴다(데이터 범위는 서비스의 allowedBusiness·requireLinkedStudent가 막는다).
 * tutor-user-ids는 안내문(allowsNotice)만 좁힌다. TUTOR를 ADMIN으로 올리지 않는다.
 */
@Component
public class CoordinatorMcpPolicy {
  private final Set<String> tutorIds;

  public CoordinatorMcpPolicy(@Value("${app.mcp.tutor-user-ids:}") String ids) {
    tutorIds = Arrays.stream(ids.split("[\\s,]+"))
        .filter(id -> id.matches("[1-9][0-9]*")).collect(Collectors.toUnmodifiableSet());
  }

  /** Preserve existing notice-only owners in production; a configured pilot list narrows them. */
  public boolean allowsNotice(AuthenticatedPrincipal p) {
    return p != null && ("ADMIN".equals(p.role()) || "TUTOR".equals(p.role())
        && (tutorIds.isEmpty() || tutorIds.contains(String.valueOf(p.userId()))));
  }

  public static boolean allowsOnboarding(AuthenticatedPrincipal p) {
    return p != null && ("ADMIN".equals(p.role()) || "TUTOR".equals(p.role()));
  }

  public boolean allows(AuthenticatedPrincipal p) {
    return allowsOnboarding(p);
  }

  /** F2R 비용(GPU 등)이 드는 도구: 관리자와 tutor-user-ids에 적힌 시범 원장만. */
  public boolean allowsPilot(AuthenticatedPrincipal p) {
    return p != null && ("ADMIN".equals(p.role())
        || "TUTOR".equals(p.role()) && tutorIds.contains(String.valueOf(p.userId())));
  }
}
