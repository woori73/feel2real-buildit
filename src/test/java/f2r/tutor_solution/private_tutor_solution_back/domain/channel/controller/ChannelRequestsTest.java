package f2r.tutor_solution.private_tutor_solution_back.domain.channel.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChannelRequestsTest {

  @Test
  @DisplayName("요일은 MON·월·monday, 채널은 YOUTUBE·인스타, 시각은 9:05도 받는다")
  void parsesMixedInputs() {
    // given
    Map<String, Object> body = Map.of("days", List.of("MON", "목", "friday"), "platforms", "유튜브,인스타",
        "time", "9:05", "format", "쇼츠", "lengthSec", "40", "topic", "가정법");

    // when
    var spec = ChannelRequests.spec(body);

    // then
    assertThat(spec.days()).containsExactlyInAnyOrder(DayOfWeek.MONDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
    assertThat(spec.platforms()).containsExactlyInAnyOrder(ChannelPlatform.YOUTUBE, ChannelPlatform.INSTAGRAM);
    assertThat(spec.time()).isEqualTo(LocalTime.of(9, 5));
    assertThat(spec.format()).isEqualTo(ChannelSchedule.Format.SHORTS);
    assertThat(spec.lengthSec()).isEqualTo(40);
  }

  @Test
  @DisplayName("모르는 요일·시각 형식은 이유와 함께 거절한다")
  void rejectsBadValues() {
    // given
    Map<String, Object> badDay = Map.of("days", List.of("XYZ"));
    Map<String, Object> badTime = Map.of("days", List.of("MON"), "time", "저녁");

    // when / then
    assertThatThrownBy(() -> ChannelRequests.spec(badDay)).hasMessageContaining("요일");
    assertThatThrownBy(() -> ChannelRequests.spec(badTime)).hasMessageContaining("HH:mm");
  }

  @Test
  @DisplayName("수정 본문에 예약 값이 없으면 patch는 null(켜기/끄기만)")
  void patchNullWhenOnlyToggles() {
    // given
    Map<String, Object> body = Map.of("autoPublish", true);

    // when
    var patch = ChannelRequests.patch(body);

    // then
    assertThat(patch).isNull();
    assertThat(ChannelRequests.bool(body, "autoPublish")).isTrue();
  }
}
