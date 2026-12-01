package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CodiProductionUsage {
  // 0 is the internal F2R account (Easy business 1), apart from real Academy IDs.
  static final long F2R_ACADEMY = 0;
  static final long F2R_BUSINESS = 1;
  private static final String EXAM = "EXAM_SET";
  private static final String LECTURE = "LECTURE_MINUTE";
  private final AcademyRepository academies;
  private final EasyTutorAccessService access;
  private final JdbcTemplate jdbc;
  private final Clock clock;

  @Autowired
  public CodiProductionUsage(AcademyRepository academies, EasyTutorAccessService access, JdbcTemplate jdbc) {
    this(academies, access, jdbc, Clock.systemUTC());
  }

  CodiProductionUsage(AcademyRepository academies, EasyTutorAccessService access, JdbcTemplate jdbc, Clock clock) {
    this.academies = academies;
    this.access = access;
    this.jdbc = jdbc;
    this.clock = clock;
  }

  record Account(long academyId, long businessId) {}

  Account account(AuthenticatedPrincipal p) {
    if ("ADMIN".equals(p.role())) return new Account(F2R_ACADEMY, F2R_BUSINESS);
    if (!"TUTOR".equals(p.role())) throw new AccessDeniedException("학원 원장만 쓸 수 있습니다.");
    long academyId = academies.findByTutor_UserId(p.userId())
        .orElseThrow(() -> new AccessDeniedException("등록된 학원이 없습니다.")).getAcademyId();
    var businesses = access.allowedBusinesses(p);
    if (businesses.isEmpty()) throw new AccessDeniedException("학원과 연결된 활성 사업체가 없습니다.");
    return new Account(academyId, businesses.getFirst().businessId());
  }

  @Transactional
  public void recordExamCompletion(long academyId, String jobId, String channel) {
    record(academyId, jobId, channel, EXAM, "PC_TASK", 1);
  }

  /** For the lecture worker's trusted DONE transaction, using measured output length in seconds. */
  @Transactional
  public void recordLectureCompletion(long academyId, String jobId, int actualSeconds) {
    if (academyId != F2R_ACADEMY && !academies.existsById(academyId)) {
      throw new IllegalArgumentException("등록된 학원을 선택해 주세요.");
    }
    if (actualSeconds < 1) throw new IllegalArgumentException("완성 인강의 길이는 양수여야 합니다.");
    record(academyId, jobId, "GPU", LECTURE, "LECTURE", actualSeconds);
  }

  private void record(long academyId, String jobId, String channel, String task, String resultKind, int qty) {
    Instant completedAt = clock.instant();
    String requestKey = task + ":" + jobId;
    try {
      jdbc.update("""
          INSERT INTO codi_task_ledger
            (task_id, academy_id, task_type, channel, request_key, result_kind, result_id, qty, status, created_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'CONFIRMED', ?)
          """, UUID.randomUUID().toString(), academyId, task, channel, requestKey, resultKind, jobId, qty,
          LocalDateTime.ofInstant(completedAt, ZoneOffset.UTC));
    } catch (DuplicateKeyException collision) {
      var previous = jdbc.queryForList("""
          SELECT qty FROM codi_task_ledger
          WHERE request_key=? AND academy_id=? AND task_type=? AND result_id=? AND status='CONFIRMED' FOR SHARE
          """, Integer.class, requestKey, academyId, task, jobId);
      if (previous.equals(List.of(qty))) return;
      throw collision;
    }
    YearMonth month = YearMonth.from(completedAt.atZone(KstTime.ZONE));
    jdbc.update("""
        INSERT INTO codi_usage_counter (academy_id, period_start, period_end, task_type, confirmed_qty)
        VALUES (?, ?, ?, ?, ?)
        ON DUPLICATE KEY UPDATE confirmed_qty = confirmed_qty + ?
        """, academyId, month.atDay(1), month.atEndOfMonth(), task, qty, qty);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> monthly(AuthenticatedPrincipal p) {
    long academyId = account(p).academyId();
    YearMonth month = YearMonth.now(clock.withZone(KstTime.ZONE));
    var totals = jdbc.query("""
        SELECT task_type, confirmed_qty FROM codi_usage_counter
        WHERE academy_id=? AND period_start=? AND task_type IN ('EXAM_SET', 'LECTURE_MINUTE')
        """, (rs, row) -> Map.entry(rs.getString("task_type"), rs.getLong("confirmed_qty")),
        academyId, month.atDay(1));
    long exams = 0;
    long seconds = 0;
    for (var total : totals) {
      if (EXAM.equals(total.getKey())) exams = total.getValue();
      else seconds = total.getValue();
    }
    var minutes = BigDecimal.valueOf(seconds).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP).stripTrailingZeros();
    return Map.of("month", month.toString(), "examSets", exams, "lectureMinutes", minutes, "lectureSeconds", seconds,
        "message", "이번 달 기출 세트 " + exams + "개, 인강 " + minutes.toPlainString() + "분 사용했습니다.");
  }
}
