package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/** Portal 공개 문서(docs/local-api.md·docs/reverse-connection.md)의 예시 글 그대로 맞춰 본다. */
class PortalProtocolTest {

  @Test
  void givenTapCommand_whenEncoding_thenMatchesDocumentedRequestShape() {
    // given: 문서 예시 {"id": "...", "method": "tap", "params": { "x": 200, "y": 400 }}
    var command = PortalProtocol.tap(200, 400);

    // when
    var encoded = PortalProtocol.JSON.readTree(PortalProtocol.encode("uuid-1", command));

    // then
    assertThat(encoded).isEqualTo(PortalProtocol.JSON.readTree(
        "{\"id\":\"uuid-1\",\"method\":\"tap\",\"params\":{\"x\":200,\"y\":400}}"));
  }

  @Test
  void givenAppLaunch_whenEncoding_thenUsesDocumentedAppParams() {
    // given / when
    var encoded = PortalProtocol.JSON.readTree(PortalProtocol.encode("1", PortalProtocol.launch("com.example.app")));

    // then: 문서 예시 {"method":"app","params":{"package":"com.example.app","stopBeforeLaunch":...}}
    assertThat(encoded.path("method").asText()).isEqualTo("app");
    assertThat(encoded.path("params").path("package").asText()).isEqualTo("com.example.app");
    assertThat(encoded.path("params").has("stopBeforeLaunch")).isTrue();
  }

  @Test
  void givenKoreanText_whenEncodingKeyboardInput_thenSendsBase64Utf8WithClear() {
    // given
    var command = PortalProtocol.input("내일 휴강");

    // when
    var params = PortalProtocol.JSON.readTree(PortalProtocol.encode("1", command)).path("params");

    // then
    assertThat(command.method()).isEqualTo("keyboard/input");
    assertThat(new String(Base64.getDecoder().decode(params.path("base64_text").asText()), StandardCharsets.UTF_8))
        .isEqualTo("내일 휴강");
    assertThat(params.path("clear").asBoolean()).isTrue();
  }

  @Test
  void givenBackAndState_whenEncoding_thenUseGlobalBackAndFilteredState() {
    // given / when
    var back = PortalProtocol.JSON.readTree(PortalProtocol.encode("1", PortalProtocol.back()));
    var state = PortalProtocol.JSON.readTree(PortalProtocol.encode("2", PortalProtocol.state()));

    // then
    assertThat(back.path("method").asText()).isEqualTo("global");
    assertThat(back.path("params").path("action").asInt()).isEqualTo(1);
    assertThat(state.path("method").asText()).isEqualTo("state");
    assertThat(state.path("params").path("filter").asBoolean()).isTrue();
  }

  @Test
  void givenDocumentedScreenshotSuccess_whenDecoding_thenNumericIdAndBase64Result() {
    // given: 문서 예시 {"id":42,"status":"success","result":"<base64-encoded PNG>"}
    String text = "{\"id\":42,\"status\":\"success\",\"result\":\"iVBORw0KGgo=\"}";

    // when
    var reply = PortalProtocol.decode(text).orElseThrow();

    // then
    assertThat(reply.id()).isEqualTo("42");
    assertThat(reply.ok()).isTrue();
    assertThat(reply.result().asText()).isEqualTo("iVBORw0KGgo=");
  }

  @Test
  void givenDocumentedErrorEnvelope_whenDecoding_thenReplyCarriesError() {
    // given: 문서 예시
    String text = "{\"id\":42,\"status\":\"error\",\"error\":\"Screenshot failed: Secure window cannot be captured\"}";

    // when
    var reply = PortalProtocol.decode(text).orElseThrow();

    // then
    assertThat(reply.ok()).isFalse();
    assertThat(reply.error()).contains("Secure window");
  }

  @Test
  void givenDeviceEventNotification_whenDecoding_thenItIsNotAReply() {
    // given: 문서 예시 events/device 알림(id 없음)
    String text = "{\"method\":\"events/device\",\"params\":{\"type\":\"APP_ENTERED\",\"timestamp\":1234567890123,"
        + "\"payload\":{\"package\":\"com.example.app\"}}}";

    // when / then
    assertThat(PortalProtocol.decode(text)).isEmpty();
    assertThat(PortalProtocol.decode("not json")).isEmpty();
  }

  @Test
  void givenStateResultWrappedAsString_whenDecoding_thenInnerJsonIsParsed() {
    // given: 짧은 트리는 Success(String)으로 JSON을 글자로 감싸 온다
    String text = "{\"id\":\"a\",\"status\":\"success\",\"result\":\"{\\\"a11y_tree\\\":[],\\\"phone_state\\\":{}}\"}";

    // when
    var reply = PortalProtocol.decode(text).orElseThrow();

    // then
    assertThat(reply.result().isObject()).isTrue();
    assertThat(reply.result().has("a11y_tree")).isTrue();
  }

  @Test
  void givenCommands_whenAskingReadOnlyAndPanel_thenOnlyReadsAreRetriableAndPanelUsesGlobalActions() {
    // given / when / then: 다시 보내도 되는 것은 읽기 명령뿐(누르기·입력은 이미 했을 수 있다)
    assertThat(PortalProtocol.readOnly(PortalProtocol.state())).isTrue();
    assertThat(PortalProtocol.readOnly(PortalProtocol.screenshot())).isTrue();
    assertThat(PortalProtocol.readOnly(PortalProtocol.accessibility())).isTrue();
    assertThat(PortalProtocol.readOnly(PortalProtocol.packages())).isTrue();
    assertThat(PortalProtocol.readOnly(PortalProtocol.tap(1, 2))).isFalse();
    assertThat(PortalProtocol.readOnly(PortalProtocol.input("a"))).isFalse();
    assertThat(PortalProtocol.readOnly(PortalProtocol.back())).isFalse();
    assertThat(PortalProtocol.panel(true).params()).containsEntry("action", 5);
    assertThat(PortalProtocol.panel(false).params()).containsEntry("action", 4);
    assertThat(PortalProtocol.panel(true).method()).isEqualTo("global");
    assertThat(PortalProtocol.home().params()).containsEntry("action", 2);
    assertThat(PortalProtocol.readOnly(PortalProtocol.home())).isFalse();
  }

  @Test
  void givenNoticeEvent_whenReadingNotice_thenFieldsAndNotAReply() {
    // given
    String text = "{\"event\":\"notice\",\"app\":\"톡톡박사\",\"title\":\"기차표\",\"text\":\"예약하세요\",\"key\":\"k1\"}";
    // when
    var notice = PortalProtocol.notice(text);
    // then
    org.assertj.core.api.Assertions.assertThat(notice).contains(new PortalProtocol.Notice("톡톡박사", "기차표", "예약하세요", "k1"));
    org.assertj.core.api.Assertions.assertThat(PortalProtocol.decode(text)).isEmpty();
    org.assertj.core.api.Assertions.assertThat(PortalProtocol.notice("{\"id\":\"1\",\"result\":{}}")).isEmpty();
    org.assertj.core.api.Assertions.assertThat(PortalProtocol.notice("not json")).isEmpty();
  }
}
