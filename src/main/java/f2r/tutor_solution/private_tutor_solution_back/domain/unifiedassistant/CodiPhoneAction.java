package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 원장 휴대폰 조작 도구(phone_action)의 입력 검사와 카드 문구. 언제 쓸지는 모델이 대화로 판단하고, 여기서는 값만 확인한다.
 *
 * <p>되돌릴 수 없는 동작(카톡 보내기, 외부 비서에게 지시 보내기)은 기기에서 원장 승인 1회 뒤에만 실행된다. 서버는 실행하지 않는다.
 */
final class CodiPhoneAction {
  private CodiPhoneAction() {}

  static final String TOOL = "phone_action";
  static final String CARD = "PHONE_ACTION";

  enum App {
    KAKAOTALK("카카오톡"),
    MAP("네이버 지도"),
    YOUTUBE("유튜브"),
    ASSISTANT_A("외부 AI 비서 A"),
    ASSISTANT_B("외부 AI 비서 B"),
    ASSISTANTS("외부 AI 비서 두 곳"),
    ROBOT("LG ThinQ 로봇청소기");

    final String label;

    App(String label) {
      this.label = label;
    }
  }

  /** 기기로 넘기는 구조화된 값. 낱말이 아니라 이 값으로 앱·동작을 고른다. */
  record Plan(App app, String action, String target, String message, boolean record) {
    Plan(App app, String action, String target, String message) {
      this(app, action, target, message, false);
    }

    Map<String, String> device() {
      var values = new LinkedHashMap<String, String>();
      values.put("app", app.name());
      values.put("action", action);
      values.put("target", target);
      values.put("message", message);
      values.put("record", Boolean.toString(record));
      return values;
    }

    boolean needsApproval() {
      return "SEND".equals(action) || "DELEGATE".equals(action);
    }

    /** 채팅에 보이는 카드 문구. 보낼 문장은 전체를 보인다. */
    String summary() {
      return switch (app) {
        case KAKAOTALK -> "카카오톡 · 방: " + target + "\n보낼 문장:\n" + message
            + "\n카톡에서 이 방을 찾아 입력하고, 원장님이 휴대폰에서 승인하면 보냅니다. 아직 보내지 않았습니다.";
        case MAP -> "네이버 지도에서 「" + target + "」을 찾습니다.";
        case YOUTUBE -> "유튜브에서 「" + target + "」을 찾습니다.";
        case ASSISTANT_A, ASSISTANT_B, ASSISTANTS -> app.label + "에게 맡길 지시:\n[코디 위임] " + message
            + "\n휴대폰의 위임 카드에서 원장님이 승인해야 보냅니다. 아직 보내지 않았습니다.";
        case ROBOT -> "로봇청소기: " + robotLabel(action);
      };
    }
  }

  private static final Pattern PHONE = Pattern.compile("(?<!\\d)(01[016789]|0\\d{1,2})[-.\\s]?\\d{3,4}[-.\\s]?\\d{4}(?!\\d)");
  private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
  // 학부모 1:1 대화는 대상이 아니다(채팅방만). 사람을 가리키는 방 이름을 거른다.
  private static final Pattern PERSON_ROOM =
      Pattern.compile("(어머님|어머니|아버님|아버지|학부모님|보호자|엄마|아빠|님)\\s*$|(1\\s*:\\s*1|일대일|개인\\s*톡)");
  // 외부 비서에게 넘기면 안 되는 학원 자료(ChiefOfStaff 와 같은 기준).
  private static final Pattern PRIVATE =
      Pattern.compile("학생|원생|학부모|어머니|아버지|보호자|장부|매출|수납|원비|수강료|입금|출결|출석|결석|지각|등원|하원|성적|점수|등수|상담 기록|주민|계좌");

  static Plan parse(Map<String, Object> args, boolean phoneReady) {
    if (!phoneReady)
      throw new IllegalStateException("휴대폰 조작이 꺼져 있어요. 코디 앱 메뉴의 휴대폰 시연 설정을 확인해 주세요.");
    App app;
    try {
      app = App.valueOf(text(args, "app", 20).toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("지원하지 않는 앱입니다.");
    }
    String action = text(args, "action", 20).toUpperCase(Locale.ROOT);
    String target = text(args, "target", 80).strip();
    String message = text(args, "message", 1000).strip();
    switch (app) {
      case KAKAOTALK -> {
        require("SEND".equals(action), "카카오톡은 채팅방에 보내기만 할 수 있어요.");
        require(!target.isEmpty() && target.length() <= 50, "보낼 채팅방 이름을 알려 주세요.");
        require(!PERSON_ROOM.matcher(target).find(), "학부모 1:1 대화에는 보내지 않아요. 채팅방 이름을 알려 주세요.");
        require(!message.isEmpty(), "보낼 문장을 알려 주세요.");
        noContacts(target + " " + message);
      }
      case MAP, YOUTUBE -> {
        require("SEARCH".equals(action), "검색만 할 수 있어요.");
        require(!target.isEmpty(), "찾을 말을 알려 주세요.");
        noContacts(target);
        message = "";
      }
      case ASSISTANT_A, ASSISTANT_B, ASSISTANTS -> {
        require("DELEGATE".equals(action), "외부 비서에게는 지시 보내기만 할 수 있어요.");
        if (message.startsWith("[코디 위임]")) message = message.substring("[코디 위임]".length()).strip();
        require(!message.isEmpty() && message.length() <= 480, "외부 비서에게 맡길 일을 500자 이내로 알려 주세요.");
        require(!PRIVATE.matcher(message).find(), "학생·학부모·장부·출결 자료는 외부 비서에게 넘기지 않아요. 공개 정보 검색만 맡길 수 있어요.");
        noContacts(message);
        target = "";
      }
      case ROBOT -> {
        require(action.equals("START") || action.equals("STOP") || action.equals("HOME"), "청소 시작·정지·충전대 복귀만 할 수 있어요.");
        target = "";
        message = "";
      }
    }
    // 화면 녹화는 원장이 원할 때만(뜻으로 판단). 기기에서 시스템 동의창을 한 번 더 거친다.
    return new Plan(app, action, target, message, Boolean.TRUE.equals(args.get("record")) || "true".equals(String.valueOf(args.get("record"))));
  }

  private static void noContacts(String text) {
    require(!PHONE.matcher(text).find() && !EMAIL.matcher(text).find(), "전화번호·메일 주소는 휴대폰 조작에 넣지 않아요.");
  }

  private static void require(boolean ok, String message) {
    if (!ok) throw new IllegalArgumentException(message);
  }

  private static String text(Map<String, Object> args, String key, int max) {
    Object value = args.get(key);
    String s = value == null ? "" : value.toString();
    if (s.length() > max) throw new IllegalArgumentException(key + " 값이 너무 깁니다.");
    return s;
  }

  static String robotLabel(String action) {
    return switch (action) {
      case "START" -> "청소 시작";
      case "STOP" -> "청소 정지";
      default -> "충전대 복귀";
    };
  }

  /** 이번 요청에서 휴대폰 조작을 쓸 수 있는지 모델에 알리는 한 줄(캐시 경계 뒤, 사용자 차례에만 붙는다). */
  static String readinessNote(boolean ready) {
    return ready
        ? "\n\n[기기 상태] 원장 휴대폰 조작 사용 가능(phone_action)."
        : "\n\n[기기 상태] 원장 휴대폰 조작 꺼짐. phone_action을 쓰지 말고 필요하면 휴대폰 시연 설정을 안내하세요.";
  }
}
