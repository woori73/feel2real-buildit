package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneLessons;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.DirectStep;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.ScreenRead;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

class CodiPhoneLearnTest {
  final JsonMapper json = JsonMapper.builder().build();
  final PhoneLessons lessons = mock(PhoneLessons.class);
  final PhoneTaskRunner phone = mock(PhoneTaskRunner.class);
  final CodiAgentMcp bridge = new CodiAgentMcp(mock(McpOAuth.class), mock(McpGateway.class), mock(CodiAppAccess.class), json, Clock.systemUTC());
  final McpOAuth.Identity identity = new McpOAuth.Identity("grant", new AuthenticatedPrincipal(1L, "owner", "TUTOR"), Set.of("coord:draft"));
  String moved = "ACTED";
  String shown = "연결";

  @BeforeEach
  void setUp() {
    ReflectionTestUtils.setField(bridge, "phoneTasks", phone);
    ReflectionTestUtils.setField(bridge, "lessons", lessons);
    when(phone.offered(1L)).thenReturn(true);
    when(phone.directStep(anyLong(), any(), any(), any(), any(), any(), anyBoolean())).thenAnswer(call -> {
      String outcome = "screen".equals(call.getArgument(4)) ? "READY" : moved;
      if ("BUSY".equals(outcome)) return new DirectStep(ScreenRead.unavailable(Status.BUSY, "진행 중", false), "BUSY", null, List.of());
      return new DirectStep(new ScreenRead(Status.DONE, "", false, "설정", "com.android.settings", "설정", List.of("[버튼] " + shown), null), outcome, "id", List.of());
    });
    when(lessons.check(1L, "설정 열기")).thenReturn(Optional.of(new PhoneLessons.Check("설정 열기",
        "[{\"action\":\"open_app\",\"value\":\"설정\"}]", "연결", null, null, 0, 0, null)));
  }

  Map<?, ?> call(String args) {
    return (Map<?, ?>) bridge.external(identity, "codi_phone_learn", json.readTree(args));
  }

  @Test
  void givenStep_whenLessonsReturned_thenTheyJoinTheReplyWithoutHidingTheOutcome() {
    // given
    when(lessons.after(eq(1L), eq("grant"), eq("back"), any(), any(), any(), eq("STALE"))).thenReturn(Map.of("lessons", List.of("천천히")));
    moved = "STALE";
    // when
    var reply = (Map<?, ?>) bridge.external(identity, "codi_phone_step", json.readTree("{\"screenId\":\"id\",\"action\":\"back\",\"includeScreenshot\":false}"));
    // then
    assertThat(reply.get("lessons")).isEqualTo(List.of("천천히"));
    assertThat(reply.get("stepOutcome")).isEqualTo("STALE");
  }

  @Test
  void givenSavedCheck_whenRun_thenExpectedTextDecidesAndUnusablePhoneIsNotCounted() {
    // given / when
    var ok = call("{\"action\":\"run_check\",\"name\":\"설정 열기\"}");
    moved = "HUMAN_REQUIRED";
    var failed = call("{\"action\":\"run_check\",\"name\":\"설정 열기\"}");
    moved = "BUSY";
    var skipped = call("{\"action\":\"run_check\",\"name\":\"설정 열기\"}");
    // then
    assertThat(ok.get("result")).isEqualTo("OK");
    assertThat(failed.get("result")).isEqualTo("FAILED");
    assertThat(failed.get("stopped")).isEqualTo("HUMAN_REQUIRED");
    assertThat(skipped.get("result")).isEqualTo("NOT_RUN");
    verify(lessons).checked(1L, "설정 열기", true, null);
    verify(lessons).checked(1L, "설정 열기", false, "HUMAN_REQUIRED");
    verify(lessons, never()).checked(1L, "설정 열기", false, "BUSY");
  }

  @Test
  void givenNoPhone_whenReviewingOrSaving_thenStillWorksAndBadInputIsRefused() {
    // given
    when(phone.offered(1L)).thenReturn(false);
    when(lessons.review(1L)).thenReturn(Map.of("stuck", List.of()));
    when(lessons.saveRule(1L, null, "com.android.chrome", "페이지가 뜰 때까지 5초 기다리기")).thenReturn(Optional.of(7L));
    when(lessons.saveRule(1L, 99L, "", "없는 요령")).thenReturn(Optional.empty());
    when(lessons.checks(1L)).thenReturn(List.of(new PhoneLessons.Check("설정 열기", "[]", "연결", true, null, 1, 0, null)));
    // when / then
    assertThat(call("{\"action\":\"review\"}").get("stuck")).isEqualTo(List.of());
    var saved = call("{\"action\":\"save_rule\",\"app\":\"com.android.chrome\",\"text\":\" 페이지가 뜰 때까지  5초 기다리기 \"}");
    assertThat(saved.get("ruleId")).isEqualTo(7L);
    assertThat(saved.get("checks")).isEqualTo(List.of("설정 열기"));
    assertThat(call("{\"action\":\"run_check\",\"name\":\"설정 열기\"}").get("status")).isEqualTo("NOT_CONNECTED");
    assertThatThrownBy(() -> call("{\"action\":\"save_rule\",\"ruleId\":99,\"text\":\"없는 요령\"}")).hasMessageContaining("rule_not_found");
    assertThatThrownBy(() -> call("{\"action\":\"save_rule\",\"text\":\"\"}")).hasMessageContaining("invalid_text");
    assertThatThrownBy(() -> call("{\"action\":\"save_check\",\"name\":\"가\",\"expect\":\"나\",\"steps\":[]}")).hasMessageContaining("invalid_phone_steps");
  }
}
