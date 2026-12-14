package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class PhoneHowToTest {
  static List<JsonNode> apps(String... packages) {
    var json = new StringBuilder("[");
    for (int i = 0; i < packages.length; i++) json.append(i > 0 ? "," : "").append("{\"packageName\":\"").append(packages[i]).append("\"}");
    var list = new java.util.ArrayList<JsonNode>();
    PortalProtocol.JSON.readTree(json.append("]").toString()).forEach(list::add);
    return list;
  }

  @Test
  void givenInstalledApps_whenChoosingAssistant_thenMakerAssistantFirstThenOsAssistantThenSearchApp() {
    // given
    var samsung = apps("com.google.android.googlequicksearchbox", "com.samsung.android.bixby.agent", "com.kakao.talk");
    var pixel = apps("com.google.android.googlequicksearchbox", "com.google.android.apps.bard");
    var none = apps("com.kakao.talk");
    // when / then
    assertThat(PhoneHowTo.assistant(samsung)).isEqualTo("com.samsung.android.bixby.agent");
    assertThat(PhoneHowTo.assistant(pixel)).isEqualTo("com.google.android.apps.bard");
    assertThat(PhoneHowTo.assistant(none)).isNull();
    assertThat(PhoneHowTo.source("com.samsung.android.bixby.agent")).isEqualTo("bixby");
    assertThat(PhoneHowTo.sourceName("bixby")).isEqualTo("빅스비");
  }

  @Test
  void givenStateWithAndWithoutModel_whenMakingDeviceKey_thenModelElseAssistantFamily() {
    // given
    JsonNode withModel = PortalProtocol.JSON.readTree("{\"device_context\":{\"model\":\"SM-F956N\"}}");
    JsonNode without = PortalProtocol.JSON.readTree(state("홈"));
    // when / then
    assertThat(PhoneHowTo.deviceKey(withModel, "com.samsung.android.bixby.agent")).isEqualTo("model:SM-F956N");
    assertThat(PhoneHowTo.deviceKey(without, "com.samsung.android.bixby.agent")).isEqualTo("family:samsung");
    assertThat(PhoneHowTo.deviceKey(without, "com.google.android.apps.bard")).isEqualTo("family:google");
    assertThat(PhoneHowTo.deviceKey(without, null)).isEqualTo("family:android");
  }

  @Test
  void givenDifferentWordingsOfSameFeature_whenMakingFeatureKey_thenSameKey() {
    // given / when
    String byFeature = PhoneHowTo.featureKey("화면 녹화 시작", "아무 질문");
    String byQuestion = PhoneHowTo.featureKey(null, "이 휴대폰에서 화면 녹화 시작하는 방법 알려 줘");
    String spaced = PhoneHowTo.featureKey(" 화면녹화  시작! ", null);
    // then
    assertThat(byFeature).isEqualTo("화면녹화시작").isEqualTo(spaced);
    assertThat(byQuestion).startsWith("화면녹화시작");
    assertThat(PhoneHowTo.featureKey("x".repeat(300), null)).hasSize(100);
  }

  @Test
  void givenVoiceScreenButtons_whenLookingForKeyboardButton_thenOnlyTextInputSwitchMatches() {
    // given
    var screen = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.samsung.android.bixby.agent", "Bixby",
        node("android.widget.ImageButton", "", "", "com.samsung.android.bixby.agent:id/keyboard_button", 2000, true, false, false),
        button("설정", 300), node("android.widget.ImageButton", "키보드", "", "", 2100, true, false, false),
        text("키보드", 400))));
    // when / then
    assertThat(PhoneHowTo.keyboardButton(screen.node(1))).isTrue(); // resourceId
    assertThat(PhoneHowTo.keyboardButton(screen.node(2))).isFalse();
    assertThat(PhoneHowTo.keyboardButton(screen.node(3))).isTrue(); // 글
    assertThat(PhoneHowTo.keyboardButton(screen.node(4))).isFalse(); // 누를 수 없는 글
  }

  @Test
  void givenAssistantScreenLines_whenPickingAnswer_thenLinesAfterLastQuestionWithoutChromeInputOrLoading() {
    // given: 지난 대화(같은 질문)도 화면에 남아 있다
    String question = "화면 녹화 시작하는 방법 알려 줘";
    var lines = List.of("[버튼] 메뉴", question, "옛 답", question, "잠시만 기다려 주세요", "빠른 설정창을 내려요.",
        "[버튼] 화면 녹화 열기", "[입력칸] (무엇이든 물어보세요)");
    // when
    var answer = PhoneHowTo.answerLines(lines, question, Set.of("[버튼] 메뉴"));
    // then
    assertThat(answer).containsExactly("빠른 설정창을 내려요.", "[버튼] 화면 녹화 열기");
  }

  @Test
  void givenAnswerShapes_whenSplittingSteps_thenNumberedInlineAndArrowStepsAreFound() {
    // given / when / then: 줄마다 번호
    assertThat(PhoneHowTo.steps("방법이에요.\n1. 빠른 설정창을 내려요.\n2) 화면 녹화를 눌러요.\n③ 녹화 시작"))
        .containsExactly("빠른 설정창을 내려요.", "화면 녹화를 눌러요.", "녹화 시작");
    // 한 줄 안 번호
    assertThat(PhoneHowTo.steps("1. 빠른 설정창 열기 2. 화면 녹화 누르기 3. 녹화 시작"))
        .containsExactly("빠른 설정창 열기", "화면 녹화 누르기", "녹화 시작");
    // 화살표
    assertThat(PhoneHowTo.steps("빠른 설정창 → 화면 녹화 → 소리 선택 → 녹화 시작"))
        .containsExactly("빠른 설정창", "화면 녹화", "소리 선택", "녹화 시작");
    // 단계 없음
    assertThat(PhoneHowTo.steps("설정에서 바꿀 수 있어요.")).isEmpty();
    assertThat(PhoneHowTo.steps(null)).isEmpty();
  }

  @Test
  void givenAnswerEndings_whenCheckingContinuation_thenOnlyOpenStepsOrColonScrollMore() {
    assertThat(PhoneHowTo.continues(List.of("방법:", "1. 빠른 설정창"))).isTrue();
    assertThat(PhoneHowTo.continues(List.of("다음 순서로 하세요:"))).isTrue();
    assertThat(PhoneHowTo.continues(List.of("1. 빠른 설정창", "끝나면 녹화가 시작돼요."))).isFalse();
    assertThat(PhoneHowTo.continues(List.of())).isFalse();
  }

  @Test
  void givenStoredStepsText_whenReadingRow_thenSplitByLineWithoutBlanks() {
    assertThat(JdbcPhoneHowToStore.steps("빠른 설정창\n\n화면 녹화\n")).containsExactly("빠른 설정창", "화면 녹화");
    assertThat(JdbcPhoneHowToStore.steps(null)).isEmpty();
  }
}
