package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.sql.Timestamp;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

class StudentCodiUsageTest {
  JdbcTemplate jdbc = mock(JdbcTemplate.class);
  StudentCodiUsage usage = new StudentCodiUsage(jdbc, StudentCodiSettings.defaults());

  @Test
  @DisplayName("given 아무 요일 when 주 시작을 구하면 then 그 주 월요일")
  void weekStart() {
    // given / when / then
    assertThat(StudentCodiUsage.weekStart(LocalDate.of(2026, 12, 31))).isEqualTo(LocalDate.of(2026, 12, 28));
    assertThat(StudentCodiUsage.weekStart(LocalDate.of(2026, 12, 28))).isEqualTo(LocalDate.of(2026, 12, 28));
  }

  @Test
  @DisplayName("given 파일럿 끝 + 90일 when 지울 기준일을 구하면 then 그 전에는 지우지 않고 지난 뒤에는 90일 전")
  void purgeBefore() {
    // given
    LocalDate end = LocalDate.of(2027, 2, 28);
    // when / then
    assertThat(StudentCodiUsage.purgeBefore(end.plusDays(90), end, 90)).isEmpty();
    assertThat(StudentCodiUsage.purgeBefore(end.plusDays(91), end, 90)).contains(end.plusDays(1));
  }

  @Test
  @DisplayName("given 목록에 없는 기능·결과 when 기록하면 then 거절하고 DB에 쓰지 않는다")
  void rejectsUnknown() {
    // given / when / then
    assertThatThrownBy(() -> usage.record(StudentCodiUsage.Event.simple(1L, "a", 2, "대화원문", "OK", 1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> usage.record(StudentCodiUsage.Event.simple(1L, "a", 2, "CHIP_TODAY", "MAYBE", 1)))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(jdbc);
  }

  @Test
  @DisplayName("given 정상 기록 when 기록하면 then 원본 1줄 + 주간 집계 1줄")
  void recordsEventAndWeekly() {
    // given / when
    usage.record(StudentCodiUsage.Event.simple(1L, "a", 2, "CHIP_TODAY", "OK", 120));
    // then
    verify(jdbc, times(2)).update(anyString(), any(Object[].class));
  }

  @Test
  @DisplayName("given 토큰 수 when 비용을 계산하면 then 캐시 읽기는 입력의 1/10 단가로 밀리원")
  void cost() {
    // given
    var rates = StudentCodiSettings.defaults().light;
    // when
    long m = rates.milliwon(1_000_000, 0, 1_000_000);
    // then: 1500원 + 150원
    assertThat(m).isEqualTo(1_650_000);
  }

  @Test
  @DisplayName("오늘 성공한 답 비교와 일반 질문만 학생의 하루 AI 한도에 포함")
  void successfulComparisonsCountTowardDailyLimit() {
    var db = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
    try {
      var events = new JdbcTemplate(db);
      events.execute("""
          create table student_codi_events(
            anon_id varchar(40), created_at timestamp, outcome varchar(20), feature varchar(40)
          )
          """);
      var counter = new StudentCodiUsage(events, StudentCodiSettings.defaults());
      var start = KstTime.fromKst(counter.todayKst().atStartOfDay());
      String insert = "insert into student_codi_events(anon_id, created_at, outcome, feature) values (?,?,?,?)";
      events.update(insert, "a", Timestamp.valueOf(start), "OK", StudentCodiFeatures.COMPARE);
      events.update(insert, "a", Timestamp.valueOf(start), "OK", StudentCodiFeatures.TYPED);
      events.update(insert, "a", Timestamp.valueOf(start), "FAIL", StudentCodiFeatures.COMPARE);
      events.update(insert, "a", Timestamp.valueOf(start), "OK", StudentCodiFeatures.ASSISTANT_SEND);
      events.update(insert, "b", Timestamp.valueOf(start), "OK", StudentCodiFeatures.COMPARE);
      events.update(insert, "a", Timestamp.valueOf(start.minusSeconds(1)), "OK", StudentCodiFeatures.COMPARE);

      assertThat(counter.aiCallsToday("a")).isEqualTo(2);
    } finally {
      db.shutdown();
    }
  }

  @Test
  @DisplayName("given 아무 날 when 달 시작을 구하면 then 그 달 1일(한국 날짜 기준)")
  void monthStart() {
    // given / when / then
    assertThat(StudentCodiUsage.monthStart(LocalDate.of(2026, 12, 31))).isEqualTo(LocalDate.of(2026, 12, 1));
    assertThat(StudentCodiUsage.monthStart(LocalDate.of(2027, 1, 1))).isEqualTo(LocalDate.of(2027, 1, 1));
  }

  @Test
  @DisplayName("given 상한 30,000원 when 이번 달 합계가 상한 바로 아래·딱 상한이면 then 아래는 열리고 상한부터 막힌다")
  void budgetReachedAtCap() {
    // given
    LocalDate month = LocalDate.of(2026, 12, 1);
    // when
    var below = StudentCodiUsage.budget(month, 29_999_999, 30_000);
    var at = StudentCodiUsage.budget(month, 30_000_000, 30_000);
    // then
    assertThat(below.reached()).isFalse();
    assertThat(below.spentWon()).isEqualTo(30_000);
    assertThat(at.reached()).isTrue();
    assertThat(at.month()).isEqualTo("2026-12");
    assertThat(at.capWon()).isEqualTo(30_000);
  }

  @Test
  @DisplayName("given 비용이 있는 성공 기록 when 기록하면 then 원본·주간 집계에 더해 학원·월 합계에도 더한다")
  void recordsMonthlyCost() {
    // given
    var e = new StudentCodiUsage.Event(1L, "a", 2, "CHIP_TODAY", "OK", 120, 1000, 200, 0, 3_000);
    // when
    usage.record(e);
    // then
    verify(jdbc, times(3)).update(anyString(), any(Object[].class));
    verify(jdbc).update(org.mockito.ArgumentMatchers.contains("student_codi_usage_monthly"), any(Object[].class));
  }

  @Test
  @DisplayName("given 이번 달·지난달·다른 학원 합계 when 이번 달 예산을 보면 then 이 학원 이번 달 것만 세고 상한에 닿으면 막는다")
  void monthBudgetReadsThisAcademyThisMonth() {
    // given
    var db = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
    try {
      var t = new JdbcTemplate(db);
      t.execute("create table student_codi_usage_monthly(business_id bigint, month_start date, cost_milliwon_total bigint)");
      t.execute("create table student_codi_profiles(business_id bigint, consent_at timestamp)");
      var counter = new StudentCodiUsage(t, StudentCodiSettings.defaults());
      LocalDate month = StudentCodiUsage.monthStart(counter.todayKst());
      String insert = "insert into student_codi_usage_monthly values (?,?,?)";
      t.update(insert, 1L, java.sql.Date.valueOf(month), 12_345_000L);
      t.update(insert, 1L, java.sql.Date.valueOf(month.minusMonths(1)), 99_000_000L);
      t.update(insert, 2L, java.sql.Date.valueOf(month), 99_000_000L);
      // when
      var budget = counter.monthBudget(1L);
      // then
      assertThat(budget.spentWon()).isEqualTo(12_345);
      assertThat(budget.capWon()).isEqualTo(30_000);
      assertThat(counter.monthCapReached(1L)).isFalse();
      assertThat(counter.monthCapReached(2L)).isTrue();
      assertThat(counter.monthCapReached(3L)).isFalse();
    } finally {
      db.shutdown();
    }
  }

  @Test
  @DisplayName("given 학원 설정 상한과 학생 수 when 학원 월 상한을 구하면 then 「학생 1명 2만 원 × 학생 수」보다 작아지지 않는다")
  void academyCapGrowsWithStudents() {
    // given
    var settings = StudentCodiSettings.defaults(); // 학원 30,000원 · 학생 20,000원
    // when / then
    assertThat(StudentCodiUsage.academyCap(settings, 0)).isEqualTo(30_000);
    assertThat(StudentCodiUsage.academyCap(settings, 1)).isEqualTo(30_000);
    assertThat(StudentCodiUsage.academyCap(settings, 15)).isEqualTo(300_000);
    var stopped = new StudentCodiSettings(30, "2027-02-28", 90, 0, 150, 750, 1500, 7500, 4500, 22500, false, 700, 20000, "", "sol-model");
    assertThat(StudentCodiUsage.academyCap(stopped, 15)).isZero();
  }

  @Test
  @DisplayName("given 이 학생의 오늘·이번 달·다른 학생 비용 when 학생 비용을 보면 then 이 학생 것만 오늘·이번 달로 나눠 센다")
  void studentCostTodayAndMonth() {
    // given
    var db = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
    try {
      var t = new JdbcTemplate(db);
      t.execute("create table student_codi_events(anon_id varchar(40), created_at timestamp, cost_milliwon bigint)");
      var counter = new StudentCodiUsage(t, StudentCodiSettings.defaults());
      var today = KstTime.fromKst(counter.todayKst().atStartOfDay());
      var month = KstTime.fromKst(StudentCodiUsage.monthStart(counter.todayKst()).atStartOfDay());
      String insert = "insert into student_codi_events values (?,?,?)";
      t.update(insert, "a", Timestamp.valueOf(today), 50_000L);
      t.update(insert, "a", Timestamp.valueOf(month), 8_000L);
      t.update(insert, "a", Timestamp.valueOf(month.minusSeconds(1)), 999_000L);
      t.update(insert, "b", Timestamp.valueOf(today), 777_000L);
      // when
      long day = counter.costTodayMilliwon("a");
      long mon = counter.costMonthMilliwon("a");
      // then
      assertThat(day).isEqualTo(today.equals(month) ? 58_000L : 50_000L);
      assertThat(mon).isEqualTo(58_000L);
      assertThat(counter.costTodayMilliwon("x")).isZero();
    } finally {
      db.shutdown();
    }
  }
}
