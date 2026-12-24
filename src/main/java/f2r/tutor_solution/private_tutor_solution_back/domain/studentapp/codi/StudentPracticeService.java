package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyTopics;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Item;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Phase;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Slip;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Try;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 재원생 앱 「코디와 연습」(원장 지시 2026-12-24): 단원을 고르면 한 문제씩 내고, 답을 내면 바로 채점해 까닭을 말하고 다음 문제를 정한다.
 * 문항·답·도움말은 F2R이 새로 쓰고 검산한 것이라 AI를 부르지 않는다. 연 과목은 개념 카드와 같은 설정(topic-subjects)을 따른다.
 */
@Service
public class StudentPracticeService {
  private static final String MATH = "수학";
  private static final List<String> LEVELS = List.of("", "기본", "실전", "실전", "심화", "최상위"); // 공개 오답률에 견준 네 단계

  /** 학생이 고르는 단원. againName은 틀렸거나 도움을 받은 뒤에 푸는 문제의 이름, firstName은 셋째 도움의 이름, label이 있으면 수준 대신 보인다. */
  record Group(String id, String subject, String unit, String title, String line, List<String> points, String againName, String firstName, String label) {}

  private final JdbcTemplate jdbc;
  private final StudentCodiTopics opened;
  private final Clock clock;
  private final List<Item> items;
  private final Map<String, Group> groups = new LinkedHashMap<>();

  @Autowired
  public StudentPracticeService(JdbcTemplate jdbc, StudyTopics topics, EnglishPracticeItems english, StudentCodiTopics opened) {
    this(jdbc, topics, english, opened, Clock.systemUTC());
  }

  StudentPracticeService(JdbcTemplate jdbc, StudyTopics topics, EnglishPracticeItems english, StudentCodiTopics opened, Clock clock) {
    this.jdbc = jdbc;
    this.opened = opened;
    this.clock = clock;
    var json = JsonMapper.builder().build();
    this.items = new ArrayList<>(english.items);
    english.groups.forEach(g -> groups.put(g.id(), g));
    for (var node : topics.practice()) {
      var i = json.convertValue(node, Item.class);
      items.add(new Item(i.id(), i.topic(), i.level(), i.clue(), i.concepts(), i.concept(), i.conceptHint(), i.first(), i.main(), i.again(), i.topic(), Map.of()));
      groups.computeIfAbsent(i.topic(), id -> {
        var t = topics.topic(id);
        return new Group(id, MATH, t.path("book").asString("") + " " + t.path("unit").asString(""), t.path("title").asString(""), t.path("line").asString(""),
            t.path("points").valueStream().map(p -> p.asString("")).toList(), "숫자를 바꾼 문제", "첫 줄", null);
      });
    }
  }

  /** 단원 차례와 지금까지의 상태. */
  public Map<String, Object> contents(long businessId, long studentId) {
    var progress = progress(businessId, studentId);
    var units = new LinkedHashMap<String, List<Map<String, Object>>>();
    for (var g : groups.values()) {
      if (!opened.opened(studentId, g.subject())) continue;
      units.computeIfAbsent(g.unit(), k -> new ArrayList<>())
          .add(Map.of("id", g.id(), "title", g.title(), "due", progress.due(g.id(), today()),
              "state", !progress.started(g.id()) ? "NEW" : progress.next(g.id(), today()) == null ? "DONE" : "ING"));
    }
    return Map.of("units", units.entrySet().stream().map(e -> Map.of("unit", e.getKey(), "topics", e.getValue())).toList());
  }

  /** 이 단원의 지금 문제. */
  public Map<String, Object> open(long businessId, long studentId, String topicId) {
    return view(progress(businessId, studentId), group(studentId, topicId));
  }

  /** 답을 바로 채점한다. 틀린 답이 알려진 실수이면 그 까닭을, 아니면 다시 볼 곳을 말한다. */
  public Map<String, Object> answer(long businessId, long studentId, String itemId, boolean again, int answer) {
    var progress = progress(businessId, studentId);
    var item = current(studentId, progress, itemId, again);
    var group = groups.get(item.group());
    var state = progress.state(itemId);
    var before = state.phase;
    var task = again ? item.again() : item.main();
    boolean correct = task.answer() == answer;
    save(businessId, studentId, itemId, "ANSWER", 0, answer, correct);
    if (!correct) {
      String say = task.slips().stream().filter(s -> s.answer() == answer).map(Slip::say).findFirst()
          .orElse(task.choices() != null ? "아직 아니야. 문장을 처음부터 다시 읽어 봐. 막히면 도움을 하나씩 열어도 돼."
              : "아직 아니야. 어디까지 맞았는지 한 줄씩 다시 짚어 봐. 막히면 도움을 하나씩 열어도 돼.");
      return Map.of("correct", false, "say", say);
    }
    progress.apply(new Try(itemId, "ANSWER", 0, true, today()));
    var out = new LinkedHashMap<String, Object>(Map.of("correct", true, "say", praise(group, before, progress.state(itemId)), "solution", task.solution()));
    out.put("next", view(progress, group));
    return out;
  }

  /** 개념 고르기. 맞는 개념을 알려 주지 않고, 다르면 다시 볼 곳만 말한다. */
  public Map<String, Object> concept(long businessId, long studentId, String itemId, boolean again, String concept) {
    var item = current(studentId, progress(businessId, studentId), itemId, again);
    if (item.concepts() == null || !item.concepts().contains(concept)) throw new IllegalArgumentException("보기에 있는 개념을 골라 줘.");
    boolean correct = item.concept().equals(concept);
    save(businessId, studentId, itemId, "CONCEPT", 0, null, correct);
    return Map.of("correct", correct, "say", correct ? "맞아. 그 개념으로 " + (MATH.equals(groups.get(item.group()).subject()) ? "첫 줄을 써 봐." : "골라 봐.")
        : item.conceptHints().getOrDefault(concept, item.conceptHint()));
  }

  /** 도움 1 단서, 2 개념 고르기, 3 첫 줄, 4 전체 풀이. 전체 풀이를 보면 다음 문제로 이어진다. */
  public Map<String, Object> help(long businessId, long studentId, String itemId, boolean again, int step) {
    if (step < PracticeProgress.CLUE || step > PracticeProgress.SOLUTION) throw new IllegalArgumentException("도움은 1부터 4까지야.");
    var progress = progress(businessId, studentId);
    var item = current(studentId, progress, itemId, again);
    var group = groups.get(item.group());
    if (!helps(item, again).contains(step)) throw new IllegalArgumentException("이 문제에는 없는 도움이야.");
    save(businessId, studentId, itemId, "HELP", step, null, null);
    if (step < PracticeProgress.SOLUTION) return shown(item, again, step);
    progress.apply(new Try(itemId, "HELP", step, false, today()));
    var task = again ? item.again() : item.main();
    var out = new LinkedHashMap<String, Object>(Map.of("solution", again || task.choices() != null ? task.solution() : item.first() + "\n" + task.solution(),
        "answer", task.answer(), "say", again ? "내일 한 번 더 풀어 보자." : "덮고, " + group.againName() + "를 혼자 풀어 봐."));
    out.put("next", view(progress, group));
    return out;
  }

  /** 학생 코디와 선생님이 보는 단원별 요약. 연습한 단원만. */
  public List<Map<String, Object>> summary(long businessId, long studentId) {
    var progress = progress(businessId, studentId);
    return groups.values().stream().filter(g -> progress.started(g.id())).map(g -> {
      var out = new LinkedHashMap<String, Object>(Map.of("topic", MATH.equals(g.subject()) ? g.title() : g.unit() + " " + g.title(),
          "solvedAlone", progress.solved(g.id(), true), "solvedWithHelp", progress.solved(g.id(), false), "reviewDue", progress.due(g.id(), today())));
      if (MATH.equals(g.subject())) out.put("level", LEVELS.get(progress.level(g.id())));
      return (Map<String, Object>) out;
    }).toList();
  }

  /** 이 학생에게 연습할 과목이 하나라도 열려 있는지. */
  public void requireOpen(long studentId) {
    if (groups.values().stream().map(Group::subject).distinct().noneMatch(s -> opened.opened(studentId, s))) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "아직 열지 않은 과목이야.");
  }

  private Map<String, Object> view(PracticeProgress progress, Group g) {
    var out = new LinkedHashMap<String, Object>();
    out.put("topic", Map.of("id", g.id(), "title", MATH.equals(g.subject()) ? g.title() : g.unit() + " " + g.title(), "line", g.line(), "points", g.points(),
        "passed", progress.topics(g.id(), true), "total", progress.topics(g.id(), false)));
    var item = progress.next(g.id(), today());
    if (item == null) {
      groups.values().stream().dropWhile(o -> !o.id().equals(g.id())).skip(1).filter(o -> o.subject().equals(g.subject()))
          .filter(o -> progress.next(o.id(), today()) != null).findFirst()
          .ifPresent(o -> out.put("nextTopic", Map.of("id", o.id(), "title", o.title())));
      return out;
    }
    var state = progress.state(item.id());
    var card = new LinkedHashMap<String, Object>(Map.of("id", item.id(), "level", g.label() != null ? g.label() : MATH.equals(g.subject()) ? LEVELS.get(item.level()) : item.level() == 3 ? "심화" : "기본", "again", state.again(),
        "kind", state.phase == Phase.AGAIN ? g.againName() : state.phase == Phase.REVIEW ? "다시 풀기" : "새 문제",
        "ask", (state.again() ? item.again() : item.main()).ask(), "helps", helps(item, state.again()), "firstName", g.firstName()));
    var choices = (state.again() ? item.again() : item.main()).choices();
    if (choices != null) card.put("choices", choices);
    var help = new LinkedHashMap<String, Object>();
    for (int step : helps(item, state.again())) if (step <= state.help) help.putAll(shown(item, state.again(), step));
    card.put("help", help);
    out.put("item", card);
    return out;
  }

  /** 이 문제에 있는 도움. 낱말의 뜻을 묻는 문제에서는 해석이 곧 답이라 풀이만 연다. */
  private static List<Integer> helps(Item item, boolean again) {
    if (item.clue() == null) return again ? List.of(PracticeProgress.SOLUTION) : List.of(3, PracticeProgress.SOLUTION);
    return List.of(1, 2, 3, PracticeProgress.SOLUTION);
  }

  private static Map<String, Object> shown(Item item, boolean again, int step) {
    return switch (step) {
      case 1 -> Map.of("clue", item.clue());
      case 2 -> Map.of("concepts", item.concepts());
      default -> Map.of("first", again && item.main().choices() == null ? "앞 문제는 이렇게 시작했어. " + item.first() : item.first());
    };
  }

  private static String praise(Group group, Phase before, PracticeProgress.State now) {
    if (before == Phase.MAIN) return now.phase == Phase.DONE ? "맞았어. 혼자 힘으로 풀었으니 다음 단계로 가자." : "맞았어. 이번에는 " + group.againName() + "를 혼자 풀어 보자.";
    if (before == Phase.AGAIN) return "맞았어. 이제 혼자 풀 수 있네. 내일 한 번 더 확인하자.";
    return now.phase == Phase.DONE ? "맞았어. 일주일 뒤에도 풀었으니 이 문제는 끝!" : "맞았어. 일주일 뒤에 마지막으로 확인하자.";
  }

  /** 화면이 보고 있는 문제가 지금 문제와 같은지 본다(두 번 눌러 다음 문제가 틀린 것으로 적히지 않게). */
  private Item current(long studentId, PracticeProgress progress, String itemId, boolean again) {
    var item = items.stream().filter(i -> i.id().equals(itemId)).findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "없는 문제야."));
    group(studentId, item.group());
    if (!item.equals(progress.next(item.group(), today())) || progress.state(itemId).again() != again) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 지나간 문제야. 화면을 새로 열어 줘.");
    }
    return item;
  }

  private Group group(long studentId, String id) {
    var g = groups.get(id);
    if (g == null || !opened.opened(studentId, g.subject())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "아직 연습 문제가 없는 단원이야.");
    return g;
  }

  private PracticeProgress progress(long businessId, long studentId) {
    return new PracticeProgress(items, jdbc.query("""
        SELECT item_id, kind, help_step, correct, created_at FROM student_practice_tries WHERE business_id=? AND student_id=? ORDER BY try_id
        """, (rs, n) -> new Try(rs.getString("item_id"), rs.getString("kind"), rs.getInt("help_step"), rs.getBoolean("correct"),
        day(rs.getObject("created_at", LocalDateTime.class))), businessId, studentId));
  }

  private void save(long businessId, long studentId, String itemId, String kind, int step, Integer answer, Boolean correct) {
    jdbc.update("""
        INSERT INTO student_practice_tries (business_id, student_id, item_id, kind, help_step, answer, correct, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """, businessId, studentId, itemId, kind, step, answer, correct, LocalDateTime.now(clock));
  }

  private LocalDate today() {
    return day(LocalDateTime.now(clock));
  }

  private static LocalDate day(LocalDateTime utc) {
    return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(KstTime.ZONE).toLocalDate();
  }
}
