package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 학원의 AI가 쓴 영어 지문 분석·문항이나 다른 과목 한 벌(sheet)을 받아 해설서와 워크북·기출예상문제지로 만들어 보관한다.
 * 글은 학원의 AI가 쓰고 서버는 검사·조판·보관만 한다(서버 AI 비용 없음). 자기 학원 것만 보인다.
 */
@Service
@RequiredArgsConstructor
public class StudyPackService {
  public static final String PATH = "/codi/study-packs/";
  static final String ENGLISH = "ENGLISH";
  private static final int MAX_INPUT = 400_000;
  private static final List<String> PARTS = List.of("guide", "profile", "pack", "sheet");
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final JdbcTemplate jdbc;
  private final CodiProductionUsage accounts;
  private final StudyPackRenderer renderer;
  private final SchoolPresetService presets;

  /** 작성 방법. 학교 기출 분석은 PRESET, 영어 해설서는 GUIDE, 영어 워크북·기출예상문제는 WORKBOOK, 수학·국어·사회·과학 한 벌은 SUBJECT. */
  public Map<String, Object> howTo(String part) {
    if ("SUBJECT".equals(part)) {
      return Map.of("part", part, "manual", renderer.resource("SUBJECTS.md") + difficulty(), "sample", JSON.readTree(renderer.resource("sample_subject.json")),
          "note", "manual의 파일·명령 이야기는 f2r_study_pack_save가 대신합니다. 견본과 같은 모양의 JSON을 sheet로 넘기세요."
              + " image 칸은 쓸 수 없으니 그림은 graph·shape로 그립니다.");
    }
    if ("PRESET".equals(part)) {
      return Map.of("part", part, "manual", renderer.resource("PRESET.md"), "sample", JSON.readTree(renderer.resource("sample_preset.json")),
          "note", "견본과 같은 모양의 JSON을 f2r_school_preset_save의 preset으로 넘기세요. 기출 원문과 학생 정보는 넣지 않습니다.");
    }
    boolean workbook = "WORKBOOK".equals(part);
    return Map.of("part", workbook ? "WORKBOOK" : "GUIDE",
        "manual", workbook ? renderer.resource("WORKBOOK.md") + difficulty() : renderer.resource("FORMAT.md"),
        "sample", JSON.readTree(renderer.resource(workbook ? "sample_pack.json" : "sample.json")),
        "note", "manual의 파일·명령 이야기는 f2r_study_pack_save가 대신합니다. guide·profile·pack을 그대로 넘기세요.");
  }

  /** 문제를 만드는 작성법에는 과목을 가리지 않고 공개 오답률 기준을 붙인다. */
  private String difficulty() {
    return "\n\n" + renderer.resource("DIFFICULTY.md");
  }

  /** 새로 만들거나, packId가 있으면 그 판에서 넘긴 부분만 바꿔 새 판을 만든다. */
  public Map<String, Object> save(AuthenticatedPrincipal p, JsonNode args, String base) {
    long academy = accounts.account(p).academyId();
    ObjectNode input = JSON.createObjectNode();
    String previous = args.path("packId").asString(null);
    if (previous != null) {
      JsonNode old = JSON.readTree((String) row(academy, previous).get("input_json"));
      if (old.has("items")) throw new IllegalArgumentException("여러 지문을 묶은 문제지는 지문 자료를 고친 뒤 다시 묶어 주세요.");
      PARTS.stream().filter(old::has).forEach(part -> input.set(part, old.get(part)));
      if (old.has("pack")) input.set("before", old.get("pack").deepCopy());
      if (old.has("sheet")) input.set("before", old.get("sheet").deepCopy());
    }
    for (String part : PARTS) {
      if (args.hasNonNull(part)) input.set(part, args.get(part));
    }
    boolean subject = input.has("sheet");
    if (subject && input.has("guide")) throw new IllegalArgumentException("영어 지문 자료와 과목 자료(sheet)는 따로 만들어 주세요.");
    if (subject && previous != null && args.hasNonNull("sheet")) {
      ObjectNode sheet = input.get("before").deepCopy().asObject();
      args.get("sheet").properties().forEach(part -> sheet.set(part.getKey(), part.getValue()));
      input.set("sheet", sheet);
    }
    if (args.hasNonNull("questions")) replaceQuestions(input, args.get("questions"));
    if (args.hasNonNull("presetId")) {
      ObjectNode profile = presets.profile(academy, args.get("presetId").asString(""));
      if (args.get("profile") instanceof ObjectNode more) SchoolPresetService.merge(profile, more);
      // 지문 하나의 문항 구성은 쓴 문항에서 정한다. 한 벌의 구성은 presetCheck가 견준다.
      var recipe = profile.putArray("recipe");
      input.at("/pack/questions").forEach(q -> recipe.add(q.path("pattern").asString("")));
      input.set("profile", profile);
    }
    if (!subject && !input.has("guide")) throw new IllegalArgumentException("guide(지문 분석)나 sheet(과목 한 벌)가 필요합니다.");
    ObjectNode kept = input.deepCopy();
    kept.remove("before");
    String json = JSON.writeValueAsString(kept);
    if (json.length() > MAX_INPUT) throw new IllegalArgumentException("내용이 너무 깁니다. 한 지문이나 한 단원씩 나누어 만들어 주세요.");
    String hash = sha256(json);
    var same = existing(academy, hash);
    if (same.isPresent()) return result(same.get(), List.of(), base);

    JsonNode made = renderer.render(input);
    if (!made.path("problems").isEmpty()) return refused(made);
    var saved = insert(p, academy, hash, subject ? kept.at("/sheet/subject").asString("") : ENGLISH, json,
        kept.at(subject ? "/sheet/title" : "/guide/title_ko").asString(""),
        kept.has("profile") ? kept.at("/profile/school").asString("") : null, made, previous);
    return compared(result(saved, JSON.convertValue(made.get("changed"), List.class), base), made);
  }

  /** 프리셋의 기출과 다른 점을 함께 알려 준다. 틀린 것이 아니라 확인할 거리다. */
  private static Map<String, Object> compared(Map<String, Object> out, JsonNode made) {
    if (!made.path("compare").isEmpty()) out.put("presetCheck", made.get("compare"));
    return out;
  }

  /** 저장해 둔 여러 지문에서 문항을 골라 한 벌의 기출예상문제지로 묶는다. 출제 방식은 presetId가 있으면 그 프리셋, 없으면 첫 자료의 것을 쓴다. */
  public Map<String, Object> exam(AuthenticatedPrincipal p, JsonNode args, String base) {
    long academy = accounts.account(p).academyId();
    if (args.path("packs").isEmpty()) throw new IllegalArgumentException("묶을 자료(packs)를 골라 주세요.");
    ObjectNode input = JSON.createObjectNode().put("title", args.path("title").asString("기출예상문제"));
    ArrayNode items = input.putArray("items");
    if (args.hasNonNull("presetId")) input.set("profile", presets.profile(academy, args.get("presetId").asString("")));
    for (JsonNode pick : args.get("packs")) {
      JsonNode source = JSON.readTree((String) row(academy, pick.path("packId").asString("")).get("input_json"));
      if (!source.has("pack")) throw new IllegalArgumentException("문항이 없는 자료가 있습니다. 기출예상문제까지 만든 자료만 묶을 수 있습니다.");
      if (!input.has("profile")) input.set("profile", source.get("profile"));
      ObjectNode item = items.addObject();
      item.set("guide", source.get("guide"));
      item.set("pack", source.get("pack"));
      if (pick.hasNonNull("questions")) item.set("questions", pick.get("questions"));
    }
    if (args.hasNonNull("points")) input.set("points", args.get("points"));
    String json = JSON.writeValueAsString(input);
    String hash = sha256(json);
    var same = existing(academy, hash);
    if (same.isPresent()) return result(same.get(), List.of(), base);
    JsonNode made = renderer.render(input);
    if (!made.path("problems").isEmpty()) return refused(made);
    var out = result(insert(p, academy, hash, ENGLISH, json, input.get("title").asString(), input.at("/profile/school").asString(""), made, null),
        List.of(), base);
    out.put("questionCount", made.get("count").asInt());
    if (made.hasNonNull("total")) out.put("totalPoints", made.get("total").asDouble());
    return compared(out, made);
  }

  private static Map<String, Object> refused(JsonNode made) {
    return Map.of("ok", false, "problems", made.get("problems"),
        "next", "problems를 고쳐 다시 저장하세요. 아직 아무것도 저장하지 않았습니다.");
  }

  private Map<String, Object> insert(AuthenticatedPrincipal p, long academy, String hash, String subject, String json, String title,
      String school, JsonNode made, String previous) {
    String id = UUID.randomUUID().toString();
    try {
      jdbc.update("""
          INSERT INTO study_packs (pack_id, academy_id, user_id, subject, title, school, input_hash, input_json,
                                   guide_html, workbook_html, previous_id, created_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """, id, academy, p.userId(), cut(subject, 20), cut(title, 200), school == null ? null : cut(school, 100), hash, json,
          made.path("guideHtml").asString(null), made.path("workbookHtml").asString(null), previous,
          LocalDateTime.now(Clock.systemUTC()));
    } catch (DuplicateKeyException sameMoment) {
      return existing(academy, hash).orElseThrow(() -> sameMoment);
    }
    return row(academy, id);
  }

  /** packId가 없으면 최근 30개 목록, 있으면 고칠 수 있게 입력 내용까지 돌려준다. */
  public Map<String, Object> read(AuthenticatedPrincipal p, String packId, String base) {
    long academy = accounts.account(p).academyId();
    if (packId == null || packId.isBlank()) {
      return Map.of("packs", jdbc.queryForList("""
          SELECT pack_id, subject, title, school, previous_id, created_at, guide_html IS NOT NULL AS has_guide,
                 workbook_html IS NOT NULL AS has_workbook
          FROM study_packs WHERE academy_id=? ORDER BY created_at DESC, pack_id LIMIT 30
          """, academy).stream().map(r -> summary(r, base)).toList());
    }
    var row = row(academy, packId);
    var out = summary(row, base);
    out.put("input", JSON.readTree((String) row.get("input_json")));
    return out;
  }

  /** 화면에 보일 완성본. 다른 학원 것이거나 없으면 비어 있다. */
  public Optional<String> html(AuthenticatedPrincipal p, String packId, boolean workbook) {
    return find(accounts.account(p).academyId(), packId)
        .map(r -> (String) r.get(workbook ? "workbook_html" : "guide_html"));
  }

  /** 한글에서 고칠 수 있는 문제지나 정답·해설 파일. 저장한 내용에서 그때그때 조판한다. */
  public Optional<HwpxFile> hwpx(AuthenticatedPrincipal p, String packId, boolean answer) {
    return find(accounts.account(p).academyId(), packId).filter(StudyPackService::hasHwpx).map(row -> {
      ObjectNode input = JSON.readTree((String) row.get("input_json")).asObject();
      JsonNode made = renderer.render(input.put("hwpx", answer ? "answer" : "exam"));
      if (!made.path("problems").isEmpty()) {
        throw new IllegalArgumentException(String.join("\n", JSON.convertValue(made.get("problems"), String[].class)));
      }
      String name = row.get("title") + (answer ? " 정답과 해설" : " 문제지") + ".hwpx";
      return new HwpxFile(name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " "), Base64.getDecoder().decode(made.get("data").asString()));
    });
  }

  public record HwpxFile(String name, byte[] bytes) {}

  /** 문항이 있어야 하고, 그림이 든 과목 문항은 아직 한글 파일로 만들지 못한다. */
  private static boolean hasHwpx(Map<String, Object> row) {
    JsonNode input = JSON.readTree((String) row.get("input_json"));
    if (!input.has("sheet")) return input.has("pack") || input.has("items");
    for (JsonNode item : input.at("/sheet/exam/items")) {
      for (JsonNode block : item.path("show")) {
        if (block.has("graph") || block.has("shape") || block.has("image")) return false;
      }
    }
    return true;
  }

  private static void replaceQuestions(ObjectNode input, JsonNode edits) {
    if (input.has("sheet")) {
      replaceItems(input, edits);
      return;
    }
    if (!input.has("pack")) throw new IllegalArgumentException("questions는 packId로 고칠 때만 쓸 수 있습니다.");
    ObjectNode pack = input.get("pack").deepCopy().asObject();
    ArrayNode questions = pack.withArray("questions");
    for (JsonNode edit : edits) {
      String id = edit.path("id").asString("");
      int at = -1;
      for (int i = 0; i < questions.size(); i++) if (id.equals(questions.get(i).path("id").asString(null))) at = i;
      if (at < 0) throw new IllegalArgumentException("고칠 문항 「" + id + "」이 없습니다.");
      questions.set(at, edit);
    }
    input.set("pack", pack);
  }

  /** 과목 판의 문항은 번호(no)로 고친다. */
  private static void replaceItems(ObjectNode input, JsonNode edits) {
    ObjectNode sheet = input.get("sheet").deepCopy().asObject();
    if (!(sheet.at("/exam/items") instanceof ArrayNode items)) throw new IllegalArgumentException("고칠 문항이 없습니다.");
    for (JsonNode edit : edits) {
      int no = edit.path("no").asInt(0);
      if (no < 1 || no > items.size()) throw new IllegalArgumentException("questions에는 고칠 문항의 번호(no)가 필요합니다. 1~" + items.size() + "번이 있습니다.");
      ObjectNode item = edit.deepCopy().asObject();
      item.remove("no");
      items.set(no - 1, item);
    }
    input.set("sheet", sheet);
  }

  private Map<String, Object> result(Map<String, Object> row, List<?> changed, String base) {
    var out = summary(row, base);
    out.put("ok", true);
    out.put("changed", changed);
    out.put("next", "guideUrl과 (있으면) workbookUrl을 그대로 알려 주세요. 원장이 F2R에 로그인해 열고 「인쇄 · PDF 저장」을 누릅니다."
        + " 한글 파일을 원하면 examHwpxUrl(문제지)과 answerHwpxUrl(정답·해설)을 줍니다. 누르면 한글에서 고칠 수 있는 파일을 받습니다."
        + " 고칠 때는 이 packId와 바꿀 부분만 보냅니다. 정답이 하나뿐인지는 서버가 확인하지 못하니 직접 풀어 확인하세요.");
    return out;
  }

  private static Map<String, Object> summary(Map<String, Object> row, String base) {
    var out = new LinkedHashMap<String, Object>();
    String id = (String) row.get("pack_id");
    out.put("packId", id);
    out.put("subject", row.get("subject"));
    out.put("title", row.get("title"));
    if (row.get("school") != null) out.put("school", row.get("school"));
    if (row.get("previous_id") != null) out.put("previousId", row.get("previous_id"));
    out.put("createdAt", row.get("created_at") + "Z");
    if (((Number) row.get("has_guide")).intValue() == 1) out.put("guideUrl", base + PATH + id);
    if (((Number) row.get("has_workbook")).intValue() == 1) out.put("workbookUrl", base + PATH + id + "/workbook");
    if (row.containsKey("input_json") && hasHwpx(row)) {
      out.put("examHwpxUrl", base + PATH + id + "/exam.hwpx");
      out.put("answerHwpxUrl", base + PATH + id + "/answer.hwpx");
    }
    return out;
  }

  private Map<String, Object> row(long academy, String id) {
    return find(academy, id).orElseThrow(() -> new IllegalArgumentException("이 학원에서 만든 자료를 찾지 못했습니다."));
  }

  private Optional<Map<String, Object>> find(long academy, String id) {
    return jdbc.queryForList("SELECT s.*, guide_html IS NOT NULL AS has_guide, workbook_html IS NOT NULL AS has_workbook FROM study_packs s"
        + " WHERE academy_id=? AND pack_id=?", academy, id).stream().findFirst();
  }

  private Optional<Map<String, Object>> existing(long academy, String hash) {
    return jdbc.queryForList("SELECT s.*, guide_html IS NOT NULL AS has_guide, workbook_html IS NOT NULL AS has_workbook FROM study_packs s"
        + " WHERE academy_id=? AND input_hash=?", academy, hash).stream().findFirst();
  }

  private static String cut(String text, int max) {
    return text.length() <= max ? text : text.substring(0, max);
  }

  private static String sha256(String text) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
