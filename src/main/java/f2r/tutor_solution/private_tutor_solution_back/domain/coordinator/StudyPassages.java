package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * F2R이 만든 영어 지문 해설(해설서와 같은 내용)을 책·문항 번호나 지문 속 영어 문장으로 찾는다.
 * 지문이 들어 있어 저장소에는 두지 않고 DB에만 넣는다(관리자 연결의 표로 올린다).
 */
@Component
public class StudyPassages {
  private static final int SNIPPET = 4;
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Pattern LAST_NUMBERS = Pattern.compile("(\\d+)(?:\\s*[~-]\\s*(\\d+))?\\s*번?$");
  /** 끊어읽기 화면용 표시(굵게·연결어·준동사·절). */
  private static final Pattern MARKS = Pattern.compile("\\*\\*|<<|>>|\\{\\{|}}|[\\[\\]]");

  private final JdbcTemplate jdbc;

  public StudyPassages(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  private record Row(long id, String book, String source, String no, String title, String passage) {
    Map<String, Object> brief() {
      return Map.of("book", book, "no", no, "title", title);
    }
  }

  /** 하나로 정해지면 guide, 여럿이면 candidates, 없으면 둘 다 빈다. */
  public record Found(Map<String, Object> guide, List<Map<String, Object>> candidates) {}

  /** 해설 묶음을 넣는다. 같은 책·문항은 새 내용으로 바꾼다. */
  @Transactional
  public int save(byte[] bytes) {
    JsonNode items;
    try {
      items = JSON.readTree(bytes);
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("json_array_required");
    }
    if (!items.isArray() || items.isEmpty()) throw new IllegalArgumentException("json_array_required");
    for (JsonNode i : items) {
      for (String field : List.of("book", "source", "no", "title_ko", "passage")) {
        if (text(i, field).isBlank()) throw new IllegalArgumentException("missing_" + field);
      }
      if (!i.path("sentences").isArray()) throw new IllegalArgumentException("missing_sentences");
      jdbc.update("INSERT INTO study_passages (book, source, item_no, title, passage, body) VALUES (?,?,?,?,?,?) AS n"
              + " ON DUPLICATE KEY UPDATE book=n.book, title=n.title, passage=n.passage, body=n.body",
          text(i, "book"), text(i, "source"), text(i, "no"), text(i, "title_ko"), text(i, "passage"), i.toString());
    }
    return items.size();
  }

  /** 해설이 있는 책(시험) 이름. */
  public List<String> books() {
    return jdbc.queryForList("SELECT DISTINCT book FROM study_passages ORDER BY book", String.class);
  }

  public Found find(String book, String no, String sentence) {
    var rows = jdbc.query("SELECT passage_id, book, source, item_no, title, passage FROM study_passages ORDER BY passage_id",
        (rs, i) -> new Row(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6)));
    var hits = numbered(rows, book, no);
    if (hits.size() != 1) {
      var same = bySentence(hits.isEmpty() ? rows : hits, sentence);
      if (!same.isEmpty()) hits = same;
    }
    if (hits.size() == 1) return new Found(guide(hits.getFirst()), List.of());
    return new Found(Map.of(), hits.stream().limit(10).map(Row::brief).toList());
  }

  private static List<Row> numbered(List<Row> rows, String book, String no) {
    if (no.isBlank()) return List.of();
    return rows.stream().filter(r -> book.isBlank() || r.book().equals(book)).filter(r -> sameNumber(r.no(), no)).toList();
  }

  /** 「42번」은 「41~42」에, 「3강 5번」은 「3강 5~6번」에 맞는다. 강을 말하지 않으면 번호만 본다. */
  static boolean sameNumber(String stored, String asked) {
    Matcher s = LAST_NUMBERS.matcher(stored.strip()), a = LAST_NUMBERS.matcher(asked.strip());
    if (!s.find() || !a.find()) return squash(stored).equals(squash(asked));
    int number = Integer.parseInt(a.group(1)), from = Integer.parseInt(s.group(1));
    int to = s.group(2) == null ? from : Integer.parseInt(s.group(2));
    String unit = squash(asked.strip().substring(0, a.start()));
    return number >= from && number <= to && (unit.isEmpty() || unit.equals(squash(stored.strip().substring(0, s.start()))));
  }

  /** 이어진 네 낱말이 가장 많이 겹치는 지문. 절반이 겹치지 않으면 다른 글이다. */
  private static List<Row> bySentence(List<Row> rows, String sentence) {
    var asked = shingles(sentence);
    if (asked.isEmpty()) return List.of();
    var best = new ArrayList<Row>();
    long top = 0;
    for (Row r : rows) {
      var have = shingles(r.passage());
      long same = asked.stream().filter(have::contains).count();
      if (same * 2 < asked.size() || same < top) continue;
      if (same > top) best.clear();
      top = same;
      best.add(r);
    }
    return best;
  }

  private static Set<String> shingles(String text) {
    var words = java.util.Arrays.stream(text.toLowerCase(Locale.ROOT).replaceAll("[’']", "").split("[^a-z0-9]+")).filter(w -> !w.isEmpty()).toList();
    var out = new LinkedHashSet<String>();
    for (int i = 0; i + SNIPPET <= words.size(); i++) out.add(String.join(" ", words.subList(i, i + SNIPPET)));
    return out;
  }

  private Map<String, Object> guide(Row row) {
    JsonNode body = JSON.readTree(jdbc.queryForObject("SELECT body FROM study_passages WHERE passage_id=?", String.class, row.id()));
    var out = new LinkedHashMap<String, Object>(row.brief());
    out.put("type", text(body, "type"));
    out.put("gist", text(body, "gist"));
    var sentences = new ArrayList<Map<String, Object>>();
    for (JsonNode s : body.path("sentences")) {
      var line = new LinkedHashMap<String, Object>();
      line.put("n", s.path("n").asInt(sentences.size() + 1));
      var en = new ArrayList<String>();
      s.path("chunks").forEach(c -> en.add(MARKS.matcher(text(c, "en")).replaceAll("")));
      line.put("en", String.join(" ", en));
      line.put("ko", text(s, "ko"));
      if (!text(s, "role").isBlank()) line.put("role", text(s, "role"));
      sentences.add(line);
    }
    out.put("sentences", sentences);
    for (String field : List.of("flow", "grammar", "exam", "vocab", "quiz")) {
      if (body.path(field).isArray() && !body.path(field).isEmpty()) out.put(field, JSON.convertValue(body.path(field), List.class));
    }
    return out;
  }

  private static String text(JsonNode node, String field) {
    return node.path(field).asString("");
  }

  private static String squash(String s) {
    return s.replaceAll("\\s", "");
  }
}
