package f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.dto.NewstartKnowledgeItemResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeItemRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

/** 순위를 DB에서 매기는 질의를 진짜 MySQL로 확인한다(가짜 저장소로는 질의가 돌지 않는다). */
@SpringBootTest
@Transactional
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
class NewstartKnowledgeSearchMySqlTest {
  @Autowired NewstartKnowledgeItemRepository repository;
  @Autowired NewstartKnowledgeRetrievalService service;

  private long save(String title, String content, NewstartKnowledgeItem.KnowledgeStatus status) {
    return repository.saveAndFlush(NewstartKnowledgeItem.builder().sourceType(NewstartKnowledgeItem.SourceType.CASE)
        .category("새출발기금 신청").title(title).summary("요약").content(content).tags("").authority("시험")
        .sourceDate(LocalDate.of(2025, 1, 5)).status(status).confidence("LOW").version(1).build()).getKnowledgeId();
  }

  @Test
  void givenManyNewerCommonItems_whenAskingRareWord_thenOldRareCaseComesFirst() {
    // given: 먼저 넣은 휴폐업 사례 뒤로 「신청」만 있는 새 글이 후보 한도(limit 5 → 100건)보다 많이 쌓였다
    long rare = save("[사례] 큐브폐업을 해야 하는지", "큐브폐업 문의", NewstartKnowledgeItem.KnowledgeStatus.ACTIVE);
    long review = save("[사례] 큐브폐업 검수 전", "큐브폐업", NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
    for (int i = 0; i < 120; i++) save("[사례] 부실차주 신청 순서 " + i, "신청 방법", NewstartKnowledgeItem.KnowledgeStatus.ACTIVE);

    // when
    var found = service.retrieveForQuestion("큐브폐업했는데 신청할 수 있나요", 5);

    // then
    assertThat(found).hasSize(5);
    assertThat(found).extracting(NewstartKnowledgeItemResponse::getKnowledgeId).startsWith(rare).doesNotContain(review);
  }

  private long official(String title, String content) {
    return repository.saveAndFlush(NewstartKnowledgeItem.builder().sourceType(NewstartKnowledgeItem.SourceType.OFFICIAL_CURRENT)
        .category("공식").title(title).summary("요약").content(content).tags("").authority("시험")
        .sourceDate(LocalDate.of(2026, 9, 30)).status(NewstartKnowledgeItem.KnowledgeStatus.ACTIVE).confidence("HIGH").version(1).build()).getKnowledgeId();
  }

  @Test
  void givenManyItemsOfOneProgram_whenComparingTwoPrograms_thenBothProgramsAreInTheResult() {
    // given: 부실우려차주 자료가 결과 여덟 자리를 채우고도 남는다
    for (int i = 0; i < 12; i++) official("[공식] [부실우려차주 안내 " + i + "]", "부실우려차주는 연체 89일 이하");
    long defaulter = official("[공식] 정의 — 부실차주(3개월 이상 연체)", "원금 조정 0~80%");

    // when
    var found = service.retrieveForQuestion("부실차주와 부실우려차주는 무엇이 다른가요?", 8);

    // then
    assertThat(found).hasSize(8);
    assertThat(found).extracting(NewstartKnowledgeItemResponse::getKnowledgeId).doesNotHaveDuplicates();
    assertThat(found.subList(0, 4)).extracting(NewstartKnowledgeItemResponse::getTitle)
        .anyMatch(t -> t.contains("부실차주")).anyMatch(t -> t.contains("부실우려차주"));
    assertThat(service.retrieveForQuestion("연체 100일이면 원금을 얼마나 감면받나요", 8).subList(0, 2))
        .extracting(NewstartKnowledgeItemResponse::getTitle).allMatch(t -> t.contains("부실차주"));
    assertThat(defaulter).isPositive();
  }
}
