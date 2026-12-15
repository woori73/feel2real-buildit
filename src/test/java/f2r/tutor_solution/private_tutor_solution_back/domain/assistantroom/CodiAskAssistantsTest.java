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
  final CodiOwnerAssistantRepository ownerRows = mock(CodiOwnerAssistantRepository.class);
  final AssistantLineup lineup = new AssistantLineup(catalog, ownerRows);
  final List<CodiAskAnswerRepository.StatRow> statRows = new ArrayList<>();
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
    // Claude·ChatGPT·그록은 비서방에 들어온 적이 있고, Perplexity는 아직 없다.
    when(posts.activitySignals(7L)).thenReturn(List.of(new Signal("Claude", "claude-ai"), new Signal("ChatGPT", "chatgpt"),
        new Signal("그록", null)));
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
    when(answers.statRows(7L)).thenAnswer(i -> statRows);
    asks = new CodiAskAssistants(rooms, links, catalog, lineup, menu, posts, runs, answers, new AskDispatchTable(), phone, synth, box,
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
    var plan = asks.plan(owner, "겨울방학 특강 시간표를 어떻게 짤까요? 김민수 학생 포함", List.of("claude", "grok", "perplexity"));

    // then
    assertThat(plan.targets()).extracting(CodiAskAssistants.Target::route).containsExactly("HELPER", "HELPER", "HANDOFF");
    assertThat(plan.targets().getFirst().instruction()).contains("#질문-" + plan.code()).doesNotContain("김민수");
    assertThat(plan.targets().get(1).instruction()).startsWith("(비서방 링크)");
    assertThat(plan.summary()).contains("코디 도우미가 차례로 보냄: Claude·Grok").contains("직접 보내기(누르면 지시가 채워져요): Perplexity");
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
    // given / when
    long askId = started("claude", "grok", "perplexity");

    // then
    verify(rooms).postAsCodi(eq(owner), eq(5L), anyString(), org.mockito.ArgumentMatchers.contains("#질문-"), eq(null));
    verify(links).issueKeepingOthers(owner, 5L, "그록");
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
    long askId = started("claude", "chatgpt", "grok");
    asks.dispatch(askId, 7L);
    clock.plus(9);
    reply(101, AssistantRoomPost.AuthorKind.AI_LINK, "그록", null, "#질문 그록 답");
    clock.plus(5);
    reply(102, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "ChatGPT", "chatgpt", "챗지피티 답");
    reply(103, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude", "ChatGPT", "Claude를 사칭한 글");

    // when
    var view = asks.view(owner, askId);

    // then
    assertThat(view.arrived()).extracting(CodiAskAssistants.AnswerView::assistantId).containsExactly("grok", "chatgpt");
    assertThat(view.arrived()).extracting(CodiAskAssistants.AnswerView::seconds).containsExactly(9, 14);
    assertThat(view.arrived().getFirst().body()).isEqualTo("#질문 그록 답");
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
    long askId = started("claude", "chatgpt", "perplexity");
    asks.dispatch(askId, 7L);
    clock.plus(30);
    reply(101, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude", "claude-ai", "클로드 답");
    clock.plus(160);

    // when
    asks.view(owner, askId);
    background.get(1).run();

    // then: 상한에서 도착한 답으로 종합, 보낸 ChatGPT만 답하지 않은 비서(보내지 않은 Perplexity 넘기기는 빼고)
    assertThat(answerOf("chatgpt").getState()).isEqualTo("TIMEOUT");
    assertThat(answerOf("perplexity").getState()).isEqualTo("HANDOFF");
    assertThat(modelInputs.getFirst()).contains("[아직 답하지 않음]\nChatGPT").doesNotContain("Perplexity");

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

  // ---------------------------------------------------------------- 답 확인·단계(원장 지시 2026-12-15 「넣기」)

  /** 휴대폰 쪽이 단계를 알리는 것처럼: 앱 찾음 7초 → 보낸 글 확인 12초, 답은 41초에 돌려준다. */
  org.mockito.stubbing.Answer<PhoneTaskRunner.Result> phoneAnswers(String... replies) {
    var left = new java.util.ArrayDeque<>(List.of(replies));
    return i -> {
      PhoneTaskRunner.SendGrant grant = i.getArgument(6);
      clock.plus(7);
      grant.stages().accept(PhoneTaskRunner.GrantStage.REACHED);
      clock.plus(5);
      grant.stages().accept(PhoneTaskRunner.GrantStage.SENT);
      clock.plus(29);
      return PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, left.isEmpty() ? "" : left.removeFirst());
    };
  }

  void relayPostsReply(String label) {
    when(rooms.postAsRelay(eq(owner), eq(5L), anyString(), eq(label), anyString(), eq(100L))).thenAnswer(i -> {
      reply(201, AssistantRoomPost.AuthorKind.RELAYED, label + AssistantRoomService.RELAY_SUFFIX, null, i.getArgument(4));
      return null;
    });
  }

  @Test
  void givenFirstReplyOffTopic_whenRelaying_thenSameAppAskedOnceMoreWithApprovedTextAndStagesRecorded() {
    // given: 첫 답은 되묻기, 두 번째 답은 질문에 맞는 답
    when(phone.start(eq(7L), eq(3L), anyString(), anyString(), eq(null), any(), any()))
        .thenAnswer(phoneAnswers("무슨 뜻인지 조금 더 알려주시겠어요?", "월수금 저녁 7시 두 시간 특강이 좋아요. 출처: 교육청 방과후 안내"));
    relayPostsReply("에이닷올");
    long askId = started("adot-all");

    // when
    asks.relay(askId, 7L, 3L);

    // then: 같은 앱·카드에서 승인한 글 그대로 두 번(다시 묻기 한 번), 두 번째 답만 올림
    var grants = ArgumentCaptor.forClass(PhoneTaskRunner.SendGrant.class);
    verify(phone, times(2)).start(eq(7L), eq(3L), anyString(), anyString(), eq(null), any(), grants.capture());
    assertThat(grants.getAllValues()).extracting(PhoneTaskRunner.SendGrant::question).containsOnly(
        grants.getAllValues().getFirst().question());
    var body = ArgumentCaptor.forClass(String.class);
    verify(rooms).postAsRelay(eq(owner), eq(5L), anyString(), eq("에이닷올"), body.capture(), eq(100L));
    assertThat(body.getValue()).contains("월수금 저녁").doesNotContain("무슨 뜻");
    var view = asks.view(owner, askId).arrived().getFirst();
    assertThat(view.labels()).containsExactly("다시 물음");
    assertThat(view.stageLine()).isEqualTo("찾음 48초 · 보냄 53초 · 답 82초 · 정리됨");
  }

  @Test
  void givenSecondReplyAlsoOffTopic_whenRelaying_thenStopsShowsCheckNeededAndSynthesisLeavesItOut() {
    // given: 두 번 다 거절
    when(phone.start(eq(7L), eq(3L), anyString(), anyString(), eq(null), any(), any()))
        .thenAnswer(phoneAnswers("코드 작성 기능은 현재 지원하지 않습니다.", "코드 작성 기능은 현재 지원하지 않습니다.", "세 번째는 없어야 함"));
    relayPostsReply("에이닷올");
    long askId = started("adot-all");

    // when
    asks.relay(askId, 7L, 3L);
    asks.view(owner, askId);
    background.getLast().run();
    var view = asks.view(owner, askId);

    // then: 다시 묻기는 한 번뿐, 넘기기도 없음, 답은 「확인 필요」로 보이고 종합에 넣지 않는다
    verify(phone, times(2)).start(eq(7L), eq(3L), anyString(), anyString(), eq(null), any(), any());
    assertThat(answerStore.values()).extracting(CodiAskAnswer::getAssistantId).containsExactly("adot-all");
    var answer = view.arrived().getFirst();
    assertThat(answer.labels()).containsExactly("확인 필요", "다시 물음", "출처 없음");
    assertThat(answer.stageLine()).endsWith("정리됨");
    assertThat(answer.adoption()).isEqualTo("NOT_USED");
    assertThat(answer.adoptionReason()).isEqualTo(CodiAskAssistants.OFF_TOPIC_REASON);
    assertThat(modelInputs).isEmpty();
    assertThat(view.summary()).contains("질문에 맞는 답이 없어요").contains("확인 필요");
  }

  @Test
  void givenHelperFailsToFindApp_whenRelaying_thenFoundStageMarkedFailed() {
    // given: 앱을 찾기 전에 멈춤
    when(phone.start(eq(7L), eq(3L), anyString(), anyString(), eq(null), any(), any()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.STEP_LIMIT, "정한 걸음 안에 끝내지 못했어요."));
    long askId = started("kakao-toktok");

    // when
    asks.relay(askId, 7L, 3L);

    // then
    var pending = asks.view(owner, askId).pending().getFirst();
    assertThat(pending.stageLine()).isEqualTo("찾기 실패");
  }

  @Test
  void givenDirectAssistantOffTopic_whenArriving_thenHandedOnceToBestOtherAssistantAndSecondOffTopicStops() {
    // given
    when(phone.deliverInvite(anyLong(), anyString(), anyString(), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "보냄"));
    long askId = started("claude");
    asks.dispatch(askId, 7L);
    clock.plus(10);
    reply(101, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude", "claude-ai", "#질문-" + runStore.get(askId).getCode()
        + "\n죄송해요, 그 요청은 도와드릴 수 없어요.");

    // when: 첫 답이 맞지 않음 → 다른 비서 한 곳에 넘기기 카드
    asks.view(owner, askId);

    // then
    var handed = answerStore.values().stream().filter(a -> !a.getAssistantId().equals("claude")).toList();
    assertThat(handed).singleElement().satisfies(a -> {
      assertThat(a.getRoute()).isEqualTo("HANDOFF");
      assertThat(a.getNote()).contains("Claude의 답이 질문과 맞지 않아");
    });
    String target = handed.getFirst().getAssistantId();
    var pending = asks.view(owner, askId).pending().stream().filter(a -> a.assistantId().equals(target)).findFirst().orElseThrow();
    assertThat(pending.handoffText()).contains("#질문-");
    assertThat(answerOf("claude").checked(CodiAsk.OFF_TOPIC)).isTrue();

    // when: 넘긴 비서의 답도 맞지 않음
    asks.handoffOpened(owner, askId, target);
    var entry = catalog.find(target).orElseThrow();
    if (entry.join() == AssistantCatalog.Join.LINK)
      reply(102, AssistantRoomPost.AuthorKind.AI_LINK, entry.roomLabel(), null, "무슨 뜻인지 조금 더 알려주시겠어요?");
    else
      reply(102, AssistantRoomPost.AuthorKind.AI_CONNECTOR, entry.roomLabel(), entry.id(), "무슨 뜻인지 조금 더 알려주시겠어요?");
    var view = asks.view(owner, askId);

    // then: 더 넘기지 않고 둘 다 「확인 필요」
    assertThat(answerStore).hasSize(2);
    assertThat(view.arrived()).allSatisfy(a -> assertThat(a.labels()).contains("확인 필요"));
  }

  @Test
  void givenModelJudgesIrrelevantAndUnsourced_whenSynthesizing_thenNotUsedWithCheckNeededAndNoSourceLabels() {
    // given
    when(phone.deliverInvite(anyLong(), anyString(), anyString(), anyString()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "보냄"));
    modelOutput = "결론: 클로드 답을 따르세요.\n<<<DATA>>>\n{\"category\":\"academy\",\"assistants\":["
        + "{\"id\":\"claude\",\"use\":\"채택\",\"why\":\"구체적\",\"relevant\":true,\"sourced\":true},"
        + "{\"id\":\"chatgpt\",\"use\":\"일부\",\"why\":\"주제 밖\",\"relevant\":false,\"sourced\":false}]}";
    long askId = started("claude", "chatgpt");
    asks.dispatch(askId, 7L);
    clock.plus(12);
    reply(101, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude", "claude-ai", "월수금 저녁반이 좋아요. 학년별로 나누세요.");
    reply(102, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "ChatGPT", "chatgpt", "겨울에는 스키장이 붐벼요. 일찍 예약하세요.");

    // when
    asks.view(owner, askId);
    background.getLast().run();
    var view = asks.view(owner, askId);

    // then: 모델이 맞지 않다고 본 답은 「확인 필요」+미채택, 모델이 출처 있다고 본 답은 「출처 없음」을 지운다
    var claude = view.arrived().stream().filter(a -> a.assistantId().equals("claude")).findFirst().orElseThrow();
    var gpt = view.arrived().stream().filter(a -> a.assistantId().equals("chatgpt")).findFirst().orElseThrow();
    assertThat(claude.labels()).isEmpty();
    assertThat(claude.adoption()).isEqualTo("ADOPTED");
    assertThat(gpt.labels()).containsExactly("확인 필요", "출처 없음");
    assertThat(gpt.adoption()).isEqualTo("NOT_USED");
  }

  // ---------------------------------------------------------------- 일마다 두 곳(원장 결정 2026-12-15)

  /** 뮤즈·피클이 정보 찾기에서 다 맞게 끝낸 기록(뮤즈가 빠름). 둘 다 비서방에 들어온 적이 있어 코디 도우미가 보낸다. */
  void museAndPickleProven() {
    when(posts.activitySignals(7L)).thenReturn(List.of(new Signal("뮤즈", "muse"), new Signal("피클", null)));
    statRows.addAll(List.of(new CodiAskTest.Row("muse", "Meta Muse", "research", "ANSWERED", 10, null, null, 1),
        new CodiAskTest.Row("muse", "Meta Muse", "research", "ANSWERED", 12, null, null, 1),
        new CodiAskTest.Row("pickle", "피클", "research", "ANSWERED", 40, null, null, 1),
        new CodiAskTest.Row("pickle", "피클", "research", "ANSWERED", 50, null, null, 1)));
  }

  @Test
  void givenNoAssistantsNamed_whenPlanning_thenTwoBestPickedWithReasonAndTop2Arguments() {
    // given
    museAndPickleProven();

    // when
    var plan = asks.plan(owner, "소상공인 지원사업 찾아 줘", List.of(), "research");

    // then
    assertThat(plan.targets()).extracting(CodiAskAssistants.Target::assistantId).containsExactly("muse", "pickle");
    assertThat(plan.summary()).startsWith("가장 잘할 2곳에 함께 묻고 먼저 맞게 끝낸 답으로 이어 가요: Meta Muse(지난 기록");
    assertThat(plan.arguments()).containsEntry("pick", "TOP2").containsEntry("category", "research")
        .containsEntry("assistants", List.of("muse", "pickle"));
  }

  @Test
  void givenOptionalSwitchedOff_whenPlanningTop2_thenNeverPickedButNamedStillAsked() {
    // given: Claude는 기록이 가장 좋지만 선택 비서이고 꺼져 있다
    statRows.addAll(List.of(new CodiAskTest.Row("claude", "Claude", "research", "ANSWERED", 1, null, null, 1),
        new CodiAskTest.Row("claude", "Claude", "research", "ANSWERED", 1, null, null, 1)));

    // when
    var picked = asks.plan(owner, "질문", List.of(), "research");
    var named = asks.plan(owner, "질문", List.of("claude"));

    // then
    assertThat(picked.targets()).extracting(CodiAskAssistants.Target::assistantId).doesNotContain("claude");
    assertThat(picked.top2()).isTrue();
    assertThat(named.targets()).extracting(CodiAskAssistants.Target::assistantId).containsExactly("claude");
    assertThat(named.top2()).isFalse();
    assertThat(named.arguments()).doesNotContainKey("pick");
  }

  @Test
  void givenOptionalSwitchedOn_whenPlanningTop2_thenItCompetesOnRecord() {
    // given
    statRows.addAll(List.of(new CodiAskTest.Row("claude", "Claude", "research", "ANSWERED", 1, null, null, 1),
        new CodiAskTest.Row("claude", "Claude", "research", "ANSWERED", 1, null, null, 1)));
    var on = CodiOwnerAssistant.optional(7L, "claude", true, LocalDateTime.of(2026, 12, 15, 0, 0));
    when(ownerRows.findByOwnerUserIdOrderByIdAsc(7L)).thenReturn(List.of(on));

    // when
    var plan = asks.plan(owner, "질문", List.of(), "research");

    // then
    assertThat(plan.targets().getFirst().assistantId()).isEqualTo("claude");
  }

  @Test
  void givenTop2Run_whenFirstRightAnswerArrives_thenWinnerSummarizedAtOnceAndOtherStillRecorded() {
    // given
    museAndPickleProven();
    var plan = asks.plan(owner, "소상공인 지원사업 찾아 줘", List.of(), "research");
    long askId = (Long) asks.start(owner, 3L, JsonMapper.builder().build().valueToTree(plan.arguments())).get("askId");
    String code = runStore.get(askId).getCode();
    clock.plus(15);
    reply(101, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "뮤즈", "muse", "#질문-" + code + "\n신청 가능한 지원사업은 세 가지예요. 출처: 정부 공고");

    // when: 피클을 기다리지 않고 종합
    var first = asks.view(owner, askId);
    background.getLast().run();

    // then
    assertThat(first.top2()).isTrue();
    assertThat(first.winner()).isEqualTo("muse");
    assertThat(runStore.get(askId).getSummaryStartedAt()).isNotNull();
    assertThat(answerOf("pickle").answered()).isFalse();
    var text = ArgumentCaptor.forClass(String.class);
    verify(inbox).post(eq(owner), eq(3L), text.capture(), eq(List.of()));
    assertThat(text.getValue()).startsWith("먼저 맞게 끝낸 비서: Meta Muse (15초). 이어서 할 일도 Meta Muse에게 맡길게요");

    // when: 늦게 온 피클의 답
    clock.plus(20);
    reply(102, AssistantRoomPost.AuthorKind.AI_LINK, "피클", null, "#질문-" + code + "\n두 가지가 있어요.");
    asks.view(owner, askId);

    // then: 기록은 남고 승자는 바뀌지 않는다
    assertThat(answerOf("pickle").getAnswerSeconds()).isEqualTo(35);
    assertThat(runStore.get(askId).getWinnerAssistantId()).isEqualTo("muse");
    assertThat(runStore.get(askId).getCategory()).isEqualTo("academy");
  }

  @Test
  void givenTop2RunWhoseFirstAnswerIsOffTopic_whenArriving_thenNoWinnerUntilRightAnswer() {
    // given
    museAndPickleProven();
    var plan = asks.plan(owner, "소상공인 지원사업 찾아 줘", List.of(), "research");
    long askId = (Long) asks.start(owner, 3L, JsonMapper.builder().build().valueToTree(plan.arguments())).get("askId");
    String code = runStore.get(askId).getCode();
    reply(101, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "뮤즈", "muse", "#질문-" + code + "\n죄송해요, 그 요청은 도와드릴 수 없어요.");

    // when
    var view = asks.view(owner, askId);

    // then
    assertThat(view.winner()).isNull();
    assertThat(runStore.get(askId).getSummaryStartedAt()).isNull();
  }

  @Test
  void givenTop2Start_whenBackgroundRuns_thenAnswerWatchRunsAlongsidePhoneWork() {
    // given
    museAndPickleProven();
    var named = asks.plan(owner, "소상공인 지원사업 찾아 줘", List.of("muse", "pickle"), null);
    asks.start(owner, 3L, JsonMapper.builder().build().valueToTree(named.arguments()));
    var plan = asks.plan(owner, "소상공인 지원사업 찾아 줘", List.of(), "research");
    asks.start(owner, 3L, JsonMapper.builder().build().valueToTree(plan.arguments()));
    var namedJob = background.get(0);
    var top2Job = background.get(1);
    background.clear();
    // 뒤 작업이 휴대폰 일(dispatch)의 첫걸음에서 멈추게 한다(뒤 작업은 예외를 잡아 적고 끝난다) — 그 전에 맞추기가 들어갔는지만 본다
    when(answers.findByRunIdOrderByIdAsc(anyLong())).thenThrow(new IllegalStateException("stop"));

    // when
    namedJob.run();
    int namedQueued = background.size();
    top2Job.run();

    // then: 두 곳 묻기만 휴대폰 일 전에 맞추기(watch)를 따로 하나 띄운다
    assertThat(namedQueued).isZero();
    assertThat(background).hasSize(1);
  }

  @Test
  void givenWinner_whenWritingLine_thenNameSecondsAndContinueId() {
    // given
    var run = CodiAskRun.start(7L, 3L, 5L, 100L, "abc123", "3f2b8c1e-0000-4000-8000-000000000001", "질문", 60, 180,
        LocalDateTime.of(2026, 12, 15, 0, 0));
    var answer = CodiAskAnswer.of(1L, "gemini", "Gemini", CodiAskAnswer.Route.RELAY, null);
    answer.arrived(9L, LocalDateTime.of(2026, 12, 15, 0, 0, 42), 10, LocalDateTime.of(2026, 12, 15, 0, 0));

    // when
    String plain = CodiAskAssistants.winnerLine(run, List.of(answer));
    run.top2("life");
    run.win("gemini");
    String won = CodiAskAssistants.winnerLine(run, List.of(answer));

    // then
    assertThat(plain).isEmpty();
    assertThat(won).isEqualTo("먼저 맞게 끝낸 비서: Gemini (42초). 이어서 할 일도 Gemini에게 맡길게요(assistants에 gemini).\n");
    assertThat(run.win("pickle")).isFalse();
  }

  @Test
  void givenGemini_whenRelayGoal_thenOpensTasksTab() {
    // given
    var gemini = catalog.find("gemini").orElseThrow();

    // when
    String goal = CodiAskAssistants.relayGoal(gemini, "방학 특강 추천");

    // then
    assertThat(goal).contains("「태스크」 탭").contains("com.google.android.apps.bard").endsWith("질문: 방학 특강 추천");
  }

  @Test
  void givenPicks_whenPickLine_thenNamesWithReasons() {
    // given
    var picks = List.of(new CodiAsk.Pick(catalog.find("muse").orElseThrow(), "지난 기록: 맞게 끝냄 100%"),
        new CodiAsk.Pick(catalog.find("pickle").orElseThrow(), "아직 기록이 적어 먼저 해 봐요"));

    // when / then
    assertThat(CodiAskAssistants.pickLine(picks)).isEqualTo("가장 잘할 2곳에 함께 묻고 먼저 맞게 끝낸 답으로 이어 가요: "
        + "Meta Muse(지난 기록: 맞게 끝냄 100%) · 피클(아직 기록이 적어 먼저 해 봐요)");
  }

  @Test
  void givenNaverTaskWithoutBird_whenBirdLine_thenSaysBirdNotYetHere() {
    // given: 버드 없이 고른 두 곳
    var picks = List.of(new CodiAsk.Pick(catalog.find("muse").orElseThrow(), "아직 기록이 적어 먼저 해 봐요"),
        new CodiAsk.Pick(catalog.find("pickle").orElseThrow(), "아직 기록이 적어 먼저 해 봐요"));
    var bird = List.of(new CodiAsk.Pick(catalog.find(CodiAsk.NAVER_ID).orElseThrow(), "네이버 일은 버드가 먼저 맡아요"));

    // when
    String naverWithout = CodiAskAssistants.birdLine(picks, "네이버 블로그 글 올려 줘");
    String naverWith = CodiAskAssistants.birdLine(bird, "네이버 블로그 글 올려 줘");
    String other = CodiAskAssistants.birdLine(picks, "방학 특강 추천");

    // then: 네이버 일인데 버드가 없을 때만 알린다
    assertThat(naverWithout).contains("버드가 아직 없어요").contains("지금 길로");
    assertThat(naverWith).isEmpty();
    assertThat(other).isEmpty();
  }
}
