package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChannelCommandParserTest {

  @Test
  @DisplayName("「매주 월·목에 인강 쇼츠 올려 줘」 → 월·목, 쇼츠, 두 채널, 기본 시각·주제는 assumed에 적는다")
  void parsesDemoCommand() {
    // given
    String text = "매주 월·목에 인강 쇼츠 올려 줘";

    // when
    ChannelCommandParser.Draft d = ChannelCommandParser.parse(text);

    // then
    assertThat(d.days()).containsExactlyInAnyOrder(DayOfWeek.MONDAY, DayOfWeek.THURSDAY);
    assertThat(d.format()).isEqualTo(ChannelSchedule.Format.SHORTS);
    assertThat(d.platforms()).isEqualTo(EnumSet.allOf(ChannelPlatform.class));
    assertThat(d.time()).isEqualTo(ChannelCommandParser.DEFAULT_TIME);
    assertThat(d.topic()).isEqualTo(ChannelCommandParser.DEFAULT_TOPIC);
    assertThat(d.assumed()).hasSize(3);
    assertThat(d.autoPublishAsked()).isFalse();
  }

  @Test
  @DisplayName("채널·시각·주제를 말하면 그대로 쓴다(저녁 7시 반 → 19:30, 유튜브만)")
  void parsesExplicitValues() {
    // given
    String text = "매주 화요일과 금요일 저녁 7시 반에 유튜브에만 「관계대명사」 쇼츠 올려 줘";

    // when
    ChannelCommandParser.Draft d = ChannelCommandParser.parse(text);

    // then
    assertThat(d.days()).containsExactlyInAnyOrder(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY);
    assertThat(d.time()).isEqualTo(LocalTime.of(19, 30));
    assertThat(d.platforms()).containsExactly(ChannelPlatform.YOUTUBE);
    assertThat(d.topic()).isEqualTo("관계대명사");
    assertThat(d.assumed()).isEmpty();
  }

  @Test
  @DisplayName("평일·매일, 주제 접미어(「~ 주제로」), 인스타 릴스, 자동 발행 요청을 알아듣는다")
  void parsesRangesAndSuffixTopic() {
    // given
    String weekdays = "평일 오후 5시에 중2 수동태 주제로 인스타 릴스 바로 올려 줘";
    String daily = "매일 인강 올려 줘";

    // when
    ChannelCommandParser.Draft a = ChannelCommandParser.parse(weekdays);
    ChannelCommandParser.Draft b = ChannelCommandParser.parse(daily);

    // then
    assertThat(a.days()).isEqualTo(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
    assertThat(a.time()).isEqualTo(LocalTime.of(17, 0));
    assertThat(a.platforms()).containsExactly(ChannelPlatform.INSTAGRAM);
    assertThat(a.topic()).isEqualTo("중2 수동태");
    assertThat(a.autoPublishAsked()).isTrue();
    assertThat(b.days()).hasSize(7);
    assertThat(b.format()).isEqualTo(ChannelSchedule.Format.LECTURE);
  }

  @Test
  @DisplayName("「수업」「일주일」 같은 낱말의 글자를 요일로 오해하지 않는다")
  void ignoresDayLikeSyllables() {
    // given
    String text = "일주일에 한 번 수업 내용으로 쇼츠 올려 줘";

    // when
    ChannelCommandParser.Draft d = ChannelCommandParser.parse(text);

    // then — 요일을 못 찾아 기본(월·목)으로 정하고 알린다
    assertThat(d.days()).containsExactlyInAnyOrder(DayOfWeek.MONDAY, DayOfWeek.THURSDAY);
    assertThat(d.assumed()).anyMatch(s -> s.contains("요일"));
  }

  @Test
  @DisplayName("빈 말은 거절한다")
  void rejectsBlank() {
    // given
    String text = "  ";

    // when / then
    assertThatThrownBy(() -> ChannelCommandParser.parse(text)).isInstanceOf(IllegalArgumentException.class);
  }
}
