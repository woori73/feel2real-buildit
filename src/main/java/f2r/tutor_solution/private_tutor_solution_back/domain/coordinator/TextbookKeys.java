package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 교재 답안지(원장 결정 2026-12-25): 교재·단원별 문항 번호와 정답, 그리고 어느 학생이 쓰는 교재인지 보관한다. 책 내용은 받지 않는다.
 * 사업체·권한 확인은 {@link CoordinatorService}가 먼저 한다. 여기서는 넘겨받은 사업체 것만 읽고 쓴다.
 */
@Component
@RequiredArgsConstructor
class TextbookKeys {
  static final String RIGHT = "정답";
  static final String WRONG = "오답";
  static final String CHECK = "확인 필요";
  private static final int MAX_NAME = 200;
  private static final int MAX_NO = 20;
  private static final int MAX_ANSWER = 500;
  private static final int MAX_ANSWERS = 500;
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final JdbcTemplate jdbc;

  record Key(long keyId, String title, String unit, Map<String, String> answers) {}

  /** 채점 결과. total은 정답·오답으로 가린 문항만 센다(확인 필요는 뺀다). */
  record Graded(int total, int correct, List<Map<String, Object>> wrong, List<Map<String, Object>> needsCheck,
      List<String> notInPhoto, String itemsKey) {}

  /* ---------------- 보관 ---------------- */

  /** keyId가 있으면 그 단원의 정답, 없으면 교재 목록(제목이나 학생으로 거르기). */
  Map<String, Object> find(long bid, String query, Long studentId, Long keyId) {
    if (keyId != null) {
      Key key = key(bid, keyId);
      return Map.of("keyId", key.keyId(), "title", key.title(), "unit", key.unit(), "answers", rows(key.answers()));
    }
    var books = new ArrayList<Map<String, Object>>();
    String wanted = query == null ? "" : normal(query);
    for (var row : jdbc.queryForList("""
        SELECT textbook_id, title, title_key FROM easy_textbooks b WHERE business_id = ?
          AND (? IS NULL OR EXISTS (SELECT 1 FROM easy_textbook_students s WHERE s.textbook_id = b.textbook_id AND s.student_id = ?))
        ORDER BY title""", bid, studentId, studentId)) {
      if (((String) row.get("title_key")).contains(wanted)) books.add(book(((Number) row.get("textbook_id")).longValue(), (String) row.get("title")));
    }
    return Map.of("textbooks", books);
  }

  /** 새 교재를 만들거나 고친다. 이미 있는 단원은 보낸 번호만 바꾸고 나머지는 그대로 둔다(답이 빈 번호는 뺀다). */
  Map<String, Object> save(long bid, long userId, JsonNode a) {
    LocalDateTime now = LocalDateTime.now(Clock.systemUTC());
    Long id = a.hasNonNull("textbookId") ? a.get("textbookId").asLong() : null;
    boolean removeBook = a.path("remove").asBoolean(false);
    if (removeBook || !a.path("removeKeyIds").isEmpty()) return remove(bid, id, removeBook, a);
    if (id == null) {
      String title = name(a.path("title").asString(""), "교재 이름(title)");
      jdbc.update("""
          INSERT INTO easy_textbooks (business_id, title, title_key, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)
          ON DUPLICATE KEY UPDATE updated_at = VALUES(updated_at)""", bid, title, normal(title), userId, now, now);
      id = jdbc.queryForObject("SELECT textbook_id FROM easy_textbooks WHERE business_id = ? AND title_key = ?", Long.class, bid, normal(title));
    } else {
      title(bid, id);
      if (a.hasNonNull("newTitle")) {
        String title = name(a.get("newTitle").asString(""), "새 교재 이름(newTitle)");
        try {
          jdbc.update("UPDATE easy_textbooks SET title = ?, title_key = ?, updated_at = ? WHERE textbook_id = ?", title, normal(title), now, id);
        } catch (DuplicateKeyException taken) {
          throw new IllegalArgumentException("같은 이름의 교재가 이미 있습니다.");
        }
      }
    }
    var changed = new ArrayList<Map<String, Object>>();
    for (JsonNode unit : a.path("units")) saveUnit(id, userId, unit, now, changed);
    for (JsonNode student : a.path("studentIds"))
      jdbc.update("INSERT IGNORE INTO easy_textbook_students (textbook_id, student_id, created_at) VALUES (?, ?, ?)", id, student.asLong(), now);
    for (JsonNode student : a.path("removeStudentIds"))
      jdbc.update("DELETE FROM easy_textbook_students WHERE textbook_id = ? AND student_id = ?", id, student.asLong());
    var out = new LinkedHashMap<>(book(id, title(bid, id)));
    out.put("saved", true);
    out.put("changedAnswers", changed);
    return out;
  }

  private void saveUnit(long textbookId, long userId, JsonNode a, LocalDateTime now, List<Map<String, Object>> changed) {
    String unit = name(a.path("unit").asString(""), "단원 이름(unit)");
    var stored = jdbc.queryForList("SELECT answers FROM easy_textbook_keys WHERE textbook_id = ? AND unit_key = ? FOR UPDATE",
        String.class, textbookId, normal(unit));
    Map<String, String> answers = stored.isEmpty() ? new LinkedHashMap<>() : parse(stored.getFirst());
    var names = new LinkedHashMap<String, String>();
    answers.keySet().forEach(no -> names.put(normal(no), no));
    var seen = new TreeSet<String>();
    for (JsonNode row : a.path("answers")) {
      String no = row.path("no").asString("").strip();
      String answer = row.path("answer").asString("").strip();
      if (no.isEmpty() || no.length() > MAX_NO) throw new IllegalArgumentException("문항 번호(no)는 1~" + MAX_NO + "자로 적어 주세요: " + unit);
      if (answer.length() > MAX_ANSWER) throw new IllegalArgumentException("정답은 " + MAX_ANSWER + "자까지입니다: " + unit + " " + no);
      if (!seen.add(normal(no)))
        throw new IllegalArgumentException("같은 번호가 두 번 있습니다: " + unit + " " + no + ". A-1, B-1처럼 구역을 붙여 구분해 주세요.");
      String old = names.getOrDefault(normal(no), no);
      String before = answers.get(old);
      if (before != null && !before.equals(answer))
        changed.add(Map.of("unit", unit, "no", old, "before", before, "after", answer));
      if (answer.isEmpty()) answers.remove(old);
      else answers.put(old, answer);
    }
    if (answers.isEmpty()) throw new IllegalArgumentException("정답이 없는 단원은 저장하지 않습니다: " + unit);
    if (answers.size() > MAX_ANSWERS) throw new IllegalArgumentException("한 단원에는 " + MAX_ANSWERS + "문항까지 넣을 수 있습니다: " + unit);
    jdbc.update("""
        INSERT INTO easy_textbook_keys (textbook_id, unit, unit_key, answers, updated_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)
        ON DUPLICATE KEY UPDATE answers = VALUES(answers), updated_by = VALUES(updated_by), updated_at = VALUES(updated_at)""",
        textbookId, unit, normal(unit), JSON.writeValueAsString(rows(answers)), userId, now, now);
  }

  /** 지우기는 두 번에 나눈다: 먼저 지울 것을 보여 주고, confirm=true로 다시 부르면 지운다. */
  private Map<String, Object> remove(long bid, Long id, boolean removeBook, JsonNode a) {
    if (id == null) throw new IllegalArgumentException("지울 교재(textbookId)를 골라 주세요.");
    String title = title(bid, id);
    var units = new ArrayList<String>();
    var ids = new ArrayList<Long>();
    if (!removeBook) {
      for (JsonNode one : a.path("removeKeyIds")) {
        var unit = jdbc.queryForList("SELECT unit FROM easy_textbook_keys WHERE textbook_id = ? AND key_id = ?", String.class, id, one.asLong());
        if (unit.isEmpty()) throw new IllegalArgumentException("이 교재에 없는 단원입니다.");
        units.add(unit.getFirst());
        ids.add(one.asLong());
      }
    }
    var target = removeBook ? book(id, title) : Map.<String, Object>of("textbookId", id, "title", title, "units", units);
    if (!a.path("confirm").asBoolean(false)) {
      return Map.of("needsConfirmation", true, "willRemove", target,
          "next", "지울 것을 보여 주고 사용자가 지우라고 하면 confirm=true로 다시 부르세요. 지우면 되돌릴 수 없습니다. 이미 올라간 채점은 남습니다.");
    }
    if (removeBook) jdbc.update("DELETE FROM easy_textbooks WHERE textbook_id = ? AND business_id = ?", id, bid);
    else ids.forEach(one -> jdbc.update("DELETE FROM easy_textbook_keys WHERE key_id = ? AND textbook_id = ?", one, id));
    return Map.of("removed", target, "next", "지웠습니다. 이미 올라간 채점은 그대로 있습니다.");
  }

  Key key(long bid, long keyId) {
    return jdbc.query("""
        SELECT k.key_id, b.title, k.unit, k.answers FROM easy_textbook_keys k JOIN easy_textbooks b ON b.textbook_id = k.textbook_id
        WHERE b.business_id = ? AND k.key_id = ?""",
        (row, n) -> new Key(row.getLong(1), row.getString(2), row.getString(3), parse(row.getString(4))), bid, keyId).stream().findFirst()
        .orElseThrow(() -> new IllegalArgumentException("등록된 답안지에서 그 단원을 찾지 못했습니다. f2r_textbook_find로 다시 찾아 주세요."));
  }

  private String title(long bid, long id) {
    return jdbc.queryForList("SELECT title FROM easy_textbooks WHERE business_id = ? AND textbook_id = ?", String.class, bid, id).stream()
        .findFirst().orElseThrow(() -> new IllegalArgumentException("이 학원의 교재를 찾지 못했습니다."));
  }

  private Map<String, Object> book(long id, String title) {
    var out = new LinkedHashMap<String, Object>();
    out.put("textbookId", id);
    out.put("title", title);
    out.put("units", jdbc.query("SELECT key_id, unit, answers FROM easy_textbook_keys WHERE textbook_id = ? ORDER BY key_id",
        (row, n) -> Map.of("keyId", row.getLong(1), "unit", row.getString(2), "answerCount", parse(row.getString(3)).size()), id));
    out.put("students", jdbc.query("""
        SELECT s.student_id, s.name FROM easy_textbook_students t JOIN easy_students s ON s.student_id = t.student_id
        WHERE t.textbook_id = ? ORDER BY s.student_id""",
        (row, n) -> Map.of("studentId", row.getLong(1), "displayName", CoordinatorService.maskName(row.getString(2))), id));
    return out;
  }

  private static List<Map<String, String>> rows(Map<String, String> answers) {
    return answers.entrySet().stream().map(e -> Map.of("no", e.getKey(), "answer", e.getValue())).toList();
  }

  private static Map<String, String> parse(String json) {
    var out = new LinkedHashMap<String, String>();
    for (JsonNode row : JSON.readTree(json)) out.put(row.path("no").asString(), row.path("answer").asString());
    return out;
  }

  private static String name(String raw, String label) {
    String text = raw.strip();
    if (text.isEmpty() || text.length() > MAX_NAME || normal(text).length() > MAX_NAME)
      throw new IllegalArgumentException(label + "을 1~" + MAX_NAME + "자로 적어 주세요.");
    return text;
  }

  /* ---------------- 채점 ---------------- */

  /**
   * 등록된 정답과 학생 답을 맞춰 본다. 고르는 문제(번호·기호)는 서버가 가리고, 쓰는 문제는 글자가 같으면 정답, 다르면 AI의 판정을 따른다.
   * 답안지에 없는 번호, 못 읽은 답은 틀린 것으로 치지 않고 「확인 필요」로 뺀다.
   */
  static Graded grade(Map<String, String> answers, JsonNode items) {
    var byNo = new LinkedHashMap<String, Map.Entry<String, String>>();
    answers.entrySet().forEach(e -> byNo.put(normal(e.getKey()), e));
    var seen = new TreeMap<String, String>();
    var wrong = new ArrayList<Map<String, Object>>();
    var check = new ArrayList<Map<String, Object>>();
    int correct = 0;
    for (JsonNode item : items) {
      String no = item.path("no").asString("").strip();
      if (no.isEmpty()) throw new IllegalArgumentException("문항 번호(no)가 필요합니다.");
      if (seen.put(normal(no), no) != null)
        throw new IllegalArgumentException("같은 번호가 두 번 있습니다: " + no + ". 답안지의 번호(예: A-1)대로 구분해 주세요.");
      var known = byNo.get(normal(no));
      if (known == null) {
        check.add(Map.of("no", no, "reason", "답안지에 없는 번호"));
        continue;
      }
      String answer = known.getValue();
      String student = item.path("studentAnswer").asString("").strip();
      String verdict = verdict(answer, student, item.path("verdict").asString(""));
      if (RIGHT.equals(verdict)) {
        correct++;
      } else if (CHECK.equals(verdict)) {
        check.add(Map.of("no", known.getKey(), "reason", student.isEmpty() ? "학생 답을 읽지 못함" : "판정이 필요함"));
      } else {
        String said = item.path("reason").asString("").strip();
        var row = new LinkedHashMap<String, Object>();
        row.put("no", known.getKey());
        row.put("topic", item.path("topic").asString("").strip());
        row.put("reason", (student.isEmpty() ? "답을 쓰지 않음" : "학생 답 " + student) + " · 정답 " + answer + (said.isEmpty() ? "" : " · " + said));
        wrong.add(row);
      }
    }
    var missing = byNo.entrySet().stream().filter(e -> !seen.containsKey(e.getKey())).map(e -> e.getValue().getKey()).toList();
    return new Graded(correct + wrong.size(), correct, wrong, check, missing, String.join("|", seen.keySet()));
  }

  static String verdict(String answer, String student, String said) {
    String model = said.replaceAll("\\s", "");
    if ("확인필요".equals(model)) return CHECK;
    if (student.isEmpty()) return WRONG.equals(model) ? WRONG : CHECK;
    if (written(answer).equals(written(student))) return RIGHT;
    Set<String> right = choices(answer);
    Set<String> chosen = right == null ? null : choices(student);
    if (chosen != null) {
      if (right.equals(chosen) || marks(right).equals(marks(chosen))) return RIGHT;
      return digits(right) == digits(chosen) ? WRONG : CHECK; // 번호로 묻는데 기호로 쓴 답은 가리지 않는다
    }
    // 고르는 답을 다르게 적은 것(13, 잘 안 보임)은 틀렸다고 하지 않는다. 기호 자리에 낱말을 쓴 것(a → the)은 판정을 따른다.
    if (right != null && WRONG.equals(model) && (digits(right) || !student.matches("[A-Za-z' ]{2,}"))) return CHECK;
    return RIGHT.equals(model) ? RIGHT : WRONG.equals(model) ? WRONG : CHECK;
  }

  /**
   * ③ · 3번 · 1,4 · b · O 처럼 고르는 답이면 고른 것의 묶음, 아니면 null.
   * 순서나 짝이 있는 답((1) F (2) T · T, F, T · b, A)은 묶음으로 보면 뒤바뀐 답도 맞게 되므로 고르는 답으로 치지 않는다.
   */
  private static Set<String> choices(String answer) {
    var out = new TreeSet<String>();
    String text = Normalizer.normalize(answer.replaceAll("[①-⑨]", " $0 "), Normalizer.Form.NFKC).replace("번", " ").strip();
    for (String part : text.split("[\\s,·/&+()]+")) {
      if (part.isEmpty()) continue;
      if (!part.matches("[0-9a-zA-Z]") || !out.add(part)) return null;
    }
    boolean paired = out.stream().map(TextbookKeys::kind).distinct().count() > 1;
    boolean trueFalse = out.size() > 1 && out.stream().allMatch(one -> "OXTF".contains(one.toUpperCase(Locale.ROOT)));
    if (out.isEmpty() || paired || trueFalse) return null;
    return new TreeSet<>(out.stream().map(one -> one.toLowerCase(Locale.ROOT)).toList());
  }

  private static int kind(String one) {
    char c = one.charAt(0);
    return Character.isDigit(c) ? 0 : Character.isLowerCase(c) ? 1 : 2;
  }

  private static boolean digits(Set<String> chosen) {
    return Character.isDigit(chosen.iterator().next().charAt(0));
  }

  /** 맞음 표시 T·O·0, 틀림 표시 F·X는 같은 뜻으로 본다. */
  private static Set<String> marks(Set<String> chosen) {
    if (chosen.size() != 1) return chosen;
    String one = chosen.iterator().next();
    return "to0".contains(one) ? Set.of("o") : "fx".contains(one) ? Set.of("x") : chosen;
  }

  private static String written(String answer) {
    return Normalizer.normalize(answer, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace('’', '\'').replace('‘', '\'')
        .replaceAll("\\s+", " ").replaceAll("[\\s.?!]+$", "").strip();
  }

  /** 제목·단원·번호를 맞춰 볼 때만 쓰는 꼴: 띄어쓰기와 대소문자를 없앤다. 붙임표는 남긴다(1-1과 11은 다르다). */
  static String normal(String text) {
    return Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
  }

  static List<Long> studentIds(JsonNode a) {
    Collection<Long> out = new TreeSet<>();
    a.path("studentIds").forEach(one -> out.add(one.asLong()));
    return List.copyOf(out);
  }
}
