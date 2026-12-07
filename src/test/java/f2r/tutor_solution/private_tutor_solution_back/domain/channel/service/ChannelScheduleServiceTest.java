package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelScheduleRepository;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChannelScheduleServiceTest {

  ChannelScheduleRepository repo = mock(ChannelScheduleRepository.class);
  ChannelScheduleService service = new ChannelScheduleService(repo, new ChannelProperties());

  ChannelScheduleService.Spec spec() {
    return new ChannelScheduleService.Spec("관계대명사", EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), LocalTime.of(18, 0),
        EnumSet.allOf(ChannelPlatform.class), ChannelSchedule.Format.SHORTS, null);
  }

  @Test
  @DisplayName("초안은 저장하지 않고 요약·confirmToken만, 같은 값+토큰이면 저장(자동 발행 꺼짐·켜짐 상태)")
  void draftThenCreate() {
    // given
    when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
    Map<String, Object> draft = service.draft(7L, spec());

    // when
    ChannelSchedule saved = service.create(7L, spec(), (String) draft.get("confirmToken"));

    // then
    assertThat(draft.get("needsConfirm")).isEqualTo(true);
    assertThat(String.valueOf(draft.get("summary"))).contains("매주 월·목", "유튜브·인스타그램", "검토 후 발행");
    assertThat(saved.isAutoPublish()).isFalse();
    assertThat(saved.isEnabled()).isTrue();
    assertThat(saved.getLengthSec()).isEqualTo(50);
    assertThat(saved.daySet()).containsExactlyInAnyOrder(DayOfWeek.MONDAY, DayOfWeek.THURSDAY);
  }

  @Test
  @DisplayName("확인한 뒤 값이 바뀌거나 다른 원장의 토큰이면 저장하지 않는다")
  void rejectsMismatchedToken() {
    // given
    String token = (String) service.draft(7L, spec()).get("confirmToken");
    var changed = new ChannelScheduleService.Spec("가정법", spec().days(), spec().time(), spec().platforms(), spec().format(), null);

    // when / then
    assertThatThrownBy(() -> service.create(7L, changed, token)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> service.create(8L, spec(), token)).isInstanceOf(IllegalStateException.class);
    verify(repo, never()).save(any());
  }

  @Test
  @DisplayName("말 한마디 초안에는 정하지 않은 값(assumed)과 자동 발행 안내가 붙는다")
  void draftFromText() {
    // given
    String text = "매주 월·목에 인강 쇼츠 바로 올려 줘";

    // when
    Map<String, Object> out = service.draftFromText(7L, text);

    // then
    assertThat((List<?>) out.get("assumed")).isNotEmpty();
    assertThat(out).containsKey("autoPublishNote");
  }

  @Test
  @DisplayName("쇼츠는 60초를 넘을 수 없고, 과장 주제는 거절한다")
  void validatesLengthAndTopic() {
    // given
    var tooLong = new ChannelScheduleService.Spec("관계대명사", spec().days(), null, null, ChannelSchedule.Format.SHORTS, 90);
    var hype = new ChannelScheduleService.Spec("무조건 1등 비법", spec().days(), null, null, null, null);

    // when / then
    assertThatThrownBy(() -> service.draft(7L, tooLong)).hasMessageContaining("60");
    assertThatThrownBy(() -> service.draft(7L, hype)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("자동 발행 토글은 주인만 바꾸고, 다른 원장의 예약은 없는 것처럼 다룬다")
  void updateToggleOwnerOnly() {
    // given
    ChannelSchedule s = ChannelTestData.schedule(3);
    when(repo.findById(3L)).thenReturn(Optional.of(s));
    when(repo.save(any())).thenAnswer(i -> i.getArgument(0));

    // when
    ChannelSchedule updated = service.update(ChannelTestData.OWNER, 3L, false, true, null);

    // then
    assertThat(updated.isAutoPublish()).isTrue();
    assertThat(updated.isEnabled()).isFalse();
    assertThatThrownBy(() -> service.update(99L, 3L, true, null, null)).hasMessageContaining("찾을 수 없습니다");
    assertThatThrownBy(() -> service.delete(99L, 3L)).isInstanceOf(IllegalArgumentException.class);
  }
}
