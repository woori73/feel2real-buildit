package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StudentCodiReportTest {
  @Test
  @DisplayName("given 같은 날 여러 번·다른 날 사용 when 사용한 날을 세면 then 학생별 날짜 수")
  void activeDays() {
    // given
    var t = LocalDateTime.of(2026, 12, 28, 3, 0);
    var rows = List.of(new StudentCodiReport.Activity("a", t, "BUTTON"), new StudentCodiReport.Activity("a", t.plusHours(1), "PHOTO"),
        new StudentCodiReport.Activity("a", t.plusDays(1), "TYPED"), new StudentCodiReport.Activity("b", t, "BUTTON"));
    // when
    var days = StudentCodiReport.activeDays(rows);
    // then
    assertThat(days).containsEntry("a", 2).containsEntry("b", 1);
  }

  @Test
  @DisplayName("given 값 목록 when 중앙값을 구하면 then 홀수는 가운데, 짝수는 평균, 없으면 없음")
  void median() {
    // given / when / then
    assertThat(StudentCodiReport.median(List.of(9L, 1L, 5L))).isEqualTo(5);
    assertThat(StudentCodiReport.median(List.of(1L, 2L, 3L, 10L))).isEqualTo(2);
    assertThat(StudentCodiReport.median(List.of())).isNull();
  }

  @Test
  @DisplayName("given 두 학생이 연 화면·물은 것·막힌 것 when 하루 숫자를 내면 then 학생 수와 답 비율, 막힌 기능이 나오고 학생 구분 값은 없다")
  void dailyNumbers() {
    // given
    var rows = List.of(new StudentCodiReport.Use("anon-a", "HOME", "OK"),
        new StudentCodiReport.Use("anon-a", StudentCodiFeatures.TYPED, "OK"),
        new StudentCodiReport.Use("anon-a", StudentCodiFeatures.ROOM, "OK"),
        new StudentCodiReport.Use("anon-b", "HOME", "OK"),
        new StudentCodiReport.Use("anon-b", StudentCodiFeatures.PHOTO, "FAIL"),
        new StudentCodiReport.Use("anon-c", "HOME", "OK"),
        new StudentCodiReport.Use("anon-b", StudentCodiFeatures.PHOTO, "ABANDON"));
    // when
    var n = StudentCodiReport.dailyNumbers(rows);
    // then
    assertThat(n).containsEntry("visitedStudents", 3).containsEntry("askedStudents", 2).containsEntry("answeredStudents", 1)
        .containsEntry("questions", 4).containsEntry("answers", 2).containsEntry("answerPct", 50);
    assertThat(n.get("features").toString()).contains("모르는 문제 찍기, ok=0, failed=1, abandoned=1");
    assertThat(n.toString()).doesNotContain("anon-");
  }

  @Test
  @DisplayName("given 기록이 없는 날 when 하루 숫자를 내면 then 0명이고 비율은 비워 둔다")
  void dailyNumbersEmpty() {
    // given / when
    var n = StudentCodiReport.dailyNumbers(List.of());
    // then
    assertThat(n).containsEntry("visitedStudents", 0).containsEntry("answerPct", null);
  }

  @Test
  @DisplayName("given 한국 날짜 하루 when 조회하면 then 그날 0시부터 24시까지만, 연습 학생을 빼고 읽는다")
  void dailyRange() {
    // given
    var jdbc = org.mockito.Mockito.mock(org.springframework.jdbc.core.JdbcTemplate.class);
    var report = new StudentCodiReport(jdbc, null, null, 50);
    // when
    var out = report.daily(1L, java.time.LocalDate.of(2026, 12, 26));
    // then
    assertThat(out).containsEntry("date", "2026-12-26").containsEntry("teacherMessages", 0);
    var from = java.sql.Timestamp.valueOf(f2r.tutor_solution.private_tutor_solution_back.config.KstTime
        .fromKst(LocalDateTime.of(2026, 12, 26, 0, 0)));
    var to = java.sql.Timestamp.valueOf(f2r.tutor_solution.private_tutor_solution_back.config.KstTime
        .fromKst(LocalDateTime.of(2026, 12, 27, 0, 0)));
    org.mockito.Mockito.verify(jdbc).query(org.mockito.ArgumentMatchers.contains("not in"),
        org.mockito.ArgumentMatchers.<org.springframework.jdbc.core.RowMapper<Object>>any(),
        org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.eq(from), org.mockito.ArgumentMatchers.eq(to),
        org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.eq(50L));
  }
}
