package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser.PhoneWeb;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.FakePortal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.MemoryStore;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

/** 화면 이어받기(PhoneTake)와 비서의 전용 웹 화면(PhoneWeb)을 가짜 휴대폰으로 확인한다. */
class PhoneTakeTest {
  static final String PAGE = """
      {"url":"https://shop.example/","title":"가게","text":"글","elements":[
        {"ref":"e1","role":"link","name":"공지"},{"ref":"e2","role":"button","name":"결제하기","type":"button"},
        {"ref":"e3","role":"button","name":"신청하기","type":"submit"},{"ref":"e4","role":"textbox","name":"비밀번호","type":"password"},
        {"ref":"e5","role":"button","name":"로그인","type":"submit"},{"ref":"e6","role":"textbox","name":"검색어","type":"text"}]}""";
  final JsonMapper json = JsonMapper.builder().build();
  final PhonePortalConnections connections =
      new PhonePortalConnections(new MemoryStore(), InstantSource.fixed(Instant.parse("2027-01-01T00:00:00Z")), 10, 1);
  final FakePortal portal = new FakePortal().attach(connections, 7);
  final PhoneTake take = new PhoneTake(connections);
  final PhoneWeb web = new PhoneWeb(connections);

  @BeforeEach
  void connect() {
    connections.open(7, portal);
    for (String method : List.of("web/open", "web/read", "web/click", "web/type", "web/back")) portal.answer(method, p -> PAGE);
  }

  static PhoneTake.Act act(boolean web, String action, Integer x, Integer y, String text) {
    return new PhoneTake.Act(web, action, x, y, null, null, null, text, null, null);
  }

  Map<String, Object> web(String args) {
    return web.call(7, json.readTree(args), "https://feel2real.co.kr").body();
  }

  @Test
  void givenPersonTapsAndTypes_whenSent_thenMarkedAsPersonAndTextIsNotPlain() {
    // when
    take.act(7, act(false, "tap", 10, 20, null));
    take.act(7, act(false, "text", null, null, "비밀글"));
    // then
    assertThat(portal.methods()).containsExactly("tap", "take/text");
    assertThat(portal.sent).allMatch(sent -> sent.path("params").path("human").asBoolean());
    assertThat(portal.sent.get(1).toString()).doesNotContain("비밀글");
  }

  @Test
  void givenIncompleteOrUnknownAction_whenSent_thenPhoneIsNotTouched() {
    assertThat(take.act(7, act(false, "tap", null, 3, null))).containsEntry("status", "FAILED");
    assertThat(take.act(7, act(false, "swipe", 1, 3, null))).containsEntry("status", "FAILED");
    assertThat(take.act(7, act(false, "app", 1, 3, "x"))).containsEntry("status", "FAILED");
    assertThat(take.act(7, act(true, "open", null, null, "file:///data"))).containsEntry("status", "FAILED");
    assertThat(portal.sent).isEmpty();
  }

  @Test
  void givenFrame_whenRead_thenStateAndPictureAndNothingElse() {
    portal.answer("take/frame", p -> "{\"state\":\"on\",\"width\":968,\"height\":2376,\"image\":\"abc\",\"other\":1}");
    assertThat(take.frame(7, false)).containsKeys("state", "width", "height", "image").doesNotContainKey("other");
    assertThat(portal.methods()).containsExactly("take/frame");
  }

  @Test
  void givenOldAppPausedShareOrNoPhone_whenLooking_thenEachSaysWhatToDo() {
    portal.answer("take/frame", p -> "!unknown_method take/frame");
    assertThat(take.frame(7, false)).containsEntry("status", "UPDATE_NEEDED");
    portal.answer("take/frame", p -> "!share_paused");
    assertThat(String.valueOf(take.frame(7, false).get("message"))).contains("다시 켜");
    assertThat(take.frame(8, false)).containsEntry("status", "NOT_CONNECTED");
    portal.answer("web/open", p -> "!unknown_method web/open");
    assertThat(web("{\"action\":\"open\",\"url\":\"a.kr\"}")).containsEntry("status", "UPDATE_NEEDED");
  }

  @Test
  void givenOtherSite_whenPosting_thenRefused() {
    var controller = new PhoneTakeController(take, List.of("https://feel2real.co.kr"));
    var me = new AuthenticatedPrincipal(7L, "me", "ADMIN");
    var request = new MockHttpServletRequest();
    request.addHeader("Origin", "https://evil.example");
    assertThatThrownBy(() -> controller.frame(me, request, false)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> controller.act(me, request, act(false, "tap", 1, 1, null))).isInstanceOf(AccessDeniedException.class);
    assertThat(portal.sent).isEmpty();
  }

  @Test
  void givenLoginOrPaymentStep_whenAiPresses_thenPersonGetsTakeUrlAndNothingIsPressed() {
    // given
    assertThat(web("{\"action\":\"open\",\"url\":\"shop.example\"}")).containsEntry("takeUrl", "https://feel2real.co.kr/codi/phone/take?view=web");
    // when / then
    for (String step : List.of("{\"action\":\"click\",\"ref\":\"e2\"}", "{\"action\":\"click\",\"ref\":\"e5\"}",
        "{\"action\":\"type\",\"ref\":\"e4\",\"text\":\"x\"}"))
      assertThat(web(step)).containsEntry("status", "HUMAN_REQUIRED").containsEntry("takeUrl", "https://feel2real.co.kr/codi/phone/take?view=web");
    assertThat(portal.methods()).containsExactly("web/open");
  }

  @Test
  void givenApplyButton_whenAiPresses_thenOnlyContinuePressesIt() {
    // given
    web("{\"action\":\"open\",\"url\":\"shop.example\"}");
    // when
    var held = web("{\"action\":\"click\",\"ref\":\"e3\"}");
    // then
    assertThat(held).containsEntry("status", "NEEDS_APPROVAL");
    assertThat(portal.methods()).doesNotContain("web/click");
    assertThat(web("{\"action\":\"continue\",\"pending\":\"" + held.get("pending") + "\"}")).containsEntry("status", "DONE");
    assertThat(portal.methods()).containsExactly("web/open", "web/click", "web/read");
    assertThat(web("{\"action\":\"continue\",\"pending\":\"" + held.get("pending") + "\"}")).containsEntry("status", "EXPIRED");
  }

  @Test
  void givenOrdinaryWork_whenAiUsesWeb_thenGoesStraightThrough() {
    web("{\"action\":\"open\",\"url\":\"shop.example\"}");
    assertThat(web("{\"action\":\"click\",\"ref\":\"e1\"}")).containsEntry("status", "DONE");
    assertThat(web("{\"action\":\"type\",\"ref\":\"e6\",\"text\":\"연필\"}")).containsEntry("status", "DONE");
    assertThat(web("{\"action\":\"close\"}")).containsEntry("status", "DONE");
    assertThat(portal.methods()).containsExactly("web/open", "web/click", "web/type", "web/close");
  }
}
