package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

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
}
