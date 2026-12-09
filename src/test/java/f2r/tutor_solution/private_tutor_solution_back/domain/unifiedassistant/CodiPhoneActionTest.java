package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** phone_action 입력 검사. 시험 값은 모두 가명이고 실제 번호·실명이 없다. */
class CodiPhoneActionTest {
  static final String ROOM = "중2 예시반 공지방", TEXT = "내일 수업은 휴강입니다. 보강 일정은 따로 안내드릴게요.";

  @Test void givenKakaoSend_whenValid_thenPlanCarriesRoomAndFullTextAndNeedsApproval() {
    // given / when
    var plan = CodiPhoneAction.parse(Map.of("app", "KAKAOTALK", "action", "SEND", "target", ROOM, "message", TEXT), true);
    // then
    assertThat(plan.needsApproval()).isTrue();
    assertThat(plan.device()).containsEntry("app", "KAKAOTALK").containsEntry("target", ROOM)
        .containsEntry("message", TEXT).containsEntry("record", "false");
    assertThat(plan.summary()).contains(ROOM).contains(TEXT).contains("아직 보내지 않았습니다");
  }

  @Test void givenPhoneOff_whenAnyAction_thenRejected() {
    assertThatThrownBy(() -> CodiPhoneAction.parse(Map.of("app", "MAP", "action", "SEARCH", "target", "카페"), false))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test void givenKakaoSend_whenMissingRoomPersonRoomOrContact_thenRejected() {
    for (var args : new Map[] {
        Map.of("app", "KAKAOTALK", "action", "SEND", "target", "", "message", TEXT),
        Map.of("app", "KAKAOTALK", "action", "SEND", "target", ROOM, "message", ""),
        Map.of("app", "KAKAOTALK", "action", "SEND", "target", "예시 어머님", "message", TEXT),
        Map.of("app", "KAKAOTALK", "action", "SEND", "target", "1:1 상담", "message", TEXT),
        Map.of("app", "KAKAOTALK", "action", "SEND", "target", ROOM, "message", "010-0000-0000 으로 연락 주세요"),
        Map.of("app", "KAKAOTALK", "action", "SEND", "target", ROOM, "message", "someone@example.com 으로 보내 주세요"),
        Map.of("app", "KAKAOTALK", "action", "DELETE", "target", ROOM, "message", TEXT)}) {
      @SuppressWarnings("unchecked") Map<String, Object> a = args;
      assertThatThrownBy(() -> CodiPhoneAction.parse(a, true)).isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Test void givenDelegate_whenPrivateAcademyData_thenRejectedAndPublicSearchAllowed() {
    assertThatThrownBy(() -> CodiPhoneAction.parse(
        Map.of("app", "ASSISTANTS", "action", "DELEGATE", "message", "이번 주 학생 출결 정리해 줘"), true))
        .isInstanceOf(IllegalArgumentException.class);
    var plan = CodiPhoneAction.parse(
        Map.of("app", "ASSISTANTS", "action", "DELEGATE", "message", "[코디 위임] 이번 주 공개 설명회 일정 찾아 줘", "record", true), true);
    assertThat(plan.message()).isEqualTo("이번 주 공개 설명회 일정 찾아 줘");
    assertThat(plan.summary()).contains("[코디 위임] 이번 주 공개 설명회 일정 찾아 줘");
    assertThat(plan.device()).containsEntry("record", "true");
  }

  @Test void givenReversibleActions_thenNoApprovalNeeded() {
    assertThat(CodiPhoneAction.parse(Map.of("app", "MAP", "action", "SEARCH", "target", "근처 카페"), true).needsApproval()).isFalse();
    assertThat(CodiPhoneAction.parse(Map.of("app", "YOUTUBE", "action", "SEARCH", "target", "관계대명사 강의"), true).needsApproval()).isFalse();
    assertThat(CodiPhoneAction.parse(Map.of("app", "ROBOT", "action", "START"), true).needsApproval()).isFalse();
  }

  @Test void givenToolList_thenPhoneActionAlwaysPresentForStableCache() {
    // 기기 상태와 상관없이 도구 목록이 같아야 시스템·도구 캐시가 깨지지 않는다.
    var names = CodiAgentPrompt.tools().stream().map(t -> t.name()).toList();
    assertThat(names).contains(CodiPhoneAction.TOOL);
    assertThat(CodiAgentPrompt.tools().stream().map(t -> t.name()).toList()).isEqualTo(names);
  }
}
