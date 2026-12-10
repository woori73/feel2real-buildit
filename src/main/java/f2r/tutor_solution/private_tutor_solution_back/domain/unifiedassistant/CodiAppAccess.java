package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.Set;
import java.util.function.LongPredicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 코디 앱을 누구에게 여는지 정한다(원장 결정 2026-12-10: 코디는 모두의 것).
 * <ul>
 *   <li>개인 비서({@link #PERSONAL}): 로그인한 모든 사용자에게 연다. 역할(학생·강사·관리자 등)과 상관없다.</li>
 *   <li>학원 업무 공간(학원 id): 학원 원장(TUTOR·ADMIN)에게만, 그리고 열리는 길은 둘뿐이다.
 *     「초대 가입」(codi_invite_joins) 또는 「관리자 켬」(설정 {@code buildit.codi-app.academy-ids}).</li>
 * </ul>
 * 학원 업무 공간이 열리지 않은 원장은 개인 비서로 연다. 학원 데이터는 업무 공간이 열린 학원에서만 쓴다.
 * 설정 {@code buildit.codi-app.disabled-academy-ids}는 학원 관리자 강제 끄기로 가장 우선한다(그 원장은 개인 비서로도 내려가지 않는다).
 * 개인 비서 끄기: {@code buildit.codi-app.personal-enabled=false}(전체) 또는 {@code disabled-user-ids}(계정별, 학원 원장 포함).
 */
@Service
public class CodiAppAccess {
  static final String PREPARING = "이 학원의 코디 업무는 준비 중입니다.";
  /** 업무 공간이 없는 개인 비서. 대화·기억 표의 academy_id 자리에 이 값을 쓴다(학원 id는 1부터). */
  public static final long PERSONAL = 0L;
  private final AcademyAssistantAdapter academy;
  private final LongPredicate invited;
  private final Set<Long> academyIds;
  private final Set<Long> disabledIds;
  private final boolean personalEnabled;
  private final Set<Long> disabledUserIds;

  @Autowired
  CodiAppAccess(AcademyAssistantAdapter academy, CodiInviteJoinRepository joins,
      @Value("${buildit.codi-app.academy-ids:}") Set<Long> academyIds,
      @Value("${buildit.codi-app.disabled-academy-ids:}") Set<Long> disabledIds,
      @Value("${buildit.codi-app.personal-enabled:true}") boolean personalEnabled,
      @Value("${buildit.codi-app.disabled-user-ids:}") Set<Long> disabledUserIds) {
    this(academy, joins::existsByInviteeUserId, academyIds, disabledIds, personalEnabled, disabledUserIds);
  }

  CodiAppAccess(AcademyAssistantAdapter academy, LongPredicate invited, Set<Long> academyIds, Set<Long> disabledIds) {
    this(academy, invited, academyIds, disabledIds, true, Set.of());
  }

  CodiAppAccess(AcademyAssistantAdapter academy, LongPredicate invited, Set<Long> academyIds, Set<Long> disabledIds,
      boolean personalEnabled, Set<Long> disabledUserIds) {
    this.academy = academy;
    this.invited = invited;
    this.academyIds = Set.copyOf(academyIds);
    this.disabledIds = Set.copyOf(disabledIds);
    this.personalEnabled = personalEnabled;
    this.disabledUserIds = Set.copyOf(disabledUserIds);
  }

  /** 관리자 켬 목록만 있는(초대 기록 없는) 구성. */
  CodiAppAccess(AcademyAssistantAdapter academy, Set<Long> academyIds) {
    this(academy, userId -> false, academyIds, Set.of());
  }

  /** 코디 업무 공간: 학원 id, {@link #PERSONAL}, 또는 열리지 않으면 null. */
  public Long workspace(AuthenticatedPrincipal principal) {
    if (principal == null || principal.userId() == null) return null;
    if (disabledUserIds.contains(principal.userId())) return null;
    if (academyRole(principal)) {
      boolean byInvite = invited.test(principal.userId());
      // 초대도 관리자 목록도 없으면 학원 업무 공간이 열릴 수 없으므로 학원 조회 없이 개인 비서로 간다.
      Long id = byInvite || !academyIds.isEmpty() ? ownerAcademy(principal) : null;
      if (id != null) {
        if (disabledIds.contains(id)) return null;
        if (byInvite || academyIds.contains(id)) return id;
      }
    }
    return personalEnabled ? PERSONAL : null;
  }

  /** 학원 업무 공간을 가질 수 있는 역할. 개인 비서는 역할과 상관없이 연다. */
  private static boolean academyRole(AuthenticatedPrincipal principal) {
    return "TUTOR".equals(principal.role()) || "ADMIN".equals(principal.role());
  }

  /** 학원 업무(출결·채점·수납·학생부 등)를 쓸 수 있는 학원 id. 개인 비서는 null. */
  public Long enabledAcademy(AuthenticatedPrincipal principal) {
    Long id = workspace(principal);
    return id == null || id == PERSONAL ? null : id;
  }

  private Long ownerAcademy(AuthenticatedPrincipal principal) {
    try {
      return academy.codiOwnerAcademyId(principal);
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

  /** 대화·기억처럼 업무 공간이 없어도 되는 기능. 학원 id 또는 {@link #PERSONAL}. */
  public long requireWorkspace(AuthenticatedPrincipal principal) {
    Long id = workspace(principal);
    if (id == null) throw new NotReady();
    return id;
  }
}
