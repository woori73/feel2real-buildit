package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Project notice requests into allowlisted facts. Conversation history never leaves F2R. */
final class MuseSparkCodiAgentModel implements CodiAgentModel {
  private static final Pattern NOTICE = Pattern.compile(
      "(?:(?<day>[월화수목금토일]요일|[0-9]{4}-[0-9]{2}-[0-9]{2})\\s+)?"
      + "(?:(?<time>[0-9]{2}:[0-9]{2})\\s+)?(?<topic>휴원|보강|시험)\\s*"
      + "(?:안내문?|공지문?)(?:\\s*(?:써|만들어|작성해)\\s*(?:줘|주세요))?[.!]?");
  private static final String HELP = "학생 이름이나 연락처 없이 ‘금요일 휴원 안내문 써줘’처럼 요청해 주세요.";
  private final String engine;
  private final MuseSparkCodiClient client;

  MuseSparkCodiAgentModel(String engine, MuseSparkCodiClient client) {
    this.engine = engine;
    this.client = client;
  }

  @Override
  public void requireAvailable() {
    if (!"muse".equals(engine)) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "설정한 코디 업무 엔진을 사용할 수 없습니다.");
    }
  }

  @Override
  public List<Part> workReply(List<Turn> messages, int cachePrefix, String forcedTool) {
    requireAvailable();
    if (messages.isEmpty() || cachePrefix != messages.size() - 2) return List.of(Part.text(HELP));
    Turn current = messages.getLast();
    if (!"user".equals(current.role()) || current.parts().size() != 1) return List.of(Part.text(HELP));
    Part part = current.parts().getFirst();
    if (!"text".equals(part.type()) || part.text() == null) return List.of(Part.text(HELP));
    String text = part.text().strip();

    // CodiWorkAgent supplies forcedTool only after checking the human action and pending card.
    // execute() checks both again. A user message imitating the button never supplies forcedTool.
    if (forcedTool != null) {
      String prefix = "서버 확인 원장 버튼 행동: APPROVE, draftId=";
      if ("f2r_confirm".equals(forcedTool) && text.startsWith(prefix)) {
        String id = text.substring(prefix.length());
        try {
          if (UUID.fromString(id).toString().equals(id)) {
            return List.of(Part.call("button", forcedTool, Map.of("draftId", id)));
          }
        } catch (IllegalArgumentException ignored) { /* Reject malformed card IDs. */ }
      }
      throw new ResponseStatusException(HttpStatus.CONFLICT, "승인할 카드를 다시 확인해 주세요.");
    }
    var notice = NOTICE.matcher(text);
    if (!notice.matches()) return List.of(Part.text(HELP));
    var topic = MuseSparkCodiClient.Topic.valueOf(notice.group("topic"));
    String day = notice.group("day");
    try {
      DayOfWeek weekday = day != null && day.endsWith("요일")
          ? DayOfWeek.of("월화수목금토일".indexOf(day.charAt(0)) + 1) : null;
      LocalDate date = day == null || weekday != null ? null : LocalDate.parse(day);
      LocalTime time = notice.group("time") == null ? null : LocalTime.parse(notice.group("time"));
      return List.of(client.draftNotice(topic, date, time, weekday));
    } catch (DateTimeException invalidDate) {
      return List.of(Part.text("날짜와 시각을 다시 확인해 주세요."));
    } catch (ResponseStatusException unavailable) {
      return List.of(Part.text("규칙으로 " + topic.name() + " 안내 요청을 확인했어요. 초안 생성은 잠시 후 다시 시도해 주세요."));
    }
  }
}
