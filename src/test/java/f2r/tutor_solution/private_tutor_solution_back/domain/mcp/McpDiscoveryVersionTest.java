package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import tools.jackson.databind.json.JsonMapper;

class McpDiscoveryVersionTest {
  @Test void givenJulyDiscovery_whenVersionUnsupported_then400AndNegotiableJsonRpcError() {
    var json = JsonMapper.builder().build();
    var oauth = mock(McpOAuth.class);
    when(oauth.authenticate("Bearer test")).thenReturn(new McpOAuth.Identity("g",
        new AuthenticatedPrincipal(1L,"pilot","TUTOR"),Set.of()));
    var permits = mock(McpConcurrency.class);
    when(permits.tryAcquire()).thenReturn(true);
    var controller = new McpController(oauth,mock(McpGateway.class),mock(McpRateLimit.class),json,permits);
    var req = new MockHttpServletRequest();
    req.addHeader("Authorization","Bearer test");
    req.addHeader("MCP-Protocol-Version","2026-07-28");
    var rpc = json.readTree("{\"jsonrpc\":\"2.0\",\"id\":\"probe\",\"method\":\"server/discover\"}");
    var http = controller.rpc(rpc,req);
    var body = json.valueToTree(http.getBody());
    assertThat(http.getStatusCode().value()).isEqualTo(400);
    assertThat(body.path("id").asText()).isEqualTo("probe");
    assertThat(body.at("/error/code").asInt()).isEqualTo(-32022);
    assertThat(body.at("/error/data/requested").asText()).isEqualTo("2026-07-28");
    assertThat(body.at("/error/data/supported").valueStream().map(n -> n.asText()).toList())
        .containsExactly("2025-03-26","2025-06-18","2025-11-25");
  }
}
