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
}
