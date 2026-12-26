package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 원장이 초대한 선생님과 그 권한(원장 지시 2026-12-26). 학생과 이야기는 연결되면 바로, 출결·수납은 그 학원 원장이 켠 선생님만 쓴다.
 * 장부는 원장만 쓴다. 그래서 {@link EasyTutorAccessService}(장부·학생부 등 원장 권한)는 넓히지 않고, 여는 곳에서만 이 서비스로 확인한다.
 */
@Service
@RequiredArgsConstructor
public class AcademyStaff {
  public enum Right { TALK, ATTENDANCE, TUITION }

  /** 이 사람이 일할 수 있는 학원. owner = 그 학원 원장(또는 관리자). */
  public record Place(Long businessId, String name, boolean owner) {}
  /** 첫 화면에 보일 것. owner가 아니면 장부·초대가 없다. */
  public record Menu(boolean owner, boolean attendance, boolean tuition) {}
  public record Row(Long staffId, String name, boolean joined, boolean attendance, boolean tuition) {}
  public record Invite(Long staffId, String name, String path) {}
  public enum State { OPEN, MINE, GONE }
  public record Offer(State state, String academy) {}

  private final EasyTutorAccessService access;
  private final AcademyRepository academies;
  private final EasyBusinessRepository businesses;
  private final AcademyStaffRepository staff;
  private final TeacherAppPushTargetRepository phones;
  private final UserRepository users;
  private final PointService points;
  private final SecureRandom random = new SecureRandom();

  // ---------------------------------------------------------------- 권한 확인

  @Transactional(readOnly = true)
  public List<Place> places(AuthenticatedPrincipal p, Right right) {
    var joined = joined(p);
    var out = new ArrayList<Place>();
    if (joined.isEmpty() || owns(p)) access.allowedBusinesses(p).forEach(b -> out.add(new Place(b.businessId(), b.name(), true)));
    for (var s : joined) {
      if (!allows(s, right) || out.stream().anyMatch(b -> b.businessId().equals(s.getBusinessId()))) continue;
      businesses.findById(s.getBusinessId()).filter(EasyBusiness::isActive)
          .ifPresent(b -> out.add(new Place(b.getBusinessId(), b.getName(), false)));
    }
    return out;
  }

  /** 원장이거나 이 권한을 받은 선생님이 아니면 막는다. */
  @Transactional(readOnly = true)
  public void require(AuthenticatedPrincipal p, Long businessId, Right right) {
    if (!allowedAsStaff(p, businessId, right)) access.requireAllowedBusiness(p, businessId);
  }

  @Transactional(readOnly = true)
  public boolean allowedAsStaff(AuthenticatedPrincipal p, Long businessId, Right right) {
    return joined(p).stream().anyMatch(s -> s.getBusinessId().equals(businessId) && allows(s, right))
        && businesses.findById(businessId).filter(EasyBusiness::isActive).isPresent();
  }

  /** 자기 학원이 없고 다른 학원에 초대받은 선생님만 단추를 줄인다. 아직 학원을 등록하지 않은 원장은 그대로 둔다. */
  @Transactional(readOnly = true)
  public Menu menu(AuthenticatedPrincipal p) {
    var joined = joined(p);
    if (joined.isEmpty() || owns(p)) return new Menu(true, true, true);
    return new Menu(false, joined.stream().anyMatch(AcademyStaffMember::isCanAttendance), joined.stream().anyMatch(AcademyStaffMember::isCanTuition));
  }

  private List<AcademyStaffMember> joined(AuthenticatedPrincipal p) {
    if (p == null || p.userId() == null || p.codiAcademyId() != null || !"TUTOR".equals(p.role())) return List.of();
    return staff.findByUserIdAndStatusOrderByStaffId(p.userId(), AcademyStaffMember.ACTIVE);
  }

  private boolean owns(AuthenticatedPrincipal p) {
    return academies.findByTutor_UserId(p.userId()).isPresent();
  }

  private static boolean allows(AcademyStaffMember s, Right right) {
    return switch (right) {
      case TALK -> true;
      case ATTENDANCE -> s.isCanAttendance();
      case TUITION -> s.isCanTuition();
    };
  }

  // ---------------------------------------------------------------- 원장: 초대·권한·끊기

  @Transactional(readOnly = true)
  public List<Row> list(AuthenticatedPrincipal p, Long businessId) {
    access.requireAllowedBusiness(p, businessId);
    return staff.findByBusinessIdAndStatusNotOrderByStaffId(businessId, AcademyStaffMember.ENDED).stream()
        .map(s -> new Row(s.getStaffId(), s.getName(), AcademyStaffMember.ACTIVE.equals(s.getStatus()), s.isCanAttendance(), s.isCanTuition())).toList();
  }

  @Transactional
  public Invite invite(AuthenticatedPrincipal p, Long businessId, String name) {
    access.requireAllowedBusiness(p, businessId);
    String who = name == null ? "" : name.strip();
    if (who.isEmpty() || who.length() > 30) throw problem(HttpStatus.BAD_REQUEST, "선생님 이름을 적어 주세요.");
    String token = token();
    var saved = staff.save(new AcademyStaffMember(businessId, who, StudentCodiPush.hash(token), p.userId(), now()));
    return new Invite(saved.getStaffId(), who, "/t/" + token);
  }

  /** 링크 원문을 저장하지 않으므로 다시 보낼 때 새로 만든다. 앞서 만든 링크는 그때부터 열리지 않는다. */
  @Transactional
  public Invite again(AuthenticatedPrincipal p, Long businessId, Long staffId) {
    var s = mine(p, businessId, staffId);
    if (!AcademyStaffMember.INVITED.equals(s.getStatus())) throw problem(HttpStatus.CONFLICT, "이미 들어온 선생님이에요.");
    String token = token();
    s.newLink(StudentCodiPush.hash(token));
    return new Invite(staffId, s.getName(), "/t/" + token);
  }

  @Transactional
  public void allow(AuthenticatedPrincipal p, Long businessId, Long staffId, boolean attendance, boolean tuition) {
    mine(p, businessId, staffId).allow(attendance, tuition);
  }

  /** 끊으면 그 순간부터 학생 글·출결·수납이 막히고 학생 글 알림도 가지 않는다. 남긴 기록은 그대로다. */
  @Transactional
  public void end(AuthenticatedPrincipal p, Long businessId, Long staffId) {
    var s = mine(p, businessId, staffId);
    if (s.getUserId() != null) phones.deleteByUserIdAndBusinessId(s.getUserId(), businessId);
    s.end(now());
  }

  private AcademyStaffMember mine(AuthenticatedPrincipal p, Long businessId, Long staffId) {
    access.requireAllowedBusiness(p, businessId);
    return staff.findById(staffId).filter(s -> s.getBusinessId().equals(businessId) && !AcademyStaffMember.ENDED.equals(s.getStatus()))
        .orElseThrow(() -> problem(HttpStatus.NOT_FOUND, "우리 학원 선생님이 아니에요."));
  }

  // ---------------------------------------------------------------- 선생님: 초대 받기

  @Transactional(readOnly = true)
  public Offer offer(String token, Long userId) {
    var s = staff.findByTokenHash(StudentCodiPush.hash(token)).filter(x -> !AcademyStaffMember.ENDED.equals(x.getStatus()));
    if (s.isEmpty()) return new Offer(State.GONE, null);
    if (AcademyStaffMember.ACTIVE.equals(s.get().getStatus())) {
      return new Offer(Objects.equals(s.get().getUserId(), userId) ? State.MINE : State.GONE, null);
    }
    return new Offer(State.OPEN, businesses.findById(s.get().getBusinessId()).map(EasyBusiness::getName).orElse(""));
  }

  /**
   * 초대를 받는다. 학생으로 쓰던 계정은 선생님 계정으로 바꾼다(강사 가입은 누구에게나 열려 있어 권한이 넓어지지 않는다).
   * @return 연결된 계정. 이미 쓴 링크거나 끊은 초대면 비어 있다.
   */
  @Transactional
  public Optional<User> accept(String token, Long userId) {
    var s = staff.findLockedByTokenHash(StudentCodiPush.hash(token)).orElse(null);
    User user = users.findById(userId).orElseThrow();
    if (s == null || AcademyStaffMember.ENDED.equals(s.getStatus())) return Optional.empty();
    if (AcademyStaffMember.ACTIVE.equals(s.getStatus())) return Objects.equals(s.getUserId(), userId) ? Optional.of(user) : Optional.empty();
    if (user.getRole() == Role.ADMIN || academies.findByTutor_UserId(userId).filter(a -> access.linked(a.getAcademyId(), s.getBusinessId())).isPresent()) {
      throw problem(HttpStatus.CONFLICT, "이 학원의 원장 계정이에요. 선생님 계정으로 열어 주세요.");
    }
    if (staff.findByUserIdAndStatusOrderByStaffId(userId, AcademyStaffMember.ACTIVE).stream().anyMatch(x -> x.getBusinessId().equals(s.getBusinessId()))) {
      s.end(now()); // 이미 연결된 선생님이 새 초대를 눌렀다. 켜 둔 권한은 그대로 두고 남는 초대만 지운다.
      return Optional.of(user);
    }
    // 우리 학원 사람은 추천 포인트에서 뺀다(원장 확정 2026-12-26). 추천한 사람이 원장이거나 같은 학원 선생님이면 안 쓴 만큼 거둔다.
    takeBackReward(s.getBusinessId(), s.getInvitedBy(), userId);
    user.becomeTutor();
    s.join(userId, now());
    return Optional.of(user);
  }

  /** 새로 연결된 사람(선생님·학생)을 이 학원 사람이 추천했으면 그 추천 포인트를 안 쓴 만큼 거둔다. */
  void takeBackReward(Long businessId, Long owner, Long joined) {
    points.cancelInviteReward(owner, joined);
    staff.findByBusinessIdAndStatusNotOrderByStaffId(businessId, AcademyStaffMember.ENDED).stream()
        .map(AcademyStaffMember::getUserId).filter(Objects::nonNull).forEach(colleague -> points.cancelInviteReward(colleague, joined));
  }

  private String token() {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static LocalDateTime now() { return LocalDateTime.now(KstTime.ZONE); }

  private static ResponseStatusException problem(HttpStatus status, String message) {
    return new ResponseStatusException(status, message);
  }
}
