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

  @Test void givenProgramNamesOrOverdueDays_whenReadingQuestion_thenEveryProgramIsFound() {
    // given / when / then
    assertThat(NewstartKnowledgeRetrievalService.programs("부실차주와 부실우려차주는 무엇이 다른가요?")).containsExactly("부실차주", "부실우려");
    assertThat(NewstartKnowledgeRetrievalService.programs("연체 100일이면 원금을 얼마나 감면받을 수 있나요?")).containsExactly("부실차주");
    assertThat(NewstartKnowledgeRetrievalService.programs("3개월째 연체 중이에요")).containsExactly("부실차주");
    assertThat(NewstartKnowledgeRetrievalService.programs("연체한 지 40일 됐어요")).containsExactly("부실우려");
    assertThat(NewstartKnowledgeRetrievalService.programs("재산은 어디까지 공제되나요?")).isEmpty();
  }

  @Test void givenQuestionAboutOtherPeoplesResults_whenReadingQuestion_thenOfficialItemsAreNotPutFirst() {
    // given / when / then
    assertThat(NewstartKnowledgeRetrievalService.programs("상가 결과 부실차주")).isEmpty();
  }

  @Test void givenReceivingVerb_whenExtracting_thenOnlyTheNounRemains() {
    // given / when / then
    assertThat(NewstartKnowledgeRetrievalService.extractKeywords("원금을 얼마나 감면받을 수 있나요")).containsExactly("원금", "감면");
  }
}
