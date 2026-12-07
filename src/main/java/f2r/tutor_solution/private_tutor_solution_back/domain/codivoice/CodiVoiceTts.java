package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 코디 목소리. 텍스트를 mp3로 만든다(원장 결정 12-07).
 *
 * <ul>
 *   <li>female: ElevenLabs Mina({@code aiUUgjHa4mpHf6UenZuf}, 인강·전화 비서와 같은 목소리), 모델 eleven_v4, 문장 앞 [cheerfully], 속도 1.2.
 *       키는 ELEVENLABS_API_KEY 환경변수로만.
 *       elevenlabs.enabled=false(기본)면 503.
 *   <li>male: 무료 CPU 모델 Supertonic M1(인강 칠판과 같은 목소리). {@link SupertonicTts}.
 * </ul>
 */
@Service
public class CodiVoiceTts {
  static final int MAX_TEXT = 5000;
  static final String DISABLED = "코디 목소리는 데모 버전에서 꺼져 있습니다.";

  /** 외부 호출 경계. 단위 테스트에서 mock으로 바꾼다. */
  interface Transport {
    Reply post(URI uri, String apiKey, String json) throws IOException, InterruptedException;
  }

  record Reply(int status, byte[] body) {}

  private final boolean enabled;
  private final String apiKey, voiceId, modelId, baseUrl, prefix;
  private final Transport transport;
  private final SupertonicTts male;
  private final double speed;
  private final ObjectMapper json = new ObjectMapper();

  @Autowired
  CodiVoiceTts(
      @Value("${elevenlabs.enabled:false}") boolean enabled,
      @Value("${ELEVENLABS_API_KEY:}") String apiKey,
      @Value("${elevenlabs.voice-id:aiUUgjHa4mpHf6UenZuf}") String voiceId,
      @Value("${elevenlabs.tts-model:eleven_v4}") String modelId,
      @Value("${elevenlabs.tts-prefix:[cheerfully]}") String prefix,
      @Value("${elevenlabs.tts-speed:1.2}") double speed,
      @Value("${elevenlabs.base-url:https://api.elevenlabs.io}") String baseUrl,
      SupertonicTts male) {
    this(enabled, apiKey, voiceId, modelId, prefix, speed, baseUrl, httpTransport(), male);
  }

  CodiVoiceTts(boolean enabled, String apiKey, String voiceId, String modelId, String prefix, double speed, String baseUrl,
      Transport transport,
      SupertonicTts male) {
    this.enabled = enabled;
    this.apiKey = apiKey == null ? "" : apiKey.trim();
    this.voiceId = voiceId;
    this.modelId = modelId;
    this.prefix = prefix == null ? "" : prefix.strip();
    this.baseUrl = baseUrl;
    this.transport = transport;
    this.male = male;
    this.speed = speed;
  }

  public boolean enabled() {
    return enabled && !apiKey.isEmpty();
  }

  /** 텍스트를 코디 목소리 mp3로 만든다. voice: female(기본)·male. */
  public byte[] speak(String text, String voice) {
    String v = voice == null || voice.isBlank() ? "female" : voice.strip().toLowerCase();
    if (!v.equals("female") && !v.equals("male")) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "목소리는 female 또는 male입니다.");
    }
    String clean = text == null ? "" : text.replace("**", "").strip();
    if (clean.isEmpty() || clean.length() > MAX_TEXT) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "읽을 글은 1~" + MAX_TEXT + "자여야 합니다.");
    }
    if (v.equals("male")) return male.speak(clean);
    if (!enabled()) throw new DemoFeatureDisabledException(DISABLED);
    try {
      URI uri = URI.create(baseUrl + "/v1/text-to-speech/" + voiceId + "?output_format=mp3_44100_128");
      String spoken = prefix.isEmpty() ? clean : prefix + " " + clean;
      String body = json.writeValueAsString(Map.of("text", spoken, "model_id", modelId,
          "voice_settings", Map.of("speed", speed)));
      Reply reply = transport.post(uri, apiKey, body);
      if (reply.status() / 100 != 2 || reply.body() == null || reply.body().length == 0) {
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "코디 목소리를 만들지 못했습니다. 잠시 뒤 다시 눌러 주세요.");
      }
      return reply.body();
    } catch (IOException e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "코디 목소리 서버에 연결하지 못했습니다.");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "코디 목소리 요청이 중단됐습니다.");
    }
  }

  private static Transport httpTransport() {
    HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    return (uri, key, body) -> {
      HttpRequest request = HttpRequest.newBuilder(uri)
          .timeout(Duration.ofSeconds(45))
          .header("xi-api-key", key)
          .header("Content-Type", "application/json")
          .header("Accept", "audio/mpeg")
          .POST(HttpRequest.BodyPublishers.ofString(body))
          .build();
      HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
      return new Reply(response.statusCode(), response.body());
    };
  }
}
