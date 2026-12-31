package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude.ClaudeClients;
import com.anthropic.client.AnthropicClient;
import com.anthropic.helpers.BetaMessageAccumulator;
import com.anthropic.models.beta.messages.*;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class CodiMessages implements AutoCloseable {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiMessages.class);
  static final String VOICE_CAPABILITY = "이 앱은 답을 소리로 읽어 줄 수 있고, 전화 모드로 말로 대화할 수 있다.";
  /**
   * 코디 시스템 머리말(사실만, 2026-12-14 원장 지시 「모델이 코디 입구에서 너무 힘들어한다. 그 설정을 다 걷어내라」).
   * 누구를 돕는지·어느 AI가 답하는지·화면 버튼 표시가 어떻게 움직이는지만 적는다. 말투·순서·상황별 대본·금지 문장은 두지 않는다
   * (CodiPromptGuardTest가 지킨다). 현재 한국 시각·기억·최근 일은 캐시 밖 블록(dynamicContext)으로 붙는다.
   */
  static final String HEADER = "당신은 코디, 이 사용자의 AI 비서입니다.\n";
  /** 학원 도구가 붙은 턴에만 붙는 사실. */
  static final String ACADEMY = "사용자는 학원 원장입니다. 기록·저장·발송처럼 남는 변화는 승인 카드를 사용자가 눌러 확정합니다.\n";
  /**
   * 학원 도구 턴에 붙는 F2R·내신 Wiki 서버 안내문 — Claude 앱이 MCP initialize로 받는 것과 같은 글(2026-12-14 원장 지시 「코디는 Claude 앱처럼」).
   * Anthropic mcp_servers·OpenAI mcp 도구는 서버 instructions를 모델에 넘기지 않아, 같은 글을 캐시되는 시스템 블록에 둔다.
   */
  static final String SERVER_GUIDE = "\n[F2R 서버 안내]\n" + f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpServerGuide.F2R
      + "\n\n[내신 Wiki 서버 안내]\n" + f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpServerGuide.WIKI + "\n";
  /** 답을 만드는 공급자 이름. */
  static final String CLAUDE = "Anthropic의 Claude";
  static final String OPENAI = "OpenAI의 GPT";

  private static final java.time.format.DateTimeFormatter KOREAN_NOW =
      java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd EEEE HH:mm", Locale.KOREAN);
  private static final java.time.format.DateTimeFormatter KOREAN_DAY =
      java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd EEEE", Locale.KOREAN);
  /**
   * 이전 대화 한 번. images: 그 턴에 보낸 사진 중 다시 붙일 것(최근 몇 장만, CodiRecentImages). 없으면 글만 간다.
   * 다시 붙인 사진은 그 턴의 사용자 차례에 진짜 그림 블록으로 들어가, 다음 질문(「방금 사진 다시 확인해 줘」)에서 모델이 실제로 본다.
   */
  record Exchange(String question, String answer, List<CodiGradingPhotos.Photo> images) {
    Exchange {
      images = images == null ? List.of() : List.copyOf(images);
    }

    Exchange(String question, String answer) {
      this(question, answer, List.of());
    }
  }

  record Usage(long input, long output, long cacheRead, long cacheWrite) {}
  /** phone: 모델이 phone_action 을 불렀을 때만(카드로 바뀜). 서버는 실행하지 않는다. */
  record Reply(String text, String model, Usage usage, CodiPhoneAction.Plan phone) {
    Reply(String text, String model, Usage usage) { this(text, model, usage, null); }
    Reply(String text, String model) { this(text, model, null, null); }
  }

  /** 휴대폰 카드 도구(phone_action). 모든 턴에 늘 붙는다. */
  static BetaTool phoneTool() {
    return localTool(CodiPhoneAction.definition());
  }

  /** 엔진이 직접 처리하는 도구(phone_action) 정의 → Claude 도구. */
  static BetaTool localTool(Map<String, Object> definition) {
    var schema = (Map<?, ?>) definition.get("inputSchema");
    var properties = BetaTool.InputSchema.Properties.builder();
    ((Map<?, ?>) schema.get("properties")).forEach((key, value) ->
        properties.putAdditionalProperty(String.valueOf(key), com.anthropic.core.JsonValue.from(value)));
    var input = BetaTool.InputSchema.builder().properties(properties.build());
    if (schema.get("required") instanceof List<?> required) input.required(required.stream().map(String::valueOf).toList());
    return BetaTool.builder().name(String.valueOf(definition.get("name"))).description(String.valueOf(definition.get("description")))
        .inputSchema(input.build()).build();
  }

  /**
   * 이번 요청의 도구(Claude 앱과 같이 전부, 2026-12-14 원장 지시): 웹 검색·웹 읽기 → phone_action → F2R·Wiki MCP 도구 묶음(서버가 나열하는 도구 전부).
   * 순서가 턴마다 같아 캐시 앞부분이 유지된다. 마지막 도구에 캐시 지점을 둔다.
   */
  static List<BetaToolUnion> tools(CodiAgentMcp.Turn turn) {
    return tools(turn, true);
  }

  /** web=false: 공급자가 요청을 거절했을 때 웹 검색·웹 읽기만 빼고 다시 묻는다(2026-12-26 실사용). */
  static List<BetaToolUnion> tools(CodiAgentMcp.Turn turn, boolean web) {
    var out = new ArrayList<BetaToolUnion>();
    if (web) out.add(BetaToolUnion.ofWebSearchTool20260318(BetaWebSearchTool20260318.builder().maxUses(CodiLimits.WEB_USES).build()));
    if (web) out.add(BetaToolUnion.ofWebFetchTool20260318(BetaWebFetchTool20260318.builder().maxUses(CodiLimits.WEB_USES)
        .citations(BetaCitationsConfigParam.builder().enabled(true).build()).build()));
    out.add(BetaToolUnion.ofBetaTool(phoneTool()));
    if (turn == null) return out;
    var servers = servers(turn);
    for (int n = 0; n < servers.size(); n++) {
      var toolset = BetaMcpToolset.builder().mcpServerName(servers.get(n).name())
          .defaultConfig(BetaMcpToolDefaultConfig.builder().enabled(true).build());
      if (n + 1 == servers.size()) toolset.cacheControl(BetaCacheControlEphemeral.builder().build());
      out.add(BetaToolUnion.ofMcpToolset(toolset.build()));
    }
    if (servers.isEmpty()) {
      var last = out.removeLast().asBetaTool();
      out.add(BetaToolUnion.ofBetaTool(last.toBuilder().cacheControl(BetaCacheControlEphemeral.builder().build()).build()));
    }
    return out;
  }

  /** 도구가 있는 MCP 서버(F2R, 내신 Wiki가 응답하면 Wiki). */
  static List<BetaRequestMcpServerUrlDefinition> servers(CodiAgentMcp.Turn turn) {
    var visible = turn.visibleTools();
    var out = new ArrayList<BetaRequestMcpServerUrlDefinition>();
    if (!visible.getOrDefault(CodiAgentMcp.F2R_SERVER, List.of()).isEmpty())
      out.add(BetaRequestMcpServerUrlDefinition.builder().name(CodiAgentMcp.F2R_SERVER).url(turn.url())
          .authorizationToken(turn.bearer()).build());
    if (!visible.getOrDefault(CodiAgentMcp.WIKI_SERVER, List.of()).isEmpty())
      out.add(BetaRequestMcpServerUrlDefinition.builder().name(CodiAgentMcp.WIKI_SERVER).url(turn.url() + "/wiki")
          .authorizationToken(turn.bearer()).build());
    return out;
  }

  private final AnthropicClient client;
  private final String deep;
  private final InstantSource clock;

  @org.springframework.beans.factory.annotation.Autowired
  CodiMessages(
      @Value("${anthropic.enabled:false}") boolean global,
      @Value("${buildit.codi-chat.dedicated:false}") boolean dedicated,
      @Value("${buildit.codi-chat.key-file:}") String keyFile,
      @Value("${buildit.codi-chat.model:claude-haiku-5-5}") String quick,
      @Value("${buildit.codi-chat.grading-model:claude-sonnet-5-5}") String deep,
      InstantSource clock) {
    this(
        dedicated
            ? ClaudeCodiChatEngine.dedicatedClient(keyFile)
            : global ? ClaudeClients.fromEnv() : null,
        quick,
        deep,
        clock);
  }

  CodiMessages(AnthropicClient client, String quick, String deep, InstantSource clock) {
    this.client = client;
    this.deep = deep;
    this.clock = clock;
  }

  /** Claude를 부를 열쇠가 있는가. */
  boolean available() {
    return client != null;
  }

  /**
   * 현재 한국 시각과 내일 날짜. 「내일 3시」를 모델이 날짜로 바꿀 때 하루 어긋난 일(2026-12-12 실사용: 12일에 「내일」이 14일로 감)을
   * 줄이려고 내일 날짜를 사실로 함께 적는다.
   */
  static String today(InstantSource clock) {
    var now = ZonedDateTime.now(clock.withZone(KstTime.ZONE));
    return "현재 한국 시간 " + KOREAN_NOW.format(now) + " (내일 " + KOREAN_DAY.format(now.plusDays(1)) + ")";
  }

  /** 이번 답에만 붙는 맥락(먼저 알리기 요약·기억·기기 상태·등록 비서 앱). 캐시되는 시스템 뒤, 매번 바뀌는 시각 블록에만 들어간다. */
  private static final ThreadLocal<String> SITUATION = new ThreadLocal<>();

  /** call 안에서 만드는 요청의 매번 바뀌는 블록 끝에 situation을 붙인다. 캐시 앞부분(도구·시스템)은 그대로다. */
  static <T> T withSituation(String situation, java.util.function.Supplier<T> call) {
    String previous = SITUATION.get();
    SITUATION.set(situation == null ? "" : situation);
    try {
      return call.get();
    } finally {
      if (previous == null) SITUATION.remove(); else SITUATION.set(previous);
    }
  }

  /** 이번 턴 맥락에 「코디 손 연결됨」이 있는가(위임 수동 카드 대신 코디 손 길로 보낼지). */
  static boolean handsReady() {
    String situation = SITUATION.get();
    return situation != null && situation.contains(CodiPhoneAction.HANDS_ON);
  }

  /** 캐시 경계 밖(매번 바뀌는 부분): 한국 시각 + 이번 답의 상황. */
  static String dynamicContext(InstantSource clock) {
    String situation = SITUATION.get();
    return today(clock) + (situation == null ? "" : situation);
  }

  /**
   * 고정 시스템 머리말: 정체성 한 줄 → (학원 도구가 붙은 턴) 원장·승인 카드 사실 → 지금 답하는 공급자 → 화면·추천 버튼 표시
   * → (학원 도구가 붙은 턴) Claude 앱과 같은 F2R·Wiki 서버 안내문.
   * 현재 한국 시각과 이번 턴 맥락(기억·기기 상태·등록 비서 앱·먼저 알릴 일)은 캐시 밖 블록(dynamicContext)으로 붙는다.
   * provider는 {@link #CLAUDE} 또는 {@link #OPENAI}.
   */
  static String system(String provider, boolean connected) {
    return HEADER + (connected ? ACADEMY : "") + "지금 답하는 AI: " + provider + ".\n" + CodiScreens.INSTRUCTION + CodiNextSteps.INSTRUCTION
        + (connected ? SERVER_GUIDE : "");
  }

  private List<BetaTextBlockParam> systemBlocks(boolean connected) {
    return List.of(BetaTextBlockParam.builder().text(system(CLAUDE, connected))
        .cacheControl(BetaCacheControlEphemeral.builder().build()).build(),
        BetaTextBlockParam.builder().text(dynamicContext(clock)).build());
  }

  MessageCreateParams request(
      List<Exchange> history, String question, CodiGradingPhotos photos, CodiAgentMcp.Turn turn) {
    return request(history,question,photos,turn,question);
  }

  MessageCreateParams request(List<Exchange> history,String question,CodiGradingPhotos photos,CodiAgentMcp.Turn turn,String userContent) {
    return request(history, question, photos, turn, userContent, false);
  }

  MessageCreateParams request(List<Exchange> history,String question,CodiGradingPhotos photos,CodiAgentMcp.Turn turn,String userContent,
      boolean phoneReady) {
    return request(history, question, photos, turn, userContent, deep);
  }

  MessageCreateParams request(List<Exchange> history, String question, CodiGradingPhotos photos, CodiAgentMcp.Turn turn,
      String userContent, String model) {
    return request(history, question, photos, turn, userContent, model, true);
  }

  private MessageCreateParams request(List<Exchange> history, String question, CodiGradingPhotos photos, CodiAgentMcp.Turn turn,
      String userContent, String model, boolean web) {
    var cache = BetaCacheControlEphemeral.builder().build();
    var system = systemBlocks(turn != null);
    var b = MessageCreateParams.builder().model(model).maxTokens(CodiLimits.DEEP_OUTPUT_TOKENS)
        .thinking(BetaThinkingConfigAdaptive.builder().build()).systemOfBetaTextBlockParams(system);
    // 캐시 지점은 요청당 4개까지다(시스템·도구·요약·최근 답). 도구 앞부분은 마지막 도구 묶음 한 곳에서 함께 캐시된다.
    if (turn != null) b.addBeta("mcp-client-2025-11-20").mcpServers(servers(turn));
    b.tools(tools(turn, web));
    // 자동 압축 요약은 맨 앞(시스템 바로 뒤)에 두고 캐시해, 요약이 바뀌기 전까지 앞부분이 그대로 재사용된다.
    boolean summarized = !history.isEmpty() && CodiCompaction.LABEL.equals(history.getFirst().question());
    for (int n = 0; n < history.size(); n++) {
      var exchange = history.get(n);
      if (exchange.images().isEmpty()) b.addUserMessage(said(exchange.question(), NO_WORDS));
      else {
        // 지난 턴 사진: 그 턴 자리에 그대로 둔다. 앞부분이 바뀌지 않으므로 마지막 답의 캐시 지점까지 함께 캐시된다.
        var earlier = new ArrayList<BetaContentBlockParam>();
        for (var p : exchange.images()) earlier.add(imageBlock(p.bytes(), p.mediaType().asString(), false));
        earlier.add(BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(said(exchange.question(), NO_WORDS)).build()));
        b.addUserMessageOfBetaContentBlockParams(earlier);
      }
      var reply = BetaTextBlockParam.builder().text(said(exchange.answer(), NO_ANSWER));
      if (summarized && n == 0 || photos == null && n + 1 == history.size()) reply.cacheControl(cache);
      b.addAssistantMessageOfBetaContentBlockParams(
          List.of(BetaContentBlockParam.ofText(reply.build())));
    }
    var blocks = new ArrayList<BetaContentBlockParam>();
    if (photos != null)
      for (var p : photos.items()) {
        blocks.add(imageBlock(p.bytes(), p.mediaType().asString(), blocks.size() + 1 == photos.items().size()));
      }
    blocks.add(BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(said(userContent, NO_WORDS)).build()));
    return b.addUserMessageOfBetaContentBlockParams(blocks).build();
  }

  /**
   * 자동 압축 요약. 같은 답변 모델(deep)로 한 번 부른다. 지시문은 늘 같으므로 캐시한다.
   * 비활성(키 없음)이면 503 — 호출한 쪽이 발췌 요약으로 대신한다.
   */
  String summarize(String instruction, String transcript) {
    return summarize(instruction, transcript, deep);
  }

  /** 자동 압축 요약·기억 후보를 정한 모델(일반 업무 자리)로. */
  String summarize(String instruction, String transcript, String model) {
    if (client == null) throw notConfigured(model);
    var params = MessageCreateParams.builder().model(model).maxTokens(CodiCompaction.SUMMARY_TOKENS)
        .systemOfBetaTextBlockParams(List.of(BetaTextBlockParam.builder().text(instruction)
            .cacheControl(BetaCacheControlEphemeral.builder().build()).build()))
        .addUserMessage(transcript)
        .build();
    var response = client.beta().messages().create(params);
    var text = new StringBuilder();
    for (var block : response.content()) block.text().ifPresent(t -> text.append(t.text()));
    return text.toString();
  }

  private static BetaContentBlockParam imageBlock(byte[] bytes, String mime, boolean cache) {
    var source = BetaBase64ImageSource.builder().mediaType(BetaBase64ImageSource.MediaType.of(mime))
        .data(Base64.getEncoder().encodeToString(bytes)).build();
    var image = BetaImageBlockParam.builder().source(source);
    if (cache) image.cacheControl(BetaCacheControlEphemeral.builder().build());
    return BetaContentBlockParam.ofImage(image.build());
  }

  private MessageCreateParams withGradingImages(MessageCreateParams original, List<CodiAgentMcp.GradingImages> groups,
      String model) {
    var blocks = new ArrayList<BetaContentBlockParam>();
    for (var group : groups) {
      blocks.add(BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(group.header()).build()));
      for (int i = 0; i < group.images().size(); i++)
        blocks.add(imageBlock(group.images().get(i), group.mimeType(i),
            group == groups.getLast() && i + 1 == group.images().size()));
    }
    // 채점 사진은 깊은 모델로 이어 가고, 지난 사진 다시 보기·휴대폰 화면 사진만이면 이번 턴의 모델·설정 그대로 이어 간다(캐시 유지).
    boolean grading = groups.stream().anyMatch(CodiAgentMcp.GradingImages::grading);
    if (!grading) return original.toBuilder().addUserMessageOfBetaContentBlockParams(blocks).build();
    return original.toBuilder().model(model).maxTokens(CodiLimits.DEEP_OUTPUT_TOKENS)
        .thinking(BetaThinkingConfigAdaptive.builder().build()).addUserMessageOfBetaContentBlockParams(blocks).build();
  }

  Reply answer(
      List<Exchange> history, String question, CodiGradingPhotos photos, CodiAgentMcp.Turn turn) {
    return answer(history, question, photos, turn, ignored -> {});
  }

  Reply answer(List<Exchange> history, String question, CodiGradingPhotos photos, CodiAgentMcp.Turn turn,
      java.util.function.Consumer<String> preview) {
    return answer(history,question,photos,turn,preview,question);
  }

  Reply answer(List<Exchange> history, String question, CodiGradingPhotos photos, CodiAgentMcp.Turn turn,
      java.util.function.Consumer<String> preview, String userContent) {
    return answer(history, question, photos, turn, preview, userContent, false);
  }

  /** phoneReady: 이 요청을 보낸 앱에서 휴대폰 직접 조작이 준비됐는가(기기가 요청마다 알린다). */
  Reply answer(List<Exchange> history, String question, CodiGradingPhotos photos, CodiAgentMcp.Turn turn,
      java.util.function.Consumer<String> preview, String userContent, boolean phoneReady) {
    return answer(history, question, photos, turn, preview, userContent, phoneReady, deep);
  }

  /** LIGHT·WORK 자리의 전체 답(정한 모델). */
  Reply answer(List<Exchange> history, String question, CodiGradingPhotos photos, CodiAgentMcp.Turn turn,
      java.util.function.Consumer<String> preview, String userContent, boolean phoneReady, String model) {
    if (client == null) throw notConfigured(model);
    return withinContext(history, question, photos, turn, preview, userContent, phoneReady, model);
  }

  /** 단추만 누른 차례·코디가 먼저 올린 결과는 사용자 말이 비어 있다. Claude는 빈 말이 하나라도 있으면 대화 전체를 거절한다(2026-12-26 실사용). */
  static final String NO_WORDS = "(말 없이 이어진 차례)";
  static final String NO_ANSWER = "(답 없이 끝난 차례)";

  static String said(String text, String empty) {
    return text == null || text.isBlank() ? empty : text;
  }

  private static ResponseStatusException notConfigured(String model) {
    CodiFailureLog.warn(503, "config", "not_configured", CodiFailureLog.Call.before("Claude", model), null, null, null);
    return new CodiFailureLog.Logged("코디 AI 연결을 확인해 주세요.");
  }

  /** 실패 줄에 남길 내부 사유(고정 값). 호출한 쪽에는 지금까지처럼 incomplete_response 로만 보인다. */
  private static final class Incomplete extends IllegalStateException {
    final String kind;
    Incomplete(String kind) {
      super(kind);
      this.kind = kind;
    }
  }

  static final class ContextFull extends ResponseStatusException {
    /** 도구 결과·채점 사진을 받은 뒤(같은 턴을 이어 가다가) 넘쳤는가. 이때는 이번 턴의 도구 결과가 커진 것이다. */
    final boolean continued;
    ContextFull(boolean continued) {
      super(HttpStatus.PAYLOAD_TOO_LARGE, "자료가 많아 한 번에 처리하지 못했어요. 사진을 몇 장씩 나눠 보내 주세요.");
      this.continued = continued;
    }
  }

  /** 넘친 뒤 다시 시도할 때 이번 요청 끝에 붙이는 한 줄(지시 제한이 아니라 상황 알림). */
  static final String OVERFLOW_NOTE = "\n\n(앞선 시도에서 읽은 자료가 한 번에 읽을 수 있는 분량을 넘었습니다."
      + " 큰 자료는 필요한 범위만 나눠 읽고, 읽은 내용은 짧게 정리하며 이어 가 주세요.)";
  /** 도구 결과까지 넣으면 끝내 넘칠 때 마지막으로 도구 없이 답할 때 붙이는 한 줄. */
  static final String WITHOUT_TOOLS_NOTE = "\n\n(F2R·Wiki 도구 결과가 한 번에 읽을 수 있는 분량을 넘어, 이번 답은 도구 없이"
      + " 위 내용으로 합니다. 답 끝에 이 점과, 시험 하나나 문항 범위처럼 범위를 좁혀 다시 말하면 도구 자료까지 대조한다는 것을 한 줄로 알려 주세요.)";
  /** 도구가 붙은 요청이 거절돼 도구 없이 답할 때 붙이는 한 줄. 기록·조회를 한 것처럼 말하지 않게 한다. */
  static final String REJECTED_NOTE = "\n\n(지금은 F2R·Wiki 도구를 쓸 수 없습니다. 학원 자료를 찾거나 기록해야 하는 일이면 지금은 할 수 없다고"
      + " 한 줄로 알리고, 그 밖의 질문은 아는 대로 답해 주세요.)";
  /** 이번 사진이 이만큼 이상이면 처음부터 한 장씩 먼저 읽어 요약한 뒤 그 글로 분석한다(넘침 예방). */
  static final int PARTS_FROM = 5;
  /** 사진 읽기를 동시에 몇 개까지 보낼지. */
  static final int READERS = 4;
  static final String PHOTO_STEP = "photo-reading";
  static final String PHOTO_LABEL = "사진 나눠 읽기";
  static final String PHOTO_READING = """
      너는 코디의 사진 읽기 단계다. 사용자 요청에 답하려고 첨부 사진을 한 장씩 먼저 글로 옮긴다. 판단·분석은 다음 단계에서 한다.
      첫 줄은 이 쪽의 요약이다: 「문항 번호 · 유형 · 지문 출처 · 정답(표시된 경우) · 학교·시험 정보」.
      그 아래에 요청에 필요한 내용을 빠짐없이 옮긴다: 문항별 발문·지문 핵심·선택지·보기, 표·그림 설명, 정답·채점 표시.
      읽기 어려운 곳은 「확인 필요」라고 적고 지어내지 않는다.
      """;

  /**
   * 넘침(provider_context)을 막고 회복하는 순서. 어느 단계든 성공하면 그 답을 낸다.
   * ⓪ 이번 사진이 많으면(PARTS_FROM 이상) 한 장씩 먼저 읽어 쪽별 요약을 만들고, 사진 대신 그 글로 분석한다.
   * ① 넘치면 이전 대화를 요약으로 줄인다(턴 도중 넘쳤으면 한 번에 요약 하나로). 요약으로 접힌 턴의 다시 붙인 사진(최근 몇 장)도 함께 빠진다.
   * ② 턴 도중(도구 결과) 넘쳤으면 「나눠 읽기」 알림 한 줄을 붙여 한 번 더.
   * ③ 그래도 넘치고 이번 사진이 여러 장이면 ⓪처럼 나눠 읽어 다시.
   * ④ 그래도 넘치면 도구 없이 지금까지 읽은 내용으로 답하고, 범위를 좁히면 도구 자료까지 대조한다고 알린다.
   * 사용자가 직접 보낸 글 하나가 모델 한도보다 길 때만 ContextFull(무엇을 하면 되는지 한 줄)이 남는다.
   */
  private Reply withinContext(List<Exchange> history, String question, CodiGradingPhotos photos,
      CodiAgentMcp.Turn turn, java.util.function.Consumer<String> preview,String userContent,
      boolean phoneReady, String model) {
    if (photos != null && photos.items().size() >= PARTS_FROM) {
      String read = readPhotos(question, photos, model, preview);
      return withinContext(history, question, null, turn, preview, userContent + read, phoneReady, model);
    }
    boolean noted = false;
    boolean web = true;
    while (true) {
      var params = request(history, question, photos, turn, userContent, model, web);
      try {
        return receive(params, turn, preview, phoneReady, model);
      } catch (ModelFailure refused) {
        // 답을 시작하기 전에 요청이 거절되면 웹 도구를 빼고, 그래도 거절되면 F2R·Wiki 도구 없이 답한다.
        if (!refused.rejected) throw refused;
        if (web) web = false;
        else if (turn != null) {
          turn.restart();
          turn = null;
          userContent += REJECTED_NOTE;
        } else throw refused;
      } catch (ContextFull overflow) {
        if (overflow.continued && turn != null) turn.restart();
        var smaller = smaller(history, overflow.continued);
        if (smaller != null) {
          history = smaller;
          if (overflow.continued && !noted) {
            userContent += OVERFLOW_NOTE;
            noted = true;
          }
          continue;
        }
        if (overflow.continued && !noted) {
          userContent += OVERFLOW_NOTE;
          noted = true;
          continue;
        }
        if (photos != null && photos.items().size() > 1) {
          String read = readPhotos(question, photos, model, preview);
          return withinContext(history, question, null, turn, preview, userContent + read, phoneReady, model);
        }
        if (turn != null) {
          LOG.warn("Codi context overflow: answering without connector tools");
          turn.restart();
          return withinContext(history, question, photos, null, preview, userContent + WITHOUT_TOOLS_NOTE, phoneReady,
              model);
        }
        throw overflow;
      }
    }
  }

  /**
   * 넘쳤을 때 줄인 이전 대화. all이면 모두 요약 하나로, 아니면 앞 절반을 요약으로 접는다.
   * 더 줄일 것이 없으면(비었음) null.
   */
  static List<Exchange> smaller(List<Exchange> history, boolean all) {
    if (history.isEmpty()) return null;
    if (history.size() == 1 && history.getFirst().question().equals(CodiCompaction.LABEL)) return List.of();
    int cut = all ? history.size() : history.size() / 2 + 1;
    String summary = "";
    for (var exchange : history.subList(0, cut)) {
      if (summary.isEmpty() && exchange.question().equals(CodiCompaction.LABEL)) summary = exchange.answer();
      else summary = CodiConversationSummary.add(summary, exchange.question(), exchange.answer());
    }
    var out = new ArrayList<Exchange>();
    out.add(new Exchange(CodiCompaction.LABEL, summary));
    out.addAll(history.subList(cut, history.size()));
    return List.copyOf(out);
  }

  /**
   * 사진을 한 장씩 같은 모델로 읽어 쪽별 요약과 내용을 글로 옮긴다(READERS개씩 동시에). 반환: 이번 요청 끝에 붙일 글.
   * 한 장이 그 자체로 넘치면 그 쪽만 「확인 필요」로 두고 나머지를 이어서 읽는다. 진행은 활동 줄로 보인다.
   */
  String readPhotos(String question, CodiGradingPhotos photos, String model, java.util.function.Consumer<String> preview) {
    var items = photos.items();
    LOG.info("Codi photos read in parts: {}", items.size());
    var activity = preview instanceof CodiToolActivity live ? live : null;
    if (activity != null) activity.progress(PHOTO_STEP, PHOTO_LABEL, items.size() + "장을 한 장씩 읽겠습니다.", false);
    var parts = new ArrayList<java.util.concurrent.Future<String>>();
    var out = new StringBuilder("\n\n첨부 사진 ").append(items.size())
        .append("장은 코디가 한 장씩 먼저 읽어 아래 글로 옮겼습니다. 쪽별 요약과 내용을 근거로 답해 주세요.");
    try (var pool = java.util.concurrent.Executors.newFixedThreadPool(Math.min(READERS, items.size()),
        Thread.ofVirtual().factory())) {
      for (int n = 0; n < items.size(); n++) {
        var params = photoReading(question, items.get(n), n + 1, items.size(), model);
        parts.add(pool.submit(() -> receive(params, null, ignored -> {}, false, model).text()));
      }
      try {
        for (int n = 0; n < parts.size(); n++) collect(parts, n, items.size(), out, activity);
      } catch (RuntimeException failure) {
        pool.shutdownNow();
        throw failure;
      }
    }
    return out.toString();
  }

  private static void collect(List<java.util.concurrent.Future<String>> parts, int n, int total, StringBuilder out,
      CodiToolActivity activity) {
    String text;
    try {
      text = parts.get(n).get().strip();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ModelFailure("incomplete_response", false);
    } catch (java.util.concurrent.ExecutionException e) {
      if (!(e.getCause() instanceof ContextFull)) {
        if (e.getCause() instanceof RuntimeException failure) throw failure;
        throw new ModelFailure("incomplete_response", false);
      }
      text = "확인 필요: 이 사진은 한 번에 읽을 수 있는 분량을 넘어 읽지 못했습니다.";
    }
    out.append("\n\n[사진 ").append(n + 1).append("]\n").append(text);
    if (activity != null) activity.progress(PHOTO_STEP, PHOTO_LABEL, readProgress(n + 1, total), n + 1 == total);
  }

  /** 사진 읽기 진행 한 줄(서버 고정 문구). */
  static String readProgress(int read, int total) {
    return read >= total ? total + "장을 모두 읽었습니다."
        : read + "장까지 읽었습니다. 남은 사진을 이어서 읽겠습니다.";
  }

  /** 사진 한 장 읽기 요청. 도구 없이, 고정 지시문은 캐시한다. */
  MessageCreateParams photoReading(String question, CodiGradingPhotos.Photo photo, int index, int total, String model) {
    var blocks = new ArrayList<BetaContentBlockParam>();
    blocks.add(imageBlock(photo.bytes(), photo.mediaType().asString(), false));
    blocks.add(BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(
        "사용자 요청: " + question + "\n위 사진은 전체 " + total + "장 중 " + index + "번째입니다.").build()));
    return MessageCreateParams.builder().model(model).maxTokens(CodiLimits.DEEP_OUTPUT_TOKENS)
        .thinking(BetaThinkingConfigAdaptive.builder().build())
        .systemOfBetaTextBlockParams(List.of(BetaTextBlockParam.builder().text(PHOTO_READING)
            .cacheControl(BetaCacheControlEphemeral.builder().build()).build()))
        .addUserMessageOfBetaContentBlockParams(blocks).build();
  }

  /** 스트림의 이 블록이 웹 검색·웹 읽기 결과(바깥 사이트 글)인가. */
  static boolean readsWeb(com.anthropic.models.beta.messages.BetaRawContentBlockStartEvent.ContentBlock block) {
    return block.isWebSearchToolResult() || block.isWebFetchToolResult();
  }

  private Reply receive(MessageCreateParams params, CodiAgentMcp.Turn turn, java.util.function.Consumer<String> preview,
      boolean phoneReady, String model) {
    var messages =
        client.withOptions(o -> o.timeout(CodiLimits.TURN_BUDGET).maxRetries(0)).beta().messages();
    var call = new CodiFailureLog.Call("Claude", model);
    var text = new StringBuilder();
    long input = 0, output = 0, cacheRead = 0, cacheWrite = 0;
    boolean continued = false;
    long deadline = System.nanoTime() + CodiLimits.TURN_BUDGET.toNanos();
    try {
      do {
        var accumulator = BetaMessageAccumulator.create();
        try (var stream = messages.createStreaming(params)) {
          stream.stream().forEachOrdered(event -> {
            accumulator.accumulate(event);
            event.contentBlockStart().ifPresent(start -> {
              var block = start.contentBlock();
              if (block.mcpToolUse().isPresent() || block.serverToolUse().isPresent() || block.toolUse().isPresent())
                call.tool();
              block.mcpToolResult().filter(result -> result._isError().asKnown().orElse(false)
                      || CodiToolActivity.reportsError(CodiToolActivity.text(result)))
                  .ifPresent(failed -> call.toolError());
              // 웹 검색·웹 읽기 결과는 남의 글이다: 이번 턴에 휴대폰 작업을 바로 시작하지 않고 원장 카드로 돌린다(CodiAgentMcp.phone_task).
              if (turn != null && readsWeb(block)) turn.markTainted("web");
            });
            if (preview instanceof CodiToolActivity activity) event.contentBlockStart().ifPresent(start -> {
              var block = start.contentBlock();
              // 답 전에 생각하는 동안 「생각 중」 한 줄(기록에 남지 않음). 다음 블록이 시작되면 끝난 것으로 바꾼다.
              if (block.isThinking() || block.isRedactedThinking()) activity.thinking("");
              else activity.thought();
              block.serverToolUse().filter(use -> "web_search".equals(use.name().asString()))
                  .ifPresent(use -> activity.progress(use.id(), CodiToolActivity.WEB_LABEL, "", false));
              block.webSearchToolResult().ifPresent(result -> activity.progress(result.toolUseId(),
                  CodiToolActivity.WEB_LABEL, CodiToolActivity.WEB_DONE, true));
              block.mcpToolUse().ifPresent(use -> activity.start(use.serverName(),use.id(),use.name()));
              block.mcpToolResult().ifPresent(result -> {
                boolean failed = result._isError().asKnown().orElse(false);
                activity.result(result.toolUseId(), failed, failed ? "" : CodiToolActivity.summarize(result));
              });
            });
            event.contentBlockDelta().flatMap(d -> d.delta().text()).ifPresent(part -> {
              if (turn == null || !turn.hasPendingPhotos()) preview.accept(part.text());
            });
          });
        }
        var response = accumulator.message();
        var usage = response.usage();
        input += usage.inputTokens();
        output += usage.outputTokens();
        cacheRead += usage.cacheReadInputTokens().orElse(0L);
        cacheWrite += usage.cacheCreationInputTokens().orElse(0L);
        var stop = response.stopReason().orElseThrow();
        if (turn != null && !stop.equals(BetaStopReason.REFUSAL)) {
          var groups = turn.takeGradingPhotos();
          if (!groups.isEmpty()) {
            params = withGradingImages(params.toBuilder().addMessage(sendBack(response)).build(), groups, model);
            text.setLength(0);
            continued = true;
            continue;
          }
        }
        for (var block : response.content()) block.text().ifPresent(t -> text.append(t.text()));
        if (stop.equals(BetaStopReason.END_TURN) || stop.equals(BetaStopReason.REFUSAL)) {
          if (text.isEmpty() && (turn == null || turn.decisions().isEmpty() && !turn.deviceConsentRequested()))
            throw new Incomplete("empty_response");
          return new Reply(
              text.toString(), response.model().asString(),
              new Usage(input, output, cacheRead, cacheWrite));
        }
        if (stop.equals(BetaStopReason.TOOL_USE)) {
          var uses = response.content().stream().flatMap(block -> block.toolUse().stream()).toList();
          // 로컬 도구는 phone_action 하나뿐이다. 서버는 실행하지 않고 카드로 바꿔 돌려준다(원장이 카드에서 방식을 고르고 승인).
          if (uses.isEmpty() || uses.stream().anyMatch(use -> !CodiPhoneAction.TOOL.equals(use.name())))
            throw new Incomplete("unexpected_tool_use");
          var use = uses.getFirst();
          Map<String, Object> args = use._input().convert(
              new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
          try {
            var plan = CodiPhoneAction.parse(args == null ? Map.of() : args, phoneReady);
            String visible = CodiPhoneAction.withCard(text.toString(), plan);
            return new Reply(visible, response.model().asString(), new Usage(input, output, cacheRead, cacheWrite), plan);
          } catch (IllegalArgumentException | IllegalStateException rejected) {
            // 값이 맞지 않으면(방 이름 없음·연락처·학원 자료 포함 등) 모델이 걸린 말을 보고 다시 쓰거나 원장에게 묻게 한다. 기기에는 아무것도 넘기지 않는다.
            var result = BetaToolResultBlockParam.builder().toolUseId(use.id()).isError(true)
                .content(rejected.getMessage()).build();
            params = params.toBuilder().addMessage(sendBack(response))
                .addUserMessageOfBetaContentBlockParams(List.of(BetaContentBlockParam.ofToolResult(result))).build();
            text.setLength(0);
            continued = true;
            continue;
          }
        }
        if (!stop.equals(BetaStopReason.PAUSE_TURN) && !stop.equals(BetaStopReason.MAX_TOKENS))
          throw new Incomplete("stop_" + stop.asString());
        var next = params.toBuilder().addMessage(sendBack(response));
        if (stop.equals(BetaStopReason.MAX_TOKENS)) next.addUserMessage("앞 답변이 끊긴 곳부터 이어 주세요.");
        params = next.build();
        continued = true;
      } while (System.nanoTime() < deadline);
      throw new Incomplete("deadline");
    } catch (com.anthropic.errors.AnthropicServiceException e) {
      var body = e.body().convert(com.fasterxml.jackson.databind.JsonNode.class);
      var error = body == null ? com.fasterxml.jackson.databind.node.MissingNode.getInstance() : body.path("error");
      String detail = error.path("message").asText("");
      String code = providerErrorCode(e.statusCode(), detail);
      if ("provider_context".equals(code)) throw new ContextFull(continued);
      // 공급자 오류 type(authentication_error·overloaded_error 등)과 요청 id만 남긴다. message 는 원문이 섞일 수 있어 남기지 않는다.
      String type = error.path("type").asText(body == null ? "" : body.path("type").asText(""));
      String request = e.headers().values("request-id").stream().findFirst().orElse(null);
      if (CodiQuota.claudeExhausted(code)) throw CodiQuota.exhausted("Claude", code, call, type, request);
      if (e.statusCode() == 400) LOG.warn("Codi model rejected reason={}", safeReason(detail));
      throw new ModelFailure(code, turn != null, call, type, request, e, e.statusCode() == 400 && !continued && !code.endsWith("_mcp_connection"));
    } catch (com.anthropic.errors.AnthropicIoException e) {
      throw new ModelFailure("provider_connection", turn != null, call,
          CodiFailureLog.timedOut(e) ? "provider_timeout" : "io", null, e);
    } catch (RuntimeException e) {
      throw new ModelFailure("incomplete_response", turn != null, call,
          e instanceof Incomplete incomplete ? incomplete.kind : null, null, e);
    }
  }

  /** 이어서 물을 때 되돌려 보내는 앞 답. 값이 없는 도구 호출은 스트림에서 input이 빠진 채 모여 그대로 보내면 거절되므로 빈 값 {}을 채운다. */
  static BetaMessageParam sendBack(BetaMessage response) {
    java.util.function.UnaryOperator<com.anthropic.core.JsonValue> filled =
        input -> com.anthropic.core.JsonValue.from(CodiPhonePlanner.args(input));
    return response.toBuilder().content(response.content().stream().map(block ->
        block.toolUse().map(use -> BetaContentBlock.ofToolUse(use.toBuilder().input(filled.apply(use._input())).build()))
            .or(() -> block.mcpToolUse().map(use -> BetaContentBlock.ofMcpToolUse(use.toBuilder().input(filled.apply(use._input())).build())))
            .or(() -> block.serverToolUse().map(use -> BetaContentBlock.ofServerToolUse(use.toBuilder().input(filled.apply(use._input())).build())))
            .orElse(block)).toList()).build().toParam();
  }

  /** 코디 시험지 한 문제(CodiExam). 실제 코디와 같은 시스템 글·도구 정의를 쓰고, 도구 결과는 desk가 준다. */
  CodiExam.Solved exam(String model, String context, CodiExam.Question question, List<Map<String, Object>> tools, CodiExam.Desk desk) {
    if (client == null) throw notConfigured(model);
    var cache = BetaCacheControlEphemeral.builder().build();
    var b = MessageCreateParams.builder().model(model).maxTokens(CodiLimits.DEEP_OUTPUT_TOKENS)
        .thinking(BetaThinkingConfigAdaptive.builder().build())
        .systemOfBetaTextBlockParams(List.of(
            BetaTextBlockParam.builder().text(system(CLAUDE, true)).cacheControl(cache).build(),
            BetaTextBlockParam.builder().text(context).build()))
        .tools(tools.stream().map(t -> BetaToolUnion.ofBetaTool(localTool(t))).toList());
    for (var past : question.exchanges()) b.addUserMessage(past.question()).addAssistantMessage(past.answer());
    var params = b.addUserMessage(question.question()).build();
    var calls = new ArrayList<CodiExam.Call>();
    var tokens = new ArrayList<CodiExam.Tokens>();
    long began = System.nanoTime();
    String text = "";
    for (int round = 0; round < CodiExam.ROUNDS; round++) {
      var accumulator = BetaMessageAccumulator.create();
      try (var stream = client.beta().messages().createStreaming(params)) {
        stream.stream().forEach(accumulator::accumulate);
      }
      var response = accumulator.message();
      var usage = response.usage();
      tokens.add(new CodiExam.Tokens(usage.inputTokens(), usage.outputTokens(), usage.cacheReadInputTokens().orElse(0L),
          usage.cacheCreationInputTokens().orElse(0L)));
      text = response.content().stream().flatMap(block -> block.text().stream()).map(BetaTextBlock::text)
          .collect(java.util.stream.Collectors.joining());
      var uses = response.content().stream().flatMap(block -> block.toolUse().stream()).toList();
      if (uses.isEmpty()) break;
      var results = new ArrayList<BetaContentBlockParam>();
      for (var use : uses) {
        Map<String, Object> args = CodiPhonePlanner.args(use._input());
        calls.add(new CodiExam.Call(use.name(), args));
        results.add(BetaContentBlockParam.ofToolResult(
            BetaToolResultBlockParam.builder().toolUseId(use.id()).content(desk.result(use.name(), args)).build()));
      }
      params = params.toBuilder().addMessage(sendBack(response)).addUserMessageOfBetaContentBlockParams(results).build();
    }
    return new CodiExam.Solved(calls, text, tokens, (System.nanoTime() - began) / 1_000_000);
  }

  /** 거절 이유에서 개인정보가 될 수 있는 것(한글 글, 주소, 메일, 숫자열, 열쇠 같은 긴 글자)을 뺀 영어 문장만 남긴다. */
  static String safeReason(String detail) {
    String text = detail.replaceAll("\\S+(://|@)\\S+", "*").replaceAll("[^\\x20-\\x7E]+", "*");
    var out = new StringBuilder();
    for (String word : text.split(" +")) {
      boolean name = word.matches("[\\W]*[a-z0-9]+([_.-][a-z0-9]+)*[\\W]*");
      boolean secret = word.length() > 48 || word.length() > 20 && !name || word.matches(".*\\d{9,}.*") || word.contains("sk-");
      out.append(secret ? "*" : word).append(' ');
    }
    String safe = out.toString().strip();
    return safe.length() > 300 ? safe.substring(0, 300) : safe;
  }

  // Provider validation errors can quote a prompt or a credential. Expose only fixed categories.
  static String providerErrorCode(int status, String detail) {
    String value = detail.toLowerCase(Locale.ROOT);
    if (status == 413 || status == 400 && (value.contains("context limit") || value.contains("prompt is too long") || value.contains("context window")
        || value.contains("context length") || value.contains("input is too long"))) return "provider_context";
    String code = "provider_http_" + status;
    if (value.contains("mcp") && (value.contains("connect") || value.contains("timeout") || value.contains("reach")))
      return code + "_mcp_connection";
    if (value.contains("mcp")) return code + "_mcp";
    if (value.contains("credit") || value.contains("billing")) return code + "_billing";
    if (value.contains("model") && (value.contains("not found") || value.contains("access") || value.contains("does not exist")))
      return code + "_model_access";
    if (value.contains("web_search") || value.contains("web_fetch") || value.contains("code execution")) return code + "_web_tools";
    if (value.contains("cache_control")) return code + "_cache";
    if (value.contains("thinking")) return code + "_thinking";
    if (value.contains("token")) return code + "_tokens";
    return code;
  }

  static final class ModelFailure extends ResponseStatusException {
    final String code;
    /** 답을 시작하기 전에 공급자가 요청 자체를 거절했는가(400). 도구를 줄여 다시 물을 수 있다. */
    final boolean rejected;
    ModelFailure(String code, boolean withMcp) {
      this(code, withMcp, null, null, null, null);
    }

    /** call·detail·request·cause: 실패 한 줄(CodiFailureLog)에만 쓰인다. 화면 문구·code 는 그대로다. */
    ModelFailure(String code, boolean withMcp, CodiFailureLog.Call call, String detail, String request, Throwable cause) {
      this(code, withMcp, call, detail, request, cause, false);
    }

    ModelFailure(String code, boolean withMcp, CodiFailureLog.Call call, String detail, String request, Throwable cause,
        boolean rejected) {
      super(HttpStatus.BAD_GATEWAY, "코디 답변을 완료하지 못했습니다.");
      this.code = code;
      this.rejected = rejected;
      CodiFailureLog.warn(502, withMcp ? "mcp" : "general", code, call, detail, request, cause);
    }
  }

  public void close() {
    if (client != null) client.close();
  }
}
