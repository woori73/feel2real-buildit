package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 「화면 이어받기」(원장 2027-01-01): 주인이 다른 기기의 브라우저에서 자기 휴대폰 화면이나 전용 웹 화면을 보며 직접 누르고 쓴다.
 * 로그인·보안키패드처럼 사람이 할 단계만 하고 비서가 이어 간다. 화면 사진과 친 글은 지나가기만 하고 저장·기록하지 않는다.
 */
@Component
public class PhoneTake {
  static final Duration WAIT = Duration.ofSeconds(12);
  static final int TEXT_LIMIT = 5000;

  /** 화면에서 온 동작 하나. web=true면 전용 웹 화면, 아니면 휴대폰 화면. 좌표는 휴대폰(또는 웹 화면)의 실제 점. */
  public record Act(Boolean web, String action, Integer x, Integer y, Integer x2, Integer y2, Integer ms, String text, Boolean enter, String ref) {}

  private final PhonePortalConnections phone;

  public PhoneTake(PhonePortalConnections phone) {
    this.phone = phone;
  }

  public Map<String, Object> frame(long userId, boolean web) {
    return answer(() -> phone.call(userId, web ? PortalProtocol.web("frame", Map.of()) : PortalProtocol.takeFrame(), WAIT));
  }

  public Map<String, Object> act(long userId, Act act) {
    var command = Boolean.TRUE.equals(act.web()) ? web(act) : screen(act);
    if (command == null) return Map.of("status", "FAILED", "message", "할 수 없는 동작이에요.");
    return answer(() -> phone.call(userId, command, WAIT));
  }

  static PortalProtocol.Command screen(Act act) {
    var command = switch (act.action() == null ? "" : act.action()) {
      case "tap" -> points(act, false) ? PortalProtocol.tap(act.x(), act.y()) : null;
      case "long_press" -> points(act, false) ? PortalProtocol.longPress(act.x(), act.y(), 700) : null;
      case "swipe" -> points(act, true)
          ? PortalProtocol.swipe(act.x(), act.y(), act.x2(), act.y2(), Math.clamp(act.ms() == null ? 250 : act.ms(), 80, 1500)) : null;
      case "back" -> PortalProtocol.back();
      case "home" -> PortalProtocol.home();
      case "recents" -> PortalProtocol.recents();
      case "enter" -> PortalProtocol.enter();
      case "wake" -> PortalProtocol.takeWake();
      case "text" -> text(act) ? PortalProtocol.takeText(act.text()) : null;
      default -> null;
    };
    return command == null ? null : PortalProtocol.byPerson(command);
  }

  static PortalProtocol.Command web(Act act) {
    return switch (act.action() == null ? "" : act.action()) {
      case "tap" -> points(act, false) ? PortalProtocol.web("tap", Map.of("x", act.x(), "y", act.y())) : null;
      case "swipe" -> points(act, true)
          ? PortalProtocol.web("swipe", Map.of("startX", act.x(), "startY", act.y(), "endX", act.x2(), "endY", act.y2())) : null;
      case "back" -> PortalProtocol.web("back", Map.of());
      case "close" -> PortalProtocol.web("close", Map.of());
      case "enter" -> PortalProtocol.web("text", Map.of("base64_text", "", "enter", true));
      case "text" -> text(act) ? PortalProtocol.web("text", Map.of("base64_text", PortalProtocol.base64(act.text()))) : null;
      case "choose" -> text(act) && act.ref() != null ? PortalProtocol.web("choose", Map.of("ref", act.ref(), "text", act.text())) : null;
      // 묻는 창의 [확인]·[취소]
      case "answer" -> PortalProtocol.web("click", Map.of("ref", Boolean.TRUE.equals(act.enter()) ? "ask-yes" : "ask-no"));
      case "open" -> act.text() != null && act.text().matches("(?i)https?://\\S{1,2000}") ? PortalProtocol.web("open", Map.of("url", act.text())) : null;
      default -> null;
    };
  }

  private static boolean points(Act act, boolean both) {
    return act.x() != null && act.y() != null && (!both || act.x2() != null && act.y2() != null);
  }

  private static boolean text(Act act) {
    return act.text() != null && !act.text().isEmpty() && act.text().length() <= TEXT_LIMIT;
  }

  private static Map<String, Object> answer(java.util.function.Supplier<JsonNode> call) {
    try {
      var result = call.get();
      var out = new LinkedHashMap<String, Object>();
      out.put("status", "OK");
      if (result.isObject())
        for (String key : new String[] {"state", "width", "height", "image", "url", "loading", "question", "ref", "name", "options"})
          if (result.hasNonNull(key)) out.put(key, result.get(key));
      return out;
    } catch (PhonePortalConnections.Offline offline) {
      return Map.of("status", "NOT_CONNECTED", "message", "휴대폰의 코디 손이 연결되어 있지 않아요.");
    } catch (PhonePortalConnections.Refused refused) {
      String reason = String.valueOf(refused.getMessage());
      if (reason.startsWith("unknown_method")) return Map.of("status", "UPDATE_NEEDED", "message", "휴대폰의 코디 앱을 새 판(0.4.81)으로 올려 주세요.");
      return Map.of("status", "FAILED", "message", message(reason));
    }
  }

  static String message(String reason) {
    return switch (reason) {
      case "share_paused" -> "휴대폰에서 화면 공유를 멈춰 두었어요. 휴대폰 알림에서 다시 켜 주세요.";
      case "no_focused_input" -> "글을 넣을 칸을 먼저 눌러 주세요.";
      case "phone_no_answer", "interrupted" -> "휴대폰이 답하지 않아요. 잠시 뒤 다시 해 볼게요.";
      case "browser_closed" -> "전용 웹 화면이 닫혀 있어요.";
      default -> "이 화면은 볼 수 없거나 그 동작을 받지 않아요.";
    };
  }
}
