package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CodiPhoneSurveySummaryTest {
  static CodiPhoneSurveySummary.Upload fold6(List<CodiPhoneSurveySummary.App> apps) {
    return new CodiPhoneSurveySummary.Upload("samsung", "samsung", "SM-F956N", "15", 35, "7.0", "0.4.47", apps,
        Map.of("samsungNotes", true, "contacts", true, "phone", true, "bixby", true, "gemini", true, "galaxyAi", true,
            "unknownKey", true), true);
  }

  static List<CodiPhoneSurveySummary.App> apps() {
    return List.of(new CodiPhoneSurveySummary.App("에이닷", "com.skt.example.adot"),
        new CodiPhoneSurveySummary.App("카카오톡", "com.kakao.talk"),
        new CodiPhoneSurveySummary.App("Gemini", "com.google.android.apps.bard"),
        new CodiPhoneSurveySummary.App("ChatGPT", "com.openai.chatgpt"),
        new CodiPhoneSurveySummary.App("Claude", "com.anthropic.claude"),
        new CodiPhoneSurveySummary.App("계산기", "com.sec.android.app.popupcalculator"));
  }

  @Test
  void givenRawUpload_whenClean_thenKeepsOnlyPackageShapedUniqueAppsAndKnownBuiltIns() {
    // given
    var raw = new ArrayList<>(apps());
    raw.add(new CodiPhoneSurveySummary.App("나쁜 값", "not a package"));
    raw.add(new CodiPhoneSurveySummary.App("중복", "com.kakao.talk"));
    raw.add(new CodiPhoneSurveySummary.App(null, "com.example.nolabel"));
    // when
    var clean = CodiPhoneSurveySummary.clean(fold6(raw));
    // then
    assertThat(clean.apps()).extracting(CodiPhoneSurveySummary.App::pkg).doesNotContain("not a package")
        .containsOnlyOnce("com.kakao.talk").contains("com.example.nolabel");
    assertThat(clean.apps()).filteredOn(a -> a.pkg().equals("com.example.nolabel")).first()
        .extracting(CodiPhoneSurveySummary.App::label).isEqualTo("com.example.nolabel");
    assertThat(clean.builtIns()).doesNotContainKey("unknownKey").containsKey("samsungNotes");
    assertThat(clean.scanGalaxyAi()).isNull();
  }

  @Test
  void givenNullUpload_whenClean_thenRejected() {
    // given / when / then
    assertThatThrownBy(() -> CodiPhoneSurveySummary.clean(null)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenTooManyApps_whenClean_thenCappedAt500() {
    // given
    var many = new ArrayList<CodiPhoneSurveySummary.App>();
    for (int i = 0; i < 700; i++) many.add(new CodiPhoneSurveySummary.App("앱" + i, "com.example.app" + i));
    // when
    var clean = CodiPhoneSurveySummary.clean(fold6(many));
    // then
    assertThat(clean.apps()).hasSize(CodiPhoneSurveySummary.MAX_APPS);
  }

  @Test
  void givenSamsungOrOther_whenSamsung_thenByManufacturerOrBrand() {
    // given / when / then
    assertThat(CodiPhoneSurveySummary.samsung(fold6(List.of()))).isTrue();
    assertThat(CodiPhoneSurveySummary.samsung(new CodiPhoneSurveySummary.Upload("Google", "google", "Pixel 9", "15", 35,
        null, null, List.of(), Map.of(), null))).isFalse();
    assertThat(CodiPhoneSurveySummary.samsung(null)).isFalse();
  }

  @Test
  void givenTaskResultLines_whenFeatures_thenNamesAndOnOff() {
    // given
    String read = "Galaxy AI 목록을 읽었어요.\n- 실시간 통역: 켜짐\n2. 노트 어시스트: 꺼짐\n글쓰기 어시스트 : -\n실시간 통역: 꺼짐\n그 밖의 설명 줄";
    // when
    var features = CodiPhoneSurveySummary.features(read);
    // then
    assertThat(features).containsExactly(new CodiPhoneSurveySummary.Feature("실시간 통역", true),
        new CodiPhoneSurveySummary.Feature("노트 어시스트", false),
        new CodiPhoneSurveySummary.Feature("글쓰기 어시스트", null));
    assertThat(CodiPhoneSurveySummary.features("Galaxy AI 화면 없음")).isEmpty();
    assertThat(CodiPhoneSurveySummary.features(null)).isEmpty();
  }

  @Test
  void givenInstalledApps_whenAssistants_thenKnownAssistantsInFixedOrder() {
    // given / when
    var names = CodiPhoneSurveySummary.assistants(apps());
    // then
    assertThat(names).containsExactly("에이닷", "카카오톡", "Gemini", "ChatGPT", "Claude");
  }

  @Test
  void givenFold6WithGalaxyAi_whenSummary_thenIncludesDeviceBuiltInsGalaxyItemsAndAssistantsWithin600() {
    // given
    var upload = CodiPhoneSurveySummary.clean(fold6(apps()));
    var galaxy = List.of(new CodiPhoneSurveySummary.Feature("실시간 통역", true),
        new CodiPhoneSurveySummary.Feature("노트 어시스트", false));
    // when
    String text = CodiPhoneSurveySummary.summary(upload, galaxy, Instant.parse("2026-12-18T01:00:00Z"));
    // then
    assertThat(text.length()).isLessThanOrEqualTo(CodiPhoneSurveySummary.LIMIT);
    assertThat(text).startsWith("\n[이 휴대폰]").contains("2026-12-18").contains("SM-F956N").contains("Android 15")
        .contains("One UI 7.0").contains("삼성 휴대폰").contains("삼성 노트").contains("빅스비")
        .contains("Galaxy AI: 실시간 통역 켜짐, 노트 어시스트 꺼짐").contains("에이닷, 카카오톡, Gemini, ChatGPT, Claude")
        .contains("설치 앱 6개").doesNotContain("제미나이");
  }

  @Test
  void givenVeryLongGalaxyList_whenSummary_thenShortenedTo600AndKeepsFirstItems() {
    // given
    var upload = CodiPhoneSurveySummary.clean(fold6(apps()));
    var galaxy = new ArrayList<CodiPhoneSurveySummary.Feature>();
    for (int i = 0; i < 30; i++) galaxy.add(new CodiPhoneSurveySummary.Feature("아주 긴 이름의 갤럭시 기능 번호 " + i, i % 2 == 0));
    // when
    String text = CodiPhoneSurveySummary.summary(upload, galaxy, Instant.parse("2026-12-18T01:00:00Z"));
    // then
    assertThat(text.length()).isLessThanOrEqualTo(600);
    assertThat(text).contains("아주 긴 이름의 갤럭시 기능 번호 0 켜짐").contains(" 외 ").contains("AI 비서·자주 쓰는 앱");
  }

  @Test
  void givenNoSurvey_whenSummary_thenEmpty() {
    // given / when / then
    assertThat(CodiPhoneSurveySummary.summary(null, List.of(), null)).isEmpty();
  }

  @Test
  void givenControlCharsAndLongText_whenText_thenCleanedAndClipped() {
    // given / when / then
    assertThat(CodiPhoneSurveySummary.text(" a\u0000b  c ", 10)).isEqualTo("a b c");
    assertThat(CodiPhoneSurveySummary.text("abcdef", 3)).isEqualTo("abc");
    assertThat(CodiPhoneSurveySummary.text("   ", 3)).isNull();
    var builtIns = new HashMap<String, Boolean>();
    builtIns.put("phone", null);
    assertThat(CodiPhoneSurveySummary.clean(new CodiPhoneSurveySummary.Upload(null, null, null, null, 0, null, null,
        null, builtIns, null)).builtIns()).isEmpty();
  }
}
