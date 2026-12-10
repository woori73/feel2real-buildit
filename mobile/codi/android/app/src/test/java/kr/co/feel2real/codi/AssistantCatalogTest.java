package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class AssistantCatalogTest {

  private static List<String> names(List<AssistantCatalog.Entry> list) {
    return list.stream().map(AssistantCatalog.Entry::name).toList();
  }

  @Test
  public void givenInstalledApps_whenAvailable_thenOnlyAssistantsInOwnerOrder() {
    // given: 메시지·카카오톡 같은 일반 앱도 설치돼 있다
    Set<String> installed = Set.of("com.google.android.apps.messaging", "com.anthropic.claude",
        "com.google.android.apps.bard", "com.kakao.talk", "com.openai.chatgpt");
    // when
    List<AssistantCatalog.Entry> list = AssistantCatalog.available(installed::contains);
    // then
    assertEquals(List.of("제미나이", "챗GPT", "클로드"), names(list));
  }

  @Test
  public void givenNothingInstalled_whenAvailable_thenEmpty() {
    // given / when / then
    assertTrue(AssistantCatalog.available(pkg -> false).isEmpty());
  }

  @Test
  public void givenLauncherIcons_whenAvailable_thenNameOnlyAssistantsFoundByExactIconNameInOrder() {
    // given: 패키지 이름은 모르고 홈 화면 아이콘 이름만 안다(가짜 패키지)
    List<AssistantCatalog.Launcher> launchers = List.of(
        new AssistantCatalog.Launcher("com.example.pickle", " 피클 "),
        new AssistantCatalog.Launcher("com.example.notes", "Muse 노트"),
        new AssistantCatalog.Launcher("com.example.muse", "Muse"),
        new AssistantCatalog.Launcher("com.example.public", "모두의AI"),
        new AssistantCatalog.Launcher("com.anthropic.claude", "Claude"));
    Set<String> installed = Set.of("com.example.pickle", "com.example.notes", "com.example.muse", "com.example.public",
        "com.anthropic.claude", "com.google.android.apps.bard");
    // when
    List<AssistantCatalog.Entry> list = AssistantCatalog.available(installed::contains, launchers);
    // then
    assertEquals(List.of("제미나이", "뮤즈", "피클", "모두의 AI 비서", "클로드"), names(list));
    assertEquals("com.example.muse", list.get(1).pkg());
  }

  @Test
  public void givenPublicAssistantNotYetInstalled_whenAvailable_thenHiddenUntilInstalled() {
    // given: 출시 전
    List<AssistantCatalog.Launcher> before = List.of();
    List<AssistantCatalog.Launcher> after = List.of(new AssistantCatalog.Launcher("com.example.public", "모두의 AI 비서"));
    // when / then
    assertFalse(names(AssistantCatalog.available(pkg -> true, before)).contains("모두의 AI 비서"));
    assertTrue(names(AssistantCatalog.available(pkg -> true, after)).contains("모두의 AI 비서"));
  }

  @Test
  public void givenNamedAppCannotTakeText_whenAvailable_thenLeftOut() {
    // given
    List<AssistantCatalog.Launcher> launchers = List.of(new AssistantCatalog.Launcher("com.example.muse", "뮤즈"));
    // when
    List<AssistantCatalog.Entry> list = AssistantCatalog.available(pkg -> false, launchers);
    // then
    assertTrue(list.isEmpty());
  }

  @Test
  public void givenPackageAndLabel_whenMatched_thenPackageFirstThenExactNameOrAliasElseNull() {
    // given / when / then
    assertEquals("제미나이", AssistantCatalog.match("com.google.android.apps.bard", "Muse").name());
    assertEquals("뮤즈", AssistantCatalog.match("com.example.muse", "Muse").name());
    assertEquals("피클", AssistantCatalog.match("com.example.pickle", "Pickle").name());
    assertEquals("모두의 AI 비서", AssistantCatalog.match("com.example.public", "모두의 AI").name());
    assertNull(AssistantCatalog.match("com.example.other", "Muse Music"));
    assertNull(AssistantCatalog.match("com.example.other", "Claude"));
    assertNull(AssistantCatalog.match("com.example.other", null));
    assertNull(AssistantCatalog.match(null, "Muse"));
  }

  @Test
  public void givenPackage_whenLookedUp_thenKoreanNameOrNull() {
    // given / when / then
    assertEquals("챗GPT", AssistantCatalog.of("com.openai.chatgpt").name());
    assertNull(AssistantCatalog.of("com.kakao.talk"));
    assertNull(AssistantCatalog.of(null));
  }

  @Test
  public void givenShareOrLaunchSupport_whenRouted_thenShareFirstThenPasteElseNone() {
    // given / when / then
    assertEquals(AssistantCatalog.Route.SHARE, AssistantCatalog.route(true, true));
    assertEquals(AssistantCatalog.Route.SHARE, AssistantCatalog.route(true, false));
    assertEquals(AssistantCatalog.Route.PASTE, AssistantCatalog.route(false, true));
    assertNull(AssistantCatalog.route(false, false));
  }

  @Test
  public void givenEntry_whenRow_thenKoreanNameDashRole() {
    // given
    AssistantCatalog.Entry gemini = AssistantCatalog.of("com.google.android.apps.bard");
    // when
    String row = AssistantCatalog.row(gemini);
    // then
    assertEquals("제미나이 — " + gemini.role(), row);
  }

  @Test
  public void givenCatalog_whenChecked_thenOwnerOrderAndUniqueNamesAndPackages() {
    // given
    Set<String> pkgs = new HashSet<>(), called = new HashSet<>();
    // when
    for (AssistantCatalog.Spec s : AssistantCatalog.SPECS) {
      if (s.pkg() != null) assertTrue(pkgs.add(s.pkg()));
      assertTrue(called.add(s.name()));
      for (String alias : s.aliases()) assertTrue(called.add(alias));
      assertFalse(s.role().isBlank());
    }
    // then
    assertEquals(List.of("제미나이", "뮤즈", "피클", "모두의 AI 비서", "챗GPT", "클로드", "코파일럿", "퍼플렉시티", "딥시크", "그록"),
        AssistantCatalog.SPECS.stream().map(AssistantCatalog.Spec::name).toList());
  }

  @Test
  public void givenSomeInstalled_whenChoices_thenAllInOrderWithInstallOrUpcomingRows() {
    // given: 클로드만 설치
    Set<String> installed = Set.of("com.anthropic.claude");
    // when
    List<AssistantCatalog.Choice> choices = AssistantCatalog.choices(installed::contains, List.of());
    // then
    assertEquals(AssistantCatalog.SPECS.size(), choices.size());
    assertEquals("제미나이 — 설치하기", AssistantCatalog.row(choices.get(0)));
    assertEquals("뮤즈 — 설치하기", AssistantCatalog.row(choices.get(1)));
    assertEquals("모두의 AI 비서 — 출시 예정", AssistantCatalog.row(choices.get(3)));
    assertTrue(AssistantCatalog.row(choices.get(5)).startsWith("클로드 — 긴 글"));
  }

  @Test
  public void givenUpcomingAppInstalled_whenChoices_thenShownAsAssistantNotUpcoming() {
    // given
    List<AssistantCatalog.Launcher> launchers = List.of(new AssistantCatalog.Launcher("com.example.public", "모두의 AI"));
    // when
    AssistantCatalog.Choice publicAi = AssistantCatalog.choices(pkg -> true, launchers).get(3);
    // then
    assertEquals("com.example.public", publicAi.entry().pkg());
    assertEquals("모두의 AI 비서 — 공공 서비스·정부 지원 안내", AssistantCatalog.row(publicAi));
  }

  @Test
  public void givenSpec_whenStoreLinks_thenMarketThenWebAndNoneForUpcoming() {
    // given
    AssistantCatalog.Spec gemini = AssistantCatalog.SPECS.get(0), pickle = AssistantCatalog.SPECS.get(2),
        publicAi = AssistantCatalog.SPECS.get(3);
    // when / then
    assertEquals(List.of("market://details?id=com.google.android.apps.bard",
        "https://play.google.com/store/apps/details?id=com.google.android.apps.bard"), AssistantCatalog.storeLinks(gemini));
    List<String> search = AssistantCatalog.storeLinks(pickle);
    assertTrue(search.get(0).startsWith("market://search?q=") && search.get(0).endsWith("&c=apps"));
    assertTrue(search.get(1).startsWith("https://play.google.com/store/search?q="));
    assertFalse(search.get(0).contains(" "));
    assertTrue(AssistantCatalog.storeLinks(publicAi).isEmpty());
  }

  @Test
  public void givenInstalledAssistants_whenPickingFromSheet_thenOnlyListedAppIsAccepted() {
    // given: 설치된 비서는 클로드 하나, 카카오톡은 비서가 아니다
    List<AssistantCatalog.Entry> installed = AssistantCatalog.available(Set.of("com.anthropic.claude", "com.kakao.talk")::contains);
    // when
    AssistantCatalog.Entry claude = AssistantCatalog.pick(installed, "com.anthropic.claude");
    AssistantCatalog.Entry kakao = AssistantCatalog.pick(installed, "com.kakao.talk");
    // then
    assertEquals("클로드", claude.name());
    assertNull(kakao);
    assertNull(AssistantCatalog.pick(installed, null));
    assertNull(AssistantCatalog.pick(installed, " "));
  }

  @Test
  public void givenSavedSlots_whenChoosingSlot_thenSameAppKeepsItsSlotNewAppTakesFirstEmptyFullIsZero() {
    // given
    List<String> saved = List.of("com.openai.chatgpt", "", "com.anthropic.claude", "", "");
    List<String> full = List.of("a", "b", "c", "d", "e");
    // when / then
    assertEquals(3, AssistantCatalog.slot(saved, "com.anthropic.claude"));
    assertEquals(2, AssistantCatalog.slot(saved, "com.google.android.apps.bard"));
    assertEquals(0, AssistantCatalog.slot(full, "com.anthropic.claude"));
    assertEquals(5, AssistantCatalog.slot(List.of("a", "b", "c", "d", ""), "x"));
  }
}
