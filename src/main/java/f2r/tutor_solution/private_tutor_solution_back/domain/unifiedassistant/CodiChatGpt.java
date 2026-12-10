package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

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
  /** 작업 모델(학원 업무)과 가벼운 모델(그 밖·자동 호출). 모델 이름은 환경변수로만 바꾼다(코드 허용 목록 없음). */
  private final String workModel;
  private final String lightModel;
  private final String keyFile;
  private final InstantSource clock;
  private final ObjectMapper json;
  private final HttpClient http;
  private final URI endpoint;

  record Completion(String text, String model, long input, long output, long cached) {}

  record Call(String name, Map<String, Object> arguments, long input, long output, long cached) {}

  @Autowired
  CodiChatGpt(@Value("${codi.openai.model:}") String legacyModel,
      @Value("${codi.openai.work-model:}") String workModel,
      @Value("${codi.openai.light-model:}") String lightModel,
      @Value("${codi.openai.key-file:}") String keyFile, InstantSource clock, ObjectMapper json) {
    this(model(legacyModel, workModel), model(legacyModel, lightModel), keyFile, clock, json,
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
        URI.create("https://api.openai.com/v1/responses"));
  }

  /** 한 모델로 작업·가벼운 호출을 모두 처리한다(시험·이전 설정용). */
  CodiChatGpt(String model, String keyFile, InstantSource clock, ObjectMapper json) {
    this(model, model, keyFile, clock, json, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
        URI.create("https://api.openai.com/v1/responses"));
  }

  CodiChatGpt(String model, String keyFile, InstantSource clock, ObjectMapper json, HttpClient http, URI endpoint) {
    this(model, model, keyFile, clock, json, http, endpoint);
  }

  CodiChatGpt(String workModel, String lightModel, String keyFile, InstantSource clock, ObjectMapper json,
      HttpClient http, URI endpoint) {
    this.workModel = workModel == null ? "" : workModel.strip();
    this.lightModel = lightModel == null ? "" : lightModel.strip();
    this.keyFile = keyFile;
    this.clock = clock;
    this.json = json;
    this.http = http;
    this.endpoint = endpoint;
  }

  /** 예전 단일 설정(CODI_OPENAI_MODEL)이 있으면 두 자리 모두 그 값을 쓴다. 없으면 자리별 설정. */
  static String model(String legacy, String configured) {
    return legacy != null && !legacy.isBlank() ? legacy.strip() : configured == null ? "" : configured.strip();
  }

  String model(boolean work) {
    return work ? workModel : lightModel;
  }

  /** work=true: 학원 업무 턴(작업 모델), false: 그 밖(가벼운 모델). */
  CodiMessages.Reply answer(List<CodiMessages.Exchange> history, String prompt, CodiGradingPhotos photos,
      CodiAgentMcp.Turn turn, CodiToolActivity activity, boolean work) {
    String model = model(work);
    String key = key(model);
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

    var tools = new ArrayList<Map<String, Object>>();
    if (turn != null) {
      tools.add(server("f2r", turn.url(), turn.bearer()));
      tools.add(server("wiki", turn.url() + "/wiki", turn.bearer()));
    }
    tools.add(Map.of("type", "web_search"));

    long deadline = System.nanoTime() + Duration.ofSeconds(225).toNanos();
    long inputTokens = 0, outputTokens = 0, cachedTokens = 0;
    while (System.nanoTime() < deadline) {
      var request = Map.of("model", model, "store", false, "stream", true,
          "instructions", CodiMessages.SYSTEM + "\n" + CodiMessages.dynamicContext(clock),
          "include", List.of("reasoning.encrypted_content"),
          "input", input, "tools", tools, "max_output_tokens", CodiLimits.DEEP_OUTPUT_TOKENS);
      var response = stream(request, key, deadline, turn, activity);
      var usage = response.path("usage");
      inputTokens += usage.path("input_tokens").asLong();
      outputTokens += usage.path("output_tokens").asLong();
      cachedTokens += usage.path("input_tokens_details").path("cached_tokens").asLong();

      var groups = turn == null ? List.<CodiAgentMcp.GradingImages>of() : turn.takeGradingPhotos();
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
      for (var item : response.path("output")) {
        if (!"message".equals(item.path("type").asText())) continue;
        for (var part : item.path("content")) {
          String type = part.path("type").asText();
          if ("output_text".equals(type)) answer.append(part.path("text").asText());
          if ("refusal".equals(type)) answer.append(part.path("refusal").asText());
        }
      }
      if (answer.isEmpty() && (turn == null || turn.decisions().isEmpty() && !turn.deviceConsentRequested()))
        throw failure("empty_response", turn);
      return new CodiMessages.Reply(answer.toString(), response.path("model").asText(model),
          new CodiMessages.Usage(inputTokens - cachedTokens, outputTokens, cachedTokens, 0));
    }
    throw failure("provider_timeout", turn);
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
    var response = post(body, key(model));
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
    var response = post(body, key(model));
    var calls = new ArrayList<JsonNode>();
    for (var item : response.path("output"))
      if ("function_call".equals(item.path("type").asText())) calls.add(item);
    if (calls.size() != 1) throw failure("function_call", null);
    var usage = response.path("usage");
    try {
      Map<String, Object> arguments = json.readValue(calls.getFirst().path("arguments").asText("{}"),
          new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
      return new Call(calls.getFirst().path("name").asText(), arguments == null ? Map.of() : arguments,
          usage.path("input_tokens").asLong(), usage.path("output_tokens").asLong(),
          usage.path("input_tokens_details").path("cached_tokens").asLong());
    } catch (tools.jackson.core.JacksonException e) {
      throw failure("function_arguments", null);
    }
  }

  private JsonNode post(Map<String, Object> body, String key) {
    try {
      var request = HttpRequest.newBuilder(endpoint)
          .timeout(Duration.ofSeconds(120))
          .header("Content-Type", "application/json")
          .header("Authorization", "Bearer " + key)
          .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
      var response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200)
        throw failure(CodiMessages.providerErrorCode(response.statusCode(), ""), null);
      return json.readTree(response.body());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw failure("provider_connection", null);
    } catch (IOException | tools.jackson.core.JacksonException e) {
      throw failure("provider_connection", null);
    }
  }

  private JsonNode stream(Map<String, Object> body, String key, long deadline,
      CodiAgentMcp.Turn turn, CodiToolActivity activity) {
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
          throw failure(CodiMessages.providerErrorCode(response.statusCode(), ""), turn);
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
              case "response.output_text.delta", "response.refusal.delta" -> {
                if (turn == null || !turn.hasPendingPhotos()) activity.accept(event.path("delta").asText());
              }
              case "response.output_item.added" -> {
                var item = event.path("item");
                if ("mcp_call".equals(item.path("type").asText()))
                  activity.start(item.path("server_label").asText(), item.path("id").asText(), item.path("name").asText());
              }
              case "response.output_item.done" -> {
                var item = event.path("item");
                if ("mcp_call".equals(item.path("type").asText()))
                  activity.result(item.path("id").asText(), item.hasNonNull("error"), "도구에서 결과를 받았습니다.");
              }
              case "response.completed" -> { return event.required("response"); }
              case "response.failed", "response.incomplete", "error" -> throw failure("incomplete_response", turn);
              default -> { }
            }
          }
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw failure("provider_connection", turn);
    } catch (IOException | tools.jackson.core.JacksonException e) {
      throw failure("provider_connection", turn);
    }
    throw failure("incomplete_response", turn);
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
    try {
      if (!keyFile.isBlank() && !model.isBlank()) {
        String key = Files.readString(Path.of(keyFile)).strip();
        if (key.matches("sk-[A-Za-z0-9_-]+")) return key;
      }
    } catch (IOException ignored) { }
    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "ChatGPT 연결 설정을 확인해 주세요.");
  }

  private static CodiMessages.ModelFailure failure(String code, CodiAgentMcp.Turn turn) {
    return new CodiMessages.ModelFailure("openai_" + code, turn != null);
  }
}
