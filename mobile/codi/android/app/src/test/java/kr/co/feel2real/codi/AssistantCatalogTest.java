package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class AssistantCatalogTest {

  @Test
  public void givenInstalledApps_whenAvailable_thenOnlyCatalogAssistantsInCatalogOrder() {
    // given: 메시지·드라이브 같은 앱도 설치돼 있다
    Set<String> installed = Set.of("com.google.android.apps.messaging", "com.google.android.apps.bard",
        "com.anthropic.claude", "com.kakao.talk");
    // when
    List<AssistantCatalog.Entry> list = AssistantCatalog.available(installed::contains);
    // then
    assertEquals(2, list.size());
    assertEquals("Claude", list.get(0).name());
    assertEquals("Gemini", list.get(1).name());
  }

  @Test
  public void givenNothingInstalled_whenAvailable_thenEmpty() {
    // given / when / then
    assertTrue(AssistantCatalog.available(pkg -> false).isEmpty());
  }

  @Test
  public void givenPackage_whenLookedUp_thenCatalogEntryOrNull() {
    // given / when / then
    assertEquals("ChatGPT", AssistantCatalog.of("com.openai.chatgpt").name());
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
  public void givenEntry_whenRow_thenNameAndRoleOnTwoLines() {
    // given
    AssistantCatalog.Entry gemini = AssistantCatalog.of("com.google.android.apps.bard");
    // when
    String row = AssistantCatalog.row(gemini);
    // then
    assertEquals("Gemini\n" + gemini.role(), row);
  }

  @Test
  public void givenCatalog_whenChecked_thenPackagesAndNamesUniqueAndRolesPresent() {
    // given
    Set<String> pkgs = new HashSet<>(), names = new HashSet<>();
    // when
    for (AssistantCatalog.Entry e : AssistantCatalog.ALL) {
      assertTrue(pkgs.add(e.pkg()));
      assertTrue(names.add(e.name()));
      assertTrue(!e.role().isBlank());
    }
    // then
    assertTrue(names.contains("Gemini"));
  }
}
