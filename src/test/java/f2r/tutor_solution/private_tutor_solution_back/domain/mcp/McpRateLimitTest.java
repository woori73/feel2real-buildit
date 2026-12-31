package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class McpRateLimitTest {
  @Test
  void givenConnectedAssistant_whenCallingInAMinute_thenSixHundredAndOthersKeepOldLimits() {
    // given / when / then
    assertThat(McpTransportSecurity.perMinute("/mcp", true)).isEqualTo(600).isEqualTo(McpRateLimit.PER_GRANT);
    assertThat(McpTransportSecurity.perMinute("/mcp/oauth/token", false)).isEqualTo(120);
    assertThat(McpTransportSecurity.perMinute("/mcp/oauth/register", false)).isEqualTo(5);
    // 여러 AI가 함께 써도 한 AI의 몫을 막지 않는다
    assertThat(McpRateLimit.PER_USER).isGreaterThanOrEqualTo(McpRateLimit.PER_GRANT * 2);
  }
}
