package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.DirectStep;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.TapTarget;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/**
 * 외부 비서가 정한 여러 동작을 한 번에 받아 차례로 한 동작씩 실행한다(원장 2026-12-22 「빠르게 옮겨 다니게」).
 * 판단은 하지 않는다: 단추는 비서가 적은 이름으로만 찾고, 없거나 여럿이거나 예상과 다르면 그 자리에서 멈춘다.
 * 전송 단추는 묶음에서 누르지 않는다. 결제·송금·삭제 제한은 한 동작 경로와 같다.
 */
final class CodiPhoneBatch {
  static final int MAX_STEPS = 6;
  private static final int LOOKS = 5;
  private static final int NOTES_MAX = 6;
  private static final int NOTE_NAME = 40;
  private static final int TYPE_LIMIT = 1_000;
  private static final Duration BUDGET = Duration.ofSeconds(40);
  private static final Duration NOTE_KEPT = Duration.ofMinutes(10);
  private static final Set<String> DONE = Set.of("TAPPED", "ACTED");
  /** 글을 넣지 않고 돌아온 결과. */
  private static final Set<String> NOT_TYPED = Set.of("STALE", "keyboard_not_open", "no_focused_input", "node_required");
  private static final Pattern NOTE_REF = Pattern.compile("\\{\\{([^{}]{1,40})}}");
  private static final Pattern LINE_MARK = Pattern.compile("^\\[(?:버튼|입력칸)]\\s*");

  record Step(String action, String label, String value) {}

  record Outcome(DirectStep last, List<Map<String, Object>> steps, String stopped) {}

  private record Note(String text, Instant until) {}

  /** 한 동작을 실제로 실행하는 쪽. 원장 길과 회원 길이 같은 묶음 규칙을 쓴다. */
  interface Hand {
    DirectStep directStep(long owner, String grant, String screenId, Integer node, String action, String value, boolean picture);
  }

  private final Hand phone;
  private final Clock clock;
  private final Runnable pause;
  private final Map<String, Map<String, Note>> notes = new ConcurrentHashMap<>();

  CodiPhoneBatch(PhoneTaskRunner phone, Clock clock, Runnable pause) {
    this(phone::directStep, clock, pause);
  }

  CodiPhoneBatch(Hand phone, Clock clock, Runnable pause) {
    this.phone = phone;
    this.clock = clock;
    this.pause = pause;
  }

  /** 잘못된 묶음이면 null. 하나라도 어긋나면 아무 동작도 하지 않는다. */
  static List<Step> parse(JsonNode args) {
    var raw = args.path("steps");
    if (!raw.isArray() || raw.isEmpty() || raw.size() > MAX_STEPS) return null;
    var steps = new ArrayList<Step>();
    for (var item : raw) {
      if (!item.isObject() || !item.path("action").isString()
          || (item.has("label") && !item.path("label").isString())
          || (item.has("value") && !item.path("value").isString())) return null;
      String label = item.path("label").asText("").strip();
      String value = item.path("value").asText("").strip();
      String action = item.path("action").asText();
      if (label.length() > 200) return null;
      boolean valid = switch (action) {
        case "tap" -> !label.isEmpty() && value.isEmpty();
        case "type" -> !value.isEmpty() && value.length() <= TYPE_LIMIT
            && McpRedaction.withoutCredentials(value).equals(value);
        case "note" -> !label.isEmpty() && !value.isEmpty() && value.length() <= NOTE_NAME
            && !value.contains("{") && !value.contains("}");
        case "back", "home" -> label.isEmpty() && value.isEmpty();
        case "scroll" -> label.isEmpty() && Set.of("up", "down", "left", "right").contains(value);
        case "open_app" -> label.isEmpty() && !value.isEmpty() && value.length() <= 100;
        case "open_link" -> label.isEmpty() && value.length() <= 1_000 && CodiAgentMcp.validDirectLink(value);
        default -> false;
      };
      if (!valid) return null;
      steps.add(new Step(action, label, value));
    }
    return steps;
  }

  Outcome run(long owner, String grant, List<Step> steps) {
    var until = clock.instant().plus(BUDGET);
    var done = new ArrayList<Map<String, Object>>();
    var now = look(owner, grant);
    // 바로 앞 동작이 화면을 옮겼을 때만 기다리는 동안 다른 화면을 받아들인다. 그 밖에 화면이 바뀌면 사용자가 옮긴 것으로 보고 멈춘다.
    boolean moving = false;
    String typedText = null; // 바로 앞 동작에서 검색칸에 넣은 글
    for (var step : steps) {
      String searching = typedText;
      typedText = null;
      var before = now;
      if (now.screenId() == null) return new Outcome(now, done, now.outcome());
      if (!clock.instant().isBefore(until)) return new Outcome(now, done, "TIME_LIMIT");
      String stopped;
      boolean moved = Set.of("open_app", "open_link", "back", "home").contains(step.action());
      if ("note".equals(step.action())) {
        now = await(owner, grant, now, moving, searching, screen -> !lines(screen, step.label()).isEmpty());
        if (now.screenId() != null && !moving && !stays(before, now, searching)) return stop(now, done, step, "SCREEN_CHANGED");
        stopped = keep(owner, grant, now, step);
      } else {
        String value = step.value();
        if ("type".equals(step.action())) {
          value = filled(owner, grant, value);
          if (value == null) return stop(now, done, step, "NOTE_MISSING");
          if (value.length() > TYPE_LIMIT) return stop(now, done, step, "TEXT_TOO_LONG");
        }
        Integer node = null;
        boolean field = false;
        if (!step.label().isEmpty()) {
          now = await(owner, grant, now, moving, searching, screen -> !find(screen, step.label()).isEmpty());
          if (now.screenId() != null && !moving && !stays(before, now, searching)) return stop(now, done, step, "SCREEN_CHANGED");
          var found = find(now, step.label());
          if (found.isEmpty()) return stop(now, done, step, "LABEL_NOT_FOUND");
          if (found.size() > 1) return stop(now, done, step, "LABEL_NOT_UNIQUE");
          if (found.getFirst().send()) return stop(now, done, step, "SEND_SEPARATELY");
          node = found.getFirst().node();
          field = found.getFirst().editable();
        }
        if (now.screenId() == null) return stop(now, done, step, now.outcome());
        var pressed = now;
        String app = now.screen().packageName();
        String title = now.screen().title();
        boolean typing = "type".equals(step.action());
        boolean byCursor = typing && node == null;
        if (byCursor) node = cursorField(now);
        now = phone.directStep(owner, grant, now.screenId(), node, step.action(), value, false);
        // 칸을 누른 직후에는 키보드가 덜 올라와 거절된다(아직 글을 넣지 않음). 같은 앱·같은 제목일 때만 기다렸다 다시 넣는다.
        for (int i = 1; typing && NOT_TYPED.contains(now.outcome()) && i < LOOKS; i++) {
          pause.run();
          if (now.screenId() == null) now = look(owner, grant);
          if (now.screenId() == null || !app.equals(now.screen().packageName()) || !title.equals(now.screen().title())) break;
          if (byCursor) node = cursorField(now);
          else if (node != null) {
            var again = find(now, step.label());
            if (again.size() != 1 || !again.getFirst().editable()) break;
            node = again.getFirst().node();
          }
          now = phone.directStep(owner, grant, now.screenId(), node, step.action(), value, false);
        }
        stopped = DONE.contains(now.outcome()) ? null : now.outcome();
        if ("READY".equals(stopped)) stopped = "STALE"; // 다시 읽기만 하고 멈춤: 실행하지 않았다
        // 눌렀는데 화면이 그대로면 듣지 않은 것일 수 있다(2026-12-22 계산기 C가 듣지 않아 틀린 답). 「했다」고 하지 않고 비서가 보게 멈춘다.
        if (stopped == null && "tap".equals(step.action()) && !field) {
          var tapped = pressed;
          now = await(owner, grant, now, true, null, screen -> !unchanged(tapped, screen));
          if (now.screenId() == null) stopped = now.outcome();
          else if (unchanged(tapped, now)) stopped = "NO_CHANGE";
        }
        if (stopped == null && typing) {
          String typed = value;
          now = await(owner, grant, now, true, null, screen -> shows(screen, app, typed));
          if (!shows(now, app, typed)) stopped = "TEXT_NOT_SHOWN";
          else if (now.targets().stream().noneMatch(TapTarget::send)) typedText = typed;
        }
        // 칸을 누르거나 글을 넣는 사이 앱·제목이 달라졌으면 다른 방일 수 있다. 남은 동작은 비서가 화면을 보고 정한다.
        // 검색칸은 글을 넣으면 추천 목록이 떠 제목이 바뀐다(2026-12-22 네이버·네이버지도). 전송 단추가 없고 넣은 글이 칸에 있으면 이어 간다.
        if (stopped == null && typedText == null && (typing || field) && done.size() + 1 < steps.size()
            && !(app.equals(now.screen().packageName()) && title.equals(now.screen().title()))) {
          done.add(report(step, "DONE"));
          return new Outcome(now, done, "SCREEN_CHANGED");
        }
        moved |= "tap".equals(step.action()) && !field;
      }
      if (stopped != null) return stop(now, done, step, stopped);
      done.add(report(step, "DONE"));
      moving = moved;
    }
    return new Outcome(now, done, null);
  }

  /** 입력칸이 여럿이면 커서가 있는 하나의 번호(2026-12-22 카카오톡 검색 화면). 하나뿐이거나 커서가 분명하지 않으면 null. */
  private static Integer cursorField(DirectStep now) {
    var fields = now.targets().stream().filter(TapTarget::editable).toList();
    var focused = fields.stream().filter(TapTarget::focused).toList();
    return fields.size() > 1 && focused.size() == 1 ? focused.getFirst().node() : null;
  }

  private static Outcome stop(DirectStep now, List<Map<String, Object>> done, Step step, String reason) {
    // 화면을 못 읽게 됐으면(공유 멈춤 등) 그 이유를 그대로 알린다.
    if (now.screenId() == null && !DONE.contains(now.outcome())) reason = now.outcome();
    done.add(report(step, reason));
    return new Outcome(now, done, reason);
  }

  private static Map<String, Object> report(Step step, String outcome) {
    var out = new LinkedHashMap<String, Object>();
    out.put("action", step.action());
    if (!step.label().isEmpty()) out.put("label", step.label());
    out.put("outcome", outcome);
    return out;
  }

  private DirectStep look(long owner, String grant) {
    return phone.directStep(owner, grant, null, null, "screen", "", false);
  }

  /** 글과 단추가 모두 그대로인가. 번호만 바뀐 것은 바뀐 것으로 보지 않는다. */
  private static boolean unchanged(DirectStep before, DirectStep now) {
    return samePlace(before, now) && before.screen().lines().equals(now.screen().lines()) && looks(before).equals(looks(now));
  }

  private static List<List<Object>> looks(DirectStep screen) {
    return screen.targets().stream().map(t -> List.<Object>of(t.label(), t.editable(), t.focused(), t.send())).toList();
  }

  private static boolean samePlace(DirectStep before, DirectStep now) {
    return before.screen().packageName().equals(now.screen().packageName())
        && before.screen().title().equals(now.screen().title());
  }

  /** 같은 화면이거나, 넣은 글이 그대로 있는 검색 화면인가(추천 목록만 바뀜). 전송 단추가 생겼으면 대화방이라 아니다. */
  private static boolean stays(DirectStep before, DirectStep now, String searching) {
    return samePlace(before, now) || searching != null && shows(now, before.screen().packageName(), searching)
        && now.targets().stream().noneMatch(TapTarget::send);
  }

  /** 앱이 열리거나 화면이 바뀌는 동안 찾는 것이 보일 때까지 몇 번 다시 읽는다. */
  private DirectStep await(long owner, String grant, DirectStep now, boolean moving, String searching,
      java.util.function.Predicate<DirectStep> seen) {
    var first = now;
    for (int i = 1; i < LOOKS && now.screenId() != null && !seen.test(now) && (moving || stays(first, now, searching)); i++) {
      pause.run();
      now = look(owner, grant);
    }
    return now;
  }

  /** 이름이 똑같은 요소만(띄어쓰기·대소문자 무시). 「김민수」로 「김민수 학부모」 방을 누르지 않는다. */
  static List<TapTarget> find(DirectStep screen, String label) {
    String want = plain(label);
    return screen.targets().stream().filter(t -> plain(t.label()).equals(want)).toList();
  }

  private static List<String> lines(DirectStep screen, String label) {
    String want = plain(label);
    return screen.screen().lines().stream().filter(line -> !line.contains("(비밀번호 칸)"))
        .map(line -> LINE_MARK.matcher(line).replaceFirst("").strip()).distinct()
        .filter(line -> plain(line).contains(want)).toList();
  }

  private String keep(long owner, String grant, DirectStep screen, Step step) {
    var found = lines(screen, step.label());
    if (found.isEmpty()) return "LABEL_NOT_FOUND";
    if (found.size() > 1) return "LABEL_NOT_UNIQUE";
    String text = found.getFirst();
    if (text.length() > TYPE_LIMIT) return "TEXT_TOO_LONG";
    if (!McpRedaction.withoutCredentials(text).equals(text)) return "HUMAN_REQUIRED";
    var now = clock.instant();
    notes.values().forEach(kept -> kept.values().removeIf(note -> !note.until().isAfter(now)));
    notes.values().removeIf(Map::isEmpty);
    var mine = notes.computeIfAbsent(owner + ":" + grant, key -> new ConcurrentHashMap<>());
    if (!mine.containsKey(step.value()) && mine.size() >= NOTES_MAX) return "NOTES_FULL";
    mine.put(step.value(), new Note(text, now.plus(NOTE_KEPT)));
    return null;
  }

  /** 「{{이름}}」을 메모 글로 바꾼다. 없는 메모면 null(빈 글을 넣지 않는다). */
  private String filled(long owner, String grant, String value) {
    var mine = notes.getOrDefault(owner + ":" + grant, Map.of());
    var match = NOTE_REF.matcher(value);
    var out = new StringBuilder();
    while (match.find()) {
      var note = mine.get(match.group(1).strip());
      if (note == null || !note.until().isAfter(clock.instant())) return null;
      match.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(note.text()));
    }
    return match.appendTail(out).toString();
  }

  /** 같은 앱의 입력칸 안에 넣은 글이 보이는가. 대화방에 이미 있던 같은 글은 치지 않는다. */
  private static boolean shows(DirectStep screen, String app, String text) {
    String want = plain(text);
    var fields = screen.targets().stream().filter(TapTarget::editable).toList();
    boolean cursor = fields.stream().anyMatch(TapTarget::focused);
    return app.equals(screen.screen().packageName())
        && fields.stream().anyMatch(t -> (t.focused() || !cursor) && plain(t.label()).contains(want));
  }

  private static String plain(String text) {
    return text == null ? "" : text.replaceAll("[\\s\\u200b]+", "").toLowerCase(java.util.Locale.ROOT);
  }
}
