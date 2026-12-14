package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AccountMailService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth.NaverBillingReauth;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.YearMonth;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
class CodiFirstSetup {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final AcademyRepository academies;
  private final EasyTutorAccessService access;
  private final EasyAcademyProvisioning provision;
  private final EasyBusinessRepository businesses;
  private final CoordIdentityRepository identities;
  private final EasyStudentRepository students;
  private final EasyClassRepository classes;
  private final EasyClassMemberRepository members;
  private final EasyAttendanceService attendance;
  private final CoordinatorService coordinator;
  private final CoordJobRepository jobs;
  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final AccountMailService accountMail;
  private final NaverBillingReauth naverReauth;
  private final AssistantAuditRepository audit;

  // Only CodiAppAccess supplies the academy on this request-scoped principal.
  private Long business(AuthenticatedPrincipal owner) {
    return access.allowedBusinesses(owner).stream().findFirst().map(b -> b.businessId()).orElse(null);
  }

  private long requireBusiness(AuthenticatedPrincipal owner) {
    Long id = business(owner);
    if (id == null) throw new IllegalStateException("먼저 학원 정보를 저장해 주세요.");
    return id;
  }

  record Progress(boolean academy, boolean classes, boolean students) {
    int count() { return (academy ? 1 : 0) + (classes ? 1 : 0) + (students ? 1 : 0); }
    boolean ready() { return academy && students; }
  }

  @Transactional(readOnly = true)
  public Progress progress(AuthenticatedPrincipal owner) {
    var academy = academies.findById(owner.codiAcademyId()).orElseThrow(CodiFirstSetup::denied);
    Long bid = business(owner);
    if (bid == null) return new Progress(false, false, false);
    var counts = identities.setupCounts(bid, YearMonth.now(KstTime.ZONE).toString());
    return new Progress(!academy.getName().isBlank(), counts.getClasses() > 0, counts.getEnrolled() > 0);
  }

  record Account(String bank, String maskedNumber, String holder) {
    static Account view(EasyBusiness.BillingAccount account) {
      return account == null ? null : new Account(account.bank(), account.maskedNumber(), account.holder());
    }
  }
  record Profile(String name, Account account, Account pendingAccount, OffsetDateTime pendingEffectiveAt,
      String billingReauthMethod, OffsetDateTime billingAccountRequestedAt) {}
  @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
  record ProfileInput(String name) {}
  record AccountChange(String bank, String number, String holder, String password) {
    @Override
    public String toString() { return "AccountChange[redacted]"; }
  }
  record Student(long id, String name, String school, int grade, Long monthlyFee, String memo, List<Long> classes) {}
  record Details(Profile profile, List<EasyAttendanceService.ClassView> classes, List<Student> students, String recentImportId) {}

  @Transactional(readOnly = true)
  public Details details(AuthenticatedPrincipal owner) {
    String name = academies.findById(owner.codiAcademyId()).orElseThrow(CodiFirstSetup::denied).getName();
    Long bid = business(owner);
    String reauthMethod = naverReauth.isNaverAccount(owner.userId()) ? "NAVER" : "PASSWORD";
    if (bid == null) return new Details(new Profile(name, null, null, null, reauthMethod, null), List.of(), List.of(), null);
    var b = businesses.findById(bid).orElseThrow(CodiFirstSetup::denied);
    var now = LocalDateTime.now();
    Account account = Account.view(b.billingAccountAt(now));
    var effectiveAt = b.getPendingBillingEffectiveAt();
    boolean pending = effectiveAt != null && now.isBefore(effectiveAt);
    var classList = attendance.listClasses(bid, false);
    Map<Long,List<Long>> assigned = new HashMap<>();
    for (var c : classList) {
      for (var m : members.findAllByEasyClass_ClassIdAndReleasedOnIsNull(c.classId()))
        assigned.computeIfAbsent(m.getStudent().getStudentId(), ignored -> new ArrayList<>()).add(c.classId());
    }
    var roster = students.findAllById(identities.enrolledIds(bid)).stream().sorted(Comparator.comparing(EasyStudent::getName))
        .map(s -> new Student(s.getStudentId(), s.getName(), s.getSchool(), s.getGrade(), s.getMonthlyFee(), s.getMemo(),
            assigned.getOrDefault(s.getStudentId(), List.of()))).toList();
    var cutoff = java.time.LocalDateTime.now(KstTime.ZONE).minusMinutes(CoordinatorService.UNDO_MINUTES);
    var recent = jobs.findFirstByUserIdAndBusinessIdAndKindAndStatusAndUpdatedAtGreaterThanEqualOrderByUpdatedAtDesc(
        owner.userId(), bid, "STUDENT_IMPORT", CoordJob.COMPLETED, cutoff);
    var lastRequest = audit.findFirstByOwnerIdAndAcademyIdAndBusinessIdAndEventOrderByIdDesc(
        owner.userId(), owner.codiAcademyId(), bid, AssistantAudit.BILLING_ACCOUNT_REQUESTED);
    return new Details(new Profile(name, account, pending ? Account.view(b.pendingBillingAccount()) : null,
        pending ? inKorea(effectiveAt) : null, reauthMethod,
        lastRequest.map(event -> inKorea(event.getCreatedAt())).orElse(null)),
        classList, roster, recent.map(job -> job.getJobId()).orElse(null));
  }

  private static OffsetDateTime inKorea(LocalDateTime time) {
    return time.atZone(ZoneId.systemDefault()).withZoneSameInstant(KstTime.ZONE).toOffsetDateTime();
  }

  public void saveProfile(AuthenticatedPrincipal owner, ProfileInput profile) {
    if (profile.name() == null || profile.name().isBlank() || profile.name().strip().length() > 100)
      throw new IllegalArgumentException("학원 이름을 100자 이내로 입력해 주세요.");
    var academy = academies.findForUpdateByAcademyId(owner.codiAcademyId()).orElseThrow(CodiFirstSetup::denied);
    academy.rename(profile.name().strip());
    provision.ensureLinked(academy);
  }

  static class BillingReauthRequired extends AccessDeniedException {
    BillingReauthRequired(String message) { super(message); }
  }

  public void requestBillingAccount(AuthenticatedPrincipal owner, AccountChange input, boolean recentlyVerifiedWithNaver) {
    var user = users.findById(owner.userId()).orElseThrow(CodiFirstSetup::denied);
    if (naverReauth.isNaverAccount(owner.userId())) {
      if (!recentlyVerifiedWithNaver) {
        throw new BillingReauthRequired("네이버로 다시 로그인한 뒤 5분 안에 요청해 주세요.");
      }
    } else if (input.password() == null || input.password().length() > 256 || user.getPassword() == null
        || !passwords.matches(input.password(), user.getPassword())) {
      throw new BillingReauthRequired("현재 비밀번호를 다시 확인해 주세요.");
    }
    var account = EasyBusiness.BillingAccount.validated(input.bank(), input.number(), input.holder());
    var business = businesses.lockById(requireBusiness(owner)).orElseThrow(CodiFirstSetup::denied);
    var now = LocalDateTime.now();
    if (business.getPendingBillingEffectiveAt() != null && now.isBefore(business.getPendingBillingEffectiveAt())
        && account.matches(business.pendingBillingAccount())) return;
    if (account.matches(business.billingAccountAt(now))) {
      throw new IllegalArgumentException("현재 사용 중인 수납 계좌입니다.");
    }
    business.scheduleBillingAccount(account, now);
    audit.save(AssistantAudit.billingAccountRequested(owner.userId(), owner.codiAcademyId(), business.getBusinessId(), now));
    if (user.getEmail() != null && !user.getEmail().isBlank()) {
      accountMail.sendNotice(user.getEmail(), "[F2R] 수납 계좌 변경 요청",
          "학원 수납 계좌 등록 또는 변경이 요청되었습니다. 새 계좌는 24시간 뒤 적용됩니다.\n"
              + "요청한 일이 아니라면 코디 학원 설정의 수납 계좌에서 변경 요청을 취소해 주세요.");
    }
  }

  public void cancelBillingAccount(AuthenticatedPrincipal owner) {
    businesses.lockById(requireBusiness(owner)).orElseThrow(CodiFirstSetup::denied)
        .cancelBillingAccountChange(LocalDateTime.now());
  }

  record ClassInput(String name, List<String> weekdays, String startTime, String endTime) {}
  public void saveClass(AuthenticatedPrincipal owner, Long id, ClassInput data) {
    long bid = requireBusiness(owner);
    if (id == null) {
      attendance.createClass(bid, new EasyAttendanceService.ClassForm(data.name(), null, null, data.weekdays(), data.startTime(), data.endTime(), null, null));
      return;
    }
    var c = ownedClass(bid, id);
    attendance.updateClass(bid, id, new EasyAttendanceService.ClassForm(data.name(), c.getTeacherName(), c.getDescription(), data.weekdays(),
        data.startTime(), data.endTime(), c.getRoom(), c.getCapacity()));
  }
  private EasyClass ownedClass(long bid, long id) {
    return classes.findLockedByClassId(id).filter(c -> c.isActive() && c.getBusiness().getBusinessId().equals(bid))
        .orElseThrow(CodiFirstSetup::denied);
  }
  public void removeClass(AuthenticatedPrincipal owner, long id) {
    long bid = requireBusiness(owner);
    ownedClass(bid, id);
    if (!attendance.members(bid, id).isEmpty())
      throw new IllegalStateException("학생을 먼저 옮겨 주세요.");
    attendance.endClass(bid, id);
  }

  public Map<String,Object> preview(AuthenticatedPrincipal owner, String requestId, JsonNode rows) {
    return coordinator.requestStudentImport(owner, "코디 첫 세팅", requestId, requireBusiness(owner), rows, "");
  }
  public Map<String,Object> confirm(AuthenticatedPrincipal owner, String id, String hash, boolean undo) {
    long bid = requireBusiness(owner);
    // Scope BEFORE invoking the generic confirm/undo methods, which support many other job kinds.
    var job = jobs.findById(id).orElseThrow(CodiFirstSetup::denied);
    if (!"STUDENT_IMPORT".equals(job.getKind()) || !job.getUserId().equals(owner.userId()) || !job.getBusinessId().equals(bid))
      throw denied();
    return undo ? coordinator.undoFromChat(owner, id, null, "") : coordinator.confirmFromChat(owner, id, hash, "");
  }

  record WithdrawnStudent(long studentId, String name, List<String> classes) {}
  record WithdrawnPreview(String planHash, List<WithdrawnStudent> students, int assignmentCount) {}

  @Transactional(readOnly = true)
  public WithdrawnPreview previewWithdrawnCleanup(AuthenticatedPrincipal owner) {
    long bid = requireBusiness(owner);
    var assignments = members.withdrawnAssignments(bid);
    var grouped = new LinkedHashMap<Long, List<EasyClassMemberRepository.WithdrawnAssignment>>();
    for (var assignment : assignments) {
      grouped.computeIfAbsent(assignment.getStudentId(), id -> new ArrayList<>()).add(assignment);
    }
    var preview = grouped.values().stream().map(rows -> new WithdrawnStudent(rows.getFirst().getStudentId(),
        rows.getFirst().getStudentName(), rows.stream().map(EasyClassMemberRepository.WithdrawnAssignment::getClassName)
            .distinct().sorted().toList()))
        .sorted(Comparator.comparing(WithdrawnStudent::name).thenComparingLong(WithdrawnStudent::studentId))
        .toList();
    return new WithdrawnPreview(cleanupHash(bid, assignments), preview, assignments.size());
  }

  public int confirmWithdrawnCleanup(AuthenticatedPrincipal owner, String planHash) {
    long bid = requireBusiness(owner);
    var assignments = members.withdrawnAssignments(bid);
    String changed = "퇴원생 정리 대상이 변경됐습니다. 미리보기를 다시 확인해 주세요.";
    if (!cleanupHash(bid, assignments).equals(planHash)) throw new IllegalStateException(changed);
    if (assignments.isEmpty()) return 0;
    var memberIds = assignments.stream().map(EasyClassMemberRepository.WithdrawnAssignment::getMemberId).toList();
    int released = members.releaseWithdrawnAssignments(bid, memberIds, LocalDate.now(KstTime.ZONE), owner.loginId());
    if (released != memberIds.size()) throw new IllegalStateException(changed);
    return released;
  }

  private static String cleanupHash(long bid, List<EasyClassMemberRepository.WithdrawnAssignment> assignments) {
    var snapshot = assignments.stream().map(a -> List.of(a.getMemberId(), a.getStudentId(),
        a.getStudentName(), a.getClassName())).toList();
    try {
      byte[] input = JSON.writeValueAsBytes(List.of(bid, snapshot));
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  record StudentEdit(String school, Integer grade, Long monthlyFee, String memo, List<Long> classes) {}
  public void editStudent(AuthenticatedPrincipal owner, long id, StudentEdit edit, boolean withdraw) {
    long bid = requireBusiness(owner);
    var s = students.findLockedByStudentId(id).orElseThrow(CodiFirstSetup::denied);
    // The legacy student master can be shared. Global fields may only be changed by an exclusive owner.
    if (!identities.studentBusinesses(id).equals(List.of(bid))) throw denied();
    var active = members.findAllByStudent_StudentIdAndReleasedOnIsNull(id);
    if (s.getStatus() != EasyStudentStatus.ENROLLED) throw new IllegalStateException("재원 중인 학생만 변경할 수 있습니다.");
    if (withdraw) {
      for (var m : active) attendance.release(bid, m.getEasyClass().getClassId(), id);
      s.update(s.getName(), s.getSchool(), s.getGrade(), s.getPhone(), s.getParentPhone(), EasyStudentStatus.WITHDRAWN, s.getEnrolledOn(), s.getMemo());
      return;
    }
    int grade = edit.grade() == null ? 0 : edit.grade();
    if (grade < 0 || grade > 12 || edit.monthlyFee() != null && edit.monthlyFee() < 0 ||
        edit.school() != null && edit.school().length() > 100 || edit.memo() != null && edit.memo().length() > 500)
      throw new IllegalArgumentException("학년·수강료·학교·메모를 확인해 주세요.");
    s.update(s.getName(), edit.school(), (byte)grade, s.getPhone(), s.getParentPhone(), s.getStatus(), s.getEnrolledOn(), edit.memo());
    s.changeMonthlyFee(edit.monthlyFee());
    if (edit.classes() != null) {
      var desired = new HashSet<>(edit.classes());
      for (var m : active) {
        Long current = m.getEasyClass().getClassId();
        if (!desired.remove(current)) attendance.release(bid, current, id);
      }
      for (long cid : desired) { ownedClass(bid, cid); attendance.assign(bid, cid, id); }
    }
  }

  private static AccessDeniedException denied() { return new AccessDeniedException("이 학원의 자료만 변경할 수 있습니다."); }
}
