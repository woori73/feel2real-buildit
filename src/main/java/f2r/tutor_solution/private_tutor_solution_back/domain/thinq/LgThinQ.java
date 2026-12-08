package f2r.tutor_solution.private_tutor_solution_back.domain.thinq;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.util.*;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
public class LgThinQ {
  public static final Set<String> TOOLS = Set.of("lg_devices", "lg_status", "lg_control");
  private static final long F2R_ACADEMY_ID = 12L;
  private static final String ROBOT = "DEVICE_ROBOT_CLEANER";
  private static final List<String> SAFE = List.of("START", "PAUSE", "HOMING");
  private final String pat;
  private final CodiAppAccess access;
  private final LgThinQClient lg;

  LgThinQ(CodiAppAccess access, LgThinQClient lg, @Value("${LG_THINQ_PAT:}") String pat) {
    this.access = access;
    this.lg = lg;
    this.pat = pat;
  }

  public static boolean pilotAcademy(Long academy) {
    return academy != null && academy == F2R_ACADEMY_ID;
  }

  public boolean allowed(AuthenticatedPrincipal principal) {
    return pilotAcademy(access.enabledAcademy(principal));
  }

  private record Device(String id, String name, String type) {}

  private List<Device> devices(String pat) {
    var list = lg.request(pat, "devices", null);
    if (!list.isArray()) throw new LgThinQClient.Failure(LgThinQClient.UNREACHABLE, false);
    List<Device> result = new ArrayList<>();
    for (var d : list) {
      String id = d.path("deviceId").asText("");
      if (!id.matches("[A-Za-z0-9_-]{1,100}")) continue;
      var info = d.path("deviceInfo");
      String name = info.path("alias").asText("LG 기기").replace(pat, "•••");
      result.add(new Device(id, name, info.path("deviceType").asText("UNKNOWN")));
    }
    return result;
  }

  static String stateName(JsonNode state) {
    return switch (state
        .path("runState")
        .path("currentState")
        .asText("")
        .toUpperCase(Locale.ROOT)) {
      case "CHARGING", "CHARGED", "CHARGE" -> "지금 충전 중이에요";
      case "CLEANING", "WORKING" -> "지금 청소 중이에요";
      case "HOMING", "RETURNING" -> "충전대로 돌아가는 중이에요";
      case "PAUSE", "PAUSED" -> "일시정지 상태예요";
      default -> "현재 동작은 확인되지 않았어요";
    };
  }

  private static Map<String, Object> message(String text) {
    return Map.of("message", text);
  }

  public static boolean isRobotOrder(String text) {
    return text != null && (text.contains("청소") || text.contains("충전대"))
        && SAFE.stream().anyMatch(command -> requested(text,command));
  }

  public static boolean requested(String request, String command) {
    if (request == null || !SAFE.contains(command)) return false;
    String action =
        switch (command) {
          case "START" -> "(?:청소(?:를)?[ ]*)?시작";
          case "PAUSE" -> "(?:청소[ ]*)?(?:일시[ ]*정지|정지|중지|멈춰)";
          default -> "(?:충전대(?:로)?[ ]*)?(?:복귀|돌아가)";
        };
    return Pattern.matches(
        "(?:코디야[, ]*)?(?:(?:학원|교실)[ ]*)?(?:(?:LG|로봇)[ ]*)?(?:청소기(?:야|를)?[ ]*)?"
            + action
            + "(?:해|해[ ]*줘|해[ ]*주세요|[ ]*줘|[ ]*주세요)?[.! ]*",
        request.strip());
  }

  public Object call(AuthenticatedPrincipal principal, String tool, JsonNode args) {
    if (!allowed(principal)) throw new AccessDeniedException("이 학원에서는 LG 기기 제어를 사용할 수 없어요.");
    if (pat.isBlank()) return message("학원 청소기 연결을 준비 중이에요.");
    try {
      return perform(pat, tool, args);
    } catch (LgThinQClient.Failure failure) {
      return message(failure.getMessage());
    }
  }

  private Map<String, Object> perform(String pat, String tool, JsonNode args) {
    var devices = devices(pat);
    if ("lg_devices".equals(tool)) {
      List<Map<String, Object>> rows = new ArrayList<>();
      for (var d : devices) {
        boolean online;
        try {
          lg.request(pat, "devices/" + d.id() + "/state", null);
          online = true;
        } catch (LgThinQClient.Failure e) {
          if (!e.offline) throw e;
          online = false;
        }
        rows.add(Map.of("deviceId", d.id(), "name", d.name(), "type", d.type(), "online", online));
      }
      return Map.of("devices", rows);
    }
    var match =
        devices.stream().filter(d -> d.id().equals(args.path("deviceId").asText(""))).findFirst();
    if (match.isEmpty()) return message("연결된 기기를 찾지 못했어요.");
    var d = match.get();
    if (!ROBOT.equals(d.type()))
      return Map.of("status", "APPROVAL_REQUIRED", "message", "이 기기를 조작하려면 원장님 승인이 필요해요.");
    String base = "devices/" + d.id();
    var prop =
        lg.request(pat, base + "/profile", null).at("/property/operation/cleanOperationMode");
    var modes = prop.path("mode");
    boolean writable =
        modes.isArray()
            ? modes.valueStream().anyMatch(m -> "w".equals(m.asText()))
            : modes.asText("").contains("w");
    var supported =
        SAFE.stream()
            .filter(
                c ->
                    writable
                        && prop.at("/value/w").valueStream().anyMatch(v -> c.equals(v.asText())))
            .toList();
    if (tool.equals("lg_control")) {
      String command = args.path("command").asText("");
      if (!supported.contains(command)) return message("이 청소기가 지원하지 않는 명령이에요.");
      if (!requested(args.path("ownerRequest").asText(""), command))
        return message("원장님이 청소 동작을 직접 요청해 주세요.");
      lg.request(pat, base + "/control", command);
      // A control acknowledgment alone does not mean the robot has started moving.
      String observed;
      try {
        observed = stateName(lg.request(pat, base + "/state", null));
      } catch (LgThinQClient.Failure failure) {
        observed = failure.getMessage();
      }
      return Map.of(
          "accepted",
          true,
          "command",
          command,
          "observedState",
          observed,
          "message",
          "LG가 명령을 받았어요.");
    }
    var state = lg.request(pat, base + "/state", null);
    var out = new LinkedHashMap<String, Object>();
    out.put("status", stateName(state));
    var percent = state.at("/battery/percent");
    if (percent.isIntegralNumber() && percent.asInt() >= 0 && percent.asInt() <= 100)
      out.put("batteryPercent", percent.asInt());
    String level = state.at("/battery/level").asText("");
    if (!out.containsKey("batteryPercent") && level.matches("[A-Z_]{1,24}")) out.put("batteryLevel", level);
    out.put("supportedCommands", supported);
    return out;
  }
}
