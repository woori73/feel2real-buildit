package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyGradingRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyGradingRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyWeaknessNoteRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

/**
 * 디지털 모의고사 예전 채점 기록 정리(f2r_grading_cleanup, 원장 승인 2026-12-11). 학생부가 읽을 때 보여 주는 판정(#1682)과 같게
 * 저장값을 고친다. 초안은 건수만 세고(쓰기 없음), 확인하면 한 트랜잭션에서 바꾸기 전 값을 grading_cleanup_backups에 남긴 뒤 고친다.
 *
 * <ul>
 *   <li>범위: 그 학원(business)의 source=APP·status=GRADED 채점 기록과 연결된 응시 기록(student_exam_results)만.
 *   <li>시간 초과(TIMEOUT)·미응시(NOT_TAKEN): 채점 기록 status를 그 값으로 바꾸고 전체·맞은 수를 비우고 틀린 문항을 지운다 — 평균·오답 집계에서 빠진다.
 *   <li>정답 없는 문항(이유가 「정답 없음」으로 끝남 — 녹음·서술형): 틀린 문항에서 빼고 전체 수에서 덜어 낸다. 응시 기록도 같게(점수는 그대로).
 *   <li>약점 정리는 고치지 않는다. 다시 정리할 학생 수와 studentId만 돌려준다.
 * </ul>
 *
 * 되돌리기는 줄마다 지금 값이 정리 직후 값(백업 afterHash)과 같을 때만 돌린다 — 정리 뒤 선생님이 고친 기록은 덮어쓰지 않고 건수로 알린다.
 *
 * 다시 실행하면 0건이다(고친 기록은 더 이상 GRADED+정답 없는 문항/시간 초과/미응시가 아니다).
 */
@Component
public class CoordGradingCleanup implements CoordActions {
  public static final String KIND = "GRADING_CLEANUP";
  static final String APP = "APP";
  static final String GRADED = "GRADED";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final EasyGradingRecordRepository gradings;
  private final StudentExamResultRepository results;
  private final EasyWeaknessNoteRepository weaknesses;
  private final GradingCleanupBackupRepository backups;
  private final EasyLessonRecordService.AppTimeouts timeouts;
  private final Clock clock;

  @Autowired
  public CoordGradingCleanup(EasyGradingRecordRepository gradings, StudentExamResultRepository results,
      EasyWeaknessNoteRepository weaknesses, GradingCleanupBackupRepository backups,
      EasyLessonRecordService.AppTimeouts timeouts) {
    this(gradings, results, weaknesses, backups, timeouts, Clock.system(KstTime.ZONE));
  }

  CoordGradingCleanup(EasyGradingRecordRepository gradings, StudentExamResultRepository results,
      EasyWeaknessNoteRepository weaknesses, GradingCleanupBackupRepository backups,
      EasyLessonRecordService.AppTimeouts timeouts, Clock clock) {
    this.gradings = gradings;
    this.results = results;
    this.weaknesses = weaknesses;
    this.backups = backups;
    this.timeouts = timeouts;
    this.clock = clock;
  }

  @Override public Set<String> areas() { return Set.of(KIND); }
  @Override public Set<String> kinds() { return Set.of(KIND); }

  /** 채점 기록 한 건의 정리 판정. status = 정리 뒤 상태(GRADED·TIMEOUT·NOT_TAKEN), kept = 남길 틀린 문항. */
  record Fix(EasyGradingRecord row, String status, ArrayNode kept, int keyless) {
    boolean changed() {
      return !GRADED.equals(status) || keyless > 0;
    }
  }

  /** 응시 기록 한 건의 정리: 정답 없는 문항을 뺀 틀린 문항과 덜어 낼 수. */
  record ResultFix(StudentExamResult row, ArrayNode kept, int keyless) {}

  record Scan(List<Fix> fixes, List<ResultFix> resultFixes) {
    Map<String, Object> counts(EasyWeaknessNoteRepository weaknesses, Long bid) {
      Set<Long> students = students();
      long regenerate = students.stream()
          .filter(sid -> weaknesses.existsByBusiness_BusinessIdAndStudent_StudentId(bid, sid)).count();
      Map<String, Object> c = new LinkedHashMap<>();
      c.put("timeoutRows", fixes.stream().filter(f -> EasyLessonRecordService.TIMEOUT.equals(f.status())).count());
      c.put("notTakenRows", fixes.stream().filter(f -> EasyLessonRecordService.NOT_TAKEN.equals(f.status())).count());
      c.put("keylessRows", fixes.stream().filter(f -> f.keyless() > 0).count());
      c.put("keylessItems", fixes.stream().mapToInt(Fix::keyless).sum());
      c.put("gradingRows", fixes.size());
      c.put("examResultRows", resultFixes.size());
      c.put("studentsAffected", students.size());
      c.put("weaknessToRegenerate", regenerate);
      return c;
    }

    Set<Long> students() {
      Set<Long> ids = new LinkedHashSet<>();
      fixes.forEach(f -> ids.add(f.row().getStudent().getStudentId()));
      return ids;
    }

    boolean empty() {
      return fixes.isEmpty() && resultFixes.isEmpty();
    }
  }

  /** 초안: 건수만 센다(쓰기 없음). 계획에는 확인 때 다시 살필 채점 기록 번호만 담는다. */
  @Override
  public Draft prepare(String area, Long bid, String action, JsonNode args) {
    Scan scan = scan(bid, gradings.findByBusiness_BusinessIdAndSourceAndStatusOrderByGradingIdAsc(bid, APP, GRADED));
    Map<String, Object> counts = scan.counts(weaknesses, bid);
    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("counts", counts);
    plan.put("gradingIds", scan.fixes().stream().map(f -> f.row().getGradingId()).toList());
    plan.put("resultGradingIds", scan.resultFixes().stream().map(r -> r.row().getGradingId()).toList());
    String title = summary(counts);
    return new Draft(KIND, plan, title, title);
  }

  boolean nothingToClean(Draft d) {
    return ((List<?>) d.plan().get("gradingIds")).isEmpty() && ((List<?>) d.plan().get("resultGradingIds")).isEmpty();
  }

  /** 사람이 읽는 한 줄 요약(이름 없음). */
  static String summary(Map<String, Object> c) {
    return "디지털 모의고사 채점 기록 정리 · 시간 초과 " + c.get("timeoutRows") + "건 · 미응시 " + c.get("notTakenRows")
        + "건 · 정답 없는 문항이 틀린 것으로 들어간 기록 " + c.get("keylessRows") + "건(문항 " + c.get("keylessItems") + "개)"
        + " · 응시 기록 " + c.get("examResultRows") + "건 · 약점 정리를 다시 할 학생 " + c.get("weaknessToRegenerate") + "명";
  }

  /** 확인: 바꾸기 전 값을 백업하고 고친다. 초안 뒤 이미 바뀐 기록은 다시 판정해 해당하지 않으면 건너뛴다. */
  @Override
  @Transactional
  public Map<String, Object> execute(String kind, JsonNode plan) {
    Long bid = plan.get("businessId").asLong();
    List<Long> ids = new ArrayList<>();
    plan.path("gradingIds").forEach(n -> ids.add(n.asLong()));
    plan.path("resultGradingIds").forEach(n -> { if (!ids.contains(n.asLong())) ids.add(n.asLong()); });
    List<EasyGradingRecord> rows = gradings.findAllById(ids).stream()
        .filter(g -> g.getBusiness().getBusinessId().equals(bid) && APP.equals(g.getSource()) && GRADED.equals(g.getStatus()))
        .toList();
    Scan scan = scan(bid, rows);
    String batch = UUID.randomUUID().toString();
    LocalDateTime now = LocalDateTime.now(clock);
    for (Fix f : scan.fixes()) {
      EasyGradingRecord g = f.row();
      String beforeStatus = g.getStatus();
      Integer beforeTotal = g.getTotalCount();
      Integer beforeCorrect = g.getCorrectCount();
      String beforeWrong = g.getWrongItems();
      boolean excluded = !GRADED.equals(f.status());
      Integer total = excluded ? null : minus(beforeTotal, f.keyless());
      Integer correct = excluded ? null : beforeCorrect;
      g.update(g.getLessonRecord(), g.getGradedOn(), g.getSubjectArea(), g.getMaterial(), total, correct,
          excluded ? "[]" : JSON.writeValueAsString(f.kept()), g.getFeedback(), f.status());
      backups.save(new GradingCleanupBackup(batch, bid, GradingCleanupBackup.GRADING, g.getGradingId(), beforeStatus,
          beforeTotal, beforeCorrect, beforeWrong, fingerprint(g), now));
    }
    for (ResultFix r : scan.resultFixes()) {
      StudentExamResult e = r.row();
      Integer beforeTotal = e.getTotalCount();
      Integer beforeCorrect = e.getCorrectCount();
      String beforeWrong = e.getWrongItems();
      e.rescore(minus(beforeTotal, r.keyless()), beforeCorrect, JSON.writeValueAsString(r.kept()));
      backups.save(new GradingCleanupBackup(batch, bid, GradingCleanupBackup.EXAM_RESULT, e.getResultId(), null,
          beforeTotal, beforeCorrect, beforeWrong, fingerprint(e), now));
    }
    Map<String, Object> counts = scan.counts(weaknesses, bid);
    List<Long> regenerate = scan.students().stream()
        .filter(sid -> weaknesses.existsByBusiness_BusinessIdAndStudent_StudentId(bid, sid)).toList();
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("label", "디지털 모의고사 채점 기록 정리");
    result.put("batchId", batch);
    result.put("counts", counts);
    result.put("weaknessStudentIds", regenerate);
    return result;
  }

  /**
   * 10분 안 되돌리기: 이 묶음의 백업 값으로 돌린다. 단, 지금 값이 정리 직후 값(afterHash)과 같은 줄만 — 정리 뒤 선생님이 고친
   * 기록은 그대로 둔다. 건너뛴 수는 {@link #undoCounted}가 돌려준다.
   */
  @Override
  @Transactional
  public void undo(String kind, JsonNode plan, JsonNode result) {
    undoCounted(plan, result);
  }

  /** {@link #undo}와 같고, 건수 {restored, skippedChanged, skippedOldBackup}를 돌려준다. */
  @Transactional
  public Map<String, Integer> undoCounted(JsonNode plan, JsonNode result) {
    Long bid = plan.get("businessId").asLong();
    return restore(bid, result.path("batchId").asText(""));
  }

  /**
   * 백업 묶음 하나를 되돌린다. 줄마다: afterHash가 없으면(V1213 전 백업) 안전한지 알 수 없어 건너뛰고(skippedOldBackup),
   * 지금 값이 afterHash와 다르거나 줄이 없거나 다른 학원이면 건너뛴다(skippedChanged). 같을 때만 돌린다(restored).
   */
  Map<String, Integer> restore(Long bid, String batch) {
    List<GradingCleanupBackup> saved = backups.findByBatchIdAndBusinessId(batch, bid);
    if (saved.isEmpty()) throw new IllegalStateException("되돌릴 정리 기록을 찾을 수 없습니다.");
    Map<Long, GradingCleanupBackup> grading = new HashMap<>();
    Map<Long, GradingCleanupBackup> exam = new HashMap<>();
    int restored = 0;
    int changed = 0;
    int old = 0;
    for (GradingCleanupBackup b : saved) {
      if (b.getAfterHash() == null) {
        old++;
        continue;
      }
      (GradingCleanupBackup.GRADING.equals(b.getTargetTable()) ? grading : exam).put(b.getRowId(), b);
    }
    for (EasyGradingRecord g : grading.isEmpty() ? List.<EasyGradingRecord>of() : gradings.findAllById(new ArrayList<>(grading.keySet()))) {
      GradingCleanupBackup b = grading.remove(g.getGradingId());
      if (b == null || !g.getBusiness().getBusinessId().equals(bid) || !b.getAfterHash().equals(fingerprint(g))) {
        if (b != null) changed++;
        continue;
      }
      g.update(g.getLessonRecord(), g.getGradedOn(), g.getSubjectArea(), g.getMaterial(), b.getTotalCount(),
          b.getCorrectCount(), b.getWrongItems(), g.getFeedback(), b.getStatus());
      restored++;
    }
    for (StudentExamResult e : exam.isEmpty() ? List.<StudentExamResult>of() : results.findAllById(new ArrayList<>(exam.keySet()))) {
      GradingCleanupBackup b = exam.remove(e.getResultId());
      if (b == null || !bid.equals(e.getBusinessId()) || !b.getAfterHash().equals(fingerprint(e))) {
        if (b != null) changed++;
        continue;
      }
      e.rescore(b.getTotalCount(), b.getCorrectCount(), b.getWrongItems());
      restored++;
    }
    changed += grading.size() + exam.size(); // 지워진 줄
    Map<String, Integer> counts = new LinkedHashMap<>();
    counts.put("restored", restored);
    counts.put("skippedChanged", changed);
    counts.put("skippedOldBackup", old);
    return counts;
  }

  /** 정리 직후 값의 지문: SHA-256(hex) of JSON [status, total, correct, wrongItems]. */
  static String fingerprint(EasyGradingRecord g) {
    return fingerprint(g.getStatus(), g.getTotalCount(), g.getCorrectCount(), g.getWrongItems());
  }

  static String fingerprint(StudentExamResult e) {
    return fingerprint(null, e.getTotalCount(), e.getCorrectCount(), e.getWrongItems());
  }

  static String fingerprint(String status, Integer total, Integer correct, String wrongItems) {
    String canonical = JSON.writeValueAsString(Arrays.asList(status, total, correct, wrongItems));
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  /* ---------------- 판정 ---------------- */

  Scan scan(Long bid, List<EasyGradingRecord> rows) {
    List<Long> ids = rows.stream().map(EasyGradingRecord::getGradingId).toList();
    Set<Long> late = ids.isEmpty() || timeouts == null ? Set.of() : timeouts.timedOut(ids);
    List<Fix> fixes = new ArrayList<>();
    for (EasyGradingRecord g : rows) {
      Fix f = classify(g, late.contains(g.getGradingId()));
      if (f.changed()) fixes.add(f);
    }
    List<ResultFix> resultFixes = new ArrayList<>();
    if (!ids.isEmpty()) {
      for (StudentExamResult r : results.findByGradingIdIn(ids)) {
        if (!bid.equals(r.getBusinessId())) continue;
        ArrayNode all = items(r.getWrongItems());
        ArrayNode kept = keyed(all);
        int keyless = all.size() - kept.size();
        if (keyless > 0) resultFixes.add(new ResultFix(r, kept, keyless));
      }
    }
    return new Scan(fixes, resultFixes);
  }

  /** 학생부 읽기 판정(EasyLessonRecordService.appOutcome·withTimeouts)과 같다: 시간 초과 > 미응시 > 정답 없는 문항만 빼기. */
  static Fix classify(EasyGradingRecord g, boolean timedOut) {
    ArrayNode all = items(g.getWrongItems());
    ArrayNode kept = keyed(all);
    int keyless = all.size() - kept.size();
    if (timedOut) return new Fix(g, EasyLessonRecordService.TIMEOUT, kept, keyless);
    boolean noneAnswered = !kept.isEmpty() && (g.getCorrectCount() == null || g.getCorrectCount() == 0);
    for (JsonNode w : kept) {
      if (!EasyLessonRecordService.unanswered(item(w))) noneAnswered = false;
    }
    return new Fix(g, noneAnswered ? EasyLessonRecordService.NOT_TAKEN : GRADED, kept, keyless);
  }

  private static ArrayNode items(String json) {
    if (json == null || json.isBlank()) return JSON.createArrayNode();
    JsonNode node = JSON.readTree(json);
    return node instanceof ArrayNode a ? a : JSON.createArrayNode();
  }

  private static ArrayNode keyed(ArrayNode all) {
    ArrayNode kept = JSON.createArrayNode();
    for (JsonNode w : all) {
      if (!EasyLessonRecordService.keyless(item(w))) kept.add(w);
    }
    return kept;
  }

  private static WrongItem item(JsonNode w) {
    return new WrongItem(null, null, w.path("reason").isString() ? w.path("reason").asString() : null);
  }

  private static Integer minus(Integer total, int keyless) {
    return total == null ? null : Math.max(0, total - keyless);
  }
}
