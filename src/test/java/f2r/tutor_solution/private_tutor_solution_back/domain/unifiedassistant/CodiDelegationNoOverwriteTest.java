package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import java.util.Arrays;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 2026-12-14 원장 실사용: 「…학생 이름·연락처는 쓰지 마세요」가 정규식에 걸려 서버가 코디 답 전체를 고정 문구로 바꿨다.
 * 이제 답을 바꾸는 길은 없고, 외부 비서로 가는 글에 개인정보가 있을 때만 도구 오류로 모델에 돌려준다. 시험 이름은 모두 가명.
 */
class CodiDelegationNoOverwriteTest {
  static final String OWNER_ASK = "비서방에 글 올리고 비서들에게 일을 맡겨 줘. 이번 주 설명회 일정 정리해 줘. 학생 이름·연락처는 쓰지 마세요.";

  @Test
  void givenNegatedPrivacyInstruction_whenDelegated_thenPlanIsMadeNotCannedReply() {
    // given
    var args = Map.<String, Object>of("app", "ASSISTANT_A", "action", "DELEGATE", "message", OWNER_ASK);
    // when
    var plan = CodiPhoneAction.parse(args, true);
    // then
    assertThat(plan.message()).contains("설명회 일정");
    assertThat(plan.needsApproval()).isTrue();
  }

  @Test
  void givenCodiPhoneAction_whenInspected_thenNoFixedReplyTextRemains() {
    // given / when
    var names = Arrays.stream(CodiPhoneAction.class.getDeclaredFields()).map(f -> f.getName()).toList();
    var methods = Arrays.stream(CodiPhoneAction.class.getDeclaredMethods()).map(m -> m.getName()).toList();
    // then: 답 전체를 바꾸던 고정 문구와 그 함수가 없다
    assertThat(names).doesNotContain("PRIVATE_NOTICE");
    assertThat(methods).doesNotContain("privateNotice");
  }

  @Test
  void givenRosterNameInDelegation_whenParsed_thenToolErrorForModelNotReply() {
    // given: 이번 턴 학원 명단 가리기(가명나래 → ○○)
    java.util.function.UnaryOperator<String> mask = text -> text.replace("가명나래", "○○");
    var args = Map.<String, Object>of("app", "ASSISTANT_A", "action", "DELEGATE",
        "message", "가명나래 숙제 범위에 맞는 영어 문법 자료를 찾아 정리해 주세요.");
    // when / then: 도구 오류(모델이 다시 씀)이고, 걸린 말에 이름 자체를 다시 적지 않는다
    assertThatThrownBy(() -> CodiPhoneAction.withRosterMask(mask, () -> CodiPhoneAction.parse(args, true)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining(CodiPhoneAction.ROSTER_NAME_MATCH)
        .hasMessageNotContaining("가명나래");
  }

  @Test
  void givenSameDelegationWithoutRosterName_whenParsed_thenAllowed() {
    // given
    java.util.function.UnaryOperator<String> mask = text -> text.replace("가명나래", "○○");
    var args = Map.<String, Object>of("app", "ASSISTANT_A", "action", "DELEGATE",
        "message", "중학교 2학년 영어 관계대명사 문법 자료를 찾아 정리해 주세요.");
    // when
    var plan = CodiPhoneAction.withRosterMask(mask, () -> CodiPhoneAction.parse(args, true));
    // then
    assertThat(plan.message()).contains("관계대명사");
  }

  @Test
  void givenKeep1_whenOutwardSendOrDelegate_thenCardNeedsOwnerApproval() {
    // given / when
    var send = CodiPhoneAction.parse(Map.of("app", "KAKAOTALK", "action", "SEND", "target", "중2 예시반 공지방",
        "message", "내일 수업은 휴강입니다."), true);
    // then
    assertThat(send.needsApproval()).isTrue();
    assertThat(send.summary()).contains("아직 보내지 않았습니다");
  }

  @Test
  void givenKeep2_whenSecretsInText_thenMaskedBeforeModelOrStorage() {
    // given
    String text = "열쇠는 sk-ant-api03-ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789abcdefgh 입니다";
    // when
    String clean = McpRedaction.withoutCredentials(text);
    // then
    assertThat(clean).doesNotContain("ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789");
    assertThat(CodiNextSteps.withAccountSetup("계좌번호를 알려 주세요.", true)).doesNotContain("계좌번호를 알려 주세요");
  }

  @Test
  void givenKeep3_whenContactOrNamedStudentInDelegation_thenToolError() {
    // given
    var contact = Map.<String, Object>of("app", "ASSISTANT_A", "action", "DELEGATE",
        "message", "학부모 010-1234-5678 번호로 설명회 안내를 정리해 주세요.");
    var named = Map.<String, Object>of("app", "ASSISTANT_A", "action", "DELEGATE",
        "message", "가명민수 학생 점수 85점으로 학습 계획을 정리해 주세요.");
    // when / then
    assertThatThrownBy(() -> CodiPhoneAction.parse(contact, true)).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("외부 비서에게 보내지 않았습니다");
    assertThatThrownBy(() -> CodiPhoneAction.parse(named, true)).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("외부 비서에게 보내지 않았습니다");
  }
}
