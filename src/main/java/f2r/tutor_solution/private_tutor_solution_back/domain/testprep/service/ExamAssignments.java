package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyClassMemberRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyClassRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExamAssignment;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamAssignmentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExamAssignments {
  private static final int MAX_GROUP_SIZE = 500;
  private final EasyTutorAccessService access;
  private final EasyClassRepository classes;
  private final EasyClassMemberRepository members;
  private final EasyStudentRepository students;
  private final CoordIdentityRepository identity;
  private final ExamVersions versions;
  private final TpExamAssignmentRepository assignments;
  private final TpAttemptRepository attempts;
  private final TestPrepService testPrep;
  private final JdbcTemplate jdbc;
  private final StudentAppCodeService appCodes;
  private final ObjectMapper json;
  private final StudentExamAdminService studentSets;

  public record Request(Long businessId, String examCode, Long classId, String groupName,
      List<Long> studentIds, LocalDateTime opensAt, LocalDateTime closesAt) {}

  /**
   * kind: 시험 종류. NAESIN(디지털 모의고사)은 버전을 고정한 배정(tp_exam_assignments)이고, TestPrep 세트(TOEIC·iBT·어휘·SAT)는
   * 학생 앱 회차 배정(V1126 student_exam_assignments)으로 학생마다 들어간다. 예전 초안(kind 없음)은 NAESIN이다.
   */
  public record Draft(Request request, Long versionId, int versionNo, String versionHash, String examTitle,
      String cohortName, List<Long> studentIds, List<String> maskedNames, String kind) {
    public Draft(Request request, Long versionId, int versionNo, String versionHash, String examTitle,
        String cohortName, List<Long> studentIds, List<String> maskedNames) {
      this(request, versionId, versionNo, versionHash, examTitle, cohortName, studentIds, maskedNames, TestPrepService.KIND_NAESIN);
    }

    /** TestPrep 세트 초안이면 true(버전 없음, 기간 없이 학생 앱 목록에 들어간다). */
    public boolean testPrepSet() {
      return kind != null && !TestPrepService.KIND_NAESIN.equals(kind);
    }
  }

  /** TestPrep 세트 배정 결과: 대상 수와 새로 들어간 수(이미 배정된 학생은 그대로). */
  public record SetResult(String examCode, String examTitle, String kind, String kindLabel, int targets, int added,
      List<Long> studentIds) {}

  public record Status(Long assignmentId, String examCode, String examTitle, int versionNo, String versionHash,
      Long classId, String cohortName, LocalDateTime opensAt, LocalDateTime closesAt, int targets, int notStarted,
      int inProgress, int submitted, int graded, BigDecimal accuracy, BigDecimal averageScore, int maxScore,
      List<StudentStatus> students) {}

  public record StudentStatus(Long studentId, String name, String maskedName, Long attemptId, String status,
      Integer score, boolean overridden, boolean hidden) {}

  public record AppAccess(String code, String appUrl) {}

  public record ScoreChange(int previousScore, int newScore, Long changedBy, LocalDateTime changedAt, String reason) {}

  public record StudentAssignment(Long assignmentId, String examCode, String title, int questionCount,
      Long attemptId, String status, boolean available, Integer score, Integer maxScore, LocalDateTime submittedAt,
      LocalDateTime closesAt, Integer answered, Integer nextNo) {}

  private record Cohort(String name, List<Long> ids) {}
  private record WebRequest(Request request, String versionHash) {}

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Draft prepare(AuthenticatedPrincipal principal, Request req) {
    access.requireAllowedBusiness(principal, req.businessId());
    String kind = publishedKind(req.examCode());
    if (isTestPrepKind(kind)) {
      Cohort target = cohort(req);
      return new Draft(req, null, 0, null, publishedTitle(req.examCode()), target.name(), target.ids(),
          students.findAllById(target.ids()).stream().map(s -> CoordinatorService.maskName(s.getName())).sorted().toList(),
          kind);
    }
    validateWindow(req);
    Cohort target = cohort(req);
    var version = versions.captureLatest(req.examCode());
    return new Draft(req, version.id(), version.number(), version.hash(), version.snapshot().title(),
        target.name(), target.ids(), students.findAllById(target.ids()).stream()
            .map(s -> CoordinatorService.maskName(s.getName())).sorted().toList());
  }

  /** 재원생 앱 배정(예비고1 등) 대상: 내신 배정과 같은 반·학생 묶음 확인을 쓰고, 시험 버전·시간은 묻지 않는다. */
  public record AppTarget(String cohortName, List<Long> studentIds, List<String> maskedNames) {}

  @Transactional(readOnly = true)
  public AppTarget appTarget(AuthenticatedPrincipal principal, Request req) {
    access.requireAllowedBusiness(principal, req.businessId());
    Cohort target = cohort(req);
    return new AppTarget(target.name(), target.ids(), students.findAllById(target.ids()).stream()
        .map(s -> CoordinatorService.maskName(s.getName())).sorted().toList());
  }

  @Transactional
  public Status confirm(AuthenticatedPrincipal principal, Draft draft) {
    if (draft.testPrepSet()) throw new IllegalArgumentException("TestPrep 세트는 confirmSet으로 확정합니다.");
    return confirm(principal, draft, null, null);
  }

  /** TestPrep 세트 초안 확정: 같은 대상에게 학생 앱 회차 배정을 넣는다(이미 있으면 그대로, 뺐던 배정은 다시 연다). */
  @Transactional
  public SetResult confirmSet(AuthenticatedPrincipal principal, Draft draft) {
    Request req = draft.request();
    access.requireAllowedBusiness(principal, req.businessId());
    if (!draft.testPrepSet() || !draft.kind().equals(publishedKind(req.examCode()))) {
      throw new IllegalArgumentException("배정 초안의 시험을 다시 확인해 주세요.");
    }
    Cohort target = cohort(req);
    if (!target.ids().equals(draft.studentIds()) || !target.name().equals(draft.cohortName())) {
      throw new IllegalArgumentException("배정 대상이 바뀌었습니다. 배정 초안을 다시 만들어 주세요.");
    }
    int added = studentSets.assignAll(req.businessId(), target.ids(), req.examCode(), principal.userId());
    return new SetResult(req.examCode(), draft.examTitle(), draft.kind(), StudentExamAdminService.KIND_LABELS.get(draft.kind()),
        target.ids().size(), added, target.ids());
  }

  /** 웹 화면의 TestPrep 세트 배정(초안을 만들고 바로 확정 — 같은 대상에 다시 보내도 결과는 같다). */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public SetResult assignSetFromWeb(AuthenticatedPrincipal principal, Request req) {
    var draft = prepare(principal, req);
    if (!draft.testPrepSet()) throw new IllegalArgumentException("내신 시험은 버전을 확인해 배정해 주세요.");
    return confirmSet(principal, draft);
  }

  /** 배정할 수 있는 게시 시험 전부(내신 → TOEIC → iBT → 어휘 → SAT). */
  public List<StudentExamAdminService.ExamOption> assignableExams() {
    return studentSets.exams();
  }

  static boolean isTestPrepKind(String kind) {
    return kind != null && !TestPrepService.KIND_NAESIN.equals(kind) && StudentExamAdminService.ASSIGNABLE_KINDS.contains(kind);
  }

  private String publishedKind(String examCode) {
    if (examCode == null || examCode.isBlank()) throw new IllegalArgumentException("시험 코드를 입력해 주세요.");
    var kinds = jdbc.queryForList("select kind from tp_exams where exam_code=? and status='PUBLISHED'", String.class, examCode);
    if (kinds.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "게시된 시험을 찾을 수 없습니다.");
    // 학원이 만든 예상문제는 그 학원인지 확인하는 길(CoordinatorService 재원생 앱 배정)로만 보낸다.
    if (TestPrepService.KIND_STUDYPACK.equals(kinds.getFirst())) {
      throw new IllegalArgumentException("학원에서 만든 예상문제는 examCode가 아니라 packId로 보내 주세요.");
    }
    return kinds.getFirst();
  }

  private String publishedTitle(String examCode) {
    return jdbc.queryForObject("select title from tp_exams where exam_code=? and status='PUBLISHED'", String.class, examCode);
  }

  private Status confirm(AuthenticatedPrincipal principal, Draft draft, String webRequestId, String webRequestHash) {
    Request req = draft.request();
    access.requireAllowedBusiness(principal, req.businessId());
    validateWindow(req);
    Cohort target = cohort(req);
    if (!target.ids().equals(draft.studentIds()) || !target.name().equals(draft.cohortName())) {
      throw new IllegalArgumentException("배정 대상이 바뀌었습니다. 배정 초안을 다시 만들어 주세요.");
    }
    var version = versions.get(draft.versionId());
    if (!version.hash().equals(draft.versionHash()) || !version.snapshot().examCode().equals(req.examCode())) {
      throw new IllegalArgumentException("배정 초안의 시험 버전을 확인해 주세요.");
    }
    var row = assignments.saveAndFlush(new TpExamAssignment(version.id(), req.businessId(), req.classId(), target.name(),
        req.opensAt(), req.closesAt(), principal.userId(), now(), webRequestId, webRequestHash));
    jdbc.batchUpdate("insert into tp_exam_assignment_students(assignment_id, student_id) values (?,?)",
        target.ids().stream().map(id -> new Object[]{row.getAssignmentId(), id}).toList());
    return status(row, version);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public List<Status> list(AuthenticatedPrincipal principal, Long businessId) {
    access.requireAllowedBusiness(principal, businessId);
    finalizeExpired(businessId, null, null, null);
    return assignments.findByBusinessIdOrderByAssignmentIdDesc(businessId).stream()
        .map(row -> status(row, versions.get(row.getVersionId()))).toList();
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Status status(AuthenticatedPrincipal principal, Long businessId, Long assignmentId) {
    var row = owned(principal, businessId, assignmentId);
    finalizeExpired(businessId, assignmentId, null, null);
    return status(row, versions.get(row.getVersionId()));
  }

  public byte[] pdf(AuthenticatedPrincipal principal, Long businessId, Long assignmentId, boolean answers) {
    var row = owned(principal, businessId, assignmentId);
    return VersionedExamPdf.render(versions.get(row.getVersionId()), answers);
  }

  @Transactional
  public AppAccess issueCode(AuthenticatedPrincipal principal, Long businessId, Long assignmentId, Long studentId) {
    owned(principal, businessId, assignmentId);
    var target = jdbc.queryForList("""
        select student_id from tp_exam_assignment_students where assignment_id=? and student_id=?
        and removed_at is null and hidden_at is null
        """, Long.class, assignmentId, studentId);
    if (target.isEmpty()) throw notFound();
    var issued = appCodes.issue(businessId, studentId, principal.userId());
    return new AppAccess(issued.display(), issued.appUrl());
  }

  @Transactional
  public ScoreChange overrideScore(AuthenticatedPrincipal principal, Long businessId, Long assignmentId, Long attemptId,
      int score, String reason) {
    var row = owned(principal, businessId, assignmentId);
    var attempt = attempts.findForUpdate(attemptId)
        .filter(a -> assignmentId.equals(a.getAssignmentId()) && row.getVersionId().equals(a.getExamVersionId()))
        .orElseThrow(ExamAssignments::notFound);
    int max = versions.get(row.getVersionId()).snapshot().maxScore();
    if (!"SUBMITTED".equals(attempt.getStatus()) || score < 0 || score > max
        || reason == null || reason.isBlank() || reason.strip().length() > 500) {
      throw new IllegalArgumentException("제출된 응시의 점수(0~" + max + ")와 변경 이유(500자 이내)가 필요합니다.");
    }
    Integer previous = testPrep.effectiveScore(attempt);
    if (previous == null) previous = 0;
    var change = new ScoreChange(previous, score, principal.userId(), now(), reason.strip());
    jdbc.update("""
        insert into tp_attempt_score_changes(attempt_id, previous_score, new_score, changed_by, changed_at, reason)
        values (?,?,?,?,?,?)
        """, attemptId, previous, score, change.changedBy(), change.changedAt(), change.reason());
    attempt.setTeacherScore(score);
    return change;
  }

  public List<ScoreChange> scoreChanges(AuthenticatedPrincipal principal, Long businessId, Long assignmentId, Long attemptId) {
    owned(principal, businessId, assignmentId);
    attempts.findById(attemptId).filter(a -> assignmentId.equals(a.getAssignmentId()))
        .orElseThrow(ExamAssignments::notFound);
    return jdbc.query("""
        select previous_score,new_score,changed_by,changed_at,reason from tp_attempt_score_changes
        where attempt_id=? order by change_id
        """, (rs, i) -> new ScoreChange(rs.getInt(1), rs.getInt(2), rs.getLong(3),
            rs.getObject(4, LocalDateTime.class), rs.getString(5)), attemptId);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public List<StudentAssignment> forStudent(Long businessId, Long studentId) {
    finalizeExpiredForStudent(businessId, studentId, null);
    var ids = jdbc.queryForList("""
        select a.assignment_id from tp_exam_assignments a
        join tp_exam_assignment_students r on r.assignment_id=a.assignment_id
        where a.business_id=? and r.student_id=? and r.removed_at is null and r.hidden_at is null
        order by a.assignment_id desc
        """, Long.class, businessId, studentId);
    var history = attempts.findByUserIdOrderByStartedAtDesc(-studentId);
    LocalDateTime now = now();
    return ids.stream().map(id -> {
      var a = assignments.findById(id).orElseThrow();
      var snapshot = versions.get(a.getVersionId()).snapshot();
      var attempt = history.stream().filter(t -> id.equals(t.getAssignmentId())).findFirst().orElse(null);
      // 풀던 시험이면 몇 문항을 풀었는지와 이어서 풀 첫 빈칸 번호.
      var solved = attempt != null && "IN_PROGRESS".equals(attempt.getStatus()) ? testPrep.answeredQuestions(attempt.getAttemptId()) : null;
      return new StudentAssignment(id, snapshot.examCode(), snapshot.title(), snapshot.questions().size(),
          attempt == null ? null : attempt.getAttemptId(), attempt == null ? null : attempt.getStatus(),
          isOpen(a, now),
          attempt == null ? null : testPrep.effectiveScore(attempt), snapshot.maxScore(),
          attempt == null ? null : attempt.getSubmittedAt(), a.getClosesAt(), solved == null ? null : solved.size(),
          solved == null ? null : snapshot.questions().stream().filter(q -> !solved.contains(q.id())).findFirst().map(q -> q.order()).orElse(null));
    }).toList();
  }

  @Transactional
  public Long start(Long businessId, Long studentId, Long assignmentId) {
    var row = assignments.findByAssignmentIdAndBusinessId(assignmentId, businessId)
        .orElseThrow(ExamAssignments::notFound);
    // One start per roster entry, even when the student starts in two tabs simultaneously.
    if (jdbc.queryForList("""
        select student_id from tp_exam_assignment_students
        where assignment_id=? and student_id=? and removed_at is null and hidden_at is null for update
        """, Long.class, assignmentId, studentId).isEmpty()) throw notFound();
    var started = attempts.findByAssignmentIdAndUserId(assignmentId, -studentId);
    if (started.isPresent()) return started.get().getAttemptId();
    LocalDateTime now = now();
    if (!isOpen(row, now)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "시험 배정 기간을 확인해 주세요.");
    }
    var version = versions.get(row.getVersionId());
    var attempt = new TpAttempt();
    attempt.setAssignmentId(assignmentId);
    attempt.setExamVersionId(version.id());
    attempt.setUserId(-studentId);
    attempt.setExamId(version.row().getExamId());
    attempt.setStartedAt(now);
    LocalDateTime deadline = now.plusSeconds(version.snapshot().timeLimitSec());
    attempt.setDeadlineAt(row.getClosesAt() != null && row.getClosesAt().isBefore(deadline) ? row.getClosesAt() : deadline);
    attempt.setStatus("IN_PROGRESS");
    attempt.setOvertime(false);
    return attempts.save(attempt).getAttemptId();
  }

  public boolean visibleToStudent(Long assignmentId, Long businessId, Long studentId) {
    return !jdbc.queryForList("""
        select r.student_id from tp_exam_assignment_students r join tp_exam_assignments a on a.assignment_id=r.assignment_id
        where a.assignment_id=? and a.business_id=? and r.student_id=? and r.removed_at is null and r.hidden_at is null
        """, Long.class, assignmentId, businessId, studentId).isEmpty();
  }

  public boolean verifyAttemptBusiness(Long attemptId, Long userId, Long businessId) {
    // A scalar query avoids caching the attempt before the submit transaction locks it.
    var businesses = jdbc.queryForList("""
        select a.business_id from tp_attempts t join tp_exam_assignments a on a.assignment_id=t.assignment_id
        join tp_exam_assignment_students r on r.assignment_id=a.assignment_id and r.student_id=-t.user_id
        where t.attempt_id=? and t.user_id=? and r.removed_at is null and r.hidden_at is null
        """, Long.class, attemptId, userId);
    if (businesses.isEmpty()) {
      var pinned = jdbc.queryForList("select assignment_id from tp_attempts where attempt_id=? and user_id=? and assignment_id is not null",
          Long.class, attemptId, userId);
      if (!pinned.isEmpty()) throw notFound();
      return false;
    }
    if (!businesses.getFirst().equals(businessId)) throw notFound();
    return true;
  }

  /** Called only after the app verifies the active code and the requested attempt's tenant. */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void finalizeExpiredForStudent(Long businessId, Long studentId, Long attemptId) {
    finalizeExpired(businessId, null, studentId, attemptId);
  }

  private void finalizeExpired(Long businessId, Long assignmentId, Long studentId, Long attemptId) {
    LocalDateTime cutoff = now().minusSeconds(TestPrepService.ASSIGNED_SUBMISSION_GRACE_SEC);
    StringBuilder query = new StringBuilder("""
        select t.attempt_id from tp_attempts t
        join tp_exam_assignments a on a.assignment_id=t.assignment_id
        join tp_exam_assignment_students r on r.assignment_id=a.assignment_id and r.student_id=-t.user_id
        where a.business_id=? and t.status='IN_PROGRESS' and t.deadline_at<=?
          and r.removed_at is null and r.hidden_at is null
        """);
    List<Object> params = new ArrayList<>(List.of(businessId, cutoff));
    if (assignmentId != null) {
      query.append(" and a.assignment_id=?");
      params.add(assignmentId);
    }
    if (studentId != null) {
      query.append(" and r.student_id=?");
      params.add(studentId);
    }
    if (attemptId != null) {
      query.append(" and t.attempt_id=?");
      params.add(attemptId);
    }
    // Lock only the matching attempts. An interactive submit holds the same lock.
    query.append(" order by t.attempt_id for update of t");
    var ids = jdbc.queryForList(query.toString(), Long.class, params.toArray());
    for (Long id : ids) testPrep.finalizeExpiredAssignment(id, cutoff);
    if (!ids.isEmpty()) attempts.flush(); // JDBC status reports need to see JPA changes in this transaction.
  }

  TpExamAssignment owned(AuthenticatedPrincipal principal, Long businessId, Long assignmentId) {
    access.requireAllowedBusiness(principal, businessId);
    return assignments.findByAssignmentIdAndBusinessId(assignmentId, businessId).orElseThrow(ExamAssignments::notFound);
  }

  private Status status(TpExamAssignment a, ExamVersions.Version v) {
    record Row(StudentStatus student, BigDecimal accuracy) {}
    boolean hasManual = v.snapshot().questions().stream().anyMatch(q -> !Boolean.TRUE.equals(q.autoScore()));
    List<Row> rows = jdbc.query("""
        with latest_marks as (
          select m.attempt_id,m.question_id,m.new_points,
              row_number() over (partition by m.attempt_id,m.question_id order by m.mark_id desc) as rn
          from tp_attempt_question_marks m join tp_attempts t on t.attempt_id=m.attempt_id
          where t.assignment_id=?
        ), accuracy as (
          select x.attempt_id,100 * avg(case when m.mark_id is null then x.is_correct else m.new_points > 0 end) pct
          from tp_attempt_answers x join tp_attempts t on t.attempt_id=x.attempt_id
          left join (select attempt_id,question_id,new_points,1 mark_id from latest_marks where rn=1) m
            on m.attempt_id=x.attempt_id and m.question_id=x.question_id
          where t.assignment_id=? and x.is_correct is not null group by x.attempt_id
        )
        select s.student_id,s.name,r.hidden_at,t.attempt_id,t.status,t.teacher_score,
               coalesce(g.pct,t.auto_accuracy) as auto_accuracy,t.section_scores_json
        from tp_exam_assignment_students r join easy_students s on s.student_id=r.student_id
        left join tp_attempts t on t.assignment_id=r.assignment_id and t.user_id=-r.student_id
        left join accuracy g on g.attempt_id=t.attempt_id
        where r.assignment_id=? and r.removed_at is null order by s.name,s.student_id
        """, (rs, i) -> {
      String status = rs.getString("status");
      Integer score = rs.getObject("teacher_score", Integer.class);
      boolean graded = "SUBMITTED".equals(status) && (!hasManual || score != null);
      String name = rs.getString("name");
      return new Row(new StudentStatus(rs.getLong("student_id"), name, CoordinatorService.maskName(name),
          rs.getObject("attempt_id", Long.class), status == null ? "NOT_STARTED" : graded ? "GRADED" : status,
          score == null ? testPrep.scoreFromSections(rs.getString("section_scores_json")) : score, score != null,
          rs.getObject("hidden_at", LocalDateTime.class) != null),
          graded ? rs.getBigDecimal("auto_accuracy") : null);
    }, a.getAssignmentId(), a.getAssignmentId(), a.getAssignmentId());
    var roster = rows.stream().map(Row::student).toList();
    int inProgress = (int) roster.stream().filter(s -> "IN_PROGRESS".equals(s.status())).count();
    int graded = (int) roster.stream().filter(s -> "GRADED".equals(s.status())).count();
    int submitted = graded + (int) roster.stream().filter(s -> "SUBMITTED".equals(s.status())).count();
    var accuracies = rows.stream().map(Row::accuracy).filter(Objects::nonNull).toList();
    BigDecimal accuracy = average(accuracies);
    var scores = roster.stream().filter(s -> "GRADED".equals(s.status()) && s.score() != null)
        .map(s -> BigDecimal.valueOf(s.score())).toList();
    BigDecimal average = average(scores);
    return new Status(a.getAssignmentId(), v.snapshot().examCode(), v.snapshot().title(), v.number(), v.hash(),
        a.getClassId(), a.getCohortName(), a.getOpensAt(), a.getClosesAt(), roster.size(), roster.size() - inProgress - submitted,
        inProgress, submitted, graded, accuracy, average, v.snapshot().maxScore(), roster);
  }

  private static BigDecimal average(List<BigDecimal> values) {
    return values.isEmpty() ? null : values.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
        .divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
  }

  public record Candidate(Long studentId, String name, Integer grade, List<Long> classIds) {}

  public record ClassOption(Long classId, String name) {}

  public record GroupOption(String name, List<Long> studentIds) {}

  public record Options(List<f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ExamListItem> exams,
      List<Candidate> students, List<ClassOption> classes, List<GroupOption> groups) {}

  public Options options(AuthenticatedPrincipal principal, Long businessId) {
    access.requireAllowedBusiness(principal, businessId);
    var candidates = students.findAllByStatus(EasyStudentStatus.ENROLLED);
    var ids = candidates.stream().map(s -> s.getStudentId()).toList();
    var linked = ids.isEmpty() ? java.util.Set.<Long>of() : identity.rows(businessId, ids, false).stream()
        .map(CoordIdentityRepository.Row::getStudentId).collect(java.util.stream.Collectors.toSet());
    var activeClasses = jdbc.query("select class_id,name from easy_classes where business_id=? and status='ACTIVE' order by name",
        (rs, row) -> new ClassOption(rs.getLong(1), rs.getString(2)), businessId);
    Map<Long, List<Long>> byStudent = new HashMap<>();
    jdbc.query("""
        select m.student_id,m.class_id from easy_class_members m join easy_classes c on c.class_id=m.class_id
        where c.business_id=? and c.status='ACTIVE' and m.released_on is null
        """, (org.springframework.jdbc.core.RowCallbackHandler) rs ->
        byStudent.computeIfAbsent(rs.getLong(1), id -> new java.util.ArrayList<>()).add(rs.getLong(2)), businessId);
    var options = candidates.stream().filter(s -> linked.contains(s.getStudentId()))
        .sorted(java.util.Comparator.comparing(s -> s.getName()))
        .map(s -> new Candidate(s.getStudentId(), s.getName(), s.getGrade() == null ? null : s.getGrade().intValue(),
            byStudent.getOrDefault(s.getStudentId(), List.of()))).toList();
    var groups = assignments.findByBusinessIdOrderByAssignmentIdDesc(businessId).stream()
        .filter(row -> row.getClassId() == null).limit(8)
        .map(row -> new GroupOption(row.getCohortName(), jdbc.queryForList("""
            select student_id from tp_exam_assignment_students where assignment_id=? and removed_at is null
            order by student_id
            """, Long.class, row.getAssignmentId()).stream().filter(linked::contains).toList()))
        .filter(group -> !group.studentIds().isEmpty()).distinct().toList();
    // 내신(디지털 모의고사) → TOEIC → iBT → 어휘 → SAT 순(학생 앱 배정 화면과 같은 순서).
    var exams = StudentExamAdminService.ASSIGNABLE_KINDS.stream().flatMap(k -> testPrep.listExams(k).stream()).toList();
    return new Options(exams, options, activeClasses, groups);
  }

  /** kind가 NAESIN이 아니면 버전 없이(versionNo 0, versionHash null) 문항 수만 준다. */
  public record Preview(int versionNo, String versionHash, int questionCount, String kind) {
    public Preview(int versionNo, String versionHash, int questionCount) {
      this(versionNo, versionHash, questionCount, TestPrepService.KIND_NAESIN);
    }
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Preview preview(AuthenticatedPrincipal principal, Long businessId, String examCode) {
    access.requireAllowedBusiness(principal, businessId);
    String kind = publishedKind(examCode);
    if (isTestPrepKind(kind)) {
      Integer count = jdbc.queryForObject("select count(*) from tp_questions q join tp_exams e on e.exam_id=q.exam_id"
          + " where e.exam_code=? and e.status='PUBLISHED'", Integer.class, examCode);
      return new Preview(0, null, count == null ? 0 : count, kind);
    }
    var version = versions.captureLatest(examCode);
    return new Preview(version.number(), version.hash(), version.snapshot().questions().size());
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Status assignFromWeb(AuthenticatedPrincipal principal, Request req, String expectedHash, UUID requestId) {
    if (requestId == null) throw new IllegalArgumentException("배정 요청 ID가 필요합니다.");
    access.requireAllowedBusiness(principal, req.businessId());
    String key = requestId.toString();
    String hash = webRequestHash(req, expectedHash);
    // Serialize the check and insert even when two requests reach different server instances.
    jdbc.queryForObject("select business_id from easy_businesses where business_id=? for update", Long.class, req.businessId());
    var existing = assignments.findByBusinessIdAndCreatedByAndWebRequestId(req.businessId(), principal.userId(), key);
    if (existing.isPresent()) {
      var row = existing.get();
      if (!hash.equals(row.getWebRequestHash())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "같은 요청 ID에 다른 배정 내용이 들어 있습니다.");
      }
      return status(row, versions.get(row.getVersionId()));
    }

    var draft = prepare(principal, req);
    if (!draft.versionHash().equals(expectedHash)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "시험이 새 버전으로 바뀌었습니다. 버전을 확인하고 다시 배정해 주세요.");
    }
    return confirm(principal, draft, key, hash);
  }

  private String webRequestHash(Request request, String versionHash) {
    try {
      byte[] serialized = json.writeValueAsBytes(new WebRequest(request, versionHash));
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(serialized));
    } catch (JsonProcessingException | NoSuchAlgorithmException e) {
      throw new IllegalStateException("배정 요청을 확인할 수 없습니다.", e);
    }
  }

  @Transactional
  public void removeFromRoster(AuthenticatedPrincipal principal, Long businessId, Long assignmentId, Long studentId,
      boolean acknowledgeStarted, boolean hide) {
    owned(principal, businessId, assignmentId);
    if (jdbc.queryForList("""
        select student_id from tp_exam_assignment_students where assignment_id=? and student_id=? and removed_at is null for update
        """, Long.class, assignmentId, studentId).isEmpty()) throw notFound();
    var attempt = attempts.findByAssignmentIdAndUserId(assignmentId, -studentId);
    boolean submitted = attempt.filter(a -> "SUBMITTED".equals(a.getStatus())).isPresent();
    if (hide != submitted || !hide && attempt.isPresent() && !acknowledgeStarted) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, submitted
          ? "제출한 학생은 숨기기만 할 수 있습니다." : "응시 기록이 남습니다. 확인 후 다시 시도해 주세요.");
    }
    if (hide) {
      jdbc.update("update tp_exam_assignment_students set hidden_at=? where assignment_id=? and student_id=?",
          now(), assignmentId, studentId);
    } else {
      jdbc.update("update tp_exam_assignment_students set removed_at=? where assignment_id=? and student_id=?",
          now(), assignmentId, studentId);
    }
  }

  private Cohort cohort(Request req) {
    if (req.classId() != null) {
      if (req.studentIds() != null && !req.studentIds().isEmpty()) {
        throw new IllegalArgumentException("반과 학생 목록 중 하나를 선택해 주세요.");
      }
      var clazz = classes.findById(req.classId())
          .filter(c -> req.businessId().equals(c.getBusiness().getBusinessId()) && c.isActive())
          .orElseThrow(ExamAssignments::notFound);
      List<Long> ids = members.findAllByEasyClass_ClassIdAndReleasedOnIsNull(req.classId()).stream()
          .map(m -> m.getStudent()).filter(s -> s.getStatus() == EasyStudentStatus.ENROLLED)
          .map(s -> s.getStudentId()).distinct().sorted().toList();
      requireTargets(ids);
      return new Cohort(clazz.getName(), ids);
    }
    if (req.groupName() == null || req.groupName().isBlank() || req.groupName().strip().length() > 60) {
      throw new IllegalArgumentException("학생 묶음 이름(60자 이내)을 입력해 주세요.");
    }
    var ids = req.studentIds() == null ? List.<Long>of() : req.studentIds().stream()
        .filter(Objects::nonNull).distinct().sorted().toList();
    requireTargets(ids);
    var linked = identity.rows(req.businessId(), ids, false).stream().map(CoordIdentityRepository.Row::getStudentId).distinct().toList();
    var active = students.findAllById(ids).stream().filter(s -> s.getStatus() == EasyStudentStatus.ENROLLED).count();
    if (linked.size() != ids.size() || active != ids.size()) {
      throw new AccessDeniedException("사업체에 연결된 재원생만 배정할 수 있습니다.");
    }
    return new Cohort(req.groupName().strip(), ids);
  }

  private static void requireTargets(List<Long> ids) {
    if (ids.isEmpty() || ids.size() > MAX_GROUP_SIZE) {
      throw new IllegalArgumentException("배정 대상은 1~" + MAX_GROUP_SIZE + "명이어야 합니다.");
    }
  }

  private static void validateWindow(Request req) {
    if (req.examCode() == null || req.examCode().isBlank() || req.opensAt() == null
        || req.closesAt() != null && (!req.closesAt().isAfter(req.opensAt()) || !req.closesAt().isAfter(now()))) {
      throw new IllegalArgumentException("시험 코드와 유효한 시작·마감 시각(KST)을 입력해 주세요.");
    }
  }

  private static boolean isOpen(TpExamAssignment assignment, LocalDateTime now) {
    return !now.isBefore(assignment.getOpensAt()) && (assignment.getClosesAt() == null || now.isBefore(assignment.getClosesAt()));
  }

  private static LocalDateTime now() {
    return LocalDateTime.now(ExamVersions.KST);
  }

  private static ResponseStatusException notFound() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "배정 대상을 찾을 수 없습니다.");
  }
}
