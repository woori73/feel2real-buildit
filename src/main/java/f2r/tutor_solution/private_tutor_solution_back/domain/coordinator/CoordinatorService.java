package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.StudentGrade;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.attendancenotice.AttendanceNotice;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.EventView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.StudentOverviewRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.ResultForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighAppExams;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudyPackAppExams;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * F2R AI Coordinator 1단계: AI(MCP)가 학생을 찾고 출결 기록 <b>초안</b>을 만든다. 사용자가 확인해야 기존
 * {@link EasyAttendanceService#record}로 기록한다. 확인은 두 가지 중 하나다.
 *
 * <ul>
 *   <li>대화창 확인: AI가 대화에서 "기록할까요?"라고 묻고 사용자가 동의하면 {@link #confirmFromChat}(MCP 도구).
 *   <li>승인 화면: /admin/coord/approvals에서 [승인] — {@link #approve}.
 * </ul>
 *
 * <p>대화창으로 기록한 출결은 {@value #UNDO_MINUTES}분 안에 {@link #undoFromChat}으로 취소할 수 있다(기록은 지우지 않고
 * superseded로 남긴다).
 *
 * <ul>
 *   <li>AI 응답에는 실명 대신 가린 이름(김○수)·학년·반만 준다. 실명·학교는 승인 화면에서만 보인다.
 *   <li>같은 계정·같은 requestId는 같은 작업을 돌려준다(중복 방지). 그날 같은 구분의 기록이 있으면 초안을 만들지 않는다.
 *   <li>승인은 화면이 받은 planHash가 저장된 계획과 같을 때만 실행하고, 실행 직전에 중복을 다시 확인한다.
 *   <li>관리자(ADMIN) 전용. 출결 API(/api/admin/easy/attendance)와 같은 권한이다.
 * </ul>
 */
@Service
public class CoordinatorService {

  static final String KIND_EXAM_ASSIGNMENT = "EXAM_ASSIGNMENT";
  static final String KIND_STUDENT_INVITE = "STUDENT_INVITE";
  static final String KIND_HIT_REPORT = "HIT_REPORT_CONFIRM";
  static final String KIND_ATTENDANCE = "ATTENDANCE";
  static final String ATTENDANCE_DUPLICATE = "그사이 같은 출결이 이미 기록되어 새로 기록하지 않았습니다.";
  static final Set<String> EVENT_TYPES = Set.of("CHECK_IN", "CHECK_OUT", "ABSENT", "LATE", "EARLY_LEAVE");
  static final int APPROVAL_MINUTES = 30;
  public static final int UNDO_MINUTES = 10;
  static final int MAX_MATCHES = 10;
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

  private final CoordJobRepository jobs;
  private final CoordJobEventRepository events;
  private final EasyAttendanceService attendance;
  private final EasyTutorAccessService access;
  private final CoordStudentIdentity identities;
  private final List<CoordActions> actions;
  private final Clock clock;

  @Autowired
  private CoordMonthlyBilling billing;

  @Autowired
  private ExamAssignments examAssignments;

  @Autowired
  private StudentInvites studentInvites;

  @Autowired
  private StudentExamAdminService studentExamAdmin;

  @Autowired(required = false)
  private StudyPackAppExams studyPackExams;

  @Autowired(required = false)
  private CodiProductionUsage academyAccounts;

  @Autowired
  private f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLedgerAutopilot autopilot;

  @Autowired
  private f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTaxGrade taxGrade;

  @Autowired(required = false)
  private f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyFixedExpenseService fixedExpenses;

  @Autowired
  private HitReports hitReports;

  @Autowired(required = false)
  private CoordMemberTempPassword memberTempPasswords;

  @Autowired(required = false)
  private CoordPointCharge pointCharges;

  @Autowired(required = false)
  private CoordNewStartAnswer newStartAnswers;

  @Autowired(required = false)
  private CoordLedgerFileImport ledgerFiles;

  @Autowired(required = false)
  private CoordStatementFiles statementFiles;

  @Autowired(required = false)
  private TextbookKeys textbooks;

  @Autowired
  private CodiSettingsService settings;

  @Autowired
  private CoordinatorMcpPolicy tutorPolicy = new CoordinatorMcpPolicy("");

  private void requireOperator(AuthenticatedPrincipal p) {
    if (!tutorPolicy.allows(p)) throw new AccessDeniedException("허용된 원장 또는 관리자만 쓸 수 있습니다.");
  }

  private void requireOnboardingOperator(AuthenticatedPrincipal p) {
    if (!CoordinatorMcpPolicy.allowsOnboarding(p)) throw new AccessDeniedException("원장 또는 관리자만 쓸 수 있습니다.");
  }

  private static final Set<String> TUTOR_KINDS = Set.of(KIND_ATTENDANCE, CoordRecordActions.GRADING_RECORD,
      CoordGradingResultActions.KIND, CoordTuitionActions.TUITION_BILL, CoordTuitionActions.TUITION_PAY,
      CoordMonthlyBilling.BILL, CoordMonthlyBilling.CHECK, CoordMonthlyBilling.DECIDE, CoordStudentActions.STUDENT_FEE,
      CoordStudentImport.KIND, CoordStudentActions.STUDENT_CREATE, KIND_EXAM_ASSIGNMENT, KIND_STUDENT_INVITE,
      CoordLedgerActions.ANSWER, CoordLedgerActions.RULE, KIND_HIT_REPORT, CoordGradingCleanup.KIND,
      CoordLedgerFileImport.KIND,
      // 원장 결정(2026-12-14): 원장은 코디로 자기 학원 전체를 관리한다 — 학생 정보 수정·반 관리·학생부 수업 기록.
      CoordStudentActions.STUDENT_UPDATE, CoordStudentActions.CLASS_CREATE, CoordStudentActions.CLASS_ASSIGN,
      CoordStudentActions.CLASS_MOVE, CoordStudentActions.CLASS_RELEASE, CoordStudentActions.WEEKDAYS,
      CoordRecordActions.LESSON_RECORD);

  /** 원장이 requestChange로 초안을 만들 수 있는 작업 묶음(학원은 언제나 로그인한 원장으로 정한다). */
  private static final Set<String> TUTOR_AREAS = Set.of("STUDENT", "CLASS", "TUITION", "RECORD");

  /** 원장이 대화창에서 10분 안에 되돌릴 수 있는 종류(출결·명단 가져오기 외, 2026-12-14. 채점 기록은 2026-12-25). */
  private static final Set<String> TUTOR_UNDO_KINDS = Set.of(KIND_ATTENDANCE, CoordStudentImport.KIND,
      CoordStudentActions.STUDENT_UPDATE, CoordStudentActions.CLASS_CREATE, CoordStudentActions.CLASS_ASSIGN,
      CoordStudentActions.CLASS_MOVE, CoordStudentActions.CLASS_RELEASE, CoordStudentActions.WEEKDAYS,
      CoordRecordActions.LESSON_RECORD, CoordRecordActions.GRADING_RECORD);

  /** 학생 원부(easy_students)는 학원 사이에 공유되므로, 원장은 자기 학원에만 기록이 있는 학생의 원부만 바꾼다. */
  private static boolean sharedStudentWrite(String kind) {
    return CoordStudentActions.STUDENT_UPDATE.equals(kind) || CoordStudentActions.STUDENT_FEE.equals(kind);
  }

  private void requireOwnedStudent(AuthenticatedPrincipal p, long studentId) {
    identities.requireOwnedOnly(studentId,
        access.allowedBusinesses(p).stream().map(EasyBusinessResponse::businessId).toList());
  }

  private void requireTutorJob(AuthenticatedPrincipal p, CoordJob job) {
    if ("TUTOR".equals(p.role()) && (!"MCP".equals(job.getSource()) || !TUTOR_KINDS.contains(job.getKind())
        || !onboardingKind(job.getKind()) && !tutorPolicy.allows(p)))
      throw new AccessDeniedException("허용된 학원 업무 초안만 확인할 수 있습니다.");
  }

  private static boolean onboardingKind(String kind) {
    return CoordMonthlyBilling.isKind(kind) || CoordStudentActions.STUDENT_FEE.equals(kind) || CoordStudentImport.KIND.equals(kind) || CoordStudentActions.STUDENT_CREATE.equals(kind) || KIND_EXAM_ASSIGNMENT.equals(kind)
        || KIND_STUDENT_INVITE.equals(kind) || KIND_HIT_REPORT.equals(kind) || ledgerChange(kind);
  }

  private static boolean ledgerChange(String kind) {
    return CoordLedgerActions.ANSWER.equals(kind) || CoordLedgerActions.RULE.equals(kind)
        || CoordLedgerFileImport.KIND.equals(kind);
  }

  /** 학생 한 명에 묶인 초안(원장 MCP는 연결된 학생 확인). 학원 단위 작업(온보딩·채점 기록 정리·반 만들기)은 아니다. */
  private static boolean studentBound(String kind) {
    return !onboardingKind(kind) && !CoordGradingCleanup.KIND.equals(kind)
        && !CoordStudentActions.CLASS_CREATE.equals(kind);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestExamAssignment(AuthenticatedPrincipal p, String clientName, String requestId,
      ExamAssignments.Request request, String baseUrl) {
    return requestExamAssignment(p, clientName, requestId, request, null, baseUrl);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestExamAssignment(AuthenticatedPrincipal p, String clientName, String requestId,
      ExamAssignments.Request request, Boolean inviteStudents, String baseUrl) {
    requireOnboardingOperator(p);
    boolean app = PreHighAppExams.isPreHigh(request.examCode());
    Long bid = allowedBusiness(p, request.businessId());
    String req = requireRequestId(requestId);
    var existing = existingAssignment(p, bid, req, baseUrl);
    if (existing.isPresent()) return existing.get();
    if (app) return requestAppExamAssignment(p, clientName, req, bid, request, inviteStudents, baseUrl);
    var draft = examAssignments.prepare(p, new ExamAssignments.Request(bid, request.examCode(), request.classId(),
        request.groupName(), request.studentIds(), request.opensAt(), request.closesAt()));
    // TestPrep 세트(TOEIC·iBT·어휘·SAT)는 버전·기간 없이 학생 앱 목록에 들어간다. 디지털 모의고사(내신)는 기간이 필요하다.
    if (!draft.testPrepSet() && request.closesAt() == null) throw new IllegalArgumentException("배정 마감 시각(KST)을 입력해 주세요.");
    String title = draft.testPrepSet()
        ? draft.examTitle() + " (" + StudentExamAdminService.KIND_LABELS.get(draft.kind()) + " 세트) · "
            + draft.studentIds().size() + "명 · 기간 없이 학생 앱 목록에 바로 보임"
        : draft.examTitle() + " v" + draft.versionNo() + " · " + draft.studentIds().size()
            + "명 · " + draft.request().opensAt().format(MINUTE) + " ~ " + draft.request().closesAt().format(MINUTE) + " (KST)";
    String target = request.classId() == null ? "학생 묶음" : draft.cohortName();
    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("assignmentDraft", draft);
    boolean include = inviteStudents != null ? inviteStudents : settings.studentInvite(p.userId());
    if (include) {
      var counts = studentInvites.estimate(bid, draft.studentIds(), StudentInvites.Mode.MISSING_ONLY);
      plan.put("inviteCounts", counts);
      title += " · " + inviteSummary(counts, StudentInvites.Mode.MISSING_ONLY);
    }
    return saveDraft(p, "MCP", clientName, req, bid, new CoordActions.Draft(KIND_EXAM_ASSIGNMENT,
        plan, draft.cohortName() + " · " + title, target + " · " + title), baseUrl);
  }

  /** 같은 요청 ID로 이미 만든 배정 초안. 다른 업무에 쓴 ID면 거절한다. */
  private java.util.Optional<Map<String, Object>> existingAssignment(AuthenticatedPrincipal p, Long bid, String req, String baseUrl) {
    jobs.lockDraftOwner(p.userId());
    return jobs.findByUserIdAndRequestId(p.userId(), req).map(job -> {
      if (!bid.equals(job.getBusinessId()) || !KIND_EXAM_ASSIGNMENT.equals(job.getKind()) || !"MCP".equals(job.getSource())) {
        throw new AccessDeniedException("다른 업무에 사용된 요청 ID입니다.");
      }
      return view(job, baseUrl, false);
    });
  }

  /**
   * 학원이 대화로 만든 기출예상문제(packId)를 재원생 앱으로 보내는 배정 초안(원장 지시 2026-12-24).
   * 여기서는 옮길 문항과 종이로 풀 문항만 계산해 보여 주고, 시험은 동의(f2r_confirm) 뒤에 만든다.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestStudyPackAssignment(AuthenticatedPrincipal p, String clientName, String requestId, String packId,
      Integer minutes, ExamAssignments.Request request, Boolean inviteStudents, String baseUrl) {
    requireOnboardingOperator(p);
    Long bid = allowedBusiness(p, request.businessId());
    String req = requireRequestId(requestId);
    var existing = existingAssignment(p, bid, req, baseUrl);
    if (existing.isPresent()) return existing.get();
    if (request.opensAt() != null || request.closesAt() != null) {
      throw new IllegalArgumentException("학원 예상문제는 기간 없이 학생 앱에 바로 보입니다. opensAt·closesAt 없이 다시 보내 주세요.");
    }
    var pack = studyPackExams.draft(bid, academyAccounts.account(p).academyId(), packId, minutes);
    String title = pack.title() + " · 앱 " + pack.questionCount() + "문항 · 제한 시간 " + pack.minutes() + "분"
        + (pack.paperOnly().isEmpty() ? "" : " · 종이로 풀기 " + pack.paperOnly().size() + "문항("
            + pack.paperOnly().stream().map(StudyPackAppExams.PaperOnly::no).collect(java.util.stream.Collectors.joining(", ")) + ")");
    return appAssignmentDraft(p, clientName, req, bid, request, pack.examCode(), pack.title(), title, pack, inviteStudents, baseUrl);
  }

  /**
   * 재원생 앱 시험(예비고1 모의고사 1~7부, 학원 예상문제) 배정 초안(2026-12-13). 학생부 「재원생 앱」 배정과 같은 경로로 학생마다 배정하며,
   * 시작·마감 시각과 시험 버전이 없다. pack은 학원 예상문제일 때만 있다. 같은 EXAM_ASSIGNMENT 종류로 대화 동의 → f2r_confirm 또는 원장 승인 화면의 버튼으로만 확정한다.
   */
  public record AppAssignmentDraft(Long businessId, String examCode, String examTitle, Long classId, String groupName,
      String cohortName, List<Long> studentIds, List<String> maskedNames, StudyPackAppExams.Draft pack) {}

  private Map<String, Object> requestAppExamAssignment(AuthenticatedPrincipal p, String clientName, String req, Long bid,
      ExamAssignments.Request request, Boolean inviteStudents, String baseUrl) {
    var exam = studentExamAdmin.preHighOption(request.examCode())
        .orElseThrow(() -> new IllegalArgumentException("배정할 수 있는 예비고1 모의고사 회차가 아닙니다."));
    return appAssignmentDraft(p, clientName, req, bid, request, exam.examCode(), exam.title(), exam.title(), null, inviteStudents, baseUrl);
  }

  private Map<String, Object> appAssignmentDraft(AuthenticatedPrincipal p, String clientName, String req, Long bid,
      ExamAssignments.Request request, String examCode, String examTitle, String what, StudyPackAppExams.Draft pack,
      Boolean inviteStudents, String baseUrl) {
    var target = examAssignments.appTarget(p, new ExamAssignments.Request(bid, examCode, request.classId(),
        request.groupName(), request.studentIds(), null, null));
    var draft = new AppAssignmentDraft(bid, examCode, examTitle, request.classId(), request.groupName(),
        target.cohortName(), target.studentIds(), target.maskedNames(), pack);
    String title = what + " · " + target.studentIds().size() + "명 · 재원생 앱(기간 없음)";
    String who = request.classId() == null ? "학생 묶음" : target.cohortName();
    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("appAssignmentDraft", draft);
    boolean include = inviteStudents != null ? inviteStudents : settings.studentInvite(p.userId());
    if (include) {
      var counts = studentInvites.estimate(bid, target.studentIds(), StudentInvites.Mode.MISSING_ONLY);
      plan.put("inviteCounts", counts);
      title += " · " + inviteSummary(counts, StudentInvites.Mode.MISSING_ONLY);
    }
    return saveDraft(p, "MCP", clientName, req, bid, new CoordActions.Draft(KIND_EXAM_ASSIGNMENT,
        plan, target.cohortName() + " · " + title, who + " · " + title), baseUrl);
  }

  /** 확정 직전에 대상(반 구성·재원 상태)을 다시 확인하고 학생마다 재원생 앱 배정을 넣는다. 이미 배정된 학생은 그대로 둔다. */
  private Map<String, Object> confirmAppExamAssignment(AuthenticatedPrincipal p, Long jobBusinessId, JsonNode plan) {
    var d = JSON.convertValue(plan.get("appAssignmentDraft"), AppAssignmentDraft.class);
    if (!jobBusinessId.equals(d.businessId())) throw new AccessDeniedException("다른 학원의 배정 초안입니다.");
    var now = examAssignments.appTarget(p, new ExamAssignments.Request(d.businessId(), d.examCode(), d.classId(),
        d.groupName(), d.classId() == null ? d.studentIds() : List.of(), null, null));
    if (!now.studentIds().equals(d.studentIds()) || !now.cohortName().equals(d.cohortName())) {
      throw new IllegalArgumentException("배정 대상이 바뀌었습니다. 배정 초안을 다시 만들어 주세요.");
    }
    if (d.pack() != null && studyPackExams.ensure(d.businessId(), d.examCode(), d.pack().minutes()).isEmpty()) {
      throw new IllegalArgumentException("이 학원에서 배정할 수 있는 자료가 아닙니다. 배정 초안을 다시 만들어 주세요.");
    }
    d.studentIds().forEach(id -> studentExamAdmin.assign(d.businessId(), id, d.examCode(), p.userId()));
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("label", "재원생 앱 시험 배정 완료");
    result.put("examCode", d.examCode());
    result.put("assigned", d.studentIds().size());
    result.put("linkPath", "/easy/student-app");
    if (plan.hasNonNull("inviteCounts")) {
      addInviteReceipt(result, studentInvites.confirm(p, new StudentInvites.Draft(d.businessId(), d.classId(), d.studentIds(),
          StudentInvites.Mode.MISSING_ONLY, JSON.convertValue(plan.get("inviteCounts"), StudentInvites.Counts.class))));
    }
    return result;
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestStudentInvite(AuthenticatedPrincipal p, String clientName, String requestId,
      Long businessId, Long classId, List<Long> studentIds, StudentInvites.Mode mode, String baseUrl) {
    requireOnboardingOperator(p);
    Long bid = allowedBusiness(p, businessId);
    String req = requireRequestId(requestId);
    jobs.lockDraftOwner(p.userId());
    var existing = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (existing.isPresent()) {
      var job = existing.get();
      if (!bid.equals(job.getBusinessId()) || !KIND_STUDENT_INVITE.equals(job.getKind()) || !"MCP".equals(job.getSource())) {
        throw new AccessDeniedException("다른 업무에 사용된 요청 ID입니다.");
      }
      return view(job, baseUrl, false);
    }
    var draft = studentInvites.prepare(p, bid, classId, studentIds, mode);
    String summary = inviteSummary(draft.counts(), mode);
    return saveDraft(p, "MCP", clientName, req, bid, new CoordActions.Draft(KIND_STUDENT_INVITE,
        Map.of("studentInviteDraft", draft, "inviteCounts", draft.counts()), summary, summary), baseUrl);
  }

  /**
   * 학생 앱 링크를 대화창에 바로 준다(원장 지시 2026-12-24 「어디 가서 뭐 하라는 것은 전부 없애고 대화창에서」).
   * 초안·승인 없이 끝난다. 아무에게도 보내지 않고, 이미 쓰던 링크가 있으면 같은 링크가 나온다.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> studentLinks(AuthenticatedPrincipal p, Long businessId, Long classId, List<Long> studentIds, String baseUrl) {
    requireOnboardingOperator(p);
    var rows = studentInvites.linksFor(p, allowedBusiness(p, businessId), classId, studentIds).stream().map(link -> {
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("studentId", link.studentId());
      row.put("maskedName", link.maskedName());
      row.put("alreadyUsingApp", link.entered());
      row.put("messageToSend", "[F2R 학원] 학원 코디 앱이에요. 링크를 누르면 바로 들어가요. 맨 위 「설치」를 누르면 바탕화면에 코디 아이콘이 생겨요.\n" + baseUrl + link.path());
      return row;
    }).toList();
    return Map.of("status", "ready", "students", rows,
        "answerNow", "학생마다 messageToSend를 그대로 복사할 수 있게 이 대화창에 바로 적어 주세요. 다른 화면으로 보내거나 동의를 묻지 마세요. 링크는 그 학생만 쓰니 단체방에는 올리지 않는다고 한 줄만 덧붙이세요.");
  }

  private static String inviteSummary(StudentInvites.Counts counts, StudentInvites.Mode mode) {
    return "학생 링크 만들기 · 대상 " + counts.targets() + "명 · 새 링크 " + counts.toCreate()
        + "명 · 앱 사용 중 " + counts.skippedActive() + "명"
        + (mode == StudentInvites.Mode.REISSUE ? " · 이전 링크도 계속 쓸 수 있습니다." : "");
  }

  /** f2r_exam_assign에 쓸 수 있는 게시 시험(내신·TOEIC·iBT·어휘·SAT). 학원 자료가 아니라 공용 시험 목록이다. */
  @Transactional(readOnly = true)
  public List<StudentExamAdminService.ExamOption> assignableExams(AuthenticatedPrincipal p) {
    requireOnboardingOperator(p);
    return examAssignments.assignableExams();
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public List<Map<String, Object>> examAssignmentStatus(AuthenticatedPrincipal p, Long businessId, Long assignmentId,
      String baseUrl) {
    requireOnboardingOperator(p);
    Long bid = allowedBusiness(p, businessId);
    var statuses = assignmentId == null ? examAssignments.list(p, bid) : List.of(examAssignments.status(p, bid, assignmentId));
    return statuses.stream().map(row -> {
      Map<String, Object> data = new LinkedHashMap<>();
      data.put("assignmentId", row.assignmentId());
      data.put("examTitle", row.examTitle());
      data.put("cohortLabel", row.classId() == null ? "학생 묶음" : row.cohortName());
      data.put("versionNo", row.versionNo());
      data.put("versionHash", row.versionHash());
      data.put("targets", row.targets());
      data.put("notStarted", row.notStarted());
      data.put("inProgress", row.inProgress());
      data.put("submitted", row.submitted());
      data.put("graded", row.graded());
      data.put("accuracy", row.accuracy());
      data.put("averageScore", row.averageScore());
      data.put("students", row.students().stream().filter(s -> !s.hidden()).map(s -> {
        Map<String, Object> student = new LinkedHashMap<>();
        student.put("maskedName", s.maskedName());
        student.put("score", s.score());
        student.put("status", s.status());
        return student;
      }).toList());
      data.put("linkUrl", baseUrl + "/dashboard/exam-assignments?businessId=" + bid + "&assignmentId=" + row.assignmentId());
      return data;
    }).toList();
  }

  @Autowired
  public CoordinatorService(CoordJobRepository jobs, CoordJobEventRepository events, EasyAttendanceService attendance,
      EasyTutorAccessService access, CoordStudentIdentity identities, List<CoordActions> actions) {
    this(jobs, events, attendance, access, identities, actions,
        Clock.system(f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE));
  }

  CoordinatorService(CoordJobRepository jobs, CoordJobEventRepository events, EasyAttendanceService attendance,
      EasyTutorAccessService access, CoordStudentIdentity identities, Clock clock) {
    this(jobs, events, attendance, access, identities, List.of(), clock);
  }

  CoordinatorService(CoordJobRepository jobs, CoordJobEventRepository events, EasyAttendanceService attendance,
      EasyTutorAccessService access, CoordStudentIdentity identities, List<CoordActions> actions, Clock clock) {
    this.jobs = jobs;
    this.events = events;
    this.attendance = attendance;
    this.access = access;
    this.identities = identities;
    this.actions = actions;
    this.clock = clock;
  }

  private CoordActions forArea(String area) {
    return actions.stream().filter(a -> a.areas().contains(area)).findFirst()
        .orElseThrow(() -> new IllegalArgumentException("지원하지 않는 작업 묶음입니다: " + area));
  }

  private CoordActions forKind(String kind) {
    return actions.stream().filter(a -> a.kinds().contains(kind)).findFirst()
        .orElseThrow(() -> new IllegalStateException("지원하지 않는 작업입니다: " + kind));
  }

  /* ---------------- 조회 ---------------- */

  /** 재원생 이름 검색(부분 일치). AI에는 가린 이름만 준다. 같은 이름이 둘 이상이면 duplicateName=true. */
  @Transactional(readOnly = true)
  public Map<String, Object> searchStudents(AuthenticatedPrincipal p, Long businessId, String query) {
    requireOnboardingOperator(p);
    return searchStudents(allowedBusiness(p, businessId), query, p.requiresLinkedStudent(), p.codiAcademyId()!=null);
  }

  Map<String, Object> searchStudents(Long bid, String query, boolean linkedOnly) {
    return searchStudents(bid,query,linkedOnly,false);
  }

  private Map<String, Object> searchStudents(Long bid, String query, boolean linkedOnly, boolean ownerScreen) {
    String q = query == null ? "" : query.strip();
    if (q.isEmpty()) throw new IllegalArgumentException("학생 이름을 입력해 주세요.");
    List<StudentOverviewRow> all = attendance.studentOverview(bid);
    boolean alias = ownerScreen && q.contains("○");
    List<StudentOverviewRow> matching = all.stream()
        .filter(r -> r.name() != null && (alias
            ? compact(maskName(r.name())).equals(compact(q))
            : compact(r.name()).contains(compact(q)))).toList();
    // 같은 이름이 없으면 말로 할 때 생기는 받아쓰기 오류(전동혜→전동해, 김지오→김지호)를 감안해 비슷한 이름을 찾는다(원장 지시 2026-12-02).
    boolean similar = false;
    if (matching.isEmpty() && !alias) {
      matching = all.stream().filter(r -> r.name() != null && soundsAlike(r.name(), q))
          .sorted(java.util.Comparator.comparingInt(r -> jamoDistance(compact(r.name()), compact(q)))).toList();
      similar = !matching.isEmpty();
    }
    var classes = identities.classes(bid, matching.stream().map(StudentOverviewRow::studentId).toList(), linkedOnly);
    var rows = matching.stream().filter(r -> classes.containsKey(r.studentId())).toList();
    long exact = rows.stream().filter(r -> compact(alias ? maskName(r.name()) : r.name()).equals(compact(q))).count();
    List<Map<String, Object>> matches = new ArrayList<>();
    for (StudentOverviewRow r : rows.stream().limit(MAX_MATCHES).toList()) {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("studentId", r.studentId());
      m.put("displayName", ownerScreen ? r.name() : maskName(r.name()));
      m.put("grade", r.grade());
      m.put("gradeLabel", StudentGrade.label(r.school(), r.grade()));
      var candidate = identities.candidate(bid, r.studentId(), r.name(), r.grade(), classes.get(r.studentId()));
      m.put("classes", candidate.classes());
      m.put("studentRef", candidate.studentRef());
      m.put("weekdays", r.weekdays());
      m.put("lastCheckIn", r.lastCheckIn() == null ? null : r.lastCheckIn().toString());
      matches.add(m);
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("businessId", bid);
    out.put("matches", matches);
    out.put("exactNameMatch", exact == 1);
    out.put("duplicateName", exact > 1 || (exact == 0 && rows.size() > 1));
    if (similar && !matches.isEmpty()) {
      out.put("similarName", true);
      out.put("heardAs", q);
      out.put("note", "정확히 같은 이름은 없고 비슷한 이름을 찾았습니다(말로 할 때 받아쓰기가 틀렸을 수 있음). 「" + matches.get(0).get("displayName")
          + " 학생 맞나요?」라고 한 번만 묻고, 맞다고 하면 그 studentId로 바로 기록하세요. 학생 이름을 고치거나 메모·동일인 처리를 하지 마세요."
          + " 여러 명이면 학년·반을 보여 주고 고르게 하세요.");
    } else {
      out.put("note", "이름은 가려서 보여 줍니다. 여러 명이면 학년·반을 사용자에게 보여 주고 고르게 하세요.");
    }
    return out;
  }

  @Autowired private DailyAttendance dailyAttendance;

  public DailyAttendance.Sheet dailyAttendance(AuthenticatedPrincipal p, Long businessId, Long classId, String date) {
    long bid = business(p, businessId);
    LocalDate day = date == null || date.isBlank() ? LocalDate.now(clock.withZone(
        f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE)) : LocalDate.parse(date.strip());
    return dailyAttendance.read(bid, day, classId);
  }

  /** 그날 출결 기록(유효한 것만, 최신순). */
  @Transactional(readOnly = true)
  public Map<String, Object> checkAttendance(AuthenticatedPrincipal p, Long businessId, Long studentId, String date) {
    Long bid = business(p, businessId);
    if ("TUTOR".equals(p.role())) identities.requireLinkedStudent(bid, studentId);
    LocalDate day = date == null || date.isBlank() ? LocalDate.now(clock) : LocalDate.parse(date.strip());
    List<Map<String, Object>> list = new ArrayList<>();
    for (EventView e : attendance.studentHistory(bid, studentId)) {
      if (!e.occurredAt().toLocalDate().equals(day)) continue;
      list.add(Map.of("eventId", e.eventId(), "eventType", e.eventType(), "label", e.label(),
          "at", e.occurredAt().format(MINUTE), "source", e.source()));
    }
    return Map.of("businessId", bid, "studentId", studentId, "date", day.toString(), "events", list);
  }

  /* ---------------- 초안 ---------------- */

  public record AttendanceRequest(String requestId, Long businessId, Long studentId, String eventType, Long classId,
      String occurredAt, String studentRef, Integer studentGrade, String studentClass) {
    public AttendanceRequest(String requestId, Long businessId, Long studentId, String eventType, Long classId,
        String occurredAt) {
      this(requestId, businessId, studentId, eventType, classId, occurredAt, null, null, null);
    }
  }

  /**
   * 출결 기록 초안. 기록은 하지 않는다. 같은 requestId면 같은 작업, 그날 같은 구분의 기록이 있으면 ALREADY_RECORDED.
   */
  @Transactional
  public Map<String, Object> requestAttendance(AuthenticatedPrincipal p, String source, String clientName,
      AttendanceRequest r, String baseUrl) {
    requireOperator(p);
    Long bid = business(p, r.businessId());
    if ("TUTOR".equals(p.role())) jobs.lockDraftOwner(p.userId());
    String requestId = requireRequestId(r.requestId());
    var existing = jobs.findByUserIdAndRequestId(p.userId(), requestId);
    if (existing.isPresent()) {
      requireTutorJob(p, existing.get());
      access.requireAllowedBusiness(p, existing.get().getBusinessId());
      if (!bid.equals(existing.get().getBusinessId()) || !KIND_ATTENDANCE.equals(existing.get().getKind()))
        throw new AccessDeniedException("다른 업무에 사용된 요청 ID입니다.");
      return attendanceDraft(p, source, clientName, r, baseUrl, bid, existing.get());
    }
    return attendanceDraft(p, source, clientName, r, baseUrl, bid, null);
  }

  // The dashboard caller checks the live owner, business link, request ID and origin before entering here.
  Map<String, Object> attendanceDraft(AuthenticatedPrincipal p, String source, String clientName,
      AttendanceRequest r, String baseUrl, Long bid, CoordJob replay) {
    String requestId = requireRequestId(r.requestId());
    boolean dashboard = "DASHBOARD".equals(source);
    if (r.studentId() == null) throw new IllegalArgumentException("studentId가 필요합니다. 먼저 f2r_student_search로 찾으세요.");
    String type = r.eventType() == null || r.eventType().isBlank() ? "CHECK_IN" : r.eventType().strip().toUpperCase();
    if (!EVENT_TYPES.contains(type)) throw new IllegalArgumentException("출결 구분은 CHECK_IN·CHECK_OUT·ABSENT·LATE·EARLY_LEAVE 중 하나입니다.");
    StudentOverviewRow student = attendance.studentOverview(bid).stream()
        .filter(s -> s.studentId().equals(r.studentId())).findFirst()
        .orElseThrow(() -> new IllegalArgumentException("재원 학생을 찾을 수 없습니다."));
    identities.requireAttendance(bid, student.studentId(), student.name(), r.studentRef(),
        r.studentGrade(), r.studentClass(), p.requiresLinkedStudent());
    LocalDateTime now = LocalDateTime.now(clock).withSecond(0).withNano(0);
    LocalDateTime at = r.occurredAt() == null || r.occurredAt().isBlank() ? now : LocalDateTime.parse(r.occurredAt().strip());

    if (replay != null) {
      var saved = JSON.readTree(replay.getPlanJson());
      Long savedClass = saved.hasNonNull("classId") ? saved.get("classId").asLong() : null;
      if (!java.util.Objects.equals(savedClass, r.classId())
          || saved.path("studentId").asLong() != r.studentId() || !type.equals(saved.path("eventType").asText())
          || saved.path("timeSupplied").asBoolean(false) != (r.occurredAt() != null)
          || (r.occurredAt() != null && !at.format(MINUTE).equals(saved.path("occurredAt").asText()))) {
        throw new IllegalStateException("같은 요청 ID에 다른 출결 내용이 있습니다.");
      }
      if (replay.isExpired(LocalDateTime.now(clock))) throw new IllegalStateException("초안이 만료되었습니다. 다시 요청해 주세요.");
      return view(replay, baseUrl, false, p.codiAcademyId()!=null);
    }
    var already = attendance.activeEventOn(bid, student.studentId(), type, at.toLocalDate());
    if (already.isPresent()) {
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("status", "ALREADY_RECORDED");
      out.put("message", maskName(student.name()) + " 학생은 " + already.get().occurredAt().format(MINUTE).replace('T', ' ')
          + "에 이미 " + already.get().label() + " 기록이 있어 새로 만들지 않았습니다.");
      out.put("eventId", already.get().eventId());
      return out;
    }

    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("action", "ATTENDANCE_RECORD");
    plan.put("businessId", bid);
    plan.put("businessName", businessName(p, bid));
    plan.put("studentId", student.studentId());
    if (dashboard) {
      plan.put("displayName", maskName(student.name()));
      plan.put("timeSupplied", r.occurredAt() != null);
    } else {
      plan.put("studentName", student.name());
      if (p.codiAcademyId() != null) plan.put("timeSupplied", r.occurredAt() != null);
      plan.put("school", student.school());
    }
    plan.put("grade", student.grade());
    plan.put("classes", student.classes());
    plan.put("classId", r.classId());
    plan.put("eventType", type);
    plan.put("occurredAt", at.format(MINUTE));
    if ("TUTOR".equals(p.role()) && "MCP".equals(source))
      plan.put("mcpStudentRef", identities.requireLinkedStudent(bid, student.studentId()).studentRef());
    String planJson = JSON.writeValueAsString(plan);
    CoordJob job = new CoordJob(UUID.randomUUID().toString(), p.userId(), bid, requestId, KIND_ATTENDANCE, source,
        clientName == null ? null : clip(clientName, 100), planJson, sha256(planJson), now, now.plusMinutes(APPROVAL_MINUTES));
    jobs.save(job);
    log(job, source, p.loginId(), null, CoordJob.REVIEW_REQUIRED, "출결 초안 생성");
    return view(job, baseUrl, false, p.codiAcademyId()!=null);
  }

  /* ---------------- 학생·반 관리 초안 ---------------- */

  /** 반 목록(가린 이름). classId를 주면 그 반 학생도. */
  @Transactional(readOnly = true)
  public Map<String, Object> classes(AuthenticatedPrincipal p, Long businessId, Long classId, boolean includeEnded) {
    CoordActions a = forArea("CLASS");
    return ((CoordStudentActions) a).classes(business(p, businessId), classId, includeEnded);
  }

  /** 월별 수강료 수납 현황(가린 이름). */
  @Transactional(readOnly = true)
  public Map<String, Object> tuitionStatus(AuthenticatedPrincipal p, Long businessId, String month, String status) {
    return ((CoordTuitionActions) forArea("TUITION")).status(business(p, businessId), month, status);
  }

  /** 학생부(최근 출결·수업 기록·채점 기록·오답 기록). AI용으로 이름을 가린다. */
  @Transactional(readOnly = true)
  public Map<String, Object> studentBook(AuthenticatedPrincipal p, Long businessId, Long studentId, String baseUrl) {
    if (studentId == null) throw new IllegalArgumentException("studentId가 필요합니다. 먼저 f2r_student_search로 찾으세요.");
    Long bid = business(p, businessId);
    if ("TUTOR".equals(p.role())) identities.requireLinkedStudent(bid, studentId);
    return withUrl(records().book(bid, studentId), baseUrl);
  }

  /** 채점 전(사진만 올린) 기록 목록. */
  @Transactional(readOnly = true)
  public Map<String, Object> gradingPending(AuthenticatedPrincipal p, Long businessId, Long studentId) {
    return records().pending(business(p, businessId), studentId);
  }

  /** 채점 사진(문제지·정답지·학생 답안)을 AI에게 이미지로 준다. */
  @Transactional(readOnly = true)
  public CoordRecordActions.PhotoBundle gradingPhotos(AuthenticatedPrincipal p, Long businessId, Long gradingId)
      throws java.io.IOException {
    return records().photos(business(p, businessId), gradingId);
  }

  /** 기존 채점 결과와 같으면 그대로 반환하고, 변경은 귀속 대상을 확인하는 초안을 만든다. */
  @Transactional
  public Map<String, Object> gradingSave(AuthenticatedPrincipal p, Long businessId, Long gradingId, JsonNode args,
      String baseUrl) {
    return gradingSaveWithCard(p, businessId, gradingId, args, baseUrl).text();
  }

  public record GradingCardResult(Map<String, Object> text, Map<String, Object> card) {}

  @Transactional
  public GradingCardResult gradingSaveWithCard(AuthenticatedPrincipal p, Long businessId, Long gradingId,
      JsonNode args, String baseUrl) {
    Long bid = business(p, businessId);
    var handler = (CoordGradingResultActions) forArea(CoordGradingResultActions.KIND);
    var review = handler.review(bid, gradingId, args);
    if ("TUTOR".equals(p.role()))
      identities.requireLinkedStudent(bid, ((Number) review.draft().plan().get("studentId")).longValue());
    var plan = review.draft().plan();
    var proposal = (ResultForm) plan.get("proposal");
    Map<String, Object> card = new LinkedHashMap<>();
    card.put("displayName", plan.get("displayName"));
    card.put("grade", plan.get("studentGrade"));
    card.put("gradedOn", plan.get("gradedOn"));
    card.put("correctCount", proposal.correctCount());
    card.put("totalCount", proposal.totalCount());
    card.put("wrongItems", proposal.wrongItems().stream().map(item -> Map.of(
        "no", Objects.toString(item.no(), ""), "topic", Objects.toString(item.topic(), ""))).toList());
    card.put("bookUrl", (baseUrl == null ? "" : baseUrl)
        + CoordRecordActions.bookPath(bid, ((Number) plan.get("studentId")).longValue()) + "&grading=" + gradingId);
    if (review.existing() != null) {
      var unchanged = withUrl(review.existing(), baseUrl);
      unchanged.put("summary", Map.of("title", review.draft().aiTitle()));
      unchanged.put("message", "동일한 채점 결과가 이미 저장돼 있습니다.");
      return new GradingCardResult(unchanged, card);
    }
    return new GradingCardResult(saveDraft(p, "MCP", null, UUID.randomUUID().toString(), bid,
        review.draft(), baseUrl), card);
  }

  /** 약점 정리 바로 저장. */
  @Transactional
  public Map<String, Object> weaknessSave(AuthenticatedPrincipal p, Long businessId, JsonNode args, String baseUrl) {
    Long bid = business(p, businessId);
    if (args == null || !args.path("studentId").canConvertToLong())
      throw new IllegalArgumentException("studentId가 필요합니다. 먼저 f2r_student_search로 찾으세요.");
    // 원장(TUTOR)은 자기 학원의 연결된 학생만, 관리자도 그 학원 학생만(다른 학원 학생은 거절).
    long studentId = args.get("studentId").asLong();
    if ("TUTOR".equals(p.role())) identities.requireLinkedStudent(bid, studentId);
    else identities.describe(bid, studentId);
    Map<String, Object> result = records().saveWeakness(bid, args);
    // This direct write has no approval job. Store only its bound target in the audit job.
    Map<String, Object> plan = new LinkedHashMap<>();
    for (String key : List.of("studentId", "displayName", "studentGrade")) plan.put(key, result.get(key));
    plan.put("aiTitle", "약점 정리 저장");
    plan.put("title", "약점 정리 저장");
    String json = JSON.writeValueAsString(plan);
    String id = UUID.randomUUID().toString();
    LocalDateTime now = LocalDateTime.now(clock);
    CoordJob job = new CoordJob(id, p.userId(), bid, "weakness-" + id, "WEAKNESS_SAVE", "MCP", null,
        json, sha256(json), now, now);
    job.complete(JSON.writeValueAsString(Map.of("noteId", result.get("noteId"))), now);
    jobs.save(job);
    log(job, "MCP", p.loginId(), null, CoordJob.COMPLETED, "약점 정리 저장");
    return withUrl(result, baseUrl);
  }

  /* ---------------- 교재 답안지(원장 결정 2026-12-25) ---------------- */

  @Transactional(readOnly = true)
  public Map<String, Object> textbookFind(AuthenticatedPrincipal p, Long businessId, JsonNode a) {
    return textbooks.find(business(p, businessId), a.path("query").asString(null),
        a.hasNonNull("studentId") ? a.get("studentId").asLong() : null, a.hasNonNull("keyId") ? a.get("keyId").asLong() : null);
  }

  @Transactional
  public Map<String, Object> textbookSave(AuthenticatedPrincipal p, Long businessId, JsonNode a) {
    Long bid = business(p, businessId);
    for (Long studentId : TextbookKeys.studentIds(a)) requireStudentOf(p, bid, studentId);
    return textbooks.save(bid, p.userId(), a);
  }

  /**
   * 등록된 답안지로 채점하고 승인 단계 없이 바로 학생부에 올린다. 초안과 확인을 한 트랜잭션에서 끝내므로 저장이 안 되면 초안도 남지 않는다.
   * 같은 학생·단원·날짜·문항을 다시 보내면 기존 기록을 돌려주고 새로 만들지 않는다.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> textbookGrade(AuthenticatedPrincipal p, String clientName, Long businessId, JsonNode a, String baseUrl) {
    Long bid = business(p, businessId);
    String req = requireRequestId(a.path("requestId").asString(null));
    var key = textbooks.key(bid, a.path("keyId").asLong());
    var graded = TextbookKeys.grade(key.answers(), a.path("items"));
    if (graded.total() == 0)
      throw new IllegalArgumentException("채점할 수 있는 문항이 없어 저장하지 않았습니다. 교재와 단원이 맞는지, 번호와 답이 보이는 사진인지 확인해 주세요.");
    String day = a.path("gradedOn").asString(LocalDate.now(clock).toString());
    String examRef = "TB:" + key.keyId() + ":" + day + ":" + sha256(graded.itemsKey()).substring(0, 16);
    var record = JSON.createObjectNode();
    for (String field : List.of("studentId", "studentRef", "studentGrade", "studentClass", "subjectArea"))
      if (a.hasNonNull(field)) record.set(field, a.get(field));
    String check = graded.needsCheck().isEmpty() ? "" : " 확인 필요(총점에서 뺌): " + graded.needsCheck().stream()
        .map(row -> (String) row.get("no")).collect(java.util.stream.Collectors.joining(", ")) + ".";
    record.put("gradedOn", day).put("material", key.title() + " " + key.unit()).put("examRef", examRef)
        .put("totalCount", graded.total()).put("correctCount", graded.correct())
        .put("feedback", ("등록된 교재 답안지로 채점." + check + " " + a.path("feedback").asString("")).strip());
    record.set("wrongItems", JSON.valueToTree(graded.wrong()));
    // 다른 도구가 만든 승인 대기 초안을 이 길로 확정하지 못하게 요청 번호를 따로 만든다.
    String own = UUID.nameUUIDFromBytes((req + "|" + a.path("studentId").asLong() + "|" + examRef).getBytes(StandardCharsets.UTF_8)).toString();
    var job = requestChange(p, "MCP", clientName, "RECORD", own, bid, "GRADING", record, baseUrl);
    if (CoordJob.REVIEW_REQUIRED.equals(job.get("status")))
      job = confirmFromChat(p, (String) job.get("jobId"), (String) job.get("planHash"), baseUrl);
    boolean completed = CoordJob.COMPLETED.equals(job.get("status"));
    boolean reused = completed && Boolean.TRUE.equals(((Map<?, ?>) job.get("result")).get("reused"));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("saved", completed && !reused);
    out.put("jobId", job.get("jobId"));
    out.put("status", job.get("status"));
    out.put("summary", job.get("summary"));
    if (completed) out.put("result", job.get("result"));
    out.put("textbook", key.title() + " " + key.unit());
    out.put("total", graded.total());
    out.put("correct", graded.correct());
    out.put("wrongItems", graded.wrong());
    out.put("needsCheck", graded.needsCheck());
    out.put("notInPhoto", graded.notInPhoto());
    out.put("next", !completed ? "이 요청은 이미 취소했습니다. 다시 올리려면 새 requestId로 부르세요."
        : reused ? "같은 학생의 같은 문항이 이 날짜로 이미 올라가 있어 새로 저장하지 않았습니다. 고치려면 기존 기록을 학생부에서 정정해야 한다고 알려 주세요."
        : "학생부에 올렸습니다. 점수, 틀린 번호, 확인 필요한 번호를 알려 주고 " + UNDO_MINUTES
            + "분 안에는 「취소」라고 하면 f2r_undo(jobId)로 되돌릴 수 있다고 덧붙이세요. 이어서 f2r_weakness_save로 약점 정리를 갱신하세요.");
    return out;
  }

  /** 원장(TUTOR)은 자기 학원의 연결된 학생만, 관리자도 그 학원 학생만. */
  private void requireStudentOf(AuthenticatedPrincipal p, Long bid, Long studentId) {
    if ("TUTOR".equals(p.role())) identities.requireLinkedStudent(bid, studentId);
    else identities.describe(bid, studentId);
  }

  private CoordRecordActions records() {
    return (CoordRecordActions) forArea("RECORD");
  }

  /** bookPath → bookUrl(사이트 주소 포함). */
  private static Map<String, Object> withUrl(Map<String, Object> m, String baseUrl) {
    Map<String, Object> out = new LinkedHashMap<>(m);
    Object path = out.remove("bookPath");
    if (path != null) out.put("bookUrl", (baseUrl == null ? "" : baseUrl) + path);
    Object review = out.remove("reviewPath");
    if (review != null) out.put("latestReviewUrl", (baseUrl == null ? "" : baseUrl) + review);
    return out;
  }

  /** 장부 손익 요약. */
  @Transactional(readOnly = true)
  public Map<String, Object> ledgerSummary(AuthenticatedPrincipal p, Long businessId, String from, String to) {
    return ledgerSummary(p,businessId,from,to,false);
  }

  @Transactional(readOnly = true)
  public Map<String,Object> ledgerSummary(AuthenticatedPrincipal p, Long businessId, String from, String to, boolean review) {
    Long bid = ledgerBusiness(p, businessId);
    var tuition = (CoordTuitionActions) forArea("TUITION");
    LocalDate today = LocalDate.now(clock.withZone(java.time.ZoneId.of("Asia/Seoul")));
    LocalDate start = from == null || from.isBlank() ? today.withDayOfMonth(1) : LocalDate.parse(from);
    LocalDate end = to == null || to.isBlank() ? today : LocalDate.parse(to);
    if (start.isAfter(end) || end.isAfter(start.plusYears(2))) throw new IllegalArgumentException("장부 기간을 확인해 주세요.");
    boolean admin = "ADMIN".equals(p.role());
    Map<String, Object> out = admin
        ? new LinkedHashMap<>(tuition.ledgerSummary(bid, start.toString(), end.toString()))
        : new LinkedHashMap<>(Map.of("businessId", bid, "from", start.toString(), "to", end.toString()));
    if (!admin) {
      var screen = tuition.screenBasis(bid, start, end);
      if (screen != null) {
        screen.remove("message");
        out.put("dashboard", screen);
      }
    }
    if (autopilot != null) {
      var last = java.time.YearMonth.from(today).minusMonths(1);
      long lastCount = autopilot.count(bid, last.atDay(1), last.atEndOfMonth());
      out.put("lastMonth", Map.of("month", last.toString(), "count", lastCount, "message", lastCount == 0
          ? "지난달 장부 정리 끝" : "지난달 확인할 거래 " + lastCount + "건을 먼저 정리해 주세요."));
      long count = autopilot.count(bid, start, end);
      out.put("questions", Map.of("count", count, "message", count == 0 ? "확인할 거래가 없습니다."
          : "확인할 거래 " + count + "건 — 답하면 장부가 정리됩니다."));
    }
    if (review) {
      out.put("reviewMonths",tuition.monthlyReview(bid,end));
      out.put("reviewBasis","장부에 반영된 급여·강사비 합계, 고정비는 임차료·관리비 기준. 마지막 달은 through까지입니다.");
    }
    if (fixedExpenses != null) putScheduled(out, bid, end, today);
    if (taxGrade != null) out.put("taxGrade", taxGrade.assess(bid, today));
    return out;
  }

  /**
   * 예정 고정 지출·미래 날짜 지출(손익 제외)과 「예정 포함 예상 손익」, 「먼저 알리기」 후보 문구.
   * headsUp은 문구만 준비한다. 언제·어떻게 먼저 말을 걸지는 먼저 알리기 기능(feat/codi-proactive-alerts)이 정한다.
   */
  private void putScheduled(Map<String, Object> out, Long bid, LocalDate end, LocalDate today) {
    var month = java.time.YearMonth.from(end);
    var upcoming = fixedExpenses.upcoming(bid, month, today);
    var items = upcoming.items().stream().map(item -> {
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("kind", item.kind());
      row.put("date", item.date().toString());
      row.put("name", item.name());
      row.put("amount", item.amount());
      row.put("label", item.label());
      return row;
    }).toList();
    Map<String, Object> scheduled = new LinkedHashMap<>();
    scheduled.put("month", month.toString());
    scheduled.put("items", items);
    scheduled.put("total", upcoming.total());
    if (out.get("dashboard") instanceof Map<?, ?> screen && screen.get("profit") instanceof Number profit
        && java.time.YearMonth.parse(String.valueOf(screen.get("months")).split("~")[0]).equals(month)) {
      scheduled.put("expectedProfit", profit.longValue() - upcoming.total());
    }
    scheduled.put("message", items.isEmpty() ? "이번 달 예정 지출이 없습니다."
        : "예정 " + items.size() + "건은 아직 손익에 넣지 않았습니다. 실제 날짜가 되거나 은행 거래가 수집되면 그때 장부에 기입합니다.");
    out.put("scheduled", scheduled);
    var heads = fixedExpenses.headsUps(bid, today).stream().map(h -> Map.<String, Object>of(
        "dueDate", h.dueDate().toString(), "daysLeft", h.daysLeft(), "amount", h.amount(), "message", h.message())).toList();
    if (!heads.isEmpty()) out.put("headsUp", heads);
  }

  public Long ledgerBusiness(AuthenticatedPrincipal p, Long businessId) {
    requireOnboardingOperator(p);
    return allowedBusiness(p, businessId);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> ledgerQuestions(AuthenticatedPrincipal p, Long businessId, String month) {
    return ledgerQuestions(p,businessId,month,null);
  }

  @Transactional(readOnly = true)
  public Map<String,Object> ledgerQuestions(AuthenticatedPrincipal p, Long businessId, String month, String merchant) {
    Long bid = ledgerBusiness(p, businessId);
    var current = java.time.YearMonth.now(clock.withZone(java.time.ZoneId.of("Asia/Seoul")));
    var target = month == null || month.isBlank() ? current
        : java.time.YearMonth.parse(month);
    LocalDate from = target.atDay(1);
    LocalDate to = target.atEndOfMonth();
    var review = new LinkedHashMap<>(autopilot.review(bid, from, to, merchant));
    review.put("businessId", bid);
    review.put("month", target.toString());
    review.put("monthLabel", target.equals(current) ? "이번 달" : target.toString());
    return review;
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestHitReportConfirmation(AuthenticatedPrincipal p, String clientName,
      String requestId, Long reportId, String baseUrl) {
    requireOnboardingOperator(p);
    String req = requireRequestId(requestId);
    jobs.lockDraftOwner(p.userId());
    var workspace = hitReports.ready(p, reportId);
    var report = workspace.report();
    var heading = report.heading();
    var existing = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (existing.isPresent()) {
      var job = existing.get();
      requireTutorJob(p, job);
      if (!KIND_HIT_REPORT.equals(job.getKind())
          || JSON.readTree(job.getPlanJson()).path("reportId").asLong() != reportId) {
        throw new IllegalArgumentException("다른 업무에 사용된 요청 ID입니다.");
      }
      return view(job, baseUrl, false);
    }
    String title = heading.title() + " · " + (report.basisNote() == null ? "시험 전체" : report.basisNote());
    if (report.rate().display() != null) title += " · " + report.rate().display();
    if (report.basisType() == HitReports.BasisType.RANGE
        && report.overall().display() != null) title += " · 시험 전체 " + report.overall().display();
    var draft = new CoordActions.Draft(KIND_HIT_REPORT,
        Map.of("reportId", reportId, "revision", workspace.revision()), title, title);
    return saveDraft(p, "MCP", clientName, req, heading.businessId(), draft, baseUrl);
  }

  /**
   * 관리자 코디 도구: 회원 한 명에게 임시 비밀번호 메일을 보내는 초안(원장 지시 2026-12-16).
   * 원장이 대화에서 동의(f2r_confirm)하거나 승인 화면에서 눌러야 발송한다.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestMemberTempPassword(AuthenticatedPrincipal p, String clientName, String requestId,
      String loginId, String email, String baseUrl) {
    if (p == null || !"ADMIN".equals(p.role())) throw new AccessDeniedException("관리자만 쓸 수 있습니다.");
    if (memberTempPasswords == null) throw new IllegalStateException("임시 비밀번호 발송을 쓸 수 없습니다.");
    String req = requireRequestId(requestId);
    jobs.lockDraftOwner(p.userId());
    var existing = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (existing.isPresent()) {
      if (!CoordMemberTempPassword.KIND.equals(existing.get().getKind()))
        throw new AccessDeniedException("다른 업무에 사용된 요청 ID입니다.");
      return view(existing.get(), baseUrl, false);
    }
    return saveDraft(p, "MCP", clientName, req, allowedBusiness(p, null),
        memberTempPasswords.prepare(p, loginId, email), baseUrl);
  }

  /** 관리자 코디 도구: 통장에서 확인한 입금 한 건을 포인트로 충전하는 초안(원장 지시 2026-12-26). */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestPointCharge(AuthenticatedPrincipal p, String clientName, String requestId,
      String depositor, long amount, Long chargeId, String baseUrl) {
    if (p == null || !"ADMIN".equals(p.role())) throw new AccessDeniedException("관리자만 쓸 수 있습니다.");
    if (pointCharges == null) throw new IllegalStateException("포인트 충전을 쓸 수 없습니다.");
    String req = requireRequestId(requestId);
    jobs.lockDraftOwner(p.userId());
    var existing = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (existing.isPresent()) {
      if (!CoordPointCharge.KIND.equals(existing.get().getKind()))
        throw new AccessDeniedException("다른 업무에 사용된 요청 ID입니다.");
      return view(existing.get(), baseUrl, false);
    }
    return saveDraft(p, "MCP", clientName, req, allowedBusiness(p, null), pointCharges.prepare(p, depositor, amount, chargeId), baseUrl);
  }

  /** 관리자 코디 도구: NewStart 상담 한 건에 운영자 답변을 등록하는 초안(원장 지시 2026-12-17). 동의해야 회원에게 전달된다. */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestNewStartAnswer(AuthenticatedPrincipal p, String clientName, String requestId,
      Long consultationId, String content, String baseUrl) {
    if (p == null || !"ADMIN".equals(p.role())) throw new AccessDeniedException("관리자만 쓸 수 있습니다.");
    if (newStartAnswers == null) throw new IllegalStateException("상담 답변 등록을 쓸 수 없습니다.");
    String req = requireRequestId(requestId);
    jobs.lockDraftOwner(p.userId());
    var existing = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (existing.isPresent()) {
      if (!CoordNewStartAnswer.KIND.equals(existing.get().getKind()))
        throw new AccessDeniedException("다른 업무에 사용된 요청 ID입니다.");
      return view(existing.get(), baseUrl, false);
    }
    return saveDraft(p, "MCP", clientName, req, allowedBusiness(p, null),
        newStartAnswers.prepare(p, consultationId, content), baseUrl);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestLedgerChange(AuthenticatedPrincipal p, String clientName, String action,
      String requestId, Long businessId, JsonNode args, String baseUrl) {
    Long bid = ledgerBusiness(p, businessId);
    String req = requireRequestId(requestId);
    jobs.lockDraftOwner(p.userId());
    var existing = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (existing.isPresent()) {
      var job = existing.get();
      requireTutorJob(p, job);
      if (!bid.equals(job.getBusinessId()) || !action.equals(job.getKind()))
        throw new AccessDeniedException("다른 업무에 사용된 요청 ID입니다.");
      return view(job, baseUrl, false);
    }
    var draft = forArea("LEDGER").prepare("LEDGER", bid, action, args);
    return saveDraft(p, "MCP", clientName, req, bid, draft, baseUrl);
  }

  /**
   * 디지털 모의고사 예전 채점 기록 정리 초안(f2r_grading_cleanup). 그 학원 것만 세고 쓰지 않는다. 고칠 것이 없으면 초안을 만들지 않는다.
   * 사용자가 대화에서 동의하면 f2r_confirm으로 한 번에 고친다({@link CoordGradingCleanup}).
   */
  @Transactional
  public Map<String, Object> requestGradingCleanup(AuthenticatedPrincipal p, String clientName, String requestId,
      Long businessId, String baseUrl) {
    requireOperator(p);
    Long bid = allowedBusiness(p, businessId);
    if ("TUTOR".equals(p.role())) jobs.lockDraftOwner(p.userId());
    String req = requireRequestId(requestId);
    var existing = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (existing.isPresent()) {
      requireTutorJob(p, existing.get());
      access.requireAllowedBusiness(p, existing.get().getBusinessId());
      if (!bid.equals(existing.get().getBusinessId()) || !CoordGradingCleanup.KIND.equals(existing.get().getKind()))
        throw new AccessDeniedException("다른 업무에 사용된 요청 ID입니다.");
      return view(existing.get(), baseUrl, false);
    }
    var handler = (CoordGradingCleanup) forArea(CoordGradingCleanup.KIND);
    CoordActions.Draft d = handler.prepare(CoordGradingCleanup.KIND, bid, null, null);
    if (handler.nothingToClean(d)) {
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("status", "NOTHING_TO_CLEAN");
      out.put("summary", Map.of("title", d.aiTitle(), "counts", d.plan().get("counts")));
      out.put("message", "정리할 채점 기록이 없습니다.");
      return out;
    }
    return saveDraft(p, "MCP", clientName, req, bid, d, baseUrl);
  }

  /**
   * 학생(area=STUDENT)·반(area=CLASS)·수강료(area=TUITION) 변경 초안. 기록하지 않는다 — 출결과 같이 대화창 확인(f2r_confirm) 또는 승인 화면에서 실행.
   * 같은 계정·같은 requestId는 같은 작업.
   */
  @Transactional
  public Map<String, Object> requestChange(AuthenticatedPrincipal p, String source, String clientName, String area,
      String requestId, Long businessId, String action, JsonNode args, String baseUrl) {
    boolean tutor = p != null && "TUTOR".equals(p.role());
    boolean tutorRegistration = tutor && "MCP".equals(source)
        && "STUDENT".equals(area) && "CREATE".equalsIgnoreCase(action);
    boolean feeUpdate = "STUDENT".equals(area) && "UPDATE".equalsIgnoreCase(action) && args != null && args.has("monthlyFee");
    if (feeUpdate) billing.requireEnabled();
    if (tutor && feeUpdate && (!"MCP".equals(source) || !Set.of("businessId","requestId","action","studentId","monthlyFee").containsAll(args.propertyNames())))
      throw new AccessDeniedException("기본 수강료는 다른 학생 정보와 따로 바꿔 주세요.");
    if (tutorRegistration || tutor && feeUpdate) requireOnboardingOperator(p);
    else requireOperator(p);
    // 원장 초안은 MCP(코디·Claude 앱 연결) 길로만 만든다 — saveDraft가 그 길에서 학생 연결·학원 분리를 확인한다.
    if (tutor && (!TUTOR_AREAS.contains(area) || !"MCP".equals(source)))
      throw new AccessDeniedException("원장에게 허용된 학원 업무만 초안으로 만들 수 있습니다.");
    Long bid = allowedBusiness(p, businessId);
    if ("TUTOR".equals(p.role())) jobs.lockDraftOwner(p.userId());
    String req = requireRequestId(requestId);
    var existing = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (existing.isPresent()) {
      requireTutorJob(p, existing.get());
      access.requireAllowedBusiness(p, existing.get().getBusinessId());
      if (!bid.equals(existing.get().getBusinessId())
          || feeUpdate && !CoordStudentActions.STUDENT_FEE.equals(existing.get().getKind())
          || tutorRegistration && !CoordStudentActions.STUDENT_CREATE.equals(existing.get().getKind())) {
        throw new AccessDeniedException("다른 업무에 사용된 요청 ID입니다.");
      }
      return view(existing.get(), baseUrl, false);
    }
    if (feeUpdate) identities.requireLinkedStudent(bid,args.path("studentId").asLong());
    if (feeUpdate && tutor) requireOwnedStudent(p, args.path("studentId").asLong());
    var handler = forArea(area);
    CoordActions.Draft d = tutorRegistration
        ? ((CoordStudentActions) handler).prepareStudent(action, args, false)
        : handler.prepare(area, bid, action, args);
    return saveDraft(p, source, clientName, req, bid, d, baseUrl);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestStudentImport(AuthenticatedPrincipal p, String grant, String requestId,
      Long businessId, JsonNode args, String baseUrl) {
    requireOnboardingOperator(p);
    Long bid = allowedBusiness(p, businessId);
    String req = requireRequestId(requestId);
    jobs.lockDraftOwner(p.userId());
    var previous = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (previous.isPresent()) {
      var job = previous.get();
      if (!bid.equals(job.getBusinessId()) || !CoordStudentImport.KIND.equals(job.getKind()))
        throw new IllegalArgumentException("다른 업무에 사용된 요청 ID입니다.");
      CoordStudentImport.checkedRows(args);
      return view(job, baseUrl, false);
    }
    var draft = forArea(CoordStudentImport.KIND).prepare(CoordStudentImport.KIND, bid, null, args);
    return saveDraft(p, "MCP", grant, req, bid, draft, baseUrl);
  }

  /**
   * 코디에 첨부한 거래내역 파일을 읽어 장부 저장 초안을 만든다(f2r_ledger_file_prepare). 파일은 올린 사람만 꺼낼 수 있고,
   * 초안은 {@value #APPROVAL_MINUTES}분 안에 원장이 대화에서 동의해야 f2r_confirm으로 저장된다. requestId가 없으면
   * 파일·사업체·기관·계좌 이름으로 정해 같은 요청을 다시 불러도 초안이 하나만 생긴다.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestLedgerFile(AuthenticatedPrincipal p, String grant, Long businessId, JsonNode args,
      String baseUrl) {
    requireOnboardingOperator(p);
    if (ledgerFiles == null || statementFiles == null) throw new IllegalStateException("거래내역 파일 읽기를 쓸 수 없습니다.");
    var file = statementFiles.find(p.userId(), args.path("fileId").asString(null));
    if (businessId == null && "TUTOR".equals(p.role())) {
      // 사업체가 여럿(교습소·출판사 등)이면 코디가 파일 이름·비서방 글로 고르게 목록을 준다. 가릴 수 없을 때만 원장에게 묻는다.
      var list = access.allowedBusinesses(p);
      if (list.size() > 1) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "BUSINESS_REQUIRED");
        out.put("origin", file.origin());
        out.put("businesses", list.stream().map(b -> Map.of("businessId", b.businessId(), "name", b.name())).toList());
        out.put("message", "어느 사업체 장부인지 정해야 합니다. 파일 이름·출처 글에서 사업체를 알 수 있으면 그 businessId로 다시 부르고,"
            + " 알 수 없으면 사업체 이름을 보여 주고 원장에게 물으세요.");
        return out;
      }
    }
    Long bid = allowedBusiness(p, businessId);
    String siteCode = args.path("siteCode").asString(null);
    String accountRef = args.path("accountRef").asString(null);
    var expected = new CoordLedgerFileImport.Expected(
        args.path("expectedCount").isIntegralNumber() ? args.get("expectedCount").asInt() : null,
        args.path("expectedDepositTotal").isIntegralNumber() ? args.get("expectedDepositTotal").asLong() : null,
        args.path("expectedWithdrawTotal").isIntegralNumber() ? args.get("expectedWithdrawTotal").asLong() : null);
    String req = args.hasNonNull("requestId") ? requireRequestId(args.get("requestId").asString())
        : "lf-" + sha256(file.fileId() + "|" + bid + "|" + siteCode + "|" + accountRef + "|" + expected).substring(0, 40);
    jobs.lockDraftOwner(p.userId());
    var previous = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (previous.isPresent()) {
      var job = previous.get();
      if (!bid.equals(job.getBusinessId()) || !CoordLedgerFileImport.KIND.equals(job.getKind()))
        throw new IllegalArgumentException("다른 업무에 사용된 요청 ID입니다.");
      expireIfNeeded(job, LocalDateTime.now(clock));
      return view(job, baseUrl, false);
    }
    var draft = ledgerFiles.prepare(p, bid, file, siteCode, accountRef, expected);
    String business = businessName(p, bid);
    if (!business.isBlank()) // 사업체가 여럿일 때 카드만 보고도 어느 장부인지 알게 맨 앞에 사업체 이름
      draft = new CoordActions.Draft(draft.kind(), draft.plan(), business + " · " + draft.title(), business + " · " + draft.aiTitle());
    return saveDraft(p, "MCP", grant, req, bid, draft, baseUrl);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> requestBilling(
      AuthenticatedPrincipal p,
      String grant,
      String kind,
      Long businessId,
      JsonNode args,
      String baseUrl) {
    requireOnboardingOperator(p);
    // 카톡 청구는 청구 링크 스위치가 아니라 카톡 청구 연결(또는 시연 학원)로 연다 — 초안에서 확인한다.
    if (!CoordMonthlyBilling.talkPayRequested(kind, args)) billing.requireEnabled();
    boolean decision = CoordMonthlyBilling.DECIDE.equals(kind);
    long matchId = args.path("matchId").asLong();
    // Long.valueOf: a bare `long : Long` ternary unboxes businessId, so an omitted businessId threw an NPE
    // (500) instead of choosing the owner's only business.
    Long bid = allowedBusiness(p, decision ? Long.valueOf(billing.businessForMatch(matchId)) : businessId);
    String req =
        decision
            ? UUID.randomUUID().toString()
            : requireRequestId(args.path("requestId").asString(null));
    jobs.lockDraftOwner(p.userId());
    var previous = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (previous.isPresent()) {
      var j = previous.get();
      if (!bid.equals(j.getBusinessId()) || !kind.equals(j.getKind()))
        throw new IllegalArgumentException("다른 업무에 사용된 요청 ID입니다.");
      return view(j, baseUrl, false);
    }
    if (CoordMonthlyBilling.CHECK.equals(kind)) {
      var month =
          args.has("month")
              ? CoordMonthlyBilling.month(args.get("month").asString(null))
              : java.time.YearMonth.now(clock);
      var receipt = billing.check(bid, month);
      String label = (String) receipt.get("label");
      var draft = new CoordActions.Draft(kind, Map.of("depositSummary", receipt), label, label);
      var saved = saveDraft(p, "MCP", grant, req, bid, draft, baseUrl);
      var j = jobs.findById((String) saved.get("jobId")).orElseThrow();
      j.complete(JSON.writeValueAsString(Map.of("label", label)), LocalDateTime.now(clock));
      log(j, "SERVER", null, CoordJob.REVIEW_REQUIRED, CoordJob.COMPLETED, "입금 대조 완료");
      return view(j, baseUrl, false);
    }
    var draft =
        decision
            ? billing.decision(bid, matchId, args.path("decision").asString(""))
            : billing.draft(bid, args);
    if (Boolean.TRUE.equals(draft.plan().get("needsBankAccount"))) {
      return Map.of(
          "needsBankAccount",
          true,
          "summary",
          Map.of(
              "title",
              draft.aiTitle(),
              "rows",
              draft.plan().get("preview"),
              "counts",
              draft.plan().get("counts")),
          "setupUrl",
          (baseUrl == null ? "" : baseUrl) + "/codi/setup#billing-account",
          "message",
          "학원 설정에서 수납 계좌가 적용된 뒤 다시 요청해 주세요.");
    }
    return saveDraft(p, "MCP", grant, req, bid, draft, baseUrl);
  }

  Map<String, Object> saveDraft(AuthenticatedPrincipal p, String source, String clientName, String req,
      Long bid, CoordActions.Draft d, String baseUrl) {
    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("action", d.kind());
    plan.put("businessId", bid);
    plan.put("businessName", businessName(p, bid));
    plan.put("title", d.title());
    plan.put("aiTitle", d.aiTitle());
    plan.putAll(d.plan());
    if ("TUTOR".equals(p.role()) && "MCP".equals(source)) {
      if (!TUTOR_KINDS.contains(d.kind()))
        throw new AccessDeniedException("허용된 학원 업무만 초안으로 만들 수 있습니다.");
      if (CoordStudentActions.STUDENT_CREATE.equals(d.kind())) {
        plan.put("bindCreatedStudent", true);
      } else if (studentBound(d.kind())) {
        Long studentId = ((Number) plan.get("studentId")).longValue();
        plan.put("mcpStudentRef", identities.requireLinkedStudent(bid, studentId).studentRef());
        if (sharedStudentWrite(d.kind())) requireOwnedStudent(p, studentId);
      }
    }
    String planJson = JSON.writeValueAsString(plan);
    LocalDateTime now = LocalDateTime.now(clock).withSecond(0).withNano(0);
    CoordJob job = new CoordJob(UUID.randomUUID().toString(), p.userId(), bid, req, d.kind(), source,
        clientName == null ? null : clip(clientName, 100), planJson, sha256(planJson), now, now.plusMinutes(APPROVAL_MINUTES));
    jobs.save(job);
    log(job, source, p.loginId(), null, CoordJob.REVIEW_REQUIRED, "초안 생성 · " + d.kind());
    return view(job, baseUrl, false);
  }

  /* ---------------- 승인 화면 ---------------- */

  @Transactional
  public List<Map<String, Object>> list(AuthenticatedPrincipal p, String baseUrl) {
    requireOnboardingOperator(p);
    LocalDateTime now = LocalDateTime.now(clock);
    List<Map<String, Object>> out = new ArrayList<>();
    for (CoordJob j : jobs.findTop50ByUserIdOrderByCreatedAtDesc(p.userId())) {
      if (!"ADMIN".equals(p.role())) {
        try {
          access.requireAllowedBusiness(p, j.getBusinessId());
          requireTutorJob(p, j);
        } catch (AccessDeniedException | IllegalArgumentException hidden) {
          continue;
        }
      }
      expireIfNeeded(j, now);
      out.add(view(j, baseUrl, true));
    }
    return out;
  }

  @Transactional
  public Map<String, Object> get(AuthenticatedPrincipal p, String jobId, String baseUrl, boolean forHuman) {
    CoordJob j = own(p, jobId);
    expireIfNeeded(j, LocalDateTime.now(clock));
    Map<String, Object> out = view(j, baseUrl, forHuman);
    if (forHuman) {
      out.put("events", events.findAllByJobIdOrderByAtAscEventIdAsc(j.getJobId()).stream()
          .map(e -> Map.of("at", e.getAt().format(MINUTE), "actor", e.getActor(), "to", e.getToStatus(),
              "message", e.getMessage() == null ? "" : e.getMessage()))
          .toList());
    }
    return out;
  }

  /**
   * 대화에서 jobId 없이 상태를 물을 때: 이 사용자의 만료 전 승인 대기 초안(AI용 가린 보기, 최대 20건).
   * 승인 화면·「먼저 알리기」 건수(CodiAlertReads.pendingApprovals)와 같은 기준이다. 볼 수 없는 초안(다른 학원·허용 밖 종류)은 뺀다.
   */
  @Transactional(readOnly = true)
  public Map<String, Object> pendingDrafts(AuthenticatedPrincipal p, String baseUrl) {
    requireOnboardingOperator(p);
    var drafts = new ArrayList<Map<String, Object>>();
    for (CoordJob j : jobs.findTop20ByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtAsc(p.userId(),
        CoordJob.REVIEW_REQUIRED, LocalDateTime.now(clock))) {
      try {
        access.requireAllowedBusiness(p, j.getBusinessId());
        requireTutorJob(p, j);
      } catch (AccessDeniedException | IllegalArgumentException hidden) {
        continue;
      }
      drafts.add(view(j, baseUrl, false));
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("count", drafts.size());
    out.put("drafts", drafts);
    return out;
  }

  /** 승인 화면의 [승인]. planHash가 같고 대기 중일 때만 실행한다. 응답에는 실명이 들어간다(사람용). */
  @Transactional
  public Map<String, Object> approve(AuthenticatedPrincipal p, String jobId, String planHash, String baseUrl) {
    CoordJob j = own(p, jobId);
    execute(p, j, planHash, "USER", "승인", "AI 코디네이터 요청 · 승인 " + p.loginId());
    return view(j, baseUrl, true);
  }

  /**
   * 대화창 확인: 사용자가 대화에서 동의한 뒤 AI가 부른다. 승인 화면과 같은 검사(planHash·대기 중·30분·중복 재확인)를 거친다.
   * AI에게는 가린 이름만 돌려준다.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> confirmFromChat(AuthenticatedPrincipal p, String jobId, String planHash, String baseUrl) {
    requireOnboardingOperator(p);
    if ("ADMIN".equals(p.role())) jobs.lockDraftOwner(p.userId());
    CoordJob j = own(p, jobId);
    if ((CoordMonthlyBilling.isKind(j.getKind()) || CoordStudentImport.KIND.equals(j.getKind())) && CoordJob.COMPLETED.equals(j.getStatus())
        && j.getPlanHash().equals(planHash)) {
      var recorded = view(j, baseUrl, false);
      recorded.put("message", "이미 기록됐습니다.");
      return recorded;
    }
    if (ledgerChange(j.getKind()) && CoordJob.COMPLETED.equals(j.getStatus()) && j.getPlanHash().equals(planHash)) {
      return view(j, baseUrl, false);
    }
    boolean completedHitReport = KIND_HIT_REPORT.equals(j.getKind()) && CoordJob.COMPLETED.equals(j.getStatus())
        && MessageDigest.isEqual(j.getPlanHash().getBytes(StandardCharsets.UTF_8),
            (planHash == null ? "" : planHash).getBytes(StandardCharsets.UTF_8));
    if (!completedHitReport) execute(p, j, planHash, "CHAT", "대화창 확인", "AI 코디네이터 요청 · 대화 확인 " + p.loginId());
    Map<String, Object> out = view(j, baseUrl, false);
    if (KIND_HIT_REPORT.equals(j.getKind()) && CoordJob.COMPLETED.equals(j.getStatus())) {
      long reportId = JSON.readTree(j.getPlanJson()).path("reportId").asLong();
      var workspace = hitReports.get(p, reportId);
      if (workspace.sharePath() != null) out.put("shareUrl", baseUrl + workspace.sharePath());
      if (workspace.report().heading().status() == HitReports.Status.CONFIRMED) {
        out.put("pdfUrl", baseUrl + "/api/dashboard/hit-reports/" + reportId + "/pdf");
      }
    }
    if (CoordJob.COMPLETED.equals(j.getStatus())) {
      if (CoordRecordActions.GRADING_RECORD.equals(j.getKind()) && j.getResultJson() != null
          && JSON.readTree(j.getResultJson()).path("reused").asBoolean(false)) {
        out.put("message", "이미 저장된 채점 기록입니다.");
      } else if (CoordGradingResultActions.KIND.equals(j.getKind())) {
        out.put("message", "채점 결과를 확인했습니다. 학생부 화면에서 결과를 정정할 수 있습니다.");
      } else if (CoordGradingCleanup.KIND.equals(j.getKind())) {
        int n = JSON.readTree(j.getResultJson()).path("weaknessStudentIds").size();
        out.put("message", "채점 기록을 정리했습니다. 바꾸기 전 값은 백업해 두었습니다."
            + (n == 0 ? "" : " 약점 정리를 다시 할 학생 " + n + "명: 학생마다 f2r_student_book을 보고 f2r_weakness_save로 새로 정리하세요."));
      } else if (KIND_EXAM_ASSIGNMENT.equals(j.getKind()) && JSON.readTree(j.getResultJson()).hasNonNull("assigned")) {
        out.put("message", "재원생 앱에 시험을 배정했습니다. 학생은 앱 첫 화면에서 바로 풀 수 있고, 응시 기록은 재원생 앱 관리 화면에서 확인합니다."
            + (JSON.readTree(j.getResultJson()).hasNonNull("inviteCardPath") ? " 학생 안내 카드를 열어 카톡으로 공유하세요." : ""));
      } else if (KIND_EXAM_ASSIGNMENT.equals(j.getKind())) {
        out.put("message", (JSON.readTree(j.getResultJson()).hasNonNull("examCode")
            ? "세트를 배정했습니다. 학생 앱·학생 코디의 배정 목록에 바로 보이고, 제출하면 응시 기록에 들어옵니다."
            : "시험을 배정했습니다. 배정 화면에서 응시 현황과 PDF를 확인할 수 있습니다.")
            + (JSON.readTree(j.getResultJson()).hasNonNull("inviteCardPath") ? " 학생 안내 카드를 열어 카톡으로 공유하세요." : ""));
      } else if (KIND_STUDENT_INVITE.equals(j.getKind())) {
        out.put("message", "학생 안내 카드를 만들었습니다. 카드에서 학생별로 개인 카톡으로 공유하세요.");
      } else if (CoordNewStartAnswer.KIND.equals(j.getKind())) {
        var r = JSON.readTree(j.getResultJson());
        out.put("message", "상담 " + r.path("consultationId").asLong() + "번에 운영자 답변을 등록했습니다. 지금 상태: "
            + r.path("statusLabel").asString("") + ".");
      } else if (CoordMemberTempPassword.KIND.equals(j.getKind())) {
        out.put("message", "임시 비밀번호를 " + JSON.readTree(j.getResultJson()).path("sentTo").asString("")
            + "로 보냈습니다. 회원에게 메일함(스팸함 포함)을 확인하라고만 알려 주세요. 비밀번호는 전달하지 않습니다.");
      } else if (CoordPointCharge.KIND.equals(j.getKind()) || ledgerChange(j.getKind()) || CoordMonthlyBilling.isKind(j.getKind()) || CoordStudentActions.STUDENT_FEE.equals(j.getKind())) {
        out.put("message", JSON.readTree(j.getResultJson()).path("label").asText());
      } else {
        out.put("message", CoordStudentActions.STUDENT_CREATE.equals(j.getKind()) && "TUTOR".equals(p.role())
            ? "학원에 학생을 등록했습니다."
            : (KIND_ATTENDANCE.equals(j.getKind()) ? "기록했습니다. " : "처리했습니다. ") + UNDO_MINUTES + "분 안에는 f2r_undo로 취소할 수 있습니다.");
        if (out.containsKey("sendPageUrl") && KIND_ATTENDANCE.equals(j.getKind())) {
          out.put("message", out.get("message") + " 학부모 등·하원 알림은 sendPageUrl을 원장에게 링크로 주세요."
              + " 원장이 열어 카톡에서 학부모를 고르고 직접 전송합니다(코디는 보내지 않음).");
        }
      }
    }
    return out;
  }

  /**
   * 대화창 취소: 이 작업으로 기록한 출결을 기록 뒤 {@value #UNDO_MINUTES}분 안에만 취소한다. 출결 행은 지우지 않고
   * superseded로 남기며, 작업 기록에는 취소 대상과 사유 입력 여부를 남긴다.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> undoFromChat(AuthenticatedPrincipal p, String jobId, String reason, String baseUrl) {
    requireOnboardingOperator(p);
    if ("ADMIN".equals(p.role())) jobs.lockDraftOwner(p.userId());
    return undo(p, own(p, jobId), reason, baseUrl, "CHAT");
  }

  Map<String, Object> undo(AuthenticatedPrincipal p, CoordJob j, String reason, String baseUrl, String actor) {
    LocalDateTime now = LocalDateTime.now(clock);
    if (CodiBatchAttendance.KIND.equals(j.getKind())) throw new IllegalStateException("코디 묶음 출결 카드에서 확인해 주세요.");
    if (KIND_HIT_REPORT.equals(j.getKind())) {
      throw new IllegalStateException("적중 리포트 화면에서 공유 링크를 회수하거나 판정을 정정해 주세요.");
    }
    if (CoordMemberTempPassword.KIND.equals(j.getKind()))
      throw new IllegalStateException("보낸 임시 비밀번호는 되돌릴 수 없습니다. 필요하면 새로 발급해 주세요.");
    if (CoordPointCharge.KIND.equals(j.getKind()))
      throw new IllegalStateException("충전한 포인트는 여기서 되돌릴 수 없습니다. 포인트 관리 화면에서 회원 포인트를 고쳐 주세요.");
    if (CoordNewStartAnswer.KIND.equals(j.getKind()))
      throw new IllegalStateException("회원에게 전달한 답변은 되돌릴 수 없습니다. 필요하면 상담에 정정 답변을 남겨 주세요.");
    if (CoordMonthlyBilling.isKind(j.getKind())) throw new IllegalStateException("청구·입금 기록 정정은 수납 화면에서 확인해 주세요.");
    if (CoordLedgerFileImport.KIND.equals(j.getKind()))
      throw new IllegalStateException("장부에 저장한 거래는 원본과 함께 보존합니다. 장부 화면에서 정정해 주세요.");
    if ("TUTOR".equals(p.role()) && !TUTOR_UNDO_KINDS.contains(j.getKind()))
      throw new AccessDeniedException("수납·학생부 기록 정정은 해당 화면에서 확인해 주세요.");
    if (!CoordJob.COMPLETED.equals(j.getStatus())) throw new IllegalStateException("기록이 끝난 요청만 취소할 수 있습니다.");
    if ("DASHBOARD".equals(j.getSource()) && CoordTuitionActions.KINDS.contains(j.getKind())) {
      throw new IllegalStateException("코디 앱 수강료 기록은 수납 화면에서 확인해 주세요.");
    }
    if (KIND_EXAM_ASSIGNMENT.equals(j.getKind())) throw new IllegalStateException("확정한 시험 배정은 보존합니다.");
    if (KIND_STUDENT_INVITE.equals(j.getKind())) throw new IllegalStateException("이전 링크를 복구할 수 없습니다. 새 링크를 만들어 주세요.");
    if ("WEAKNESS_SAVE".equals(j.getKind())) throw new IllegalStateException("약점 정리는 학생부 화면에서 수정해 주세요.");
    if (now.isAfter(j.getUpdatedAt().plusMinutes(UNDO_MINUTES))) {
      throw new IllegalStateException("기록한 지 " + UNDO_MINUTES + "분이 지나 대화창에서 취소할 수 없습니다. 출결부에서 정정해 주세요.");
    }
    JsonNode result = JSON.readTree(j.getResultJson());
    String what;
    Map<String, Integer> cleanupCounts = null;
    if (KIND_ATTENDANCE.equals(j.getKind())) {
      long eventId = result.get("eventId").asLong();
      attendance.cancel(j.getBusinessId(), eventId);
      what = "출결 #" + eventId;
    } else if (CoordGradingCleanup.KIND.equals(j.getKind())) {
      cleanupCounts = ((CoordGradingCleanup) forKind(j.getKind())).undoCounted(JSON.readTree(j.getPlanJson()), result);
      what = j.getKind() + " " + cleanupCounts;
    } else {
      forKind(j.getKind()).undo(j.getKind(), JSON.readTree(j.getPlanJson()), result);
      what = j.getKind();
    }
    String why = reason == null || reason.isBlank() ? "사용자 요청" : "사용자 사유 입력";
    j.moveTo(CoordJob.CANCELLED, now);
    log(j, actor, p.loginId(), CoordJob.COMPLETED, CoordJob.CANCELLED,
        ("CHAT".equals(actor) ? "대화창 취소 " : "앱 출결 취소 ") + what + " · " + why);
    Map<String, Object> out = view(j, baseUrl, false);
    if (cleanupCounts != null) {
      out.put("undoCounts", cleanupCounts);
      out.put("message", gradingCleanupUndoMessage(cleanupCounts));
    } else {
      out.put("message", KIND_ATTENDANCE.equals(j.getKind()) ? "출결 기록을 취소했습니다." : "되돌렸습니다.");
    }
    return out;
  }

  /** 채점 기록 정리 되돌리기 결과 문구: 돌린 수와, 선생님이 고쳐서·예전 백업이라 건너뛴 수. */
  static String gradingCleanupUndoMessage(Map<String, Integer> c) {
    int changed = c.getOrDefault("skippedChanged", 0);
    int old = c.getOrDefault("skippedOldBackup", 0);
    return "채점 기록 " + c.getOrDefault("restored", 0) + "건을 정리 전 값으로 되돌렸습니다."
        + (changed == 0 ? "" : " 정리 뒤 선생님이 고친 기록 " + changed + "건은 덮어쓰지 않고 그대로 두었습니다.")
        + (old == 0 ? "" : " 고친 뒤 값이 남지 않은 예전 백업 " + old + "건은 안전한지 확인할 수 없어 되돌리지 않았습니다.");
  }

  void confirmDashboardAttendance(AuthenticatedPrincipal p, CoordJob job, String hash) {
    execute(p, job, hash, "DASHBOARD", "앱 출결 승인", "코디 앱 출결 승인");
  }

  void confirmDashboardGrading(AuthenticatedPrincipal p, CoordJob job, String hash) {
    execute(p, job, hash, "DASHBOARD", "앱 채점 승인", "코디 앱 채점 승인");
  }

  void confirmDashboardTuition(AuthenticatedPrincipal p, CoordJob job, String hash) {
    execute(p, job, hash, "DASHBOARD", "앱 수강료 승인", "코디 앱 수강료 승인");
  }

  /**
   * 원장 본인의 확인인가: 대화에서 동의한 뒤 AI가 부른 f2r_confirm(CHAT), 또는 원장이 로그인한 승인 화면(/admin/coord/approvals)에서
   * 직접 누른 [승인하고 기록](USER). 승인 화면 버튼은 own()이 본인 초안·허용 사업체를 확인하고, 아래 execute가 planHash·30분·대기 중을
   * 확인하므로 「원장이 카드에서 직접 누름」과 같은 승인이다.
   */
  static boolean ownerDecision(String actor) {
    return "CHAT".equals(actor) || "USER".equals(actor);
  }

  /** 승인 공통: planHash가 같고 대기 중일 때만. 실행 직전에 중복을 다시 확인하고, 기록 뒤 다시 읽어 확인한다. */
  private void execute(AuthenticatedPrincipal p, CoordJob j, String planHash, String actor, String label, String note) {
    LocalDateTime now = LocalDateTime.now(clock);
    if (CodiBatchAttendance.KIND.equals(j.getKind())) throw new IllegalStateException("코디 묶음 출결 카드에서 확인해 주세요.");
    if (expireIfNeeded(j, now)) throw new IllegalStateException("승인 시간(30분)이 지났습니다. 다시 요청해 주세요.");
    if (!CoordJob.REVIEW_REQUIRED.equals(j.getStatus())) throw new IllegalStateException("이미 처리된 요청입니다.");
    if (planHash == null || !MessageDigest.isEqual(planHash.getBytes(StandardCharsets.UTF_8),
        j.getPlanHash().getBytes(StandardCharsets.UTF_8))) {
      throw new IllegalStateException("화면의 내용이 최신이 아닙니다. 새로고침 후 다시 확인해 주세요.");
    }
    // 시험 배정·학생 초대·청구·장부 변경은 원장 본인의 확인(대화 동의 CHAT 또는 승인 화면 버튼 USER)으로만 확정한다.
    // 코디 앱 대시보드 빠른 승인(DASHBOARD) 같은 다른 길은 막는다.
    if (KIND_EXAM_ASSIGNMENT.equals(j.getKind()) && !ownerDecision(actor)) {
      throw new IllegalStateException("시험 배정은 코디 대화에서 동의한 뒤 확정해 주세요.");
    }
    if (KIND_STUDENT_INVITE.equals(j.getKind()) && !ownerDecision(actor)) {
      throw new IllegalStateException("학생 초대는 코디 대화에서 동의한 뒤 확정해 주세요.");
    }
    if (CoordMonthlyBilling.isKind(j.getKind()) && !ownerDecision(actor))
      throw new IllegalStateException("코디 대화에서 청구·입금 초안을 확인해 주세요.");
    if (ledgerChange(j.getKind()) && !ownerDecision(actor)) {
      throw new IllegalStateException("장부 변경은 코디 대화에서 동의한 뒤 확정해 주세요.");
    }
    if (CoordMemberTempPassword.KIND.equals(j.getKind()) && (!ownerDecision(actor) || !"ADMIN".equals(p.role()))) {
      throw new IllegalStateException("임시 비밀번호 발송은 관리자가 코디 대화에서 동의한 뒤 확정해 주세요.");
    }
    if (CoordPointCharge.KIND.equals(j.getKind()) && (!ownerDecision(actor) || !"ADMIN".equals(p.role()))) {
      throw new IllegalStateException("포인트 충전은 관리자가 코디 대화에서 동의한 뒤 확정해 주세요.");
    }
    if (CoordNewStartAnswer.KIND.equals(j.getKind()) && (!ownerDecision(actor) || !"ADMIN".equals(p.role()))) {
      throw new IllegalStateException("상담 답변은 관리자가 코디 대화에서 동의한 뒤 확정해 주세요.");
    }
    j.moveTo(CoordJob.APPROVED, now);
    log(j, actor, p.loginId(), CoordJob.REVIEW_REQUIRED, CoordJob.APPROVED, label);
    JsonNode plan = JSON.readTree(j.getPlanJson());
    if (CoordPointCharge.KIND.equals(j.getKind())) {
      j.complete(JSON.writeValueAsString(pointCharges.execute(p, plan)), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, "포인트 충전");
      return;
    }
    if (CoordNewStartAnswer.KIND.equals(j.getKind())) {
      var result = newStartAnswers.execute(p, plan);
      j.complete(JSON.writeValueAsString(result), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, "NewStart 상담 운영자 답변");
      return;
    }
    if (CoordMemberTempPassword.KIND.equals(j.getKind())) {
      // 메일 접수 실패면 예외로 되돌린다(서비스가 비밀번호·발급 기록을 바꾸지 않음).
      var result = memberTempPasswords.execute(p, plan);
      j.complete(JSON.writeValueAsString(result), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, "임시 비밀번호 메일 발송");
      return;
    }
    if (KIND_HIT_REPORT.equals(j.getKind())) {
      long reportId = plan.path("reportId").asLong();
      hitReports.confirm(p, reportId, plan.path("revision").asLong());
      Map<String, Object> result = new LinkedHashMap<>();
      result.put("label", "적중 리포트 확정");
      result.put("linkPath", "/dashboard/hit-reports/" + reportId);
      j.complete(JSON.writeValueAsString(result), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, "적중 리포트 확정");
      return;
    }
    if (KIND_EXAM_ASSIGNMENT.equals(j.getKind()) && plan.hasNonNull("appAssignmentDraft")) {
      var result = confirmAppExamAssignment(p, j.getBusinessId(), plan);
      j.complete(JSON.writeValueAsString(result), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, "재원생 앱 시험 배정 완료");
      return;
    }
    if (KIND_EXAM_ASSIGNMENT.equals(j.getKind())
        && JSON.convertValue(plan.get("assignmentDraft"), ExamAssignments.Draft.class).testPrepSet()) {
      var draft = JSON.convertValue(plan.get("assignmentDraft"), ExamAssignments.Draft.class);
      var set = examAssignments.confirmSet(p, draft);
      Map<String, Object> result = new LinkedHashMap<>(Map.of("label", "TestPrep 세트 배정 완료", "kind", set.kind(),
          "examCode", set.examCode(), "targets", set.targets(), "added", set.added(),
          "linkPath", "/dashboard/exam-results?businessId=" + j.getBusinessId()));
      if (plan.hasNonNull("inviteCounts")) {
        addInviteReceipt(result, studentInvites.forStudents(p, j.getBusinessId(), set.studentIds(), set.examTitle()));
      }
      j.complete(JSON.writeValueAsString(result), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, "TestPrep 세트 배정 완료");
      return;
    }
    if (KIND_EXAM_ASSIGNMENT.equals(j.getKind())) {
      var draft = JSON.convertValue(plan.get("assignmentDraft"), ExamAssignments.Draft.class);
      var assignment = examAssignments.confirm(p, draft);
      Map<String, Object> result = new LinkedHashMap<>(Map.of("label", "시험 배정 완료", "assignmentId", assignment.assignmentId(),
          "versionHash", assignment.versionHash(), "linkPath",
          "/dashboard/exam-assignments?businessId=" + j.getBusinessId() + "&assignmentId=" + assignment.assignmentId()));
      if (plan.hasNonNull("inviteCounts")) {
        addInviteReceipt(result, studentInvites.forAssignment(p, j.getBusinessId(), assignment));
      }
      j.complete(JSON.writeValueAsString(result), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, "시험 배정 완료");
      return;
    }
    if (KIND_STUDENT_INVITE.equals(j.getKind())) {
      var draft = JSON.convertValue(plan.get("studentInviteDraft"), StudentInvites.Draft.class);
      Map<String, Object> result = new LinkedHashMap<>();
      result.put("label", "학생 안내 카드 완료");
      addInviteReceipt(result, studentInvites.confirm(p, draft));
      j.complete(JSON.writeValueAsString(result), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, "학생 안내 카드 완료");
      return;
    }
    if ("TUTOR".equals(p.role()) && "MCP".equals(j.getSource()) && studentBound(j.getKind()))
      identities.requireCurrentSelection(j.getBusinessId(), plan.path("studentId").asLong(),
          plan.path("mcpStudentRef").asString(null), true);
    // 초안 뒤에 학생이 다른 학원에도 기록되었으면 원부를 바꾸지 않는다(학원 간 분리, 2026-12-14).
    if ("TUTOR".equals(p.role()) && sharedStudentWrite(j.getKind()))
      requireOwnedStudent(p, plan.path("studentId").asLong());
    if (CoordMonthlyBilling.BILL.equals(j.getKind()) || CoordMonthlyBilling.DECIDE.equals(j.getKind())) {
      var result = CoordMonthlyBilling.BILL.equals(j.getKind()) ? billing.bill(j.getBusinessId(),j.getJobId(),plan)
          : billing.decide(j.getBusinessId(),plan);
      j.complete(JSON.writeValueAsString(result),now);
      log(j,"SERVER",null,CoordJob.APPROVED,CoordJob.COMPLETED,result.get("label").toString());
      return;
    }
    if (CoordStudentActions.STUDENT_FEE.equals(j.getKind())) {
      billing.requireEnabled();
      identities.requireLinkedStudent(j.getBusinessId(),plan.path("studentId").longValue());
    }
    if (CoordLedgerFileImport.KIND.equals(j.getKind())) {
      // 저장 검증(건수·합계·기간·계좌 이름)에 걸리면 예외를 올려 아무것도 저장하지 않는다.
      var result = ledgerFiles.execute(p, j.getBusinessId(), plan);
      j.complete(JSON.writeValueAsString(result), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, result.get("label").toString());
      return;
    }
    // 실패하면 예외를 그대로 올려 트랜잭션 전체를 되돌린다(일부만 기록되지 않게).
    if (ledgerChange(j.getKind()) || CoordStudentActions.STUDENT_FEE.equals(j.getKind()) || CoordStudentImport.KIND.equals(j.getKind())
        || CoordGradingCleanup.KIND.equals(j.getKind())) {
      var result = forKind(j.getKind()).execute(j.getKind(), plan);
      j.complete(JSON.writeValueAsString(result), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, result.get("label").toString());
      return;
    }
    if (!KIND_ATTENDANCE.equals(j.getKind())) {
      try {
        Map<String, Object> result = forKind(j.getKind()).execute(j.getKind(), plan);
        j.complete(JSON.writeValueAsString(result), now);
        log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, result.get("label") + " 완료");
      } catch (RuntimeException e) {
        j.fail(e.getMessage(), now);
        log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.FAILED, "실행 실패");
      }
      return;
    }
    Long studentId = plan.get("studentId").asLong();
    String type = plan.get("eventType").asText();
    String occurredAt = plan.get("occurredAt").asText();
    Long classId = plan.hasNonNull("classId") ? plan.get("classId").asLong() : null;
    try {
      if (attendance.alreadyRecordedForApproval(j.getBusinessId(), studentId, type, LocalDateTime.parse(occurredAt).toLocalDate())) {
        j.fail(ATTENDANCE_DUPLICATE, now);
        log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.FAILED, j.getError());
        return;
      }
      EventView saved = attendance.record(j.getBusinessId(), new EasyAttendanceService.RecordForm(classId, studentId, type,
          occurredAt, note));
      boolean verified = attendance.studentHistory(j.getBusinessId(), studentId).stream()
          .anyMatch(e -> e.eventId().equals(saved.eventId()));
      if (!verified) throw new IllegalStateException("기록 후 확인에 실패했습니다.");
      Map<String, Object> result = new LinkedHashMap<>();
      result.put("eventId", saved.eventId());
      result.put("eventType", saved.eventType());
      result.put("label", saved.label());
      result.put("at", saved.occurredAt().format(MINUTE));
      j.complete(JSON.writeValueAsString(result), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.COMPLETED, "출결 기록 완료 #" + saved.eventId());
    } catch (RuntimeException e) {
      j.fail(e.getMessage(), now);
      log(j, "SERVER", null, CoordJob.APPROVED, CoordJob.FAILED, "실행 실패");
    }
  }

  @Transactional
  public Map<String, Object> reject(AuthenticatedPrincipal p, String jobId, String baseUrl) {
    CoordJob j = own(p, jobId);
    LocalDateTime now = LocalDateTime.now(clock);
    if (expireIfNeeded(j, now)) return view(j, baseUrl, true);
    if (!CoordJob.REVIEW_REQUIRED.equals(j.getStatus())) throw new IllegalStateException("이미 처리된 요청입니다.");
    j.moveTo(CoordJob.REJECTED, now);
    log(j, "USER", p.loginId(), CoordJob.REVIEW_REQUIRED, CoordJob.REJECTED, "거절");
    return view(j, baseUrl, true);
  }

  private static void addInviteReceipt(Map<String, Object> result, StudentInvites.Receipt receipt) {
    result.put("inviteCardPath", receipt.inviteCardPath());
    result.put("created", receipt.created());
    result.put("skippedActive", receipt.skippedActive());
    result.put("expiresAt", receipt.expiresAt());
  }

  /* ---------------- 내부 ---------------- */

  /** forHuman=false(AI 응답)면 실명·학교를 빼고 가린 이름만 넣는다. */
  Map<String, Object> view(CoordJob j, String baseUrl, boolean forHuman) {
    return view(j, baseUrl, forHuman, false);
  }

  private Map<String, Object> view(CoordJob j, String baseUrl, boolean forHuman, boolean ownerScreen) {
    JsonNode plan = JSON.readTree(j.getPlanJson());
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("jobId", j.getJobId());
    out.put("kind", j.getKind());
    out.put("status", j.getStatus());
    out.put("createdAt", j.getCreatedAt().format(MINUTE));
    out.put("expiresAt", j.getExpiresAt().format(MINUTE));
    out.put("approvalUrl", (baseUrl == null ? "" : baseUrl) + "/admin/coord/approvals?id=" + j.getJobId());
    Map<String, Object> summary = new LinkedHashMap<>();
    JsonNode boundResult = j.getResultJson() == null ? null : JSON.readTree(j.getResultJson());
    summary.put("target", CoordBinding.target(j.getBusinessId(), j.getKind(), plan, boundResult));
    if (!KIND_ATTENDANCE.equals(j.getKind())) {
      boolean reusedGrading = CoordRecordActions.GRADING_RECORD.equals(j.getKind())
          && boundResult != null && boundResult.path("reused").asBoolean(false);
      summary.put("title", reusedGrading && boundResult.hasNonNull("identitySummary")
          ? boundResult.get("identitySummary").asText() : plan.path(forHuman ? "title" : "aiTitle").asText(""));
      if (forHuman) summary.put("businessName", plan.path("businessName").asText(""));
      if (KIND_EXAM_ASSIGNMENT.equals(j.getKind()) && plan.hasNonNull("appAssignmentDraft")) {
        var draft = plan.path("appAssignmentDraft");
        summary.put("maskedStudents", JSON.convertValue(draft.path("maskedNames"), List.class));
        summary.put("examCode", draft.path("examCode").asText(""));
        summary.put("delivery", "재원생 앱(기간 없음)");
        if (draft.hasNonNull("pack")) {
          var pack = draft.path("pack");
          summary.put("subject", pack.path("subject").asText(""));
          summary.put("questionCount", pack.path("questionCount").asInt());
          summary.put("timeLimitMinutes", pack.path("minutes").asInt());
          summary.put("paperOnly", JSON.convertValue(pack.path("paperOnly"), List.class));
          summary.put("scoring", pack.path("onePointEach").asBoolean(false) ? "한 문항 1점(소수 배점은 앱에서 쓰지 않음)" : "문제지 배점 그대로");
        }
      } else if (KIND_EXAM_ASSIGNMENT.equals(j.getKind())) {
        var draft = plan.path("assignmentDraft");
        summary.put("maskedStudents", JSON.convertValue(draft.path("maskedNames"), List.class));
        summary.put("versionHash", draft.path("versionHash").asText(""));
      }
      if (KIND_HIT_REPORT.equals(j.getKind())) {
        out.put("screenUrl", (baseUrl == null ? "" : baseUrl) + "/dashboard/hit-reports/" + plan.path("reportId").asLong());
      }
      if (CoordMonthlyBilling.CHECK.equals(j.getKind())) out.put("depositSummary",plan.get("depositSummary"));
      if (CoordMonthlyBilling.BILL.equals(j.getKind())) {
        out.put("needsBankAccount",false);
        if (CoordJob.COMPLETED.equals(j.getStatus())
            && !CoordMonthlyBilling.TALKPAY.equals(plan.path("delivery").asString("")))
          out.put("sendPageUrl",(baseUrl == null ? "" : baseUrl) + CoordMonthlyBilling.SEND_PATH + j.getJobId());
      }
      if (CoordMonthlyBilling.BILL.equals(j.getKind()) || CoordStudentImport.KIND.equals(j.getKind())) {
        summary.put("rows", plan.get("preview"));
        summary.put("counts", plan.get("counts"));
      }
      if (CoordGradingCleanup.KIND.equals(j.getKind())) summary.put("counts", plan.get("counts"));
      if (plan.hasNonNull("inviteCounts")) summary.put("invite", plan.get("inviteCounts"));
      if (CoordLedgerActions.ANSWER.equals(j.getKind())) summary.put("choices", plan.get("choices"));
      if (CoordLedgerFileImport.KIND.equals(j.getKind())) {
        for (String key : List.of("businessName", "origin", "institution", "accountRef", "from", "to", "count", "depositTotal", "withdrawTotal",
            "ignoredColumns"))
          summary.put(key, JSON.convertValue(plan.get(key), Object.class));
      }
      out.put("summary", summary);
      if (forHuman || CoordJob.REVIEW_REQUIRED.equals(j.getStatus())) out.put("planHash", j.getPlanHash());
      if (forHuman) { out.put("source", j.getSource()); out.put("clientName", j.getClientName()); }
      if (j.getResultJson() != null && !forHuman) {
        JsonNode r = JSON.readTree(j.getResultJson());
        Map<String, Object> brief = new LinkedHashMap<>();
        brief.put("label", r.path("label").asText(""));
        // 실행 뒤 사람이 이어서 할 일(답지 사진 올리기 등)이 있는 화면 링크.
        if (r.hasNonNull("linkPath")) brief.put("linkUrl", (baseUrl == null ? "" : baseUrl) + r.get("linkPath").asText());
        if (CoordMonthlyBilling.TALKPAY.equals(r.path("delivery").asString(""))) {
          brief.put("talkPayLabel", r.path("label").asText(""));
          // 시연 학원만: 학부모가 받는 카톡 청구 모습(원장 전용 시험 화면).
          if (r.hasNonNull("talkPayDemoPath"))
            brief.put("talkPayDemoUrl", (baseUrl == null ? "" : baseUrl) + r.get("talkPayDemoPath").asText());
        }
        if (CoordRecordActions.GRADING_RECORD.equals(j.getKind()) && r.hasNonNull("gradingId")) {
          brief.put("gradingId", r.get("gradingId").asLong());
          brief.put("reused", r.path("reused").asBoolean(false));
        }
        if (CoordGradingCleanup.KIND.equals(j.getKind())) {
          brief.put("counts", r.get("counts"));
          brief.put("weaknessStudentIds", r.get("weaknessStudentIds"));
        }
        if (KIND_EXAM_ASSIGNMENT.equals(j.getKind()) && r.hasNonNull("assigned")) {
          brief.put("examCode", r.path("examCode").asText());
          brief.put("assigned", r.path("assigned").asInt());
        } else if (KIND_EXAM_ASSIGNMENT.equals(j.getKind()) && r.hasNonNull("assignmentId")) {
          brief.put("assignmentId", r.path("assignmentId").asLong());
          brief.put("versionHash", r.path("versionHash").asText());
        }
        if (KIND_EXAM_ASSIGNMENT.equals(j.getKind()) && r.hasNonNull("added")) {
          brief.put("examCode", r.path("examCode").asText());
          brief.put("added", r.path("added").asInt());
        }
        if (r.hasNonNull("inviteCardPath")) {
          brief.put("inviteCardUrl", (baseUrl == null ? "" : baseUrl) + r.path("inviteCardPath").asText());
          brief.put("created", r.path("created").asInt());
          brief.put("skippedActive", r.path("skippedActive").asInt());
          brief.put("expiresAt", r.path("expiresAt").asText());
        }
        if (CoordGradingResultActions.KIND.equals(j.getKind())) {
          for (String key : List.of("saved", "unchanged", "gradingId", "status", "score", "wrongCount")) {
            brief.put(key, JSON.convertValue(r.get(key), Object.class));
          }
          brief.put("bookUrl", (baseUrl == null ? "" : baseUrl) + r.path("bookPath").asText());
        }
        out.put("result", brief);
      }
      if (j.getResultJson() != null && forHuman) out.put("result", JSON.readTree(j.getResultJson()));
      if (j.getError() != null) out.put("error", j.getError());
      if (!forHuman && CoordJob.REVIEW_REQUIRED.equals(j.getStatus())) {
        if (CoordMonthlyBilling.isKind(j.getKind())) {
          out.put("message","원장에게 초안 요약과 금액을 보여 주세요. 동의하면 f2r_confirm(jobId, planHash)을 호출하세요.");
        } else if (CoordStudentImport.KIND.equals(j.getKind())) {
          out.put("message", "아직 등록하지 않았습니다. 행별 상태와 합계를 보여 주고 동의한 뒤 f2r_confirm을 호출하세요.");
        } else if (CoordLedgerFileImport.KIND.equals(j.getKind())) {
          out.put("message", "아직 장부에 넣지 않았습니다. 사업체·출처·기관·기간·건수·입금 합계·출금 합계를 그대로 보여 주고 '장부에 넣을까요?'라고"
              + " 물으세요. 사용자가 분명히 동의하면 f2r_confirm(jobId, planHash)을 부르세요.");
        } else out.put("message", "아직 바꾸지 않았습니다. 대화에서 사용자에게 summary.title을 보여 주고 '이대로 할까요?'라고 물으세요."
            + " 사용자가 분명히 동의하면 f2r_confirm(jobId, planHash)을 부르세요. 사용자 답 없이 부르지 마세요.");
      }
      return out;
    }
    String name = plan.path("studentName").asText("");
    summary.put("student", plan.hasNonNull("displayName") ? plan.get("displayName").asText() : (forHuman || ownerScreen) ? name : maskName(name));
    if (forHuman) summary.put("school", plan.path("school").asText(""));
    summary.put("grade", plan.hasNonNull("grade") ? plan.get("grade").asInt() : null);
    summary.put("classes", JSON.convertValue(plan.path("classes"), List.class));
    summary.put("eventType", plan.path("eventType").asText());
    summary.put("occurredAt", plan.path("occurredAt").asText());
    if (forHuman) summary.put("businessName", plan.path("businessName").asText(""));
    out.put("summary", summary);
    if (forHuman || CoordJob.REVIEW_REQUIRED.equals(j.getStatus())) out.put("planHash", j.getPlanHash());
    if (forHuman) {
      out.put("source", j.getSource());
      out.put("clientName", j.getClientName());
    }
    if (j.getResultJson() != null) {
      JsonNode result = JSON.readTree(j.getResultJson());
      out.put("result", result);
      // 등·하원은 학부모 알림(반자동) 화면 링크. 원장이 열어 카톡에서 학부모를 고르고 직접 전송한다.
      if (CoordJob.COMPLETED.equals(j.getStatus()) && result.hasNonNull("eventId")
          && AttendanceNotice.supports(result.path("eventType").asText(""))) {
        out.put("sendPageUrl", (baseUrl == null ? "" : baseUrl) + AttendanceNotice.PATH + result.get("eventId").asLong());
      }
    }
    if (j.getError() != null) out.put("error", j.getError());
    if (!forHuman && CoordJob.REVIEW_REQUIRED.equals(j.getStatus())) {
      out.put("message", "아직 기록하지 않았습니다. 대화에서 사용자에게 summary(가린 이름·학년·구분·시각)를 보여 주고"
          + " '기록할까요?'라고 물으세요. 사용자가 분명히 동의하면 f2r_confirm(jobId, planHash)을 부르세요."
          + " 사용자 답 없이 부르지 마세요. 승인 화면(approvalUrl)에서 승인해도 됩니다.");
    }
    return out;
  }

  private boolean expireIfNeeded(CoordJob j, LocalDateTime now) {
    if (!j.isExpired(now)) return false;
    j.moveTo(CoordJob.EXPIRED, now);
    log(j, "SERVER", null, CoordJob.REVIEW_REQUIRED, CoordJob.EXPIRED, "승인 시간 초과");
    return true;
  }

  private CoordJob own(AuthenticatedPrincipal p, String jobId) {
    requireOnboardingOperator(p);
    if ("TUTOR".equals(p.role())) jobs.lockDraftOwner(p.userId());
    CoordJob j = jobs.findById(jobId == null ? "" : jobId).orElseThrow(() -> new IllegalArgumentException("요청을 찾을 수 없습니다."));
    if (!j.getUserId().equals(p.userId())) throw new AccessDeniedException("본인 요청만 볼 수 있습니다.");
    access.requireAllowedBusiness(p, j.getBusinessId());
    requireTutorJob(p, j);
    return j;
  }

  private Long business(AuthenticatedPrincipal p, Long businessId) {
    requireOperator(p);
    return allowedBusiness(p, businessId);
  }

  private Long allowedBusiness(AuthenticatedPrincipal p, Long businessId) {
    if (businessId != null) {
      access.requireAllowedBusiness(p, businessId);
      return businessId;
    }
    List<EasyBusinessResponse> list = access.allowedBusinesses(p);
    if (list.isEmpty()) throw new IllegalArgumentException("사업체가 없습니다.");
    if ("TUTOR".equals(p.role()) && list.size() != 1)
      throw new IllegalArgumentException("businessId로 사업체를 선택해 주세요.");
    return list.get(0).businessId();
  }

  private String businessName(AuthenticatedPrincipal p, Long bid) {
    return access.allowedBusinesses(p).stream().filter(b -> b.businessId().equals(bid)).map(EasyBusinessResponse::name)
        .findFirst().orElse("");
  }

  private void log(CoordJob j, String actor, String loginId, String from, String to, String message) {
    JsonNode plan = JSON.readTree(j.getPlanJson());
    JsonNode result = j.getResultJson() == null ? null : JSON.readTree(j.getResultJson());
    var target = CoordBinding.target(j.getBusinessId(), j.getKind(), plan, result);
    // Drafts created before attribution snapshots existed can still be confirmed or undone.
    if (!target.containsKey("displayName") && target.get("studentId") instanceof Long studentId) {
      try {
        var student = identities.describe(j.getBusinessId(), studentId);
        target.put("displayName", student.displayName());
        if (student.grade() != null) target.put("grade", student.grade());
      } catch (IllegalArgumentException ignored) {
        // Deleted or no longer in this business. Keep its recorded ID without guessing an identity.
      }
    }
    String entry = CoordBinding.eventMessage(target, message);
    events.save(new CoordJobEvent(j.getJobId(), LocalDateTime.now(clock), actor, loginId, from, to, entry));
  }

  static void requireAdmin(AuthenticatedPrincipal p) {
    if (p == null || !"ADMIN".equals(p.role())) throw new AccessDeniedException("관리자만 쓸 수 있습니다.");
  }

  static String requireRequestId(String requestId) {
    String v = requestId == null ? "" : requestId.strip();
    if (!v.matches("[A-Za-z0-9-]{8,64}")) throw new IllegalArgumentException("requestId(8~64자 영문·숫자·-)가 필요합니다.");
    return v;
  }

  /** 김민수 → 김○수, 이수 → 이○, 남궁민수 → 남○○수. 한 글자는 ○. */
  public static String maskName(String name) {
    if (name == null || name.isBlank()) return "";
    String n = name.strip();
    int len = n.codePointCount(0, n.length());
    if (len == 1) return "○";
    if (len == 2) return n.substring(0, n.offsetByCodePoints(0, 1)) + "○";
    int firstEnd = n.offsetByCodePoints(0, 1);
    int lastStart = n.offsetByCodePoints(0, len - 1);
    return n.substring(0, firstEnd) + "○".repeat(len - 2) + n.substring(lastStart);
  }

  static String sha256(String s) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String clip(String s, int max) {
    return s.length() > max ? s.substring(0, max) : s;
  }

  /** 음성 입력은 이름을 띄어 쓰기 쉽다(「시험 학생」·「정 승원」) — 학생 찾기는 공백을 무시하고 비교한다. */
  /** 받아쓰기 오류로 볼 만큼 비슷한가: 글자 수가 같고(공백 무시) 한글 자모 차이가 글자당 1개, 합쳐 2개 이하. 성(첫 글자)은 같아야 한다. */
  static boolean soundsAlike(String name, String heard) {
    String a = compact(name);
    String b = compact(heard);
    if (a.isEmpty() || a.length() != b.length() || a.length() < 2 || a.charAt(0) != b.charAt(0)) return false;
    int total = 0;
    for (int i = 0; i < a.length(); i++) {
      int d = jamoDistance(String.valueOf(a.charAt(i)), String.valueOf(b.charAt(i)));
      if (d > 1) return false;
      total += d;
    }
    return total >= 1 && total <= 2;
  }

  /** 한글 음절을 초성·중성·종성으로 나눠 위치별로 다른 개수. 한글이 아닌 글자는 같으면 0, 다르면 3. */
  static int jamoDistance(String a, String b) {
    if (a.length() != b.length()) return Integer.MAX_VALUE / 2;
    int d = 0;
    for (int i = 0; i < a.length(); i++) {
      char x = a.charAt(i);
      char y = b.charAt(i);
      if (x == y) continue;
      if (x < 0xAC00 || x > 0xD7A3 || y < 0xAC00 || y > 0xD7A3) { d += 3; continue; }
      int ox = x - 0xAC00, oy = y - 0xAC00;
      if (ox / 588 != oy / 588) d++;
      if (ox % 588 / 28 != oy % 588 / 28) d++;
      if (ox % 28 != oy % 28) d++;
    }
    return d;
  }

  static String compact(String text) {
    return text == null ? "" : text.replaceAll("\\s+", "");
  }
}
