package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Explicit pilot opt-in. Empty by default, including production. Never promotes a TUTOR to ADMIN. */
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
    return p != null && ("ADMIN".equals(p.role())
        || "TUTOR".equals(p.role()) && tutorIds.contains(String.valueOf(p.userId())));
  }
}
