package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class McpNewstartLabelsTest {

  @ParameterizedTest
  @EnumSource(NewstartKnowledgeItem.SourceType.class)
  @DisplayName("given 모든 근거 종류 when 한글로 바꾸기 then 영문 표시가 남지 않는다")
  void everySourceTypeHasKoreanLabel(NewstartKnowledgeItem.SourceType type) {
    // given
    String code = type.name();
    // when
    String label = McpNewstartLabels.source(code);
    // then
    assertThat(label).isNotBlank().doesNotContainPattern("[A-Za-z]");
  }

  @Test
  @DisplayName("given 대소문자가 섞인 신뢰도 when 한글로 바꾸기 then 같은 말이 되고 모르는 값·빈 값은 그대로다")
  void confidenceLabels() {
    // given
    String lower = "high";
    String upper = "MEDIUM";
    // when / then
    assertThat(McpNewstartLabels.confidence(lower)).isEqualTo("높음");
    assertThat(McpNewstartLabels.confidence(upper)).isEqualTo("보통");
    assertThat(McpNewstartLabels.confidence("새 값")).isEqualTo("새 값");
    assertThat(McpNewstartLabels.confidence(null)).isNull();
  }

  @Test
  @DisplayName("given 표시가 섞인 요약 when 한글로 바꾸기 then 아는 표시만 바뀌고 나머지 글은 그대로다")
  void textReplacesOnlyKnownCodes() {
    // given
    String raw = "공식확인 전(NOT_CHECKED) · SECURED_DEBT/MORTGAGE_HOUSE · KB시세 · NEW_CODE";
    // when
    String text = McpNewstartLabels.text(raw);
    // then
    assertThat(text).isEqualTo("공식확인 전(확인 전) · 담보 채무/주택 담보 · KB시세 · NEW_CODE");
    assertThat(McpNewstartLabels.text(null)).isNull();
  }
}
