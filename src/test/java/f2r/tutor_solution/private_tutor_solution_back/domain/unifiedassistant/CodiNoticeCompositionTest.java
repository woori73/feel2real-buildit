package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CodiNoticeCompositionTest {
  @Test void givenCompletedJson_whenParse_thenOnlyUnsavedNoticeContent() {
    // given / when
    var notice = ClaudeCodiChatEngine.parseNotice("{\"title\":\"휴원 안내\",\"body\":\"금요일은 휴원합니다.\"}");
    // then
    assertThat(notice.title()).isEqualTo("휴원 안내");
    assertThat(notice.body()).isEqualTo("금요일은 휴원합니다.");
  }

  @Test void givenMalformedIncompleteOrOversizedOutput_whenParse_thenRejectInsteadOfSavingOrTruncating() {
    // given
    var invalid = java.util.List.of("not json", "{}", "{\"title\":\"제목\",\"body\":123}",
        "{\"title\":\"제목\",\"body\":\"(광고) 홍보합니다.\"}",
        "{\"title\":\"제목\",\"body\":\"안내\"} {\"title\":\"추가\"}",
        "{\"title\":\"제목\",\"body\":\"" + "가".repeat(201) + "\"}");
    // when / then
    invalid.forEach(text -> assertThatThrownBy(() -> ClaudeCodiChatEngine.parseNotice(text)).isInstanceOf(RuntimeException.class));
  }
}
