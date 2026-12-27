package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsChatService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.ObjectProvider;

class AdmissionsFirstTest {
  private final AdmissionsChatService chat = mock(AdmissionsChatService.class);
  @SuppressWarnings("unchecked")
  private final ObjectProvider<AdmissionsChatService> provider = mock(ObjectProvider.class);
  private final AdmissionsFirst first = new AdmissionsFirst(provider);

  static AdmissionsChatService.Retrieval found(String message, String evidence, boolean none) {
    return new AdmissionsChatService.Retrieval(true, message, 2028, evidence, "", List.of(), "공식 근거와 의견을 나눈다", none);
  }

  @Test
  void givenAdmissionsQuestion_whenLooking_thenEvidenceGoesIntoTheTurn() {
    // given
    when(provider.getIfAvailable()).thenReturn(chat);
    String question = "유튜브 입시 전문가들은 정시 준비생이 내신을 어떻게 챙기라고 해?";
    when(chat.retrieve(question, null)).thenReturn(found(null, "정시에도 학생부를 본다 (EBSi, 2026-05-03)", false));
    // when
    String note = first.note(question);
    // then
    assertThat(note).contains("입시상담 DB 찾아본 결과", "정시에도 학생부를 본다", "EBS·유튜브", "공식 근거와 의견을 나눈다");
  }

  @Test
  void givenNothingFoundOrBroken_whenLooking_thenTheTurnIsUnchanged() {
    // given
    when(provider.getIfAvailable()).thenReturn(chat);
    when(chat.retrieve(any(), any())).thenReturn(found(null, "", true)).thenThrow(new IllegalStateException("down"));
    // when / then
    assertThat(first.note("정시 일정")).isEmpty();
    assertThat(first.note("정시 일정")).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"2028 대입 과목 선택", "내신 5등급제에서 2등급이면", "고교학점제 권장과목", "연세대 수능 최저", "생기부 어떻게 챙겨", "2027학년도 수능 언제야", "정시에 내신도 들어가?"})
  void givenAdmissionsWords_whenChecked_thenSearched(String question) {
    // given / when / then
    assertThat(AdmissionsFirst.topic(question)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"고1 내신 대비 문제 20개 만들어 줘", "오늘 누가 결석했어?", "유튜브 열어 줘", "이번 달 수강료 미납 누구야", "수시로 알려 줘"})
  void givenOtherWork_whenLooking_thenNothingIsSearched(String question) {
    // given / when / then
    assertThat(first.note(question)).isEmpty();
    verifyNoInteractions(provider);
  }
}
