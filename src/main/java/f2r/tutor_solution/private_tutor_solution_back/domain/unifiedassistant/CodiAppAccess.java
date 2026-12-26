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
 * 코디 앱을 누구에게 여는지 정한다. 원장 승인 없이 아무 학원이나 열리지 않게, 열리는 길은 둘뿐이다.
 * <ul>
 *   <li>「초대 가입」: 코디 사용자의 초대 링크로 새로 가입한 계정(codi_invite_joins에 기록됨).</li>
 *   <li>「관리자 켬」: 설정 {@code buildit.codi-app.academy-ids}에 넣은 학원.</li>
 *   <li>「시연 학원」: 설정으로 정한 가명 시연 학원({@link CodiDemoAcademy})을 가진 TUTOR 원장.</li>
 *   <li>「휴대폰당 1계정」(원장 확정 2026-12-16, {@code buildit.codi-app.open-all}): 위에 없는 원장 계정도 연다. 한 휴대폰에서는
 *       처음 코디를 연 계정 하나만({@link CodiPhoneSeat}).</li>
 * </ul>
 * 설정 {@code buildit.codi-app.disabled-academy-ids}는 관리자 강제 끄기로, 위 두 길보다 우선한다.
 * 개인 비서 끄기: {@code buildit.codi-app.personal-enabled=false}(전체) 또는 {@code disabled-user-ids}(계정별, 학원 원장 포함).
 * 업무 공간(원장 학원)이 없는 초대 사용자는 {@link #PERSONAL}(개인 비서)로 연다. 카페 감사회원({@link CodiMemberGate})도 개인 비서로만 연다.
 * 그 밖의 학생·학부모 계정은 아직 열지 않는다.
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
  private final CodiDemoAcademy demo;
  private CodiPhoneSeat seat;
  private CodiMemberGate members;
  private boolean openAll;
  private Set<Long> operatorIds = Set.of();

  @Autowired
  CodiAppAccess(AcademyAssistantAdapter academy, CodiInviteJoinRepository joins,
      @Value("${buildit.codi-app.academy-ids:}") Set<Long> academyIds,
      @Value("${buildit.codi-app.disabled-academy-ids:}") Set<Long> disabledIds,
      @Value("${buildit.codi-app.personal-enabled:true}") boolean personalEnabled,
      @Value("${buildit.codi-app.disabled-user-ids:}") Set<Long> disabledUserIds, CodiDemoAcademy demo,
      @Value("${buildit.codi-app.open-all:true}") boolean openAll, CodiPhoneSeat seat,
      @Value("${buildit.codi-app.operator-user-ids:}") Set<Long> operatorIds) {
    this(academy, joins::existsByInviteeUserId, academyIds, disabledIds, personalEnabled, disabledUserIds, demo);
    openPerPhone(openAll, seat);
    this.operatorIds = Set.copyOf(operatorIds);
  }

  @Autowired(required = false)
  CodiAppAccess members(CodiMemberGate members) {
    this.members = members;
    return this;
  }

  /** 회원 가운데 감사회원인가(기능과 하루 횟수를 넓힌다). */
  boolean thanks(AuthenticatedPrincipal principal) {
    return members != null && members.thanks(principal);
  }

  /** 회원 앱으로 들어온 계정인가(학원·비서방 메뉴를 감추는 데 쓴다). */
  boolean member(AuthenticatedPrincipal principal) {
    return members != null && members.allows(principal);
  }

  /** 운영자는 휴대폰당 1계정에서 빠진다(원장 2026-12-16 「운영자는 예외」): ADMIN 또는 설정한 운영자 계정. */
  boolean operator(AuthenticatedPrincipal principal) {
    return "ADMIN".equals(principal.role()) || operatorIds.contains(principal.userId());
  }

  CodiAppAccess operators(Set<Long> ids) {
    this.operatorIds = Set.copyOf(ids);
    return this;
  }

  /** 「휴대폰당 1계정」으로 모든 원장 계정을 연다(테스트·설정용). */
  CodiAppAccess openPerPhone(boolean openAll, CodiPhoneSeat seat) {
    this.openAll = openAll && seat != null;
    this.seat = seat;
    return this;
  }

  CodiAppAccess(AcademyAssistantAdapter academy, LongPredicate invited, Set<Long> academyIds, Set<Long> disabledIds) {
    this(academy, invited, academyIds, disabledIds, true, Set.of());
  }

  CodiAppAccess(AcademyAssistantAdapter academy, LongPredicate invited, Set<Long> academyIds, Set<Long> disabledIds,
      boolean personalEnabled, Set<Long> disabledUserIds) {
    this(academy, invited, academyIds, disabledIds, personalEnabled, disabledUserIds, null);
  }

  CodiAppAccess(AcademyAssistantAdapter academy, LongPredicate invited, Set<Long> academyIds, Set<Long> disabledIds,
      boolean personalEnabled, Set<Long> disabledUserIds, CodiDemoAcademy demo) {
    this.academy = academy;
    this.demo = demo;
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
    if (member(principal)) {
      return personalEnabled && !disabledUserIds.contains(principal.userId())
          && (seat == null || seat.allows(principal.userId())) ? PERSONAL : null;
    }
    if (principal == null || principal.userId() == null
        || !("TUTOR".equals(principal.role()) || "ADMIN".equals(principal.role()))) return null;
    if (disabledUserIds.contains(principal.userId())) return null;
    boolean byInvite = invited.test(principal.userId());
    Long demoAcademy = demo != null && "TUTOR".equals(principal.role()) ? demo.ownedBy(principal.userId()) : null;
    if (!openAll && !byInvite && academyIds.isEmpty() && demoAcademy == null) return null;
    Long id = ownerAcademy(principal);
    if (id != null && disabledIds.contains(id)) return null;
    boolean listed = byInvite || (id != null && (academyIds.contains(id) || id.equals(demoAcademy)));
    if (!listed && !(openAll && (operator(principal) || seat.allows(principal.userId())))) return null;
    if (id == null) return personalEnabled ? PERSONAL : null;
    return id;
  }

  /** 다른 계정이 이 휴대폰 자리를 가져서 코디가 닫혔는지(안내 문구용). */
  public boolean seatTakenByOther(AuthenticatedPrincipal principal) {
    if (!openAll || principal == null || principal.userId() == null || operator(principal)) return false;
    if (!(org.springframework.web.context.request.RequestContextHolder.getRequestAttributes()
        instanceof org.springframework.web.context.request.ServletRequestAttributes attrs)) return false;
    Long owner = seat.owner(attrs.getRequest());
    return owner != null && owner.longValue() != principal.userId();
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
