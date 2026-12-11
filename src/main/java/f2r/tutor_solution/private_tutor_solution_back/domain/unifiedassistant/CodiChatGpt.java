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
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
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
  /** 자유대화 모델을 쓸 수 없다는 4xx를 받으면 이 시간 동안 바로 다음 자리로 보낸다(프로젝트에서 허용하면 재시작 없이 돌아온다). */
  static final Duration CHAT_RETRY = Duration.ofHours(1);
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiChatGpt.class);

  /** 자유대화(luna)·일반 업무(terra)·학원 핵심 업무(sol). 모델 이름은 환경변수로만 바꾼다(코드 허용 목록 없음). */
  private final String chatModel;
  private final String lightModel;
  private final String workModel;
  private final AtomicBoolean chatUnavailableLogged = new AtomicBoolean();
  private volatile Instant chatBlockedUntil = Instant.MIN;
  private final String keyFile;
  private final InstantSource clock;
  private final ObjectMapper json;
  private final HttpClient http;
  private final URI endpoint;

  record Completion(String text, String model, long input, long output, long cached) {}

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

  private record Attempt(String text, boolean refused, String model, long input, long output, long cached,
      CodiPhoneAction.Plan phone) {
    CodiMessages.Reply reply() {
      return new CodiMessages.Reply(refused ? "" : text, model, new CodiMessages.Usage(input - cached, output, cached, 0),
          refused ? null : phone);
    }
  }

  /**
   * Claude 쪽 phoneTool()과 같은 이름·설명·입력 형식의 Responses 함수 도구. 세 자리 모두 마지막 도구로 둔다(앞부분 캐시 유지).
   * 서버는 실행하지 않고 카드로 바꾼다 — 실행·전송은 사용자가 카드에서 승인한다.
   */
  static final Map<String, Object> PHONE_FUNCTION = phoneFunction();

  private static Map<String, Object> phoneFunction() {
    var parameters = new java.util.LinkedHashMap<String, Object>();
    parameters.put("type", "object");
    parameters.put("properties", CodiPhoneAction.schema());
    parameters.put("required", List.of("app", "action"));
    var tool = new java.util.LinkedHashMap<String, Object>();
    tool.put("type", "function");
    tool.put("name", CodiPhoneAction.TOOL);
    tool.put("description", CodiPhoneAction.DESCRIPTION);
    tool.put("parameters", parameters);
    // 선택 인자(target·when 등)가 있어 strict 형식(모든 인자 필수)이 맞지 않는다.
    tool.put("strict", false);
    return java.util.Collections.unmodifiableMap(tool);
  }

  /** 자유대화 모델을 지금 시도할 수 있는가(설정 있음·4xx 뒤 대기 중 아님). */
  boolean chatReady() {
    return !chatModel.isBlank() && !clock.instant().isBefore(chatBlockedUntil);
  }

  /**
   * 자유대화(CHAT) 한 번: 도구는 웹 검색만, 지시문 끝에 넘기기 약속. 표시일 수 있는 앞부분과 거절은 화면에 흘리지 않는다.
   * 거절이면 빈 글(=넘김). 모델을 쓸 수 없으면(설정 없음·4xx) null — 호출한 쪽이 다음 자리로 보낸다. 한도 소진은 그대로 던진다.
   */
  CodiMessages.Reply chat(List<CodiMessages.Exchange> history, String prompt, CodiToolActivity activity) {
    return chat(history, prompt, activity, false);
  }

  /** phoneReady: 이 요청을 보낸 앱에서 휴대폰 직접 조작이 준비됐는가. 자유대화도 휴대폰 카드(phone_action)는 바로 만든다. */
  CodiMessages.Reply chat(List<CodiMessages.Exchange> history, String prompt, CodiToolActivity activity,
      boolean phoneReady) {
    if (!chatReady()) return null;
    try {
      long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
      return attempt(chatModel, input(history, prompt, null), null, activity, deadline, CodiEscalation.PHONE_RULE,
          phoneReady, new CodiFailureLog.Call("OpenAI", chatModel)).reply();
    } catch (CodiMessages.ModelFailure failure) {
      if (!CodiQuota.modelUnavailable(failure.code)) throw failure;
      unavailable(failure.code);
      return null;
    }
  }

  private void unavailable(String code) {
    chatBlockedUntil = clock.instant().plus(CHAT_RETRY);
    if (chatUnavailableLogged.compareAndSet(false, true))
      LOG.warn("Codi chat model {} is not available to this OpenAI project ({}); using the next tier", chatModel, code);
  }

  /** LIGHT·WORK 자리의 전체 답(WORK·학원 원장이면 F2R·Wiki 도구, 사진). */
  CodiMessages.Reply answer(List<CodiMessages.Exchange> history, String prompt, CodiGradingPhotos photos,
      CodiAgentMcp.Turn turn, CodiToolActivity activity, CodiBrain.Tier tier) {
    return answer(history, prompt, photos, turn, activity, tier, false);
  }

  /** phoneReady: Claude 쪽과 같이 CodiPhoneAction.parse(args, phoneReady)로 카드 방식을 정한다. */
  CodiMessages.Reply answer(List<CodiMessages.Exchange> history, String prompt, CodiGradingPhotos photos,
      CodiAgentMcp.Turn turn, CodiToolActivity activity, CodiBrain.Tier tier, boolean phoneReady) {
    long deadline = System.nanoTime() + Duration.ofSeconds(225).toNanos();
    var call = new CodiFailureLog.Call("OpenAI", model(tier));
    var done = attempt(model(tier), input(history, prompt, photos), turn, activity, deadline, null, phoneReady, call);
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
    boolean chat = tier == CodiBrain.Tier.CHAT;
    if (chat && !chatReady()) return null;
    String model = model(tier);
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
      body.put("instructions", chat ? instructions + "\n" + CodiEscalation.STUDENT_RULE : instructions);
      body.put("input", input);
      body.put("tools", functions);
      if (tools != null) body.put("include", List.of("reasoning.encrypted_content"));
      body.put("max_output_tokens", CodiLimits.DEEP_OUTPUT_TOKENS);
      JsonNode response;
      try {
        response = post(body, key(model), studentCall);
      } catch (CodiMessages.ModelFailure failure) {
        if (!chat || round > 0 || !CodiQuota.modelUnavailable(failure.code)) throw failure;
        unavailable(failure.code);
        return null;
      }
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
        continue;
      }
      if (!calls.isEmpty()) throw failure("tool_rounds", null, studentCall, null, null, null);
      var text = new StringBuilder();
      boolean refused = false;
      for (var item : response.path("output")) {
        if (!"message".equals(item.path("type").asText())) continue;
        for (var part : item.path("content")) {
          if ("output_text".equals(part.path("type").asText())) text.append(part.path("text").asText());
          if ("refusal".equals(part.path("type").asText())) refused = true;
        }
      }
      return new Completion(refused ? "" : text.toString(), answered, in, out, cached);
    }
    throw failure("tool_rounds", null, studentCall, null, null, null);
  }

  private static List<Object> input(List<CodiMessages.Exchange> history, String prompt, CodiGradingPhotos photos) {
    var input = new ArrayList<Object>();
    for (var exchange : history) {
      if (!exchange.question().isBlank()) input.add(Map.of("role", "user", "content", exchange.question()));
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
   * rule != null: 자유대화(도구는 웹 검색·휴대폰 카드만, 지시문 끝에 rule, 표시일 수 있는 앞부분과 거절은 화면에 흘리지 않음).
   * phone_action 함수 호출은 Claude 쪽(CodiMessages.receive)과 같이 카드로 바꿔 바로 돌려주고, 값이 맞지 않으면 그 이유를
   * function_call_output으로 돌려 모델이 다시 묻게 한다.
   */
  private Attempt attempt(String model, List<Object> input, CodiAgentMcp.Turn turn, CodiToolActivity activity,
      long deadline, String rule, boolean phoneReady, CodiFailureLog.Call call) {
    boolean chat = rule != null;
    String key = key(model);
    var tools = new ArrayList<Map<String, Object>>();
    if (turn != null && !chat) {
      tools.add(server("f2r", turn.url(), turn.bearer()));
      tools.add(server("wiki", turn.url() + "/wiki", turn.bearer()));
    }
    tools.add(Map.of("type", "web_search"));
    tools.add(PHONE_FUNCTION);
    String instructions = CodiMessages.SYSTEM + "\n" + CodiMessages.dynamicContext(clock) + (chat ? "\n" + rule : "");
    var live = chat ? new CodiToolActivity(new CodiEscalation.Guard(activity), ignored -> {}) : activity;

    long inputTokens = 0, outputTokens = 0, cachedTokens = 0;
    while (System.nanoTime() < deadline) {
      var request = Map.of("model", model, "store", false, "stream", true,
          "instructions", instructions,
          "include", List.of("reasoning.encrypted_content"),
          "input", input, "tools", tools, "max_output_tokens", CodiLimits.DEEP_OUTPUT_TOKENS);
      var response = stream(request, key, deadline, turn, live, chat, call);
      var usage = response.path("usage");
      inputTokens += usage.path("input_tokens").asLong();
      outputTokens += usage.path("output_tokens").asLong();
      cachedTokens += usage.path("input_tokens_details").path("cached_tokens").asLong();

      var groups = turn == null || chat ? List.<CodiAgentMcp.GradingImages>of() : turn.takeGradingPhotos();
      if (!groups.isEmpty()) {
        response.path("output").forEach(input::add);
        for (var group : groups) {
          var images = new ArrayList<Map<String, Object>>();
          images.add(Map.of("type", "input_text", "text", "f2r_grading_photos · gradingId=" + group.gradingId()));
          for (byte[] bytes : group.images()) images.add(image(bytes, "image/jpeg"));
          input.add(Map.of("role", "user", "content", images));
        }
        continue;
      }

      var answer = new StringBuilder();
      boolean refused = false;
      var calls = new ArrayList<JsonNode>();
      for (var item : response.path("output")) {
        if ("function_call".equals(item.path("type").asText())) calls.add(item);
        if (!"message".equals(item.path("type").asText())) continue;
        for (var part : item.path("content")) {
          String type = part.path("type").asText();
          if ("output_text".equals(type)) answer.append(part.path("text").asText());
          if ("refusal".equals(type)) {
            refused = true;
            answer.append(part.path("refusal").asText());
          }
        }
      }
      String answerModel = response.path("model").asText(model);
      if (!calls.isEmpty() && !(refused && chat)) {
        // 로컬 함수는 phone_action 하나뿐이다. 서버는 실행하지 않고 카드로 바꿔 돌려준다(사용자가 카드에서 방식을 고르고 승인).
        String rejection;
        try {
          if (!CodiPhoneAction.TOOL.equals(calls.getFirst().path("name").asText()))
            throw new IllegalArgumentException("지원하지 않는 도구입니다.");
          var plan = CodiPhoneAction.parse(arguments(calls.getFirst()), phoneReady);
          String lead = answer.toString().strip();
          return new Attempt((lead.isEmpty() ? "" : lead + "\n\n") + plan.summary(), false, answerModel,
              inputTokens, outputTokens, cachedTokens, plan);
        } catch (IllegalArgumentException | IllegalStateException rejected) {
          if (CodiPhoneAction.PRIVATE_NOTICE.equals(rejected.getMessage()))
            return new Attempt(CodiPhoneAction.PRIVATE_NOTICE, false, answerModel, inputTokens, outputTokens,
                cachedTokens, null);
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
      return new Attempt(answer.toString(), refused && chat, answerModel,
          inputTokens, outputTokens, cachedTokens, null);
    }
    throw failure("provider_timeout", turn, call, "deadline", null, null);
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
    body.put("max_output_tokens", 1024);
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
      CodiAgentMcp.Turn turn, CodiToolActivity activity, boolean quietRefusal, CodiFailureLog.Call call) {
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
        if (response.statusCode() != 200)
          throw httpFailure(response.statusCode(), new String(input.readNBytes(4096), StandardCharsets.UTF_8), turn, call,
              response.headers());
        java.util.concurrent.CompletableFuture.delayedExecutor(Math.max(1, deadline - System.nanoTime()),
            TimeUnit.NANOSECONDS).execute(() -> {
              try { input.close(); } catch (IOException ignored) { }
            });
        var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        var data = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
          if (line.startsWith("data:")) {
            if (!data.isEmpty()) data.append('\n');
            data.append(line.substring(5).stripLeading());
          } else if (line.isEmpty() && !data.isEmpty()) {
            var event = json.readTree(data.toString());
            data.setLength(0);
            switch (event.path("type").asText()) {
              case "response.output_text.delta" -> {
                if (turn == null || !turn.hasPendingPhotos()) activity.accept(event.path("delta").asText());
              }
              case "response.refusal.delta" -> {
                if (!quietRefusal && (turn == null || !turn.hasPendingPhotos())) activity.accept(event.path("delta").asText());
              }
              case "response.output_item.added" -> {
                var item = event.path("item");
                String type = item.path("type").asText();
                if (type.equals("mcp_call") || type.equals("web_search_call") || type.equals("function_call")) call.tool();
                if ("mcp_call".equals(type))
                  activity.start(item.path("server_label").asText(), item.path("id").asText(), item.path("name").asText());
              }
              case "response.output_item.done" -> {
                var item = event.path("item");
                if ("mcp_call".equals(item.path("type").asText())) {
                  if (item.hasNonNull("error")) call.toolError();
                  activity.result(item.path("id").asText(), item.hasNonNull("error"), "도구에서 결과를 받았습니다.");
                }
              }
              case "response.completed" -> { return event.required("response"); }
              case "response.failed", "response.incomplete", "error" ->
                  throw failure("incomplete_response", turn, call, streamErrorType(event), null, null);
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
  private static String streamErrorType(JsonNode event) {
    for (var value : List.of(event.path("response").path("error").path("code"),
        event.path("response").path("incomplete_details").path("reason"),
        event.path("error").path("code"), event.path("code"), event.path("error").path("type")))
      if (value.isString() && !value.asText().isBlank()) return value.asText();
    return event.path("type").asText();
  }

  private static Map<String, Object> server(String name, String url, String bearer) {
    // The F2R engine retains its own authenticated draft and confirmation card.
    return Map.of("type", "mcp", "server_label", name, "server_url", url,
        "authorization", bearer, "require_approval", "never");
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
   * 짧은 안내만 낸다(CodiQuota). 그 밖의 오류(일반 429 rate_limit_exceeded 포함)는 지금까지와 같다.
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

  private static CodiMessages.ModelFailure failure(String code, CodiAgentMcp.Turn turn, CodiFailureLog.Call call,
      String detail, String request, Throwable cause) {
    return new CodiMessages.ModelFailure("openai_" + code, turn != null, call, detail, request, cause);
  }
}
