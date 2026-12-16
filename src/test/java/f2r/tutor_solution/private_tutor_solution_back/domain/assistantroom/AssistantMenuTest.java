package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantMenu.Route;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantMenu.State;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalAccess;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AssistantMenuTest {
  final AssistantCatalog catalog = new AssistantCatalog();
  final AssistantRoomPostRepository posts = mock();
  final PhonePortalAccess phone = mock();
  final PhoneTaskRunner phoneTasks = mock();
  final List<Runnable> queued = new ArrayList<>();
  final AssistantMenu menu = new AssistantMenu(catalog, posts, phone, phoneTasks, queued::add);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");

  record Signal(String getLabel, String getClient) implements AssistantRoomPostRepository.ActivitySignal {}

  static PhonePortalAccess.Status helper(boolean online) {
    return new PhonePortalAccess.Status(true, true, true, online, "ab12", null);
  }

  AssistantCatalog.Entry entry(String id) {
    return catalog.find(id).orElseThrow();
  }

  @Test
  void givenPostsLinksAndRelays_whenComputingActive_thenOnlyMatchingAvailableAssistants() {
    // given: 링크 글(방 이름), MCP 글(클라이언트 이름), 코디 전달 글, 쓰인 링크, 모르는 이름
    var signals = List.of(new Signal("제미나이", null), new Signal("내 비서", "claude-ai"),
        new Signal("퍼플렉시티 · 코디 전달", null), new Signal("ChatGPT", null), new Signal("딥시크", null));

    // when
    var active = AssistantMenu.activeIds(catalog.entries(), signals);

    // then
    assertThat(active).containsExactlyInAnyOrder("gemini", "claude", "perplexity", "chatgpt");
  }

  @Test
  void givenNoSignals_whenComputingActive_thenEmpty() {
    // given / when
    var active = AssistantMenu.activeIds(catalog.entries(), List.of(new Signal(null, null), new Signal(" ", "")));

    // then
    assertThat(active).isEmpty();
  }

  @Test
  void givenOneActive_whenListingMine_thenAvailableFirstWithStatesAndHelperFlag() {
    // given
    when(posts.activitySignals(7L)).thenReturn(List.of(new Signal("제미나이", null)));
    when(phone.status(7L)).thenReturn(helper(false));

    // when
    var mine = menu.mine(owner);

    // then
    assertThat(mine.helper()).isFalse();
    var statuses = mine.assistants().stream().map(AssistantMenu.Item::status).toList();
    assertThat(statuses.indexOf(AssistantCatalog.Status.COMING))
        .isGreaterThan(statuses.lastIndexOf(AssistantCatalog.Status.AVAILABLE));
    assertThat(mine.assistants()).filteredOn(i -> i.state() == State.ACTIVE).extracting(AssistantMenu.Item::id)
        .containsExactly("gemini");
    verify(posts, times(1)).activitySignals(7L);
  }

  @Test
  void givenHelperOnline_whenPlanning_thenHelperRouteWithMarketUrl() {
    // given / when
    var plan = AssistantMenu.plan(entry("gemini"), true);

    // then
    assertThat(plan.route()).isEqualTo(Route.HELPER);
    assertThat(plan.marketUrl()).isEqualTo("market://details?id=com.google.android.apps.bard");
    assertThat(plan.playUrl()).startsWith("https://play.google.com/");
  }

  @Test
  void givenNoHelper_whenPlanning_thenUserTapsInstallWithOneLine() {
    // given / when
    var plan = AssistantMenu.plan(entry("gemini"), false);

    // then
    assertThat(plan.route()).isEqualTo(Route.USER);
    assertThat(plan.note()).isEqualTo("설치를 누르면 코디가 이어서 연결해요");
  }

  @Test
  void givenComingAssistant_whenPlanning_thenNothingToInstall() {
    // given / when
    var plan = AssistantMenu.plan(entry("public-ai"), true);

    // then
    assertThat(plan.route()).isEqualTo(Route.NONE);
    assertThat(plan.marketUrl()).isNull();
  }

  @Test
  void givenHelperOnline_whenInstalling_thenFixedInstallStepsQueuedInBackground() {
    // given
    when(phone.status(7L)).thenReturn(helper(true));
    when(phoneTasks.installApp(anyLong(), anyString(), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "ok"));

    // when
    var plan = menu.install(owner, "perplexity");

    // then: 응답은 바로, 작업은 뒤에서. 모델 목표(run)가 아니라 정해진 설치 순서(installApp)
    assertThat(plan.route()).isEqualTo(Route.HELPER);
    assertThat(plan.note()).doesNotContain("알려 드려요");
    verify(phoneTasks, never()).installApp(anyLong(), anyString(), anyString());
    queued.forEach(Runnable::run);
    verify(phoneTasks).installApp(7L, "ai.perplexity.app.android", "Perplexity");
    verify(phoneTasks, never()).run(anyLong(), anyString());
  }

  static AssistantInvites.Invite invite(String pkg) {
    return new AssistantInvites.Invite(null, "perplexity", "Perplexity", AssistantCatalog.Join.READ, "u", "e", "한 줄 지시문", pkg,
        false);
  }

  @Test
  void givenHelperOnline_whenDelivering_thenHelperTypesAndSendsInviteAndRetriesWhileBusy() {
    // given: 설치 작업이 막 끝나는 중이라 처음 한 번은 BUSY
    when(phone.status(7L)).thenReturn(helper(true));
    when(phoneTasks.deliverInvite(7L, "ai.perplexity.app.android", "Perplexity", "한 줄 지시문"))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.BUSY, "busy"))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "ok"));

    // when
    var reply = menu.deliver(owner, invite("ai.perplexity.app.android"));
    queued.forEach(Runnable::run);

    // then
    assertThat(reply.helper()).isTrue();
    verify(phoneTasks, times(2)).deliverInvite(7L, "ai.perplexity.app.android", "Perplexity", "한 줄 지시문");
  }

  @Test
  void givenHelperOfflineOrNoPackage_whenDelivering_thenInviteUnchangedAndNoPhoneTask() {
    // given
    when(phone.status(7L)).thenReturn(helper(false));

    // when
    var offline = menu.deliver(owner, invite("ai.perplexity.app.android"));
    var noPackage = menu.deliver(owner, invite(null));

    // then
    assertThat(offline.helper()).isFalse();
    assertThat(noPackage.helper()).isFalse();
    assertThat(queued).isEmpty();
    verifyNoInteractions(phoneTasks);
  }

  @Test
  void givenCatalog_whenListingMine_thenPerplexityWritesThroughLink() {
    // given
    when(phone.status(7L)).thenReturn(helper(false));

    // when
    var mine = menu.mine(owner);

    // then
    assertThat(mine.assistants()).filteredOn(i -> i.id().equals("perplexity")).extracting(AssistantMenu.Item::join)
        .containsExactly(AssistantCatalog.Join.LINK);
  }

  @Test
  void givenHelperOffline_whenInstalling_thenNoPhoneTask() {
    // given
    when(phone.status(7L)).thenReturn(helper(false));

    // when
    var plan = menu.install(owner, "gemini");

    // then
    assertThat(plan.route()).isEqualTo(Route.USER);
    assertThat(queued).isEmpty();
  }

  @Test
  void givenUnknownAssistant_whenInstalling_thenNotFound() {
    // given / when / then
    assertThatThrownBy(() -> menu.install(owner, "nope")).hasMessageContaining("404");
    verifyNoInteractions(phoneTasks);
  }

  @Test
  void givenHelperOnline_whenInstallFinishes_thenMineShowsInstallingThenInstalledLine() {
    // given
    when(phone.status(7L)).thenReturn(helper(true));
    when(posts.activitySignals(7L)).thenReturn(List.of());
    when(phoneTasks.installApp(7L, "com.google.android.apps.bard", "Gemini"))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "ok"));

    // when
    menu.install(owner, "gemini");
    var before = progressOf(menu.mine(owner), "gemini");
    queued.forEach(Runnable::run);
    var after = progressOf(menu.mine(owner), "gemini");

    // then
    assertThat(before.stage()).isEqualTo(AssistantMenu.Stage.INSTALLING);
    assertThat(after.stage()).isEqualTo(AssistantMenu.Stage.INSTALLED);
    assertThat(after.text()).isEqualTo("Gemini 설치를 마쳤어요. 비서방에 들이는 중이에요.");
    assertThat(progressOf(menu.mine(owner), "claude")).isNull();
  }

  @Test
  void givenHelperStopsAtPriceScreen_whenInstalling_thenStoppedWithReason() {
    // given
    when(phone.status(7L)).thenReturn(helper(true));
    when(posts.activitySignals(7L)).thenReturn(List.of());
    when(phoneTasks.installApp(anyLong(), anyString(), anyString())).thenReturn(PhoneTaskRunner.Result.of(
        PhoneTaskRunner.Status.HUMAN_INPUT, "가격·계정 고르기 화면이라 멈췄어요. 이 화면은 직접 눌러 주세요."));

    // when
    menu.install(owner, "gemini");
    queued.forEach(Runnable::run);

    // then
    var line = progressOf(menu.mine(owner), "gemini");
    assertThat(line.stage()).isEqualTo(AssistantMenu.Stage.STOPPED);
    assertThat(line.text()).contains("직접 눌러 주세요");
  }

  @Test
  void givenAccessibilityOffOnLastTry_whenInstalling_thenUserRouteAndNoPhoneTask() {
    // given: 도우미는 접속했지만 마지막 시도에서 접근성 꺼짐으로 거절됨
    when(phone.status(7L)).thenReturn(helper(true));
    when(phoneTasks.snapshot(7L)).thenReturn(new PhoneTaskRunner.Snapshot(true, true, null, null));

    // when
    var plan = menu.install(owner, "gemini");

    // then
    assertThat(plan.route()).isEqualTo(Route.USER);
    assertThat(queued).isEmpty();
  }

  @Test
  void givenHelperDelivered_whenListingMine_thenInvitedLine() {
    // given
    when(phone.status(7L)).thenReturn(helper(true));
    when(posts.activitySignals(7L)).thenReturn(List.of());
    when(phoneTasks.deliverInvite(anyLong(), anyString(), anyString(), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "ok"));

    // when
    menu.deliver(owner, invite("ai.perplexity.app.android"));
    var inviting = progressOf(menu.mine(owner), "perplexity");
    queued.forEach(Runnable::run);
    var invited = progressOf(menu.mine(owner), "perplexity");

    // then
    assertThat(inviting.stage()).isEqualTo(AssistantMenu.Stage.INVITING);
    assertThat(invited.stage()).isEqualTo(AssistantMenu.Stage.INVITED);
    assertThat(invited.text()).contains("Perplexity에 비서방 지시문을 보냈어요").contains("로그인");
  }

  @Test
  void givenOldProgress_whenTtlPassed_thenDropped() {
    // given
    var clock = new MutableClock(Instant.parse("2026-12-13T00:00:00Z"));
    var timed = new AssistantMenu(catalog, posts, phone, phoneTasks, queued::add, () -> {}, clock);
    when(phone.status(7L)).thenReturn(helper(true));
    when(phoneTasks.installApp(anyLong(), anyString(), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "ok"));
    timed.install(owner, "gemini");

    // when
    clock.now = clock.now.plus(AssistantMenu.PROGRESS_TTL).plus(Duration.ofSeconds(1));

    // then
    assertThat(timed.progressOf(7L)).isEmpty();
  }

  @Test
  void givenResults_whenWritingLines_thenDoneBusyAndReasonsInPlainWords() {
    // given
    var gemini = entry("gemini");
    var invite = invite("ai.perplexity.app.android");

    // when / then
    assertThat(AssistantMenu.installText(gemini, PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "x")))
        .isEqualTo("Gemini 설치를 마쳤어요. 비서방에 들이는 중이에요.");
    assertThat(AssistantMenu.installText(gemini, PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.BUSY, "x")))
        .contains("다른 일을 하는 중");
    assertThat(AssistantMenu.installText(gemini, PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.FAILED, " ")))
        .contains("「설치」를 눌러 주세요");
    assertThat(AssistantMenu.inviteText(invite, null)).contains("「비서방에 들이기」를 다시 눌러 주세요");
    assertThat(AssistantMenu.inviteText(invite, PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.HUMAN_INPUT, "로그인 화면이에요.")))
        .isEqualTo("로그인 화면이에요.");
  }

  @Test
  void givenCatalog_whenListingMine_thenEachItemCarriesWeaknessAndConnection() {
    // given
    when(phone.status(7L)).thenReturn(helper(false));

    // when
    var claude = menu.mine(owner).assistants().stream().filter(i -> i.id().equals("claude")).findFirst().orElseThrow();

    // then
    assertThat(claude.weakAt()).isEqualTo(entry("claude").weakAt());
    assertThat(claude.connectHow()).isEqualTo(entry("claude").connectHow());
    assertThat(claude.progress()).isNull();
  }

  static AssistantMenu.Progress progressOf(AssistantMenu.Mine mine, String id) {
    return mine.assistants().stream().filter(i -> i.id().equals(id)).findFirst().orElseThrow().progress();
  }

  static final class MutableClock extends Clock {
    Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

    @Override
    public java.time.ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  @Test
  void givenHandsBrieflyOfflineButReconnecting_whenCheckingHelper_thenReady() {
    // given: 방금까지 붙어 있던 코디 손이 잠깐 끊겨 스스로 다시 붙는 중
    var status = helper(false);
    when(phone.status(7L)).thenReturn(status);
    when(phone.reconnecting(status)).thenReturn(true);

    // when
    boolean ready = menu.helperReady(7L);

    // then: 사람에게 「직접 물어 주세요」로 넘기지 않는다
    assertThat(ready).isTrue();
  }

  @Test
  void givenHandsOfflineAndNotReconnecting_whenCheckingHelper_thenNotReady() {
    // given
    var status = helper(false);
    when(phone.status(7L)).thenReturn(status);
    when(phone.reconnecting(status)).thenReturn(false);

    // when
    boolean ready = menu.helperReady(7L);

    // then
    assertThat(ready).isFalse();
  }
}
