package f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NewstartKeywordsTest {
  @Test void givenSpokenQuestion_whenExtracting_thenOnlyCoreWordsRemain() {
    // given / when / then
    assertThat(NewstartKnowledgeRetrievalService.extractKeywords("지역공제와 생계비 공제를 둘 다 받을 수 있나요"))
        .containsExactly("지역공제", "생계비", "공제");
    assertThat(NewstartKnowledgeRetrievalService.extractKeywords("상가 결과 부실차주")).containsExactly("상가", "결과", "부실차주");
    assertThat(NewstartKnowledgeRetrievalService.extractKeywords("새출발기금 원금 감면되나요")).containsExactly("원금", "감면");
    assertThat(NewstartKnowledgeRetrievalService.extractKeywords("압류가 풀릴까요? 알려줘")).contains("압류").doesNotContain("알려줘");
  }

  @Test void givenOnlyCommonWords_whenExtracting_thenOriginalWordsAreKept() {
    // given / when / then
    assertThat(NewstartKnowledgeRetrievalService.extractKeywords("어떻게 되나요")).containsExactly("어떻게", "되나요");
    assertThat(NewstartKnowledgeRetrievalService.extractKeywords(null)).isEmpty();
  }
}
