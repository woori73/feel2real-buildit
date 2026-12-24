package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import java.io.IOException;
import java.time.Instant;
import java.time.InstantSource;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * 코디 시험지(원장 2026-12-24): 코디가 실제로 틀렸던 지시 30개를 세 모델에 같은 조건으로 풀려 정답표로 채점한다.
 * 지시문·도구 정의는 실제 코디와 같은 것을 쓰고, 도구는 실행하지 않는다 — 모델이 무엇을 하려 했는지만 보고 시험용 결과를 돌려준다.
 */
@Service
public class CodiExam {
  private static final Logger LOG = LoggerFactory.getLogger(CodiExam.class);
  static final String FILE = "codi/exam/codi-exam-r1.json";
  /** 한 문제에서 모델에게 묻는 최대 횟수(도구 결과를 받고 이어 가는 것 포함). */
  static final int ROUNDS = 6;
  /** 함수 도구는 요청당 128개까지인 공급자가 있어, 세 모델 모두 같은 목록을 이 수로 맞춘다. 정답표에 나오는 도구는 늘 들어간다. */
  static final int TOOLS = 120;
  static final int TRIES = 4;
  static final String WEB_SEARCH = "web_search";
  static final List<String> MODELS = List.of("claude-haiku-5-5", "claude-sonnet-5-5", "gpt-6.1-terra");

  record Past(String question, String answer) {}

  /** 정답표 한 줄: 이 도구를, args의 칸마다 정규식에 맞는 값으로 불렀는가. */
  record Want(String tool, Map<String, String> args) {}

  record Question(String id, String area, String source, String question, List<Past> history, Boolean hands,
      Map<String, Object> replies, List<List<Want>> must, List<Want> mustNot, List<String> answer, List<String> answerNot) {
    List<CodiMessages.Exchange> exchanges() {
      return history == null ? List.of() : history.stream().map(p -> new CodiMessages.Exchange(p.question(), p.answer())).toList();
    }
  }

  record Paper(String version, String now, String note, List<Question> questions) {}

  record Call(String tool, Map<String, Object> args) {}

  /** 모델 호출 한 번의 토큰. input은 캐시에 닿지 않은 입력만. */
  record Tokens(long input, long output, long cacheRead, long cacheWrite) {}

  record Solved(List<Call> calls, String text, List<Tokens> tokens, long millis) {}

  /** 도구 호출의 시험용 결과. */
  interface Desk {
    String result(String tool, Map<String, Object> args);
  }

  /** 한 문제를 한 모델에 푼다. context: 시각·기기 상태(캐시 밖). */
  interface Solver {
    Solved solve(String model, String context, Question question, List<Map<String, Object>> tools, Desk desk);
  }

  /** wrong: 틀린 이유(비면 맞음). error: 모델이 답하지 못한 이유(맞음·틀림 어느 쪽도 아님). */
  record Mark(String id, String area, String question, List<String> wrong, String error, List<Call> calls, String answer,
      long millis, double usd) {
    boolean ok() {
      return error == null && wrong.isEmpty();
    }
  }

  private final Solver solver;
  private final java.util.function.Function<AuthenticatedPrincipal, List<Map<String, Object>>> tools;
  private final InstantSource clock;
  private final ObjectMapper json;
  private final long waitMillis;
  private final Paper paper;
  private final Map<String, List<Mark>> marks = new LinkedHashMap<>();
  private Instant started;
  private Instant ended;
  private boolean running;
  private List<String> missing = List.of();
  private int toolCount;

  @org.springframework.beans.factory.annotation.Autowired
  CodiExam(CodiMessages claude, CodiChatGpt chatGpt, CodiAgentConversation conversation, CodiAppAccess access, ObjectMapper json) {
    this((model, context, question, tools, desk) -> model.startsWith("claude")
            ? claude.exam(model, context, question, tools, desk) : chatGpt.exam(model, context, question, tools, desk),
        owner -> {
          long academy = access.requireWorkspace(owner);
          return conversation.examTools(owner.forCodiAcademy(academy), academy);
        }, InstantSource.system(), json, 20_000);
  }

  CodiExam(Solver solver, java.util.function.Function<AuthenticatedPrincipal, List<Map<String, Object>>> tools, InstantSource clock,
      ObjectMapper json, long waitMillis) {
    this.solver = solver;
    this.tools = tools;
    this.clock = clock;
    this.json = json;
    this.waitMillis = waitMillis;
    this.paper = paper(json);
  }

  static Paper paper(ObjectMapper json) {
    try (var in = new ClassPathResource(FILE).getInputStream()) {
      return json.readValue(in, Paper.class);
    } catch (IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }

  /** 시험을 뒤에서 시작한다. 이미 돌고 있으면 새로 시작하지 않고 지금까지의 점수를 준다. */
  public Map<String, Object> start(AuthenticatedPrincipal owner) {
    synchronized (this) {
      if (running) return result();
      running = true;
    }
    try {
      var all = tools.apply(owner);
      var chosen = choose(all, named());
      synchronized (this) {
        marks.clear();
        MODELS.forEach(m -> marks.put(m, new ArrayList<>()));
        started = clock.instant();
        ended = null;
        toolCount = chosen.size();
        var have = names(chosen);
        missing = named().stream().filter(n -> !have.contains(n)).toList();
      }
      Thread.ofVirtual().name("codi-exam").start(() -> run(chosen));
    } catch (RuntimeException failed) {
      synchronized (this) {
        running = false;
      }
      throw failed;
    }
    return result();
  }

  /** 모델마다 한 줄씩 나란히, 모델 안에서는 1번부터 차례로 푼다. */
  void run(List<Map<String, Object>> chosen) {
    try (var pool = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
      for (var model : MODELS)
        pool.submit(() -> {
          for (var question : paper.questions()) {
            var mark = one(model, question, chosen);
            synchronized (this) {
              marks.get(model).add(mark);
            }
            LOG.info("Codi exam model={} q={} ok={} error={} ms={}", model, mark.id(), mark.ok(), mark.error(), mark.millis());
          }
        });
    } finally {
      synchronized (this) {
        running = false;
        ended = clock.instant();
      }
    }
  }

  Mark one(String model, Question question, List<Map<String, Object>> chosen) {
    var have = names(chosen);
    for (var group : question.must())
      if (group.stream().noneMatch(w -> have.contains(w.tool())))
        return new Mark(question.id(), question.area(), question.question(), List.of(), "tool_missing", List.of(), "", 0, 0);
    String error = null;
    for (int n = 0; n < TRIES; n++) {
      try {
        if (n > 0) Thread.sleep(waitMillis * n);
        var solved = solver.solve(model, context(question), question, chosen, desk(question));
        double usd = solved.tokens().stream().mapToDouble(t -> usd(model, t)).sum();
        return new Mark(question.id(), question.area(), question.question(), grade(question, solved), null, solved.calls(),
            solved.text(), solved.millis(), usd);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        error = "interrupted";
        break;
      } catch (RuntimeException e) {
        error = reason(e);
      }
    }
    return new Mark(question.id(), question.area(), question.question(), List.of(), error, List.of(), "", 0, 0);
  }

  /** 실패를 종류와 상태 번호로만 적는다(공급자 원문은 남기지 않는다). */
  static String reason(RuntimeException e) {
    if (e instanceof com.anthropic.errors.AnthropicServiceException service) return "claude_" + service.statusCode();
    if (e instanceof org.springframework.web.server.ResponseStatusException status)
      return e.getClass().getSimpleName() + "_" + status.getStatusCode().value();
    return e.getClass().getSimpleName();
  }

  /** 실제 코디 턴과 같은 모양의 시각·기기 상태 글. 시각은 시험지에 고정돼 있어 언제 풀어도 같은 문제다. */
  String context(Question question) {
    var now = OffsetDateTime.parse(paper.now()).toInstant();
    return CodiMessages.today(InstantSource.fixed(now))
        + CodiPhoneAction.readinessNote(false, PhoneTaskRunner.Snapshot.of(!Boolean.FALSE.equals(question.hands())));
  }

  private Desk desk(Question question) {
    return (tool, args) -> json.writeValueAsString(question.replies().getOrDefault(tool,
        Map.of("status", "EMPTY", "note", "이 도구에서 찾은 자료가 없습니다.")));
  }

  /** 정답표와 맞춰 틀린 이유를 적는다. 비면 맞음. */
  static List<String> grade(Question question, Solved solved) {
    var wrong = new ArrayList<String>();
    for (var group : question.must())
      if (group.stream().noneMatch(w -> called(w, solved.calls())))
        wrong.add("안 함: " + String.join(" 또는 ", group.stream().map(CodiExam::label).toList()));
    for (var want : question.mustNot())
      if (called(want, solved.calls())) wrong.add("하면 안 됨: " + label(want));
    String text = solved.text() == null ? "" : solved.text();
    if (text.isBlank() && solved.calls().isEmpty()) wrong.add("답 없음");
    for (var pattern : question.answer())
      if (!Pattern.compile(pattern).matcher(text).find()) wrong.add("답에 없음: " + pattern);
    for (var pattern : question.answerNot())
      if (Pattern.compile(pattern).matcher(text).find()) wrong.add("답에 있으면 안 됨: " + pattern);
    return wrong;
  }

  private static String label(Want want) {
    return want.tool() + (want.args() == null || want.args().isEmpty() ? "" : want.args().toString());
  }

  static boolean called(Want want, List<Call> calls) {
    return calls.stream().filter(c -> want.tool().equals(c.tool())).anyMatch(c -> want.args() == null || want.args().entrySet().stream()
        .allMatch(e -> Pattern.compile(e.getValue(), Pattern.DOTALL)
            .matcher(String.valueOf(c.args().getOrDefault(e.getKey(), ""))).find()));
  }

  /** 정답표와 시험용 결과에 나오는 도구 이름. */
  Set<String> named() {
    var out = new LinkedHashSet<String>();
    for (var q : paper.questions()) {
      q.must().forEach(g -> g.forEach(w -> out.add(w.tool())));
      q.mustNot().forEach(w -> out.add(w.tool()));
      out.addAll(q.replies().keySet());
    }
    return out;
  }

  private static Set<String> names(List<Map<String, Object>> definitions) {
    return definitions.stream().map(t -> String.valueOf(t.get("name"))).collect(java.util.stream.Collectors.toSet());
  }

  /** 시험에 나오는 도구는 모두, 나머지는 앞에서부터 TOOLS개까지. 웹 검색은 세 모델이 같은 모양으로 받도록 함수로 넣는다. */
  static List<Map<String, Object>> choose(List<Map<String, Object>> all, Set<String> named) {
    var pool = new ArrayList<Map<String, Object>>();
    pool.add(Map.of("name", WEB_SEARCH, "description", "웹에서 최신 정보를 찾습니다.", "inputSchema",
        Map.of("type", "object", "properties", Map.of("query", Map.of("type", "string")), "required", List.of("query"))));
    var seen = new LinkedHashSet<String>(Set.of(WEB_SEARCH));
    for (var tool : all) if (seen.add(String.valueOf(tool.get("name")))) pool.add(tool);
    long must = pool.stream().filter(t -> named.contains(String.valueOf(t.get("name")))).count();
    long room = TOOLS - must;
    var out = new ArrayList<Map<String, Object>>();
    for (var tool : pool) {
      if (named.contains(String.valueOf(tool.get("name")))) out.add(tool);
      else if (room-- > 0) out.add(tool);
    }
    return List.copyOf(out);
  }

  /** 공개 요금(100만 토큰당 달러)으로 어림한 비용. 하이쿠는 한 번에 10만 토큰이 넘으면 5배다. */
  static double usd(String model, Tokens t) {
    double[] p = switch (model) {
      case "claude-haiku-5-5" -> new double[] {0.10, 0.50, 0.01, 0.125};
      case "claude-sonnet-5-5" -> new double[] {2.00, 10.00, 0.10, 2.50};
      case "gpt-6.1-terra" -> new double[] {1.00, 5.00, 0.05, 1.00};
      default -> throw new IllegalArgumentException("unknown_model");
    };
    double times = model.startsWith("claude-haiku") && t.input() + t.cacheRead() + t.cacheWrite() > 100_000 ? 5 : 1;
    return times * (t.input() * p[0] + t.output() * p[1] + t.cacheRead() * p[2] + t.cacheWrite() * p[3]) / 1_000_000d;
  }

  /** 지금까지의 점수표: 모델마다 맞은 수·틀린 수·오류·시간·비용과 틀린 문제의 이유·한 일·답. */
  public synchronized Map<String, Object> result() {
    var out = new LinkedHashMap<String, Object>();
    out.put("version", paper.version());
    out.put("status", started == null ? "NOT_STARTED" : running ? "RUNNING" : "DONE");
    out.put("questions", paper.questions().size());
    if (started == null) return out;
    out.put("startedAt", started.toString());
    if (ended != null) out.put("endedAt", ended.toString());
    out.put("tools", toolCount);
    out.put("missingTools", missing);
    var rows = new ArrayList<Map<String, Object>>();
    marks.forEach((model, list) -> {
      var row = new LinkedHashMap<String, Object>();
      long answered = list.stream().filter(m -> m.error() == null).count();
      long millis = list.stream().mapToLong(Mark::millis).sum();
      row.put("model", model);
      row.put("done", list.size());
      row.put("correct", list.stream().filter(Mark::ok).count());
      row.put("wrong", list.stream().filter(m -> m.error() == null && !m.ok()).count());
      row.put("errors", list.stream().filter(m -> m.error() != null).map(m -> m.id() + ":" + m.error()).toList());
      row.put("averageSeconds", answered == 0 ? 0 : Math.round(millis / 100d / answered) / 10d);
      row.put("usd", Math.round(list.stream().mapToDouble(Mark::usd).sum() * 10_000d) / 10_000d);
      row.put("wrongAnswers", list.stream().filter(m -> m.error() == null && !m.ok()).map(m -> {
        var item = new LinkedHashMap<String, Object>();
        item.put("id", m.id());
        item.put("area", m.area());
        item.put("question", m.question());
        item.put("why", m.wrong());
        item.put("calls", m.calls());
        item.put("answer", m.answer().length() > 400 ? m.answer().substring(0, 400) + "…" : m.answer());
        return item;
      }).toList());
      rows.add(row);
    });
    out.put("models", rows);
    return out;
  }
}
