package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInviteCipher;
import java.time.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * 2026-12-11 운영: 예전에 「분석은 다른 비서에게 맡김」이라고 한 대화에서, 나중에 시험 사진 6장과 함께 「분석자료 만들어」라고 했는데
 * 코디가 일을 하지 않고 「[코디 위임] (학교 이름)」 한 줄짜리 위임 카드를 띄운 일. 규칙(낱말 분기)을 더하지 않고 원인을 걷는다:
 * ① 기억·요약이 그때의 선택을 지금 요청보다 앞세우지 않게, ② 위임 도구 설명이 받는 비서가 글만 받는다는 사실을 알리게,
 * ③ 길이 오류가 한도를 알려 지시문이 한 낱말로 줄지 않게, ④ 첨부가 함께 가지 않는다는 사실을 카드에 적게. 시험 값은 모두 가명이다.
 */
class CodiStaleDelegationTest {
  static final String LATER_REQUEST = "분석자료 만들어";
  /** 받는 비서가 그 글만 보고 할 수 있는 지시(사적 자료·번호 없음). */
  static final String FULL_INSTRUCTION = String.join("\n",
      "예시중 2학년 영어 2학기 기말고사 분석 자료를 만들어 주세요.",
      "- 문항별 출제 유형과 평가 요소를 표로 정리",
      "- 교과서 본문과 부교재에서 나온 지문의 비중",
      "- 서술형 문항의 조건과 감점 요소",
      "- 다음 시험 대비 학습 포인트 다섯 가지",
      "시험지 사진은 따로 첨부합니다.");

  @Test
  void givenAutoSavedDelegationMemory_whenBuildingContextForLaterMakeRequest_thenMemoryIsDatedReferenceAndRequestComesFirst() {
    // given: 압축이 자동 저장한 기억 「판단 기준 · 분석 업무는 외부 비서에게 맡김」(승인 카드 없이 저장됨)
    var repo = mock(CodiMemoryRepository.class);
    var choices = mock(CodiMemoryChoiceRepository.class);
    var access = mock(CodiAppAccess.class);
    var cipher = mock(StudentInviteCipher.class);
    var owner = new AuthenticatedPrincipal(46L, "demo", "TUTOR");
    when(access.requireWorkspace(owner)).thenReturn(12L);
    var card = new CodiPersonMemory();
    card.id = UUID.randomUUID().toString();
    card.ownerId = 46L;
    card.academyId = 12L;
    card.category = CodiMemories.Category.OWNER;
    card.subject = "판단 기준";
    card.noteEnc = new byte[] {1};
    card.updatedAt = Instant.parse("2026-12-09T03:00:00Z");
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L, 12L)).thenReturn(List.of(card));
    when(cipher.decrypt(any(), anyString(), anyLong())).thenReturn("분석 업무는 외부 비서에게 맡김");
    var memories = new CodiMemories(access, repo, choices, cipher, Clock.systemUTC(), JsonMapper.builder().build());
    // when
    var recall = memories.context(owner, LATER_REQUEST, false);
    String memory = recall.memory(LATER_REQUEST);
    // then: 기억 자료는 요청과 떨어진 맥락 블록용 글이고, 날짜가 붙은 참고 자료이며 「승인한」 지시로 불리지 않고 지금 요청이 우선이라고 적혀 있다
    assertThat(recall.prompt()).isEqualTo(LATER_REQUEST + memory);
    assertThat(memory).startsWith(CodiMemories.RECALL_HEADER).doesNotContain(LATER_REQUEST);
    assertThat(memory).contains("\"저장일\":\"2026-12-09\"", "지금 요청이 기억과 다르면 지금 요청을 따릅니다")
        .doesNotContain("사용자가 승인한");
  }

  @Test
  void givenEarlierDelegationInConversation_whenCompacting_thenOneOffHandoffIsNotSavedAsStandingRule() {
    // given: 앞선 대화에서 분석을 외부 비서에게 맡긴 일. 요약 모델은 흉내 낸다(지시문과 원문을 받아 둔다).
    var compaction = new CodiCompaction(10, 5, 1);
    var pending = List.of(
        new CodiCompaction.Item(1, "지금은 분석 업무를 다른 비서에게 맡겨", "외부 AI 비서 A에게 맡길 지시:\n[코디 위임] 기출 분석"),
        new CodiCompaction.Item(2, "사진 여섯 장 보낼게", "사진을 받았습니다."));
    var sent = new ArrayList<String>();
    CodiCompaction.Summarizer model = (instruction, transcript) -> {
      sent.add(instruction);
      sent.add(transcript);
      return "{\"summary\":\"결정된 일\\n- 기출 분석 한 건을 외부 비서에게 맡김\",\"memories\":[]}";
    };
    // when
    var context = compaction.context(null, pending, model, List::of, stored -> {});
    // then: 요약 지시는 그때의 선택을 규칙으로 남기지 말고 나중 말을 남기라고 하고, 기억 후보는 없으며, 최근 턴이 요약 뒤에 온다
    assertThat(sent.getFirst()).contains("그때의 사정에 따른 선택", "memories에 넣지 않고", "나중 말을 남긴다");
    assertThat(context.memories()).isEmpty();
    assertThat(context.exchanges().getFirst().question()).isEqualTo(CodiCompaction.LABEL);
    assertThat(context.exchanges().getLast().question()).isEqualTo("사진 여섯 장 보낼게");
  }

  @Test
  void givenEarlierDelegationInHistory_whenNewMakeRequestReachesModel_thenSystemAndToolStateFactsAndRequestIsLast() throws Exception {
    // given: 지난 대화에 위임 카드가 남아 있다. 모델은 로컬 스트림 서버로 흉내 낸다(글 답).
    var history = List.of(new CodiMessages.Exchange("지금은 분석 업무를 다른 비서에게 맡겨",
        "외부 AI 비서 A에게 맡길 지시:\n[코디 위임] 기출 분석"));
    var bodies = new CopyOnWriteArrayList<JsonNode>();
    // when
    var reply = CodiMessagesPhoneTest.withServer(bodies,
        (exchange, call) -> CodiAgentTransportTest.sendStream(exchange, false, "분석 자료를 만들었습니다."),
        transport -> transport.answer(history, LATER_REQUEST, null, null, ignored -> {}, LATER_REQUEST, true));
    // then: 시스템은 지난 처리 방식이 그 일의 기록이고 지금 말이 우선이라는 사실을, 위임 도구는 받는 비서가 글만 받는다는 사실을 담는다
    var body = bodies.getFirst();
    assertThat(body.path("system").toString()).contains("지난 대화 요약과 기억은 그때까지의 기록입니다. 지금 요청이 그와 다르면 지금 요청을 따릅니다.");
    var tools = body.path("tools");
    assertThat(tools.get(tools.size() - 1).path("description").asText())
        .contains("message 글만 받습니다", "첨부 사진·파일 읽기, 분석·보고서·문서 작성");
    assertThat(CodiMessagesPhoneTest.lastUserText(body)).isEqualTo(LATER_REQUEST);
    assertThat(reply.phone()).isNull();
  }

  @Test
  void givenFullDelegationInstruction_whenParsed_thenMessageRoundTripsInFullToCardAndDevice() {
    // given
    var args = Map.<String, Object>of("app", "ASSISTANTS", "action", "DELEGATE", "message", FULL_INSTRUCTION);
    // when
    var plan = CodiPhoneAction.parse(args, false);
    // then: 카드 문구·기기로 넘기는 글 모두 지시 전문을 그대로 담는다
    assertThat(plan.message()).isEqualTo(FULL_INSTRUCTION);
    assertThat(plan.summary()).endsWith("[코디 위임] " + FULL_INSTRUCTION);
    assertThat(plan.device().get("message")).startsWith(FULL_INSTRUCTION + "\n\n").endsWith(CodiPhoneAction.QUESTION_RULE);
  }

  @Test
  void givenInstructionAtLimit_whenParsed_thenKeptWhole_andOverLimitErrorTellsLimitAndLength() {
    // given
    String atLimit = "가".repeat(CodiPhoneAction.MESSAGE_MAX);
    String over = "가".repeat(CodiPhoneAction.MESSAGE_MAX + 200);
    // when
    var plan = CodiPhoneAction.parse(Map.of("app", "ASSISTANT_A", "action", "DELEGATE", "message", atLimit), false);
    // then
    assertThat(plan.message()).hasSize(CodiPhoneAction.MESSAGE_MAX);
    assertThatThrownBy(() -> CodiPhoneAction.parse(Map.of("app", "ASSISTANT_A", "action", "DELEGATE", "message", over), false))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining(CodiPhoneAction.MESSAGE_MAX + "자 이내")
        .hasMessageContaining("지금 " + (CodiPhoneAction.MESSAGE_MAX + 200) + "자")
        .hasMessageContaining("내용은 지키고");
  }

  @Test
  void givenTooLongInstruction_whenModelRetries_thenToldLimitAndCardCarriesTheFullRetriedInstruction() throws Exception {
    // given: 첫 호출은 한도를 넘는 지시, 두 번째 호출은 줄인 지시 전문
    var tooLong = Map.<String, Object>of("app", "ASSISTANTS", "action", "DELEGATE",
        "message", FULL_INSTRUCTION + "\n" + "가".repeat(CodiPhoneAction.MESSAGE_MAX));
    var trimmed = Map.<String, Object>of("app", "ASSISTANTS", "action", "DELEGATE", "message", FULL_INSTRUCTION);
    var bodies = new CopyOnWriteArrayList<JsonNode>();
    // when
    var reply = CodiMessagesPhoneTest.withServer(bodies,
        (exchange, call) -> CodiMessagesPhoneTest.sendToolUse(exchange, call == 1 ? tooLong : trimmed),
        transport -> transport.answer(List.of(), "다른 비서들에게 맡겨", null, null, ignored -> {}, "다른 비서들에게 맡겨", true));
    // then: 모델은 한도와 지금 길이를 들었고, 카드는 두 번째 지시 전문을 담는다
    assertThat(bodies).hasSize(2);
    assertThat(bodies.get(1).toString()).contains("tool_result", CodiPhoneAction.MESSAGE_MAX + "자 이내", "지금 ");
    assertThat(reply.phone().message()).isEqualTo(FULL_INSTRUCTION);
    assertThat(reply.text()).endsWith("[코디 위임] " + FULL_INSTRUCTION);
  }

  @Test
  void givenPhotosAttached_whenDelegationCardIsBuilt_thenCardSaysPhotosStay_andOtherCardsUnchanged() {
    // given
    var delegate = CodiPhoneAction.parse(Map.of("app", "ASSISTANTS", "action", "DELEGATE", "message", FULL_INSTRUCTION), false);
    var kakao = CodiPhoneAction.parse(Map.of("app", "KAKAOTALK", "action", "SEND", "target", "나와의 채팅", "message", "메모"), true);
    // when
    var withPhotos = CodiAgentConversation.withPhoneCard(List.of(), delegate, Map.of(), true).getFirst();
    var withoutPhotos = CodiAgentConversation.withPhoneCard(List.of(), delegate, Map.of(), false).getFirst();
    var kakaoWithPhotos = CodiAgentConversation.withPhoneCard(List.of(), kakao, Map.of(), true).getFirst();
    // then: 첨부가 있었던 위임 카드만 사실 한 줄이 붙고, 기기로 넘기는 글은 그대로다
    assertThat(withPhotos.summary()).isEqualTo(delegate.summary() + "\n" + CodiPhoneAction.ATTACHMENTS_STAY);
    assertThat(withPhotos.phone()).isEqualTo(delegate.device());
    assertThat(withoutPhotos.summary()).isEqualTo(delegate.summary());
    assertThat(kakaoWithPhotos.summary()).isEqualTo(kakao.summary());
    assertThat(CodiPhoneAction.withAttachmentNote("답", null, true)).isEqualTo("답");
  }

  @Test
  void givenMemoryAndDeviceContext_whenClaudeTurnIsSent_thenUserMessageIsOnlyTheRequestAndContextIsInSystem() throws Exception {
    // given: 기억 자료와 기기 상태·등록 비서 앱이 있는 턴
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, LATER_REQUEST, null, null, false, List.of(),
        true, null, List.of(1), null, List.of(new CodiWorkAgent.NamedAssistant(1, "예시 비서")));
    String memory = CodiMemories.RECALL_HEADER + "[{\"대상\":\"호칭\",\"내용\":\"대표님\"}]";
    String situation = CodiAgentConversation.turnContext("\n코디가 먼저 찾은 일: 수납 확인", memory, body);
    var bodies = new CopyOnWriteArrayList<JsonNode>();
    // when
    CodiMessagesPhoneTest.withServer(bodies,
        (exchange, call) -> CodiAgentTransportTest.sendStream(exchange, false, "만들었습니다."),
        transport -> CodiMessages.withSituation(situation,
            () -> transport.answer(List.of(), LATER_REQUEST, null, null, ignored -> {}, LATER_REQUEST, true)));
    // then: 사용자 차례에는 요청 글만, 맥락은 시스템 둘째 블록(시각 뒤)에 순서대로
    var sent = bodies.getFirst();
    assertThat(CodiMessagesPhoneTest.lastUserText(sent)).isEqualTo(LATER_REQUEST);
    String context = sent.path("system").get(1).path("text").asText();
    assertThat(context).startsWith("현재 한국 시간").contains("수납 확인", "[코디 기억]", "대표님", "[기기 상태]",
        "[휴대폰의 다른 비서 앱 — 이 대화·자료를 보지 못함] 「예시 비서」=ASSISTANT_A");
    assertThat(context.indexOf("수납 확인")).isLessThan(context.indexOf("[코디 기억]"));
    assertThat(context.indexOf("[코디 기억]")).isLessThan(context.indexOf("[기기 상태]"));
    assertThat(sent.path("system").get(0).path("text").asText()).startsWith(CodiMessages.CORE);
  }

  @Test
  void givenNewChatRequest_whenBuildingTurnContext_thenNewChatNoteIsInContextBeforeDeviceLinesAndNotInUserTurn() {
    // given: 「새 대화」 뒤 첫 요청
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, LATER_REQUEST, null, null, false, List.of(),
        true, null, List.of(), null, List.of(), null, true);
    String memory = CodiMemories.RECALL_HEADER + "[]";
    // when
    String context = CodiAgentConversation.turnContext("", memory, body);
    // then: [새 대화]는 기억 뒤·기기 상태 앞의 이번 턴 맥락에 있고, 사용자 차례(요청 글)에는 붙지 않는다
    assertThat(context).contains(CodiWorkAgent.NEW_CHAT_NOTE);
    assertThat(context.indexOf("[코디 기억]")).isLessThan(context.indexOf("[새 대화]"));
    assertThat(context.indexOf("[새 대화]")).isLessThan(context.indexOf("[기기 상태]"));
    assertThat(body.message()).doesNotContain("[새 대화]");
    var continued = new CodiWorkAgent.Request(UUID.randomUUID(), null, LATER_REQUEST, null, null, false, List.of(),
        true, null, List.of(), null, List.of(), null, false);
    assertThat(CodiAgentConversation.turnContext("", "", continued)).doesNotContain("[새 대화]");
  }
}
