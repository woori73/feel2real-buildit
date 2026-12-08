package f2r.tutor_solution.private_tutor_solution_back.domain.thinq;

import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService;
import java.nio.charset.StandardCharsets;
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
  private final CodiVaultService vault;
  private final CodiAppAccess access;
  private final LgThinQClient lg;

  LgThinQ(CodiAppAccess access, LgThinQClient lg, CodiVaultService vault) {
    this.access = access;
    this.lg = lg;
    this.vault = vault;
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

  // Intent and command selection belong to Claude. These guards exclude quoted or deferred instructions.
  private static final Pattern ROBOT_WORD = Pattern.compile("청소|충전|멈춰|멈추|정지|돌아가|복귀");
  private static final Pattern INDIRECT = Pattern.compile(
      "[“”‘’「」『』\"'`]|라고|라는|이라고|라면|내일|나중에|이따|예약|후에|뒤에|분뒤|분후|시에|제안|할까|릴까|볼까|하는게어때|하면어때|하면좋겠|추천|적혀|써있|써있어|적혀있|하지마|지말|지마|하지않|시키지|하지는마|누르지|않도록|화면에|기기이름|청소기이름");
  private static String spoken(String request) {
    return java.text.Normalizer.normalize(request, java.text.Normalizer.Form.NFKC).replaceAll("(?U)\\s+", "");
  }

  public static boolean isRobotOrder(String request) {
    if (!eligibleUtterance(request)) return false;
    // Only the optional pre-consent hint needs an obvious motion verb.
    // General robot questions and already-consented turns still reach the model.
    return MOTION_HINT.matcher(spoken(request)).find();
  }

  private static final Pattern MOTION_HINT = Pattern.compile("돌려|시작|청소(?:좀)?해|멈춰|정지|복귀|돌아가");
  private static boolean eligibleUtterance(String request) {
    if (request == null) return false;
    String text = spoken(request);
    return ROBOT_WORD.matcher(text).find() && !INDIRECT.matcher(text).find();
  }

  public static boolean requested(String request, String command) {
    return SAFE.contains(command) && eligibleUtterance(request);
  }

  private static Map<String, Object> settings(String message) {
    return Map.of("message", message, "settingsPath", "/codi/settings#lg-thinq");
  }

  public Object call(AuthenticatedPrincipal principal, String tool, JsonNode args) {
    Long academy = access.enabledAcademy(principal);
    if (!pilotAcademy(academy)) throw new AccessDeniedException("이 학원에서는 LG 기기 제어를 사용할 수 없어요.");
    byte[] key = vault.openLgKey(new CodiVaultService.Owner(academy, principal.userId()));
    if (key == null) return settings("설정에서 LG 열쇠를 붙여 넣어 주세요");
    try {
      return perform(new String(key, StandardCharsets.UTF_8), tool, args);
    } catch (LgThinQClient.Failure failure) {
      if (LgThinQClient.RECONNECT.equals(failure.getMessage())) return settings(failure.getMessage());
      return message(failure.getMessage());
    } finally {
      Arrays.fill(key, (byte) 0);
    }
  }

  private Map<String, Object> perform(String pat, String tool, JsonNode args) {
    if ("lg_control".equals(tool) && !requested(args.path("ownerRequest").asText(""), args.path("command").asText("")))
      return message("원장님이 청소 동작을 직접 요청해 주세요.");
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
      lg.request(pat, base + "/control", command);
      // A control acknowledgment alone does not mean the robot has started moving.
      String observed;
      try {
        observed = stateName(lg.request(pat, base + "/state", null));
      } catch (LgThinQClient.Failure failure) {
        observed = failure.getMessage();
      }
      if (LgThinQClient.RECONNECT.equals(observed))
        return Map.of("accepted", true, "command", command, "message", observed, "settingsPath", "/codi/settings#lg-thinq");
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
