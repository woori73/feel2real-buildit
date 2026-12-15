package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HitReports {
  private static final JsonMapper JSON = JsonMapper.builder()
      .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

  public static final int MIN_STUDENT_COUNT = 3;
  public static final int TREND_SUMMARY_MAX = 360;
  public static final int PREPARED_SUMMARY_MAX = 280;
  public static final int BASIS_NOTE_MAX = 160;
  public static final int QUESTION_NOTE_MAX = 80;
  public static final int QUESTION_TYPE_MAX = 32;

  public enum ExamType { MIDTERM, FINAL }
  public enum BasisType { ALL, RANGE }
  public enum Status { DRAFT, CONFIRMED }
  public enum Verdict {
    SAME("같음"), SIMILAR("비슷함"), MISS("안 나옴"), UNVERIFIED("확인 중");

    private final String label;

    Verdict(String label) { this.label = label; }
    public String label() { return label; }
    boolean hit() { return this == SAME || this == SIMILAR; }
  }

  public record Evidence(int round, int question, String type) {
    public String label() {
      return round + "회 " + question + "번" + (type == null || type.isBlank() ? "" : " · " + type);
    }
  }
  public record StudentSummary(int count, BigDecimal average, BigDecimal highest) {}
  public record Proposal(int questionNo, String questionType, String note, Verdict suggestedVerdict,
                         Evidence suggestedEvidence) {}
  public record Create(Long businessId, String school, int grade, int examYear, int semester, ExamType examType,
                       String subject, Integer totalQuestions, String trendSummary, String preparedSummary,
                       int preparedRounds, int preparedQuestions, StudentSummary studentSummary,
                       List<Proposal> items, BasisType basisType, String basisNote, Set<Integer> excludedQuestions) {}
  public record Decision(Verdict verdict, Evidence evidence, String questionType, String note) {}
  public record Basis(BasisType type, String note, Set<Integer> excludedQuestions) {}
  public record Rate(long hits, long total, String display) {
    static Rate of(long hits, long total) {
      String display = total == 0 ? null : hits + "/" + total + " · "
          + BigDecimal.valueOf(hits * 100).divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP) + "%";
      return new Rate(hits, total, display);
    }
  }
  public record Item(int questionNo, String questionType, String note, boolean inBasis, Verdict verdict,
                     Evidence evidence) {}
  public record Suggestion(int questionNo, Verdict verdict, Evidence evidence) {}
  public record Heading(Long id, Long businessId, String school, int grade, int examYear, int semester,
                        ExamType examType, String subject, int totalQuestions, Status status) {
    public String title() {
      return school + " " + grade + "학년 " + examYear + "년 " + semester + "학기 "
          + (examType == ExamType.MIDTERM ? "중간" : "기말") + " " + subject;
    }
  }
  public record Report(Heading heading, String academyName, String trendSummary, String preparedSummary,
                       int preparedRounds, int preparedQuestions, StudentSummary studentSummary,
                       BasisType basisType, String basisNote, Rate rate, Rate overall, long unverified,
                       List<Item> items, LocalDateTime createdAt) {}
  public record Workspace(Report report, long revision, List<Suggestion> suggestions, long suggestedHits,
                          String sharePath, String publicPath) {}
  /** 홈페이지 공개 목록 한 줄. 학생 정보·문항 원문 없이 시험 이름·학원·적중률만. */
  public record PublicCard(Long id, String title, String academyName, String rate, String path) {}

  public static final String PUBLIC_PATH = "/hit-reports";

  private final HitReportRepository reports;
  private final HitReportItemRepository items;
  private final EasyTutorAccessService access;
  private final JdbcTemplate jdbc;

  public List<EasyBusinessResponse> businesses(AuthenticatedPrincipal actor) {
    return access.allowedBusinesses(actor);
  }

  public List<Heading> list(AuthenticatedPrincipal actor) {
    var ids = businesses(actor).stream().map(EasyBusinessResponse::businessId).toList();
    return ids.isEmpty() ? List.of()
        : reports.findByDeletedFalseAndBusinessIdInOrderByIdDesc(ids).stream().map(HitReports::heading).toList();
  }

  @Transactional
  public Workspace create(AuthenticatedPrincipal actor, Create request) {
    Long businessId = request.businessId();
    if (businessId == null) {
      var businesses = businesses(actor);
      require(businesses.size() == 1, "사업체를 선택해 주세요.");
      businessId = businesses.getFirst().businessId();
    }
    String academyName = academyName(actor, businessId);
    require(request.grade() >= 1 && request.grade() <= 6 && request.examYear() >= 1900
        && request.examYear() <= 2200 && Set.of(1, 2).contains(request.semester())
        && request.examType() != null, "시험 정보를 확인해 주세요.");
    require(request.totalQuestions() != null && request.totalQuestions() >= 0 && request.totalQuestions() <= 100, "문항 수는 0~100입니다.");
    require(request.preparedRounds() >= 0 && request.preparedQuestions() >= 0, "준비 문항 수를 확인해 주세요.");
    validateStudents(request.studentSummary());
    var proposals = new HashMap<Integer, Proposal>();
    for (var proposal : request.items() == null ? List.<Proposal>of() : request.items()) {
      require(proposal != null && proposal.questionNo() >= 1 && proposal.questionNo() <= request.totalQuestions()
          && proposals.putIfAbsent(proposal.questionNo(), proposal) == null, "제안 문항 번호를 확인해 주세요.");
      validateEvidence(proposal.suggestedEvidence());
    }
    var report = new HitReport();
    report.businessId = businessId;
    report.school = text(request.school(), 80, true);
    report.grade = request.grade();
    report.examYear = request.examYear();
    report.semester = request.semester();
    report.examType = request.examType();
    report.subject = text(request.subject(), 40, true);
    report.totalQuestions = request.totalQuestions();
    report.trendSummary = text(request.trendSummary(), TREND_SUMMARY_MAX, false);
    report.preparedSummary = text(request.preparedSummary(), PREPARED_SUMMARY_MAX, false);
    report.preparedRounds = request.preparedRounds();
    report.preparedQuestions = request.preparedQuestions();
    report.studentSummary = request.studentSummary();
    var excluded = applyBasis(report, new Basis(request.basisType() == null ? BasisType.ALL : request.basisType(),
        request.basisNote(), request.excludedQuestions()));
    report.createdAt = report.updatedAt = now();
    reports.save(report);
    for (int number = 1; number <= report.totalQuestions; number++) {
      var row = new HitReportItem();
      row.reportId = report.id;
      row.questionNo = number;
      row.questionType = "";
      row.inBasis = !excluded.contains(number);
      var proposal = proposals.get(number);
      if (proposal != null) {
        row.questionType = text(proposal.questionType(), QUESTION_TYPE_MAX, false);
        row.note = text(proposal.note(), QUESTION_NOTE_MAX, false);
        row.suggestedVerdict = proposal.suggestedVerdict();
        if (proposal.suggestedEvidence() != null) {
          row.suggestedRound = proposal.suggestedEvidence().round();
          row.suggestedQuestion = proposal.suggestedEvidence().question();
          row.suggestedType = text(proposal.suggestedEvidence().type(), QUESTION_TYPE_MAX, false);
        }
      }
      items.save(row);
    }
    return workspace(report, academyName);
  }

  public Workspace get(AuthenticatedPrincipal actor, Long id) {
    var report = reports.findByIdAndDeletedFalse(id).orElseThrow(HitReports::missing);
    return workspace(report, academyName(actor, report.businessId));
  }

  @Transactional
  public Workspace decide(AuthenticatedPrincipal actor, Long id, int questionNo, Decision decision) {
    var report = lock(actor, id);
    var row = rows(report).stream().filter(item -> item.questionNo == questionNo)
        .findFirst().orElseThrow(HitReports::missing);
    require(decision.verdict() != null, "판정을 선택해 주세요.");
    validateEvidence(decision.evidence());
    require(!decision.verdict().hit() || decision.evidence() != null, "예상문제 회차와 번호를 입력해 주세요.");
    require(decision.verdict().hit() || decision.evidence() == null, "적중 판정에만 예상문제 근거를 입력해 주세요.");
    Map<String, Object> previous = new LinkedHashMap<>();
    previous.put("item", item(row));
    previous.put("decidedBy", row.decidedBy);
    previous.put("decidedAt", row.decidedAt == null ? null : row.decidedAt.toString());
    audit(report, actor, "DECISION", previous);
    if (decision.questionType() != null) row.questionType = text(decision.questionType(), QUESTION_TYPE_MAX, false);
    if (decision.note() != null) row.note = text(decision.note(), QUESTION_NOTE_MAX, false);
    row.verdict = decision.verdict();
    row.evidenceRound = decision.evidence() == null ? null : decision.evidence().round();
    row.evidenceQuestion = decision.evidence() == null ? null : decision.evidence().question();
    row.evidenceType = decision.evidence() == null ? null : text(decision.evidence().type(), QUESTION_TYPE_MAX, false);
    row.decidedBy = decision.verdict() == Verdict.UNVERIFIED ? null : actor.userId();
    row.decidedAt = decision.verdict() == Verdict.UNVERIFIED ? null : now();
    invalidate(report);
    return savedWorkspace(actor, report);
  }

  @Transactional
  public Workspace basis(AuthenticatedPrincipal actor, Long id, Basis basis) {
    var report = lock(actor, id);
    var rows = rows(report);
    var previous = Map.of("basis", report.basisType, "note", report.basisNote == null ? "" : report.basisNote,
        "excluded", rows.stream().filter(row -> !row.inBasis).map(row -> row.questionNo).toList());
    var excluded = applyBasis(report, basis);
    audit(report, actor, "BASIS", previous);
    rows.forEach(row -> row.inBasis = !excluded.contains(row.questionNo));
    invalidate(report);
    return savedWorkspace(actor, report);
  }

  private static Set<Integer> applyBasis(HitReport report, Basis basis) {
    require(basis.type() != null, "기준 문항을 선택해 주세요.");
    Set<Integer> excluded = basis.excludedQuestions() == null ? Set.of() : basis.excludedQuestions();
    require(excluded.stream().allMatch(n -> n != null && n >= 1 && n <= report.totalQuestions), "제외 문항을 확인해 주세요.");
    require(basis.type() == BasisType.ALL ? excluded.isEmpty() : !excluded.isEmpty(), "범위기준의 제외 문항을 확인해 주세요.");
    String note = text(basis.note(), BASIS_NOTE_MAX, basis.type() == BasisType.RANGE);
    report.basisType = basis.type();
    report.basisNote = basis.type() == BasisType.RANGE ? note : null;
    return excluded;
  }

  public Workspace ready(AuthenticatedPrincipal actor, Long id) {
    var view = get(actor, id);
    requireComplete(view.report());
    return view;
  }

  @Transactional
  public Workspace confirm(AuthenticatedPrincipal actor, Long id, long revision) {
    var report = lock(actor, id);
    require(report.revision == revision, "리포트가 바뀌었습니다. 최신 내용을 다시 확인해 주세요.");
    requireComplete(view(report, academyName(actor, report.businessId), rows(report)));
    if (report.status == Status.DRAFT) {
      report.status = Status.CONFIRMED;
      report.confirmedAt = report.updatedAt = now();
      report.confirmedBy = actor.userId();
      report.shareToken = UUID.randomUUID().toString();
    }
    return savedWorkspace(actor, report);
  }

  @Transactional
  public void revoke(AuthenticatedPrincipal actor, Long id) {
    var report = lock(actor, id);
    audit(report, actor, "REVOKE", Map.of());
    report.shareToken = null;
    report.updatedAt = now();
  }

  /**
   * 원장이 고른 「홈페이지에 공개」 켜기·끄기. 확정되고 확인 중이 0인 리포트만 공개할 수 있다.
   * 판정을 고치면(초안으로 돌아가면) 공개도 자동으로 내려간다.
   */
  @Transactional
  public Workspace publish(AuthenticatedPrincipal actor, Long id, boolean publish) {
    var report = lock(actor, id);
    if (publish) {
      if (report.status != Status.CONFIRMED) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "확정한 리포트만 홈페이지에 공개할 수 있습니다.");
      }
      requireComplete(view(report, academyName(actor, report.businessId), rows(report)));
    }
    var previous = new LinkedHashMap<String, Object>();
    previous.put("publishedAt", report.publishedAt == null ? null : report.publishedAt.toString());
    audit(report, actor, publish ? "PUBLISH" : "UNPUBLISH", previous);
    if (!publish) report.publishedAt = null;
    else if (report.publishedAt == null) report.publishedAt = now();
    report.updatedAt = now();
    return savedWorkspace(actor, report);
  }

  /** 홈페이지에 공개한 확정 리포트(최근 공개 순). */
  public List<PublicCard> published(int limit) {
    return reports.findTop50ByPublishedAtIsNotNullAndStatusAndDeletedFalseOrderByPublishedAtDesc(Status.CONFIRMED)
        .stream().map(report -> view(report, businessName(report.businessId), rows(report)))
        .filter(view -> view.unverified() == 0)
        .limit(Math.max(0, limit))
        .map(HitReports::card).toList();
  }

  /** 공개 리포트 한 건. 공개하지 않았거나 확정이 풀리면 404. 수강생 집계는 공개 화면에 싣지 않는다. */
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Report publicReport(Long id) {
    var report = reports.findByIdAndPublishedAtIsNotNullAndStatusAndDeletedFalse(id, Status.CONFIRMED)
        .orElseThrow(HitReports::missing);
    var view = view(report, businessName(report.businessId), rows(report));
    if (view.unverified() != 0) throw missing();
    return withoutStudents(view);
  }

  static PublicCard card(Report report) {
    return new PublicCard(report.heading().id(), report.heading().title(), report.academyName(),
        report.rate().display(), PUBLIC_PATH + "/" + report.heading().id());
  }

  static Report withoutStudents(Report r) {
    return new Report(r.heading(), r.academyName(), r.trendSummary(), r.preparedSummary(), r.preparedRounds(),
        r.preparedQuestions(), null, r.basisType(), r.basisNote(), r.rate(), r.overall(), r.unverified(), r.items(),
        r.createdAt());
  }

  private String businessName(Long businessId) {
    return jdbc.queryForObject("select name from easy_businesses where business_id = ?", String.class, businessId);
  }

  @Transactional
  public void delete(AuthenticatedPrincipal actor, Long id) {
    var report = lock(actor, id);
    audit(report, actor, "DELETE", Map.of());
    report.deleted = true;
    report.shareToken = null;
    report.publishedAt = null;
    report.updatedAt = now();
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Report shared(String token) {
    var report = reports.findByShareTokenAndStatusAndDeletedFalse(token, Status.CONFIRMED)
        .orElseThrow(HitReports::missing);
    var view = view(report, businessName(report.businessId), rows(report));
    if (view.unverified() != 0) throw missing();
    return view;
  }

  public Report printable(AuthenticatedPrincipal actor, Long id) {
    var report = ready(actor, id).report();
    if (report.heading().status() != Status.CONFIRMED) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "확정한 뒤 PDF를 내려받을 수 있습니다.");
    }
    return report;
  }

  private Workspace savedWorkspace(AuthenticatedPrincipal actor, HitReport report) {
    reports.flush();
    return workspace(report, academyName(actor, report.businessId));
  }

  private Workspace workspace(HitReport report, String academyName) {
    var rows = rows(report);
    var suggestions = rows.stream().filter(row -> row.suggestedVerdict != null)
        .map(row -> new Suggestion(row.questionNo, row.suggestedVerdict, evidence(row.suggestedRound, row.suggestedQuestion, row.suggestedType)))
        .toList();
    var view = view(report, academyName, rows);
    return new Workspace(view, report.revision, suggestions,
        rows.stream().filter(row -> row.inBasis && row.suggestedVerdict != null && row.suggestedVerdict.hit()).count(),
        report.status == Status.CONFIRMED && view.unverified() == 0 && report.shareToken != null
            ? "/hit-reports/share/" + report.shareToken : null,
        report.status == Status.CONFIRMED && view.unverified() == 0 && report.publishedAt != null
            ? PUBLIC_PATH + "/" + report.id : null);
  }

  static Report view(HitReport report, String academyName, List<HitReportItem> rows) {
    long basis = rows.stream().filter(row -> row.inBasis).count();
    long hits = rows.stream().filter(row -> row.inBasis && row.verdict.hit()).count();
    long overallHits = rows.stream().filter(row -> row.verdict.hit()).count();
    long remaining = rows.stream().filter(row -> row.verdict == Verdict.UNVERIFIED).count();
    var students = report.studentSummary;
    if (students != null && students.count() < MIN_STUDENT_COUNT) students = null;
    return new Report(heading(report), academyName, report.trendSummary, report.preparedSummary,
        report.preparedRounds, report.preparedQuestions, students, report.basisType, report.basisNote,
        Rate.of(hits, basis), Rate.of(overallHits, report.totalQuestions), remaining,
        rows.stream().map(HitReports::item).toList(), report.createdAt);
  }

  private static Heading heading(HitReport report) {
    return new Heading(report.id, report.businessId, report.school, report.grade, report.examYear, report.semester,
        report.examType, report.subject, report.totalQuestions, report.status);
  }

  private static Item item(HitReportItem row) {
    return new Item(row.questionNo, row.questionType, row.note, row.inBasis, row.verdict,
        evidence(row.evidenceRound, row.evidenceQuestion, row.evidenceType));
  }

  private static Evidence evidence(Integer round, Integer question, String type) {
    return round == null || question == null ? null : new Evidence(round, question, type);
  }

  private HitReport lock(AuthenticatedPrincipal actor, Long id) {
    var report = reports.findLockedByIdAndDeletedFalse(id).orElseThrow(HitReports::missing);
    academyName(actor, report.businessId);
    return report;
  }

  private String academyName(AuthenticatedPrincipal actor, Long businessId) {
    try {
      return access.requireAllowedBusiness(actor, businessId).getName();
    } catch (AccessDeniedException e) {
      throw missing();
    }
  }

  private List<HitReportItem> rows(HitReport report) {
    return items.findByReportIdOrderByQuestionNo(report.id);
  }

  private void audit(HitReport report, AuthenticatedPrincipal actor, String action, Map<String, Object> value) {
    var before = new LinkedHashMap<>(value);
    before.put("status", report.status);
    before.put("confirmedBy", report.confirmedBy);
    before.put("confirmedAt", report.confirmedAt == null ? null : report.confirmedAt.toString());
    jdbc.update("insert into hit_report_events (report_id, actor_id, action, previous_value, created_at) values (?, ?, ?, ?, ?)",
        report.id, actor.userId(), action, JSON.writeValueAsString(before), now());
  }

  private void invalidate(HitReport report) {
    report.status = Status.DRAFT;
    report.shareToken = null;
    report.publishedAt = null;
    report.confirmedAt = null;
    report.confirmedBy = null;
    report.updatedAt = now();
  }

  private static void requireComplete(Report report) {
    if (report.unverified() != 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "초안 — 확인 중 " + report.unverified() + "문항");
    }
  }

  private LocalDateTime now() {
    return LocalDateTime.now(KstTime.ZONE);
  }

  private static void validateEvidence(Evidence evidence) {
    require(evidence == null || (evidence.round() >= 1 && evidence.round() <= 999
        && evidence.question() >= 1 && evidence.question() <= 999), "예상문제 회차와 번호를 확인해 주세요.");
  }

  private static void validateStudents(StudentSummary summary) {
    if (summary == null) return;
    require(summary.count() >= MIN_STUDENT_COUNT, "수강생 결과는 3명 이상일 때만 저장할 수 있습니다.");
    require(summary.average() != null && summary.highest() != null
        && summary.average().signum() >= 0 && summary.highest().compareTo(BigDecimal.valueOf(100)) <= 0
        && summary.average().scale() >= 0 && summary.average().scale() <= 2
        && summary.highest().scale() >= 0 && summary.highest().scale() <= 2
        && summary.highest().compareTo(summary.average()) >= 0, "수강생 집계를 확인해 주세요.");
  }

  private static String text(String value, int max, boolean required) {
    String supplied = value == null ? "" : value;
    String result = supplied.strip();
    require((!required || !result.isEmpty()) && supplied.codePointCount(0, supplied.length()) <= max
        && result.codePoints().noneMatch(Character::isISOControl), "요약 입력과 길이를 확인해 주세요.");
    return result;
  }

  public static <T> T decode(JsonNode request, Class<T> type) {
    if (request == null || !request.isObject()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "입력을 확인해 주세요.");
    try {
      return JSON.treeToValue(request, type);
    } catch (RuntimeException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "리포트 입력 형식을 확인해 주세요.");
    }
  }

  private static void require(boolean ok, String message) {
    if (!ok) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  private static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "리포트를 찾을 수 없습니다.");
  }
}
