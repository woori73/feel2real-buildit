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
    // 링크로 못 들어오는 한국 AI 셋은 코디가 앱을 열어 대신 묻는다(가게 주소가 없어도 된다)
    assertThat(catalog.entries()).filteredOn(e -> e.join() == AssistantCatalog.Join.RELAY)
        .extracting(AssistantCatalog.Entry::id).containsExactly("adot-all", "kakao-toktok", "kt-eumcube");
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
  void givenModuAiAssistants_whenReadingMissions_thenEachHasServiceAccessWork() {
    // given: 원장 지시 2026-12-16 — 모두의 AI에는 범용 질문보다 특화된 서비스 접근 임무를 맡긴다
    String missions = AssistantCatalog.MODU_AI_MISSIONS;

    // when
    var catalog = new AssistantCatalog();

    // then: 세 비서 id가 모두 실제 목록에 있고, 각자 서비스 임무가 적혀 있다
    for (String id : java.util.List.of("adot-all", "kakao-toktok", "kt-eumcube")) {
      org.assertj.core.api.Assertions.assertThat(catalog.find(id)).isPresent();
      org.assertj.core.api.Assertions.assertThat(missions).contains(id);
    }
    org.assertj.core.api.Assertions.assertThat(missions)
        .contains("전자증명서", "소상공인 지원사업", "공유누리", "승인 뒤", "대조", "막힌 일은 이 세 비서에게 넘기고");
  }

  @Test
  void givenCatalog_whenReadingStrengths_thenAvailableAssistantsOnlyWithBothSides() {
    // given / when
    String line = AssistantCatalog.strengths();

    // then: 부를 수 있는 비서는 잘하는 일과 아쉬운 점이 함께, 아직 안 나온 비서는 빠진다
    org.assertj.core.api.Assertions.assertThat(line)
        .contains("피클(pickle)=", "Meta Muse(muse)=", "Gemini(gemini)=", "에이닷올(adot-all)=", " / ")
        .doesNotContain("(public-ai)");
  }

  @Test
  void givenNaverWork_whenReadingRoute_thenBudIsTheWayAndOthersAreBlocked() {
    // given / when
    String route = AssistantCatalog.NAVER_ROUTE;

    // then: 원장 실사용 — 버드는 앱 안 브라우저로 네이버에 닿고 다른 비서는 거의 막힘
    org.assertj.core.api.Assertions.assertThat(route).contains("네이버 버드", "앱 안 브라우저", "거의 막혔습니다");
  }

  @Test
  void givenNaverBudReleased_whenReadingCatalog_thenItIsCallableWithItsPlayPackage() {
    // given: 2026-12-16 출시, 원장 실사용 중
    var catalog = new AssistantCatalog();

    // when
    var bud = catalog.find("naver-bud").orElseThrow();

    // then
    org.assertj.core.api.Assertions.assertThat(bud.name()).isEqualTo("네이버 버드");
    org.assertj.core.api.Assertions.assertThat(bud.androidPackage()).isEqualTo("com.naver.nep");
    org.assertj.core.api.Assertions.assertThat(bud.status()).isEqualTo(AssistantCatalog.Status.AVAILABLE);
    org.assertj.core.api.Assertions.assertThat(AssistantCatalog.strengths()).contains("네이버 버드(naver-bud)=");
  }
}
