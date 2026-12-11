package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 학원 전용 코디 사용 기록(익명 ID). 기능 이름·시각·성공/실패·응답 시간·AI 비용만 남기고 대화 원문·사진은 남기지 않는다.
 * <p>기존 기록(CodiToolActivity = 한 대화 안의 도구 진행 표시, CodiProductionUsage = 학원별 문제제작·인강 사용량)은
 * 학생 1명 단위·익명·주간 집계를 담을 자리가 없어 이 기록을 따로 둔다.
 */
@Service
public class StudentCodiUsage {
  static final Set<String> OUTCOMES = Set.of("OK", "FAIL", "ABANDON");

  private final JdbcTemplate jdbc;
  private final StudentCodiSettings settings;
  private final Clock clock;

  @Autowired
  public StudentCodiUsage(JdbcTemplate jdbc, StudentCodiSettings settings) {
    this(jdbc, settings, Clock.systemDefaultZone());
  }

  StudentCodiUsage(JdbcTemplate jdbc, StudentCodiSettings settings, Clock clock) {
    this.jdbc = jdbc;
    this.settings = settings;
    this.clock = clock;
  }

  record Event(Long businessId, String anonId, Integer grade, String feature, String outcome, int latencyMs,
      int inputTokens, int outputTokens, int cacheReadTokens, long costMilliwon) {
    static Event simple(Long businessId, String anonId, Integer grade, String feature, String outcome, int latencyMs) {
      return new Event(businessId, anonId, grade, feature, outcome, latencyMs, 0, 0, 0, 0);
    }
  }

  /** 한국 시간 기준 그 주 월요일. 주간 리포트와 투표의 기준. */
  static LocalDate weekStart(LocalDate kstDay) {
    return kstDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
  }

  LocalDate todayKst() {
    return KstTime.toKst(LocalDateTime.now(clock)).toLocalDate();
  }

  @Transactional
  public void record(Event e) {
    if (!StudentCodiFeatures.LABELS.containsKey(e.feature()) || !OUTCOMES.contains(e.outcome())) {
      throw new IllegalArgumentException("알 수 없는 기능 기록입니다.");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    int latency = Math.max(0, Math.min(e.latencyMs(), 600_000));
    jdbc.update("""
        insert into student_codi_events(business_id, anon_id, grade, feature, channel, outcome, latency_ms,
          input_tokens, output_tokens, cache_read_tokens, cost_milliwon, created_at)
        values (?,?,?,?,?,?,?,?,?,?,?,?)""",
        e.businessId(), e.anonId(), e.grade(), e.feature(), StudentCodiFeatures.channel(e.feature()), e.outcome(), latency,
        e.inputTokens(), e.outputTokens(), e.cacheReadTokens(), e.costMilliwon(), Timestamp.valueOf(now));
    jdbc.update("""
        insert into student_codi_usage_weekly(business_id, week_start, feature, uses, fails, abandons,
          latency_ms_total, cost_milliwon_total) values (?,?,?,1,?,?,?,?)
        on duplicate key update uses=uses+1, fails=fails+values(fails), abandons=abandons+values(abandons),
          latency_ms_total=latency_ms_total+values(latency_ms_total),
          cost_milliwon_total=cost_milliwon_total+values(cost_milliwon_total)""",
        e.businessId(), java.sql.Date.valueOf(weekStart(todayKst())), e.feature(),
        "FAIL".equals(e.outcome()) ? 1 : 0, "ABANDON".equals(e.outcome()) ? 1 : 0, latency, e.costMilliwon());
  }

  /** 오늘(한국 시간) 이 학생이 AI를 부른 횟수(성공만). */
  int aiCallsToday(String anonId) {
    LocalDateTime start = KstTime.fromKst(todayKst().atStartOfDay());
    Integer n = jdbc.queryForObject("""
        select count(*) from student_codi_events where anon_id=? and created_at>=? and outcome='OK'
          and feature in ('PHOTO_SOLVE','CHIP_TODAY','CHIP_PERFORMANCE','CHIP_WEAK','ASK_TYPED','ASK_VOICE',?)""",
        Integer.class, anonId, Timestamp.valueOf(start), StudentCodiFeatures.COMPARE);
    return n == null ? 0 : n;
  }

  /** 원본 사용 기록을 지울 기준일. 파일럿 끝 + 보관일이 지나기 전에는 지우지 않는다. */
  static Optional<LocalDate> purgeBefore(LocalDate today, LocalDate pilotEnd, int retentionDays) {
    if (!today.isAfter(pilotEnd.plusDays(retentionDays))) return Optional.empty();
    return Optional.of(today.minusDays(retentionDays));
  }

  @Scheduled(cron = "0 17 4 * * *", zone = "Asia/Seoul")
  @Transactional
  public void purgeExpired() {
    purgeBefore(todayKst(), settings.pilotEnd, settings.retentionDays).ifPresent(day ->
        jdbc.update("delete from student_codi_events where created_at<?",
            Timestamp.valueOf(KstTime.fromKst(day.atStartOfDay()))));
  }

  /** 학생이 지우는 원본 기록(사용 기록·제안·투표). 주간 집계 숫자는 남는다. */
  @Transactional
  public void deleteStudent(String anonId) {
    jdbc.update("delete from student_codi_events where anon_id=?", anonId);
    jdbc.update("delete from student_codi_contributions where anon_id=?", anonId);
    jdbc.update("delete from student_codi_votes where anon_id=?", anonId);
  }

  @Transactional
  public void contribute(Long businessId, String anonId, Integer grade, String kind, String summary, Integer rating) {
    jdbc.update("""
        insert into student_codi_contributions(business_id, anon_id, grade, kind, summary, rating, status, created_at)
        values (?,?,?,?,?,?,'NEW',?)""",
        businessId, anonId, grade, kind, summary, rating, Timestamp.valueOf(LocalDateTime.now(clock)));
  }

  /** 내가 한 기여: 대화에서 찾은 요구 후보(분류만)는 빼고 내가 직접 낸 것만. */
  java.util.List<java.util.Map<String, Object>> mine(String anonId) {
    return jdbc.query("""
        select kind, summary, status, reflected_on, release_ref, created_at from student_codi_contributions
        where anon_id=? and kind<>'REQUEST' order by created_at desc limit 50""",
        (rs, i) -> {
          var m = new java.util.LinkedHashMap<String, Object>();
          m.put("kind", rs.getString(1));
          m.put("summary", rs.getString(2));
          m.put("adopted", java.util.Set.of("ADOPTED", "REFLECTED").contains(rs.getString(3)));
          m.put("status", rs.getString(3));
          m.put("reflectedOn", rs.getDate(4) == null ? null : rs.getDate(4).toLocalDate().toString());
          m.put("releaseRef", rs.getString(5));
          m.put("at", KstTime.toKst(rs.getTimestamp(6).toLocalDateTime()).toLocalDate().toString());
          return m;
        }, anonId);
  }

  /** 이번 주 후보에 한 표(같은 후보에 다시 누르면 그대로). */
  @Transactional
  public void vote(Long businessId, String anonId, String candidateKey) {
    jdbc.update("""
        insert ignore into student_codi_votes(business_id, week_start, candidate_key, anon_id, created_at)
        values (?,?,?,?,?)""",
        businessId, java.sql.Date.valueOf(weekStart(todayKst())), candidateKey, anonId,
        Timestamp.valueOf(LocalDateTime.now(clock)));
  }
}
