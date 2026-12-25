package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.dto.NewstartKnowledgeItemResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service.NewstartKnowledgeRetrievalService;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class JipijigiFirstTest {
  private final NewstartKnowledgeRetrievalService retrieval = mock(NewstartKnowledgeRetrievalService.class);
  private final JipijigiFirst first = new JipijigiFirst(retrieval);

  @Test void givenDebtQuestion_whenLooking_thenMaterialGoesInAndServerListsWhatItRead() {
    // given
    var rule = NewstartKnowledgeItemResponse.builder().title("지역공제 하나만 적용").sourceType("CASE").status("ACTIVE")
        .sourceDate(LocalDate.of(2026, 10, 8)).content("상담 25번 회원은 생계비 공제로 1,384만원을 받았다").build();
    when(retrieval.retrieveForQuestion("지역공제와 생계비 공제 둘 다 되나요", 105))
        .thenReturn(List.of(McpNewstartToolsTest.consult(), rule));
    // when
    var found = first.look("지역공제와 생계비 공제 둘 다 되나요", "");
    // then
    assertThat(found.note()).contains("지역공제 하나만 적용 (2026-10-08)", "한 회원은", "1,384만원", McpNewstartTools.ANSWER_RULE)
        .doesNotContain("상담 31번", "상담 25번");
    assertThat(found.footer()).isEqualTo("\n\n지피지기에서 찾아본 자료\n- 지역공제 하나만 적용 (2026-10-08)");
  }

  @Test void givenEverydayTask_whenLooking_thenNothingIsSearched() {
    // given / when
    var found = first.look("오늘 할 일 정리해 줘", "감면율이 궁금해요");
    // then
    assertThat(found).isEqualTo(JipijigiFirst.Found.NONE);
    verifyNoInteractions(retrieval);
  }

  @Test void givenShortFollowUp_whenLooking_thenPreviousQuestionIsUsedToo() {
    // given / when / then
    assertThat(JipijigiFirst.query("그럼 배우자는요?", "재산 공제가 궁금해요")).isEqualTo("재산 공제가 궁금해요 그럼 배우자는요?");
    assertThat(JipijigiFirst.query("그럼 배우자는요?", "날씨 알려 줘")).isEmpty();
    assertThat(JipijigiFirst.query("그럼 담보대출은요?", "개인회생 중입니다")).isEqualTo("개인회생 중입니다 그럼 담보대출은요?");
    assertThat(McpNewstartTools.memberText("상담 12 번 회원, 상담 3번 받았습니다")).isEqualTo("한 회원, 상담 3번 받았습니다");
  }

  @Test void givenNoMatchOrBrokenDatabase_whenLooking_thenMemberIsToldItIsGeneralKnowledge() {
    // given
    when(retrieval.retrieveForQuestion(any(), anyInt())).thenReturn(List.of()).thenThrow(new IllegalStateException("down"));
    // when
    var none = first.look("연체 기록", "");
    var broken = first.look("연체 기록", "");
    // then
    assertThat(none.footer()).contains("찾지 못했습니다", "일반 지식");
    assertThat(broken.footer()).contains("열지 못해", "일반 지식");
  }

  @Test void givenAskedFromMemberApp_whenLooking_thenAlwaysSearchedWithoutTheMark() {
    // given: 채무 낱말이 없는 질문도 「지피지기에게 묻기」로 보냈으면 찾는다
    // when / then
    assertThat(JipijigiFirst.query("지피지기: 가게를 접고 싶은데 뭐부터 하죠?", "")).isEqualTo("가게를 접고 싶은데 뭐부터 하죠?");
    assertThat(JipijigiFirst.query("그럼 배우자는요?", "지피지기: 가게를 접고 싶어요")).isEqualTo("가게를 접고 싶어요 그럼 배우자는요?");
    assertThat(JipijigiFirst.query("금감원에 민원 넣으려고요", "")).isEqualTo("금감원에 민원 넣으려고요");
  }
}
