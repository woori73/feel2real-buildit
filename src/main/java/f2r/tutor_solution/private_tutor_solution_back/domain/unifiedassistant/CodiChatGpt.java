package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKey;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKeys;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
final class CodiChatGpt {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiChatGpt.class);

  /** 자유대화(luna)·일반 업무(terra)·학원 핵심 업무(sol). 모델 이름은 환경변수로만 바꾼다(코드 허용 목록 없음). */
  private final String chatModel;
  private final String lightModel;
  private final String workModel;
  private final String keyFile;
  private final InstantSource clock;
  private final ObjectMapper json;
  private final HttpClient http;
  private final URI endpoint;

  /** 분당 한도 초과(rate_limit_exceeded)를 기다리는 자리. 시험은 실제로 자지 않도록 바꿔 끼운다. */
  interface Sleeper {
    void sleep(long millis) throws InterruptedException;
  }

  Sleeper sleeper = Thread::sleep;
  /** 한 턴(answer) 전체에 쓰는 시간. 시험만 줄인다. */
  Duration turnBudget = CodiLimits.TURN_BUDGET;

  static final String RATE_LIMIT = "rate_limit_exceeded";
  static final int RATE_LIMIT_RETRIES = 2;
  static final long RATE_LIMIT_DEFAULT_WAIT_MS = 10_000;
  static final long RATE_LIMIT_MAX_WAIT_MS = 30_000;
  /** 기다린 뒤에도 이만큼은 남아야 다시 묻는다(도구 여러 개를 다시 부를 시간). */
  static final long RATE_LIMIT_MIN_REMAINING_MS = 60_000;
  static final String RATE_LIMIT_STEP = "rate_limit_wait";
  static final String RATE_LIMIT_LABEL = "잠시 기다림";
  static final String RATE_LIMIT_NOTE = "요청이 많아 잠시 기다렸다 이어서 합니다.";
  private static final java.util.regex.Pattern TRY_AGAIN =
      java.util.regex.Pattern.compile("(?i)try again in\\s+(\\d+(?:\\.\\d+)?)\\s*(ms|s)\\b");

  record Completion(String text, String model, long input, long output, long cached) {}

  /** 이 요청이 이어 가는 방(코디 대화방). 원장 대화 턴만 둔다(prompt_cache_key·도구 목록 재사용의 열쇠). */
  private static final ThreadLocal<String> ROOM = new ThreadLocal<>();

  /** call 안에서 만드는 대화 요청이 room 방의 것임을 알린다(캐시 열쇠·지난 도구 목록). */
  static <T> T inRoom(String room, java.util.function.Supplier<T> call) {
    String previous = ROOM.get();
    if (room == null) ROOM.remove(); else ROOM.set(room);
    try {
      return call.get();
    } finally {
      if (previous == null) ROOM.remove(); else ROOM.set(previous);
    }
  }

  /**
   * OpenAI prompt_cache_key: 방마다 고정된 값이라 같은 대화의 요청이 같은 캐시 자리로 가 앞부분(지시·도구·지난 대화)을 다시 쓴다.
   * 방 id를 그대로 보내지 않고 이름 기반 UUID로 바꾼다.
   */
  static String cacheKey(String room) {
    return java.util.UUID.nameUUIDFromBytes(("codi-prompt-cache:" + room).getBytes(StandardCharsets.UTF_8)).toString();
  }

  /**
   * 방마다 마지막으로 받은 MCP 도구 목록(mcp_list_tools 항목, 서버 이름별). store=false라 OpenAI는 매 턴 우리 서버에서 도구를
   * 다시 가져온다(initialize·tools/list). 지난 목록을 다음 턴 input 맨 앞에 두면 다시 가져오지 않는다. 허용 도구가 바뀌면 버린다.
   */
  static final class ListedTools {
    static final int ROOMS = 500;
    private record Listed(Object item, List<String> allowed) {}
    private final Map<String, Map<String, Listed>> rooms = new java.util.LinkedHashMap<>(16, 0.75f, true) {
      @Override
      protected boolean removeEldestEntry(Map.Entry<String, Map<String, Listed>> eldest) {
        return size() > ROOMS;
      }
    };

    /** 이번 요청 도구(tools)에 같은 서버·같은 허용 도구로 있는 지난 목록만. 허용 도구가 바뀐 목록은 버린다. */
    synchronized List<Object> reuse(String room, List<Map<String, Object>> tools) {
      var listed = room == null ? null : rooms.get(room);
      if (listed == null) return List.of();
      var items = new ArrayList<Object>();
      for (var tool : tools) {
        if (!"mcp".equals(tool.get("type"))) continue;
        String label = String.valueOf(tool.get("server_label"));
        var entry = listed.get(label);
        if (entry == null) continue;
        if (entry.allowed().equals(allowed(tool))) items.add(entry.item());
        else listed.remove(label);
      }
      return items;
    }

    /** 응답에 온 도구 목록 항목을 이 방의 것으로 둔다(오류가 난 목록은 두지 않는다). */
    synchronized void keep(String room, Object item, String label, boolean failed, List<Map<String, Object>> tools) {
      if (room == null || failed) return;
      for (var tool : tools)
        if ("mcp".equals(tool.get("type")) && label.equals(tool.get("server_label")))
          rooms.computeIfAbsent(room, ignored -> new java.util.HashMap<>()).put(label, new Listed(item, allowed(tool)));
    }

    /** 이 방의 지난 목록을 버린다(OpenAI가 받지 않았을 때). */
    synchronized void forget(String room) {
      if (room != null) rooms.remove(room);
    }

    synchronized int rooms() {
      return rooms.size();
    }

    @SuppressWarnings("unchecked")
    private static List<String> allowed(Map<String, Object> tool) {
      var allowed = tool.get("allowed_tools");
      return allowed instanceof List<?> list ? List.copyOf((List<String>) list) : List.of();
    }
  }

  final ListedTools listedTools = new ListedTools();

  /**
   * 생각 요약(reasoning.summary=auto)을 받아 답 전에 「생각 중」 줄을 띄운다. 생각 정도(effort)는 바꾸지 않는다.
   * 이 키가 생각 요약을 쓸 수 없다고 400을 주면(조직 확인 전 등) 그 요청을 요약 없이 다시 보내고 이후로는 붙이지 않는다.
   */
  volatile boolean reasoningSummary = true;

  record Call(String name, Map<String, Object> arguments, long input, long output, long cached) {}

  @Autowired
  CodiChatGpt(@Value("${codi.openai.model:}") String legacyModel,
      @Value("${codi.openai.chat-model:}") String chatModel,
      @Value("${codi.openai.light-model:}") String lightModel,
      @Value("${codi.openai.work-model:}") String workModel,
      @Value("${codi.openai.key-file:}") String keyFile, InstantSource clock, ObjectMapper json) {
    this(model(legacyModel, chatModel), model(legacyModel, lightModel), model(legacyModel, workModel), keyFile,
        clock, json,
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
        URI.create("https://api.openai.com/v1/responses"));
  }

  /** 한 모델로 세 자리를 모두 처리한다(시험·이전 설정용). 자유대화 시도·넘기기는 일어나지 않는다. */
  CodiChatGpt(String model, String keyFile, InstantSource clock, ObjectMapper json) {
    this(model, model, model, keyFile, clock, json, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
        URI.create("https://api.openai.com/v1/responses"));
  }

  CodiChatGpt(String model, String keyFile, InstantSource clock, ObjectMapper json, HttpClient http, URI endpoint) {
    this(model, model, model, keyFile, clock, json, http, endpoint);
  }

  CodiChatGpt(String chatModel, String lightModel, String workModel, String keyFile, InstantSource clock,
      ObjectMapper json, HttpClient http, URI endpoint) {
    this.chatModel = chatModel == null ? "" : chatModel.strip();
    this.lightModel = lightModel == null ? "" : lightModel.strip();
    this.workModel = workModel == null ? "" : workModel.strip();
    this.keyFile = keyFile;
    this.clock = clock;
    this.json = json;
    this.http = http;
    this.endpoint = endpoint;
  }

  /** 예전 단일 설정(CODI_OPENAI_MODEL)이 있으면 세 자리 모두 그 값을 쓴다. 없으면 자리별 설정. */
  static String model(String legacy, String configured) {
    return legacy != null && !legacy.isBlank() ? legacy.strip() : configured == null ? "" : configured.strip();
  }

  String model(CodiBrain.Tier tier) {
    return switch (tier) {
      case CHAT -> chatModel;
      case LIGHT -> lightModel;
      case WORK -> workModel;
    };
  }

  /** work=true: 학원 핵심 업무(sol), false: 일반 업무·백그라운드(terra). */
  String model(boolean work) {
    return model(work ? CodiBrain.Tier.WORK : CodiBrain.Tier.LIGHT);
  }

  private record Attempt(String text, String model, long input, long output, long cached, CodiPhoneAction.Plan phone) {}

  /**
   * Claude 쪽 phoneTool()과 같은 이름·설명·입력 형식의 Responses 함수 도구. 세 자리 모두 마지막 도구로 둔다(앞부분 캐시 유지).
   * 서버는 실행하지 않고 카드로 바꾼다 — 실행·전송은 사용자가 카드에서 승인한다.
   */
  static final Map<String, Object> PHONE_FUNCTION = function(CodiPhoneAction.definition());

  /** 엔진이 직접 처리하는 도구 정의(name·description·inputSchema) → Responses 함수 도구. */
  static Map<String, Object> function(Map<String, Object> definition) {
    var tool = new java.util.LinkedHashMap<String, Object>();
    tool.put("type", "function");
    tool.put("name", definition.get("name"));
    tool.put("description", definition.get("description"));
    tool.put("parameters", definition.get("inputSchema"));
    // 선택 인자(target·when 등)가 있어 strict 형식(모든 인자 필수)이 맞지 않는다.
    tool.put("strict", false);
    return java.util.Collections.unmodifiableMap(tool);
  }

  /**
   * 이번 요청의 도구(Claude 앱과 같이 전부): (학원 도구 턴) 이 연결의 도구 전부를 허용한 F2R·Wiki MCP → 웹 검색 → phone_action.
   * 순서가 턴마다 같아 앞부분 캐시가 유지된다.
   */
  static List<Map<String, Object>> tools(CodiAgentMcp.Turn turn) {
    var tools = new ArrayList<Map<String, Object>>();
    if (turn == null) {
      tools.add(Map.of("type", "web_search"));
      tools.add(PHONE_FUNCTION);
      return tools;
    }
    var visible = turn.visibleTools();
    if (!visible.getOrDefault(CodiAgentMcp.F2R_SERVER, List.of()).isEmpty())
      tools.add(server(CodiAgentMcp.F2R_SERVER, turn.url(), turn.bearer(), visible.getOrDefault(CodiAgentMcp.F2R_SERVER, List.of())));
    if (!visible.getOrDefault(CodiAgentMcp.WIKI_SERVER, List.of()).isEmpty())
      tools.add(server(CodiAgentMcp.WIKI_SERVER, turn.url() + "/wiki", turn.bearer(), visible.getOrDefault(CodiAgentMcp.WIKI_SERVER, List.of())));
    tools.add(Map.of("type", "web_search"));
    tools.add(PHONE_FUNCTION);
    return tools;
  }

  /** LIGHT·WORK 자리의 전체 답(WORK·학원 원장이면 F2R·Wiki 도구, 사진). */
  CodiMessages.Reply answer(List<CodiMessages.Exchange> history, String prompt, CodiGradingPhotos photos,
      CodiAgentMcp.Turn turn, CodiToolActivity activity, CodiBrain.Tier tier) {
    return answer(history, prompt, photos, turn, activity, tier, false);
  }

  /** phoneReady: Claude 쪽과 같이 CodiPhoneAction.parse(args, phoneReady)로 카드 방식을 정한다. */
  CodiMessages.Reply answer(List<CodiMessages.Exchange> history, String prompt, CodiGradingPhotos photos,
      CodiAgentMcp.Turn turn, CodiToolActivity activity, CodiBrain.Tier tier, boolean phoneReady) {
    long deadline = System.nanoTime() + turnBudget.toNanos();
    var call = new CodiFailureLog.Call("OpenAI", model(tier));
    var done = attempt(model(tier), withTurnContext(input(history, prompt, photos), CodiMessages.dynamicContext(clock)),
        turn, activity, deadline, phoneReady, call);
    if (done.text().isEmpty() && (turn == null || turn.decisions().isEmpty() && !turn.deviceConsentRequested()))
      throw failure("empty_response", turn, call, null, null, null);
    return new CodiMessages.Reply(done.text(), done.model(),
        new CodiMessages.Usage(done.input() - done.cached(), done.output(), done.cached(), 0), done.phone());
  }

  Completion student(CodiBrain.Tier tier, String instructions, List<CodiMessages.Exchange> history, String question,
      byte[] photo, String mime) {
    return student(tier, instructions, history, question, photo, mime, null);
  }

  /**
   * 학생 코디 한 턴(저장 안 함). 도구는 웹 검색 + 학생 본인 범위 도구(tools, 함수 호출)뿐 — 원장 F2R·Wiki 도구(MCP)는 붙지 않는다.
   * 모델이 함수를 부르면 결과를 붙여 다시 묻는다(최대 CodiStudentModels.MAX_TOOL_ROUNDS). CHAT 자리면 extraRule을 끝에 붙이고,
   * 쓸 수 없으면(4xx) null. 거절이면 빈 글.
   */
  Completion student(CodiBrain.Tier tier, String instructions, List<CodiMessages.Exchange> history, String question,
      byte[] photo, String mime, CodiStudentModels.Tools tools) {
    return studentWith(model(tier), instructions, history, question, photo, mime, tools);
  }

  /** 위와 같지만 자리 설정 대신 정해 준 모델로 답한다(학생 코디의 솔 자리). */
  Completion studentWith(String model, String instructions, List<CodiMessages.Exchange> history, String question,
      byte[] photo, String mime, CodiStudentModels.Tools tools) {
    var input = input(history, question, null);
    if (photo != null) {
      @SuppressWarnings("unchecked")
      var last = (Map<String, Object>) input.getLast();
      var content = new ArrayList<Map<String, Object>>();
      content.add(image(photo, mime));
      @SuppressWarnings("unchecked")
      var text = (List<Map<String, Object>>) last.get("content");
      content.addAll(text);
      input.set(input.size() - 1, Map.of("role", "user", "content", content));
    }
    var functions = new ArrayList<Map<String, Object>>();
    functions.add(Map.of("type", "web_search"));
    if (tools != null) tools.specs().forEach(spec -> functions.add(CodiStudentModels.openAiFunction(spec)));
    long in = 0, out = 0, cached = 0;
    String answered = model;
    var studentCall = new CodiFailureLog.Call("OpenAI", model);
    for (int round = 0; round <= CodiStudentModels.MAX_TOOL_ROUNDS; round++) {
      var body = new java.util.LinkedHashMap<String, Object>();
      body.put("model", model);
      body.put("store", false);
      body.put("instructions", instructions);
      body.put("input", input);
      body.put("tools", functions);
      if (tools != null) body.put("include", List.of("reasoning.encrypted_content"));
      body.put("max_output_tokens", CodiLimits.DEEP_OUTPUT_TOKENS);
      JsonNode response = post(body, key(model), studentCall);
      var usage = response.path("usage");
      in += usage.path("input_tokens").asLong();
      out += usage.path("output_tokens").asLong();
      cached += usage.path("input_tokens_details").path("cached_tokens").asLong();
      answered = response.path("model").asText(model);
      var calls = new ArrayList<JsonNode>();
      for (var item : response.path("output"))
        if ("function_call".equals(item.path("type").asText())) calls.add(item);
      if (!calls.isEmpty() && tools != null && round < CodiStudentModels.MAX_TOOL_ROUNDS) {
        response.path("output").forEach(input::add);
        for (var call : calls) {
          Map<String, Object> arguments;
          try {
            arguments = json.readValue(call.path("arguments").asText("{}"),
                new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
          } catch (tools.jackson.core.JacksonException e) {
            arguments = Map.of();
          }
          input.add(Map.of("type", "function_call_output", "call_id", call.path("call_id").asText(),
              "output", tools.run(call.path("name").asText(), arguments == null ? Map.of() : arguments)));
        }
        // 도구가 읽어 둔 그림(문항 지문 그림 등): 함수 결과 글에는 그림이 없으므로 바로 뒤 사용자 차례에 그림으로 붙인다.
        var shots = tools.takeImages();
        if (!shots.isEmpty()) {
          var content = new ArrayList<Map<String, Object>>();
          for (var shot : shots) {
            content.add(Map.of("type", "input_text", "text", shot.label()));
            content.add(image(shot.bytes(), shot.mimeType()));
          }
          input.add(Map.of("role", "user", "content", content));
        }
        continue;
      }
      if (!calls.isEmpty()) throw failure("tool_rounds", null, studentCall, null, null, null);
      var text = new StringBuilder();
      boolean refused = false;
      for (var item : response.path("output")) {
        if (!"message".equals(item.path("type").asText())) continue;
        for (var part : item.path("content")) {
          if ("output_text".equals(part.path("type").asText())) text.append(CodiCitations.clean(part.path("text").asText()));
          if ("refusal".equals(part.path("type").asText())) refused = true;
        }
      }
      return new Completion(refused ? "" : text.toString(), answered, in, out, cached);
    }
    throw failure("tool_rounds", null, studentCall, null, null, null);
  }

  static List<Object> input(List<CodiMessages.Exchange> history, String prompt, CodiGradingPhotos photos) {
    var input = new ArrayList<Object>();
    for (var exchange : history) {
      if (!exchange.images().isEmpty()) {
        // 지난 턴 사진(최근 몇 장만): 그 턴의 사용자 차례에 그림으로 다시 붙인다. 앞부분이 그대로라 공급자 자동 캐시가 재사용한다.
        var earlier = new ArrayList<Map<String, Object>>();
        earlier.add(Map.of("type", "input_text", "text", exchange.question()));
        for (var photo : exchange.images()) earlier.add(image(photo.bytes(), photo.mediaType().asString()));
        input.add(Map.of("role", "user", "content", earlier));
      } else if (!exchange.question().isBlank()) input.add(Map.of("role", "user", "content", exchange.question()));
      if (!exchange.answer().isBlank()) input.add(Map.of("role", "assistant", "content", exchange.answer()));
    }
    var content = new ArrayList<Map<String, Object>>();
    content.add(Map.of("type", "input_text", "text", prompt));
    if (photos != null)
      for (var photo : photos.items()) content.add(image(photo.bytes(), photo.mediaType().asString()));
    input.add(Map.of("role", "user", "content", content));
    return input;
  }

  /**
   * 이번 턴 맥락(한국 시각(분 단위)·기억·기기 상태·먼저 알리기 요약)을 지난 대화 뒤, 사용자 차례 바로 앞의 developer 메시지로 둔다.
   * instructions 끝에 두면 매 분·매 턴 바뀌는 글이 지난 대화보다 앞에 있어 공급자 자동 캐시가 지난 대화를 한 번도 재사용하지
   * 못했다(긴 대화일수록 첫 글자가 늦어짐). 사용자 차례에는 지금처럼 사용자 글만 간다.
   */
  static List<Object> withTurnContext(List<Object> input, String context) {
    if (context == null || context.isBlank()) return input;
    input.add(input.size() - 1, Map.of("role", "developer", "content", context));
    return input;
  }

  /**
   * phone_action 함수 호출은 Claude 쪽(CodiMessages.receive)과 같이 카드로 바꿔 바로 돌려주고, 값이 맞지 않으면 그 이유를
   * function_call_output으로 돌려 모델이 다시 묻게 한다.
   */
  private Attempt attempt(String model, List<Object> input, CodiAgentMcp.Turn turn, CodiToolActivity activity,
      long deadline, boolean phoneReady, CodiFailureLog.Call call) {
    String key = key(model);
    // 고정 지시만. 매번 바뀌는 이번 턴 맥락은 withTurnContext 가 지난 대화 뒤에 둔다(캐시 앞부분을 바꾸지 않게).
    String instructions = CodiMessages.system(CodiMessages.OPENAI, turn != null);
    var live = activity;

    long inputTokens = 0, outputTokens = 0, cachedTokens = 0;
    int retries = 0;
    String room = ROOM.get();
    var tools = tools(turn);
    // 지난 턴에 받은 도구 목록을 맨 앞에 둔다: OpenAI가 우리 서버에서 도구를 다시 가져오지 않는다(첫 글자가 빨라짐).
    var reused = listedTools.reuse(room, tools);
    input.addAll(0, reused);
    while (System.nanoTime() < deadline) {
      var request = new java.util.LinkedHashMap<String, Object>();
      request.put("model", model);
      request.put("store", false);
      request.put("stream", true);
      request.put("instructions", instructions);
      request.put("include", List.of("reasoning.encrypted_content"));
      if (reasoningSummary) request.put("reasoning", Map.of("summary", "auto"));
      if (room != null) request.put("prompt_cache_key", cacheKey(room));
      request.put("input", input);
      request.put("tools", tools);
      request.put("max_output_tokens", CodiLimits.DEEP_OUTPUT_TOKENS);
      JsonNode response;
      CodiTurnTiming.request();
      try {
        response = stream(request, key, deadline, turn, live, call, !reused.isEmpty());
      } catch (ListsRejected rejected) {
        // 지난 턴 도구 목록을 넣은 요청이 4xx면 그 목록을 빼고 한 번 다시 보낸다(OpenAI가 도구를 새로 가져온다).
        input.subList(0, reused.size()).clear();
        reused = List.of();
        listedTools.forget(room);
        LOG.warn("Codi reused tool list rejected; resending without it");
        continue;
      } catch (SummaryUnavailable unavailable) {
        reasoningSummary = false;
        LOG.warn("Codi reasoning summary unavailable for this key; continuing without it");
        continue;
      } catch (RateLimited limited) {
        // 분당 한도: 앞 라운드까지 쌓인 input 은 그대로 두고 같은 요청을 다시 보낸다(store=false).
        // 실패한 응답 안의 도구 호출은 사라져 모델이 다시 부를 수 있다 — F2R 쓰기는 f2r_confirm 이 있어 겹쳐 기록되지 않는다.
        long remainingMs = (deadline - System.nanoTime()) / 1_000_000;
        if (!retryAllowed(retries, limited.streamed, remainingMs, limited.waitMs)) throw limited.original.get();
        retries++;
        CodiFailureLog.retry("rate_limit", call, limited.type, limited.waitMs, retries);
        if (live != null) {
          live.finish(); // 실패한 응답에서 시작한 도구 줄은 결과를 받지 못했다
          live.progress(RATE_LIMIT_STEP, RATE_LIMIT_LABEL, RATE_LIMIT_NOTE, false);
        }
        pause(limited.waitMs, turn, call);
        if (live != null) live.progress(RATE_LIMIT_STEP, RATE_LIMIT_LABEL, "기다린 뒤 이어서 진행했습니다.", true);
        continue;
      }
      for (var item : response.path("output"))
        if ("mcp_list_tools".equals(item.path("type").asText()))
          listedTools.keep(room, item, item.path("server_label").asText(), item.hasNonNull("error"), tools);
      var usage = response.path("usage");
      inputTokens += usage.path("input_tokens").asLong();
      outputTokens += usage.path("output_tokens").asLong();
      cachedTokens += usage.path("input_tokens_details").path("cached_tokens").asLong();
      CodiTurnTiming.usage(usage.path("input_tokens").asLong(),
          usage.path("input_tokens_details").path("cached_tokens").asLong(), usage.path("output_tokens").asLong(),
          usage.path("output_tokens_details").path("reasoning_tokens").asLong());

      var groups = turn == null ? List.<CodiAgentMcp.GradingImages>of() : turn.takeGradingPhotos();
      if (!groups.isEmpty()) {
        response.path("output").forEach(input::add);
        for (var group : groups) {
          var images = new ArrayList<Map<String, Object>>();
          images.add(Map.of("type", "input_text", "text", group.header()));
          for (int i = 0; i < group.images().size(); i++) images.add(image(group.images().get(i), group.mimeType(i)));
          input.add(Map.of("role", "user", "content", images));
        }
        continue;
      }

      var answer = new StringBuilder();
      var calls = new ArrayList<JsonNode>();
      for (var item : response.path("output")) {
        if ("function_call".equals(item.path("type").asText())) calls.add(item);
        if (!"message".equals(item.path("type").asText())) continue;
        for (var part : item.path("content")) {
          String type = part.path("type").asText();
          // 웹 검색 출처 「([사이트](주소))」는 도메인 칩으로 그리기 좋게 다듬고, 쓸 수 없는 출처는 빈 괄호 없이 뺀다.
          if ("output_text".equals(type)) answer.append(CodiCitations.clean(part.path("text").asText()));
          if ("refusal".equals(type)) answer.append(part.path("refusal").asText());
        }
      }
      String answerModel = response.path("model").asText(model);
      if (!calls.isEmpty()) {
        // 로컬 함수는 phone_action 하나뿐이다. 서버는 실행하지 않고 카드로 바꿔 돌려준다(사용자가 카드에서 방식을 고르고 승인).
        String rejection;
        try {
          if (!CodiPhoneAction.TOOL.equals(calls.getFirst().path("name").asText()))
            throw new IllegalArgumentException("지원하지 않는 도구입니다.");
          var plan = CodiPhoneAction.parse(arguments(calls.getFirst()), phoneReady);
          String lead = answer.toString().strip();
          return new Attempt(CodiPhoneAction.withCard(lead, plan), answerModel,
              inputTokens, outputTokens, cachedTokens, plan);
        } catch (IllegalArgumentException | IllegalStateException rejected) {
          rejection = rejected.getMessage() == null ? "값을 확인해 주세요." : rejected.getMessage();
        }
        // 값이 맞지 않으면(방 이름 없음·연락처 포함 등) 모델이 사용자에게 다시 묻게 한다. 기기에는 아무것도 넘기지 않는다.
        response.path("output").forEach(input::add);
        for (var fn : calls) {
          var output = new java.util.LinkedHashMap<String, Object>();
          output.put("type", "function_call_output");
          output.put("call_id", fn.path("call_id").asText());
          output.put("output", rejection);
          input.add(output);
        }
        continue;
      }
      return new Attempt(answer.toString(), answerModel,
          inputTokens, outputTokens, cachedTokens, null);
    }
    throw failure("provider_timeout", turn, call, "deadline", null, null);
  }

  /**
   * 분당 한도 초과를 다시 물어도 되는가: 한 턴에 RATE_LIMIT_RETRIES 번까지, 이번 응답에서 답 글이 아직 화면에 안 나갔고
   * (이미 나간 글은 되돌릴 수 없다), 기다린 뒤에도 RATE_LIMIT_MIN_REMAINING_MS 이상 남을 때만.
   */
  static boolean retryAllowed(int retries, boolean streamed, long remainingMs, long waitMs) {
    return retries < RATE_LIMIT_RETRIES && !streamed && remainingMs - waitMs >= RATE_LIMIT_MIN_REMAINING_MS;
  }

  /**
   * 기다릴 시간(ms): OpenAI 가 준 retry-after-ms → retry-after(초) → 오류 문장의 「try again in 1.234s / 20ms」 숫자 순.
   * 없으면 RATE_LIMIT_DEFAULT_WAIT_MS, 최대 RATE_LIMIT_MAX_WAIT_MS. 문장은 숫자만 읽고 어디에도 남기지 않는다.
   */
  static long rateLimitWaitMs(String retryAfterMs, String retryAfter, String message) {
    Double hinted = number(retryAfterMs);
    if (hinted == null && number(retryAfter) != null) hinted = number(retryAfter) * 1000;
    if (hinted == null && message != null) {
      var matcher = TRY_AGAIN.matcher(message);
      if (matcher.find()) {
        double value = Double.parseDouble(matcher.group(1));
        hinted = "ms".equalsIgnoreCase(matcher.group(2)) ? value : value * 1000;
      }
    }
    long wait = hinted == null ? RATE_LIMIT_DEFAULT_WAIT_MS : (long) Math.ceil(hinted);
    return Math.max(0, Math.min(RATE_LIMIT_MAX_WAIT_MS, wait));
  }

  private static Double number(String value) {
    if (value == null || !value.strip().matches("\\d+(\\.\\d+)?")) return null;
    return Double.parseDouble(value.strip());
  }

  private void pause(long waitMs, CodiAgentMcp.Turn turn, CodiFailureLog.Call call) {
    try {
      sleeper.sleep(waitMs);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw failure("provider_connection", turn, call, "interrupted", null, e);
    }
  }

  /**
   * 분당 한도 초과(rate_limit_exceeded). attempt 가 기다렸다 다시 묻고, 못 하면 original(원래 실패, 502 한 줄)로 바꾼다.
   * 원래 실패는 만들 때 실패 줄을 남기므로 다시 묻는 동안에는 만들지 않는다. type 은 고정 분류만이다.
   */
  /** 이 키·모델이 생각 요약(reasoning.summary)을 받지 않는다는 400. attempt 가 요약 없이 같은 요청을 다시 보낸다. */
  private static final class SummaryUnavailable extends RuntimeException {
    SummaryUnavailable() {
      super(null, null, false, false);
    }
  }

  /** 지난 턴 도구 목록을 넣은 요청이 4xx를 받았다. attempt 가 목록을 빼고 다시 보낸다. */
  private static final class ListsRejected extends RuntimeException {
    ListsRejected() {
      super(null, null, false, false);
    }
  }

  /** 400 오류가 생각 요약 칸(reasoning.summary) 때문인가. */
  static boolean summaryRejected(int status, String param) {
    return status == 400 && param != null && param.startsWith("reasoning");
  }

  private static final class RateLimited extends RuntimeException {
    final long waitMs;
    final boolean streamed;
    final String type;
    final java.util.function.Supplier<RuntimeException> original;

    RateLimited(long waitMs, boolean streamed, java.util.function.Supplier<RuntimeException> original) {
      super(null, null, false, false);
      this.waitMs = waitMs;
      this.streamed = streamed;
      this.type = RATE_LIMIT;
      this.original = original;
    }
  }

  private Map<String, Object> arguments(JsonNode call) {
    try {
      Map<String, Object> arguments = json.readValue(call.path("arguments").asText("{}"),
          new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
      return arguments == null ? Map.of() : arguments;
    } catch (tools.jackson.core.JacksonException e) {
      throw new IllegalArgumentException("도구 입력 형식이 맞지 않습니다.");
    }
  }

  /** 코디 시험지 한 문제(CodiExam). 고정 지시가 맨 앞이라 공급자 자동 캐시가 붙는다. 도구 결과는 desk가 준다. */
  CodiExam.Solved exam(String model, String context, CodiExam.Question question, List<Map<String, Object>> tools, CodiExam.Desk desk) {
    var input = withTurnContext(input(question.exchanges(), question.question(), null), context);
    var functions = tools.stream().map(CodiChatGpt::function).toList();
    var log = new CodiFailureLog.Call("OpenAI", model);
    var calls = new ArrayList<CodiExam.Call>();
    var tokens = new ArrayList<CodiExam.Tokens>();
    long began = System.nanoTime();
    var text = new StringBuilder();
    for (int round = 0; round < CodiExam.ROUNDS; round++) {
      var body = new java.util.LinkedHashMap<String, Object>();
      body.put("model", model);
      body.put("store", false);
      body.put("instructions", CodiMessages.system(CodiMessages.OPENAI, true));
      body.put("include", List.of("reasoning.encrypted_content"));
      body.put("prompt_cache_key", "codi-exam");
      body.put("input", input);
      body.put("tools", functions);
      body.put("max_output_tokens", CodiLimits.DEEP_OUTPUT_TOKENS);
      var response = post(body, key(model), log);
      var usage = response.path("usage");
      long cached = usage.path("input_tokens_details").path("cached_tokens").asLong();
      tokens.add(new CodiExam.Tokens(usage.path("input_tokens").asLong() - cached, usage.path("output_tokens").asLong(), cached, 0));
      text.setLength(0);
      var asked = new ArrayList<JsonNode>();
      for (var item : response.path("output")) {
        if ("function_call".equals(item.path("type").asText())) asked.add(item);
        if ("message".equals(item.path("type").asText()))
          for (var part : item.path("content"))
            if ("output_text".equals(part.path("type").asText())) text.append(part.path("text").asText());
      }
      if (asked.isEmpty()) break;
      response.path("output").forEach(input::add);
      for (var call : asked) {
        String name = call.path("name").asText();
        Map<String, Object> args = json.readValue(call.path("arguments").asText("{}"),
            new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
        calls.add(new CodiExam.Call(name, args));
        input.add(Map.of("type", "function_call_output", "call_id", call.path("call_id").asText(), "output", desk.result(name, args)));
      }
    }
    return new CodiExam.Solved(calls, text.toString(), tokens, (System.nanoTime() - began) / 1_000_000);
  }

  /** 자동 압축 요약·기억 후보(가벼운 모델, 저장 안 함). 지시문을 instructions 맨 앞에 둬 공급자 자동 캐시가 앞부분을 재사용한다. */
  String summarize(String instruction, String transcript) {
    return text(false, instruction, transcript, CodiCompaction.SUMMARY_TOKENS).text();
  }

  /** 도구 없는 한 번의 글 답(비서 비교·회의 정리 등). 저장 안 함. */
  Completion text(boolean work, String instruction, String input, int maxTokens) {
    String model = model(work);
    Map<String, Object> body = Map.of("model", model, "store", false, "instructions", instruction,
        "input", input, "max_output_tokens", maxTokens);
    var response = post(body, key(model), new CodiFailureLog.Call("OpenAI", model));
    var text = new StringBuilder();
    for (var item : response.path("output")) {
      if (!"message".equals(item.path("type").asText())) continue;
      for (var part : item.path("content"))
        if ("output_text".equals(part.path("type").asText())) text.append(part.path("text").asText());
    }
    var usage = response.path("usage");
    return new Completion(text.toString(), response.path("model").asText(model), usage.path("input_tokens").asLong(),
        usage.path("output_tokens").asLong(), usage.path("input_tokens_details").path("cached_tokens").asLong());
  }

  /** 함수 하나를 반드시 고르게 한다(휴대폰 화면 조작). content는 Responses API 입력 블록. */
  Call call(boolean work, String instruction, List<Map<String, Object>> content, List<Map<String, Object>> functions) {
    String model = model(work);
    var body = new java.util.LinkedHashMap<String, Object>();
    body.put("model", model);
    body.put("store", false);
    body.put("instructions", instruction);
    body.put("input", List.of(Map.of("role", "user", "content", content)));
    body.put("tools", functions);
    body.put("tool_choice", "required");
    body.put("parallel_tool_calls", false);
    body.put("max_output_tokens", CodiLimits.OUTPUT_TOKENS);
    var call = new CodiFailureLog.Call("OpenAI", model);
    var response = post(body, key(model), call);
    var calls = new ArrayList<JsonNode>();
    for (var item : response.path("output"))
      if ("function_call".equals(item.path("type").asText())) calls.add(item);
    if (calls.size() != 1) throw failure("function_call", null, call, "calls_" + calls.size(), null, null);
    var usage = response.path("usage");
    try {
      Map<String, Object> arguments = json.readValue(calls.getFirst().path("arguments").asText("{}"),
          new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
      return new Call(calls.getFirst().path("name").asText(), arguments == null ? Map.of() : arguments,
          usage.path("input_tokens").asLong(), usage.path("output_tokens").asLong(),
          usage.path("input_tokens_details").path("cached_tokens").asLong());
    } catch (tools.jackson.core.JacksonException e) {
      throw failure("function_arguments", null, call, null, null, e);
    }
  }

  /**
   * 도구 없는 짧은 글을 스트리밍으로(비서들에게 묻기 종합 의견). 고정 지시(instructions)가 앞이라 OpenAI 자동 prompt caching이 붙는다.
   * 글 조각은 나오는 대로 delta로 넘기고, 끝나면 전체 글을 돌려준다.
   */
  String textStream(boolean work, String instruction, String input, int maxTokens, Consumer<String> delta) {
    String model = model(work);
    var call = new CodiFailureLog.Call("OpenAI", model);
    Map<String, Object> body = Map.of("model", model, "store", false, "stream", true, "instructions", instruction,
        "input", input, "max_output_tokens", maxTokens);
    try {
      var request = HttpRequest.newBuilder(endpoint)
          .timeout(Duration.ofSeconds(120))
          .header("Content-Type", "application/json")
          .header("Accept", "text/event-stream")
          .header("Authorization", "Bearer " + key(model))
          .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
      var response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
      try (var stream = response.body()) {
        if (response.statusCode() != 200)
          throw httpFailure(response.statusCode(), new String(stream.readNBytes(4096), StandardCharsets.UTF_8), null, call,
              response.headers());
        var text = new StringBuilder();
        var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
          if (!line.startsWith("data:")) continue;
          String data = line.substring(5).strip();
          if (data.isEmpty() || "[DONE]".equals(data)) continue;
          var event = json.readTree(data);
          switch (event.path("type").asText()) {
            case "response.output_text.delta" -> {
              String part = event.path("delta").asText();
              text.append(part);
              delta.accept(part);
            }
            case "response.completed" -> { return text.toString(); }
            case "response.failed", "response.incomplete", "error" -> {
              String type = streamErrorType(event);
              if (CodiQuota.openAiExhausted(type)) throw CodiQuota.exhausted("OpenAI", type, call, type, null);
              throw failure("stream_failed", null, call, event.path("type").asText(), null, null);
            }
            default -> { }
          }
        }
        return text.toString();
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw failure("provider_connection", null, call, "interrupted", null, e);
    } catch (IOException | tools.jackson.core.JacksonException e) {
      throw failure("provider_connection", null, call, CodiFailureLog.timedOut(e) ? "provider_timeout" : "io", null, e);
    }
  }

  private JsonNode post(Map<String, Object> body, String key, CodiFailureLog.Call call) {
    try {
      var request = HttpRequest.newBuilder(endpoint)
          .timeout(Duration.ofSeconds(120))
          .header("Content-Type", "application/json")
          .header("Authorization", "Bearer " + key)
          .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
      var response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200)
        throw httpFailure(response.statusCode(), response.body(), null, call, response.headers());
      return json.readTree(response.body());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw failure("provider_connection", null, call, "interrupted", null, e);
    } catch (IOException | tools.jackson.core.JacksonException e) {
      throw failure("provider_connection", null, call, CodiFailureLog.timedOut(e) ? "provider_timeout" : "io", null, e);
    }
  }

  private JsonNode stream(Map<String, Object> body, String key, long deadline,
      CodiAgentMcp.Turn turn, CodiToolActivity activity, CodiFailureLog.Call call, boolean reusedLists) {
    try {
      long timeout = Math.max(1, deadline - System.nanoTime());
      var request = HttpRequest.newBuilder(endpoint)
          .timeout(Duration.ofNanos(timeout))
          .header("Content-Type", "application/json")
          .header("Accept", "text/event-stream")
          .header("Authorization", "Bearer " + key)
          .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
      var response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
      try (var input = response.body()) {
        if (response.statusCode() != 200) {
          int status = response.statusCode();
          String detail = new String(input.readNBytes(4096), StandardCharsets.UTF_8);
          // 사용 한도 소진(insufficient_quota 등)은 CodiQuota 가 맡고 다시 묻지 않는다. 분당 한도만 기다렸다 다시 묻는다.
          if (body.containsKey("reasoning") && summaryRejected(status, errorParam(detail))) throw new SummaryUnavailable();
          if (reusedLists && status >= 400 && status < 500 && status != 429) throw new ListsRejected();
          if (CodiQuota.openAiCode(status, detail) == null && RATE_LIMIT.equals(errorType(detail)))
            throw new RateLimited(rateLimitWaitMs(response.headers().firstValue("retry-after-ms").orElse(null),
                response.headers().firstValue("retry-after").orElse(null), errorMessage(detail)), false,
                () -> httpFailure(status, detail, turn, call, response.headers()));
          throw httpFailure(status, detail, turn, call, response.headers());
        }
        java.util.concurrent.CompletableFuture.delayedExecutor(Math.max(1, deadline - System.nanoTime()),
            TimeUnit.NANOSECONDS).execute(() -> {
              try { input.close(); } catch (IOException ignored) { }
            });
        var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        var data = new StringBuilder();
        var thinking = new StringBuilder();
        boolean streamed = false;
        String line;
        boolean first = true;
        while ((line = reader.readLine()) != null) {
          if (first) {
            CodiTurnTiming.firstByte();
            first = false;
          }
          if (line.startsWith("data:")) {
            if (!data.isEmpty()) data.append('\n');
            data.append(line.substring(5).stripLeading());
          } else if (line.isEmpty() && !data.isEmpty()) {
            var event = json.readTree(data.toString());
            data.setLength(0);
            switch (event.path("type").asText()) {
              case "response.output_text.delta", "response.refusal.delta" -> {
                if (turn == null || !turn.hasPendingPhotos()) {
                  activity.accept(event.path("delta").asText());
                  streamed = true;
                }
              }
              case "response.reasoning_summary_part.added" -> thinking.setLength(0);
              case "response.reasoning_summary_text.delta" -> {
                // 생각 요약은 답 글이 아니다: 「생각 중」 진행 줄로만 보인다(제목 한 줄, 기록에는 남지 않음).
                thinking.append(event.path("delta").asText());
                if (activity != null) activity.thinking(thinking.toString());
              }
              case "response.output_item.added" -> {
                var item = event.path("item");
                String type = item.path("type").asText();
                if (activity != null) {
                  if ("reasoning".equals(type)) {
                    thinking.setLength(0);
                    activity.thinking("");
                  } else activity.thought();
                  if ("mcp_list_tools".equals(type))
                    activity.liveProgress(item.path("id").asText(), CodiToolActivity.TOOLS_LABEL, "", false);
                  if ("web_search_call".equals(type))
                    activity.progress(item.path("id").asText(), CodiToolActivity.WEB_LABEL, "", false);
                }
                if (type.equals("mcp_call") || type.equals("web_search_call") || type.equals("function_call")) {
                  call.tool();
                  CodiTurnTiming.toolCall();
                }
                // 웹 검색 결과는 남의 글이다: 이번 턴에 휴대폰 작업을 바로 시작하지 않고 원장 카드로 돌린다(CodiAgentMcp.phone_task).
                if (turn != null && readsWeb(type)) turn.markTainted("web");
                if ("mcp_call".equals(type))
                  activity.start(item.path("server_label").asText(), item.path("id").asText(), item.path("name").asText());
              }
              case "response.output_item.done" -> {
                var item = event.path("item");
                String doneType = item.path("type").asText();
                if (activity != null && "reasoning".equals(doneType)) activity.thought();
                if (activity != null && "mcp_list_tools".equals(doneType))
                  activity.liveProgress(item.path("id").asText(), CodiToolActivity.TOOLS_LABEL,
                      CodiToolActivity.TOOLS_DONE, true);
                if (activity != null && "web_search_call".equals(doneType))
                  activity.progress(item.path("id").asText(), CodiToolActivity.WEB_LABEL, CodiToolActivity.WEB_DONE, true);
                if ("mcp_list_tools".equals(doneType)) CodiTurnTiming.toolsListed();
                if ("mcp_call".equals(item.path("type").asText())) {
                  // F2R 도구는 막힌 요청을 정상 결과 {"error":...}로 돌려준다. 그것도 실패로 남겨 다음 턴 기록에 성공처럼 남지 않게 한다.
                  String output = item.path("output").isString() ? item.path("output").asText() : null;
                  boolean failed = item.hasNonNull("error");
                  if (failed || CodiToolActivity.reportsError(output)) {
                    call.toolError();
                    // 고정 오류 코드만 남긴다(인자·결과·오류 본문은 남기지 않음).
                    LOG.warn("Codi mcp_call failed call={} tool={} code={}", item.path("id").asText(),
                        item.path("name").asText(), failed ? mcpErrorCode(item.path("error")) : "tool_reported_error");
                  }
                  activity.result(item.path("id").asText(), failed, failed ? "" : CodiToolActivity.summarize(output));
                }
              }
              case "response.completed" -> { return event.required("response"); }
              case "response.failed", "response.incomplete", "error" -> {
                String type = streamErrorType(event);
                if (CodiQuota.openAiExhausted(type)) throw CodiQuota.exhausted("OpenAI", type, call, type, null);
                if (RATE_LIMIT.equals(type)) {
                  boolean shown = streamed;
                  throw new RateLimited(rateLimitWaitMs(null, null, streamErrorMessage(event)), shown,
                      () -> failure("incomplete_response", turn, call, type, null, null));
                }
                throw failure("incomplete_response", turn, call, type, null, null);
              }
              default -> { }
            }
          }
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw failure("provider_connection", turn, call, "interrupted", null, e);
    } catch (IOException | tools.jackson.core.JacksonException e) {
      throw failure("provider_connection", turn, call, CodiFailureLog.timedOut(e) ? "provider_timeout" : "io", null, e);
    }
    throw failure("incomplete_response", turn, call, "stream_ended", null, null);
  }

  /** 스트림 실패 이벤트의 고정 분류만(오류 code·type, 미완료 사유). message 는 원문이 섞일 수 있어 쓰지 않는다. */
  /** 응답 스트림의 이 항목이 웹 검색(바깥 사이트 글)인가. */
  static boolean readsWeb(String itemType) {
    return "web_search_call".equals(itemType);
  }

  private static String streamErrorType(JsonNode event) {
    for (var value : List.of(event.path("response").path("error").path("code"),
        event.path("response").path("incomplete_details").path("reason"),
        event.path("error").path("code"), event.path("code"), event.path("error").path("type")))
      if (value.isString() && !value.asText().isBlank()) return value.asText();
    return event.path("type").asText();
  }

  /** 스트림 실패 이벤트의 오류 문장. 기다릴 시간 숫자를 읽는 데만 쓰고 남기지 않는다. */
  private static String streamErrorMessage(JsonNode event) {
    for (var value : List.of(event.path("response").path("error").path("message"),
        event.path("error").path("message"), event.path("message")))
      if (value.isString() && !value.asText().isBlank()) return value.asText();
    return null;
  }

  /** mcp_call 오류의 고정 코드(type·code)만. 사람이 읽는 메시지는 남기지 않는다. */
  static String mcpErrorCode(JsonNode error) {
    if (error.isString()) return "string_error";
    for (var key : List.of("code", "type"))
      if (error.path(key).isString() || error.path(key).isNumber()) {
        String v = error.path(key).asText();
        if (v.matches("[A-Za-z0-9_.-]{1,60}")) return v;
      }
    return "unknown";
  }

  private static Map<String, Object> server(String name, String url, String bearer, List<String> allowed) {
    // The F2R engine retains its own authenticated draft and confirmation card.
    return Map.of("type", "mcp", "server_label", name, "server_url", url,
        "authorization", bearer, "require_approval", "never", "allowed_tools", List.copyOf(allowed));
  }

  private static Map<String, Object> image(byte[] bytes, String mime) {
    return Map.of("type", "input_image", "image_url", "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes));
  }

  private String key(String model) {
    // 「열쇠 한곳」(금고)의 ChatGPT 열쇠가 먼저, 없으면 지금처럼 CODI_OPENAI_KEY_FILE.
    String vault = ServiceKeys.lookup(ServiceKey.CODI_OPENAI_API_KEY, null);
    if (vault != null && !model.isBlank() && vault.matches("sk-[A-Za-z0-9_-]+")) return vault;
    try {
      if (!keyFile.isBlank() && !model.isBlank()) {
        String key = Files.readString(Path.of(keyFile)).strip();
        if (key.matches("sk-[A-Za-z0-9_-]+")) return key;
      }
    } catch (IOException ignored) { }
    CodiFailureLog.warn(503, "config", "key_missing", CodiFailureLog.Call.before("OpenAI", model), null, null, null);
    throw new CodiFailureLog.Logged("ChatGPT 연결 설정을 확인해 주세요.");
  }

  /**
   * 키의 사용 한도를 다 썼다(insufficient_quota·billing_hard_limit_reached): 다시 시도하거나 다른 모델로 넘기지 않고
   * 짧은 안내만 낸다(CodiQuota). 그 밖의 오류는 지금까지와 같다(분당 한도 rate_limit_exceeded 는 스트림 대화에서만
   * stream 이 RateLimited 로 바꿔 attempt 가 기다렸다 다시 묻고, 못 하면 이 실패가 된다).
   */
  private RuntimeException httpFailure(int status, String detail, CodiAgentMcp.Turn turn, CodiFailureLog.Call call,
      java.net.http.HttpHeaders headers) {
    String request = headers.firstValue("x-request-id").orElse(null);
    String code = CodiQuota.openAiCode(status, detail);
    if (code != null) return CodiQuota.exhausted("OpenAI", code, call, code, request);
    return failure(CodiMessages.providerErrorCode(status, detail), turn, call, errorType(detail), request, null);
  }

  /** OpenAI 오류 본문의 error.code(없으면 error.type)만. 읽을 수 없으면 null. */
  private String errorType(String detail) {
    try {
      var error = json.readTree(detail).path("error");
      String code = error.path("code").isString() ? error.path("code").asText() : "";
      return code.isBlank() ? error.path("type").asText("") : code;
    } catch (RuntimeException unreadable) {
      return null;
    }
  }

  /** OpenAI 오류 본문의 error.param(어느 칸이 문제인지). 읽을 수 없으면 null. */
  private String errorParam(String detail) {
    try {
      var param = json.readTree(detail).path("error").path("param");
      return param.isString() ? param.asText() : null;
    } catch (RuntimeException unreadable) {
      return null;
    }
  }

  /** OpenAI 오류 본문의 error.message. 기다릴 시간 숫자를 읽는 데만 쓰고 남기지 않는다. 읽을 수 없으면 null. */
  private String errorMessage(String detail) {
    try {
      var message = json.readTree(detail).path("error").path("message");
      return message.isString() ? message.asText() : null;
    } catch (RuntimeException unreadable) {
      return null;
    }
  }

  private static CodiMessages.ModelFailure failure(String code, CodiAgentMcp.Turn turn, CodiFailureLog.Call call,
      String detail, String request, Throwable cause) {
    return new CodiMessages.ModelFailure("openai_" + code, turn != null, call, detail, request, cause);
  }
}
