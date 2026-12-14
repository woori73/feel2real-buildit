package f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ClaudeClientsTest {

  @Test
  void blankMeansDirect() {
    // given: 설정이 없는 기존 서버
    // when
    var backend = ClaudeClients.parse(null);
    // then: 지금처럼 Anthropic API
    assertThat(backend).isEqualTo(ClaudeClients.Backend.DIRECT);
    assertThat(ClaudeClients.parse("  ")).isEqualTo(ClaudeClients.Backend.DIRECT);
  }

  @Test
  void awsIsCaseInsensitive() {
    // given: 운영 env에 AWS 지정
    // when
    var backend = ClaudeClients.parse(" AWS ");
    // then
    assertThat(backend).isEqualTo(ClaudeClients.Backend.AWS);
  }

  @Test
  void unknownBackendFailsAtStartup() {
    // given: 오타나 지원하지 않는 통로(bedrock)
    // when / then: 조용히 다른 통로로 가지 않고 부팅 때 멈춘다
    assertThatThrownBy(() -> ClaudeClients.parse("bedrock"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("direct 또는 aws");
  }
}
