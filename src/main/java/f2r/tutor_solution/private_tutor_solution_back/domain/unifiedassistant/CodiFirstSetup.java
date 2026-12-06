package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.*;
import java.time.YearMonth;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
class CodiFirstSetup {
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

  record Account(String bank, String number, String holder) {}
  record Profile(String name, Account account) {}
  record Student(long id, String name, String school, int grade, Long monthlyFee, String memo, List<Long> classes) {}
  record Details(Profile profile, List<EasyAttendanceService.ClassView> classes, List<Student> students, String recentImportId) {}

  @Transactional(readOnly = true)
  public Details details(AuthenticatedPrincipal owner) {
    String name = academies.findById(owner.codiAcademyId()).orElseThrow(CodiFirstSetup::denied).getName();
    Long bid = business(owner);
    if (bid == null) return new Details(new Profile(name, null), List.of(), List.of(), null);
    var b = businesses.findById(bid).orElseThrow(CodiFirstSetup::denied);
    var account = b.getBillingAccountNo() == null ? null : new Account(b.getBillingBankName(), b.getBillingAccountNo(), b.getBillingAccountHolder());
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
    return new Details(new Profile(name, account), classList, roster, recent.map(job -> job.getJobId()).orElse(null));
  }

  public void saveProfile(AuthenticatedPrincipal owner, Profile profile) {
    if (profile.name() == null || profile.name().isBlank() || profile.name().strip().length() > 100)
      throw new IllegalArgumentException("학원 이름을 100자 이내로 입력해 주세요.");
    var academy = academies.findForUpdateByAcademyId(owner.codiAcademyId()).orElseThrow(CodiFirstSetup::denied);
    academy.rename(profile.name().strip());
    provision.ensureLinked(academy);
    long bid = requireBusiness(owner);
    if (profile.account() != null) {
      var account = profile.account();
      businesses.lockById(bid).orElseThrow(CodiFirstSetup::denied).configureBillingAccount(account.bank(), account.number(), account.holder());
    }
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
    if (!members.findAllByEasyClass_ClassIdAndReleasedOnIsNull(id).isEmpty())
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
