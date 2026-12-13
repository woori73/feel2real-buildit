package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CodiConversationDaysTest {
  @Test
  void givenTurnsAcrossKoreanMidnight_whenGrouping_thenNewestDayFirstWithFirstQuestionTitle() {
    // given: 2026-12-09 14:59Z = 한국 12-09 23:59, 15:00Z = 한국 12-10 00:00
    var rows = List.of(
        new CodiConversationDays.Row(Instant.parse("2026-12-09T05:00:00Z"), "승인"),
        new CodiConversationDays.Row(Instant.parse("2026-12-09T05:01:00Z"), "오늘 출결 보여 줘"),
        new CodiConversationDays.Row(Instant.parse("2026-12-09T14:59:00Z"), "내일 휴강 안내문"),
        new CodiConversationDays.Row(Instant.parse("2026-12-09T15:00:00Z"), ""));
    // when
    var days = CodiConversationDays.group(rows);
    // then
    assertThat(days).containsExactly(
        new CodiConversationDays.Day("2026-12-10", "승인·첨부 대화", 1),
        new CodiConversationDays.Day("2026-12-09", "오늘 출결 보여 줘", 3));
  }

  @Test
  void givenNewChatOnTheSameDay_whenGrouping_thenEachConversationIsItsOwnRowNewestFirstAndCurrentMarked() {
    // given: 예전 대화(room)에서 이틀, 12-10 오후에 「새 대화」(chat)
    var rows = List.of(
        new CodiConversationDays.Row(Instant.parse("2026-12-09T05:00:00Z"), "어제 출결", "room"),
        new CodiConversationDays.Row(Instant.parse("2026-12-10T01:00:00Z"), "아침 안내문", "room"),
        new CodiConversationDays.Row(Instant.parse("2026-12-10T06:00:00Z"), "오후 새 일", "chat"),
        new CodiConversationDays.Row(Instant.parse("2026-12-10T06:05:00Z"), "승인", "chat"));
    // when
    var days = CodiConversationDays.group(rows, "chat");
    // then
    assertThat(days).containsExactly(
        new CodiConversationDays.Day("2026-12-10", "오후 새 일", 2, "chat", true),
        new CodiConversationDays.Day("2026-12-10", "아침 안내문", 1, "room", false),
        new CodiConversationDays.Day("2026-12-09", "어제 출결", 1, "room", false));
  }

  @Test
  void givenLongQuestionWithPhone_whenTitling_thenMaskedAndShortened() {
    // given
    String question = "010-1234-5678 번호로 연락 온 학부모 상담 내용을 정리해서 다음 주 일정까지 잡아 줘";
    // when
    String title = CodiConversationDays.title(List.of(new CodiConversationDays.Row(Instant.EPOCH, question)));
    // then
    assertThat(title).doesNotContain("1234").endsWith("…");
    assertThat(title.codePointCount(0, title.length())).isEqualTo(CodiConversationDays.TITLE_LIMIT + 1);
  }

  @Test
  void givenKoreanDay_whenRanging_thenCoverExactlyThatDay() {
    // given / when
    var range = CodiConversationDays.range(LocalDate.parse("2026-12-10"));
    // then
    assertThat(range.from()).isEqualTo(Instant.parse("2026-12-09T15:00:00Z"));
    assertThat(range.until()).isEqualTo(Instant.parse("2026-12-10T15:00:00Z"));
  }
}
