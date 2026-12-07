package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class CodiCallWebhookTest {
  private static final String SECRET = "test-webhook-secret";
  private static final String AGENT = "agent_test";
  private static final long NOW = 1_800_000_000L;
  private final CodiCallSummaryRepository repository = mock(CodiCallSummaryRepository.class);
  private final Clock clock = Clock.fixed(Instant.ofEpochSecond(NOW), ZoneOffset.UTC);

  private CodiCallWebhook webhook(Long academyId) {
    return new CodiCallWebhook(true, SECRET, AGENT, academyId, repository, clock);
  }

  private static String body(String agentId) {
    return """
        {"type":"post_call_transcription","event_timestamp":1800000000,
         "data":{"agent_id":"%s","conversation_id":"conv_1",
          "metadata":{"start_time_unix_secs":1799999900,"call_duration_secs":95,
            "phone_call":{"external_number":"+82-10-0000-1234"}},
          "analysis":{"transcript_summary":"학부모가 겨울 특강 문의",
            "data_collection_results":{
              "caller_name":{"data_collection_id":"caller_name","value":"김가명"},
              "call_purpose":{"data_collection_id":"call_purpose","value":"겨울 특강 시간표 문의"},
              "preferred_callback_time":{"data_collection_id":"preferred_callback_time","value":"내일 오후 4시"}}}}}
        """.formatted(agentId);
  }

  private String sign(long t, String body) {
    String hex = HexFormat.of().formatHex(webhook(1L).hmac(t + "." + body));
    return "t=" + t + ",v0=" + hex;
  }

  @Test
  void given_올바른_서명_when_수신_then_용건_이름_회신시간_뒷4자리로_저장() {
    // given
    String body = body(AGENT);
    when(repository.existsByConversationId("conv_1")).thenReturn(false);
    // when
    CodiCallWebhook.Outcome outcome = webhook(7L).receive(sign(NOW, body), body.getBytes(StandardCharsets.UTF_8));
    // then
    ArgumentCaptor<CodiCallSummary> saved = ArgumentCaptor.forClass(CodiCallSummary.class);
    verify(repository).save(saved.capture());
    CodiCallSummary.Card card = saved.getValue().card();
    assertThat(outcome).isEqualTo(CodiCallWebhook.Outcome.SAVED);
    assertThat(saved.getValue().academyId).isEqualTo(7L);
    assertThat(card.callerName()).isEqualTo("김가명");
    assertThat(card.purpose()).isEqualTo("겨울 특강 시간표 문의");
    assertThat(card.callbackTime()).isEqualTo("내일 오후 4시");
    assertThat(card.callerLast4()).isEqualTo("1234");
    assertThat(card.durationSecs()).isEqualTo(95);
  }

  @Test
  void given_틀린_서명_when_수신_then_401_저장_안함() {
    // given
    String body = body(AGENT);
    String forged = "t=" + NOW + ",v0=" + "0".repeat(64);
    // when / then
    assertThatThrownBy(() -> webhook(7L).receive(forged, body.getBytes(StandardCharsets.UTF_8)))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("401");
    verify(repository, never()).save(any());
  }

  @Test
  void given_본문_변조_when_수신_then_401() {
    // given
    String body = body(AGENT);
    String header = sign(NOW, body);
    byte[] tampered = body.replace("김가명", "이가명").getBytes(StandardCharsets.UTF_8);
    // when / then
    assertThatThrownBy(() -> webhook(7L).receive(header, tampered)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void given_30분_넘은_서명_when_검증_then_거절() {
    // given
    String body = body(AGENT);
    long old = NOW - CodiCallWebhook.TOLERANCE_SECS - 1;
    // when
    boolean ok = webhook(7L).verify(sign(old, body), body.getBytes(StandardCharsets.UTF_8));
    // then
    assertThat(ok).isFalse();
  }

  @Test
  void given_다른_에이전트_when_수신_then_무시() {
    // given
    String body = body("agent_other");
    // when
    CodiCallWebhook.Outcome outcome = webhook(7L).receive(sign(NOW, body), body.getBytes(StandardCharsets.UTF_8));
    // then
    assertThat(outcome).isEqualTo(CodiCallWebhook.Outcome.IGNORED);
    verify(repository, never()).save(any());
  }

  @Test
  void given_이미_받은_통화_when_재전송_then_중복_저장_안함() {
    // given
    String body = body(AGENT);
    when(repository.existsByConversationId("conv_1")).thenReturn(true);
    // when
    CodiCallWebhook.Outcome outcome = webhook(7L).receive(sign(NOW, body), body.getBytes(StandardCharsets.UTF_8));
    // then
    assertThat(outcome).isEqualTo(CodiCallWebhook.Outcome.DUPLICATE);
    verify(repository, never()).save(any());
  }

  @Test
  void given_학원_미설정_when_수신_then_무시() {
    // given
    String body = body(AGENT);
    // when
    CodiCallWebhook.Outcome outcome = webhook(null).receive(sign(NOW, body), body.getBytes(StandardCharsets.UTF_8));
    // then
    assertThat(outcome).isEqualTo(CodiCallWebhook.Outcome.IGNORED);
  }

  @Test
  void given_스위치_꺼짐_when_수신_then_데모_비활성_예외() {
    // given
    CodiCallWebhook off = new CodiCallWebhook(false, SECRET, AGENT, 7L, repository, clock);
    // when / then
    assertThatThrownBy(() -> off.receive("t=1,v0=00", new byte[0])).isInstanceOf(DemoFeatureDisabledException.class);
  }

  @Test
  void given_용건_항목_없음_when_해석_then_통화요약으로_대신() {
    // given
    String body = "{\"type\":\"post_call_transcription\",\"data\":{\"agent_id\":\"a\",\"conversation_id\":\"c\","
        + "\"analysis\":{\"transcript_summary\":\"수강료 문의\",\"data_collection_results\":{\"call_purpose\":{\"value\":null}}}}}";
    // when
    CodiCallWebhook.Parsed parsed = webhook(7L).parse(body.getBytes(StandardCharsets.UTF_8));
    // then
    assertThat(parsed.purpose()).isEqualTo("수강료 문의");
    assertThat(parsed.callerName()).isNull();
    assertThat(parsed.callerLast4()).isNull();
  }

  @Test
  void given_여러_번호_형식_when_뒷4자리_then_숫자만_4자리() {
    // given / when / then
    assertThat(CodiCallWebhook.last4("+82 10-0000-5678")).isEqualTo("5678");
    assertThat(CodiCallWebhook.last4("12")).isNull();
    assertThat(CodiCallWebhook.last4(null)).isNull();
  }
}
