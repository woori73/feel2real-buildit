package f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.anthropic.client.AnthropicClient;
import com.anthropic.services.blocking.MessageService;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ClaudeClientsKeyedTest {

  @Test
  @DisplayName("given 금고 Claude 열쇠가 비었다가 생기고 바뀜 when 호출 then 환경 클라이언트 → 금고 열쇠 클라이언트 → 새 열쇠 클라이언트 순으로 재시작 없이 바뀐다")
  void followsVaultKeyWithoutRestart() {
    // given
    AnthropicClient env = mock(AnthropicClient.class);
    MessageService envMessages = mock(MessageService.class);
    when(env.messages()).thenReturn(envMessages);
    AtomicReference<String> vault = new AtomicReference<>(null);
    List<String> built = new ArrayList<>();
    List<MessageService> services = new ArrayList<>();
    AnthropicClient client = ClaudeClients.keyed(env, vault::get, key -> {
      built.add(key);
      AnthropicClient c = mock(AnthropicClient.class);
      MessageService m = mock(MessageService.class);
      services.add(m);
      when(c.messages()).thenReturn(m);
      return c;
    });
    // when
    MessageService first = client.messages();
    vault.set("fake-key-a");
    MessageService second = client.messages();
    MessageService secondAgain = client.messages();
    vault.set("fake-key-b");
    MessageService third = client.messages();
    // then
    assertThat(first).isSameAs(envMessages);
    assertThat(second).isSameAs(services.get(0)).isSameAs(secondAgain);
    assertThat(third).isSameAs(services.get(1));
    assertThat(built).containsExactly("fake-key-a", "fake-key-b");
    assertThat(client.toString()).doesNotContain("fake-key");
  }

  @Test
  @DisplayName("given 대리 클라이언트 when close then 환경 클라이언트도 닫는다")
  void closeClosesEnvClient() {
    AnthropicClient env = mock(AnthropicClient.class);
    AnthropicClient client = ClaudeClients.keyed(env, () -> null, key -> mock(AnthropicClient.class));
    client.close();
    verify(env).close();
  }
}
