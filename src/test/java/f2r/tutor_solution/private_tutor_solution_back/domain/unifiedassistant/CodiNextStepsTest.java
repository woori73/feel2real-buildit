package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

class CodiNextStepsTest {
  private final UnaryOperator<String> privacy = text -> text.replace("가명민수", "가○수");

  @Test
  void givenAnswerEndingWithOptions_whenSplitting_thenTextHidesBlockAndOptionsBecomeChips() {
    // given
    String reply = "세 가지를 정리했어요. 어느 것부터 할까요?\n[[다음: 수강료 청구서 만들어 줘 | 학부모 안내문 써 줘 | 장부 요약해 줘]]";
    // when
    var split = CodiNextSteps.split(reply, privacy);
    // then
    assertThat(split.text()).isEqualTo("세 가지를 정리했어요. 어느 것부터 할까요?");
    assertThat(split.suggestions()).containsExactly("수강료 청구서 만들어 줘", "학부모 안내문 써 줘", "장부 요약해 줘");
  }

  @Test
  void givenAnswerWithoutBlock_whenSplitting_thenTextUnchangedAndNoChips() {
    // given
    String reply = "오늘 수업은 두 개입니다.";
    // when
    var split = CodiNextSteps.split(reply, privacy);
    // then
    assertThat(split.text()).isEqualTo(reply);
    assertThat(split.suggestions()).isEmpty();
  }

  @Test
  void givenUnsafeOptions_whenCleaning_thenDropNamesMaskedNamesAbsenceFirstAndKeepThree() {
    // given
    var items = List.of("결석 학생 보기", "미납 안내 보내 줘", "가명민수 기록 보기", "김○수 기록 보기", "",
        "오늘 수업 정리해 줘", "오늘 수업 정리해 줘", "안내문 써 줘", "청구서 만들어 줘", "장부 요약해 줘");
    // when
    var kept = CodiNextSteps.clean(items, privacy);
    // then
    assertThat(kept).containsExactly("오늘 수업 정리해 줘", "안내문 써 줘", "청구서 만들어 줘");
  }

  @Test
  void givenTwoBlocks_whenSplitting_thenBothRemovedAndLastUsed() {
    // given
    String reply = "앞 [[다음: 하나 해 줘]] 본문\n[[다음: 둘 해 줘]]";
    // when
    var split = CodiNextSteps.split(reply, null);
    // then
    assertThat(split.text()).isEqualTo("앞  본문");
    assertThat(split.suggestions()).containsExactly("둘 해 줘");
  }

  @Test
  void givenAnswerAskingForBankAccount_whenFinishing_thenQuestionReplacedBySetupLink() {
    // given
    String reply = "청구서 초안을 만들려면\n받는 은행·계좌·예금주를 알려 주세요.";
    // when
    String visible = CodiNextSteps.withAccountSetup(reply, false);
    // then
    assertThat(visible).doesNotContain("알려 주세요")
        .contains(CodiNextSteps.ACCOUNT_SETUP_LINE)
        .endsWith(CodiNextSteps.ACCOUNT_SETUP_LINK);
  }

  @Test
  void givenMemberAppAskingForCreditorBank_whenFinishing_thenQuestionStaysAndNoAcademyWords() {
    // given
    String reply = "먼저 두 가지만 알려 주세요.\n1. 추심을 하는 은행이나 카드사 이름을 알려 주세요.";
    // when / then
    assertThat(CodiNextSteps.finished(reply, false, true)).isEqualTo(reply);
    assertThat(CodiNextSteps.finished(reply, true, false)).contains(CodiNextSteps.ACCOUNT_SETUP_LINE);
  }

  @Test
  void givenMissingAccountFromTool_whenFinishing_thenSetupLinkAddedOnce() {
    // given
    String reply = "수납 계좌가 아직 없어요. " + CodiNextSteps.ACCOUNT_SETUP_LINK;
    // when / then
    assertThat(CodiNextSteps.withAccountSetup("수납 계좌가 아직 없어요.", true)).endsWith(CodiNextSteps.ACCOUNT_SETUP_LINK);
    assertThat(CodiNextSteps.withAccountSetup(reply, true)).isEqualTo(reply);
    assertThat(CodiNextSteps.withAccountSetup("오늘 수업은 두 개입니다.", false)).isEqualTo("오늘 수업은 두 개입니다.");
  }

  @Test
  void givenSharedSystemPrompt_whenBothProvidersUseIt_thenItExplainsTheBlockAndLeavesAccountSafetyToTheServer() {
    // given / when
    String system = CodiMessages.system(CodiMessages.CLAUDE, false);
    // then: 추천 버튼 표시는 설명하고, 계좌 질문은 서버가 답을 마칠 때 설정 링크로 바꾼다(위 두 시험)
    assertThat(system).contains("[[다음:").doesNotContain("계좌번호·카드번호");
  }
}
