package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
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

  /**
   * 학원이 lecture_minute_limit을 안 정했을 때 쓰는 월 기본 한도(분). 0 이하면 기본값도 무제한.
   * 데모 단계라 작게 둔다(application.yaml codi.lecture.default-monthly-minute-limit).
   */
  @Value("${codi.lecture.default-monthly-minute-limit:60}")
  private int defaultLectureLimitMinutes = 60;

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

  /** 테스트에서 기본 한도를 지정하기 위한 패키지 전용 setter. @Value가 런타임에 덮어쓴다. */
  void setDefaultLectureLimitMinutes(int minutes) {
    this.defaultLectureLimitMinutes = minutes;
  }

  record Account(long academyId, long businessId) {}

  Account account(AuthenticatedPrincipal p) {
    if (p.codiAcademyId() != null) {
      var linked = access.allowedBusinesses(p);
      if (linked.isEmpty()) throw new AccessDeniedException("학원에 연결된 사업체가 없습니다.");
      return new Account(p.codiAcademyId(), linked.getFirst().businessId());
    }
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

  /**
   * 취소된 인강의 확정 사용량을 무효로 돌린다(원장 결정 2026-12-12: 멈춘 인강 취소 = 청구 없음). 물리 삭제 대신 원장 행은
   * status='VOIDED'로 남기고, 그 달 합계(confirmed_qty)에서 뺀다. 없으면 아무것도 하지 않는다. 무효로 돌린 초를 돌려준다.
   */
  @Transactional
  public int voidLectureUsage(String jobId) {
    var rows = jdbc.queryForList("""
        SELECT academy_id, qty, created_at FROM codi_task_ledger
        WHERE result_id=? AND task_type=? AND status='CONFIRMED' FOR UPDATE
        """, jobId, LECTURE);
    int voided = 0;
    for (var row : rows) {
      long academyId = ((Number) row.get("academy_id")).longValue();
      int qty = ((Number) row.get("qty")).intValue();
      LocalDateTime createdAt = toLocalDateTime(row.get("created_at"));
      YearMonth month = YearMonth.from(createdAt.atOffset(ZoneOffset.UTC).atZoneSameInstant(KstTime.ZONE));
      jdbc.update("""
          UPDATE codi_task_ledger SET status='VOIDED'
          WHERE result_id=? AND task_type=? AND status='CONFIRMED'
          """, jobId, LECTURE);
      jdbc.update("""
          UPDATE codi_usage_counter SET confirmed_qty = GREATEST(confirmed_qty - ?, 0)
          WHERE academy_id=? AND period_start=? AND task_type=?
          """, qty, academyId, month.atDay(1), LECTURE);
      voided += qty;
    }
    return voided;
  }

  private static LocalDateTime toLocalDateTime(Object value) {
    if (value instanceof java.sql.Timestamp ts) return ts.toLocalDateTime();
    return (LocalDateTime) value;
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

  // ── 학원별 월 인강 한도 (승인 시 예약 → 완료 시 차감 → 실패/취소 시 환원) ──────────────

  /**
   * 학원의 월 인강 한도(분). 0 이하면 무제한.
   *
   * <p>academy_id=0(F2R 내부)은 항상 무제한. 학원이 lecture_minute_limit을 정했으면 그 값을,
   * null이면 설정 기본값(defaultLectureLimitMinutes)을 쓴다.
   */
  int lectureLimitMinutes(long academyId) {
    if (academyId == F2R_ACADEMY) return 0; // 내부 계정 무제한
    Integer own = academies.findById(academyId).map(Academy::getLectureMinuteLimit).orElse(null);
    return own != null ? own : defaultLectureLimitMinutes;
  }

  /** 이번 달 이미 확정+예약된 인강 길이(초). 한도 비교의 분모. */
  long reservedPlusConfirmedSeconds(long academyId) {
    YearMonth month = YearMonth.now(clock.withZone(KstTime.ZONE));
    return jdbc.queryForObject("""
        SELECT COALESCE((
          SELECT confirmed_qty + reserved_qty FROM codi_usage_counter
          WHERE academy_id=? AND period_start=? AND task_type=?
        ), 0)
        """, Long.class, academyId, month.atDay(1), LECTURE);
  }

  /**
   * 추가로 {@code addSeconds}초를 만들 때 한도를 넘지 않는지 검사한다. 넘으면 IllegalStateException.
   * 무제한(한도 0 이하, 내부 계정)이면 통과.
   */
  private void ensureLectureQuota(int limitMinutes, long used, int addSeconds) {
    if (limitMinutes <= 0) return; // 무제한
    long limitSeconds = limitMinutes * 60L;
    if (used + addSeconds > limitSeconds) {
      BigDecimal usedMin = secondsToMinutes(used);
      BigDecimal addMin = secondsToMinutes(addSeconds);
      throw new IllegalStateException(
          "이번 달 인강 한도(" + limitMinutes + "분)를 넘습니다. 이미 " + usedMin.toPlainString()
              + "분을 쓰고 있어 이번 요청 " + addMin.toPlainString() + "분을 더할 수 없습니다.");
    }
  }

  /** 한도 현황(승인 요약용). limitMinutes=0이면 무제한. */
  @Transactional(readOnly = true)
  public Map<String, Object> lectureQuotaView(long academyId) {
    int limitMinutes = lectureLimitMinutes(academyId);
    long usedSeconds = reservedPlusConfirmedSeconds(academyId);
    BigDecimal usedMin = secondsToMinutes(usedSeconds);
    if (limitMinutes <= 0) {
      return Map.of("limitMinutes", 0, "usedMinutes", usedMin, "remainingMinutes", "무제한", "unlimited", true);
    }
    long remainingSeconds = Math.max(0, limitMinutes * 60L - usedSeconds);
    return Map.of("limitMinutes", limitMinutes, "usedMinutes", usedMin,
        "remainingMinutes", secondsToMinutes(remainingSeconds), "unlimited", false);
  }

  /**
   * 이번 달 카운터 행을 잠그고 한도 확인과 예상 길이 예약을 같은 트랜잭션에서 처리한다.
   *
   * @return 예약한 월의 period_start(YYYY-MM-01). 나중에 정확히 같은 달에서 환원하기 위해 job에 저장한다.
   */
  @Transactional
  public String reserveLecture(long academyId, int estimateSeconds) {
    if (estimateSeconds < 1) throw new IllegalArgumentException("예상 길이는 양수여야 합니다.");
    YearMonth month = YearMonth.now(clock.withZone(KstTime.ZONE));
    LocalDate periodStart = month.atDay(1);
    jdbc.update("""
        INSERT INTO codi_usage_counter (academy_id, period_start, period_end, task_type)
        VALUES (?, ?, ?, ?)
        ON DUPLICATE KEY UPDATE reserved_qty = reserved_qty
        """, academyId, periodStart, month.atEndOfMonth(), LECTURE);
    long used = jdbc.queryForObject("""
        SELECT confirmed_qty + reserved_qty FROM codi_usage_counter
        WHERE academy_id=? AND period_start=? AND task_type=?
        FOR UPDATE
        """, Long.class, academyId, periodStart, LECTURE);
    ensureLectureQuota(lectureLimitMinutes(academyId), used, estimateSeconds);
    jdbc.update("""
        UPDATE codi_usage_counter SET reserved_qty = reserved_qty + ?
        WHERE academy_id=? AND period_start=? AND task_type=?
        """, estimateSeconds, academyId, periodStart, LECTURE);
    return periodStart.toString();
  }

  /**
   * 예약을 환원한다(취소·실패·재승인). 예약했던 달(periodStart)에서 reserved_qty를 깎되 음수로는 안 간다.
   * periodStart가 비어 있으면(예약 기록 없음) 아무것도 하지 않는다.
   */
  @Transactional
  public void releaseLectureReservation(long academyId, String periodStart, int seconds) {
    if (periodStart == null || periodStart.isBlank() || seconds < 1) return;
    jdbc.update("""
        UPDATE codi_usage_counter SET reserved_qty = GREATEST(reserved_qty - ?, 0)
        WHERE academy_id=? AND period_start=? AND task_type=?
        """, seconds, academyId, LocalDate.parse(periodStart), LECTURE);
  }

  private BigDecimal secondsToMinutes(long seconds) {
    return BigDecimal.valueOf(seconds).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP).stripTrailingZeros();
  }
}
