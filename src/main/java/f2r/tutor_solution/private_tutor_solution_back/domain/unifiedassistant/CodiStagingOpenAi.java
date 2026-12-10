package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiToolPresentation;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.InstantSource;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
final class CodiStagingOpenAi {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiStagingOpenAi.class);
  static final String SOL = "gpt-6.1-sol";
  static final String TERRA = "gpt-6.1-terra";
  static final int INPUT_LIMIT = 272_000;
  private static final Pattern DEEP_WORK = Pattern.compile(
      "출결|등원|하원|결석|지각|왔어|학생|반\\s*(?:명단|수업|조회)|수강료|장부|채점|인강|강의\\s*제작|홈페이지|검수|검토|비서|위임|맡겨|화면|클릭|눌러|앱\\s*조작");
  private static final Pattern SMALL_TASK = Pattern.compile(
      "알람|타이머|일정|캘린더|지도|길찾기|전화|문자|메일|카톡|조사|검색|날씨|안녕|고마워|감사");
  private final CodiAgentMcp mcp;
  private final InstantSource clock;
  private final ObjectMapper json;
  private final HttpClient http;
  private final URI endpoint;
  private final boolean enabled;
  private final String keyFile;

  @org.springframework.beans.factory.annotation.Autowired
  CodiStagingOpenAi(Environment env, CodiAgentMcp mcp, InstantSource clock, ObjectMapper json) {
    this(env, mcp, clock, json, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
        URI.create("https://api.openai.com"));
  }

  CodiStagingOpenAi(Environment env, CodiAgentMcp mcp, InstantSource clock, ObjectMapper json, HttpClient http, URI endpoint) {
    this.http = http;
    this.endpoint = endpoint;
    String brain = env.getProperty("codi.brain", "claude");
    if (!Set.of("claude", "openai").contains(brain)) throw new IllegalArgumentException("Invalid codi.brain");
    enabled = "openai".equals(brain) && env.matchesProfiles("codi-staging") && !env.matchesProfiles("prd");
    keyFile = enabled ? env.getProperty("codi.openai.key-file", "") : "";
    this.mcp = mcp;
    this.clock = clock;
    this.json = json;
  }

  boolean enabled() { return enabled; }

  static String model(String question, boolean photos, boolean phoneReady) {
    if (photos || DEEP_WORK.matcher(question).find()
        || phoneReady && question.matches("(?s).*(조작|직접 실행|터치).*")) return SOL;
    return question.length() <= 180 || SMALL_TASK.matcher(question).find() ? TERRA : SOL;
  }

  CodiMessages.Reply answer(List<CodiMessages.Exchange> history, String question, CodiGradingPhotos photos,
      CodiAgentMcp.Turn turn, CodiToolActivity activity, String prompt, boolean phoneReady) {
    String key = key();
    String model = model(question, photos != null, phoneReady);
    var tools = new ArrayList<Map<String, Object>>();
    if (turn != null) {
      for (var tool : mcp.modelTools(turn)) {
        tools.add(function(tool.get("name").toString(), Objects.toString(tool.get("description"), ""),
            tool.get("inputSchema")));
      }
    }
    tools.add(function(CodiPhoneAction.TOOL, CodiPhoneAction.DESCRIPTION,
        Map.of("type", "object", "properties", CodiPhoneAction.schema(), "required", List.of("app", "action"))));
    tools.add(Map.of("type", "web_search"));
    var input = new ArrayList<Object>();
    for (var exchange : history) {
      input.add(Map.of("role", "user", "content", exchange.question()));
      input.add(Map.of("role", "assistant", "content", exchange.answer()));
    }
    var content = new ArrayList<Map<String, Object>>();
    content.add(Map.of("type", "input_text", "text", "현재 한국 시각 " + ZonedDateTime.now(clock.withZone(KstTime.ZONE))
        + "\n" + prompt + CodiPhoneAction.readinessNote(phoneReady)));
    if (photos != null)
      for (var photo : photos.items()) content.add(image(photo.bytes(), photo.mediaType().asString()));
    input.add(Map.of("role", "user", "content", content));

    long deadline = System.nanoTime() + Duration.ofSeconds(215).toNanos();
    long inputTokens = 0, outputTokens = 0, cachedTokens = 0;
    var sources = new LinkedHashSet<String>();
    var used = new LinkedHashSet<String>();
    for (int step = 0; step < 12; step++) {
      var common = new LinkedHashMap<String, Object>();
      common.put("model", model);
      common.put("instructions", CodiMessages.SYSTEM);
      common.put("tools", tools);
      common.put("input", input);
      common.put("parallel_tool_calls", false);
      var response = complete(common, key, deadline, SOL.equals(model) ? CodiLimits.DEEP_OUTPUT_TOKENS : CodiLimits.OUTPUT_TOKENS);
      var usage = response.path("usage");
      inputTokens += usage.path("input_tokens").asLong();
      outputTokens += usage.path("output_tokens").asLong();
      cachedTokens += usage.path("input_tokens_details").path("cached_tokens").asLong();
      StringBuilder answer = new StringBuilder();
      var calls = new ArrayList<JsonNode>();
      for (var item : response.path("output")) {
        switch (item.path("type").asText()) {
          case "message" -> collectAnswer(item, answer, sources);
          case "function_call" -> calls.add(item);
          default -> { }
        }
      }
      if (calls.isEmpty()) {
        String text = CodiToolPresentation.text(answer.toString(), used, turn == null ? Set.of() : turn.argumentKeys());
        if (text.isBlank() && turn != null && !turn.decisions().isEmpty()) text = "아래 승인 카드를 확인해 주세요.";
        if (text.isBlank()) throw new CodiMessages.ModelFailure("openai_empty_answer", turn != null);
        if (!sources.isEmpty()) text += "\n\n출처\n" + String.join("\n", sources);
        return reply(text, model, inputTokens, outputTokens, cachedTokens, null, activity);
      }
      for (var item : response.path("output")) input.add(item);
      for (var call : calls) {
        String name = call.path("name").asText(), id = call.path("call_id").asText();
        used.add(name);
        String result;
        activity.start("f2r", id, name);
        try {
          var arguments = json.readTree(call.path("arguments").asText());
          if (arguments == null || !arguments.isObject()) throw new IllegalArgumentException();
          if (CodiPhoneAction.TOOL.equals(name)) {
            Map<String, Object> args = json.convertValue(arguments, new tools.jackson.core.type.TypeReference<>() {});
            var plan = CodiPhoneAction.parse(args, phoneReady);
            activity.result(id, false, "휴대폰 동작을 준비했습니다.");
            return reply(plan.summary(), model, inputTokens, outputTokens, cachedTokens, plan, activity);
          }
          if (turn == null) throw new IllegalArgumentException();
          result = json.writeValueAsString(mcp.modelCall(turn, name, arguments));
          activity.result(id, false, "도구에서 결과를 받았습니다.");
        } catch (Exception ignored) {
          activity.result(id, true, "");
          result = "도구를 완료할 수 없습니다. 사용자 승인 또는 연결과 필수 값을 확인하세요.";
        }
        input.add(Map.of("type", "function_call_output", "call_id", id, "output", result));
      }
      if (turn != null) {
        for (var group : turn.takeGradingPhotos()) {
          var images = new ArrayList<Map<String, Object>>();
          images.add(Map.of("type", "input_text", "text", "채점 ID " + group.gradingId() + "의 자료. " + String.join(", ", group.labels())));
          for (byte[] bytes : group.images()) images.add(image(bytes, "image/jpeg"));
          input.add(Map.of("role", "user", "content", images));
        }
      }
    }
    throw new CodiMessages.ModelFailure("openai_tool_continuation", turn != null);
  }

  JsonNode specialist(String instructions, List<Map<String, Object>> content, List<Map<String, Object>> tools) {
    var request = new LinkedHashMap<String, Object>();
    request.put("model", SOL);
    request.put("instructions", instructions);
    request.put("input", List.of(Map.of("role", "user", "content", content)));
    if (!tools.isEmpty()) {
      request.put("tools", tools);
      request.put("tool_choice", "required");
      request.put("parallel_tool_calls", false);
    }
    var response = complete(request, key(), System.nanoTime() + Duration.ofSeconds(75).toNanos(), 4096);
    var usage = response.path("usage");
    logUsage(SOL, usage.path("input_tokens").asLong(), usage.path("output_tokens").asLong(),
        usage.path("input_tokens_details").path("cached_tokens").asLong());
    return response;
  }

  private JsonNode complete(Map<String, Object> common, String key, long deadline, int maxOutput) {
    long count = send("/v1/responses/input_tokens", common, key, deadline).path("input_tokens").asLong(-1);
    if (count < 0) throw new CodiMessages.ModelFailure("openai_token_count", false);
    if (count > INPUT_LIMIT)
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "요청이 272K 입력 한도를 넘었습니다. 자료를 나눠 주세요.");
    var request = new LinkedHashMap<>(common);
    request.put("store", false);
    request.put("include", List.of("reasoning.encrypted_content"));
    request.put("max_output_tokens", maxOutput);
    var response = send("/v1/responses", request, key, deadline);
    if (!"completed".equals(response.path("status").asText()))
      throw new CodiMessages.ModelFailure("openai_incomplete_response", false);
    return response;
  }

  static Map<String, Object> function(String name, String description, Object schema) {
    return Map.of("type", "function", "name", name, "description", description, "parameters", schema, "strict", false);
  }

  private static Map<String, Object> image(byte[] bytes, String mime) {
    return Map.of("type", "input_image", "detail", "high", "image_url",
        "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes));
  }

  static void collectAnswer(JsonNode item, StringBuilder text, Set<String> sources) {
    for (var part : item.path("content")) {
      if (!"output_text".equals(part.path("type").asText())) continue;
      text.append(part.path("text").asText(""));
      for (var annotation : part.path("annotations")) {
        if (!"url_citation".equals(annotation.path("type").asText())) continue;
        String url = annotation.path("url").asText("");
        if (url.matches("https://[A-Za-z0-9.-]+(?:/[^\\s<>]+)?") && url.equals(McpRedaction.text(url)))
          sources.add(url);
      }
    }
  }

  private CodiMessages.Reply reply(String text, String model, long input, long output, long cached,
      CodiPhoneAction.Plan phone, CodiToolActivity activity) {
    logUsage(model, input, output, cached);
    String visible = McpRedaction.text(text);
    activity.accept(visible);
    return new CodiMessages.Reply(visible, model, new CodiMessages.Usage(input - cached, output, cached, 0), phone);
  }

  private static void logUsage(String model, long input, long output, long cached) {
    LOG.info("Codi staging model={} input_tokens={} output_tokens={} cached_input_tokens={} cache_hit_ratio={}",
        model, input, output, cached, input == 0 ? 0 : (double) cached / input);
  }

  private String key() {
    if (!enabled || !ZonedDateTime.now(clock.withZone(KstTime.ZONE)).toLocalDate().isBefore(LocalDate.of(2027, 1, 1)))
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "12월 코디 시험 설정을 확인해 주세요.");
    try {
      if (!keyFile.isBlank()) {
        String value = Files.readString(Path.of(keyFile)).strip();
        if (value.matches("sk-[A-Za-z0-9_-]+")) return value;
      }
    } catch (IOException ignored) { }
    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "스테이징 OpenAI 키를 연결해 주세요.");
  }

  private JsonNode send(String route, Map<String, Object> body, String key, long deadline) {
    try {
      var remaining = Duration.ofNanos(deadline - System.nanoTime());
      if (remaining.isNegative() || remaining.isZero()) throw new CodiMessages.ModelFailure("openai_timeout", false);
      var request = HttpRequest.newBuilder(endpoint.resolve(route))
          .timeout(remaining)
          .header("Content-Type", "application/json")
          .header("Authorization", "Bearer " + key)
          .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
      var response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200)
        throw new CodiMessages.ModelFailure("openai_http_" + response.statusCode(), false);
      return json.readTree(response.body());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new CodiMessages.ModelFailure("openai_interrupted", false);
    } catch (IOException | tools.jackson.core.JacksonException e) {
      throw new CodiMessages.ModelFailure("openai_connection", false);
    }
  }
}
