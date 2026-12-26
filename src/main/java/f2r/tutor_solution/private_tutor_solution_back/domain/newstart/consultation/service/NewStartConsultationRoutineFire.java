package f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 새 비대면 상담 글이 오면 듀엣(원장의 Claude 비서)의 상담 감시 예약을 바로 깨운다(원장 2026-12-17).
 *
 * <p>Claude Code 예약의 API 트리거(POST …/v1/claude_code/routines/{trig_…}/fire)를 부른다. 주소와 열쇠는 운영 서버 환경변수
 * {@code NEWSTART_CONSULT_ROUTINE_URL}·{@code NEWSTART_CONSULT_ROUTINE_TOKEN}에 원장이 넣는다(없으면 아무것도 하지 않는다).
 * 보내는 글은 관리자 코디 알림과 같은 가린 한 줄(이름·연락처 없음, 상담 번호)이다. 예약 한도(시간당 30번)를 넘지 않게 1분에 한 번,
 * 한 시간에 {@link #HOURLY_LIMIT}번까지만 깨운다. 어떤 실패도 상담 저장에 영향을 주지 않는다.
 */
@Slf4j
@Component
public class NewStartConsultationRoutineFire {
  static final Pattern FIRE_URL =
      Pattern.compile("https://api\\.anthropic\\.com/v1/claude_code/routines/trig_[A-Za-z0-9]+/fire");
  static final Duration GAP = Duration.ofMinutes(1);
  static final int HOURLY_LIMIT = 20;
  static final String VERSION = "2026-10-21";

  /** 실제 보내기(테스트에서 바꾼다). 돌려주는 값은 HTTP 상태. */
  interface Sender {
    int post(String url, String token, String body) throws Exception;
  }

  private final String url;
  private final String token;
  private final Sender sender;
  private final InstantSource clock;
  private final Deque<Instant> fired = new ArrayDeque<>();

  @Autowired
  public NewStartConsultationRoutineFire(
      @Value("${NEWSTART_CONSULT_ROUTINE_URL:}") String url,
      @Value("${NEWSTART_CONSULT_ROUTINE_TOKEN:}") String token) {
    this(url, token, NewStartConsultationRoutineFire::send, InstantSource.system());
  }

  NewStartConsultationRoutineFire(String url, String token, Sender sender, InstantSource clock) {
    this.url = url == null ? "" : url.strip();
    this.token = token == null ? "" : token.strip();
    this.sender = sender;
    this.clock = clock;
  }

  boolean enabled() {
    return FIRE_URL.matcher(url).matches() && !token.isEmpty() && !token.contains("\n");
  }

  /** 깨울 수 있으면 자리를 잡고 true(1분 간격·시간당 한도). */
  synchronized boolean reserve() {
    Instant now = clock.instant();
    while (!fired.isEmpty() && fired.peekFirst().isBefore(now.minus(Duration.ofHours(1)))) fired.pollFirst();
    if (fired.size() >= HOURLY_LIMIT) return false;
    if (!fired.isEmpty() && fired.peekLast().plus(GAP).isAfter(now)) return false;
    fired.addLast(now);
    return true;
  }

  /** 듀엣 감시 예약을 깨운다. 꺼져 있거나 간격 안이면 건너뛴다. 보내기는 따로 돈다(요청 스레드를 붙잡지 않음). */
  public void fire(long consultationId, String question) {
    if (!enabled() || !reserve()) return;
    String body = JsonMapper.builder().build()
        .writeValueAsString(Map.of("text", NewStartConsultationCodiAlert.text(consultationId, question)));
    Thread.ofVirtual().start(() -> {
      try {
        int status = sender.post(url, token, body);
        if (status != 200) log.warn("newstart consult routine fire status={}", status);
      } catch (Exception e) {
        log.warn("newstart consult routine fire failed reason={}", e.getClass().getSimpleName());
      }
    });
  }

  private static int send(String url, String token, String body) throws Exception {
    var request = HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofSeconds(15))
        .header("Authorization", "Bearer " + token)
        .header("anthropic-version", VERSION)
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body))
        .build();
    return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
        .send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
  }
}
