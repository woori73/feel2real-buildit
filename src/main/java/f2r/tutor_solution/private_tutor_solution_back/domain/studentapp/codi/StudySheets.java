package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

/**
 * 채점할 수 있는 문항표({@code resources/sheets/*.json}). 문항 번호(id)에서 마지막 마디를 뺀 것이 한 쪽(sheet)이다: {@code 1-1-ma2-3} → {@code 1-1-ma2}.
 * 모양은 docs/codi/STUDY_SHEETS.md. 번호가 {@code check-}로 시작하면 앱에서 푸는 확인 시험이라 문제·보기·정답·풀이가 모두 있어야 한다.
 */
@Component
public class StudySheets {
  static final String CHECK = "check-";
  static final List<String> SUBJECTS = List.of("국어", "수학", "영어", "통합사회", "통합과학");
  static final String CHOICES = "①②③④⑤";

  record Item(String id, String subject, String tag, int level, String answer, String html, List<String> choices, String solution) {
    String no(String sheet) { return id.substring(sheet.length() + 1); }
  }
  record Grade(int grade, int low, int high) {}

  private final Map<String, List<Item>> sheets = new LinkedHashMap<>();
  private final Map<String, List<String>> before = new LinkedHashMap<>();
  private final Map<String, List<Grade>> grades = new LinkedHashMap<>();
  private final Map<String, Integer> minutes = new LinkedHashMap<>();
  private final Map<String, List<Integer>> audience = new LinkedHashMap<>();

  public StudySheets() throws IOException {
    this(new PathMatchingResourcePatternResolver().getResources("classpath*:sheets/*.json"));
  }

  StudySheets(Resource... files) throws IOException {
    var json = new ObjectMapper();
    for (Resource file : files) {
      try (var in = file.getInputStream()) {
        read(json.readTree(in), file.getFilename());
      }
    }
  }

  private void read(JsonNode root, String file) {
    Set<String> seen = new LinkedHashSet<>();
    var school = new ArrayList<Integer>();
    root.path("for").forEach(g -> school.add(g.asInt()));
    for (JsonNode n : root.path("items")) {
      var choices = new ArrayList<String>();
      n.path("choices").forEach(c -> choices.add(c.asText()));
      var item = new Item(n.path("id").asText(), n.path("subject").asText(), n.path("tag").asText().strip(), n.path("level").asInt(),
          n.path("answer").asText(), n.path("html").asText(), List.copyOf(choices), n.path("solution").asText());
      boolean check = item.id().startsWith(CHECK);
      if (!item.id().matches("[a-z0-9]+(-[a-z0-9]+){2,5}") || item.id().length() > 50 || !seen.add(item.id()) || item.tag().isEmpty() || item.tag().length() > 100
          || !SUBJECTS.contains(item.subject())
          || check && (item.html().isBlank() || item.solution().isBlank() || item.choices().size() != 5 || item.answer().length() != 1 || !CHOICES.contains(item.answer()))) {
        throw new IllegalStateException("문항표 " + file + "의 " + item.id() + " 문항을 읽을 수 없습니다.");
      }
      String sheet = item.id().substring(0, item.id().lastIndexOf('-'));
      sheets.computeIfAbsent(sheet, k -> new ArrayList<>()).add(item);
      audience.put(sheet, school);
    }
    for (JsonNode n : root.path("before")) {
      var list = new ArrayList<String>();
      n.path("before").forEach(b -> list.add(b.asText().strip()));
      before.put(key(n.path("subject").asText(), n.path("tag").asText().strip()), list);
    }
    for (JsonNode n : root.path("grades")) {
      var list = grades.computeIfAbsent(n.path("subject").asText(), k -> new ArrayList<>());
      var g = new Grade(n.path("grade").asInt(), n.path("low").asInt(), n.path("high").asInt());
      if (n.path("correct").asInt(-1) != list.size() || g.low() < 1 || g.low() > g.grade() || g.grade() > g.high() || g.high() > 9) {
        throw new IllegalStateException("문항표 " + file + "의 예상 등급표가 맞지 않습니다.");
      }
      list.add(g);
    }
    root.path("minutes").properties().forEach(e -> minutes.put(e.getKey(), e.getValue().asInt()));
  }

  static String key(String subject, String tag) { return subject + "|" + tag; }

  /** 한 쪽의 문항. 없으면 빈 목록. */
  List<Item> items(String sheet) { return sheets.getOrDefault(sheet, List.of()); }
  public boolean has(String sheet) { return sheets.containsKey(sheet); }
  /** 그 학년(7~12)이 앱에서 푸는 확인 시험. 문항표에 학년({@code for})이 없으면 모두에게 보인다. */
  List<String> checks(int grade) {
    return sheets.keySet().stream().filter(s -> s.startsWith(CHECK) && (audience.get(s).isEmpty() || audience.get(s).contains(grade))).toList();
  }
  int minutes(String subject) { return minutes.getOrDefault(subject, 20); }
  List<String> before(String subject, String tag) { return before.getOrDefault(key(subject, tag), List.of()); }
  /** 맞은 수마다의 예상 등급. 등급표는 10문항 시험 기준이라 문항 수가 다르면 비운다. */
  List<Grade> grades(String subject, int items) {
    var list = grades.getOrDefault(subject, List.of());
    return list.size() == items + 1 ? list : List.of();
  }
}
