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
        new Signal("퍼플렉시티 · 코디 전달", null), new Signal("ChatGPT", null), new Signal("그록", null));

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
  void givenEntry_whenBuildingGoal_thenOnlyFreeInstallAndStopRules() {
    // given / when
    String goal = AssistantMenu.installGoal(entry("perplexity"));

    // then
    assertThat(goal).contains("ai.perplexity.app.android", "무료 「설치」 단추 하나만", "가격", "결제", "계정 고르기", "비밀번호",
        "멈춰", "「코디」 앱으로 돌아와");
  }

  @Test
  void givenHelperOnline_whenInstalling_thenPhoneTaskQueuedInBackground() {
    // given
    when(phone.status(7L)).thenReturn(helper(true));
    when(phoneTasks.run(anyLong(), anyString())).thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "ok"));

    // when
    var plan = menu.install(owner, "gemini");

    // then: 응답은 바로, 작업은 뒤에서
    assertThat(plan.route()).isEqualTo(Route.HELPER);
    verifyNoInteractions(phoneTasks);
    queued.forEach(Runnable::run);
    var goal = ArgumentCaptor.forClass(String.class);
    verify(phoneTasks).run(eq(7L), goal.capture());
    assertThat(goal.getValue()).contains("com.google.android.apps.bard");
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
}
