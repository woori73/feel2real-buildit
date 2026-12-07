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
 * 코디 목소리(ElevenLabs TTS). 전화 비서와 같은 목소리로 텍스트를 mp3로 만든다.
 *
 * <p>키는 ELEVENLABS_API_KEY 환경변수로만 받는다. elevenlabs.enabled=false(기본)면 호출 시 503.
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
  private final String apiKey, voiceId, modelId, baseUrl;
  private final Transport transport;
  private final ObjectMapper json = new ObjectMapper();

  @Autowired
  CodiVoiceTts(
      @Value("${elevenlabs.enabled:false}") boolean enabled,
      @Value("${ELEVENLABS_API_KEY:}") String apiKey,
      @Value("${elevenlabs.voice-id:5TDyOtad19MynWoLlAAX}") String voiceId,
      @Value("${elevenlabs.tts-model:eleven_flash_v2_5}") String modelId,
      @Value("${elevenlabs.base-url:https://api.elevenlabs.io}") String baseUrl) {
    this(enabled, apiKey, voiceId, modelId, baseUrl, httpTransport());
  }

  CodiVoiceTts(boolean enabled, String apiKey, String voiceId, String modelId, String baseUrl, Transport transport) {
    this.enabled = enabled;
    this.apiKey = apiKey == null ? "" : apiKey.trim();
    this.voiceId = voiceId;
    this.modelId = modelId;
    this.baseUrl = baseUrl;
    this.transport = transport;
  }

  public boolean enabled() {
    return enabled && !apiKey.isEmpty();
  }

  /** 텍스트를 코디 목소리 mp3로 만든다. */
  public byte[] speak(String text) {
    if (!enabled()) throw new DemoFeatureDisabledException(DISABLED);
    String clean = text == null ? "" : text.replace("**", "").strip();
    if (clean.isEmpty() || clean.length() > MAX_TEXT) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "읽을 글은 1~" + MAX_TEXT + "자여야 합니다.");
    }
    try {
      URI uri = URI.create(baseUrl + "/v1/text-to-speech/" + voiceId + "?output_format=mp3_44100_128");
      String body = json.writeValueAsString(Map.of("text", clean, "model_id", modelId, "language_code", "ko"));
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
