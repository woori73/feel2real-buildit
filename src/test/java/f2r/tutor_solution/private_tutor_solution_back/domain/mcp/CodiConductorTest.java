package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import java.util.List;
import org.junit.jupiter.api.Test;

class CodiConductorTest {

  @Test
  void finalButtonWaitsForOwnerCardInCodiApp() {
    // given: 코디 손이 보내기 버튼 앞에서 멈췄다
    var result = new PhoneTaskRunner.Result(PhoneTaskRunner.Status.NEEDS_APPROVAL, "보내기 버튼 앞", "p1", List.of(), List.of(), 4, "카카오톡");

    // when
    var reply = CodiAgentMcp.externalPhoneReply(result, false);

    // then: 바깥 Claude는 누르지 못하고, 사용자 코디 앱 카드를 기다린다고 안내받는다
    assertThat(reply).containsEntry("status", "NEEDS_APPROVAL").containsEntry("steps", 4).containsEntry("screen", "카카오톡");
    assertThat((String) reply.get("note")).contains("코디 앱 대화에 승인 카드").contains("아직 누르지 않았습니다");
  }

  @Test
  void notConnectedPointsToPhoneSetup() {
    // given
    var result = new PhoneTaskRunner.Result(PhoneTaskRunner.Status.NOT_CONNECTED, "연결 전", null, List.of(), List.of(), 0);

    // when
    var reply = CodiAgentMcp.externalPhoneReply(result, true);

    // then
    assertThat(reply).containsEntry("setupUrl", "/codi/phone").containsEntry("stoppedRunning", true);
  }

  @Test
  void conductorToolsAreNotInCodiOwnChat() {
    // given: 외부 커넥터 목록에 지휘 도구가 있다
    var tools = List.<java.util.Map<String, Object>>of(
        java.util.Map.of("name", CodiAgentMcp.EXT_PHONE_TASK), java.util.Map.of("name", "f2r_student_search"));

    // when
    var chat = CodiAgentMcp.forCodiChat(tools, false);

    // then: 코디 대화에는 phone_task가 따로 있으므로 외부 전용 도구는 빠진다
    assertThat(chat).extracting(t -> t.get("name")).containsExactly("f2r_student_search");
  }
}
