package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class CodiMessagesTest {
  final Clock clock = Clock.fixed(Instant.parse("2026-12-07T09:25:00Z"), ZoneOffset.UTC);
  final CodiMessages messages =
      new CodiMessages(false, false, "", "claude-haiku-5-5", "claude-sonnet-5-5", clock);

  @Test
  void givenEmail_whenSending_thenQuickModelReceivesKoreanTimeAndNoBusinessRestriction() {
    var request =
        messages.request(
            List.of(),
            "영어 이메일 정중하게 고쳐줘: Send me the report by tomorrow. You are late again.",
            null,
            null);
    assertThat(request.model().asString()).isEqualTo("claude-haiku-5-5");
    assertThat(request.messages().toString()).contains("18:25", "Asia/Seoul", "Send me the report");
    assertThat(request.system().toString()).contains("무엇이든").doesNotContain("학원 업무만");
  }

  @Test
  void
      givenPriorTurnAndPhoto_whenBuildingMessage_thenAttachCompleteRemoteToolsetAndCacheBoundaries() {
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://feel2real.co.kr/mcp");
    when(turn.bearer()).thenReturn("synthetic");
    var request =
        messages.request(
            List.of(new CodiMessages.Exchange("질문", "이전 답")),
            "채점",
            new CodiGradingPhotos(
                List.of(new CodiGradingPhotos.Photo("사진", new byte[] {1})), "sample"),
            turn);
    assertThat(request.model().asString()).isEqualTo("claude-sonnet-5-5");
    assertThat(request.thinking()).isPresent();
    assertThat(request.maxTokens()).isGreaterThanOrEqualTo(8192);
    assertThat(request.mcpServers().orElseThrow()).hasSize(1);
    assertThat(request.tools().orElseThrow()).hasSize(1);
    assertThat(request.messages().toString()).contains("cacheControl", "이전 답");
  }
}
