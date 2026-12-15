package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class AssistantCatalogTest {
  static AssistantCatalog.Raw raw(String id, String pkg, String ios, String status) {
    return new AssistantCatalog.Raw(id, "비서", "자료 찾기", "긴 글은 나눠 맡겨요", "비서방 링크로 이어져요", pkg, ios, "LINK", status, null, "비서", List.of("Google"));
  }

  static AssistantCatalog.CatalogFile file(List<String> lines, AssistantCatalog.Raw... entries) {
    return new AssistantCatalog.CatalogFile(new AssistantCatalog.Guide("같은 계정으로 바로 시작하기", lines), List.of(entries));
  }

  @Test
  void givenBundledCatalog_whenLoaded_thenAvailableEntriesHaveStoreLinksAndComingEntriesHaveNone() {
    // given / when
    var catalog = new AssistantCatalog();

    // then
    assertThat(catalog.entries()).isNotEmpty();
    assertThat(catalog.view().loginTitle()).isEqualTo("같은 계정으로 바로 시작하기");
    for (var entry : catalog.entries()) {
      if (entry.status() == AssistantCatalog.Status.AVAILABLE && entry.join() != AssistantCatalog.Join.RELAY)
        assertThat(entry.playUrl() != null || entry.iosUrl() != null).as(entry.id()).isTrue();
      if (entry.playUrl() != null)
        assertThat(entry.playUrl()).isEqualTo(AssistantCatalog.PLAY + entry.androidPackage());
      assertThat(entry.loginPlan().stopBefore()).contains("PASSWORD", "ACCOUNT_PICKER", "BIOMETRIC");
    }
    assertThat(catalog.entries()).anyMatch(e -> e.status() == AssistantCatalog.Status.COMING);
    assertThat(catalog.entries()).anyMatch(e -> e.join() == AssistantCatalog.Join.MCP);
    assertThat(catalog.entries()).anyMatch(e -> e.join() == AssistantCatalog.Join.LINK);
    // 링크로 못 들어오는 한국 AI 셋과 제미나이(「태스크」 탭, 2026-12-15)는 코디가 앱을 열어 대신 묻는다(가게 주소가 없어도 된다)
    assertThat(catalog.entries()).filteredOn(e -> e.join() == AssistantCatalog.Join.RELAY)
        .extracting(AssistantCatalog.Entry::id).containsExactly("gemini", "adot-all", "kakao-toktok", "kt-eumcube", "naver-assistant");
  }

  @Test
  void givenBundledGuide_whenRead_thenSaysNoPasswordAndSocialLogin() {
    // given / when
    var lines = String.join(" ", new AssistantCatalog().view().loginLines());

    // then
    assertThat(lines).contains("비밀번호를 묻거나 받거나 저장하지 않아요").contains("카카오로 계속하기");
  }

  @Test
  void givenLoginPlan_whenBuilt_thenOnlyButtonTextsAndNoCredentialFields() {
    // given / when
    var plan = new AssistantCatalog(file(List.of("앱 안에서 로그인해요."),
        raw("demo", "com.example.demo", null, "AVAILABLE"))).find("DEMO").orElseThrow().loginPlan();

    // then
    assertThat(plan.androidPackage()).isEqualTo("com.example.demo");
    assertThat(plan.buttonTexts()).containsExactly("Google로 계속하기", "Google로 로그인", "Continue with Google", "Sign in with Google");
    assertThat(AssistantCatalog.LoginPlan.class.getRecordComponents())
        .extracting(c -> c.getName().toLowerCase()).noneMatch(n -> n.contains("password") || n.contains("account"));
  }

  @Test
  void givenGuideAskingForPassword_whenValidated_thenRejected() {
    // given
    var bad = file(List.of("비밀번호를 여기에 입력해 주세요."), raw("demo", "com.example.demo", null, "AVAILABLE"));

    // when / then
    assertThatThrownBy(() -> new AssistantCatalog(bad)).hasMessageContaining("비밀번호");
  }

  @Test
  void givenBrokenEntries_whenValidated_thenRejected() {
    // given / when / then
    var guide = List.of("앱 안에서 로그인해요.");
    assertThatThrownBy(() -> new AssistantCatalog(file(guide, raw("a", null, null, "AVAILABLE"))))
        .hasMessageContaining("설치 주소");
    assertThatThrownBy(() -> new AssistantCatalog(file(guide, raw("a", "x", null, "AVAILABLE"))))
        .hasMessageContaining("androidPackage");
    assertThatThrownBy(() -> new AssistantCatalog(file(guide, raw("a", null, "https://evil.example/app", "AVAILABLE"))))
        .hasMessageContaining("iosUrl");
    assertThatThrownBy(() -> new AssistantCatalog(file(guide, raw("a", "com.x.y", null, "LATER"))))
        .hasMessageContaining("status");
    assertThatThrownBy(() -> new AssistantCatalog(file(guide, raw("a", "com.x.y", null, "AVAILABLE"),
        raw("a", "com.x.z", null, "AVAILABLE")))).hasMessageContaining("같은 id");
  }

  @Test
  void givenComingEntryWithoutLinks_whenValidated_thenAccepted() {
    // given / when
    var entry = new AssistantCatalog(file(List.of("앱 안에서 로그인해요."), raw("soon", null, null, "coming")))
        .find("soon").orElseThrow();

    // then
    assertThat(entry.status()).isEqualTo(AssistantCatalog.Status.COMING);
    assertThat(entry.playUrl()).isNull();
  }

  @Test
  void givenBundledCatalog_whenLoaded_thenFiveMainAssistantsComeFirst() {
    // given: 원장 지시(2026-12-14) 코디 비서 목록은 Claude·ChatGPT·뮤즈·피클·그록 중심
    var catalog = new AssistantCatalog();

    // when
    var ids = catalog.entries().stream().map(AssistantCatalog.Entry::id).toList();

    // then
    assertThat(ids.subList(0, 5)).containsExactly("claude", "chatgpt", "muse", "pickle", "grok");
    assertThat(catalog.find("muse").orElseThrow().join()).isEqualTo(AssistantCatalog.Join.MCP);
    assertThat(catalog.find("pickle").orElseThrow().join()).isEqualTo(AssistantCatalog.Join.LINK);
    assertThat(catalog.find("grok").orElseThrow().join()).isEqualTo(AssistantCatalog.Join.LINK);
    assertThat(ids).contains("perplexity", "gemini");
  }

  @Test
  void givenBundledPerplexity_whenLoaded_thenReadOnlyJoinAndReadJoinParses() {
    // given / when: 퍼플렉시티 앱은 비서방 링크를 읽기만 한다(2026-12-12 실기기)
    var catalog = new AssistantCatalog();
    var read = new AssistantCatalog(file(List.of("앱 안에서 로그인해요."), new AssistantCatalog.Raw("reader", "비서", "자료 찾기",
        "아쉬운 점", "연결 방식", "com.example.reader", null, "READ", "AVAILABLE", null, "읽는비서", List.of()))).find("reader").orElseThrow();

    // then
    assertThat(catalog.find("perplexity").orElseThrow().join()).isEqualTo(AssistantCatalog.Join.LINK);
    assertThat(read.join()).isEqualTo(AssistantCatalog.Join.READ);
    assertThatThrownBy(() -> new AssistantCatalog(file(List.of("앱 안에서 로그인해요."), new AssistantCatalog.Raw("bad", "비서",
        "자료 찾기", "아쉬운 점", "연결 방식", "com.example.bad", null, "WRITE", "AVAILABLE", null, "비서", List.of())))).hasMessageContaining("join");
  }

  @Test
  void givenBundledCatalog_whenLoaded_thenEveryAssistantHasOneLineStrengthWeaknessAndConnection() {
    // given / when: 코디 첫 화면 비서 목록(원장 지시 2026-12-13)
    var entries = new AssistantCatalog().entries();

    // then
    for (var entry : entries) {
      for (String line : List.of(entry.goodAt(), entry.weakAt(), entry.connectHow())) {
        assertThat(line).as(entry.id()).isNotBlank().hasSizeLessThanOrEqualTo(AssistantCatalog.LINE_LIMIT).doesNotContain("\n");
        assertThat(line).as(entry.id()).doesNotContainPattern("https?://|MCP|/r/");
      }
    }
    assertThat(entries).filteredOn(e -> e.join() == AssistantCatalog.Join.MCP).extracting(AssistantCatalog.Entry::connectHow)
        .allMatch(text -> text.contains("F2R 연결"));
  }

  @Test
  void givenMissingOrSecretAskingWeakness_whenValidated_thenRejected() {
    // given
    var guide = List.of("앱 안에서 로그인해요.");
    var missing = new AssistantCatalog.Raw("a", "비서", "자료 찾기", " ", "링크로 이어져요", "com.x.y", null, "LINK", "AVAILABLE",
        null, "비서", List.of());
    var asking = new AssistantCatalog.Raw("a", "비서", "자료 찾기", "아쉬운 점", "비밀번호를 코디에 알려 주세요", "com.x.y", null,
        "LINK", "AVAILABLE", null, "비서", List.of());

    // when / then
    assertThatThrownBy(() -> new AssistantCatalog(file(guide, missing))).hasMessageContaining("weakAt");
    assertThatThrownBy(() -> new AssistantCatalog(file(guide, asking))).hasMessageContaining("비밀번호");
  }

  @Test
  void givenBundledCatalog_whenPickleAndMuseRead_thenGoodAtNamesWhatTheyActuallyDo() {
    // given: 원장 지시(2026-12-15) 피클·뮤즈가 잘하는 일을 코디가 알고 시키도록
    var catalog = new AssistantCatalog();

    // when
    var pickle = catalog.find("pickle").orElseThrow().goodAt();
    var muse = catalog.find("muse").orElseThrow().goodAt();

    // then
    assertThat(pickle).contains("전화", "예약", "조회");
    assertThat(muse).contains("메일", "일정", "웹 찾기");
  }

  @Test
  void givenBundledCatalog_whenLoaded_thenSevenFixedAndThreeOptionalWithOwnerNames() {
    // given / when
    var catalog = new AssistantCatalog();

    // then: 고정 7곳(네이버 버드 포함), 선택 비서 셋은 원장이 부르는 이름으로
    assertThat(catalog.entries()).filteredOn(e -> e.tier() == AssistantCatalog.Tier.FIXED).extracting(AssistantCatalog.Entry::id)
        .containsExactlyInAnyOrder("adot-all", "kakao-toktok", "kt-eumcube", "pickle", "muse", "gemini", "naver-assistant");
    assertThat(catalog.entries()).filteredOn(e -> e.tier() == AssistantCatalog.Tier.OPTIONAL)
        .extracting(AssistantCatalog.Entry::id, AssistantCatalog.Entry::tierLabel)
        .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("chatgpt", "ChatGPT dots"),
            org.assertj.core.groups.Tuple.tuple("claude", "Claude 듀엣"), org.assertj.core.groups.Tuple.tuple("grok", "그록"));
    assertThat(catalog.find("perplexity").orElseThrow().tier()).isEqualTo(AssistantCatalog.Tier.OTHER);
  }

  @Test
  void givenGemini_whenLoaded_thenRelayThroughTasksTabWithSamePackage() {
    // given / when
    var gemini = new AssistantCatalog().find("gemini").orElseThrow();

    // then
    assertThat(gemini.join()).isEqualTo(AssistantCatalog.Join.RELAY);
    assertThat(gemini.androidPackage()).isEqualTo("com.google.android.apps.bard");
    assertThat(gemini.relayHow()).contains("태스크");
  }

  @Test
  void givenUnknownTier_whenValidating_thenBootStops() {
    // given
    var bad = new AssistantCatalog.Raw("a", "비서", "자료 찾기", "아쉬운 점", "링크로 이어져요", "com.x.y", null, "LINK", "AVAILABLE",
        null, "비서", List.of(), "SOMETIMES", null, null);

    // when / then
    assertThatThrownBy(() -> new AssistantCatalog(file(List.of("앱 안에서 로그인해요."), bad))).hasMessageContaining("tier");
  }

  @Test
  void givenBundledCatalog_whenBirdRead_thenFixedComingRelayWithoutInventedPackage() {
    // given / when
    var bird = new AssistantCatalog().find("naver-assistant").orElseThrow();

    // then: 12월 16일 오후에 나오는 네이버 버드 — 앱 패키지는 아직 몰라 비워 두고(TODO), 나오기 전까지 두 곳 고르기에서 빠진다
    assertThat(bird.name()).isEqualTo("네이버 버드");
    assertThat(bird.tier()).isEqualTo(AssistantCatalog.Tier.FIXED);
    assertThat(bird.status()).isEqualTo(AssistantCatalog.Status.COMING);
    assertThat(bird.join()).isEqualTo(AssistantCatalog.Join.RELAY);
    assertThat(bird.androidPackage()).isNull();
    assertThat(bird.goodAt()).contains("블로그").contains("쇼핑");
  }
}
