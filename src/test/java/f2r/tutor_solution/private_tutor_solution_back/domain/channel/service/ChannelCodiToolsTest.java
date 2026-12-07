package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChannelCodiToolsTest {

  ChannelProperties props = new ChannelProperties();
  ChannelAccountService accounts = mock(ChannelAccountService.class);
  ChannelScheduleService schedules = mock(ChannelScheduleService.class);
  ChannelPipeline pipeline = mock(ChannelPipeline.class);
  ChannelInsightsService insights = mock(ChannelInsightsService.class);
  ChannelCodiTools tools = new ChannelCodiTools(props, accounts, schedules, pipeline, insights);
  AuthenticatedPrincipal tutor = new AuthenticatedPrincipal(7L, "tutor", "TUTOR", null);

  @BeforeEach
  void setUp() {
    props.setEnabled(true);
  }

  @Test
  @DisplayName("도구 7개 정의: 이름이 NAMES와 같고, 각자 JSON 스키마(type=object)를 갖는다")
  void definitions() {
    // given / when
    List<Map<String, Object>> defs = tools.definitions();

    // then
    assertThat(defs).extracting(d -> d.get("name")).containsExactlyInAnyOrderElementsOf(ChannelCodiTools.NAMES);
    assertThat(defs).allSatisfy(d -> assertThat(((Map<?, ?>) d.get("inputSchema")).get("type")).isEqualTo("object"));
  }

  @Test
  @DisplayName("「매주 월·목에 인강 쇼츠 올려 줘」 → action=draft(text)로 초안만 만든다")
  void scheduleDraftFromText() {
    // given
    when(schedules.draftFromText(7L, "매주 월·목에 인강 쇼츠 올려 줘")).thenReturn(Map.of("needsConfirm", true));

    // when
    Object out = tools.call(tutor, ChannelCodiTools.SCHEDULE, Map.of("action", "draft", "text", "매주 월·목에 인강 쇼츠 올려 줘"));

    // then
    assertThat(out).isEqualTo(Map.of("needsConfirm", true));
  }

  @Test
  @DisplayName("「올려」 도구는 confirmToken을 그대로 승인 서비스에 넘긴다")
  void publishPassesToken() {
    // given
    when(pipeline.approve(7L, 9L, "tok")).thenReturn(Map.of("status", "APPROVED"));

    // when
    Object out = tools.call(tutor, ChannelCodiTools.PUBLISH, Map.of("postId", 9, "confirmToken", "tok"));

    // then
    assertThat(out).isEqualTo(Map.of("status", "APPROVED"));
    verify(pipeline).approve(eq(7L), eq(9L), eq("tok"));
  }

  @Test
  @DisplayName("기능이 꺼져 있거나 학생 계정이면 아무것도 하지 않고 이유를 돌려준다. 잘못된 값은 오류 메시지로")
  void guards() {
    // given
    AuthenticatedPrincipal student = new AuthenticatedPrincipal(9L, "s", "STUDENT", null);

    // when
    Object denied = tools.call(student, ChannelCodiTools.POSTS, Map.of());
    Object badId = tools.call(tutor, ChannelCodiTools.PUBLISH, Map.of("postId", "abc"));
    props.setEnabled(false);
    Object off = tools.call(tutor, ChannelCodiTools.POSTS, Map.of());

    // then
    assertThat(denied.toString()).contains("원장");
    assertThat(badId.toString()).contains("숫자");
    assertThat(off.toString()).contains("꺼져");
    verifyNoInteractions(schedules);
    verify(pipeline, org.mockito.Mockito.never()).list(any(), any());
  }
}
