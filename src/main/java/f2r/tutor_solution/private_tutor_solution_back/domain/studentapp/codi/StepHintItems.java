package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Hint;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Item;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Slip;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Task;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentPracticeService.Group;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipInputStream;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.parser.ParseSettings;
import org.jsoup.parser.Parser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 「코디와 연습」의 단계별 힌트 묶음(원장 화면 승인 2026-12-29). 문항은 공개 저장소에 두지 않고, 제작소의 이 작업 하나에서 사람이 승인한 판만 읽는다.
 * 승인된 판이 없거나 파일이 잘못되면 이 묶음만 비고 다른 연습은 그대로 된다.
 */
@Slf4j
@Component
class StepHintItems {
  static final String PROJECT = "ai-agent-part1";
  static final String WORK = "F2R_APP_STEP_HINT";
  static final Bundle EMPTY = new Bundle(List.of(), List.of());
  private static final String FORMAT = "f2r-hints/1";
  private static final long MAX_FILE = 20L * 1024 * 1024;
  private static final int MAX_TEXT = 60 * 1024 * 1024;
  private static final String APPROVED_SQL = """
      SELECT f.storage_key, f.sha256 FROM studio_items i
      JOIN studio_revisions r ON r.id=i.approved_id AND r.project_id=i.project_id AND r.item_key=i.item_key
      JOIN studio_files f ON f.id=r.file_id AND f.project_id=r.project_id
      WHERE i.project_id=? AND i.item_key=? AND f.extension='zip'
      """;
  private static final Set<String> TAGS = Set.of(("figure figcaption svg defs marker g path polyline polygon rect circle line text table thead tbody tr th td "
      + "div p span mark br math mrow mn mo mi mtext msup msub mfrac msqrt mover mpadded mtable mtr mtd mspace msubsup").split(" "));
  private static final Set<String> ATTRIBUTES = Set.of(("class viewbox width height role aria-label font-size font-family font-style stroke-width stroke-dasharray id "
      + "refx refy markerwidth markerheight orient d fill x y x1 y1 x2 y2 rx points cx cy r stroke text-anchor marker-end xmlns lspace rspace stretchy form fence "
      + "columnalign accent mathvariant colspan rowspan").split(" "));

  record Bundle(List<Group> groups, List<Item> items) {}

  private record Loaded(String sha, Bundle bundle) {}

  private final JdbcTemplate jdbc;
  private final FileStorage storage;
  private final boolean open;
  private volatile Loaded loaded = new Loaded("", EMPTY);

  StepHintItems(JdbcTemplate jdbc, FileStorage storage, @Value("${buildit.student-codi.step-hint-open:false}") boolean open) {
    this.jdbc = jdbc;
    this.storage = storage;
    this.open = open;
  }

  /** 모두에게 열었는지. 열기 전에는 시험 학생만 본다. */
  boolean open() {
    return open;
  }

  /** 지금 승인된 판. 판이 바뀌면 배포 없이 다음 요청부터 새 문항을 쓴다. */
  Bundle bundle() {
    try {
      var rows = jdbc.queryForList(APPROVED_SQL, PROJECT, WORK);
      if (rows.isEmpty()) return EMPTY;
      String sha = (String) rows.getFirst().get("sha256");
      var now = loaded;
      if (now.sha().equals(sha)) return now.bundle();
      synchronized (this) {
        if (!loaded.sha().equals(sha)) loaded = new Loaded(sha, load((String) rows.getFirst().get("storage_key")));
        return loaded.bundle();
      }
    } catch (IOException | RuntimeException e) {
      log.warn("단계별 힌트 묶음을 읽지 못해 숨깁니다: {}", e.getClass().getSimpleName());
      return EMPTY;
    }
  }

  /** 내용이 잘못된 판은 고친 판이 승인될 때까지 비워 둔다(요청마다 다시 읽지 않는다). 저장소를 못 읽은 것은 다음 요청에 다시 읽는다. */
  private Bundle load(String storageKey) throws IOException {
    byte[] zip = storage.readSingleLimited(storageKey, "UNKNOWN", MAX_FILE);
    try {
      return parse(zip);
    } catch (IOException | RuntimeException e) {
      log.warn("단계별 힌트 묶음의 내용이 잘못되어 숨깁니다: {}", e.getMessage());
      return EMPTY;
    }
  }

  static Bundle parse(byte[] zip) throws IOException {
    var json = JsonMapper.builder().build();
    var units = new TreeMap<String, JsonNode>();
    try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
      int left = MAX_TEXT;
      for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
        if (!e.getName().endsWith(".json")) continue;
        byte[] text = in.readNBytes(left + 1);
        left -= text.length;
        if (left < 0) throw new IllegalArgumentException("묶음이 너무 큽니다");
        units.put(e.getName(), json.readTree(text));
      }
    }
    var groups = new ArrayList<Group>();
    var items = new ArrayList<Item>();
    var ids = new HashSet<String>();
    for (var file : units.values()) {
      if (!FORMAT.equals(file.path("format").asString(""))) throw new IllegalArgumentException("모르는 자료 형식");
      var unit = file.path("unit");
      String key = need(unit, "key");
      var areas = new HashSet<Integer>();
      for (var area : unit.path("areas")) {
        areas.add(area.path("no").asInt());
        groups.add(new Group(key + "-a" + area.path("no").asInt(), need(unit, "subject"), need(unit, "grade") + " " + need(unit, "subject") + " · " + need(unit, "name"),
            need(area, "name"), area.path("todo").asString(""), List.of(), "비슷한 문제", null, null));
      }
      for (var node : file.path("items")) {
        var item = item(json, key, node);
        if (!ids.add(item.id()) || item.id().length() > 30 || !areas.contains(node.path("area").asInt()) || item.level() < 1 || item.level() > 3
            || item.hints().isEmpty() || item.hints().size() > 3) throw new IllegalArgumentException("문항 모양이 다름: " + item.id());
        items.add(item);
      }
    }
    groups.removeIf(g -> items.stream().noneMatch(i -> i.group().equals(g.id())));
    return new Bundle(List.copyOf(groups), List.copyOf(items));
  }

  private static Item item(JsonMapper json, String unit, JsonNode n) {
    String group = unit + "-a" + n.path("area").asInt();
    var slip = n.path("slip");
    var slips = slip.path("say").asString("").isBlank() ? List.<Slip>of() : List.of(new Slip(slip.path("choice").asInt(), slip.path("say").asString("")));
    var steps = new ArrayList<Map<String, Object>>();
    for (var s : n.path("steps")) {
      steps.add(s.has("table") ? Map.of("table", s.path("table").valueStream().map(row -> row.valueStream().map(c -> c.asString("")).toList()).toList())
          : Map.of("title", s.path("title").asString(""), "text", s.path("text").asString("")));
    }
    var hints = n.path("hints").valueStream().map(h -> new Hint(need(h, "name"), need(h, "text"))).toList();
    var again = n.path("again");
    return new Item(need(n, "id"), group, n.path("level").asInt(), null, null, null, null, null, task(n, slips, steps.isEmpty() ? null : List.copyOf(steps)),
        again.isObject() ? task(again, List.of(), null) : null, group, Map.of(), hints);
  }

  private static Task task(JsonNode n, List<Slip> slips, List<Map<String, Object>> steps) {
    var choices = n.path("choices").valueStream().map(c -> need(c, "text")).toList();
    int answer = n.path("answer").asInt();
    if (choices.size() != 5 || answer < 1 || answer > 5) throw new IllegalArgumentException("보기나 정답이 다름: " + n.path("id").asString(""));
    String figure = clean(n.path("figureHtml").asString(""));
    var view = n.path("view").valueStream().map(v -> v.asString("")).toList();
    return new Task(need(n, "stem"), String.join("\n", n.path("explain").valueStream().map(e -> e.asString("")).toList()), answer, slips, choices,
        figure.isEmpty() ? null : figure, view.isEmpty() ? null : view, steps);
  }

  private static String need(JsonNode n, String field) {
    String value = n.path(field).asString("");
    if (value.isBlank()) throw new IllegalArgumentException(field + "이(가) 비었습니다");
    return value;
  }

  /** 그림·표·수식에 쓰는 태그와 속성만 남긴다. 주소는 같은 그림 안(url(#이름))만 가리킬 수 있다. */
  static String clean(String html) {
    if (html.isBlank()) return "";
    var doc = Document.createShell("");
    doc.outputSettings().prettyPrint(false);
    Parser.htmlParser().settings(ParseSettings.preserveCase).parseFragmentInput(html, new Element("div"), "").forEach(doc.body()::appendChild);
    clean(doc.body());
    return doc.body().html().strip();
  }

  private static void clean(Element parent) {
    for (Node child : List.copyOf(parent.childNodes())) {
      if (child instanceof Element e) {
        if (!TAGS.contains(e.normalName())) {
          e.remove();
          continue;
        }
        for (var a : List.copyOf(e.attributes().asList())) {
          String value = a.getValue().toLowerCase(Locale.ROOT).replaceAll("\\s", "");
          if (!ATTRIBUTES.contains(a.getKey().toLowerCase(Locale.ROOT)) || value.contains("url(") && !value.matches("url\\(#[a-z0-9_-]+\\)")) e.removeAttr(a.getKey());
        }
        clean(e);
      } else if (!(child instanceof TextNode)) {
        child.remove();
      }
    }
  }
}
