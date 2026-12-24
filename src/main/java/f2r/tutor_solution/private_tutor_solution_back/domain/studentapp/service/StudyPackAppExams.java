package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpQuestion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 학원이 대화(f2r_study_pack_save·exam)로 만든 기출예상문제를 재원생 앱 시험으로 보내게 한다(원장 지시 2026-12-24).
 *
 * <ul>
 *   <li>자료(study_packs)는 고칠 때마다 새 packId가 생기므로 시험 코드도 packId마다 하나다. 고쳐도 이미 푼 기록은 그대로다.</li>
 *   <li>초안에서는 옮길 문항만 세고({@link #draft}), 원장이 동의해 확정할 때 tp_exams·tp_questions에 한 번 적는다({@link #ensure}).</li>
 *   <li>정답이 하나인 5지선다만 옮긴다. 서답형, 복수 정답, 그래프·도형·표·그림이 딸린 문항은 「종이로 풀기」로 번호와 까닭을 알린다.</li>
 *   <li>학원과 사업체의 연결(academy_easy_business_links)이 있는 자료만 찾는다. 목록에는 나오지 않고 배정받은 학생만 푼다.</li>
 * </ul>
 */
@Service
public class StudyPackAppExams {
  public static final String KIND = TestPrepService.KIND_STUDYPACK;
  public static final String CODE_PREFIX = "PACK-";
  /** 화면(naesin_common.js)이 $수식$과 [[핵심어]]를 그리는 문항. 영어 글의 달러 표시는 수식이 아니므로 나눈다. */
  static final String TASK_PLAIN = "PACK_MC5";
  static final String TASK_TEX = "PACK_MC5_TEX";
  static final int MIN_MINUTES = 5;
  static final int MAX_MINUTES = 180;
  private static final String CIRCLED = "①②③④⑤";
  private static final Pattern PACK_ID = Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
  private static final Pattern CODE = Pattern.compile("PACK-([0-9a-f]{8})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{12})");
  /** 지문 안내와 발문 앞의 「[1~4]」 같은 번호 묶음(문제지 조판 규칙과 같다). */
  private static final Pattern LABEL = Pattern.compile("^\\[[^\\]]*\\]\\s*");
  /** 발문에서 놓치기 쉬운 말(종이 문제지와 같은 밑줄). */
  private static final Pattern CARE = Pattern.compile("않[은는]|틀린|없는|한 단어|모두|\\d개");
  private static final Pattern MATH = Pattern.compile("\\$\\$.+?\\$\\$|\\$.+?\\$", Pattern.DOTALL);
  private static final Pattern CHEM_UNIT = Pattern.compile("([A-Z][a-z]?|[()\\[\\]])(\\d*)|e");
  private static final Pattern ISOTOPE = Pattern.compile("^\\^\\{?(\\d+)\\}?_\\{?(\\d+)\\}?");
  private static final Map<String, String> CHEM_SIGN = Map.of("->", "\\rightarrow", "<->", "\\rightleftharpoons", "+", "+",
      "v", "\\downarrow", "^", "\\uparrow");
  private static final Map<String, String> DRAWN = Map.of("graph", "그래프가 있음", "shape", "도형이 있음", "table", "표가 있음", "image", "그림이 있음");

  /** 앱에 옮기지 못해 종이로 풀 문항. no는 종이 문제지의 번호다. */
  public record PaperOnly(String no, String reason) {}

  /** 원장에게 보일 초안 내용. 아직 시험을 만들지 않았다. */
  public record Draft(String packId, String examCode, String title, String subject, int questionCount, int minutes,
      List<PaperOnly> paperOnly, boolean onePointEach) {}

  /** answer는 1~5. */
  record Item(String taskType, String prompt, String body, List<String> choices, int answer, String explanation, int points) {}

  record Built(String subject, List<Item> items, List<PaperOnly> paperOnly, boolean onePointEach) {}

  /** 옮길 문항 하나와 종이 문제지의 번호·배점(없으면 null). */
  private record Numbered(String no, Double points, Item item) {}

  private record Pack(String subject, String title, String school, JsonNode input) {}

  private static final class Untransferable extends Exception {
    Untransferable(String reason) { super(reason, null, false, false); }
  }

  private final JdbcTemplate jdbc;
  private final TpExamRepository exams;
  private final TpQuestionRepository questions;
  private final ObjectMapper json;

  public StudyPackAppExams(JdbcTemplate jdbc, TpExamRepository exams, TpQuestionRepository questions, ObjectMapper json) {
    this.jdbc = jdbc;
    this.exams = exams;
    this.questions = questions;
    this.json = json;
  }

  public static boolean isPack(String examCode) {
    return examCode != null && examCode.startsWith(CODE_PREFIX);
  }

  static String code(String packId) {
    return CODE_PREFIX + packId.replace("-", "");
  }

  static String packId(String examCode) {
    Matcher m = CODE.matcher(examCode == null ? "" : examCode);
    return m.matches() ? String.join("-", m.group(1), m.group(2), m.group(3), m.group(4), m.group(5)) : null;
  }

  /** 보낼 내용을 계산만 한다. academyId는 부른 사람의 학원이다. 이미 보낸 자료면 그때 정한 제한 시간을 그대로 쓴다. */
  @Transactional(readOnly = true)
  public Draft draft(long businessId, long academyId, String packId, Integer minutes) {
    if (packId == null || !PACK_ID.matcher(packId).matches()) throw new IllegalArgumentException("packId를 다시 확인해 주세요.");
    if (minutes != null && (minutes < MIN_MINUTES || minutes > MAX_MINUTES)) {
      throw new IllegalArgumentException("제한 시간은 " + MIN_MINUTES + "~" + MAX_MINUTES + "분으로 정해 주세요.");
    }
    Pack pack = find(businessId, academyId, packId)
        .orElseThrow(() -> new IllegalArgumentException("이 학원에서 만든 자료를 찾지 못했습니다."));
    Built built = build(pack.subject(), pack.title(), pack.input());
    if (built.items().isEmpty()) {
      throw new IllegalArgumentException("앱으로 풀 수 있는 5지선다 문항이 없는 자료입니다. 기출예상문제까지 만든 자료를 고르거나 종이로 풀게 해 주세요.");
    }
    String code = code(packId);
    int limit = exams.findByExamCode(code).map(e -> e.getTimeLimitSec() / 60)
        .orElseGet(() -> minutes == null ? minutes(built) : minutes);
    return new Draft(packId, code, title(pack), built.subject(), built.items().size(), limit, built.paperOnly(), built.onePointEach());
  }

  /**
   * 배정할 시험을 돌려준다. 이미 만들었으면 그대로, 처음이면 이 자료 하나만 만든다.
   * 이 사업체와 연결된 학원의 자료가 아니면 빈 값.
   */
  @Transactional
  public Optional<TpExam> ensure(long businessId, String examCode, Integer minutes) {
    String packId = packId(examCode);
    Optional<Pack> pack = packId == null ? Optional.empty() : find(businessId, null, packId);
    if (pack.isEmpty()) return Optional.empty();
    Optional<TpExam> existing = exams.findByExamCode(examCode);
    if (existing.isPresent()) return existing.filter(e -> KIND.equals(e.getKind()) && "PUBLISHED".equals(e.getStatus()));
    Pack p = pack.get();
    Built built = build(p.subject(), p.title(), p.input());
    if (built.items().isEmpty()) return Optional.empty();
    TpExam exam = exams.save(TpExam.create(examCode, KIND, title(p),
        clip((p.school() == null || p.school().isBlank() ? built.subject() : p.school() + " 맞춤") + " 예상문제", 255),
        "학원이 만든 기출예상문제를 재원생 앱 배정용으로 옮긴 시험입니다.", 60 * (minutes == null ? minutes(built) : minutes), "PUBLISHED"));
    List<TpQuestion> rows = new ArrayList<>();
    for (Item it : built.items()) {
      rows.add(TpQuestion.create(exam.getExamId(), clip(built.subject(), 10), it.taskType(), it.prompt(), it.body(),
          choices(it.choices()), String.valueOf((char) ('A' + it.answer() - 1)), it.explanation(), rows.size() + 1, it.points()));
    }
    questions.saveAll(rows);
    return Optional.of(exam);
  }

  /** 배정받고 아직 내지 않은 학원 예상문제(새 배정 먼저). 휴대폰 알림에 쓴다. */
  public record Waiting(String title, LocalDateTime assignedAt) {}

  // tp_exams와 배정 표는 문자 정렬 방식이 달라 COLLATE를 적지 않으면 MySQL이 비교를 거절한다.
  @Transactional(readOnly = true)
  public List<Waiting> waiting(long businessId, long studentId) {
    return jdbc.query("""
        SELECT e.title, a.assigned_at FROM student_exam_assignments a
        JOIN tp_exams e ON e.exam_code=a.exam_code COLLATE utf8mb4_unicode_ci AND e.kind=? AND e.status='PUBLISHED'
        WHERE a.business_id=? AND a.student_id=? AND a.removed_at IS NULL
          AND NOT EXISTS (SELECT 1 FROM student_exam_results r
                          WHERE r.business_id=a.business_id AND r.student_id=a.student_id AND r.exam_code=a.exam_code)
        ORDER BY a.assigned_at DESC
        """, (rs, n) -> new Waiting(rs.getString("title"), rs.getObject("assigned_at", LocalDateTime.class)),
        KIND, businessId, studentId);
  }

  /**
   * 배정받은 자료 가운데 지금 볼 수 있는 화면(원장 결정 2026-12-24). 문제와 정답이 든 화면은 앱에서 그 시험을 낸 뒤에만 연다.
   * 영어 해설서(guide)는 지문 공부용이라 먼저 보고, 다른 과목은 한 화면에 정답까지 있어 낸 뒤에 본다.
   */
  public record Sheet(String packId, String examCode, String title, boolean guide, boolean workbook, boolean wide) {}

  // exam_code는 「-」를 뺀 자료 번호(code)라서, 자료 번호 모양으로 되돌려 맞춘다(study_packs 기본 키를 그대로 쓴다).
  @Transactional(readOnly = true)
  public List<Sheet> sheets(long businessId, long studentId) {
    return jdbc.query("""
        SELECT a.exam_code, e.title, s.pack_id, s.subject, s.guide_html IS NOT NULL AS guide, s.workbook_html IS NOT NULL AS workbook,
          EXISTS (SELECT 1 FROM student_exam_results r WHERE r.business_id=a.business_id AND r.student_id=a.student_id
                  AND r.exam_code=a.exam_code) AS done
        FROM student_exam_assignments a
        JOIN tp_exams e ON e.exam_code=a.exam_code COLLATE utf8mb4_unicode_ci AND e.kind=? AND e.status='PUBLISHED'
        JOIN study_packs s ON s.pack_id=CONCAT_WS('-', SUBSTRING(a.exam_code, 6, 8), SUBSTRING(a.exam_code, 14, 4),
          SUBSTRING(a.exam_code, 18, 4), SUBSTRING(a.exam_code, 22, 4), SUBSTRING(a.exam_code, 26, 12))
        WHERE a.business_id=? AND a.student_id=? AND a.removed_at IS NULL ORDER BY a.assigned_at DESC
        """, (rs, n) -> {
          boolean english = "ENGLISH".equals(rs.getString("subject"));
          boolean done = rs.getBoolean("done");
          return new Sheet(rs.getString("pack_id"), rs.getString("exam_code"), rs.getString("title"),
              rs.getBoolean("guide") && (english || done), rs.getBoolean("workbook") && done, english);
        }, KIND, businessId, studentId).stream().filter(s -> s.guide() || s.workbook()).toList();
  }

  /** 배정받은 학생에게 보일 자료 화면(HTML). 지금 볼 수 없으면 빈 값. */
  @Transactional(readOnly = true)
  public Optional<String> sheet(long businessId, long studentId, String packId, boolean workbook) {
    return sheets(businessId, studentId).stream().filter(s -> s.packId().equals(packId) && (workbook ? s.workbook() : s.guide())).findFirst()
        .map(s -> jdbc.queryForObject("SELECT " + (workbook ? "workbook_html" : "guide_html") + " FROM study_packs WHERE pack_id=?",
            String.class, s.packId()));
  }

  /** 이 사업체와 연결된 학원의 자료. F2R 관리자가 만든 자료(academy_id 0)는 F2R 사업체(1)의 것이다(CodiProductionUsage와 같은 규칙). */
  private Optional<Pack> find(long businessId, Long academyId, String packId) {
    return jdbc.query("""
        SELECT s.academy_id, s.subject, s.title, s.school, s.input_json FROM study_packs s
        WHERE s.pack_id=? AND ((s.academy_id=0 AND ?=1) OR EXISTS (SELECT 1 FROM academy_easy_business_links l
                                                                  WHERE l.academy_id=s.academy_id AND l.business_id=?))
        """, (rs, n) -> academyId != null && rs.getLong("academy_id") != academyId ? null
            : new Pack(rs.getString("subject"), rs.getString("title"), rs.getString("school"), parse(rs.getString("input_json"))),
        packId, businessId, businessId).stream().filter(java.util.Objects::nonNull).findFirst();
  }

  /** 자료 한 벌을 앱 문항으로 옮긴다. DB를 쓰지 않는다. */
  static Built build(String packSubject, String title, JsonNode input) {
    List<Numbered> kept = new ArrayList<>();
    List<PaperOnly> paper = new ArrayList<>();
    boolean english = !input.has("sheet");
    if (english) english(input, kept, paper);
    else sheet(input.get("sheet"), title, kept, paper);
    // 배점이 모두 자연수일 때만 그대로 쓴다. 2.5점처럼 소수가 있거나 빠진 자료는 한 문항 1점으로 센다.
    boolean one = kept.stream().anyMatch(k -> k.points() == null || k.points() < 1 || k.points() % 1 != 0);
    // 빠진 문항이 있어 앱 번호와 종이 번호가 달라지면 종이 번호를 발문 앞에 적는다.
    boolean renumbered = false;
    for (int i = 0; i < kept.size(); i++) renumbered |= !kept.get(i).no().equals(String.valueOf(i + 1));
    List<Item> items = new ArrayList<>();
    for (Numbered k : kept) {
      Item it = k.item();
      items.add(new Item(it.taskType(), (renumbered ? "「문제지 " + k.no() + "번」 " : "") + it.prompt(), it.body(), it.choices(),
          it.answer(), it.explanation(), one ? 1 : k.points().intValue()));
    }
    return new Built(english ? "영어" : packSubject, items, paper, one);
  }

  /* ---------------- 영어: 지문 하나(pack) 또는 여러 지문 묶음(items) ---------------- */

  private static void english(JsonNode input, List<Numbered> kept, List<PaperOnly> paper) {
    Map<String, String> patterns = new HashMap<>();
    input.at("/profile/patterns").forEach(p -> patterns.put(text(p, "id"), text(p, "name")));
    if (!input.has("items")) {
      JsonNode pack = input.path("pack");
      for (JsonNode q : pack.path("questions")) question(pack, q, text(q, "id"), q.path("points"), patterns, kept, paper);
      return;
    }
    // 묶음 문제지의 번호 규칙(codi-passage-guide sheet.combine): 지문에 딸린 문항 → 따로 푸는 객관식, 딸리지 않은 서답형은 맨 뒤.
    // 묶을 때 배점(points)을 따로 정했으면 그 순서도 이 번호 순서와 같다.
    JsonNode points = input.path("points");
    int[] count = new int[2];
    List<JsonNode> tail = new ArrayList<>();
    for (JsonNode item : input.get("items")) {
      JsonNode pack = item.path("pack");
      Set<String> want = new HashSet<>();
      item.path("questions").forEach(id -> want.add(id.asText()));
      List<JsonNode> near = new ArrayList<>();
      List<JsonNode> rest = new ArrayList<>();
      for (JsonNode q : pack.path("questions")) {
        if (!want.isEmpty() && !want.contains(text(q, "id"))) continue;
        if (onPassage(pack, q)) near.add(q);
        else if (q.has("options")) rest.add(q);
        else tail.add(q);
      }
      near.addAll(rest);
      for (JsonNode q : near) {
        String no = next(q, count);
        question(pack, q, no, points.path(count[0] + count[1] - 1), patterns, kept, paper);
      }
    }
    // 맨 뒤로 가는 것은 모두 서답형이라 종이로 푼다.
    for (JsonNode q : tail) paper.add(new PaperOnly(next(q, count), "서답형"));
  }

  private static String next(JsonNode q, int[] count) {
    return q.has("options") ? String.valueOf(++count[0]) : "서답 " + ++count[1];
  }

  /** 문항이 공통 지문을 읽고 푸는 것인지. */
  private static boolean onPassage(JsonNode pack, JsonNode q) {
    String stem = text(q, "stem");
    return stem.contains("윗글") || LABEL.matcher(stem).find() || leadIds(text(pack, "lead")).contains(text(q, "id"));
  }

  /** 지문 안내 「[선택형 1~4, 서답형 2]」에 적힌 문항 번호. */
  static Set<String> leadIds(String lead) {
    Set<String> ids = new HashSet<>();
    Matcher m = LABEL.matcher(lead);
    if (!m.find()) return ids;
    String kind = "";
    for (String part : m.group().strip().replaceAll("[\\[\\]]", "").split(",")) {
      kind = part.contains("서답") ? "서답 " : part.contains("선택") ? "" : kind;
      List<Integer> n = Pattern.compile("\\d+").matcher(part).results().map(r -> Integer.parseInt(r.group())).toList();
      if (n.isEmpty()) continue;
      for (int i = n.getFirst(); i <= n.getLast(); i++) ids.add(kind + i);
    }
    return ids;
  }

  private static void question(JsonNode pack, JsonNode q, String no, JsonNode points, Map<String, String> patterns, List<Numbered> kept,
      List<PaperOnly> paper) {
    if (!q.has("options")) {
      paper.add(new PaperOnly(no, "서답형"));
      return;
    }
    JsonNode key = q.path("answer");
    if (key.isArray() && key.size() == 1) key = key.get(0);
    if (!key.isInt() || key.asInt() < 1 || key.asInt() > 5 || q.get("options").size() != 5) {
      paper.add(new PaperOnly(no, key.isArray() ? "정답이 여러 개" : "정답 하나인 5지선다가 아님"));
      return;
    }
    List<String> prompt = new ArrayList<>();
    prompt.add(CARE.matcher(unlabel(text(q, "stem"))).replaceAll("<u>$0</u>"));
    if (q.hasNonNull("given")) prompt.add(text(q, "given"));
    if (q.hasNonNull("text")) {
      String head = q.hasNonNull("note") ? text(q, "note") : text(q, "box");
      prompt.add((head.isBlank() ? "" : "< " + head + " >\n") + text(q, "text"));
    }
    if (q.path("conditions").size() > 0) prompt.add("< 조건 >\n" + lines(q.get("conditions"), "■ "));
    if (q.path("bank").size() > 0) prompt.add("< 보기 >\n" + String.join(" / ", list(q.get("bank"))));
    String body = null;
    if (onPassage(pack, q) || !q.hasNonNull("text")) {
      body = (unlabel(text(pack, "lead")) + "\n\n" + text(pack, "passage")).strip();
    }
    int answer = key.asInt();
    List<String> why = new ArrayList<>();
    why.add("정답 " + circled(answer) + " · " + patterns.getOrDefault(text(q, "pattern"), text(q, "pattern")));
    why.add(text(q, "why"));
    List<String> wrong = new ArrayList<>();
    for (int i = 1; i <= 5; i++) {
      String reason = text(q.path("wrong"), String.valueOf(i)).strip();
      if (i != answer && !reason.isBlank()) wrong.add(circled(i) + " " + reason);
    }
    if (!wrong.isEmpty()) {
      why.add("[오답 분석]");
      why.addAll(wrong);
    }
    JsonNode worth = points.isNumber() ? points : q.path("points");
    kept.add(new Numbered(no, worth.isNumber() ? worth.asDouble() : null,
        new Item(TASK_PLAIN, String.join("\n\n", prompt), body, list(q.get("options")), answer, String.join("\n", why), 1)));
  }

  private static String unlabel(String s) {
    return LABEL.matcher(s).replaceFirst("").strip();
  }

  /* ---------------- 다른 과목 한 벌(sheet) ---------------- */

  private static void sheet(JsonNode sheet, String title, List<Numbered> kept, List<PaperOnly> paper) {
    JsonNode exam = sheet.path("exam");
    int n = 0;
    for (JsonNode q : exam.path("items")) {
      String no = String.valueOf(++n);
      try {
        int answer = CIRCLED.indexOf(text(q, "answer").strip()) + 1;
        if (!q.has("options")) throw new Untransferable("서답형");
        if (q.get("options").size() != 5 || text(q, "answer").strip().length() != 1 || answer < 1) {
          throw new Untransferable("정답 하나인 5지선다가 아님");
        }
        List<String> prompt = new ArrayList<>();
        prompt.add(tex(text(q, "ask")));
        for (JsonNode b : q.path("show")) prompt.add(shown(b));
        if (q.path("view").size() > 0) {
          List<String> view = new ArrayList<>();
          for (JsonNode v : q.get("view")) view.add("ㄱㄴㄷㄹㅁㅂ".charAt(view.size()) + ". " + tex(v.asText()));
          prompt.add("< 보기 >\n" + String.join("\n", view));
        }
        List<String> body = new ArrayList<>();
        for (JsonNode p : exam.path("passage")) body.add(tex(p.asText()));
        List<String> options = new ArrayList<>();
        for (JsonNode o : q.get("options")) options.add(tex(o.asText()));
        List<String> why = new ArrayList<>();
        why.add("정답 " + circled(answer) + " · " + title);
        for (JsonNode w : q.path("why")) why.add(tex(w.asText()));
        kept.add(new Numbered(no, q.path("pt").isNumber() ? q.get("pt").asDouble() : null, new Item(TASK_TEX,
            String.join("\n\n", prompt), body.isEmpty() ? null : String.join("\n\n", body), options, answer, String.join("\n", why), 1)));
      } catch (Untransferable e) {
        paper.add(new PaperOnly(no, e.getMessage()));
      }
    }
  }

  /** 문항에 딸린 글 칸. 그리는 칸은 앱에 옮기지 않는다. */
  private static String shown(JsonNode block) throws Untransferable {
    for (Map.Entry<String, String> d : DRAWN.entrySet()) if (block.has(d.getKey())) throw new Untransferable(d.getValue());
    boolean blank = block.path("blank").asBoolean(false);
    for (String kind : List.of("p", "gist", "trap", "h2", "h3")) if (block.has(kind)) return tex(hide(text(block, kind), blank));
    for (String kind : List.of("ul", "ol")) {
      if (!block.has(kind)) continue;
      List<String> rows = new ArrayList<>();
      for (JsonNode row : block.get(kind)) {
        rows.add(("ul".equals(kind) ? "• " : rows.size() + 1 + ". ") + tex(hide(row.asText(), blank)));
      }
      return String.join("\n", rows);
    }
    throw new Untransferable("앱에 옮길 수 없는 칸이 있음");
  }

  private static String hide(String s, boolean blank) {
    return blank ? s.replaceAll("\\[\\[.+?\\]\\]", "______") : s;
  }

  /** $수식$ 안의 화학식(\ce)을 화면의 수식 도구(KaTeX)가 아는 글로 바꾼다. 짝이 맞지 않는 수식은 옮기지 않는다. */
  static String tex(String s) throws Untransferable {
    long single = s.replace("$$", "").chars().filter(c -> c == '$').count();
    if (single % 2 != 0 || s.split("\\$\\$", -1).length % 2 == 0) throw new Untransferable("수식을 읽지 못함");
    StringBuilder out = new StringBuilder();
    Matcher m = MATH.matcher(s);
    int at = 0;
    while (m.find()) {
      out.append(s, at, m.start()).append(chemistry(m.group().replaceAll("\\s*\\n\\s*", " ")));
      at = m.end();
    }
    return out.append(s.substring(at)).toString();
  }

  private static String chemistry(String math) throws Untransferable {
    StringBuilder out = new StringBuilder();
    int at = 0;
    for (int i = math.indexOf("\\ce{"); i >= 0; i = math.indexOf("\\ce{", at)) {
      int depth = 0;
      int end = i + 3;
      do {
        if (end >= math.length()) throw new Untransferable("화학식을 읽지 못함");
        depth += math.charAt(end) == '{' ? 1 : math.charAt(end) == '}' ? -1 : 0;
        end++;
      } while (depth > 0);
      out.append(math, at, i).append('{').append(chem(math.substring(i + 4, end - 1))).append('}');
      at = end;
    }
    return out.append(math.substring(at)).toString();
  }

  /** 문제지 조판(tex.py chem)과 같은 화학식 규칙: 2H2O, SO4^2-, ^{14}_{6}C, A + B -> C, 침전 v, 기체 ^. */
  static String chem(String src) throws Untransferable {
    List<String> out = new ArrayList<>();
    for (String word : src.strip().split("\\s+")) {
      if (CHEM_SIGN.containsKey(word)) {
        out.add(CHEM_SIGN.get(word));
        continue;
      }
      StringBuilder part = new StringBuilder();
      Matcher iso = ISOTOPE.matcher(word);
      if (iso.find()) {
        part.append("{}^{").append(iso.group(1)).append("}_{").append(iso.group(2)).append('}');
        word = word.substring(iso.end());
      }
      Matcher coef = Pattern.compile("^\\d+").matcher(word);
      if (coef.find()) {
        part.append(coef.group());
        word = word.substring(coef.end());
      }
      int hat = word.indexOf('^');
      String body = hat < 0 ? word : word.substring(0, hat);
      String charge = hat < 0 ? "" : word.substring(hat + 1).replaceAll("[{}]", "");
      Matcher unit = CHEM_UNIT.matcher(body);
      int read = 0;
      while (unit.find() && unit.start() == read) {
        String el = unit.group(1) == null ? "e" : unit.group(1);
        part.append(Character.isLetter(el.charAt(0)) ? "\\mathrm{" + el + "}" : el);
        if (unit.group(2) != null && !unit.group(2).isEmpty()) part.append("_{").append(unit.group(2)).append('}');
        read = unit.end();
      }
      if (body.isEmpty() || read != body.length() || !charge.matches("[0-9]*[+-]?")) throw new Untransferable("화학식을 읽지 못함");
      if (!charge.isEmpty()) part.append("^{").append(charge).append('}');
      out.add(part.toString());
    }
    return String.join(" ", out);
  }

  /* ---------------- 공통 ---------------- */

  /** 문항마다 2분(수학 3분), 5분 단위로 올린다. */
  static int minutes(Built built) {
    int each = built.subject().startsWith("수학") ? 3 : 2;
    return Math.min(MAX_MINUTES, Math.max(1, (built.items().size() * each + 4) / 5) * 5);
  }

  private static String title(Pack p) {
    return clip(p.title() == null || p.title().isBlank() ? "기출예상문제" : p.title(), 150);
  }

  private static String circled(int n) {
    return CIRCLED.substring(n - 1, n);
  }

  private static String text(JsonNode node, String key) {
    return node.hasNonNull(key) ? node.get(key).asText() : "";
  }

  private static List<String> list(JsonNode array) {
    List<String> out = new ArrayList<>();
    array.forEach(v -> out.add(v.asText()));
    return out;
  }

  private static String lines(JsonNode array, String mark) {
    return list(array).stream().map(v -> mark + v).collect(Collectors.joining("\n"));
  }

  private static String clip(String s, int max) {
    return s.length() <= max ? s : s.substring(0, max);
  }

  private JsonNode parse(String s) {
    try {
      return json.readTree(s);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("자료를 읽지 못했습니다.", e);
    }
  }

  private String choices(List<String> choices) {
    try {
      return json.writeValueAsString(choices);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("선택지를 저장하지 못했습니다.", e);
    }
  }
}
