package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.meeting.CodiMeetingService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 코디 화상 만남 MCP 도구(DEMO_FEATURES_r1 §8). 도구 정의와 실행을 이 클래스에 모아,
 * McpGateway에는 목록 추가({@link #definitions()})·실행 위임({@link #call}) 두 줄만 붙인다.
 * 기능 스위치(codi.meeting.enabled)가 꺼져 있으면 목록에 나오지 않고, 불러도 503이다.
 */
@Component
public class McpMeetingTools {
  static final String CREATE = "f2r_meeting_create";
  static final String STATUS = "f2r_meeting_status";
  static final String FINISH = "f2r_meeting_finish";
  static final Set<String> NAMES = Set.of(CREATE, STATUS, FINISH);

  private final CodiMeetingService meetings;

  public McpMeetingTools(CodiMeetingService meetings) {
    this.meetings = meetings;
  }

  public boolean handles(String name) {
    return NAMES.contains(name);
  }

  public List<Map<String, Object>> definitions() {
    if (!meetings.enabled()) return List.of();
    return List.of(
        tool(CREATE, "화상 만남 잡기(학생↔선생님 수업, 멘티↔멘토 면담): Google Meet 링크를 만들고 두 참여자 개인 링크를 돌려줍니다."
            + " 「김 선생님이랑 내일 4시 화상 수업 잡아 줘」처럼 말하면 부릅니다. startsAt은 한국 시간 ISO(2026-12-08T16:00)."
            + " 수업이면 purpose=LESSON과 studentId(f2r_student_search로 찾기), 멘토링이면 MENTORING."
            + " 상대가 F2R 사용자면 guestLoginId를 주면 그 사람 코디의 만남 목록에도 보입니다."
            + " 서버에 Google 연결이 없으면 원장이 만든 Meet 링크를 meetUri로 주세요."
            + " 결과의 myUrl(내 화면)과 guestUrl(상대 화면)을 보여 주고, guestUrl은 원장이 카톡으로 직접 보내게 안내합니다(코디는 메시지를 보내지 않음)."
            + " 두 사람 모두 화면에서 「기록·요약 동의」를 눌러야 받아쓰기가 시작되고, 한쪽이라도 거부하면 기록하지 않습니다.",
            props(Map.of("purpose", Map.of("type", "string", "enum", List.of("LESSON", "MENTORING")),
                "title", str(), "startsAt", str(), "businessId", Map.of("type", "integer"),
                "studentId", Map.of("type", "integer"), "guestLabel", str(), "guestLoginId", str(), "meetUri", str())),
            List.of("title", "startsAt"), false),
        tool(STATUS, "화상 만남 현황: 동의 상태(hostConsent·guestConsent)·진행 상태·(끝났으면) 요약 카드.",
            props(Map.of("meetingId", str())), List.of("meetingId"), true),
        tool(FINISH, "화상 만남 끝내기: 받아쓰기를 마치고 Claude가 요약(핵심·정한 것·숙제/다음 할 일·다음 만남)을 만들어"
            + " 두 사람의 코디 화면에 요약 카드로 보여 주고, 수업이면 학생부 수업 기록에 저장합니다. 동의가 없었으면 요약하지 않습니다.",
            props(Map.of("meetingId", str())), List.of("meetingId"), false));
  }

  public Object call(McpOAuth.Identity identity, String name, JsonNode args, String baseUrl) {
    if (!meetings.enabled()) throw McpOAuth.error(503, "meeting_disabled");
    var p = identity.principal();
    if (!identity.scopes().contains(McpOAuth.COORD_DRAFT) || !Set.of("ADMIN", "TUTOR").contains(p.role()))
      throw McpOAuth.error(403, "coord_admin_consent_required");
    return switch (name) {
      case CREATE -> meetings.create(p, new CodiMeetingService.CreateCommand(text(args, "purpose"),
          text(args, "title"), text(args, "startsAt"), number(args, "businessId"), number(args, "studentId"),
          text(args, "guestLabel"), text(args, "guestLoginId"), text(args, "meetUri")), baseUrl);
      case STATUS -> meetings.hostStatus(p, text(args, "meetingId"), baseUrl);
      case FINISH -> meetings.hostFinish(p, text(args, "meetingId"), baseUrl);
      default -> throw new IllegalArgumentException("unknown tool");
    };
  }

  private static String text(JsonNode args, String key) {
    return args != null && args.hasNonNull(key) ? args.get(key).asText() : null;
  }

  private static Long number(JsonNode args, String key) {
    return args != null && args.hasNonNull(key) && args.get(key).canConvertToLong() ? args.get(key).asLong() : null;
  }

  private static Map<String, Object> str() {
    return Map.of("type", "string");
  }

  private static Map<String, Object> props(Map<String, Object> p) {
    return new LinkedHashMap<>(p);
  }

  private static Map<String, Object> tool(String name, String description, Map<String, Object> props,
      List<String> required, boolean readOnly) {
    return Map.of("name", name, "description", description,
        "inputSchema", Map.of("type", "object", "properties", props, "required", required, "additionalProperties", false),
        "annotations", Map.of("readOnlyHint", readOnly, "destructiveHint", false, "idempotentHint", readOnly,
            "openWorldHint", !readOnly));
  }
}
