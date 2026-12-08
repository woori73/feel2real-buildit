package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CodiAppAccess {
  static final String PREPARING = "이 학원의 코디 업무는 준비 중입니다.";
  private final AcademyAssistantAdapter academy;
  private final Set<Long> academyIds;

  CodiAppAccess(AcademyAssistantAdapter academy,
      @Value("${buildit.codi-app.academy-ids:}") Set<Long> academyIds) {
    this.academy = academy;
    this.academyIds = Set.copyOf(academyIds);
  }

  public Long enabledAcademy(AuthenticatedPrincipal principal) {
    if (academyIds.isEmpty() || principal == null || !("TUTOR".equals(principal.role()) || "ADMIN".equals(principal.role()))) return null;
    try {
      long id = academy.codiOwnerAcademyId(principal);
      return academyIds.contains(id) ? id : null;
    } catch (ResponseStatusException e) {
      if (e.getStatusCode() == HttpStatus.FORBIDDEN || e.getStatusCode() == HttpStatus.NOT_FOUND) return null;
      throw e;
    } catch (AccessDeniedException e) {
      return null;
    }
  }

  static final class NotReady extends AccessDeniedException {
    NotReady() { super(PREPARING); }
  }

  public long requireAcademy(AuthenticatedPrincipal principal) {
    Long id = enabledAcademy(principal);
    if (id == null) throw new NotReady();
    return id;
  }
}
