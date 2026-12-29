package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyTopics;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Item;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Phase;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Slip;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Try;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.MemberStudents;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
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
  record Group(String id, String subject, String unit, String title, String line, List<String> points, String againName, String firstName, String label) {
    /** 단계별 힌트 묶음에는 셋째 도움의 이름이 없다(힌트마다 이름이 있다). */
    boolean hinted() {
      return firstName == null;
    }
  }

  private static final List<String> HINT_LEVELS = List.of("", "기본", "실전", "심화");

  private final JdbcTemplate jdbc;
  private final StudentCodiTopics opened;
  private final Clock clock;
  private final StepHintItems hints;
  private final Bank base;
  private volatile Hinted hinted;

  /** 한 사람이 볼 수 있는 단원과 문항. */
  private record Bank(Map<String, Group> groups, List<Item> items) {}

  private record Hinted(StepHintItems.Bundle bundle, Bank bank) {}

  @Autowired
  public StudentPracticeService(JdbcTemplate jdbc, StudyTopics topics, EnglishPracticeItems english, StudentCodiTopics opened, StepHintItems hints) {
    this(jdbc, topics, english, opened, hints, Clock.systemUTC());
  }

  StudentPracticeService(JdbcTemplate jdbc, StudyTopics topics, EnglishPracticeItems english, StudentCodiTopics opened, StepHintItems hints, Clock clock) {
    this.jdbc = jdbc;
    this.opened = opened;
    this.clock = clock;
    var json = JsonMapper.builder().build();
    this.hints = hints;
    var items = new ArrayList<>(english.items);
    var groups = new LinkedHashMap<String, Group>();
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
    this.base = new Bank(groups, items);
  }

  /** 단계별 힌트 묶음은 열기 전까지 시험 학생에게만 있다. 목록·문제·보내기·미리 보기·요약이 모두 이 묶음에서만 찾는다. */
  private Bank bank(boolean tester) {
    if (!tester && !hints.open()) return base;
    var bundle = hints.bundle();
    if (bundle.items().isEmpty()) return base;
    var now = hinted;
    if (now == null || now.bundle() != bundle) {
      var groups = new LinkedHashMap<>(base.groups());
      bundle.groups().forEach(g -> groups.put(g.id(), g));
      var items = new ArrayList<>(base.items());
      items.addAll(bundle.items());
      hinted = now = new Hinted(bundle, new Bank(groups, items));
    }
    return now.bank();
  }

  /** 단원 차례와 지금까지의 상태. */
  public Map<String, Object> contents(long businessId, long studentId) {
    var progress = progress(businessId, studentId);
    var units = new LinkedHashMap<String, List<Map<String, Object>>>();
    for (var g : open(businessId, studentId)) {
      units.computeIfAbsent(g.unit(), k -> new ArrayList<>())
          .add(Map.of("id", g.id(), "title", g.title(), "due", progress.due(g.id(), today()),
              "state", !progress.started(g.id()) ? "NEW" : progress.next(g.id(), today()) == null ? "DONE" : "ING"));
    }
    return Map.of("units", units.entrySet().stream().map(e -> Map.of("unit", e.getKey(), "topics", e.getValue())).toList());
  }

  /** 이 단원의 지금 문제. */
  public Map<String, Object> open(long businessId, long studentId, String topicId) {
    return view(progress(businessId, studentId), group(businessId, studentId, topicId), businessId, studentId);
  }

  /** 답을 바로 채점한다. 틀린 답이 알려진 실수이면 그 까닭을, 아니면 다시 볼 곳을 말한다. */
  public Map<String, Object> answer(long businessId, long studentId, String itemId, boolean again, int answer) {
    var progress = progress(businessId, studentId);
    var item = current(businessId, studentId, progress, itemId, again);
    var group = group(businessId, studentId, item.group());
    var state = progress.state(itemId);
    var before = state.phase;
    var task = again ? item.again() : item.main();
    boolean correct = task.answer() == answer;
    save(businessId, studentId, itemId, "ANSWER", 0, answer, correct);
    if (!correct) {
      String known = task.slips().stream().filter(s -> s.answer() == answer).map(Slip::say).findFirst().orElse(null);
      String say = known != null ? (item.hinted() ? "[[이 답이 나온 까닭을 같이 볼까?]]\n" + known : known)
          : item.hinted() ? "아직 아니야. 문제를 처음부터 다시 읽어 봐." : (task.choices() != null ? "아직 아니야. 문장을 처음부터 다시 읽어 봐. 막히면 도움을 하나씩 열어도 돼."
              : "아직 아니야. 어디까지 맞았는지 한 줄씩 다시 짚어 봐. 막히면 도움을 하나씩 열어도 돼.");
      return Map.of("correct", false, "say", say);
    }
    progress.apply(new Try(itemId, "ANSWER", 0, true, today()));
    var out = new LinkedHashMap<String, Object>(Map.of("correct", true, "say", praise(group, before, progress.state(itemId)), "solution", task.solution()));
    if (task.steps() != null) out.put("steps", task.steps());
    out.put("next", view(progress, group, businessId, studentId));
    return out;
  }

  /** 개념 고르기. 맞는 개념을 알려 주지 않고, 다르면 다시 볼 곳만 말한다. */
  public Map<String, Object> concept(long businessId, long studentId, String itemId, boolean again, String concept) {
    var item = current(businessId, studentId, progress(businessId, studentId), itemId, again);
    if (item.concepts() == null || !item.concepts().contains(concept)) throw new IllegalArgumentException("보기에 있는 개념을 골라 줘.");
    boolean correct = item.concept().equals(concept);
    save(businessId, studentId, itemId, "CONCEPT", 0, null, correct);
    return Map.of("correct", correct, "say", correct ? "맞아. 그 개념으로 " + (MATH.equals(base.groups().get(item.group()).subject()) ? "첫 줄을 써 봐." : "골라 봐.")
        : item.conceptHints().getOrDefault(concept, item.conceptHint()));
  }

  /** 도움 1 단서, 2 개념 고르기, 3 첫 줄, 4 전체 풀이. 전체 풀이를 보면 다음 문제로 이어진다. */
  public Map<String, Object> help(long businessId, long studentId, String itemId, boolean again, int step) {
    if (step < PracticeProgress.CLUE || step > PracticeProgress.SOLUTION) throw new IllegalArgumentException("도움은 1부터 4까지야.");
    var progress = progress(businessId, studentId);
    var item = current(businessId, studentId, progress, itemId, again);
    var group = group(businessId, studentId, item.group());
    if (!helps(item, again).contains(step)) throw new IllegalArgumentException("이 문제에는 없는 도움이야.");
    save(businessId, studentId, itemId, "HELP", step, null, null);
    if (step < PracticeProgress.SOLUTION) return item.hinted() ? Map.of("hints", hints(item, step)) : shown(item, again, step);
    progress.apply(new Try(itemId, "HELP", step, false, today()));
    var task = again ? item.again() : item.main();
    var out = new LinkedHashMap<String, Object>(Map.of("solution", again || task.choices() != null ? task.solution() : item.first() + "\n" + task.solution(),
        "answer", task.answer(), "say", again || item.single() ? "내일 한 번 더 풀어 보자." : "덮고, " + group.againName() + "를 혼자 풀어 봐."));
    if (task.steps() != null) out.put("steps", task.steps());
    out.put("next", view(progress, group, businessId, studentId));
    return out;
  }

  /** 보낼 수 있는 묶음(과목 차례대로)과 이미 받은 학생. */
  public List<Map<String, Object>> units(long businessId) {
    var bank = bank(false);
    var sent = new HashMap<String, List<Long>>();
    jdbc.query("SELECT unit, student_id FROM student_practice_opens WHERE business_id=? ORDER BY student_id",
        (org.springframework.jdbc.core.RowCallbackHandler) rs -> sent.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(rs.getLong(2)), businessId);
    var units = new LinkedHashMap<String, List<Group>>();
    bank.groups().values().forEach(g -> units.computeIfAbsent(g.unit(), k -> new ArrayList<>()).add(g));
    return units.entrySet().stream().map(e -> {
      var ids = e.getValue().stream().map(Group::id).toList();
      return Map.<String, Object>of("unit", e.getKey(), "subject", e.getValue().getFirst().subject(), "questions",
          bank.items().stream().filter(i -> ids.contains(i.group())).mapToLong(i -> i.single() ? 1 : 2).sum(),
          "topics", e.getValue().stream().map(g -> Map.of("id", g.id(), "title", g.title())).toList(), "studentIds", sent.getOrDefault(e.getKey(), List.of()));
    }).toList();
  }

  /** 보내기 전에 선생님이 보는 문제와 답. */
  public List<Map<String, Object>> preview(String topicId) {
    var bank = bank(false);
    var g = bank.groups().get(topicId);
    if (g == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "없는 단원입니다.");
    return bank.items().stream().filter(i -> i.group().equals(topicId)).flatMap(i -> java.util.stream.Stream.of(i.main(), i.again()).filter(java.util.Objects::nonNull).map(t -> {
      var out = new LinkedHashMap<String, Object>(Map.of("level", level(g, i), "ask", t.ask(), "answer", t.answer(), "solution", t.solution()));
      if (t.choices() != null) out.put("choices", t.choices());
      if (i.hinted()) {
        sheet(out, t);
        out.put("math", true); // 보기에도 수식이 있다
      }
      return (Map<String, Object>) out;
    })).toList();
  }

  /** 묶음을 보내거나 거둔다. 거두어도 푼 기록은 남는다. 학생이 이 학원의 재원생인지는 호출한 쪽이 확인한다. */
  @org.springframework.transaction.annotation.Transactional
  public void send(long businessId, String unit, List<Long> add, List<Long> remove, long by) {
    if (bank(false).groups().values().stream().noneMatch(g -> g.unit().equals(unit))) throw new IllegalArgumentException("보낼 문제 묶음을 골라 주세요.");
    for (Long id : add) jdbc.update("INSERT IGNORE INTO student_practice_opens (business_id, student_id, unit, opened_by, opened_at) VALUES (?, ?, ?, ?, ?)",
        businessId, id, unit, by, LocalDateTime.now(clock));
    for (Long id : remove) jdbc.update("DELETE FROM student_practice_opens WHERE business_id=? AND student_id=? AND unit=?", businessId, id, unit);
  }

  /** 학생 코디와 선생님이 보는 단원별 요약. 연습한 단원만. */
  public List<Map<String, Object>> summary(long businessId, long studentId) {
    var progress = progress(businessId, studentId);
    return bank(opened.tester(studentId)).groups().values().stream().filter(g -> progress.started(g.id())).map(g -> {
      var out = new LinkedHashMap<String, Object>(Map.of("topic", MATH.equals(g.subject()) && !g.hinted() ? g.title() : g.unit() + " " + g.title(),
          "solvedAlone", progress.solved(g.id(), true), "solvedWithHelp", progress.solved(g.id(), false), "reviewDue", progress.due(g.id(), today())));
      if (g.hinted()) out.put("level", HINT_LEVELS.get(Math.min(3, progress.level(g.id()))));
      else if (MATH.equals(g.subject())) out.put("level", LEVELS.get(progress.level(g.id())));
      return (Map<String, Object>) out;
    }).toList();
  }

  /** 이 학생에게 보낸 단원이 하나라도 있는지. */
  public void requireOpen(long businessId, long studentId) {
    if (open(businessId, studentId).isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "아직 열지 않은 과목이야.");
  }

  private Map<String, Object> view(PracticeProgress progress, Group g, long businessId, long studentId) {
    var out = new LinkedHashMap<String, Object>();
    out.put("topic", Map.of("id", g.id(), "title", MATH.equals(g.subject()) || g.hinted() ? g.title() : g.unit() + " " + g.title(), "line", g.line(), "points", g.points(),
        "passed", progress.topics(g.id(), true), "total", progress.topics(g.id(), false)));
    var item = progress.next(g.id(), today());
    if (g.hinted()) out.put("topic", hintTopic(progress, g, item));
    if (item == null) {
      open(businessId, studentId).stream().dropWhile(o -> !o.id().equals(g.id())).skip(1).filter(o -> o.subject().equals(g.subject()) && o.hinted() == g.hinted())
          .filter(o -> progress.next(o.id(), today()) != null).findFirst()
          .ifPresent(o -> out.put("nextTopic", Map.of("id", o.id(), "title", o.title())));
      return out;
    }
    var state = progress.state(item.id());
    var card = new LinkedHashMap<String, Object>(Map.of("id", item.id(), "level", level(g, item), "again", state.again(),
        "kind", state.phase == Phase.AGAIN ? g.againName() : state.phase == Phase.REVIEW ? "다시 풀기" : "새 문제",
        "ask", (state.again() ? item.again() : item.main()).ask(), "helps", helps(item, state.again())));
    if (!g.hinted()) card.put("firstName", g.firstName());
    var choices = (state.again() ? item.again() : item.main()).choices();
    if (choices != null) card.put("choices", choices);
    var help = new LinkedHashMap<String, Object>();
    if (item.hinted()) {
      sheet(card, state.again() ? item.again() : item.main());
      if (!state.again()) help.put("hints", hints(item, state.help));
    } else {
      for (int step : helps(item, state.again())) if (step <= state.help) help.putAll(shown(item, state.again(), step));
    }
    card.put("help", help);
    out.put("item", card);
    return out;
  }

  /** 단계별 힌트는 지금 몇 번째 문제인지와, 지금 수준에서 풀게 될 문제 수를 보인다. */
  private static Map<String, Object> hintTopic(PracticeProgress progress, Group g, Item item) {
    long passed = progress.passed(g.id());
    boolean fresh = item != null && progress.state(item.id()).phase == Phase.MAIN;
    return Map.of("id", g.id(), "unit", g.unit(), "title", g.title(), "line", g.line(), "points", g.points(),
        "passed", fresh ? passed + 1 : passed, "total", passed + progress.ahead(g.id()));
  }

  private static void sheet(Map<String, Object> out, PracticeProgress.Task task) {
    if (task.figure() != null) out.put("figure", task.figure());
    if (task.view() != null) out.put("view", task.view());
  }

  /** 이미 연 힌트까지만. */
  private static List<PracticeProgress.Hint> hints(Item item, int step) {
    return item.hints().subList(0, Math.min(step, item.hints().size()));
  }

  private static String level(Group g, Item item) {
    if (g.hinted()) return HINT_LEVELS.get(item.level());
    if (g.label() != null) return g.label();
    if (MATH.equals(g.subject())) return LEVELS.get(item.level());
    return item.level() == 3 ? "심화" : item.concepts() == null ? "실전" : "기본"; // 지문형은 실전부터
  }

  /** 이 문제에 있는 도움. 낱말의 뜻을 묻는 문제에서는 해석이 곧 답이라 풀이만 연다. */
  private static List<Integer> helps(Item item, boolean again) {
    if (item.hinted()) return again ? List.of(PracticeProgress.SOLUTION)
        : java.util.stream.Stream.concat(java.util.stream.IntStream.rangeClosed(1, item.hints().size()).boxed(), java.util.stream.Stream.of(PracticeProgress.SOLUTION)).toList();
    if (item.concepts() == null && item.clue() != null) return List.of(1, PracticeProgress.SOLUTION); // 지문형
    if (item.clue() == null) return again ? List.of(PracticeProgress.SOLUTION) : List.of(3, PracticeProgress.SOLUTION);
    return List.of(1, 2, 3, PracticeProgress.SOLUTION);
  }

  private static Map<String, Object> shown(Item item, boolean again, int step) {
    return switch (step) {
      case 1 -> Map.of("clue", again && item.concepts() == null ? item.first() : item.clue());
      case 2 -> Map.of("concepts", item.concepts());
      default -> Map.of("first", again && item.main().choices() == null ? "앞 문제는 이렇게 시작했어. " + item.first() : item.first());
    };
  }

  private static String praise(Group group, Phase before, PracticeProgress.State now) {
    if (group.hinted() && before == Phase.MAIN) return now.phase == Phase.DONE ? "[[맞았어. 혼자 힘으로 풀었네.]]\n다음 문제로 가자."
        : now.phase == Phase.AGAIN ? "[[맞았어. 끝까지 풀었네.]]\n이번에는 같은 단원의 다른 문제를 힌트 없이 풀어 봐." : "[[맞았어. 끝까지 풀었네.]]\n내일 한 번 더 풀어 보자.";
    if (before == Phase.MAIN) return now.phase == Phase.DONE ? "맞았어. 혼자 힘으로 풀었으니 다음 단계로 가자." : "맞았어. 이번에는 " + group.againName() + "를 혼자 풀어 보자.";
    if (before == Phase.AGAIN) return "맞았어. 이제 혼자 풀 수 있네. 내일 한 번 더 확인하자.";
    return now.phase == Phase.DONE ? "맞았어. 일주일 뒤에도 풀었으니 이 문제는 끝!" : "맞았어. 일주일 뒤에 마지막으로 확인하자.";
  }

  /** 화면이 보고 있는 문제가 지금 문제와 같은지 본다(두 번 눌러 다음 문제가 틀린 것으로 적히지 않게). */
  private Item current(long businessId, long studentId, PracticeProgress progress, String itemId, boolean again) {
    var item = bank(opened.tester(studentId)).items().stream().filter(i -> i.id().equals(itemId)).findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "없는 문제야."));
    group(businessId, studentId, item.group());
    if (!item.equals(progress.next(item.group(), today())) || progress.state(itemId).again() != again) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 지나간 문제야. 화면을 새로 열어 줘.");
    }
    return item;
  }

  /** 선생님이 이 학생에게 보낸 묶음의 단원들(원장 지시 2026-12-24: 무엇을 보낼지는 가르치는 사람이 정한다). 설정으로 연 과목과 시험 학생은 그대로. */
  private List<Group> open(long businessId, long studentId) {
    var groups = bank(opened.tester(studentId)).groups();
    if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM easy_businesses WHERE business_id=? AND code=?)", Boolean.class,
        businessId, MemberStudents.BUSINESS_CODE)) || Boolean.TRUE.equals(jdbc.queryForObject(
        "SELECT EXISTS(SELECT 1 FROM academy_student_links WHERE business_id=? AND student_id=? AND status='ACTIVE')", Boolean.class,
        businessId, studentId))) return List.copyOf(groups.values()); // 회원 학생은 모두 연다. 학원에 연결돼도 줄이지 않는다
    var units = jdbc.queryForList("SELECT unit FROM student_practice_opens WHERE business_id=? AND student_id=?", String.class, businessId, studentId);
    return groups.values().stream().filter(g -> units.contains(g.unit()) || opened.opened(studentId, g.subject())).toList();
  }

  private Group group(long businessId, long studentId, String id) {
    var g = open(businessId, studentId).stream().filter(o -> o.id().equals(id)).findFirst().orElse(null);
    if (g == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "아직 연습 문제가 없는 단원이야.");
    return g;
  }

  private PracticeProgress progress(long businessId, long studentId) {
    return new PracticeProgress(bank(opened.tester(studentId)).items(), jdbc.query("""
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
