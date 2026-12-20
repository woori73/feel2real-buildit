package f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.MessageCreateParams;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ClaudeHaikuLlmTransportTest {

  @Test
  @DisplayName("given Claude가 꺼져 있음 when 답을 부르면 then 쓸 수 없다고 하고 재시도하지 않는 실패를 돌려준다")
  void disabledFailsWithoutRetry() {
    // given
    var transport = new ClaudeHaikuLlmTransport(null, "claude-haiku-5-5");
    // when
    var result = transport.complete("s", "u", 100);
    // then
    assertThat(transport.available()).isFalse();
    assertThat(result.ok()).isFalse();
    assertThat(result.fallbackEligible()).isFalse();
  }

  @Test
  @DisplayName("given 연결 오류 when 답을 부르면 then 예비 모델로 넘어가도록 재시도 가능한 실패를 돌려준다")
  void errorIsRetryable() {
    // given
    var client = mock(AnthropicClient.class, RETURNS_DEEP_STUBS);
    when(client.messages().create(any(MessageCreateParams.class))).thenThrow(new IllegalStateException("down"));
    var transport = new ClaudeHaikuLlmTransport(client, "claude-haiku-5-5");
    // when
    var result = transport.complete("s", "u", 100);
    // then
    assertThat(transport.available()).isTrue();
    assertThat(result.ok()).isFalse();
    assertThat(result.fallbackEligible()).isTrue();
  }
}
