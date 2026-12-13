package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignmentMarks;
import java.time.LocalDateTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamVersions;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequiredArgsConstructor
public class ExamAssignmentController {
  private static final String API = "/api/tutor/easy/exam-assignments";
  private final ExamAssignments assignments;
  private final EasyTutorAccessService access;
  private final ExamVersions versions;
  private final ExamAssignmentMarks marks;

  @PutMapping(path = "/api/admin/naesin/exams/{examCode}/questions/{questionId}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  public ExamVersions.Revision editQuestion(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable String examCode, @PathVariable Long questionId, @RequestBody ExamVersions.QuestionEdit edit) {
    return versions.editQuestion(principal, examCode, questionId, edit);
  }

  @GetMapping("/dashboard/exam-assignments")
  public String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, @RequestParam(required = false) Long businessId,
      @RequestParam(required = false) Long assignmentId, Model model) {
    var businesses = access.allowedBusinesses(principal);
    Long bid = businessId == null ? businesses.stream().findFirst().map(EasyBusinessResponse::businessId).orElse(null)
        : businessId;
    model.addAttribute("businesses", businesses);
    model.addAttribute("businessId", bid);
    model.addAttribute("assignments", bid == null ? List.of() : assignments.list(principal, bid));
    model.addAttribute("selected", bid == null || assignmentId == null ? null : assignments.status(principal, bid, assignmentId));
    return "dashboard_exam_assignments";
  }

  @GetMapping(API)
  @ResponseBody
  public List<ExamAssignments.Status> list(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam Long businessId) {
    return assignments.list(principal, businessId);
  }

  @GetMapping(API + "/{assignmentId}")
  @ResponseBody
  public ExamAssignments.Status status(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam Long businessId, @PathVariable Long assignmentId) {
    return assignments.status(principal, businessId, assignmentId);
  }

  @GetMapping(API + "/{assignmentId}/{type:questions|answers}.pdf")
  public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam Long businessId, @PathVariable Long assignmentId, @PathVariable String type) {
    byte[] content = assignments.pdf(principal, businessId, assignmentId, "answers".equals(type));
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore())
        .header(HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename("naesin-" + assignmentId + "-" + type + ".pdf").build().toString())
        .body(content);
  }

  @PostMapping(path = API + "/{assignmentId}/students/{studentId}/code", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<ExamAssignments.AppAccess> issueCode(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam Long businessId, @PathVariable Long assignmentId, @PathVariable Long studentId) {
    try {
      return ResponseEntity.ok().cacheControl(CacheControl.noStore())
          .body(assignments.issueCode(principal, businessId, assignmentId, studentId));
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
    }
  }

  @GetMapping(API + "/options")
  @ResponseBody
  public ExamAssignments.Options options(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId) {
    return assignments.options(p, businessId);
  }

  public record PreviewRequest(String examCode) {}

  @PostMapping(path = API + "/preview", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  public ExamAssignments.Preview preview(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @RequestBody PreviewRequest req) {
    return assignments.preview(p, businessId, req.examCode());
  }

  public record WebAssignmentRequest(String examCode, Long classId, String groupName, List<Long> studentIds,
      LocalDateTime opensAt, LocalDateTime closesAt, String versionHash, UUID requestId) {}

  @PostMapping(path = API, consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  public ExamAssignments.Status create(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @RequestBody WebAssignmentRequest req) {
    try {
      return assignments.assignFromWeb(p, new ExamAssignments.Request(businessId, req.examCode(), req.classId(),
          req.groupName(), req.studentIds(), req.opensAt(), req.closesAt()), req.versionHash(), req.requestId());
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
    }
  }

  public record WebSetRequest(String examCode, Long classId, String groupName, List<Long> studentIds) {}

  /** TestPrep 세트(TOEIC·iBT·어휘·SAT)를 반·학생 묶음에 배정한다. 학생마다 학생 앱 회차 배정이 들어간다(기간 없음, 같은 대상에 다시 보내도 같다). */
  @PostMapping(path = API + "/sets", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  public ExamAssignments.SetResult createSet(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @RequestBody WebSetRequest req) {
    try {
      return assignments.assignSetFromWeb(p, new ExamAssignments.Request(businessId, req.examCode(), req.classId(),
          req.groupName(), req.studentIds(), null, null));
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
    }
  }

  public record RemoveRequest(boolean acknowledgeStarted, boolean hide) {}

  @PutMapping(path = API + "/{assignmentId}/students/{studentId}/visibility", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  public ResponseEntity<Void> remove(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long assignmentId, @PathVariable Long studentId, @RequestBody RemoveRequest req) {
    assignments.removeFromRoster(p, businessId, assignmentId, studentId, req.acknowledgeStarted(), req.hide());
    return ResponseEntity.noContent().build();
  }

  @GetMapping(API + "/{assignmentId}/marks")
  @ResponseBody
  public ExamAssignmentMarks.Grid grid(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long assignmentId, @RequestParam(required = false) Long attemptId) {
    return marks.grid(p, businessId, assignmentId, attemptId);
  }

  @PutMapping(path = API + "/{assignmentId}/attempts/{attemptId}/marks", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  public ResponseEntity<Void> mark(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long assignmentId, @PathVariable Long attemptId, @RequestBody ExamAssignmentMarks.Edit req) {
    marks.mark(p, businessId, assignmentId, attemptId, req);
    return ResponseEntity.noContent().build();
  }

  @GetMapping(API + "/{assignmentId}/attempts/{attemptId}/marks")
  @ResponseBody
  public List<ExamAssignmentMarks.Change> marksHistory(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestParam Long businessId, @PathVariable Long assignmentId, @PathVariable Long attemptId) {
    return marks.history(p, businessId, assignmentId, attemptId);
  }

  public record ScoreRequest(Integer score, String reason) {}

  @PutMapping(path = API + "/{assignmentId}/attempts/{attemptId}/score", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  public ExamAssignments.ScoreChange score(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam Long businessId, @PathVariable Long assignmentId, @PathVariable Long attemptId,
      @RequestBody ScoreRequest request) {
    if (request.score() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "변경할 점수를 입력해 주세요.");
    try {
      return assignments.overrideScore(principal, businessId, assignmentId, attemptId, request.score(), request.reason());
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
    }
  }

  @GetMapping(API + "/{assignmentId}/attempts/{attemptId}/score-changes")
  @ResponseBody
  public List<ExamAssignments.ScoreChange> scoreChanges(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam Long businessId, @PathVariable Long assignmentId, @PathVariable Long attemptId) {
    return assignments.scoreChanges(principal, businessId, assignmentId, attemptId);
  }
}
