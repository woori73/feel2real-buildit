package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.List;
import java.util.Set;
import org.junit.Test;

/** 글 선택 메뉴 「코디에게」와 외부 AI 비서 앱으로 넘기기. 패키지는 가짜 이름만 쓴다. */
public class CodiHandoffTest {
  static final String PKG_A = "com.example.assistant.a", PKG_B = "com.example.assistant.b";
  static final String TEXT = "다음 주 설명회 일정을 정리해 주세요.";

  @Test
  public void givenSelectedText_whenProcessText_thenSelectionOrigin() {
    // given 다른 앱에서 글을 골라 「코디에게」를 눌렀다
    // when
    var in = CodiHandoff.inbound(CodiHandoff.ACTION_PROCESS_TEXT, "text/plain", null, TEXT);
    // then
    assertEquals(TEXT, in.text());
    assertEquals(CodiHandoff.Origin.SELECTION, in.origin());
  }

  @Test
  public void givenSharedText_whenSend_thenShareOrigin() {
    var in = CodiHandoff.inbound(CodiHandoff.ACTION_SEND, "text/plain", TEXT, null);
    assertEquals(CodiHandoff.Origin.SHARE, in.origin());
    assertEquals(TEXT, in.text());
  }

  @Test
  public void givenBlankTooLongOrOtherAction_whenInbound_thenNothing() {
    // given
    String tooLong = "가".repeat(CodiHandoff.MAX_TEXT + 1);
    // when / then
    assertNull(CodiHandoff.inbound(CodiHandoff.ACTION_PROCESS_TEXT, null, null, "   "));
    assertNull(CodiHandoff.inbound(CodiHandoff.ACTION_PROCESS_TEXT, null, null, tooLong));
    assertNull(CodiHandoff.inbound(CodiHandoff.ACTION_SEND, "image/png", TEXT, null));
    assertNull(CodiHandoff.inbound("android.intent.action.VIEW", "text/plain", TEXT, TEXT));
    assertNotNull(CodiHandoff.inbound(CodiHandoff.ACTION_PROCESS_TEXT, null, null, "가".repeat(CodiHandoff.MAX_TEXT)));
  }

  @Test
  public void givenBothInstalled_whenListing_thenAThenBWithLabels() {
    // given
    Set<String> installed = Set.of(PKG_A, PKG_B);
    // when
    var list = CodiHandoff.assistants(PKG_A, "예시 비서", PKG_B, "", installed::contains);
    // then
    assertEquals(2, list.size());
    assertEquals(CodiHandoff.A, list.get(0).source());
    assertEquals("예시 비서", list.get(0).label());
    assertEquals(CodiHandoff.B, list.get(1).label());
    assertEquals(PKG_B, CodiHandoff.target(CodiHandoff.B, list));
  }

  @Test
  public void givenUnsetOrMissingPackage_whenListing_thenOnlyInstalledOnes() {
    // given B 는 Secrets 에 없고 A 는 설치되지 않았다
    var none = CodiHandoff.assistants(PKG_A, "", "", "", p -> false);
    var onlyB = CodiHandoff.assistants(PKG_A, "", PKG_B, "", PKG_B::equals);
    // then
    assertTrue(none.isEmpty());
    assertEquals(List.of(CodiHandoff.B), onlyB.stream().map(CodiHandoff.Assistant::source).toList());
    assertNull(CodiHandoff.target(CodiHandoff.A, onlyB));
    assertNull(CodiHandoff.target("아무 앱", onlyB));
  }

  @Test
  public void givenSamePackageTwice_whenListing_thenOnce() {
    var list = CodiHandoff.assistants(PKG_A, "", PKG_A, "", p -> true);
    assertEquals(1, list.size());
  }

  @Test
  public void givenCurrentPage_whenShareArrives_thenOwnerOrStudentChatOpens() {
    // given / when / then — 대화 화면이면 그대로, 학생 앱 화면이면 학생 코디, 그 밖은 원장 코디
    assertNull(CodiHandoff.receivePath("/codi"));
    assertNull(CodiHandoff.receivePath("/naesintest/app/codi"));
    assertEquals("/naesintest/app/codi", CodiHandoff.receivePath("/naesintest/app"));
    assertEquals("/naesintest/app/codi", CodiHandoff.receivePath("/naesintest/app/review"));
    assertEquals("/codi", CodiHandoff.receivePath("/codi/settings"));
    assertEquals("/codi", CodiHandoff.receivePath("/naesintest/application"));
    assertEquals("/codi", CodiHandoff.receivePath(null));
  }

  @Test
  public void givenRecentHandoff_whenAnswerReturns_thenHintOnlyInWindow() {
    // given 10:00 에 비서 B 로 넘겼다
    long sent = 1_000_000L;
    // when / then
    assertEquals(CodiHandoff.B, CodiHandoff.hint(CodiHandoff.B, sent, sent + 60_000L));
    assertNull(CodiHandoff.hint(CodiHandoff.B, sent, sent + CodiHandoff.HINT_WINDOW + 1));
    assertNull(CodiHandoff.hint(null, sent, sent));
    assertNull(CodiHandoff.hint(CodiHandoff.B, -1, sent));
  }

  @Test
  public void givenMailMessengerAndAiApps_whenListingAddable_thenOnlyAiAssistantsInInstallOrder() {
    // given 글 공유를 받는 앱: 메일·메신저·메모와 AI 비서 앱이 섞여 있다
    List<String> shareTargets = List.of("com.example.mail", "com.anthropic.claude", "com.example.messenger",
        "com.openai.chatgpt", "com.example.notes", "com.google.android.apps.bard");
    // when
    var list = CodiHandoff.addable(shareTargets, Set.of());
    // then 비서 앱만, 설치 목록 순서대로
    assertEquals(List.of("com.anthropic.claude", "com.openai.chatgpt", "com.google.android.apps.bard"), list);
  }

  @Test
  public void givenAlreadyRegistered_whenListingAddable_thenRegisteredLeftOut() {
    // given ChatGPT 는 이미 등록했다
    List<String> shareTargets = List.of("com.openai.chatgpt", "ai.perplexity.app.android");
    // when
    var list = CodiHandoff.addable(shareTargets, Set.of("com.openai.chatgpt"));
    // then
    assertEquals(List.of("ai.perplexity.app.android"), list);
  }

  @Test
  public void givenBuildConfiguredAssistant_whenListingAddable_thenItCountsAsAssistant() {
    // given 빌드 때 받은 비서 A 는 알려진 목록에 없다
    List<String> shareTargets = List.of(PKG_A, "com.example.mail", PKG_B);
    // when 비서 B 칸이 비어 있어도
    var list = CodiHandoff.addable(shareTargets, Set.of(), PKG_A, "");
    // then
    assertEquals(List.of(PKG_A), list);
  }

  @Test
  public void givenSearchAppOrBlank_whenCheckingAssistant_thenNot() {
    // given / when / then — 구글 검색 앱은 공유가 검색으로 열릴 수 있어 넣지 않는다
    assertFalse(CodiHandoff.isAssistant("com.google.android.googlequicksearchbox"));
    assertFalse(CodiHandoff.isAssistant(""));
    assertFalse(CodiHandoff.isAssistant(null, ""));
    assertTrue(CodiHandoff.isAssistant("com.microsoft.copilot"));
    assertTrue(CodiHandoff.isAssistant("ai.x.grok"));
  }

  @Test
  public void givenSlots_whenChoosingSlot_thenSameAppKeepsSlotElseFirstEmptyElseZero() {
    // given 칸 1·3 이 차 있다
    List<String> slots = java.util.Arrays.asList(PKG_A, "", PKG_B, null, "");
    // when / then
    assertEquals(3, CodiHandoff.slotFor(slots, PKG_B));
    assertEquals(2, CodiHandoff.slotFor(slots, "com.openai.chatgpt"));
    assertEquals(0, CodiHandoff.slotFor(List.of("a", "b", "c", "d", "e"), "com.openai.chatgpt"));
  }

  @Test
  public void givenLabelAndAppName_whenRow_thenNameDotApp() {
    // given / when / then
    assertEquals("제미나이 · Gemini", CodiHandoff.row("제미나이", "Gemini"));
    assertEquals("ChatGPT", CodiHandoff.row("ChatGPT", "ChatGPT"));
    assertEquals("비서 1", CodiHandoff.row("비서 1", null));
  }

  @Test
  public void givenGeminiWithoutShare_whenCandidates_thenLaunchableAssistantAddedAfterShareTargets() {
    // given 제미나이 앱은 글 공유를 받지 않지만 설치돼 있다
    List<String> share = List.of("com.example.mail", "com.openai.chatgpt");
    List<String> launchable = List.of("com.openai.chatgpt", CodiHandoff.GEMINI_PKG);
    // when
    var list = CodiHandoff.addable(CodiHandoff.candidates(share, launchable), Set.of());
    // then 비서 앱만, 중복 없이
    assertEquals(List.of("com.openai.chatgpt", CodiHandoff.GEMINI_PKG), list);
  }

  @Test
  public void givenGeminiAppLaunchable_whenOffering_thenGeminiAppRow() {
    // given 제미나이 앱을 열 수 있다
    boolean installed = true, launchable = true, assist = true;
    // when
    var entry = CodiHandoff.geminiEntry(installed, launchable, assist, Set.of());
    // then
    assertEquals(CodiHandoff.GeminiEntry.BARD, entry);
  }

  @Test
  public void givenGeminiInstalledWithoutLaunchIntent_whenOffering_thenAssistRoute() {
    // given 폴드6 실사용: 제미나이 앱은 설치·로그인돼 있는데 목록에 안 보이던 일(2026-12-11)
    boolean installed = true, launchable = false, assist = true;
    // when
    var entry = CodiHandoff.geminiEntry(installed, launchable, assist, Set.of());
    // then
    assertEquals(CodiHandoff.GeminiEntry.ASSIST, entry);
  }

  @Test
  public void givenNoGeminiAppButGoogleOrAssist_whenOffering_thenAssistRoute() {
    // given / when / then — 삼성 등: 제미나이는 구글 앱·측면 버튼(기본 비서)으로 열린다
    assertEquals(CodiHandoff.GeminiEntry.ASSIST, CodiHandoff.geminiEntry(false, false, true, Set.of()));
    assertEquals(CodiHandoff.GeminiEntry.NONE, CodiHandoff.geminiEntry(false, false, false, Set.of()));
    assertEquals(CodiHandoff.GeminiEntry.NONE, CodiHandoff.geminiEntry(true, false, false, Set.of()));
  }

  @Test
  public void givenGeminiAlreadyRegistered_whenOffering_thenNoRow() {
    // given 앱으로든 기본 비서 칸으로든 이미 등록
    // when / then
    assertEquals(CodiHandoff.GeminiEntry.NONE,
        CodiHandoff.geminiEntry(true, true, true, Set.of(CodiHandoff.GEMINI_PKG)));
    assertEquals(CodiHandoff.GeminiEntry.NONE,
        CodiHandoff.geminiEntry(true, true, true, Set.of(CodiHandoff.ASSIST_DEFAULT)));
  }

  @Test
  public void givenTenSlots_whenAddingTheEleventh_thenFullAndNoSlot() {
    // given 비서 칸 10개(원장 실사용 2026-12-11)
    var slots = new java.util.ArrayList<String>();
    for (int i = 1; i <= 10; i++) slots.add("com.example.app" + i);
    // when
    int slot = CodiHandoff.slotFor(slots, "com.openai.chatgpt");
    // then
    assertEquals(10, CodiHandoff.MAX_ASSISTANTS);
    assertEquals(0, slot);
    assertTrue(CodiHandoff.full(slots));
    assertEquals("비서는 10개까지예요. 하나를 삭제하고 추가해 주세요.", CodiHandoff.FULL_NOTICE);
  }

  @Test
  public void givenFiveUsedOfTen_whenAdding_thenSixthSlotAndNotFull() {
    // given 예전 5칸이 다 찬 기기(칸 1~5 뜻은 그대로)
    var slots = new java.util.ArrayList<String>(List.of("a", "b", "c", "d", "e"));
    while (slots.size() < 10) slots.add("");
    // when
    int slot = CodiHandoff.slotFor(slots, "com.openai.chatgpt");
    // then
    assertEquals(6, slot);
    assertFalse(CodiHandoff.full(slots));
    assertEquals(3, CodiHandoff.slotFor(slots, "c"));
  }

  @Test
  public void givenAppKinds_whenRouting_thenShareOrCopyAndOpen() {
    // given / when / then
    assertEquals(CodiHandoff.Route.SHARE, CodiHandoff.route("com.openai.chatgpt", true));
    assertEquals(CodiHandoff.Route.PASTE_APP, CodiHandoff.route(CodiHandoff.GEMINI_PKG, false));
    assertEquals(CodiHandoff.Route.PASTE_ASSIST, CodiHandoff.route(CodiHandoff.ASSIST_DEFAULT, true));
  }

  @Test
  public void givenDefaultAssistSlot_whenChoosingSlotAndTarget_thenMarkerWorksLikePackage() {
    // given 기본 비서를 칸 2에 등록했다
    List<String> slots = java.util.Arrays.asList(PKG_A, CodiHandoff.ASSIST_DEFAULT, "", "", "");
    var registered = List.of(new CodiHandoff.Assistant("비서 2", CodiHandoff.ASSIST_DEFAULT, CodiHandoff.ASSIST_NAME));
    // when / then — 다시 고르면 같은 칸, 넘기기는 표시값으로 찾는다
    assertEquals(2, CodiHandoff.slotFor(slots, CodiHandoff.ASSIST_DEFAULT));
    assertEquals(CodiHandoff.ASSIST_DEFAULT, CodiHandoff.target("비서 2", registered));
    assertFalse(CodiHandoff.isAssistant(CodiHandoff.GOOGLE_PKG));
  }

  @Test
  public void givenAnyRoute_whenChoosingToast_thenAlwaysMentionsPaste() {
    // given 공유를 받는다고 하고 글을 버리는 앱이 있다
    // when
    String share = CodiHandoff.toast(CodiHandoff.Route.SHARE);
    String paste = CodiHandoff.toast(CodiHandoff.Route.PASTE_APP);
    // then 어느 길이든 붙여넣기 안내가 나간다
    assertTrue(share.contains("붙여넣기"));
    assertTrue(paste.contains("붙여넣기"));
    assertEquals(CodiHandoff.PASTE_TOAST, CodiHandoff.toast(CodiHandoff.Route.PASTE_ASSIST));
  }

  @Test
  public void givenShareScreenLabel_whenShortening_thenOnlyAppNameRemains() {
    // given / when / then
    assertEquals("Muse", CodiHandoff.shortName("Muse에게 질문하기"));
    assertEquals("Claude", CodiHandoff.shortName(" Claude에게 질문하기 "));
    assertEquals("피클", CodiHandoff.shortName("피클"));
    assertEquals("에게 질문하기", CodiHandoff.shortName("에게 질문하기"));
    assertEquals("", CodiHandoff.shortName(null));
  }
}
