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
 * 받아쓰기 다듬기. 휴대폰이 받아쓰기 한 번의 녹음(WAV)을 보내면 OpenAI 받아쓰기 모델로 다시 받아써 글만 돌려준다.
 *
 * <ul>
 *   <li>녹음은 메모리에서만 다루고 저장·기록하지 않는다. 받아쓴 글도 로그에 남기지 않는다.
 *   <li>모델에 주는 낱말 힌트(prompt)는 코디 용어와 비서 이름 목록({@code codi/assistant-catalog.json})뿐이다. 학생 이름은 넣지 않는다.
 *   <li>{@code codi.dictation.enabled}(기본 true)가 꺼졌거나 ChatGPT 열쇠(금고 또는 {@code CODI_OPENAI_KEY_FILE})가 없으면 503.
 * </ul>
 */
@Service
public class CodiDictation {
  /** 16kHz·모노·16비트로 3분 = 5,760,000바이트 + WAV 머리. */
  static final int MAX_BYTES = 6_000_000;
  static final int MAX_SECONDS = 180;
  static final String DISABLED = "받아쓰기 다듬기가 꺼져 있습니다.";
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
    var words = new LinkedHashSet<String>(List.of(TERMS.split(", ")));
    for (String name : assistantNames) if (name != null && !name.isBlank()) words.add(name.strip());
    return "코디에게 하는 말을 받아쓴 글입니다. 자주 나오는 이름: " + String.join(", ", words) + ".";
  }

  /** WAV 녹음을 받아써 글을 돌려준다. 빈 글이면 빈 문자열. */
  public String transcribe(byte[] wav) {
    if (!enabled || model.isEmpty()) throw new DemoFeatureDisabledException(DISABLED);
    double seconds = seconds(wav);
    if (seconds > MAX_SECONDS) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "받아쓰기는 3분까지입니다.");
    String apiKey = key.get();
    if (apiKey == null || apiKey.isBlank()) throw new DemoFeatureDisabledException(DISABLED);
    String boundary = "codi-" + UUID.randomUUID();
    try {
      Reply reply = transport.post(endpoint, apiKey, "multipart/form-data; boundary=" + boundary, multipart(boundary, wav));
      if (reply.status() / 100 != 2 || reply.body() == null)
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "받아쓰기를 다듬지 못했습니다.");
      return json.readTree(reply.body()).path("text").asText("").strip();
    } catch (IOException e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "받아쓰기 서버에 연결하지 못했습니다.");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "받아쓰기 요청이 중단됐습니다.");
    }
  }

  /** WAV 머리(RIFF·WAVE, 28번째 바이트의 초당 바이트 수)로 길이를 잰다. WAV가 아니면 400. */
  static double seconds(byte[] wav) {
    if (wav == null || wav.length <= 44 || wav[0] != 'R' || wav[1] != 'I' || wav[2] != 'F' || wav[3] != 'F'
        || wav[8] != 'W' || wav[9] != 'A' || wav[10] != 'V' || wav[11] != 'E')
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "WAV 녹음만 받습니다.");
    long byteRate = (wav[28] & 0xffL) | (wav[29] & 0xffL) << 8 | (wav[30] & 0xffL) << 16 | (wav[31] & 0xffL) << 24;
    if (byteRate <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "WAV 녹음만 받습니다.");
    return (wav.length - 44) / (double) byteRate;
  }

  private byte[] multipart(String boundary, byte[] wav) throws IOException {
    var out = new ByteArrayOutputStream(wav.length + 1024);
    field(out, boundary, "model", model);
    field(out, boundary, "prompt", prompt);
    field(out, boundary, "response_format", "json");
    out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"dictation.wav\"\r\n"
        + "Content-Type: audio/wav\r\n\r\n").getBytes(StandardCharsets.UTF_8));
    out.write(wav);
    out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    return out.toByteArray();
  }

  private static void field(ByteArrayOutputStream out, String boundary, String name, String value) throws IOException {
    out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n")
        .getBytes(StandardCharsets.UTF_8));
  }

  /** 코디 ChatGPT 대화와 같은 열쇠: 「열쇠 한곳」(금고) 먼저, 없으면 CODI_OPENAI_KEY_FILE. */
  private static String openAiKey(String keyFile) {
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
          .timeout(Duration.ofSeconds(30))
          .header("Authorization", "Bearer " + apiKey)
          .header("Content-Type", contentType)
          .POST(HttpRequest.BodyPublishers.ofByteArray(body))
          .build();
      HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      return new Reply(response.statusCode(), response.body());
    };
  }
}
