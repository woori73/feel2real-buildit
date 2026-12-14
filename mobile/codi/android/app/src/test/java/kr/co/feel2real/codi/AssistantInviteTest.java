package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Map;
import org.junit.Test;

/** 「비서 모으기」 기기 규칙: 설치 확인 범위와 초대 지시문 검사. */
public class AssistantInviteTest {
  static final String LINE = "https://feel2real.co.kr/r/AbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-AbCd 이 링크는 내 F2R 비서방이야. 열어서 글을 끝까지 읽고 의견을 남겨 줘.";

  @Test
  public void givenKnownAndUnknownPackages_whenCheckingInstalled_thenOnlyManifestAssistantsAnswered() {
    // given
    var requested = Arrays.asList("com.openai.chatgpt", "com.example.bank", "com.anthropic.claude", "com.openai.chatgpt");
    // when
    Map<String, Boolean> result = AssistantInvite.installed(requested, pkg -> pkg.equals("com.openai.chatgpt"));
    // then
    assertEquals(2, result.size());
    assertTrue(result.get("com.openai.chatgpt"));
    assertFalse(result.get("com.anthropic.claude"));
    assertFalse(result.containsKey("com.example.bank"));
    assertTrue(AssistantInvite.installed(null, pkg -> true).isEmpty());
  }

  @Test
  public void givenOneLineInvite_whenAllowed_thenTrueOnlyForKnownAssistant() {
    // given / when / then
    assertTrue(AssistantInvite.allowed("ai.perplexity.app.android", LINE));
    assertFalse(AssistantInvite.allowed("com.example.bank", LINE));
    assertFalse(AssistantInvite.allowed(null, LINE));
  }

  @Test
  public void givenSecretOrMultilineOrLongText_whenAllowed_thenRejected() {
    // given
    String pkg = "com.openai.chatgpt";
    // when / then
    assertFalse(AssistantInvite.allowed(pkg, LINE + " 비밀번호: abcd1234"));
    assertFalse(AssistantInvite.allowed(pkg, LINE + " sk-ABCDEFGHIJKLMNOPQRST"));
    assertFalse(AssistantInvite.allowed(pkg, "첫 줄\n둘째 줄"));
    assertFalse(AssistantInvite.allowed(pkg, "가".repeat(AssistantInvite.MAX_TEXT + 1)));
    assertFalse(AssistantInvite.allowed(pkg, "   "));
  }

  @Test
  public void givenKnownOrUnknownPackage_whenStoreUri_thenOnlyKnownAssistantGetsPlayPage() {
    // given
    String pkg = "com.openai.chatgpt";
    // when / then
    assertEquals("market://details?id=com.openai.chatgpt", AssistantInvite.storeUri(pkg, true));
    assertEquals("https://play.google.com/store/apps/details?id=com.openai.chatgpt", AssistantInvite.storeUri(pkg, false));
    assertNull(AssistantInvite.storeUri("com.example.bank", true));
    assertNull(AssistantInvite.storeUri(null, false));
  }

  @Test
  public void givenKnownAssistant_whenStoreTargets_thenPlayDetailsFirstNeverSearch() {
    // given
    String pkg = "ai.perplexity.app.android";
    // when
    String[][] targets = AssistantInvite.storeTargets(pkg);
    // then: Play 앱에 상세 주소를 바로 넘기고, 검색 주소는 없다
    assertEquals(3, targets.length);
    assertArrayEquals(new String[] {"market://details?id=" + pkg, "com.android.vending"}, targets[0]);
    assertArrayEquals(new String[] {"https://play.google.com/store/apps/details?id=" + pkg, "com.android.vending"}, targets[1]);
    assertArrayEquals(new String[] {"https://play.google.com/store/apps/details?id=" + pkg, null}, targets[2]);
    for (String[] target : targets) assertFalse(target[0].contains("search"));
    assertEquals(0, AssistantInvite.storeTargets("com.example.bank").length);
  }
}
