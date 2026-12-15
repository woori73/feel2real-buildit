package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 코디 시연 학원(가명 학원)을 정한다. 0이면 시연 기능은 모두 꺼진다.
 * <ol>
 *   <li>{@code buildit.codi-demo.academy-id}가 0보다 크면 그 학원(명시 지정이 우선).</li>
 *   <li>아니면 {@code buildit.codi-demo.owner-login-id} 계정이 TUTOR로 가진 학원. 학원 id는 마이그레이션이
 *       운영에서 만들기 전에는 알 수 없어서, 정확한 로그인 ID로 찾는다. 그 계정이 없으면 꺼짐.</li>
 * </ol>
 */
@Component
public class CodiDemoAcademy {
  private final AcademyRepository academies;
  private long academyId;
  private final String ownerLoginId;
  private volatile long resolved;

  @Autowired
  public CodiDemoAcademy(AcademyRepository academies,
      @Value("${buildit.codi-demo.academy-id:0}") long academyId,
      @Value("${buildit.codi-demo.owner-login-id:}") String ownerLoginId) {
    this.academies = academies;
    this.academyId = academyId;
    this.ownerLoginId = ownerLoginId == null ? "" : ownerLoginId.strip();
  }

  /** 시험용: 학원 id를 바로 정한다. */
  public static CodiDemoAcademy fixed(long academyId) {
    return new CodiDemoAcademy(null, academyId, "");
  }

  /** 시연 학원 id. 없으면 0. */
  public long id() {
    if (academyId > 0) return academyId;
    if (resolved > 0) return resolved;
    if (ownerLoginId.isEmpty() || academies == null) return 0;
    long found = academies.findAcademyIdByTutorLoginIdAndRole(ownerLoginId, Role.TUTOR).orElse(0L);
    if (found > 0) resolved = found;
    return found;
  }

  public boolean is(long academy) {
    return academy > 0 && academy == id();
  }

  /** 이 사용자가 시연 학원을 가진 TUTOR면 그 학원 id, 아니면 null. */
  public Long ownedBy(Long userId) {
    if (userId == null || academies == null) return null;
    long id = id();
    if (id <= 0) return null;
    return academies.findAcademyIdByTutorUserIdAndRole(userId, Role.TUTOR).filter(a -> a == id).orElse(null);
  }
}
