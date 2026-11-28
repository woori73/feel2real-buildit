package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyClass;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyGradingRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyGradingRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.ResultForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 이미 학생부에 있는 채점 기록 한 건에 대한 확인/저장. 사진과 학생 실명을 계획에 복사하지 않는다. */
@Component
@RequiredArgsConstructor
public class CoordGradingResultActions implements CoordActions {
  static final String KIND = "GRADING_RESULT";
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final EasyGradingRecordRepository gradings;
  private final EasyLessonRecordService records;
  private final CoordStudentIdentity identity;

  @Override public Set<String> areas() { return Set.of(KIND); }
  @Override public Set<String> kinds() { return Set.of(KIND); }

  record Review(Draft draft, Map<String, Object> existing) {}

  @Override
  public Draft prepare(String area, Long bid, String action, JsonNode args) {
    return review(bid, args.path("gradingId").asLong(), args).draft();
  }

  Review review(Long bid, Long gradingId, JsonNode args) {
    EasyGradingRecord row = grading(bid, gradingId);
    List<WrongItem> wrong = new ArrayList<>();
    args.path("wrongItems").forEach(w -> wrong.add(new WrongItem(text(w, "no"), text(w, "topic"), text(w, "reason"))));
    ResultForm proposal = EasyLessonRecordService.normalizedResult(row, new ResultForm(
        args.hasNonNull("totalCount") ? args.get("totalCount").asInt() : null,
        args.hasNonNull("correctCount") ? args.get("correctCount").asInt() : null, wrong, text(args, "feedback"),
        text(args, "subjectArea")));
    Map<String, Object> target = target(bid, row, proposal);
    String title = target.get("identitySummary") + " · 채점 결과" + scoreLabel(proposal);
    Map<String, Object> plan = new LinkedHashMap<>(target);
    plan.put("targetHash", hash(target));
    plan.put("beforeHash", beforeHash(row));
    plan.put("proposal", proposal);
    Draft draft = new Draft(KIND, plan, title, title);
    return new Review(draft, alreadyGraded(row, proposal) ? result(bid, row, proposal, true) : null);
  }

  private Map<String, Object> target(Long bid, EasyGradingRecord row, ResultForm proposal) {
    var student = row.getStudent();
    var lesson = row.getLessonRecord();
    EasyClass boundClass = lesson == null ? null : lesson.getEasyClass();
    if (boundClass != null && !bid.equals(boundClass.getBusiness().getBusinessId())) {
      throw new IllegalArgumentException("채점 기록의 수업 반을 확인해 주세요.");
    }
    var candidate = identity.describe(bid, student);
    List<String> classes = boundClass == null ? candidate.classes() : List.of(boundClass.getName());
    String date = row.getGradedOn().toString();
    Map<String, Object> target = new LinkedHashMap<>();
    target.put("businessId", bid);
    target.put("gradingId", row.getGradingId());
    target.put("studentId", student.getStudentId());
    target.put("displayName", candidate.displayName());
    target.put("studentGrade", candidate.grade());
    target.put("classId", boundClass == null ? null : boundClass.getClassId());
    target.put("classes", classes);
    target.put("gradedOn", date);
    target.put("subjectArea", proposal.subjectArea());
    target.put("identitySummary", CoordGradingIdentity.describe(student, classes, proposal.subjectArea(), date));
    return target;
  }

  @Override
  public Map<String, Object> execute(String kind, JsonNode plan) {
    Long bid = plan.get("businessId").asLong();
    EasyGradingRecord row = grading(bid, plan.get("gradingId").asLong());
    ResultForm proposal = JSON.treeToValue(plan.get("proposal"), ResultForm.class);
    if (!hash(target(bid, row, proposal)).equals(plan.path("targetHash").asText())) {
      throw new IllegalStateException("학생·반·채점일이 달라졌습니다. 대상을 다시 확인해 주세요.");
    }
    if (alreadyGraded(row, proposal)) return result(bid, row, proposal, true);
    if (!beforeHash(row).equals(plan.path("beforeHash").asText())) {
      throw new IllegalStateException("채점 기록이 변경됐습니다. 새 초안에서 확인해 주세요.");
    }
    records.saveResult(bid, row.getGradingId(), proposal);
    return result(bid, row, proposal, false);
  }

  private EasyGradingRecord grading(Long bid, Long id) {
    return gradings.lockResult(bid, id).orElseThrow(() -> new IllegalArgumentException("채점 기록을 찾을 수 없습니다."));
  }

  private static boolean alreadyGraded(EasyGradingRecord row, ResultForm proposal) {
    return "GRADED".equals(row.getStatus()) && EasyLessonRecordService.currentResult(row).equals(proposal);
  }

  private static String beforeHash(EasyGradingRecord row) {
    return hash(Arrays.asList(row.getStatus(), row.getMaterial(), EasyLessonRecordService.currentResult(row),
        row.getLessonRecord() == null ? null : row.getLessonRecord().getLessonRecordId()));
  }

  private static String hash(Object value) { return CoordinatorService.sha256(JSON.writeValueAsString(value)); }

  private static String scoreLabel(ResultForm form) {
    return form.totalCount() == null ? "" : " · " + form.correctCount() + "/" + form.totalCount();
  }

  private static String text(JsonNode value, String key) {
    String s = value.path(key).asText("").strip();
    return s.isEmpty() ? null : s;
  }

  private static Map<String, Object> result(Long bid, EasyGradingRecord row, ResultForm proposal, boolean unchanged) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("label", unchanged ? "동일 채점 결과 확인" : "채점 결과 저장");
    result.put("saved", true);
    result.put("unchanged", unchanged);
    result.put("studentId", row.getStudent().getStudentId());
    result.put("gradingId", row.getGradingId());
    result.put("status", "GRADED");
    result.put("score", proposal.totalCount() == null ? null : proposal.correctCount() + "/" + proposal.totalCount());
    result.put("wrongCount", proposal.wrongItems().size());
    result.put("bookPath", CoordRecordActions.bookPath(bid, row.getStudent().getStudentId()) + "&grading=" + row.getGradingId());
    return result;
  }

  @Override
  public void undo(String kind, JsonNode plan, JsonNode result) {
    throw new IllegalStateException("이미 있던 채점 기록입니다. 학생부 화면에서 결과를 정정해 주세요.");
  }
}
