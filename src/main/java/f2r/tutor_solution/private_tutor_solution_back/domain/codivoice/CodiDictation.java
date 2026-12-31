package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantCatalog;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKey;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKeys;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 받아쓰기(ChatGPT 앱 방식, 원장 2026-12-14). 코디 화면이 말 한 번을 통째로 녹음해(브라우저 MediaRecorder: webm·mp4·ogg,
 * 예전 앱은 WAV) 보내면 OpenAI 받아쓰기 모델로 한 번 받아써 글만 돌려준다. 휴대폰 음성 인식기의 중간 결과는 쓰지 않는다.
 *
 * <ul>
 *   <li>녹음은 메모리에서만 다루고 저장·기록하지 않는다. 받아쓴 글도 로그에 남기지 않는다.
 *   <li>말 길이에 자체 상한을 두지 않는다. 크기 한도는 OpenAI 받아쓰기 파일 한도(25MB)뿐이다.
 *   <li>모델에 주는 낱말 힌트(prompt)는 코디 용어와 비서 이름 목록({@code codi/assistant-catalog.json})뿐이다. 학생 이름은 넣지 않는다.
 *   <li>{@code codi.dictation.enabled}(기본 true)가 꺼졌거나 ChatGPT 열쇠(금고 또는 {@code CODI_OPENAI_KEY_FILE})가 없으면 503.
 * </ul>
 */
@Service
public class CodiDictation {
  /** OpenAI 받아쓰기 파일 한도(25MB). 코디 자체 상한은 없다. opus 녹음이면 한 시간이 넘는 말도 들어간다. */
  public static final int MAX_BYTES = 25 * 1024 * 1024;
  static final String DISABLED = "받아쓰기 다듬기가 꺼져 있습니다.";
  static final List<String> FALLBACK_MODELS = List.of("gpt-4o-transcribe", "whisper-1");
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiDictation.class);
  static final String TERMS = "코디, 비서방, 도우미, 원장님, F2R, 내신 Wiki";

  /** 외부 호출 경계. 단위 테스트에서 바꿔 끼운다. */
  interface Transport {
    Reply post(URI uri, String apiKey, String contentType, byte[] body) throws IOException, InterruptedException;
  }

  record Reply(int status, String body) {}

  private final boolean enabled;
  private final String model;
  private final String prompt;
  private final URI endpoint;
  private final Supplier<String> key;
  private final Transport transport;
  private final ObjectMapper json = new ObjectMapper();

  @Autowired
  CodiDictation(@Value("${codi.dictation.enabled:true}") boolean enabled,
      @Value("${codi.dictation.model:gpt-transcribe}") String model,
      @Value("${codi.openai.key-file:}") String keyFile, AssistantCatalog catalog) {
    this(enabled, model, prompt(catalog.entries().stream().map(AssistantCatalog.Entry::name).toList()),
        URI.create("https://api.openai.com/v1/audio/transcriptions"), () -> openAiKey(keyFile), httpTransport());
  }

  CodiDictation(boolean enabled, String model, String prompt, URI endpoint, Supplier<String> key, Transport transport) {
    this.enabled = enabled;
    this.model = model == null ? "" : model.strip();
    this.prompt = prompt;
    this.endpoint = endpoint;
    this.key = key;
    this.transport = transport;
  }

  /** 모델에 주는 낱말 힌트: 코디 용어 + 비서 이름. 같은 말은 한 번만. */
  static String prompt(List<String> assistantNames) {
    return "코디에게 하는 말을 받아쓴 글입니다. 자주 나오는 이름: " + String.join(", ", vocabulary(assistantNames)) + ".";
  }

  /** 받아쓰기 낱말 목록: 코디 용어 + 비서 이름(같은 말은 한 번만). 받아쓰기 비교 시험의 다른 엔진도 같은 목록을 쓴다. */
  public static List<String> vocabulary(List<String> assistantNames) {
    var words = new LinkedHashSet<String>(List.of(TERMS.split(", ")));
    for (String name : assistantNames) if (name != null && !name.isBlank()) words.add(name.strip());
    return List.copyOf(words);
  }

  /** 지금 설정된 받아쓰기 모델 이름(비교 시험 화면 표시용). */
  public String model() {
    return model;
  }

  /** 켜져 있고 모델과 열쇠가 있으면 받아쓸 수 있다. */
  public boolean available() {
    if (!enabled || model.isEmpty()) return false;
    String apiKey = key.get();
    return apiKey != null && !apiKey.isBlank();
  }

  /** 녹음 한 번을 받아써 글을 돌려준다. 빈 글이면 빈 문자열. */
  public String transcribe(byte[] audio, String contentType) {
    if (!enabled || model.isEmpty()) throw new DemoFeatureDisabledException(DISABLED);
    String fileName = fileName(contentType);
    if (audio == null || audio.length == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "녹음이 비어 있습니다.");
    if (audio.length > MAX_BYTES) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "녹음은 25MB까지 받아쓸 수 있습니다.");
    String apiKey = key.get();
    if (apiKey == null || apiKey.isBlank()) throw new DemoFeatureDisabledException(DISABLED);
    try {
      // 설정한 모델이 거절되면(이름 변경·미지원) 알려진 받아쓰기 모델로 한 번씩 더 시도한다.
      for (String candidate : models(model)) {
        String boundary = "codi-" + UUID.randomUUID();
        Reply reply = transport.post(endpoint, apiKey, "multipart/form-data; boundary=" + boundary,
            multipart(boundary, candidate, audio, fileName, mediaType(contentType)));
        if (reply.status() / 100 == 2 && reply.body() != null)
          return json.readTree(reply.body()).path("text").asText("").strip();
        LOG.warn("Codi dictation rejected model={} status={} code={}", candidate, reply.status(), errorCode(reply.body()));
        if (reply.status() != 400 && reply.status() != 403 && reply.status() != 404) break;
      }
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "받아쓰지 못했습니다.");
    } catch (IOException e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "받아쓰기 서버에 연결하지 못했습니다.");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "받아쓰기 요청이 중단됐습니다.");
    }
  }

  /** 기록용 녹음 형식: 「audio/○○」 꼴의 짧은 이름만, 그 밖은 other. */
  static String traceType(String contentType) {
    String type = mediaType(contentType);
    return type.matches("[a-z0-9.+-]{1,20}/[a-z0-9.+-]{1,30}") ? type : (type.isEmpty() ? "none" : "other");
  }

  /** 녹음 형식(Content-Type의 앞부분). */
  private static String mediaType(String contentType) {
    return contentType == null ? "" : contentType.split(";", 2)[0].strip().toLowerCase(java.util.Locale.ROOT);
  }

  /** OpenAI는 파일 이름의 확장자로 형식을 안다. 브라우저 녹음 형식과 예전 앱의 WAV만 받는다(그 밖은 415). */
  public static String fileName(String contentType) {
    return switch (mediaType(contentType)) {
      case "audio/webm" -> "dictation.webm";
      case "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac" -> "dictation.mp4";
      case "audio/ogg" -> "dictation.ogg";
      case "audio/mpeg", "audio/mp3" -> "dictation.mp3";
      case "audio/wav", "audio/x-wav", "audio/wave" -> "dictation.wav";
      default -> throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "녹음 형식을 받아쓸 수 없습니다.");
    };
  }

  /** 시도할 받아쓰기 모델: 설정값 먼저, 그다음 알려진 모델. 같은 이름은 한 번만. */
  /** OpenAI 오류 응답의 짧은 code·type 낱말(기록용, 글 내용은 남기지 않음). */
  static String errorCode(String body) {
    if (body == null || body.isBlank()) return "none";
    try {
      var error = new tools.jackson.databind.ObjectMapper().readTree(body).path("error");
      String code = error.path("code").asText("");
      if (code.isBlank()) code = error.path("type").asText("");
      return code.matches("[A-Za-z0-9_.-]{1,60}") ? code : "other";
    } catch (RuntimeException e) {
      return "unparsed";
    }
  }

  static List<String> models(String configured) {
    var all = new LinkedHashSet<String>();
    if (configured != null && !configured.isBlank()) all.add(configured.strip());
    all.addAll(FALLBACK_MODELS);
    return List.copyOf(all);
  }

  private byte[] multipart(String boundary, String model, byte[] audio, String fileName, String type) throws IOException {
    var out = new ByteArrayOutputStream(audio.length + 1024);
    field(out, boundary, "model", model);
    field(out, boundary, "prompt", prompt);
    field(out, boundary, "response_format", "json");
    out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\n"
        + "Content-Type: " + type + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
    out.write(audio);
    out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    return out.toByteArray();
  }

  private static void field(ByteArrayOutputStream out, String boundary, String name, String value) throws IOException {
    out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n")
        .getBytes(StandardCharsets.UTF_8));
  }

  /** 코디 ChatGPT 대화와 같은 열쇠: 「열쇠 한곳」(금고) 먼저, 없으면 CODI_OPENAI_KEY_FILE. */
  public static String openAiKey(String keyFile) {
    String vault = ServiceKeys.lookup(ServiceKey.CODI_OPENAI_API_KEY, null);
    if (vault != null && vault.matches("sk-[A-Za-z0-9_-]+")) return vault;
    try {
      if (keyFile != null && !keyFile.isBlank()) {
        String key = Files.readString(Path.of(keyFile)).strip();
        if (key.matches("sk-[A-Za-z0-9_-]+")) return key;
      }
    } catch (IOException ignored) { }
    return null;
  }

  private static Transport httpTransport() {
    HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    return (uri, apiKey, contentType, body) -> {
      HttpRequest request = HttpRequest.newBuilder(uri)
          .timeout(Duration.ofMinutes(5)) // 긴 말도 끝까지 받아쓰게(자체 상한 아님)
          .header("Authorization", "Bearer " + apiKey)
          .header("Content-Type", contentType)
          .POST(HttpRequest.BodyPublishers.ofByteArray(body))
          .build();
      HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      return new Reply(response.statusCode(), response.body());
    };
  }
}
