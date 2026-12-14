package f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class BrowserToolsTest {
  final JsonMapper json = JsonMapper.builder().build();
  final BrowserLinks links = new BrowserLinks();
  final BrowserTools tools = new BrowserTools(links);

  @Test
  void givenNoAppConnected_whenModelReads_thenBrowserNotConnectedResultNotException() {
    // given: 옛 앱(브라우저 없음)

    // when
    var reply = tools.call(7, BrowserTools.READ, json.createObjectNode());

    // then
    assertThat(reply.body().get("status")).isEqualTo("browser_not_connected");
    assertThat(String.valueOf(reply.body().get("note"))).contains("업데이트");
  }

  @Test
  void givenPage_whenReading_thenPasswordValueIsDroppedAndPageIsUntrusted() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);

    // when
    var reply = tools.call(7, BrowserTools.READ, json.createObjectNode());

    // then
    assertThat(app.methods()).containsExactly("read");
    @SuppressWarnings("unchecked")
    var elements = (List<Map<String, Object>>) reply.body().get("elements");
    assertThat(elements).hasSize(5);
    assertThat(elements.get(2)).containsEntry("value", "수학");
    assertThat(elements.get(3)).containsEntry("type", "password").doesNotContainKey("value");
    assertThat(reply.body()).containsKey("untrusted");
  }

  @Test
  void givenOrdinaryLink_whenClicking_thenClicksAtOnce() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);
    tools.call(7, BrowserTools.READ, json.createObjectNode());

    // when
    var reply = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e1"));

    // then
    assertThat(reply.pendingId()).isNull();
    assertThat(app.methods()).containsExactly("read", "click");
  }

  @Test
  void givenPayButtonOrSubmit_whenClicking_thenNeedsApprovalAndOnlyOwnerApprovalClicks() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);
    tools.call(7, BrowserTools.READ, json.createObjectNode());

    // when
    var pay = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e2"));
    var submit = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e5"));

    // then
    assertThat(pay.body().get("status")).isEqualTo("NEEDS_APPROVAL");
    assertThat(pay.summary()).contains("결제하기");
    assertThat(submit.body().get("status")).isEqualTo("NEEDS_APPROVAL");
    assertThat(app.methods()).containsExactly("read");
    assertThat(tools.approveClick(8, pay.pendingId())).containsEntry("status", "EXPIRED");
    assertThat(tools.approveClick(7, pay.pendingId())).containsEntry("status", "DONE");
    assertThat(app.sent.getLast().path("params").path("ref").asText()).isEqualTo("e2");
    assertThat(tools.approveClick(7, pay.pendingId())).containsEntry("status", "EXPIRED");
  }

  @Test
  void givenPasswordField_whenTyping_thenRefusedWithoutSending() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);
    tools.call(7, BrowserTools.READ, json.createObjectNode());

    // when
    var password = tools.call(7, BrowserTools.TYPE, json.createObjectNode().put("ref", "e4").put("text", "x"));
    var search = tools.call(7, BrowserTools.TYPE, json.createObjectNode().put("ref", "e3").put("text", "영어"));

    // then
    assertThat(password.body().get("status")).isEqualTo("PASSWORD_FIELD");
    assertThat(search.body().get("status")).isEqualTo("DONE");
    assertThat(app.methods()).containsExactly("read", "type");
    assertThat(app.sent.getLast().path("params").path("text").asText()).isEqualTo("영어");
  }

  @Test
  void givenUnknownRef_whenClicking_thenRereadsOnceAndReportsUnknownRef() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);

    // when
    var reply = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e99"));

    // then
    assertThat(reply.body()).containsEntry("error", "unknown_ref");
    assertThat(app.methods()).containsExactly("read");
  }

  @Test
  void givenScreenshot_whenTaking_thenReturnsImageBytes() {
    // given
    new FakeBrowserApp().attach(links, 7);

    // when
    var reply = tools.call(7, BrowserTools.SCREENSHOT, json.createObjectNode());

    // then
    assertThat(reply.image()).containsExactly(1, 2, 3);
  }

  @Test
  void givenUrls_whenNormalizing_thenOnlyHttpAndHttpsPass() {
    // given / when / then
    assertThat(BrowserTools.webUrl("https://www.example.com/a?b=1")).isEqualTo("https://www.example.com/a?b=1");
    assertThat(BrowserTools.webUrl("example.com/x?y=a:b")).isEqualTo("https://example.com/x?y=a:b");
    assertThat(BrowserTools.webUrl("javascript:alert(1)")).isNull();
    assertThat(BrowserTools.webUrl("intent://scan#Intent;end")).isNull();
    assertThat(BrowserTools.webUrl("file:///etc/hosts")).isNull();
    assertThat(BrowserTools.webUrl("")).isNull();
  }

  @Test
  void givenAppClosedBrowser_whenReading_thenFailedWithReopenNote() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);
    app.errors.put("read", "browser_closed");

    // when
    var reply = tools.call(7, BrowserTools.READ, json.createObjectNode());

    // then
    assertThat(reply.body()).containsEntry("status", "FAILED").containsEntry("error", "browser_closed");
    assertThat(String.valueOf(reply.body().get("note"))).contains("browser_open");
  }
}
