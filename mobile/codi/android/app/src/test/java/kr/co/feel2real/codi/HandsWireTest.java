package kr.co.feel2real.codi;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.json.JSONObject;
import org.junit.Test;

public class HandsWireTest {
  @Test
  public void givenServerRequest_whenParsed_thenIdMethodParamsRead() {
    // given
    String text = "{\"id\":\"a1\",\"method\":\"tap\",\"params\":{\"x\":300,\"y\":2050}}";
    // when
    HandsWire.Request request = HandsWire.parse(text);
    // then
    assertEquals("a1", request.id);
    assertEquals("tap", request.method);
    assertEquals(2050, request.params.optInt("y"));
  }

  @Test
  public void givenNotificationOrBrokenText_whenParsed_thenNull() {
    // given / when / then
    assertNull(HandsWire.parse("{\"method\":\"events/device\",\"params\":{}}"));
    assertNull(HandsWire.parse("not json"));
  }

  @Test
  public void givenRequestWithoutParams_whenParsed_thenEmptyParams() {
    // given / when
    HandsWire.Request request = HandsWire.parse("{\"id\":\"b\",\"method\":\"packages\"}");
    // then
    assertEquals(0, request.params.length());
  }

  @Test
  public void givenResultAndError_whenWrapped_thenServerReplyShape() throws Exception {
    // given / when
    JSONObject ok = new JSONObject(HandsWire.ok("a1", "ok"));
    JSONObject bad = new JSONObject(HandsWire.error("a2", "no_focused_input"));
    // then
    assertEquals("success", ok.getString("status"));
    assertEquals("ok", ok.getString("result"));
    assertEquals("error", bad.getString("status"));
    assertEquals("no_focused_input", bad.getString("error"));
    assertEquals("a2", bad.getString("id"));
  }

  @Test
  public void givenBase64Korean_whenInputText_thenDecoded() throws Exception {
    // given
    JSONObject params = new JSONObject().put("base64_text",
        Base64.getEncoder().encodeToString("안녕하세요".getBytes(StandardCharsets.UTF_8))).put("clear", true);
    // when / then
    assertEquals("안녕하세요", HandsWire.inputText(params));
    assertEquals("", HandsWire.inputText(new JSONObject().put("base64_text", "%%%")));
  }

  @Test
  public void givenClearFlag_whenTyped_thenReplaceOrAppend() {
    // given / when / then
    assertEquals("새 글", HandsWire.typed("옛 글", "새 글", true));
    assertEquals("옛 글새 글", HandsWire.typed("옛 글", "새 글", false));
  }

  @Test
  public void givenNodeTree_whenConverted_thenServerFieldsAndHiddenChildDropped() throws Exception {
    // given
    HandsWire.Node root = new HandsWire.Node();
    root.className = "android.widget.FrameLayout";
    root.right = 1080;
    root.bottom = 2400;
    HandsWire.Node button = new HandsWire.Node();
    button.className = "android.widget.Button";
    button.text = "보내기";
    button.clickable = true;
    button.left = 900;
    button.top = 2200;
    button.right = 1060;
    button.bottom = 2300;
    HandsWire.Node hidden = new HandsWire.Node();
    hidden.visible = false;
    root.children.add(button);
    root.children.add(hidden);
    // when
    JSONObject tree = HandsWire.tree(root);
    // then
    assertEquals(1, tree.getJSONArray("children").length());
    JSONObject child = tree.getJSONArray("children").getJSONObject(0);
    assertEquals("보내기", child.getString("text"));
    assertTrue(child.getBoolean("isClickable"));
    assertEquals(2200, child.getJSONObject("boundsInScreen").getInt("top"));
  }

  @Test
  public void givenTree_whenState_thenPhoneStateAndScreenBounds() throws Exception {
    // given
    JSONObject tree = new JSONObject().put("className", "x");
    // when
    JSONObject state = HandsWire.state(tree, "카카오톡", "com.kakao.talk", true, 1080, 2400);
    // then
    assertEquals("카카오톡", state.getJSONObject("phone_state").getString("currentApp"));
    assertEquals("com.kakao.talk", state.getJSONObject("phone_state").getString("packageName"));
    assertTrue(state.getJSONObject("phone_state").getBoolean("keyboardVisible"));
    assertEquals(2400, state.getJSONObject("device_context").getJSONObject("screen_bounds").getInt("height"));
    assertEquals("x", state.getJSONObject("a11y_tree").getString("className"));
  }

  @Test
  public void givenBound_whenAccessibility_thenServerOnState() throws Exception {
    // given / when / then
    assertEquals("on", HandsWire.accessibility(true).getString("state"));
    assertEquals("off", HandsWire.accessibility(false).getString("state"));
  }

  @Test
  public void givenFailures_whenRetryDelay_thenGrowsAndCapsAtThirtySeconds() {
    // given / when / then
    assertEquals(2000, HandsWire.retryDelayMs(1));
    assertEquals(16000, HandsWire.retryDelayMs(4));
    assertEquals(30000, HandsWire.retryDelayMs(5));
    assertEquals(30000, HandsWire.retryDelayMs(50));
  }

  @Test
  public void givenEnabledServicesSetting_whenChecked_thenOnlyCodiHandsCounts() {
    // given
    String pkg = "kr.co.feel2real.codi";
    // when / then
    assertTrue(HandsWire.enabled("a/b:" + pkg + "/kr.co.feel2real.codi.CodiHands", pkg));
    assertTrue(HandsWire.enabled(pkg + "/.CodiHands", pkg));
    assertFalse(HandsWire.enabled("kr.co.feel2real.codi.helper/com.mobilerun.portal.service.MobilerunAccessibilityService", pkg));
    assertFalse(HandsWire.enabled(null, pkg));
  }

  @Test
  public void givenSavedLink_whenRead_thenUrlAndTokenOrNullWhenBad() throws Exception {
    // given
    String saved = HandsWire.saveLink("wss://example.kr/ws/phone-portal", "f2rp_abc");
    // when / then
    assertArrayEquals(new String[] {"wss://example.kr/ws/phone-portal", "f2rp_abc"}, HandsWire.readLink(saved));
    assertNull(HandsWire.readLink(HandsWire.saveLink("https://example.kr", "f2rp_abc")));
    assertNull(HandsWire.readLink(HandsWire.saveLink("wss://example.kr/ws/phone-portal", "nope")));
    assertNull(HandsWire.readLink(""));
  }

  @Test
  public void givenClickInOtherAppLongAfterCodi_whenUserTouch_thenCounted() {
    // given / when / then
    assertTrue(HandsWire.userTouch(HandsWire.CLICKED, "com.instagram.android", "kr.co.feel2real.codi", 10_000, 5_000));
    assertTrue(HandsWire.userTouch(HandsWire.LONG_CLICKED, "com.instagram.android", "kr.co.feel2real.codi", 10_000, 0));
  }

  @Test
  public void givenCodiEchoOwnAppOrOtherEvent_whenUserTouch_thenIgnored() {
    // given / when / then: 코디 동작 직후 메아리, 코디 앱 자신(말풍선·승인), 창 바뀜은 사람 손이 아니다
    assertFalse(HandsWire.userTouch(HandsWire.CLICKED, "com.instagram.android", "kr.co.feel2real.codi", 10_000, 9_000));
    assertFalse(HandsWire.userTouch(HandsWire.CLICKED, "kr.co.feel2real.codi", "kr.co.feel2real.codi", 10_000, 0));
    assertFalse(HandsWire.userTouch(32, "com.instagram.android", "kr.co.feel2real.codi", 10_000, 0));
    assertFalse(HandsWire.userTouch(HandsWire.CLICKED, null, "kr.co.feel2real.codi", 10_000, 0));
  }

  @Test
  public void givenActionsAndReads_whenActs_thenOnlyScreenChangingCommands() {
    // given / when / then
    assertTrue(HandsWire.acts("tap"));
    assertTrue(HandsWire.acts("keyboard/input"));
    assertTrue(HandsWire.acts("long_press"));
    assertTrue(HandsWire.acts("keyboard/enter"));
    assertTrue(HandsWire.acts("drag"));
    assertFalse(HandsWire.acts("state"));
    assertFalse(HandsWire.acts("screenshot"));
    assertFalse(HandsWire.acts(null));
  }

  @Test
  public void givenTimes_whenStateTouched_thenMsAgoAddedToPhoneState() throws Exception {
    // given
    JSONObject state = HandsWire.state(null, "인스타그램", "com.instagram.android", false, 1080, 2400);
    // when
    HandsWire.touched(state, HandsWire.msAgo(10_000, 9_000), HandsWire.msAgo(10_000, 0));
    // then
    assertEquals(1000, state.getJSONObject("phone_state").getLong("userTouchMsAgo"));
    assertEquals(-1, state.getJSONObject("phone_state").getLong("codiActionMsAgo"));
  }

  @Test
  public void givenWindowOrContentChangeInOtherApp_whenScreenChange_thenCounted() {
    // given / when / then: 홈 화면 아이콘이 옮겨져 내용이 바뀜
    assertTrue(HandsWire.screenChange(HandsWire.CONTENT_CHANGED, "com.sec.android.app.launcher", "kr.co.feel2real.codi"));
    assertTrue(HandsWire.screenChange(HandsWire.WINDOW_STATE_CHANGED, "com.instagram.android", "kr.co.feel2real.codi"));
    assertTrue(HandsWire.screenChange(HandsWire.WINDOWS_CHANGED, "com.instagram.android", "kr.co.feel2real.codi"));
  }

  @Test
  public void givenClickOwnAppOrStatusBar_whenScreenChange_thenIgnored() {
    // given / when / then: 누르기 이벤트·코디 말풍선·상태 표시줄 시계는 화면 바뀜이 아니다
    assertFalse(HandsWire.screenChange(HandsWire.CLICKED, "com.instagram.android", "kr.co.feel2real.codi"));
    assertFalse(HandsWire.screenChange(HandsWire.CONTENT_CHANGED, "kr.co.feel2real.codi", "kr.co.feel2real.codi"));
    assertFalse(HandsWire.screenChange(HandsWire.CONTENT_CHANGED, "com.android.systemui", "kr.co.feel2real.codi"));
    assertFalse(HandsWire.screenChange(HandsWire.CONTENT_CHANGED, null, "kr.co.feel2real.codi"));
  }

  @Test
  public void givenChangeTime_whenStateChanged_thenMsAgoAdded() throws Exception {
    // given
    JSONObject state = HandsWire.state(null, "홈", "com.sec.android.app.launcher", false, 1080, 2400);
    // when
    HandsWire.changed(state, HandsWire.msAgo(10_000, 9_500));
    // then
    assertEquals(500, state.getJSONObject("phone_state").getLong("screenChangeMsAgo"));
  }

  @Test
  public void givenButtonNames_whenCheckingSend_thenOnlyMessageSendNames() {
    // given 비서 앱들의 단추 이름 / when 전송 단추인가 / then 글 보내기만
    for (String ok : new String[] {"전송", "보내기", "메시지 보내기", "질문 보내기", "메시지 전송", "질문하기", "Send", "Send message"})
      assertTrue(ok, HandsWire.sendLabel(ok));
    for (String no : new String[] {"송금 보내기", "결제하기", "선물 보내기", "삭제", "구독 보내기", "보내기 설정", "", null})
      assertFalse(String.valueOf(no), HandsWire.sendLabel(no));
  }

  @Test
  public void givenFloatingWindows_whenTapping_thenOnlySmallWindowsOverTheSpotCount() {
    // given 영상 작은 창 / when 덮은 자리와 아닌 자리 / then 덮은 자리만
    int[] video = {168, 813, 688, 1204};
    assertTrue(HandsWire.floatsOver(1, video, 400, 1000, 720, 1767));
    assertTrue(HandsWire.floatsOver(3, video, 400, 1000, 720, 1767));
    assertFalse(HandsWire.floatsOver(1, video, 100, 1000, 720, 1767));
    // 키보드(2)·분할선(5)·화면 전체 창은 아님
    assertFalse(HandsWire.floatsOver(2, video, 400, 1000, 720, 1767));
    assertFalse(HandsWire.floatsOver(5, video, 400, 1000, 720, 1767));
    assertFalse(HandsWire.floatsOver(3, new int[] {0, 0, 720, 1767}, 400, 1000, 720, 1767));
  }

  @Test
  public void givenSplitScreen_whenChoosingTypingWindow_thenOnlyFocusedAppOrAssistantWindow() {
    // given 분할화면 창들 / when 글 쓰는 창 고르기 / then 초점 있는 앱·비서 창만(키보드 2·덧창 4·분할선 5는 아님)
    assertTrue(HandsWire.typingWindow(1, true));
    assertTrue(HandsWire.typingWindow(3, true));
    assertFalse(HandsWire.typingWindow(1, false));
    for (int other : new int[] {2, 4, 5}) assertFalse(HandsWire.typingWindow(other, true));
  }

  @Test
  public void givenSetTextRefused_whenDeciding_thenPastes() {
    // given 입력칸이 글 바꾸기를 거절 / when 판단 / then 붙여넣기
    assertTrue(HandsWire.needsPaste(false, "", "", "질문"));
  }

  @Test
  public void givenAcceptedButUnchanged_whenDeciding_thenPastes() {
    // given 받았다고 했지만 빈 칸 그대로(빅스비) / when 판단 / then 붙여넣기
    assertTrue(HandsWire.needsPaste(true, "", "", "질문"));
  }

  @Test
  public void givenTextFormattedByField_whenDeciding_thenNoPaste() {
    // given 입력칸이 글을 다듬어 넣음 / when 판단 / then 다시 넣지 않음(중복 방지)
    assertFalse(HandsWire.needsPaste(true, "", "010-1234", "0101234"));
    assertFalse(HandsWire.needsPaste(true, "", "질문", "질문"));
  }

  @Test
  public void givenTextEnteredTwice_whenChecking_thenOnlyExactDoubleIsFound() {
    // given 늦게 반영된 글 뒤에 붙여넣기까지 됨 / when 확인 / then 똑같이 두 번일 때만
    assertTrue(HandsWire.doubled("서울숲서울숲", "서울숲"));
    assertFalse(HandsWire.doubled("서울숲", "서울숲"));
    assertFalse(HandsWire.doubled("서울숲 공원", "서울숲"));
    assertFalse(HandsWire.doubled("", ""));
  }

  @Test
  public void givenSameTextAlready_whenDeciding_thenNoPaste() {
    // given 이미 같은 글 / when 판단 / then 붙여넣기 안 함
    assertFalse(HandsWire.needsPaste(true, "질문", "질문", "질문"));
  }

  @Test
  public void givenSeveralFields_whenChoosingTarget_thenOnlyExplicitFocusedOne() {
    // given 제목·본문 두 칸 / when 넣을 칸 판단 / then 서버가 고른 칸이고 커서가 그중 하나일 때만
    assertTrue(HandsWire.inputTarget(2, 1, true));
    assertFalse(HandsWire.inputTarget(2, 1, false));
    assertFalse(HandsWire.inputTarget(2, 0, true));
    assertTrue(HandsWire.inputTarget(1, 1, false));
    assertFalse(HandsWire.inputTarget(1, 0, false));
    assertTrue(HandsWire.inputTarget(0, 0, false));
    assertFalse(HandsWire.inputTarget(0, 0, true));
  }

  @Test
  public void givenSendWordInsideButton_whenReadingButton_thenOnlyOneInnerWordCounts() {
    // given
    java.util.List<String> gemini = java.util.List.of("보내기"), mixed = java.util.List.of("보내기", "결제");
    // when / then
    org.junit.Assert.assertEquals("보내기", HandsWire.buttonText("", "", gemini));
    org.junit.Assert.assertEquals("", HandsWire.buttonText("", "", mixed));
    org.junit.Assert.assertEquals("전송", HandsWire.buttonText("전송", "설명", gemini));
    org.junit.Assert.assertEquals("설명", HandsWire.buttonText("", "설명", gemini));
  }

  @Test
  public void givenCommands_whenAskingRing_thenOnlyMovesAndReadsLightIt() {
    // given / when / then
    for (String on : new String[] {"tap", "state", "screenshot", "button/send_approved", "app"})
      org.junit.Assert.assertTrue(on, HandsWire.busy(on));
    for (String off : new String[] {"codi/a11y", "packages", "codi/risk_allowed"})
      org.junit.Assert.assertFalse(off, HandsWire.busy(off));
  }

  @Test
  public void givenMemberApp_whenTalkingToServer_thenItsOwnPackageIsCalledCodi() {
    // given
    String own = "kr.co.feel2real.newstart";
    // when / then
    org.junit.Assert.assertEquals(HandsWire.OUR_APP, HandsWire.toServer(own, own));
    org.junit.Assert.assertEquals("com.kakao.talk", HandsWire.toServer("com.kakao.talk", own));
    org.junit.Assert.assertEquals(own, HandsWire.fromServer(HandsWire.OUR_APP, own));
    org.junit.Assert.assertEquals(HandsWire.OUR_APP, HandsWire.fromServer(HandsWire.OUR_APP, HandsWire.OUR_APP));
  }
}
