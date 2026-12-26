package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyPaymentRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyStudentRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAttendanceEvent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTuitionPayment;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAttendanceEventRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTuitionPaymentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyStudentService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTuitionService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.AcademyStaff.Right;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 원장·강사 앱의 출결과 수납(원장 지시 2026-12-26). 한 번 눌러 기록하고 한 번 눌러 취소한다. 자기 학원 학생만 보고 고친다.
 * 원장과, 원장이 그 권한을 켜 준 선생님만 쓴다. 학생 등록·고치기와 수강료 금액은 원장만 바꾼다.
 * 기록은 관리자 화면과 같은 출결부·수납에 남는다.
 */
@Service
public class AcademyDay {
  /** 이 화면에서 「냈어요」로 적은 수납. 이 표시가 있는 것만 취소할 수 있다(카드 결제·입금 확인은 건드리지 않는다). */
  static final String MARK = "원장 확인";
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
  private static final Set<String> TYPES = Set.of("CHECK_IN", "CHECK_OUT", "ABSENT", "LATE", "EARLY_LEAVE");

  private final EasyTutorAccessService access;
  private final AcademyStaff staff;
  private final StudentInvites roster;
  private final CoordIdentityRepository identity;
  private final EasyStudentRepository students;
  private final EasyStudentService studentService;
  private final EasyAttendanceService attendance;
  private final EasyAttendanceEventRepository events;
  private final EasyTuitionService tuition;
  private final EasyTuitionPaymentRepository payments;
  private final Clock clock;

  @Autowired
  public AcademyDay(EasyTutorAccessService access, AcademyStaff staff, StudentInvites roster, CoordIdentityRepository identity,
      EasyStudentRepository students, EasyStudentService studentService, EasyAttendanceService attendance,
      EasyAttendanceEventRepository events, EasyTuitionService tuition, EasyTuitionPaymentRepository payments) {
    this(access, staff, roster, identity, students, studentService, attendance, events, tuition, payments, Clock.system(KstTime.ZONE));
  }

  AcademyDay(EasyTutorAccessService access, AcademyStaff staff, StudentInvites roster, CoordIdentityRepository identity,
      EasyStudentRepository students, EasyStudentService studentService, EasyAttendanceService attendance,
      EasyAttendanceEventRepository events, EasyTuitionService tuition, EasyTuitionPaymentRepository payments, Clock clock) {
    this.access = access;
    this.staff = staff;
    this.roster = roster;
    this.identity = identity;
    this.students = students;
    this.studentService = studentService;
    this.attendance = attendance;
    this.events = events;
    this.tuition = tuition;
    this.payments = payments;
    this.clock = clock;
  }

  public record Mark(Long eventId, String type, String label, String time) {}
  public record AttendanceRow(Long studentId, String name, String school, Integer grade, String gradeLabel, boolean today, List<Mark> marks) {}
  public record TuitionRow(Long studentId, String name, String gradeLabel, Long fee, long paid, String state, String paidOn, boolean canUndo) {}
  public record NewStudent(String name, String school, Integer grade, Long fee) {}

  /** 출결(또는 수납)을 쓸 수 있는 학원. owner가 아니면 학생 등록·고치기·수강료 적기가 없다. */
  public List<AcademyStaff.Place> businesses(AuthenticatedPrincipal p, boolean tuition) {
    return staff.places(p, tuition ? Right.TUITION : Right.ATTENDANCE);
  }

  // ---------------------------------------------------------------- 출결

  @Transactional(readOnly = true)
  public List<AttendanceRow> attendance(AuthenticatedPrincipal p, Long businessId) {
    staff.require(p, businessId, Right.ATTENDANCE);
    var mine = roster.enrolled(businessId);
    LocalDate day = LocalDate.now(clock);
    String weekday = day.getDayOfWeek().name().substring(0, 3);
    // 다른 요일에 오는 것이 분명한 학생만 접는다. 요일을 모르는 학생은 오늘 올 수 있으니 위에 둔다.
    Set<Long> otherDays = attendance.studentOverview(businessId, day).stream()
        .filter(r -> r.weekdays() != null && !r.weekdays().isEmpty() && !r.weekdays().contains(weekday))
        .map(EasyAttendanceService.StudentOverviewRow::studentId).collect(Collectors.toSet());
    Map<Long, List<EasyAttendanceEvent>> marks = mine.isEmpty() ? Map.of() : events
        .findAllByStudent_StudentIdInAndOccurredOnBetweenOrderByOccurredAtAsc(mine.stream().map(StudentInvites.Linkable::studentId).toList(), day, day)
        .stream().filter(e -> !e.isSuperseded() && e.getBusiness().getBusinessId().equals(businessId))
        .collect(Collectors.groupingBy(e -> e.getStudent().getStudentId()));
    return mine.stream().map(s -> new AttendanceRow(s.studentId(), s.name(), s.school(), s.grade(), StudentCodiAdmissions.gradeLabel(s.school(), s.grade()),
        !otherDays.contains(s.studentId()), marks.getOrDefault(s.studentId(), List.of()).stream()
            .map(e -> new Mark(e.getEventId(), e.getEventType().name(), e.getEventType().label(), e.getOccurredAt().format(TIME))).toList())).toList();
  }

  /** 지금 시각으로 남긴다. 오늘 같은 기록이 이미 있으면 그대로 둔다(두 번 눌러도 하나). */
  @Transactional
  public void mark(AuthenticatedPrincipal p, Long businessId, Long studentId, String type) {
    staff.require(p, businessId, Right.ATTENDANCE);
    requireStudent(businessId, studentId);
    if (type == null || !TYPES.contains(type)) throw bad("출결 구분을 다시 골라 주세요.");
    if (attendance.alreadyRecordedForApproval(businessId, studentId, type, LocalDate.now(clock))) return;
    attendance.record(businessId, new EasyAttendanceService.RecordForm(null, studentId, type, null, null));
  }

  @Transactional
  public void unmark(AuthenticatedPrincipal p, Long businessId, Long eventId) {
    staff.require(p, businessId, Right.ATTENDANCE);
    attendance.cancel(businessId, eventId);
  }

  // ---------------------------------------------------------------- 수납

  @Transactional(readOnly = true)
  public List<TuitionRow> tuition(AuthenticatedPrincipal p, Long businessId, String month) {
    String target = month(month);
    staff.require(p, businessId, Right.TUITION);
    var mine = roster.enrolled(businessId);
    var fees = students.findAllById(mine.stream().map(StudentInvites.Linkable::studentId).toList()).stream()
        .filter(s -> s.getMonthlyFee() != null).collect(Collectors.toMap(EasyStudent::getStudentId, EasyStudent::getMonthlyFee));
    var bills = payments.findByBusiness_BusinessId(businessId).stream().filter(b -> target.equals(b.getTargetMonth()))
        .collect(Collectors.toMap(b -> b.getStudent().getStudentId(), b -> b, (a, b) -> a));
    return mine.stream().map(s -> {
      EasyTuitionPayment bill = bills.get(s.studentId());
      return new TuitionRow(s.studentId(), s.name(), StudentCodiAdmissions.gradeLabel(s.school(), s.grade()),
          bill == null ? fees.get(s.studentId()) : Long.valueOf(bill.getBilledAmount()), bill == null ? 0 : bill.getPaidAmount(),
          bill == null ? "UNPAID" : bill.getStatus().name(), bill == null || bill.getPaidOn() == null ? null : bill.getPaidOn().toString(),
          bill != null && MARK.equals(bill.getPayMethod()));
    }).toList();
  }

  /** 「냈어요」: 그 달 수강료를 모두 받은 것으로 적는다. */
  @Transactional
  public void paid(AuthenticatedPrincipal p, Long businessId, Long studentId, String month) {
    String target = month(month);
    staff.require(p, businessId, Right.TUITION);
    requireStudent(businessId, studentId);
    EasyStudent student = students.findLockedByStudentId(studentId).orElseThrow();
    LocalDate today = LocalDate.now(clock);
    var bill = payments.findByStudent_StudentIdAndBusiness_BusinessIdAndTargetMonth(studentId, businessId, target).orElse(null);
    if (bill == null) {
      if (student.getMonthlyFee() == null || student.getMonthlyFee() <= 0) throw bad("수강료를 먼저 적어 주세요.");
      tuition.create(new EasyPaymentRequest(studentId, businessId, target, student.getMonthlyFee(), student.getMonthlyFee(), today, MARK, null));
      return;
    }
    if (bill.getBalance() <= 0) return;
    // 일부 낸 기록이 있으면 표시를 남기지 않는다. 취소로 앞서 받은 돈까지 지워지면 안 된다.
    String method = bill.getPaidAmount() == 0 ? MARK : bill.getPayMethod();
    tuition.update(bill.getPaymentId(), new EasyPaymentRequest(studentId, businessId, target, bill.getBilledAmount(), bill.getBilledAmount(),
        today, method, bill.getMemo()));
  }

  @Transactional
  public void unpaid(AuthenticatedPrincipal p, Long businessId, Long studentId, String month) {
    String target = month(month);
    staff.require(p, businessId, Right.TUITION);
    requireStudent(businessId, studentId);
    students.findLockedByStudentId(studentId).orElseThrow();
    var bill = payments.findByStudent_StudentIdAndBusiness_BusinessIdAndTargetMonth(studentId, businessId, target).orElse(null);
    if (bill == null || !MARK.equals(bill.getPayMethod())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "이 화면에서 적은 것만 취소할 수 있어요.");
    }
    tuition.update(bill.getPaymentId(), new EasyPaymentRequest(studentId, businessId, target, bill.getBilledAmount(), 0L, null, "", bill.getMemo()));
  }

  /** 매달 받는 수강료. 이미 만든 그 달 청구는 바꾸지 않고 다음 청구부터 쓴다. */
  @Transactional
  public void fee(AuthenticatedPrincipal p, Long businessId, Long studentId, Long amount) {
    access.requireAllowedBusiness(p, businessId);
    requireStudent(businessId, studentId);
    requireOnlyHere(p, businessId, studentId);
    students.findLockedByStudentId(studentId).orElseThrow().changeMonthlyFee(amount(amount));
  }

  // ---------------------------------------------------------------- 학생(원장만)

  /** 학생을 우리 학원에 등록한다. 요일 미정으로 이어 두어 이 학원 학생이 된다. */
  @Transactional
  public Long add(AuthenticatedPrincipal p, Long businessId, NewStudent form) {
    access.requireAllowedBusiness(p, businessId);
    String name = name(form);
    Integer grade = grade(form);
    if (roster.linkable(p, businessId).stream().anyMatch(s -> s.name().equals(name) && java.util.Objects.equals(s.grade(), grade == null ? Integer.valueOf(0) : grade))) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "같은 이름과 학년의 학생이 이미 있어요.");
    }
    Long id = studentService.create(request(name, form.school(), grade, null, null, "ENROLLED", LocalDate.now(clock), null)).studentId();
    if (form.fee() != null) students.findById(id).orElseThrow().changeMonthlyFee(amount(form.fee()));
    attendance.updateStudentWeekdays(businessId, id, new EasyAttendanceService.WeekdayForm(null, null));
    return id;
  }

  @Transactional
  public void edit(AuthenticatedPrincipal p, Long businessId, Long studentId, NewStudent form) {
    access.requireAllowedBusiness(p, businessId);
    requireStudent(businessId, studentId);
    requireOnlyHere(p, businessId, studentId);
    change(studentId, name(form), form.school(), grade(form), null);
  }

  /** 그만둔 학생: 목록에서 빠지고 출결·수납 기록은 남는다. */
  @Transactional
  public void leave(AuthenticatedPrincipal p, Long businessId, Long studentId) {
    access.requireAllowedBusiness(p, businessId);
    requireStudent(businessId, studentId);
    requireOnlyHere(p, businessId, studentId);
    EasyStudent s = students.findById(studentId).orElseThrow();
    change(studentId, s.getName(), s.getSchool(), s.getGrade() == null ? null : s.getGrade().intValue(), "WITHDRAWN");
  }

  private void change(Long studentId, String name, String school, Integer grade, String status) {
    EasyStudent s = students.findById(studentId).orElseThrow();
    studentService.update(studentId, request(name, school, grade, s.getPhone(), s.maskedParentPhone(),
        status == null ? s.getStatus().name() : status, s.getEnrolledOn(), s.getMemo()));
  }

  private static EasyStudentRequest request(String name, String school, Integer grade, String phone, String parentPhone, String status,
      LocalDate enrolledOn, String memo) {
    return new EasyStudentRequest(name, school == null ? "" : school.strip(), grade == null ? null : grade.byteValue(), phone, parentPhone, status, enrolledOn, memo);
  }

  // ---------------------------------------------------------------- 확인

  /** 우리 학원 학생인지. 학생 원부는 학원 사이에 공유되므로 학생 번호만 믿지 않는다. */
  private void requireStudent(Long businessId, Long studentId) {
    if (studentId == null || identity.rows(businessId, List.of(studentId), false).isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "우리 학원 학생이 아니에요.");
    }
  }

  /** 다른 학원에도 다니는 학생의 이름·수강료를 한 학원이 바꾸면 다른 학원 것도 바뀐다. */
  private void requireOnlyHere(AuthenticatedPrincipal p, Long businessId, Long studentId) {
    if (!"ADMIN".equals(p.role()) && identity.linkedBusinessIds(studentId).stream().anyMatch(id -> !id.equals(businessId))) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "다른 학원에도 다니는 학생이라 여기서 바꿀 수 없어요.");
    }
  }

  private String month(String month) {
    if (month == null || month.isBlank()) return YearMonth.now(clock).toString();
    if (!month.matches("20\\d{2}-(0[1-9]|1[0-2])")) throw bad("달을 다시 골라 주세요.");
    return month;
  }

  private static long amount(Long amount) {
    if (amount == null || amount < 0 || amount > 100_000_000L) throw bad("수강료를 숫자로 적어 주세요.");
    return amount;
  }

  private static String name(NewStudent form) {
    String name = form == null || form.name() == null ? "" : form.name().strip();
    if (name.isEmpty() || name.length() > 30) throw bad("학생 이름을 적어 주세요.");
    if (form.school() != null && form.school().strip().length() > 50) throw bad("학교 이름을 50자 안으로 적어 주세요.");
    return name;
  }

  private static Integer grade(NewStudent form) {
    if (form.grade() != null && (form.grade() < 1 || form.grade() > 12)) throw bad("학년을 다시 골라 주세요.");
    return form.grade();
  }

  private static ResponseStatusException bad(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }
}
