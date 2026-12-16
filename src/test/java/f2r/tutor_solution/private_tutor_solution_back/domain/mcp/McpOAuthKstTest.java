package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class McpOAuthKstTest {

  @Test
  void auditTimeIsShownInKoreanTime() {
    // given: 서버(UTC)에 기록된 10:50:03Z
    Timestamp recorded = Timestamp.from(Instant.parse("2026-12-16T10:50:03.120Z"));
    // when
    Object shown = McpOAuth.kst(recorded);
    // then: 같은 순간의 한국 시각
    assertThat(shown).isEqualTo("2026-12-16T19:50:03+09:00");
  }

  @Test
  void nonTimestampIsKept() {
    // given / when / then
    assertThat(McpOAuth.kst(null)).isNull();
    assertThat(McpOAuth.kst("x")).isEqualTo("x");
  }
}
