package kr.co.feel2real.codi;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 서버 모델의 phone_action 이 넘긴 구조화된 값(앱·동작·대상·문장). 낱말이 아니라 이 값으로 시나리오를 고른다.
 *
 * <p>한 번의 실행 동안 바뀌지 않는다. 기기 안에서 다시 검사한다(서버 값을 그대로 믿지 않음).
 */
final class PhoneTask {
  static final String DELEGATE_PREFIX = "[코디 위임] ";
  /** 원장 혼자 있는 카톡 「나와의 채팅」(IR 시연방). 방 이름을 바꿀 수 없을 때 target 으로 이 이름을 쓴다. */
  static final String SELF_ROOM = "나와의 채팅";
  /**
   * 「나와의 채팅」 방 화면에서 제목 옆에 보이는 본인 방 표시(텍스트·설명). 이름이 아니라 이 표시로 판별한다.
   * <p>Fold6 실측에서 카톡 접근성 트리를 보고 확정·보정할 것(docs/codi/CODI_PHONE_REHEARSAL.md).
   */
  static final java.util.Set<String> SELF_MARKS = java.util.Set.of("나", "나와의 채팅", "나와의채팅", "MY", "Me", "me");
  private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");

  final PhoneScenario scenario;
  /** 카톡 방 이름, 지도·유튜브 검색어. */
  final String target;
  /** 카톡으로 보낼 문장 전체, 외부 비서에게 보낼 지시(「[코디 위임]」 포함). */
  final String message;
  /** 로봇청소기 동작. */
  final RobotCommand robot;
  /** 외부 비서: 차례대로 지시할 앱(둘이면 비교 보고). */
  final List<PhoneScenario> assistants;

  private PhoneTask(
      PhoneScenario scenario,
      String target,
      String message,
      RobotCommand robot,
      List<PhoneScenario> assistants) {
    this.scenario = scenario;
    this.target = target;
    this.message = message;
    this.robot = robot;
    this.assistants = assistants;
  }

  /** 잘못된 값이면 null(실행하지 않음). */
  static PhoneTask of(String app, String action, String target, String message) {
    app = app == null ? "" : app.trim().toUpperCase(Locale.ROOT);
    action = action == null ? "" : action.trim().toUpperCase(Locale.ROOT);
    target = target == null ? "" : target.trim();
    message = message == null ? "" : message.trim();
    switch (app) {
      case "KAKAOTALK":
        if (!action.equals("SEND")
            || target.isEmpty()
            || target.length() > 50
            || message.isEmpty()
            || message.length() > 1000
            || !clean(target + " " + message)) return null;
        return new PhoneTask(PhoneScenario.CHAT, target, message, null, List.of());
      case "MAP":
      case "YOUTUBE":
        if (!action.equals("SEARCH") || target.isEmpty() || target.length() > 80 || !clean(target))
          return null;
        return new PhoneTask(
            app.equals("MAP") ? PhoneScenario.MAP : PhoneScenario.VIDEO, target, "", null, List.of());
      case "ASSISTANT_A":
      case "ASSISTANT_B":
      case "ASSISTANTS":
        if (!action.equals("DELEGATE")) return null;
        String instruction = message.startsWith(DELEGATE_PREFIX) ? message : DELEGATE_PREFIX + message;
        if (message.isEmpty() || !ChiefOfStaff.safe(instruction)) return null;
        List<PhoneScenario> apps =
            app.equals("ASSISTANTS")
                ? List.of(PhoneScenario.ASSIST_A, PhoneScenario.ASSIST_B)
                : List.of(app.equals("ASSISTANT_A") ? PhoneScenario.ASSIST_A : PhoneScenario.ASSIST_B);
        return new PhoneTask(apps.get(0), "", instruction, null, apps);
      case "ROBOT":
        RobotCommand command =
            action.equals("START")
                ? RobotCommand.START
                : action.equals("STOP")
                    ? RobotCommand.STOP
                    : action.equals("HOME") ? RobotCommand.DOCK : null;
        return command == null ? null : new PhoneTask(PhoneScenario.ROBOT, "", "", command, List.of());
      default:
        return null;
    }
  }

  private static boolean clean(String text) {
    return text.equals(PhoneGuard.redact(text)) && !EMAIL.matcher(text).find();
  }

  /** 서버 시연 세션·플래너에 넘기는 요약(원장이 확인한 대상과 내용). */
  String describe() {
    switch (scenario) {
      case CHAT:
        return "카카오톡 · 채팅방: " + target + "\n보낼 문장(그대로 입력): " + message;
      case MAP:
        return "네이버 지도 검색: " + target;
      case VIDEO:
        return "유튜브 검색: " + target;
      case ROBOT:
        return "LG ThinQ 로봇청소기: " + robot.action;
      default:
        return "외부 AI 비서에게 지시: " + message;
    }
  }

  /** 방 제목 옆 글 중 숫자만 있는 것(참여 인원). 없으면 0 — 1:1 대화는 인원이 보이지 않는다. */
  static int memberCount(List<String> besideTitle) {
    int count = 0;
    for (String text : besideTitle) {
      String t = text == null ? "" : text.trim().replaceAll("[()]", "");
      if (t.matches("\\d{1,4}")) count = Math.max(count, Integer.parseInt(t));
    }
    return count;
  }

  /** 방 제목 옆에 본인 방 표시가 있는가(「나와의 채팅」). */
  static boolean selfChat(List<String> besideTitle) {
    for (String text : besideTitle) if (text != null && SELF_MARKS.contains(text.trim())) return true;
    return false;
  }

  /**
   * 보내기 전 확인(원장 결정 12/9): ① 「나와의 채팅」(본인 방 표시) ② 제목 옆 인원 숫자가 보이는 단체방(인원 수 무관)만 보낸다.
   * 인원 숫자도 본인 방 표시도 없는 1:1 대화(상대 한 명)는 보내지 않는다.
   */
  static boolean sendableRoom(int members, boolean self) {
    return self || members >= 1;
  }

  /** 원장이 방 이름 대신 「나와의 채팅」이라고 한 경우. */
  boolean selfTarget() {
    return target.replace(" ", "").equals(SELF_ROOM.replace(" ", ""));
  }

  /** 대화 목록·검색 결과의 방 이름이 이 작업의 방인가. 「나와의 채팅」은 그 이름이 들어간 항목도 찾는다. */
  boolean roomLabel(String label) {
    if (label == null) return false;
    String t = label.trim();
    return t.equals(target) || selfTarget() && t.replace(" ", "").contains(SELF_ROOM.replace(" ", ""));
  }

  /** 열린 방의 제목이 이 작업의 방인가: 이름이 같거나, 「나와의 채팅」을 찾을 때 제목 옆에 본인 방 표시가 있을 때. */
  boolean titleMatches(String title, List<String> besideTitle) {
    return title != null && title.trim().equals(target) || selfTarget() && selfChat(besideTitle);
  }

  /** 유튜브 결과 중 고를 수 있는 영상: 검색어의 낱말(2자 이상)이 제목에 있고 광고가 아님. */
  boolean videoMatch(String label) {
    if (label == null || label.contains("광고")) return false;
    for (String word : target.split("\\s+")) if (word.length() >= 2 && label.contains(word)) return true;
    return false;
  }

  /** 카톡 방 고르기: 이름이 정확히 같은 방이 하나일 때만 그 방. 아니면 보내지 않고 후보를 보인다. */
  static final class RoomPick {
    final int index;
    final List<String> candidates;

    private RoomPick(int index, List<String> candidates) {
      this.index = index;
      this.candidates = candidates;
    }

    boolean unique() {
      return index >= 0;
    }
  }

  RoomPick pickRoom(List<String> labels) {
    int exact = -1, exactCount = 0;
    var similar = new ArrayList<String>();
    for (int i = 0; i < labels.size(); i++) {
      String label = labels.get(i) == null ? "" : labels.get(i).trim();
      if (label.isEmpty()) continue;
      if (roomLabel(label)) {
        exactCount++;
        exact = i;
      }
      if (roomLabel(label) || label.contains(target) || target.contains(label) && label.length() >= 2) {
        String shown = PhoneGuard.redact(label.length() > 40 ? label.substring(0, 40) : label);
        if (!similar.contains(shown) && similar.size() < 5) similar.add(shown);
      }
    }
    return exactCount == 1 && similar.size() <= 1
        ? new RoomPick(exact, List.of())
        : new RoomPick(-1, List.copyOf(similar));
  }

  /** 보내지 않고 끝낼 때의 안내. */
  String roomNotice(RoomPick pick) {
    return pick.candidates.isEmpty()
        ? "「" + target + "」 방을 찾지 못해 보내지 않았어요. 방 이름을 확인해 주세요."
        : "「" + target + "」과 비슷한 방이 있어 보내지 않았어요. 후보: " + String.join(", ", pick.candidates);
  }
}
