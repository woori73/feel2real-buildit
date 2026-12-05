package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamSheetCheck;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamSheetHwpx;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamSheetPdf;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamVersions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class FactoryExamTypesetter {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final CoordJobRepository jobs;
  private final FactoryExamPackageRepository packages;
  private final CoordPcTaskService tasks;
  private final AcademyRepository academies;
  private final FactoryFiles files;

  @Transactional
  public JsonNode typeset(AuthenticatedPrincipal principal, String grantId, JsonNode args) {
    String id = args.path("jobId").asText("");
    var job =
        jobs.findLockedByJobIdAndKind(id, CoordPcTaskService.KIND)
            .orElseThrow(() -> new AccessDeniedException("이 제작 작업을 사용할 수 없습니다."));
    if ("TUTOR".equals(principal.role())) {
      long academy = CoordPcTaskService.academyId(job);
      if (!job.getUserId().equals(principal.userId())
          && (academy <= 0
              || academies
                  .findByTutor_UserId(principal.userId())
                  .filter(a -> a.getAcademyId().equals(academy))
                  .isEmpty())) throw new AccessDeniedException("자기 학원의 제작 작업만 조판할 수 있습니다.");
    } else {
      tasks.authorizeFactoryUpload(principal, id, grantId, args.path("upload_session").asText(""));
    }
    var pkg = packages.findLockedByJobId(id).orElse(null);
    if (pkg == null) return failure(List.of("이 작업에 제출된 시험 묶음이 없습니다."));
    var cache =
        pkg.getTypesetResults() == null
            ? JSON.createObjectNode()
            : JSON.readTree(pkg.getTypesetResults()).deepCopy();
    String hash = pkg.getPackageHash();
    if (cache.has(hash)) return cache.get(hash);

    ExamSheetPdf.Sheets sheets;
    ExamSheetCheck.Result check;
    byte[] hwpx;
    try {
      var exam = JSON.readValue(pkg.getPackageJson(), FactoryExamContract.Exam.class);
      var layout = args.path("layout");
      var heading =
          new ExamSheetPdf.Heading(
              layout.path("school").asText(""),
              layout.path("grade").asText(""),
              layout.path("subject").asText(""),
              layout.path("examName").asText(""));
      var printing = new HashMap<Integer, ExamSheetPdf.Print>();
      var snapshot = snapshot(exam, printing);
      sheets = ExamSheetPdf.render(snapshot, heading, printing);
      check = ExamSheetCheck.inspect(snapshot, sheets);
      if (!check.ok()) return failure(check.problems());

      hwpx = ExamSheetHwpx.render(snapshot, heading, printing, sheets.paper().blocks());
    } catch (org.springframework.web.server.ResponseStatusException e) {
      return failure(List.of("시험 묶음에서 참조한 그림을 읽을 수 없습니다."));
    } catch (IllegalArgumentException | IllegalStateException | java.io.UncheckedIOException e) {
      return failure(List.of("시험지의 문항 데이터, 그림 또는 HWPX 양식을 확인해 주세요."));
    }
    var links =
        List.of(
            files.storeGenerated(id, "exam.pdf", "문제지 PDF", sheets.paper().pdf()),
            files.storeGenerated(id, "answers.pdf", "정답·해설 PDF", sheets.key().pdf()),
            files.storeGenerated(id, "exam.hwpx", "문제지 HWPX", hwpx));
    var downloads =
        links.stream().map(link -> Map.of("label", link.label(), "url", link.url())).toList();
    JsonNode result =
        JSON.valueToTree(Map.of("ok", true, "downloads", downloads, "warnings", check.warnings()));
    ((tools.jackson.databind.node.ObjectNode) cache).set(hash, result);
    pkg.rememberTypeset(JSON.writeValueAsString(cache));
    return result;
  }

  private static JsonNode failure(List<String> problems) {
    return JSON.valueToTree(Map.of("ok", false, "problems", problems));
  }

  private static ExamVersions.Snapshot snapshot(
      FactoryExamContract.Exam exam, Map<Integer, ExamSheetPdf.Print> printing) {
    var questions = new ArrayList<ExamVersions.Question>();
    var images = new HashMap<String, String>();
    for (var q : exam.questions()) {
      printing.put(
          q.no(),
          new ExamSheetPdf.Print(q.commonPassage(), q.answerLines() == null ? 0 : q.answerLines()));
      for (String text :
          java.util.Arrays.asList(q.commonPassage(), q.prompt(), q.bodyText(), q.explanation()))
        ExamVersions.captureImages(text, images);
      q.choices().forEach(text -> ExamVersions.captureImages(text, images));
      var ids =
          java.util.stream.IntStream.range(0, q.choices().size())
              .mapToObj(i -> String.valueOf((char) ('A' + i)))
              .toList();
      questions.add(
          new ExamVersions.Question(
              null,
              q.section(),
              q.taskType(),
              q.prompt(),
              q.bodyText(),
              null,
              q.choices(),
              ids,
              q.answerKey(),
              true,
              q.explanation(),
              q.no(),
              q.points(),
              null));
    }
    return new ExamVersions.Snapshot(
        exam.examCode(), exam.title(), exam.subtitle(), exam.timeLimitSec(), questions, images);
  }
}
