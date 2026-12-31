package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service.NewstartMuseCaseService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@DisplayName("MCP 지피지기 사례 등록 — 원장이 연결한 비서만")
class McpNewstartRegisterTest {
  final JsonMapper json = JsonMapper.builder().build();
  final NewstartMuseCaseService cases = mock(NewstartMuseCaseService.class);

  @SuppressWarnings("unchecked")
  McpGateway gateway(boolean muse) {
    var oauth = spy(new McpOAuth(null, null, null, null));
    ReflectionTestUtils.setField(oauth, "allowedScopes", "newstart:read");
    doReturn(muse).when(oauth).museGrant("g");
    var gateway = new McpGateway(null, oauth, null, null, json, null, mock(McpRateLimit.class));
    ObjectProvider<NewstartMuseCaseService> p = mock(ObjectProvider.class);
    when(p.getIfAvailable()).thenReturn(cases);
    ReflectionTestUtils.setField(gateway, "newstartMuseCases", p);
    return gateway;
  }

  static McpOAuth.Identity identity(String role) {
    return new McpOAuth.Identity("g", new AuthenticatedPrincipal(1L, "u", role), Set.of("newstart:read"));
  }

  static List<Object> names(List<Map<String, Object>> tools) {
    return tools.stream().map(t -> t.get("name")).toList();
  }

  ObjectNode args() {
    return json.createObjectNode().put("title", "가상 사례").put("situation", "상황").put("progress", "진행")
        .put("resultConfirmed", false).put("sourceKind", "카페 사례");
  }

  void rejected(McpGateway gateway, McpOAuth.Identity identity) {
    assertThat(names(gateway.tools(identity))).doesNotContain(McpNewstartTools.REGISTER);
    assertThatThrownBy(() -> gateway.execute(identity, McpNewstartTools.REGISTER, args()))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(403));
    verifyNoInteractions(cases);
  }

  @Test
  @DisplayName("given 원장의 뮤즈 연결 when 등록 then 도구가 보이고 저장 결과를 준다")
  void museRegisters() throws Exception {
    // given
    var gateway = gateway(true);
    when(cases.register(any(), any())).thenReturn(new NewstartMuseCaseService.Registered(
        99L, "[확인되지 않은 사례] 가상 사례", "본문", "ACTIVE", false, List.of(8L)));
    var args = args().put("sourceDate", "2026-12-23");
    args.putArray("relatedIds").add(7).add(8);

    // when
    var out = json.valueToTree(gateway.execute(identity("ADMIN"), McpNewstartTools.REGISTER, args));

    // then
    assertThat(names(gateway.tools(identity("ADMIN")))).contains(McpNewstartTools.REGISTER);
    assertThat(out.path("id").asLong()).isEqualTo(99L);
    var sent = ArgumentCaptor.forClass(NewstartMuseCaseService.Command.class);
    verify(cases).register(sent.capture(), eq(NewstartMuseCaseService.MUSE));
    assertThat(sent.getValue().relatedIds()).containsExactly(7L, 8L);
    assertThat(sent.getValue().sourceDate()).hasToString("2026-12-23");
  }

  @Test
  @DisplayName("given 원장의 다른 비서 연결 when 등록 then 도구가 보이고 「비서 등록」으로 저장한다")
  void otherAssistant() throws Exception {
    // given
    var gateway = gateway(false);
    when(cases.register(any(), any())).thenReturn(new NewstartMuseCaseService.Registered(
        100L, "[확인되지 않은 사례] 가상 사례", "본문", "ACTIVE", false, List.of()));

    // when
    var out = json.valueToTree(gateway.execute(identity("ADMIN"), McpNewstartTools.REGISTER, args()));

    // then
    assertThat(names(gateway.tools(identity("ADMIN")))).contains(McpNewstartTools.REGISTER);
    assertThat(out.path("id").asLong()).isEqualTo(100L);
    verify(cases).register(any(), eq(NewstartMuseCaseService.ASSISTANT));
  }

  @Test
  @DisplayName("given 관리자가 아닌 회원의 비서 연결 when 목록·등록 then 숨기고 403")
  void memberMuse() {
    // given
    var gateway = gateway(true);

    // when / then
    rejected(gateway, identity("TUTOR"));
  }

  @Test
  @DisplayName("given 카페 별명이 든 글 when 사례 가림 then 별명은 한 회원, 일반 호칭은 그대로")
  void nickname() {
    // given
    var text = "부자되자7님이 쓴 글. 별명: 푸른 하늘. 원장님께 문의, 회원님들 의견";

    // when
    var out = McpPersonalInfoMask.maskCase(text);

    // then
    assertThat(out).doesNotContain("부자되자7", "푸른", "하늘").contains("한 회원", "원장님께", "회원님들");
  }
}
