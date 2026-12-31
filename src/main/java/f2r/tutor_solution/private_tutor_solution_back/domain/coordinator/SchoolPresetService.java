package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.AssistantIntentAnalyzer;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 학교 프리셋. 학원의 AI가 받은 기출을 분석해 적은 출제 방식·시험지 모양을 보관하고, 사용자가 고쳐 달라고 한 내용을 그 위에 겹쳐 쓴다.
 * 서버는 검사와 보관만 한다. 자기 학원 것만 보인다.
 */
@Service
@RequiredArgsConstructor
public class SchoolPresetService {
  private static final int MAX_JSON = 100_000;
  private static final List<String> CHANGES = List.of("layout", "spec", "rules");
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final JdbcTemplate jdbc;
  private final CodiProductionUsage accounts;
  private final StudyPackRenderer renderer;

  /** 새로 저장하거나(학교·과목이 같으면 고쳐 저장), presetId가 있으면 넘긴 칸만 바꾼다. remove면 목록에서 뺀다. */
  public Map<String, Object> save(AuthenticatedPrincipal p, JsonNode args) {
    long academy = accounts.account(p).academyId();
    String id = args.path("presetId").asString(null);
    var now = LocalDateTime.now(Clock.systemUTC());
    if (id != null && args.path("remove").asBoolean(false)) {
      row(academy, id);
      jdbc.update("UPDATE school_presets SET removed_at=? WHERE academy_id=? AND preset_id=?", now, academy, id);
      return Map.of("ok", true, "removed", id, "next", "목록에서 뺐습니다. 같은 학교·과목으로 다시 저장하면 수정 기록과 함께 돌아옵니다.");
    }
    if (!(args.get("preset") instanceof ObjectNode given)) throw new IllegalArgumentException("기출에서 확인한 내용(preset)이 필요합니다.");
    ObjectNode preset = id == null ? JSON.createObjectNode() : JSON.readTree((String) row(academy, id).get("preset_json")).asObject();
    given.properties().forEach(e -> preset.set(e.getKey(), e.getValue()));
    if (!preset.hasNonNull("subject")) preset.put("subject", "영어");
    if (!preset.has("rules")) preset.putArray("rules");
    preset.remove(List.of("prefs", "recipe", "preset"));
    String json = JSON.writeValueAsString(preset);
    if (json.length() > MAX_JSON) throw new IllegalArgumentException("내용이 너무 깁니다. 기출 원문은 빼고 확인한 방식만 적어 주세요.");
    noContact(json);
    JsonNode problems = renderer.render(JSON.createObjectNode().set("preset", preset)).get("problems");
    if (!problems.isEmpty()) return refused(problems);
    String school = preset.get("school").asString("").strip();
    String subject = preset.get("subject").asString("").strip();
    if (school.length() > 100 || subject.length() > 40) throw new IllegalArgumentException("학교 이름은 100자, 과목은 40자 이내로 적어 주세요.");
    if (id == null) {
      jdbc.update("""
          INSERT INTO school_presets (preset_id, academy_id, user_id, school, subject, preset_json, version, created_at, updated_at)
          VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)
          ON DUPLICATE KEY UPDATE preset_json=VALUES(preset_json), version=version+1, updated_at=VALUES(updated_at), removed_at=NULL
          """, UUID.randomUUID().toString(), academy, p.userId(), school, subject, json, now, now);
    } else {
      try {
        jdbc.update("UPDATE school_presets SET school=?, subject=?, preset_json=?, version=version+1, updated_at=? WHERE academy_id=? AND preset_id=?",
            school, subject, json, now, academy, id);
      } catch (DuplicateKeyException taken) {
        throw new IllegalArgumentException("같은 학교·과목의 프리셋이 이미 있습니다. 그 프리셋을 고쳐 주세요.");
      }
    }
    String saved = id != null ? id : jdbc.queryForObject(
        "SELECT preset_id FROM school_presets WHERE academy_id=? AND school=? AND subject=?", String.class, academy, school, subject);
    var out = detail(academy, saved);
    out.put("ok", true);
    out.put("next", "문항을 쓴 뒤 f2r_study_pack_save나 f2r_study_pack_exam에 이 presetId를 넘기면 그 학교 모양으로 조판됩니다.");
    return out;
  }

  /** presetId가 없으면 목록, 있으면 수정 기록까지 겹친 지금 모양. */
  public Map<String, Object> read(AuthenticatedPrincipal p, String presetId) {
    long academy = accounts.account(p).academyId();
    if (presetId != null && !presetId.isBlank()) return detail(academy, presetId);
    return Map.of("presets", jdbc.queryForList("""
        SELECT * FROM school_presets WHERE academy_id=? AND removed_at IS NULL ORDER BY updated_at DESC, preset_id
        """, academy).stream().map(SchoolPresetService::summary).toList(), "allSchoolNotes", notes(academy, null).stream().map(SchoolPresetService::note).toList());
  }

  /** 고쳐 달라고 한 내용을 적는다. change가 있으면 다음 조판부터 그 값이 쓰인다. removeNoteId면 그 기록을 뺀다. */
  public Map<String, Object> note(AuthenticatedPrincipal p, JsonNode args) {
    long academy = accounts.account(p).academyId();
    var now = LocalDateTime.now(Clock.systemUTC());
    if (args.hasNonNull("removeNoteId")) {
      if (jdbc.update("UPDATE school_preset_notes SET removed_at=? WHERE academy_id=? AND note_id=? AND removed_at IS NULL",
          now, academy, args.get("removeNoteId").asLong()) == 0) {
        throw new IllegalArgumentException("이 학원의 수정 기록을 찾지 못했습니다.");
      }
      return Map.of("ok", true, "removed", args.get("removeNoteId").asLong(), "next", "다음 제작부터 이 기록을 쓰지 않습니다.");
    }
    boolean all = args.path("allSchools").asBoolean(false);
    String id = args.path("presetId").asString(null);
    if (all == (id != null)) throw new IllegalArgumentException("한 학교면 presetId를, 모든 학교면 allSchools=true를 하나만 넣어 주세요.");
    String text = args.path("note").asString("").strip();
    if (text.isEmpty() || text.length() > 500) throw new IllegalArgumentException("고쳐 달라고 한 내용(note)을 500자 이내로 적어 주세요.");
    JsonNode change = args.get("change");
    boolean changes = change != null && !change.isEmpty();
    noContact(text + (changes ? JSON.writeValueAsString(change) : ""));
    if (changes) {
      for (var e : change.properties()) {
        if (!CHANGES.contains(e.getKey())) throw new IllegalArgumentException("change에는 " + String.join("·", CHANGES) + "만 넣을 수 있습니다.");
      }
      ObjectNode trial = all ? JSON.createObjectNode().put("school", "모든 학교") : profile(academy, id);
      if (all) trial.putArray("patterns").addObject().put("id", "x").put("name", "x").put("evidence", "x");
      JsonNode problems = renderer.render(JSON.createObjectNode().set("preset", merge(trial, change))).get("problems");
      if (!problems.isEmpty()) return refused(problems);
    } else if (!all) {
      row(academy, id);
    }
    jdbc.update("INSERT INTO school_preset_notes (academy_id, user_id, preset_id, note, change_json, created_at) VALUES (?, ?, ?, ?, ?, ?)",
        academy, p.userId(), id, text, changes ? JSON.writeValueAsString(change) : null, now);
    var out = new LinkedHashMap<String, Object>(all ? Map.of("allSchoolNotes", notes(academy, null).stream().map(SchoolPresetService::note).toList())
        : detail(academy, id));
    out.put("ok", true);
    out.put("next", "기록했습니다. 다음 제작부터 저절로 반영됩니다. 지금 문제지도 고치려면 f2r_study_pack_save나 f2r_study_pack_exam을 presetId와 함께 다시 부르세요.");
    return out;
  }

  /** 조판에 쓸 profile: 저장한 프리셋 + 모든 학교 기록 + 이 학교 기록. */
  ObjectNode profile(long academy, String presetId) {
    ObjectNode out = JSON.readTree((String) row(academy, presetId).get("preset_json")).asObject();
    var prefs = out.putArray("prefs");
    for (var n : notes(academy, presetId)) {
      prefs.add((String) n.get("note"));
      if (n.get("change_json") != null) merge(out, JSON.readTree((String) n.get("change_json")));
    }
    return out;
  }

  /** layout·spec은 칸마다, rules는 통째로 바꾼다. */
  static ObjectNode merge(ObjectNode profile, JsonNode change) {
    for (var e : change.properties()) {
      if (e.getValue() instanceof ObjectNode part && profile.get(e.getKey()) instanceof ObjectNode old) {
        part.properties().forEach(x -> old.set(x.getKey(), x.getValue()));
      } else {
        profile.set(e.getKey(), e.getValue().deepCopy());
      }
    }
    return profile;
  }

  private Map<String, Object> detail(long academy, String id) {
    var out = summary(row(academy, id));
    out.put("preset", profile(academy, id));
    out.put("notes", notes(academy, id).stream().map(SchoolPresetService::note).toList());
    return out;
  }

  private List<Map<String, Object>> notes(long academy, String presetId) {
    return jdbc.queryForList("SELECT * FROM school_preset_notes WHERE academy_id=? AND removed_at IS NULL AND (preset_id IS NULL OR preset_id=?)"
        + " ORDER BY preset_id IS NOT NULL, note_id", academy, presetId);
  }

  private Map<String, Object> row(long academy, String id) {
    return jdbc.queryForList("SELECT * FROM school_presets WHERE academy_id=? AND preset_id=? AND removed_at IS NULL", academy, id).stream().findFirst()
        .orElseThrow(() -> new IllegalArgumentException("이 학원의 학교 프리셋을 찾지 못했습니다."));
  }

  private static Map<String, Object> summary(Map<String, Object> row) {
    var out = new LinkedHashMap<String, Object>();
    out.put("presetId", row.get("preset_id"));
    out.put("school", row.get("school"));
    out.put("subject", row.get("subject"));
    out.put("version", row.get("version"));
    out.put("updatedAt", row.get("updated_at") + "Z");
    return out;
  }

  private static Map<String, Object> note(Map<String, Object> row) {
    var out = new LinkedHashMap<String, Object>();
    out.put("noteId", row.get("note_id"));
    out.put("allSchools", row.get("preset_id") == null);
    out.put("note", row.get("note"));
    if (row.get("change_json") != null) out.put("change", JSON.readTree((String) row.get("change_json")));
    return out;
  }

  private static Map<String, Object> refused(JsonNode problems) {
    return Map.of("ok", false, "problems", problems, "next", "problems를 고쳐 다시 저장하세요. 아직 아무것도 저장하지 않았습니다.");
  }

  private static void noContact(String text) {
    if (AssistantIntentAnalyzer.containsContact(text)) throw new IllegalArgumentException("연락처는 적을 수 없습니다. 빼고 다시 저장해 주세요.");
  }
}
