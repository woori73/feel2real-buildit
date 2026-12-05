package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.NewStartLlmProperties;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.Locale;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Contributor transport for notice drafts. Only server-selected task facts can cross this boundary. */
final class MuseSparkCodiClient {
  enum Topic { 휴원, 보강, 시험 }

  private static final String NOTICE = "save_parent_notice_draft";
  private static final MuseSparkCodiTools NOTICE_TOOLS = new MuseSparkCodiTools(Set.of(NOTICE));
  private static final String SYSTEM = """
      원장이 확인할 학부모 안내문 초안을 한국어로 작성하세요. 입력에 있는 주제와 날짜·시각만 사용하세요.
      이름·연락처를 넣거나 일정·사유를 지어내지 마세요. 제목은 80자, 본문은 200자 이내입니다.
      지정된 도구로 초안 하나만 반환하세요. 원장이 승인하기 전에는 기록·발송되지 않습니다.
      """;
  private final HttpClient client;
  private final ObjectMapper json;
  private final NewStartLlmProperties.MetaMuseSpark config;

  MuseSparkCodiClient(HttpClient client, ObjectMapper json, NewStartLlmProperties properties) {
    this.client = client;
    this.json = json;
    this.config = properties.getMeta();
  }

  CodiAgentModel.Part draftNotice(Topic topic, LocalDate date, LocalTime time) {
    return draftNotice(topic, date, time, null);
  }

  CodiAgentModel.Part draftNotice(Topic topic, LocalDate date, LocalTime time, DayOfWeek weekday) {
    if (config.getApiKey() == null || config.getApiKey().isBlank()) throw unavailable();
    Map<String, String> facts = new LinkedHashMap<>();
    facts.put("주제", topic.name());
    if (date != null) facts.put("날짜", date.toString());
    if (weekday != null) facts.put("요일", weekday.getDisplayName(TextStyle.FULL, Locale.KOREAN));
    if (time != null) facts.put("시각", time.toString());
    try {
      var messages = List.of(Map.of("role", "system", "content", SYSTEM),
          Map.of("role", "user", "content", json.writeValueAsString(facts)));
      var payload = Map.of("model", config.getModel(), "max_tokens", Math.max(8000, config.getMaxTokens()),
          "messages", messages, "tools", NOTICE_TOOLS.definitions(),
          "tool_choice", Map.of("type", "function", "function", Map.of("name", NOTICE)));
      var request = HttpRequest.newBuilder(URI.create(config.getBaseUrl() + "/chat/completions"))
          .timeout(Duration.ofSeconds(config.getTimeoutSeconds()))
          .header("Authorization", "Bearer " + config.getApiKey())
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload))).build();
      var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
      if (response.statusCode() != 200) throw unavailable();
      return NOTICE_TOOLS.readReply(response.body(), NOTICE);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw unavailable();
    } catch (IOException | IllegalArgumentException invalid) {
      throw unavailable();
    }
  }

  private static ResponseStatusException unavailable() {
    return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "학원 업무 AI 연결을 확인할 수 없습니다.");
  }
}
