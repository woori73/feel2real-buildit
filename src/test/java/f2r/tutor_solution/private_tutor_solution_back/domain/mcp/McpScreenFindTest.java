package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("MCP f2r_screen_find — 「○○ 어디서 해?」에 부른 사람의 역할로 열 수 있는 화면만 준다")
class McpScreenFindTest {
  final JsonMapper json = JsonMapper.builder().build();
  final McpOAuth oauth = mock();
  final McpGateway gateway = new McpGateway(null, oauth, null, null, json, null, mock(McpRateLimit.class));

  McpOAuth.Identity identity(String role) {
    when(oauth.scopeAllowed(anyString())).thenReturn(true);
    when(oauth.base()).thenReturn("https://example.invalid");
    return new McpOAuth.Identity("g", new AuthenticatedPrincipal(1L, "fixture", role), Set.of());
  }

  @Test
  @DisplayName("given 동의가 없는 연결 when 도구 목록 then 화면 찾기가 읽기 전용으로 보인다")
  void listedAsReadOnly() {
    // given
    var id = identity("TUTOR");
    // when
    var tool = gateway.tools(id).stream().filter(t -> McpGateway.SCREEN_FIND.equals(t.get("name"))).findFirst().orElseThrow();
    // then
    assertThat((Map<String, Object>) tool.get("annotations")).containsEntry("readOnlyHint", true);
    assertThat(tool.get("title")).isEqualTo("F2R 화면 찾기(어디서 하나요)");
  }

  @Test
  @DisplayName("given 원장 when 「오답」을 찾으면 then 시험 결과 화면의 절대 주소·가는 길·버튼이 첫 번째로 온다")
  void adminGetsExamResultsWithUrlAndSteps() throws Exception {
    // given
    var id = identity("ADMIN");
    // when
    JsonNode out = json.valueToTree(gateway.execute(id, McpGateway.SCREEN_FIND, json.readTree("{\"query\":\"오답\"}")));
    // then
    var first = out.path("screens").get(0);
    assertThat(first.path("path").asText()).isEqualTo("/dashboard/exam-results");
    assertThat(first.path("url").asText()).isEqualTo("https://example.invalid/dashboard/exam-results");
    assertThat(first.path("steps").size()).isGreaterThan(0);
    assertThat(first.path("actions").size()).isGreaterThan(0);
    assertThat(out.path("allFeaturesUrl").asText()).startsWith("https://example.invalid/dashboard/features?q=");
    assertThat(out.path("screens").size()).isLessThanOrEqualTo(3);
  }

  @Test
  @DisplayName("given 학생 when 「오답」·「장부」를 찾으면 then 학생 화면만 나오고 전체 기능 주소는 없다")
  void studentNeverGetsStaffScreens() throws Exception {
    // given
    var id = identity("STUDENT");
    // when
    JsonNode wrong = json.valueToTree(gateway.execute(id, McpGateway.SCREEN_FIND, json.readTree("{\"query\":\"오답\",\"limit\":10}")));
    JsonNode ledger = json.valueToTree(gateway.execute(id, McpGateway.SCREEN_FIND, json.readTree("{\"query\":\"장부 수납 미납\"}")));
    // then
    assertThat(wrong.path("screens").get(0).path("path").asText()).isEqualTo("/naesintest/app/review");
    for (var s : wrong.path("screens")) assertThat(s.path("path").asText()).doesNotStartWith("/dashboard").doesNotStartWith("/admin");
    assertThat(ledger.path("screens").size()).isZero();
    assertThat(wrong.has("allFeaturesUrl")).isFalse();
  }

  @Test
  @DisplayName("given 화면 찾기 결과 when 코디 보기 카드로 바꾸면 then 이름·하는 일·사이트 안 주소만 「이 화면입니다」 카드에 담긴다")
  void viewCardCarriesOpenLinks() throws Exception {
    // given
    var id = identity("TUTOR");
    Object result = gateway.execute(id, McpGateway.SCREEN_FIND, json.readTree("{\"query\":\"오답\"}"));
    var cards = new CodiViewCards();
    // when
    boolean shown = cards.accept(McpGateway.SCREEN_FIND, result, json);
    // then
    assertThat(shown).isTrue();
    var view = cards.list().getFirst();
    assertThat(view.type()).isEqualTo("SCREEN_FIND");
    assertThat(view.title()).isEqualTo("이 화면입니다");
    assertThat(view.actions()).isEmpty();
    assertThat(view.rows().getFirst().url()).isEqualTo("/dashboard/exam-results");
    assertThat(view.rows()).allSatisfy(r -> assertThat(r.url()).startsWith("/").doesNotStartWith("//"));
  }

  @Test
  @DisplayName("given 바깥 주소가 섞인 결과 when 카드로 바꾸면 then 그 줄은 버린다")
  void viewCardDropsForeignLinks() {
    // given
    var payload = json.readTree("{\"screens\":[{\"name\":\"가짜\",\"purpose\":\"x\",\"path\":\"//evil.example\"},"
        + "{\"name\":\"출결부\",\"purpose\":\"출결\",\"path\":\"/easy/attendance\"}]}");
    var cards = new CodiViewCards();
    // when
    cards.accept(McpGateway.SCREEN_FIND, payload, json);
    // then
    assertThat(cards.list().getFirst().rows()).extracting(CodiViewCards.Row::url).containsExactly("/easy/attendance");
  }
}
