package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 국어·수학·통합사회·통합과학 개념 정리(수능 Wiki와 같은 자료)를 학원의 AI가 찾아 쓰게 한다.
 * 모두 F2R이 새로 쓴 글이라 어느 학원에나 준다. 자료 파일은 Wiki 화면과 한 벌이다(build.gradle processResources).
 */
@Component
public class StudyTopics {
  static final Map<String, String> SUBJECTS = subjects();
  static final int FULL = 6;
  static final int MAX_IDS = 20;
  private static final int MORE = 20;
  private static final String NOTE = "[[ ]]는 핵심어이고 f2r_study_pack_save의 sheet에 그대로 쓰면 형광·빈칸이 됩니다. 수식은 $...$입니다."
      + " line은 한 줄 정리, points는 핵심, traps는 자주 틀리는 곳, ox는 확인 문제입니다."
      + " 이 내용으로 해설과 문항을 새로 쓰고, 계산 문항은 답을 따로 계산해 확인하세요. 여기에 없는 내용은 있다고 하지 않습니다.";

  private final List<JsonNode> topics = load();
  private final List<JsonNode> practice = practiceItems();

  /** ids가 있으면 그 주제 전체, query가 있으면 잘 맞는 주제, 둘 다 없으면 차례. */
  public Map<String, Object> find(String query, String subject, List<String> ids) {
    if (subject != null && !SUBJECTS.containsKey(subject)) {
      throw new IllegalArgumentException("과목은 " + String.join("·", SUBJECTS.keySet()) + " 중에서 골라 주세요.");
    }
    if (!ids.isEmpty()) return byIds(ids);
    var pool = topics.stream().filter(t -> subject == null || SUBJECTS.get(subject).equals(text(t, "subject"))).toList();
    if (query == null || query.isBlank()) return contents(pool, subject);
    return search(pool, query);
  }

  /**
   * 학생 질문에 맞는 주제(재원생 코디, 2026-12-24). 여러 주제에 흔한 낱말은 가볍게, 여러 낱말이 함께 맞는 주제는 무겁게 본다.
   * 질문의 낱말이 대부분 자료에 없으면 빈 목록이다(비슷해 보이는 다른 주제를 주지 않는다).
   */
  public List<JsonNode> best(String query, java.util.Collection<String> subjects, int max) {
    var codes = subjects.stream().map(SUBJECTS::get).filter(java.util.Objects::nonNull).toList();
    var pool = topics.stream().filter(t -> codes.contains(text(t, "subject"))).toList();
    var total = new java.util.HashMap<JsonNode, double[]>();
    int found = 0, missed = 0;
    for (String raw : (query == null ? "" : query).split("[\\s,·/「」()]+")) {
      String word = squash(raw);
      if (word.isEmpty()) continue;
      var hits = hits(pool, word);
      for (String josa : JOSA) {
        if (!hits.isEmpty()) break;
        if (word.endsWith(josa) && word.length() > josa.length()) hits = hits(pool, word.substring(0, word.length() - josa.length()));
      }
      if (hits.isEmpty()) {
        missed += word.length();
        continue;
      }
      found += word.length();
      double rare = 1 / Math.sqrt(hits.size());
      hits.forEach((t, s) -> {
        var sum = total.computeIfAbsent(t, k -> new double[2]);
        sum[0] += s * rare;
        sum[1]++;
      });
    }
    if (total.isEmpty() || missed > found * 1.5) return List.of();
    var ranked = pool.stream().filter(total::containsKey)
        .sorted(Comparator.comparingDouble((JsonNode t) -> total.get(t)[0] * total.get(t)[1]).reversed()).limit(max).toList();
    double top = total.get(ranked.getFirst())[0] * total.get(ranked.getFirst())[1];
    return ranked.stream().filter(t -> total.get(t)[0] * total.get(t)[1] >= top * .4).toList();
  }

  private static final List<String> JOSA = List.of("이란", "에서", "의", "은", "는", "이", "가", "을", "를", "과", "와", "란");

  private static Map<JsonNode, Integer> hits(List<JsonNode> pool, String word) {
    var out = new LinkedHashMap<JsonNode, Integer>();
    for (JsonNode t : pool) {
      String title = squash(text(t, "title")), body = squash(t.path("points").toString() + t.path("table") + t.path("traps"));
      int s = (title.equals(word) ? 6 : 0) + (title.contains(word) ? 12 : 0)
          + (squash(text(t, "book") + text(t, "unit")).contains(word) ? 5 : 0) + (squash(text(t, "line")).contains(word) ? 4 : 0)
          // 핵심어([[ ]])나 표 칸 하나가 통째로 그 낱말이면 그 주제에서 다루는 말이다
          + (body.contains("[[" + word + "]]") || body.contains("\"" + word + "\"") ? 6 : 0)
          + (body.replace("[[", "").replace("]]", "").contains(word) ? 3 : 0);
      if (s > 0) out.put(t, s);
    }
    return out;
  }

  private Map<String, Object> byIds(List<String> ids) {
    if (ids.size() > MAX_IDS) throw new IllegalArgumentException("한 번에 주제 " + MAX_IDS + "개까지 볼 수 있습니다.");
    var found = topics.stream().filter(t -> ids.contains(text(t, "id"))).toList();
    var have = found.stream().map(t -> text(t, "id")).toList();
    var out = new LinkedHashMap<String, Object>(Map.of("topics", found, "notFound", ids.stream().filter(id -> !have.contains(id)).toList(), "note", NOTE));
    var drills = practice.stream().filter(i -> have.contains(text(i, "topic"))).toList();
    if (!drills.isEmpty()) {
      out.put("practice", drills);
      out.put("practiceNote", "답을 검산한 연습 문제입니다. level 1은 기본, 2는 실전, 3은 심화입니다. 문항을 만들 때 수준의 기준으로 삼고,"
          + " 따로 말이 없으면 실전과 심화를 중심으로 새로 만듭니다. slips는 틀린 답과 그 까닭이라 해설과 오답 풀이에 씁니다.");
    }
    return out;
  }

  /** 과목을 고르면 주제 제목까지, 고르지 않으면 단원별 개수만 준다. */
  private Map<String, Object> contents(List<JsonNode> pool, String subject) {
    var units = new LinkedHashMap<String, List<Map<String, String>>>();
    pool.forEach(t -> units.computeIfAbsent(text(t, "book") + " " + text(t, "unit"), k -> new ArrayList<>()).add(brief(t)));
    var rows = units.entrySet().stream().map(e -> subject == null
        ? Map.of("unit", e.getKey(), "count", e.getValue().size())
        : Map.of("unit", e.getKey(), "topics", e.getValue().stream()
            .map(t -> Map.of("id", t.get("id"), "title", t.get("title"))).toList())).toList();
    return Map.of("count", pool.size(), "units", rows,
        "next", subject == null ? "subject를 고르면 주제 제목과 id를, query를 주면 맞는 주제의 내용을 줍니다." : "필요한 주제의 id를 ids로 넘기면 내용을 줍니다.");
  }

  private Map<String, Object> search(List<JsonNode> pool, String query) {
    var words = words(query);
    record Hit(JsonNode topic, int words, int score) {}
    var hits = pool.stream().map(t -> {
      int matched = 0;
      int score = 0;
      for (String w : words) {
        int s = score(t, w);
        if (s > 0) matched++;
        score += s;
      }
      return new Hit(t, matched, score);
    }).filter(h -> h.score() > 0)
        .sorted(Comparator.comparingInt(Hit::score).reversed().thenComparing(Comparator.comparingInt(Hit::words).reversed())).toList();
    if (hits.isEmpty()) {
      return Map.of("topics", List.of(), "more", List.of(),
          "note", "맞는 주제가 없습니다. 낱말을 줄여 다시 찾거나 subject만 넣어 차례를 보세요. 정리된 내용이 없다고 사용자에게 알리고, 새로 쓴다면 F2R 자료라고 하지 않습니다.");
    }
    return Map.of("topics", hits.stream().limit(FULL).map(Hit::topic).toList(),
        "more", hits.stream().skip(FULL).limit(MORE).map(h -> brief(h.topic())).toList(),
        "note", practice.stream().anyMatch(i -> hits.stream().limit(FULL).anyMatch(h -> text(h.topic(), "id").equals(text(i, "topic"))))
            ? NOTE + " 이 단원은 id를 ids로 넘기면 검산한 연습 문제(practice)도 줍니다. 문제를 만들 때 수준의 기준으로 쓰세요." : NOTE);
  }

  private static int score(JsonNode t, String word) {
    if (squash(text(t, "title")).contains(word)) return 12;
    if (squash(text(t, "book") + text(t, "unit")).contains(word)) return 5;
    if (squash(text(t, "line")).contains(word)) return 4;
    return squash(t.toString()).contains(word) ? 2 : 0;
  }

  /** 「롤스의 정의론」처럼 붙은 조사를 떼고도 찾는다. 자료 어디에도 없는 낱말만 줄여 본다. */
  private List<String> words(String query) {
    var out = new LinkedHashSet<String>();
    for (String raw : query.split("[\\s,·/「」()]+")) {
      String w = squash(raw);
      if (w.isEmpty()) continue;
      while (w.length() > 2 && !known(w)) w = w.substring(0, w.length() - 1);
      if (known(w)) out.add(w);
    }
    return List.copyOf(out);
  }

  private boolean known(String word) {
    return topics.stream().anyMatch(t -> score(t, word) > 0);
  }

  private static String squash(String s) {
    return s.replaceAll("\\s|\\[\\[|]]", "").toLowerCase(java.util.Locale.ROOT);
  }

  private static Map<String, String> brief(JsonNode t) {
    return Map.of("id", text(t, "id"), "unit", text(t, "book") + " " + text(t, "unit"), "title", text(t, "title"));
  }

  private static String text(JsonNode t, String field) {
    return t.path(field).asString("");
  }

  private static Map<String, String> subjects() {
    var m = new LinkedHashMap<String, String>();
    m.put("국어", "korean");
    m.put("수학", "math");
    m.put("통합사회", "social");
    m.put("통합과학", "science");
    // 고2·3 내신용(2028 수능 범위 밖). 재원생 코디의 과목 목록에는 넣지 않는다.
    m.put("물리학", "physics");
    m.put("화학", "chemistry");
    m.put("생명과학", "biology");
    m.put("지구과학", "earth");
    return m;
  }

  private static List<JsonNode> load() {
    var json = JsonMapper.builder().build();
    var out = new ArrayList<JsonNode>();
    json.readTree(bytes("inquiry.json")).forEach(out::add);
    json.readTree(bytes("inquiry-math.json")).path("topics").forEach(out::add);
    return List.copyOf(out);
  }

  /** 단원 하나. 없으면 null. */
  public JsonNode topic(String id) {
    return topics.stream().filter(t -> id.equals(text(t, "id"))).findFirst().orElse(null);
  }

  /** 재원생 앱 「코디와 연습」 문항. 학생에게는 답을 빼고 보낸다. */
  public List<JsonNode> practice() {
    return practice;
  }

  private static List<JsonNode> practiceItems() {
    var out = new ArrayList<JsonNode>();
    JsonMapper.builder().build().readTree(bytes("math-coach.json")).path("items").forEach(out::add);
    return List.copyOf(out);
  }

  private static byte[] bytes(String name) {
    try (var in = StudyTopics.class.getResourceAsStream("/codi/study-topics/" + name)) {
      if (in == null) throw new IOException(name);
      return in.readAllBytes();
    } catch (IOException e) {
      throw new IllegalStateException("과목 개념 자료를 읽지 못했습니다.", e);
    }
  }
}
