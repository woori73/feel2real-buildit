package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** 말로 앱 찾아 켜기: 기기 안 이름 맞추기. 앱 목록은 시험용 예시다. */
public class AppMatcherTest {
  private static final List<AppMatcher.App> PHONE =
      Arrays.asList(
          new AppMatcher.App("배달의민족", "com.example.baemin"),
          new AppMatcher.App("쿠팡이츠", "com.example.eats"),
          new AppMatcher.App("카카오톡", "com.example.talk"),
          new AppMatcher.App("카카오맵", "com.example.kmap"),
          new AppMatcher.App("NAVER 지도", "com.example.nmap"),
          new AppMatcher.App("KB스타뱅킹", "com.example.kb"),
          new AppMatcher.App("토스", "com.example.toss"),
          new AppMatcher.App("YouTube", "com.example.yt"),
          new AppMatcher.App("YouTube Music", "com.example.ytm"),
          new AppMatcher.App("카메라", "com.example.camera"));

  private static List<String> labels(AppMatcher.Result result) {
    List<String> out = new ArrayList<>();
    for (AppMatcher.App app : result.apps) out.add(app.label);
    return out;
  }

  @Test
  public void givenExactName_whenMatch_thenOpensThatApp() {
    // given
    String spoken = "카카오맵";
    // when
    AppMatcher.Result result = AppMatcher.match(spoken, PHONE);
    // then
    assertEquals(AppMatcher.Kind.OPEN, result.kind);
    assertEquals("com.example.kmap", result.apps.get(0).key);
  }

  @Test
  public void givenRequestWordsAndSpaces_whenMatch_thenStripsThemAndOpens() {
    // given
    String spoken = "카카오 맵 좀 켜 줘";
    // when
    AppMatcher.Result result = AppMatcher.match(spoken, PHONE);
    // then
    assertEquals(AppMatcher.Kind.OPEN, result.kind);
    assertEquals("카카오맵", result.apps.get(0).label);
  }

  @Test
  public void givenShortNicknames_whenMatch_thenAliasesFindFullNames() {
    // given / when
    AppMatcher.Result baemin = AppMatcher.match("배민 열어 줘", PHONE);
    AppMatcher.Result talk = AppMatcher.match("카톡", PHONE);
    AppMatcher.Result naver = AppMatcher.match("네이버 지도 켜 줘", PHONE);
    // then
    assertEquals(Arrays.asList("배달의민족"), labels(baemin));
    assertEquals(AppMatcher.Kind.OPEN, baemin.kind);
    assertEquals(Arrays.asList("카카오톡"), labels(talk));
    assertEquals(Arrays.asList("NAVER 지도"), labels(naver));
  }

  @Test
  public void givenKoreanNameForEnglishLabel_whenMatch_thenExactBeforeContains() {
    // given: 「유튜브」는 YouTube 로, YouTube Music 은 후보에 넣지 않는다(같은 이름이 먼저).
    String spoken = "유튜브 틀어";
    // when
    AppMatcher.Result result = AppMatcher.match("유튜브", PHONE);
    // then
    assertEquals(AppMatcher.Kind.OPEN, result.kind);
    assertEquals("YouTube", result.apps.get(0).label);
    assertTrue(AppMatcher.spokenName(spoken).startsWith("유튜브"));
  }

  @Test
  public void givenCategoryWord_whenSeveralInstalled_thenOffersCandidates() {
    // given
    String spoken = "배달앱 켜 줘";
    // when
    AppMatcher.Result result = AppMatcher.match(spoken, PHONE);
    // then
    assertEquals(AppMatcher.Kind.CHOOSE, result.kind);
    assertEquals(Arrays.asList("배달의민족", "쿠팡이츠"), labels(result));
  }

  @Test
  public void givenBankCategory_whenMatch_thenBankAppsOnly() {
    // given
    String spoken = "은행 앱 열어 줘";
    // when
    AppMatcher.Result result = AppMatcher.match(spoken, PHONE);
    // then
    assertEquals(AppMatcher.Kind.CHOOSE, result.kind);
    assertEquals(Arrays.asList("KB스타뱅킹", "토스"), labels(result));
  }

  @Test
  public void givenCategoryWithOneInstalled_whenMatch_thenOpensIt() {
    // given
    List<AppMatcher.App> phone = Arrays.asList(new AppMatcher.App("요기요", "com.example.yogiyo"),
        new AppMatcher.App("카메라", "com.example.camera"));
    // when
    AppMatcher.Result result = AppMatcher.match("배달 앱", phone);
    // then
    assertEquals(AppMatcher.Kind.OPEN, result.kind);
    assertEquals("요기요", result.apps.get(0).label);
  }

  @Test
  public void givenPartOfName_whenMatch_thenContainsMatchesAll() {
    // given: 「카카오」는 카카오톡·카카오맵 둘 다.
    String spoken = "카카오";
    // when
    AppMatcher.Result result = AppMatcher.match(spoken, PHONE);
    // then
    assertEquals(AppMatcher.Kind.CHOOSE, result.kind);
    assertEquals(Arrays.asList("카카오맵", "카카오톡"), labels(result));
  }

  @Test
  public void givenUnknownOrEmptyName_whenMatch_thenNone() {
    // given / when
    AppMatcher.Result unknown = AppMatcher.match("없는앱이름", PHONE);
    AppMatcher.Result empty = AppMatcher.match("  ", PHONE);
    AppMatcher.Result noApps = AppMatcher.match("카카오맵", new ArrayList<AppMatcher.App>());
    // then
    assertEquals(AppMatcher.Kind.NONE, unknown.kind);
    assertEquals(AppMatcher.Kind.NONE, empty.kind);
    assertEquals(AppMatcher.Kind.NONE, noApps.kind);
    assertTrue(AppMatcher.notFound("없는앱이름").contains("찾지 못했어요"));
  }

  @Test
  public void givenManyCandidates_whenMatch_thenCappedAndDuplicatesRemoved() {
    // given: 같은 패키지가 두 번(실행 화면 두 개) 나와도 한 번만, 후보는 최대 6개.
    List<AppMatcher.App> phone = new ArrayList<>();
    for (int i = 0; i < 9; i++) phone.add(new AppMatcher.App("예시뱅크" + i, "com.example.bank" + i));
    phone.add(new AppMatcher.App("예시뱅크0", "com.example.bank0"));
    // when
    AppMatcher.Result result = AppMatcher.match("은행", phone);
    // then
    assertEquals(AppMatcher.Kind.CHOOSE, result.kind);
    assertEquals(AppMatcher.MAX_CANDIDATES, result.apps.size());
    assertEquals("예시뱅크0", result.apps.get(0).label);
  }

  @Test
  public void givenSpokenText_whenNormalize_thenLowercaseWithoutSpacesOrMarks() {
    // given / when / then
    assertEquals("naver지도", AppMatcher.normalize(" NAVER  지도! "));
    assertEquals("배달", AppMatcher.spokenName("배달앱을 켜 주세요"));
    assertEquals("마을", AppMatcher.spokenName("마을"));
    assertEquals("카메라 열었습니다.", AppMatcher.opened("카메라"));
  }

  @Test
  public void givenKnownAppNotInstalled_whenStore_thenPlayStoreDetailsByPackage() {
    // given: 이 휴대폰에 없는 「배민」
    String spoken = "배민 켜 줘";
    // when
    AppMatcher.Store store = AppMatcher.store(spoken);
    // then
    assertEquals(AppMatcher.Kind.NONE, AppMatcher.match(spoken, Arrays.asList(new AppMatcher.App("카메라", "com.example.camera"))).kind);
    assertEquals("market://details?id=com.sampleapp", store.market);
    assertEquals("https://play.google.com/store/apps/details?id=com.sampleapp", store.web);
  }

  @Test
  public void givenUnknownName_whenStore_thenPlayStoreSearchWithSpokenName() {
    // given
    String spoken = "예시 가계부 열어 줘";
    // when
    AppMatcher.Store store = AppMatcher.store(spoken);
    // then
    assertEquals("market://search?q=%EC%98%88%EC%8B%9C%EA%B0%80%EA%B3%84%EB%B6%80&c=apps", store.market);
    assertTrue(store.web.startsWith("https://play.google.com/store/search?q="));
  }

  @Test
  public void givenCategoryWordOrEmpty_whenStore_thenSearchCategoryAppOrNothing() {
    // given / when
    AppMatcher.Store category = AppMatcher.store("배달앱 켜 줘");
    AppMatcher.Store empty = AppMatcher.store("  ");
    // then
    assertEquals("market://search?q=%EB%B0%B0%EB%8B%AC%20%EC%95%B1&c=apps", category.market);
    assertEquals(null, empty);
  }
}
