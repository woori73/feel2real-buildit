package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

class FactoryExamTypesetterTest {
  static final String ID = "test-job-46";
  final JsonMapper json = JsonMapper.builder().build();
  final CoordJobRepository jobs = mock();
  final FactoryExamPackageRepository packages = mock();
  final FactoryFiles files = mock();
  final CoordPcTaskService tasks = mock();
  final FactoryExamTypesetter service =
      new FactoryExamTypesetter(jobs, packages, tasks, mock(AcademyRepository.class), files);
  final AuthenticatedPrincipal director = new AuthenticatedPrincipal(46L, "test", "TUTOR");
  final FactoryExamPackage pkg = new FactoryExamPackage(ID);

  @BeforeEach
  void givenTestJob() {
    CoordJob job = mock();
    when(job.getUserId()).thenReturn(46L);
    when(job.getPlanJson()).thenReturn("{\"academyId\":46}");
    when(jobs.findLockedByJobIdAndKind(ID, CoordPcTaskService.KIND)).thenReturn(Optional.of(job));
    when(packages.findLockedByJobId(ID)).thenReturn(Optional.of(pkg));
    when(files.storeGenerated(eq(ID), anyString(), anyString(), any()))
        .thenAnswer(
            call ->
                new FactoryFiles.Link(
                    "test-" + call.getArgument(1), call.getArgument(1), call.getArgument(2)));
  }

  private void submit(int number) {
    var exam =
        json.readTree(
            """
            {"examCode":"TP-NAESIN-TEST-R01","title":"테스트 작업","timeLimitSec":900,
             "questions":[{"no":%d,"section":"EN","taskType":"WRITTEN","prompt":"새 문장을 만드세요.",
             "choices":[],"points":3,"answerKey":"창작 답","explanation":"정답 창작 답","answerLines":3}]}
            """
                .formatted(number));
    pkg.submit("NAESIN", "TEST", exam.toString(), "test-hash", 1, "test", LocalDateTime.now());
  }

  @Test
  void givenSameSubmittedHash_whenRequestedTwice_thenReturnIdenticalLinksAndSaveOnce() {
    submit(1);
    var args = json.createObjectNode().put("jobId", ID);
    var first = service.typeset(director, null, args);
    assertThat(first.path("ok").asBoolean()).isTrue();
    assertThat(service.typeset(director, null, args)).isEqualTo(first);
    assertThat(first.path("downloads").size()).isEqualTo(3);
    verify(files, times(3)).storeGenerated(eq(ID), anyString(), anyString(), any());
  }

  @Test
  void givenGap_whenTypesetting_thenExplainAndStoreNothing() {
    submit(2);
    var result = service.typeset(director, null, json.createObjectNode().put("jobId", ID));
    assertThat(result.path("ok").asBoolean()).isFalse();
    assertThat(result.path("problems").toString()).contains("연속");
    verifyNoInteractions(files);
    assertThat(pkg.getTypesetResults()).isNull();
  }

  @Test
  void givenForeignAcademyOrUnclaimedWorker_whenRequested_thenRejectEvenCachedResults() {
    var args = json.createObjectNode().put("jobId", ID);
    var stranger = new AuthenticatedPrincipal(99L, "other", "TUTOR");
    assertThatThrownBy(() -> service.typeset(stranger, null, args))
        .isInstanceOf(AccessDeniedException.class);
    var worker = new AuthenticatedPrincipal(90L, "worker", "ADMIN");
    when(tasks.authorizeFactoryUpload(worker, ID, "grant", ""))
        .thenThrow(new AccessDeniedException("claim"));
    assertThatThrownBy(() -> service.typeset(worker, "grant", args))
        .isInstanceOf(AccessDeniedException.class);
    verifyNoInteractions(files, packages);
  }

  @Test
  void givenClaimButNoPackage_whenRequested_thenExplainWithoutSaving() {
    var worker = new AuthenticatedPrincipal(90L, "worker", "ADMIN");
    when(packages.findLockedByJobId(ID)).thenReturn(Optional.empty());
    var result =
        service.typeset(
            worker,
            "grant",
            json.createObjectNode().put("jobId", ID).put("upload_session", "token"));
    verify(tasks).authorizeFactoryUpload(worker, ID, "grant", "token");
    assertThat(result.path("problems").toString()).contains("묶음");
    verifyNoInteractions(files);
  }

  @Test
  void givenPrintedQuestion_whenSubmitted_thenRetainPassageLinesAndWrittenAnswer() {
    var packet =
        json.readTree(
            """
{"examCode":"TP-NAESIN-TEST-R01","title":"테스트","questions":[{"taskType":"WRITTEN","prompt":"새 문장",
"commonPassage":"[1~3] 창작 지문","answerLines":3,"choices":[],"answerKey":"New sentence","points":3,"explanation":"정답 새 문장"}]}
""");
    var q = FactoryExamContract.parse("NAESIN", packet, x -> false).questions().getFirst();
    assertThat(q.commonPassage()).contains("[1~3]");
    assertThat(q.answerLines()).isEqualTo(3);
    assertThat(q.answerKey()).isEqualTo("New sentence");
  }
}
