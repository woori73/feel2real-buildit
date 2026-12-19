package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 성공 경로 레시피(원장 2026-12-18 「레시피 만들기 시작」, Hermes 스킬 방식에서 배움): 같은 일을 성공한 걸음 순서를
 * 사용법 기억({@link PhoneHowToStore}, device_key {@link #DEVICE})에 남기고, 다음에 같은 일을 하면 눈에게 참고 경로로 준다.
 * 실사용 측정: 저장공간 확인이 플레이 스토어를 돌아 51걸음·226초. 경로를 알면 몇 걸음이면 된다.
 * 입력한 글·주소·물음 답은 담지 않는다(누름·열기·넘기기·뒤로·홈·끌기만).
 */
final class PhoneRecipe {
  /** phone_howtos.device_key: 레시피 줄(사용법 기억과 같은 표, 다른 열쇠). */
  static final String DEVICE = "recipe";
  /** phone_howtos.source. */
  static final String SOURCE = "recipe";
  /** 이보다 긴 경로는 헤맨 경로라 남기지 않는다. */
  static final int MAX_STEPS = 20;
  /** phone_howtos.feature_key·question 길이. */
  static final int KEY_LIMIT = 100;
  static final int QUESTION_LIMIT = 200;

  /** 남기는 동작 줄의 머리(PhoneTaskLoop의 remember 글). 입력·주소·물음은 빠진다. */
  private static final List<String> KEPT = List.of("눌렀음: ", "앱을 열었음: ", "넘겼음: ", "뒤로 갔음", "홈 화면(바탕화면)으로 갔음",
      "길게 눌렀음: ", "끌어 옮겼음: ", "원장님이 승인한 단추를 눌렀음: ", "원장님이 보내라고 해서 눌렀음: ");
  /** 「눌렀음: 15 Copilot」의 화면 번호(화면마다 바뀜). */
  private static final Pattern NODE_NUMBER = Pattern.compile("(: )\\d+ ?");
  /** 목표 안의 레시피 이름 표시: [레시피: 이름]. */
  private static final Pattern NAMED = Pattern.compile("\\[레시피\\s*[:：]\\s*([^\\]]{1,60})\\]");
  private static final Pattern SPACES_PUNCT = Pattern.compile("[\\s\\p{Punct}「」『』·…]+");

  private PhoneRecipe() {}

  /** 같은 일을 알아보는 열쇠: 띄어쓰기·문장부호를 뺀 목표 글(100자). 카드처럼 같은 말로 시키는 일이 그대로 맞는다. */
  /** 「[레시피: 이름]」이 붙은 길들인 일인가(같은 순서를 되풀이하는 일). */
  static boolean named(String goal) {
    return goal != null && NAMED.matcher(goal).find();
  }

  static String key(String goal) {
    // 「[레시피: 블로그 시리즈 발행]」처럼 이름을 붙이면 글(제목·본문)이 달라도 같은 일로 본다(원장 2026-12-19 블로그 96편 반복 발행).
    var named = NAMED.matcher(goal == null ? "" : goal);
    if (named.find()) goal = "레시피" + named.group(1);
    String plain = SPACES_PUNCT.matcher(goal == null ? "" : goal).replaceAll("").toLowerCase(Locale.ROOT);
    return plain.length() <= KEY_LIMIT ? plain : plain.substring(0, KEY_LIMIT);
  }

  /** 한 걸음을 레시피 줄로: 「앱 「설정」, 화면 위쪽 글 「디바이스 케어」에서 → 눌렀음: 저장공간」. 남기지 않는 동작이면 null. */
  static String step(String seen, String action) {
    if (action == null || KEPT.stream().noneMatch(action::startsWith)) return null;
    String move = NODE_NUMBER.matcher(action).replaceFirst("$1").strip();
    return seen == null || seen.isBlank() ? move : seen + "에서 → " + move;
  }

  /** 지난 레시피를 쓸 만한가: 마지막에 이 경로로 실패했으면 쓰지 않는다(앱이 바뀌었을 수 있음). */
  static boolean usable(PhoneHowToStore.Row row) {
    return row != null && SOURCE.equals(row.source()) && !row.steps().isEmpty() && !Boolean.FALSE.equals(row.lastSuccess());
  }

  /** 눈에게 붙이는 참고 글. 화면이 다르면 지금 화면을 따르게 한다. */
  static String hint(PhoneHowToStore.Row row) {
    if (!usable(row)) return "";
    var lines = new StringBuilder("\n\n[지난번 같은 일을 끝낸 경로 — 참고만, 지금 화면이 다르면 지금 화면을 따를 것. 돌아가는 길로 가지 말 것]");
    for (int i = 0; i < row.steps().size(); i++) lines.append('\n').append(i + 1).append(") ").append(row.steps().get(i));
    return lines.toString();
  }

  /** 이번 경로를 새 레시피로 남길까: 끝난 일이고, 헤매지 않았고, 지난 레시피가 없거나 이번이 더 짧을 때. */
  static boolean worthSaving(List<String> path, PhoneHowToStore.Row known) {
    if (path.isEmpty() || path.size() > MAX_STEPS) return false;
    return !usable(known) || path.size() < known.steps().size();
  }

  /** 레시피 줄의 「…에서 → 」 앞(그때 화면 이름)을 떼는 표시. */
  private static final String AT = "에서 → ";
  /** describe()가 남기는 이름 길이. */
  private static final int LABEL_LIMIT = 30;

  /**
   * 레시피 다시 하기(원장 2026-12-18 「레시피 다시 하기 시작」): 레시피 한 줄을 지금 화면에서 눈 모델 없이 바로 할 동작으로 바꾼다.
   * 누르기는 같은 이름의 단추가 지금 화면에 꼭 하나 있을 때만, 앱 열기·뒤로·홈·넘기기는 그대로. 확신이 없으면 null(눈이 이어 받음).
   * 길게 누르기·끌기(자리 좌표)와 승인·보내기 누름은 다시 하지 않는다. 누른 뒤의 안전 검사는 고리가 그대로 한다.
   */
  static PhoneBrain.Move replay(String line, PhoneScreen screen) {
    if (line == null || line.isBlank()) return null;
    int at = line.lastIndexOf(AT);
    String move = (at < 0 ? line : line.substring(at + AT.length())).strip();
    if (move.equals("뒤로 갔음")) return new PhoneBrain.Move("phone_back", Map.of(), "레시피 다시 하기");
    if (move.equals("홈 화면(바탕화면)으로 갔음")) return new PhoneBrain.Move("phone_home", Map.of(), "레시피 다시 하기");
    if (move.startsWith("앱을 열었음: ")) {
      String name = move.substring("앱을 열었음: ".length()).strip();
      return name.isEmpty() ? null : new PhoneBrain.Move("phone_open_app", Map.of("name", name), "레시피 다시 하기");
    }
    if (move.startsWith("넘겼음: ")) {
      String dir = move.substring("넘겼음: ".length()).strip();
      return dir.isEmpty() ? null : new PhoneBrain.Move("phone_scroll", Map.of("dir", dir), "레시피 다시 하기");
    }
    if (move.startsWith("눌렀음: ") && screen != null) {
      String label = move.substring("눌렀음: ".length()).strip();
      if (label.isEmpty() || label.equals("(비밀번호 칸)")) return null;
      var same = screen.nodes().stream().filter(n -> n.clickable() && clip(n.label()).equals(label)).toList();
      return same.size() == 1 ? new PhoneBrain.Move("phone_tap", Map.of("node", same.get(0).n()), "레시피 다시 하기") : null;
    }
    return null;
  }

  private static String clip(String text) {
    String flat = text == null ? "" : text.strip();
    return flat.length() > LABEL_LIMIT ? flat.substring(0, LABEL_LIMIT) : flat;
  }
}
