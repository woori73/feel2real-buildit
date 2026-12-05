package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/** Creates the coordinator job and the student-book result in one transaction after the app's approval. */
@Service
@RequiredArgsConstructor
public class DashboardGradingService {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final ParentNoticeService owners;
  private final EasyTutorAccessService access;
  private final CoordStudentIdentity identities;
  private final CoordRecordActions records;
  private final CoordAnswerKeyService answerKeys;
  private final CoordinatorService coordinator;
  private final CoordJobRepository jobs;
  @Value("${buildit.unified-assistant.write-enabled:false}")
  private boolean writeEnabled;

  public record Analysis(String subject, Integer total, Integer correct, List<WrongItem> wrong,
                         String evidence, String review, String examCode) {
    public Analysis { wrong = List.copyOf(wrong); }
  }

  public record Plan(Long academy, Long business, Long student, String studentRef, UUID requestId,
                     LocalDate date, Analysis analysis, String summary) {}
  public record Receipt(long gradingId, boolean reused) {}

  @Transactional(readOnly = true)
  public Map<String, Object> answerKey(AuthenticatedPrincipal p, Long academy, Long business, Long student,
      String studentRef, String examCode) {
    requireScope(p, academy, business, student, studentRef);
    if (examCode == null) return Map.of();
    try {
      return answerKeys.published(examCode, null);
    } catch (IllegalArgumentException missing) {
      return Map.of();
    }
  }

  @Transactional(readOnly = true)
  public Plan preview(AuthenticatedPrincipal p, Long academy, Long business, Long student, String studentRef,
      UUID requestId, Analysis analysis) {
    var target = requireScope(p, academy, business, student, studentRef);
    var date = LocalDate.now(KstTime.ZONE);
    String businessName = access.allowedBusinesses(p).stream().filter(row -> business.equals(row.businessId()))
        .findFirst().orElseThrow().name();
    String summary = businessName + "\n"
        + CoordGradingIdentity.describe(target.displayName(), target.grade(), target.classes(), analysis.subject(), date.toString())
        + "\n정답 근거: " + analysis.evidence();
    if (analysis.total() != null) summary += "\n점수: " + analysis.correct() + "/" + analysis.total();
    if (!analysis.wrong().isEmpty()) {
      summary += "\n틀린 문항\n" + String.join("\n", analysis.wrong().stream()
          .map(item -> item.no() + "번 · " + item.topic() + " · " + item.reason()).toList());
    }
    if (analysis.review() != null) summary += "\n" + analysis.review();
    return new Plan(academy, business, student, studentRef, requestId, date, analysis, summary);
  }

  @Transactional
  public Receipt confirm(AuthenticatedPrincipal p, Plan plan) {
    jobs.lockDraftOwner(p.userId());
    requireScope(p, plan.academy(), plan.business(), plan.student(), plan.studentRef());
    Analysis analysis = plan.analysis();
    var request = JSON.createObjectNode();
    request.put("studentId", plan.student());
    request.put("studentRef", plan.studentRef());
    request.put("gradedOn", plan.date().toString());
    request.put("subjectArea", analysis.subject());
    if (analysis.examCode() != null) request.put("examRef", analysis.examCode());
    if (analysis.total() != null) {
      request.put("totalCount", analysis.total());
      request.put("correctCount", analysis.correct());
    }
    request.set("wrongItems", JSON.valueToTree(analysis.wrong()));
    request.put("feedback", "정답 근거: " + analysis.evidence() + (analysis.review() == null ? "" : "\n" + analysis.review()));

    String requestId = "grade-" + plan.requestId();
    String fingerprint = CoordinatorService.sha256(JSON.writeValueAsString(request));
    CoordJob job = jobs.findByUserIdAndRequestId(p.userId(), requestId).orElse(null);
    if (job == null) {
      var draft = records.prepare("RECORD", plan.business(), "GRADING", request);
      var fields = new LinkedHashMap<>(draft.plan());
      fields.put("dashboardGradingApproval", fingerprint);
      var submission = new CoordActions.Draft(draft.kind(), fields, draft.title(), draft.aiTitle());
      var saved = coordinator.saveDraft(p, "DASHBOARD", null, requestId, plan.business(), submission, "");
      String jobId = String.valueOf(saved.get("jobId"));
      job = jobs.findLockedByJobIdAndUserIdAndKindAndSource(
          jobId, p.userId(), CoordRecordActions.GRADING_RECORD, "DASHBOARD").orElseThrow();
      coordinator.confirmDashboardGrading(p, job, String.valueOf(saved.get("planHash")));
    } else if (!CoordRecordActions.GRADING_RECORD.equals(job.getKind()) || !"DASHBOARD".equals(job.getSource())
        || !plan.business().equals(job.getBusinessId())
        || !fingerprint.equals(JSON.readTree(job.getPlanJson()).path("dashboardGradingApproval").asText())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "승인한 채점 요청과 일치하지 않습니다.");
    }
    if (!CoordJob.COMPLETED.equals(job.getStatus())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "학생부 저장을 확인하지 못했습니다.");
    }
    var result = JSON.readTree(job.getResultJson());
    long gradingId = result.path("gradingId").asLong();
    if (gradingId <= 0) throw new IllegalStateException("학생부 채점 기록 ID를 확인하지 못했습니다.");
    return new Receipt(gradingId, result.path("reused").asBoolean());
  }

  private CoordStudentIdentity.Candidate requireScope(AuthenticatedPrincipal p, Long academy, Long business,
      Long student, String studentRef) {
    if (!Objects.equals(academy, owners.ownerAcademyId(p)) || !writeEnabled) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "현재 학원에서 채점 기록을 사용할 수 없습니다.");
    }
    access.requireAllowedBusiness(p, business);
    return identities.requireCurrentSelection(business, student, studentRef, p.requiresLinkedStudent());
  }
}
