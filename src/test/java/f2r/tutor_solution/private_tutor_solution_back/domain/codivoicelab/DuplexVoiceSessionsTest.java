package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab.DuplexVoiceSessions.Backchannel;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab.DuplexVoiceSessions.Reply;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class DuplexVoiceSessionsTest {
  private static final Instant NOW = Instant.parse("2026-12-17T03:00:00Z");
  private final ObjectMapper json = new ObjectMapper();

  /** 보낸 요청을 기록하고 정해 둔 답을 차례로 돌려주는 가짜 HTTP. */
  static final class FakeHttp implements DuplexVoiceSessions.Transport {
    final List<String[]> calls = new ArrayList<>();
    final List<Reply> replies;

    FakeHttp(Reply... replies) {
      this.replies = new ArrayList<>(List.of(replies));
    }

    @Override
    public Reply post(String url, String apiKey, String body) {
      calls.add(new String[] {url, apiKey, body});
      return replies.remove(0);
    }
  }

  private DuplexVoiceSessions sessions(FakeHttp http, boolean enabled, String key, String language) {
    return new DuplexVoiceSessions(http, Clock.fixed(NOW, ZoneOffset.UTC), enabled, key, "gemini-live-duplex-1", language);
  }

  @Test
  void given_서버열쇠가_있으면_when_대화를_열면_then_대화를_만들고_그_대화전용_열쇠만_돌려준다() throws Exception {
    // given
    FakeHttp http = new FakeHttp(new Reply(200, "{\"id\":\"int-1\"}"),
        new Reply(200, "{\"auth_token\":\"auth_tokens/abc\",\"expires_at\":\"2026-12-17T03:15:00Z\"}"));
    DuplexVoiceSessions sessions = sessions(http, true, "server-key", "ko-KR");

    // when
    DuplexVoiceSessions.Session session = sessions.open(Backchannel.HIGH);

    // then
    assertThat(session).isEqualTo(new DuplexVoiceSessions.Session("int-1", "auth_tokens/abc", "2026-12-17T03:15:00Z"));
    assertThat(http.calls).hasSize(2);
    assertThat(http.calls.get(0)[0]).isEqualTo("https://generativelanguage.googleapis.com/v1beta/interactions");
    assertThat(http.calls.get(0)[1]).isEqualTo("server-key");
    JsonNode create = json.readTree(http.calls.get(0)[2]);
    assertThat(create.path("model").asText()).isEqualTo("gemini-live-duplex-1");
    assertThat(create.path("store").isBoolean()).isTrue();
    assertThat(create.path("store").asBoolean()).isFalse();
    assertThat(create.path("system_instruction").asText()).contains("원장님").endsWith(Backchannel.HIGH.knob);
    assertThat(create.at("/generation_config/speech_config/language").asText()).isEqualTo("ko-KR");
    assertThat(create.has("tools")).isFalse();
    assertThat(http.calls.get(1)[0])
        .isEqualTo("https://generativelanguage.googleapis.com/v1beta/interactions/int-1/auth_tokens");
    assertThat(json.readTree(http.calls.get(1)[2]).path("expire_time").asText()).isEqualTo("2026-12-17T03:15:00Z");
  }

  @Test
  void given_언어설정이_비었으면_when_본문을_만들면_then_generation_config를_보내지_않는다() {
    // given
    DuplexVoiceSessions sessions = sessions(new FakeHttp(), true, "k", "");

    // when
    JsonNode body = sessions.createBody(Backchannel.NORMAL);

    // then
    assertThat(body.has("generation_config")).isFalse();
  }

  @Test
  void given_맞장구_설정별_when_지시문을_만들면_then_페르소나_뒤_빈줄_다음에_문서문구를_그대로_붙인다() {
    // given
    String persona = DuplexVoiceSessions.PERSONA;

    // when
    String low = DuplexVoiceSessions.instruction(Backchannel.LOW);
    String normal = DuplexVoiceSessions.instruction(Backchannel.NORMAL);
    String none = DuplexVoiceSessions.instruction(null);

    // then
    assertThat(low).isEqualTo(persona + "\n\nModel backchannel frequency: LOW.\n- Do not emit mid-turn backchannels"
        + " (e.g., \"mm-hmm\", \"yeah\", \"right\") while the user is speaking; remain completely silent until the user"
        + " finishes their turn (unless explicitly asked to echo or confirm).");
    assertThat(normal).isEqualTo(persona);
    assertThat(none).isEqualTo(persona);
  }

  @Test
  void given_서버열쇠가_없으면_when_대화를_열면_then_503이고_밖으로_요청하지_않는다() {
    // given
    FakeHttp http = new FakeHttp();
    DuplexVoiceSessions sessions = sessions(http, true, "  ", "ko-KR");

    // when / then
    assertThat(sessions.available()).isFalse();
    assertThatThrownBy(() -> sessions.open(Backchannel.NORMAL))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    assertThat(http.calls).isEmpty();
  }

  @Test
  void given_끄기설정이면_when_열쇠가_있어도_then_쓸수없다() {
    // given
    FakeHttp http = new FakeHttp();
    DuplexVoiceSessions sessions = sessions(http, false, "server-key", "ko-KR");

    // when / then
    assertThat(sessions.available()).isFalse();
    assertThatThrownBy(() -> sessions.open(null)).isInstanceOf(ResponseStatusException.class);
    assertThat(http.calls).isEmpty();
  }

  @Test
  void given_무료한도_429면_when_대화를_열면_then_429로_짧게_알린다() {
    // given
    FakeHttp http = new FakeHttp(new Reply(429, "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\"}}"));
    DuplexVoiceSessions sessions = sessions(http, true, "k", "ko-KR");

    // when / then
    assertThatThrownBy(() -> sessions.open(Backchannel.NORMAL))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
          assertThat(e.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
          assertThat(e.getReason()).isEqualTo(DuplexVoiceSessions.BUSY);
        });
  }

  @Test
  void given_열쇠발급이_실패하면_when_대화를_열면_then_502다() {
    // given
    FakeHttp http = new FakeHttp(new Reply(200, "{\"id\":\"int-1\"}"), new Reply(500, "oops"));
    DuplexVoiceSessions sessions = sessions(http, true, "k", "ko-KR");

    // when / then
    assertThatThrownBy(() -> sessions.open(Backchannel.NORMAL))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
  }

  @Test
  void given_답에_열쇠꼴이_아니면_when_대화를_열면_then_502다() {
    // given
    FakeHttp http = new FakeHttp(new Reply(200, "{\"id\":\"int-1\"}"), new Reply(200, "{\"auth_token\":\"raw\"}"));
    DuplexVoiceSessions sessions = sessions(http, true, "k", "ko-KR");

    // when / then
    assertThatThrownBy(() -> sessions.open(Backchannel.NORMAL))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
  }

  @Test
  void given_로그값_when_safe로_거르면_then_고정분류만_남는다() {
    // given / when / then
    assertThat(DuplexVoiceSessions.safe("RESOURCE_EXHAUSTED")).isEqualTo("RESOURCE_EXHAUSTED");
    assertThat(DuplexVoiceSessions.safe("has space")).isEqualTo("other");
    assertThat(DuplexVoiceSessions.safe(null)).isEqualTo("-");
  }
}
