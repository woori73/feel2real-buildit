package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

class CodiAskAssistantsTest {
  static final Instant T0 = Instant.parse("2026-12-13T05:00:00Z");
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final AssistantCatalog catalog = new AssistantCatalog();
  final AssistantRoomService rooms = mock(AssistantRoomService.class);
  final AssistantRoomLinks links = mock(AssistantRoomLinks.class);
  final AssistantMenu menu = mock(AssistantMenu.class);
  final AssistantRoomPostRepository posts = mock(AssistantRoomPostRepository.class);
  final CodiAskRunRepository runs = mock(CodiAskRunRepository.class);
  final CodiAskAnswerRepository answers = mock(CodiAskAnswerRepository.class);
  final PhoneTaskRunner phone = mock(PhoneTaskRunner.class);
  final CodiAgentMcp.OwnerDraftInbox inbox = mock(CodiAgentMcp.OwnerDraftInbox.class);
  final List<Runnable> background = new ArrayList<>();
  final MovingClock clock = new MovingClock();
  final Map<Long, CodiAskRun> runStore = new LinkedHashMap<>();
  final Map<Long, CodiAskAnswer> answerStore = new LinkedHashMap<>();
  final List<AssistantRoomPost> roomPosts = new ArrayList<>();
  String modelOutput = "결론: 둘 다 비슷해요.\n<<<DATA>>>\n{\"category\":\"academy\",\"assistants\":[{\"id\":\"claude\",\"use\":\"채택\",\"why\":\"구체적\"}]}";
  final List<String> modelInputs = new ArrayList<>();
  final CodiAskAssistants asks;

  static final class MovingClock extends Clock {
    Instant now = T0;

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }

    void plus(long seconds) {
      now = now.plusSeconds(seconds);
    }
  }

  record Signal(String getLabel, String getClient) implements AssistantRoomPostRepository.ActivitySignal {}

  @SuppressWarnings("unchecked")
  CodiAskAssistantsTest() {
    when(rooms.ensureDefault(owner)).thenReturn(new AssistantRoomService.RoomView(5L, "비서방", null, "OPEN", null, null));
    when(rooms.postAsCodi(eq(owner), eq(5L), anyString(), anyString(), any()))
        .thenReturn(new AssistantRoomService.PostView(100L, "코디", "CODI", null, "질문", null, null, List.of()));
    when(links.issueKeepingOthers(eq(owner), eq(5L), anyString()))
        .thenAnswer(i -> new AssistantRoomLinks.Issued(1L, i.getArgument(2), "/assistant-room/l/abc", null));
    when(menu.helperReady(7L)).thenReturn(true);
    // Claude·ChatGPT·제미나이는 비서방에 들어온 적이 있고, Perplexity는 아직 없다.
    when(posts.activitySignals(7L)).thenReturn(List.of(new Signal("Claude", "claude-ai"), new Signal("ChatGPT", "chatgpt"),
        new Signal("제미나이", null)));
    when(posts.findTop51ByRoomIdAndIdGreaterThanOrderByIdAsc(anyLong(), anyLong()))
        .thenAnswer(i -> roomPosts.stream().filter(p -> p.getId() > (long) i.getArgument(1)).toList());
    when(posts.findByIdAndRoomId(anyLong(), anyLong()))
        .thenAnswer(i -> roomPosts.stream().filter(p -> p.getId().equals(i.getArgument(0))).findFirst());
    when(runs.save(any())).thenAnswer(i -> {
      CodiAskRun run = i.getArgument(0);
      if (run.getId() == null) ReflectionTestUtils.setField(run, "id", 1L + runStore.size());
      runStore.put(run.getId(), run);
      return run;
    });
    when(runs.findById(anyLong())).thenAnswer(i -> Optional.ofNullable(runStore.get((Long) i.getArgument(0))));
    when(runs.findByIdAndOwnerUserId(anyLong(), anyLong())).thenAnswer(i -> Optional.ofNullable(runStore.get((Long) i.getArgument(0)))
        .filter(r -> r.getOwnerUserId().equals(i.getArgument(1))));
    when(runs.findByOwnerUserIdAndRequestId(anyLong(), anyString())).thenAnswer(i -> runStore.values().stream()
        .filter(r -> r.getRequestId().equals(i.getArgument(1))).findFirst());
    when(answers.save(any())).thenAnswer(i -> {
      CodiAskAnswer a = i.getArgument(0);
      if (a.getId() == null) ReflectionTestUtils.setField(a, "id", 10L + answerStore.size());
      answerStore.put(a.getId(), a);
      return a;
    });
    when(answers.findById(anyLong())).thenAnswer(i -> Optional.ofNullable(answerStore.get((Long) i.getArgument(0))));
    when(answers.findByRunIdOrderByIdAsc(anyLong()))
        .thenAnswer(i -> answerStore.values().stream().filter(a -> a.getRunId().equals(i.getArgument(0))).toList());
    AskSynthesizer writer = (system, input, delta) -> {
      modelInputs.add(input);
      delta.accept(modelOutput);
      return modelOutput;
    };
    ObjectProvider<AskSynthesizer> synth = mock(ObjectProvider.class);
    when(synth.getIfAvailable()).thenReturn(writer);
    ObjectProvider<CodiAgentMcp.OwnerDraftInbox> box = mock(ObjectProvider.class);
    when(box.getIfAvailable()).thenReturn(inbox);
    ObjectProvider<AssistantRoomRoster> roster = mock(ObjectProvider.class);
    when(roster.getIfAvailable()).thenReturn(id -> List.of("김민수"));
    asks = new CodiAskAssistants(rooms, links, catalog, menu, posts, runs, answers, new AskDispatchTable(), phone, synth, box,
        roster, background::add, () -> {}, clock);
  }

  AssistantRoomPost reply(long id, AssistantRoomPost.AuthorKind kind, String label, String client, String body) {
    var post = AssistantRoomPost.of(5L, label, kind, client, body, 100L, null, null,
        LocalDateTime.ofInstant(clock.now, ZoneOffset.UTC));
    ReflectionTestUtils.setField(post, "id", id);
    roomPosts.add(post);
    return post;
  }

  long started(String... ids) {
    var plan = asks.plan(owner, "겨울방학 특강 시간표를 어떻게 짤까요? 김민수 학생 포함", List.of(ids));
    var result = asks.start(owner, 3L, JsonMapper.builder().build().valueToTree(plan.arguments()));
    return (Long) result.get("askId");
  }

  CodiAskAnswer answerOf(String id) {
    return answerStore.values().stream().filter(a -> a.getAssistantId().equals(id)).findFirst().orElseThrow();
  }

  @Test
  void givenMixedAssistants_whenPlanning_thenOneCardWithRoutesAndNoWrites() {
    // given / when
    var plan = asks.plan(owner, "겨울방학 특강 시간표를 어떻게 짤까요? 김민수 학생 포함", List.of("claude", "gemini", "perplexity"));

    // then
    // Perplexity는 비서방에 들어온 적이 없어 코디 손이 앱에 묻고 화면에서 답을 읽어 옮긴다(원장 2026-12-16).
    assertThat(plan.targets()).extracting(CodiAskAssistants.Target::route).containsExactly("HELPER", "HELPER", "RELAY");
    assertThat(plan.targets().getFirst().instruction()).contains("#질문-" + plan.code()).doesNotContain("김민수");
    assertThat(plan.targets().get(1).instruction()).startsWith("(비서방 링크)");
    assertThat(plan.targets().get(2).instruction()).doesNotContain("#질문-").doesNotContain("김민수").contains("겨울방학");
    assertThat(plan.summary()).contains("코디 손이 차례로 보냄: Claude·Gemini").contains("코디 손이 앱에 직접 묻고 답을 옮김(한 곳에 몇 분): Perplexity");
    verify(rooms, never()).postAsCodi(any(), anyLong(), anyString(), anyString(), any());
    verifyNoInteractions(phone);
    assertThat(runStore).isEmpty();
  }

  @Test
  void givenUnknownAssistant_whenPlanning_thenBadRequestWithAvailableIds() {
    // given / when / then
    assertThatThrownBy(() -> asks.plan(owner, "질문", List.of("없는비서")))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("claude");
  }

  @Test
  void givenApproval_whenStarting_thenQuestionPostedLinkIssuedAndDispatchQueued() {
    // given: 코디 손이 끊겨 있으면 비서방에 들어온 적 없는 Perplexity는 사용자가 [지시 채우기]로 보낸다
    when(menu.helperReady(7L)).thenReturn(false);

    // when
    long askId = started("claude", "gemini", "perplexity");

    // then
    verify(rooms).postAsCodi(eq(owner), eq(5L), anyString(), org.mockito.ArgumentMatchers.contains("#질문-"), eq(null));
    verify(links).issueKeepingOthers(owner, 5L, "제미나이");
    verify(links, never()).issueKeepingOthers(owner, 5L, "Claude");
    // 묻기는 원장이 이미 다른 비서 앱에 붙여 둔 링크를 끄지 않는다(이전 링크를 끄는 issue는 부르지 않는다)
    verify(links, never()).issue(any(), anyLong(), anyString());
    assertThat(background).hasSize(1);
    assertThat(answerOf("perplexity").getState()).isEqualTo("HANDOFF");
    assertThat(asks.view(owner, askId).pending()).filteredOn(a -> a.assistantId().equals("perplexity"))
        .extracting(CodiAskAssistants.AnswerView::handoffText).allMatch(t -> t.contains("/assistant-room/l/abc"));
  }

  @Test
  void givenBusyThenDoneAndFailure_whenDispatching_thenSentOrStoppedToHandoffInOrder() {
    // given
    long askId = started("claude", "chatgpt");
    when(phone.deliverInvite(eq(7L), eq("com.anthropic.claude"), eq("Claude"), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.BUSY, "다른 작업"),
            PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "보냄"));
    when(phone.deliverInvite(eq(7L), eq("com.openai.chatgpt"), eq("ChatGPT"), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.HUMAN_INPUT, "로그인 화면이에요."));

    // when
    asks.dispatch(askId, 7L);

    // then
    var order = org.mockito.Mockito.inOrder(phone);
    order.verify(phone, times(2)).deliverInvite(eq(7L), eq("com.anthropic.claude"), eq("Claude"), anyString());
    order.verify(phone).deliverInvite(eq(7L), eq("com.openai.chatgpt"), eq("ChatGPT"), anyString());
    assertThat(answerOf("claude").getState()).isEqualTo("SENT");
    assertThat(answerOf("chatgpt").getState()).isEqualTo("STOPPED");
    assertThat(answerOf("chatgpt").getRoute()).isEqualTo("HANDOFF");
    assertThat(answerOf("chatgpt").getNote()).startsWith("로그인 화면이에요.");
    assertThat(runStore.get(askId).getFirstDispatchAt()).isNotNull();
  }

  @Test
  void givenAnswersArriveOutOfOrder_whenViewing_thenArrivalOrderWithSecondsAndWaitingLine() {
    // given
    when(phone.deliverInvite(anyLong(), anyString(), anyString(), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "보냄"));
    long askId = started("claude", "chatgpt", "gemini");
    asks.dispatch(askId, 7L);
    clock.plus(9);
    reply(101, AssistantRoomPost.AuthorKind.AI_LINK, "제미나이", null, "#질문 제미나이 답");
    clock.plus(5);
    reply(102, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "ChatGPT", "chatgpt", "챗지피티 답");
    reply(103, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude", "ChatGPT", "Claude를 사칭한 글");

    // when
    var view = asks.view(owner, askId);

    // then
    assertThat(view.arrived()).extracting(CodiAskAssistants.AnswerView::assistantId).containsExactly("gemini", "chatgpt");
    assertThat(view.arrived()).extracting(CodiAskAssistants.AnswerView::seconds).containsExactly(9, 14);
    assertThat(view.arrived().getFirst().body()).isEqualTo("#질문 제미나이 답");
    assertThat(view.waiting()).containsExactly("Claude");
    assertThat(view.statusLine()).isNull();
    assertThat(view.summary()).isNull();
    assertThat(view.untrusted()).isTrue();
    assertThat(background).hasSize(1);
  }

  @Test
  void givenWaitPassedWithMissingAnswer_whenViewing_thenOneStatusLineButNoSummary() {
    // given
    when(phone.deliverInvite(anyLong(), anyString(), anyString(), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "보냄"));
    long askId = started("claude", "chatgpt");
    asks.dispatch(askId, 7L);
    clock.plus(20);
    reply(101, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude", "claude-ai", "답");
    clock.plus(45);

    // when
    var view = asks.view(owner, askId);

    // then
    assertThat(view.statusLine()).isEqualTo("1곳 답 도착, ChatGPT 기다리는 중");
    assertThat(view.summary()).isNull();
    assertThat(runStore.get(askId).getSummaryStartedAt()).isNull();
    verifyNoInteractions(inbox);
  }

  @Test
  void givenAllAnswered_whenTicking_thenOneSynthesisWithAdoptionCategoryAndChatPost() {
    // given
    when(phone.deliverInvite(anyLong(), anyString(), anyString(), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "보냄"));
    long askId = started("claude", "chatgpt");
    asks.dispatch(askId, 7L);
    clock.plus(12);
    reply(101, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude", "claude-ai", "클로드 답");
    reply(102, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "ChatGPT", "chatgpt", "지피티 답");

    // when
    asks.view(owner, askId);
    asks.view(owner, askId);
    background.get(1).run();
    var view = asks.view(owner, askId);

    // then
    assertThat(background).hasSize(2);
    assertThat(modelInputs).hasSize(1);
    assertThat(modelInputs.getFirst()).contains("클로드 답").contains("지피티 답").doesNotContain("아직 답하지 않음");
    assertThat(view.status()).isEqualTo("DONE");
    assertThat(view.summary()).isEqualTo("결론: 둘 다 비슷해요.");
    assertThat(view.totalSeconds()).isEqualTo(12L);
    assertThat(runStore.get(askId).getCategory()).isEqualTo("academy");
    assertThat(answerOf("claude").getAdoption()).isEqualTo("ADOPTED");
    assertThat(answerOf("claude").getAdoptionReason()).isEqualTo("구체적");
    var text = ArgumentCaptor.forClass(String.class);
    verify(inbox).post(eq(owner), eq(3L), text.capture(), eq(List.of()));
    assertThat(text.getValue()).startsWith("종합 의견 · 비서 2곳\n결론");
  }

  @Test
  void givenCapPassed_whenTicking_thenTimeoutNamedInSynthesisAndLateAnswerNoticed() {
    // given
    when(phone.deliverInvite(anyLong(), anyString(), anyString(), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "보냄"));
    long askId = started("claude", "chatgpt");
    asks.dispatch(askId, 7L);
    clock.plus(30);
    reply(101, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude", "claude-ai", "클로드 답");
    clock.plus(160);

    // when
    asks.view(owner, askId);
    background.get(1).run();

    // then: 상한에서 도착한 답으로 종합, 보낸 ChatGPT는 답하지 않은 비서
    assertThat(answerOf("chatgpt").getState()).isEqualTo("TIMEOUT");
    assertThat(modelInputs.getFirst()).contains("[아직 답하지 않음]\nChatGPT");

    // when: 늦은 답
    clock.plus(20);
    reply(102, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "ChatGPT", "chatgpt", "늦은 답");
    var view = asks.view(owner, askId);
    asks.view(owner, askId);

    // then
    assertThat(view.arrived()).extracting(CodiAskAssistants.AnswerView::assistantId).containsExactly("claude", "chatgpt");
    var text = ArgumentCaptor.forClass(String.class);
    verify(inbox, times(2)).post(eq(owner), eq(3L), text.capture(), eq(List.of()));
    assertThat(text.getAllValues().get(1)).startsWith("추가 답변 도착: ChatGPT (210초)");
    assertThat(modelInputs).hasSize(1);
  }

  @Test
  void givenHandoffOpened_whenViewing_thenAssistantBecomesExpected() {
    // given
    when(menu.helperReady(7L)).thenReturn(false);
    long askId = started("perplexity");

    // when
    var view = asks.handoffOpened(owner, askId, "perplexity");

    // then
    assertThat(answerOf("perplexity").getState()).isEqualTo("SENT");
    assertThat(view.waiting()).containsExactly("Perplexity");
  }

  @Test
  void givenArrivedAnswer_whenRating_thenChangeableAndOnlyAfterArrival() {
    // given
    when(phone.deliverInvite(anyLong(), anyString(), anyString(), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "보냄"));
    long askId = started("claude", "chatgpt");
    asks.dispatch(askId, 7L);
    reply(101, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude", "claude-ai", "답");
    asks.view(owner, askId);

    // when
    asks.rate(owner, askId, "claude", "up");
    asks.rate(owner, askId, "claude", "DOWN");

    // then
    assertThat(answerOf("claude").getRating()).isEqualTo("DOWN");
    assertThatThrownBy(() -> asks.rate(owner, askId, "chatgpt", "UP")).hasMessageContaining("답이 온 뒤");
    assertThatThrownBy(() -> asks.rate(owner, askId, "claude", "SO-SO")).hasMessageContaining("rating");
  }

  @Test
  void givenOtherOwner_whenViewing_thenNotFound() {
    // given
    long askId = started("claude");
    var stranger = new AuthenticatedPrincipal(8L, "other", "TUTOR");

    // when / then
    assertThatThrownBy(() -> asks.view(stranger, askId)).hasMessageContaining("찾을 수 없습니다");
  }

  @Test
  void givenStudentRole_whenPlanning_thenForbidden() {
    // given
    var student = new AuthenticatedPrincipal(9L, "s", "STUDENT");

    // when / then
    assertThatThrownBy(() -> asks.plan(student, "질문", List.of("claude"))).hasMessageContaining("원장 계정만");
  }

  @Test
  void givenHelperSending_whenViewing_thenShareIntentPrefillTextOnlyForThatApp() {
    // given
    long askId = started("claude", "chatgpt");
    var seen = new ArrayList<CodiAskAssistants.RunView>();
    when(phone.deliverInvite(anyLong(), anyString(), anyString(), anyString())).thenAnswer(i -> {
      seen.add(asks.view(owner, askId));
      return PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "보냄");
    });

    // when
    asks.dispatch(askId, 7L);

    // then: Claude를 보내는 동안 Claude만 채울 글이 있고, ChatGPT는 아직 대기
    var first = seen.getFirst().pending();
    assertThat(first).filteredOn(a -> a.assistantId().equals("claude")).singleElement()
        .satisfies(a -> assertThat(a.dispatchText()).contains("#질문-").contains("assistant_room_post"));
    assertThat(first).filteredOn(a -> a.assistantId().equals("chatgpt")).singleElement()
        .satisfies(a -> assertThat(a.dispatchText()).isNull());
    assertThat(asks.view(owner, askId).pending()).allSatisfy(a -> assertThat(a.dispatchText()).isNull());
  }

  @Test
  void givenNoAssistantsNamed_whenPlanning_thenRelayAssistantsAreLeftOut() {
    // given / when
    var plan = asks.plan(owner, "질문", List.of());

    // then
    assertThat(plan.targets()).extracting(CodiAskAssistants.Target::assistantId)
        .doesNotContain("adot-all", "kakao-toktok", "kt-eumcube");
  }

  @Test
  void givenThreeKoreanAis_whenPlanning_thenRelayRouteWithPlainQuestion() {
    // given / when
    var plan = asks.plan(owner, "겨울방학 특강 시간표를 어떻게 짤까요? 김민수 학생 포함", List.of("adot-all", "kakao-toktok", "kt-eumcube"));

    // then
    assertThat(plan.targets()).extracting(CodiAskAssistants.Target::route).containsOnly("RELAY");
    assertThat(plan.targets().getFirst().instruction()).doesNotContain("김민수").doesNotContain("#질문-").contains("겨울방학");
    assertThat(plan.summary()).contains("에이닷올");
  }

  @Test
  void givenUnconnectedAppAssistants_whenCheckingScreenRelay_thenOnlyAppsNotYetWritingToRoom() {
    // given
    var pickle = catalog.find("pickle").orElseThrow();
    var adot = catalog.find("adot-all").orElseThrow();

    // when / then
    assertThat(CodiAskAssistants.screenRelay(pickle, java.util.Set.of())).isTrue();
    assertThat(CodiAskAssistants.screenRelay(pickle, java.util.Set.of("pickle"))).isFalse();
    assertThat(CodiAskAssistants.screenRelay(adot, java.util.Set.of())).isFalse();
  }

  @Test
  void givenAppAssistantWithPackage_whenMakingRelayGoal_thenOpensByPackageAndAsksQuestionAsIs() {
    // given
    var pickle = catalog.find("pickle").orElseThrow();

    // when
    String goal = CodiAskAssistants.relayGoal(pickle, "내일 일정 알려 줘");

    // then
    assertThat(goal).contains("이름: com.pickle.client").contains("질문: 내일 일정 알려 줘").contains("phone_done의 result");
  }

  @Test
  void givenNoHelper_whenPlanningRelay_thenHandoff() {
    // given
    when(menu.helperReady(7L)).thenReturn(false);

    // when
    var plan = asks.plan(owner, "질문", List.of("kt-eumcube"));

    // then
    assertThat(plan.targets()).extracting(CodiAskAssistants.Target::route).containsExactly("HANDOFF");
  }

  @Test
  void givenRelayAnswerRead_whenRelaying_thenPostedAsRelayReplyAndMatchedToThatAssistant() {
    // given
    when(phone.start(eq(7L), eq(3L), anyString(), anyString(), eq(null), any(), any()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.BUSY, "다른 작업"),
            PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "  에이닷올 답: 월수금 저녁반이 좋아요.  "));
    when(rooms.postAsRelay(eq(owner), eq(5L), anyString(), eq("에이닷올"), anyString(), eq(100L))).thenAnswer(i -> {
      reply(201, AssistantRoomPost.AuthorKind.RELAYED, "에이닷올" + AssistantRoomService.RELAY_SUFFIX, null, i.getArgument(4));
      return null;
    });
    long askId = started("adot-all");

    // when
    asks.relay(askId, 7L, 3L);

    // then
    var body = ArgumentCaptor.forClass(String.class);
    verify(rooms).postAsRelay(eq(owner), eq(5L), anyString(), eq("에이닷올"), body.capture(), eq(100L));
    assertThat(body.getValue()).startsWith("#질문-" + runStore.get(askId).getCode() + "\n").endsWith("월수금 저녁반이 좋아요.");
    assertThat(answerOf("adot-all").getState()).isEqualTo("SENT");
    assertThat(asks.view(owner, askId).arrived()).extracting(CodiAskAssistants.AnswerView::assistantId).containsExactly("adot-all");
  }

  @Test
  void givenHelperStopped_whenRelaying_thenStoppedWithReasonAndNoPost() {
    // given
    when(phone.start(eq(7L), eq(3L), anyString(), anyString(), eq(null), any(), any()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.HUMAN_INPUT, "로그인 화면이에요."));
    long askId = started("kt-eumcube");

    // when
    asks.relay(askId, 7L, 3L);

    // then
    verify(rooms, never()).postAsRelay(any(), anyLong(), anyString(), anyString(), anyString(), any());
    assertThat(answerOf("kt-eumcube").getState()).isEqualTo("STOPPED");
    assertThat(answerOf("kt-eumcube").getNote()).startsWith("로그인 화면이에요.").contains("이음큐브");
  }

  @Test
  void givenApprovedAskCard_whenRelaying_thenPhoneTaskCarriesSendGrantForThatAppAndQuestion() {
    // given: 원장이 카드에서 승인(원장 결정 2026-12-15 「카드 승인으로 보내기」)
    when(phone.start(eq(7L), eq(3L), anyString(), anyString(), eq(null), any(), any()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.HUMAN_INPUT, "멈춤"));
    long askId = started("kakao-toktok");

    // when
    asks.relay(askId, 7L, 3L);

    // then: 카드에 보인 질문 그대로·그 앱 패키지·대화방 이름이 그 작업에만 실린다
    var goal = ArgumentCaptor.forClass(String.class);
    var grant = ArgumentCaptor.forClass(PhoneTaskRunner.SendGrant.class);
    verify(phone).start(eq(7L), eq(3L), goal.capture(), eq("codi-ask-" + askId + "-kakao-toktok"), eq(null), any(),
        grant.capture());
    assertThat(grant.getValue().pkg()).isEqualTo("com.kakao.talk");
    assertThat(grant.getValue().label()).isEqualTo("톡톡박사");
    assertThat(grant.getValue().question()).contains("겨울방학 특강 시간표를 어떻게 짤까요?").doesNotContain("김민수");
    assertThat(goal.getValue()).endsWith("질문: " + grant.getValue().question());
  }

  @Test
  void givenCatalogEntryWithoutPackage_whenMakingGrant_thenNameUsedToFindApp() {
    // given
    var adot = new AssistantCatalog().find("adot-all").orElseThrow();

    // when
    var grant = CodiAskAssistants.grant(adot, "학원 겨울방학 특강 홍보 문구 한 줄");

    // then
    assertThat(grant.pkg()).isNull();
    assertThat(grant.label()).isEqualTo("에이닷올");
    assertThat(grant.question()).isEqualTo("학원 겨울방학 특강 홍보 문구 한 줄");
  }

  @Test
  void givenRelays_whenCapping_thenFiveMinutesAddedEach() {
    // given / when / then
    assertThat(CodiAskAssistants.capFor(600, 0)).isEqualTo(600);
    assertThat(CodiAskAssistants.capFor(600, 3)).isEqualTo(1500);
  }

  @Test
  void givenKakaoEntry_whenBuildingGoal_thenOpensKakaoRoomAndKeepsQuestion() {
    // given
    var kakao = catalog.find("kakao-toktok").orElseThrow();
    var adot = catalog.find("adot-all").orElseThrow();

    // when
    String kakaoGoal = CodiAskAssistants.relayGoal(kakao, "방학 특강 추천");
    String adotGoal = CodiAskAssistants.relayGoal(adot, "방학 특강 추천");

    // then
    assertThat(kakaoGoal).contains("카카오톡").contains("톡톡박사").contains("채팅 탭").contains("친구 탭")
        .contains("「더보기」 탭").contains("「모두의AI」 아이콘").endsWith("질문: 방학 특강 추천");
    assertThat(adotGoal).doesNotContain("더보기");
    assertThat(adotGoal).contains("phone_open_app").contains("에이닷올").contains("로그인");
  }

  @Test
  void givenLongReply_whenTrimming_thenCutAt3500() {
    // given / when / then
    assertThat(CodiAskAssistants.relayText(null)).isEmpty();
    assertThat(CodiAskAssistants.relayText("가".repeat(4000))).hasSize(3501).endsWith("…");
  }

  @Test
  void givenOpenTransaction_whenStartingBackground_thenItWaitsForCommitSoOtherThreadsSeeTheRows() {
    // given: 코디 대화의 승인 트랜잭션 안(동기화 켜짐)
    var ran = new ArrayList<String>();
    org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
    try {
      // when
      CodiAskAssistants.afterCommit(() -> ran.add("background"));
      // then: 커밋 전에는 띄우지 않고, 커밋 뒤에 띄운다
      assertThat(ran).isEmpty();
      for (var sync : org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations())
        sync.afterCommit();
      assertThat(ran).containsExactly("background");
    } finally {
      org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void givenNoTransaction_whenStartingBackground_thenItRunsAtOnce() {
    // given
    var ran = new ArrayList<String>();
    // when
    CodiAskAssistants.afterCommit(() -> ran.add("background"));
    // then
    assertThat(ran).containsExactly("background");
  }

  @Test
  void givenQuestionPost_whenReplyIsBuilt_thenItTellsWhereNewAnswersStart() {
    // given: 질문 글이 방 7의 812번
    var out = new java.util.LinkedHashMap<String, Object>();
    // when
    CodiAskAssistants.readFrom(out, 7L, 812L);
    var none = new java.util.LinkedHashMap<String, Object>();
    CodiAskAssistants.readFrom(none, null, 812L);
    // then: 그 뒤의 새 글만 읽을 자리를 준다(방을 모르면 비움)
    org.assertj.core.api.Assertions.assertThat(out).containsEntry("roomId", 7L).containsEntry("afterPostId", 812L);
    org.assertj.core.api.Assertions.assertThat(none).isEmpty();
  }

  @Test
  void givenBirdAlreadyInRoom_whenScreenRelay_thenCodiReadsAnswer() {
    // given: 버드는 비서방에 쓸 때마다 앱이 승인을 묻는다
    var bird = catalog.find("naver-bud").orElseThrow();
    // when / then: 비서방에 들어온 적이 있어도 코디 손이 화면에서 답을 읽어 옮긴다
    assertThat(CodiAskAssistants.screenRelay(bird, java.util.Set.of("naver-bud"))).isTrue();
  }
}
