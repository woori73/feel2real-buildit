package f2r.tutor_solution.private_tutor_solution_back.domain.lesson;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.server.ResponseStatusException;

class LessonRecordingTest {
  final LessonCloud aws = mock();
  final ObjectProvider<LessonCloud> provider = mock();
  final LessonService service =
      new LessonService(
          mock(Sessions.class),
          mock(Consents.class),
          mock(Chunks.class),
          mock(CodiAppAccess.class),
          mock(EasyTutorAccessService.class),
          mock(CoordStudentIdentity.class),
          mock(EasyStudentRepository.class),
          mock(DashboardAttendanceService.class),
          mock(EasyLessonRecordService.class),
          provider,
          mock(EasyAttendanceService.class),
          mock(CoordJobRepository.class));
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(3L, "test", "TUTOR");
  final LessonProcessing worker =
      new LessonProcessing(service, service.sessions, service.chunks, provider);
  final LessonSession s = new LessonSession();
  final LessonConsent consent = new LessonConsent();
  final LessonChunk c = new LessonChunk();

  @BeforeEach
  void setup() {
    service.enabled = true;
    when(service.app.requireAcademy(owner)).thenReturn(12L);
    when(provider.getObject()).thenReturn(aws);
    when(provider.getIfAvailable()).thenReturn(aws);
    when(service.students.findLockedByStudentId(46L))
        .thenReturn(Optional.of(mock(EasyStudent.class)));
    when(service.identity.requireLinkedStudent(1L, 46L))
        .thenReturn(new CoordStudentIdentity.Candidate(46L, "시＊", null, List.of(), "ref"));
    s.id = "session";
    s.ownerId = 3L;
    s.academyId = 12L;
    s.studentId = 46L;
    s.businessId = 1L;
    s.consentId = 5L;
    s.startedAt = Instant.now();
    s.state = "RECORDING";
    c.id = "session-0";
    c.sessionId = s.id;
    c.receivedAt = Instant.now();
    c.stage = "UPLOADED";
    when(service.sessions.locked(s.id)).thenReturn(Optional.of(s));
    when(service.chunks.sessionFor(c.id)).thenReturn(Optional.of(s.id));
    when(service.chunks.locked(c.id)).thenReturn(Optional.of(c));
    when(service.chunks.findBySessionIdOrderBySeqNo(s.id)).thenReturn(List.of(c));
    consent.id = 5L;
    consent.granted = true;
  }

  void granted() {
    when(service.consents.findFirstByAcademyIdAndStudentIdOrderByIdDesc(12L, 46L))
        .thenReturn(Optional.of(consent));
  }

  @Test
  void givenMissingOrWithdrawnConsent_whenStarting_thenForbidden() {
    assertThatThrownBy(() -> service.start(owner, 1, 46))
        .isInstanceOf(ResponseStatusException.class)
        .hasMessageContaining("403");
    consent.granted = false;
    granted();
    assertThatThrownBy(() -> service.start(owner, 1, 46)).hasMessageContaining("403");
    verifyNoInteractions(aws);
  }

  @Test
  void givenUnder14OrUnknownAge_whenConsent_thenOnlyGuardianAllowed() {
    assertThatThrownBy(() -> service.consent(owner, 1, 46, true, "STUDENT", false))
        .hasMessageContaining("400");
    assertThat(service.consent(owner, 1, 46, true, "GUARDIAN", false).granted()).isTrue();
    assertThat(service.consent(owner, 1, 46, true, "STUDENT", true).granted()).isTrue();
  }

  @Test
  void givenDisabled_whenStarting_thenRefusedBeforeCloudOrMicrophone() {
    service.enabled = false;
    assertThatThrownBy(() -> service.start(owner, 1, 46)).hasMessageContaining("503");
    verifyNoInteractions(aws);
  }

  @Test
  void givenForeignStudent_whenStarting_thenForbidden() {
    when(service.identity.requireLinkedStudent(1L, 46L)).thenThrow(new IllegalArgumentException());
    assertThatThrownBy(() -> service.start(owner, 1, 46)).hasMessageContaining("403");
    verifyNoInteractions(aws);
  }

  @Test
  void givenForeignAcademy_whenFinalizing_thenForbidden() {
    s.academyId = 13L;
    assertThatThrownBy(() -> service.finish(owner, s.id)).hasMessageContaining("403");
    verifyNoInteractions(service.records);
  }

  @Test
  void givenTranscribedChunk_whenDurablyCopied_thenAudioAndJobDeleted() {
    granted();
    when(aws.transcript(c.id)).thenReturn(Optional.of("일차방정식"));
    worker.chunk(c.id);
    assertThat(c.transcript).isEqualTo("일차방정식");
    assertThat(c.stage).isEqualTo("COPIED");
    verify(aws, never()).erase(any());
    worker.chunk(c.id);
    verify(aws).erase(c.id);
    assertThat(c.stage).isEqualTo("CLEAN");
  }

  @Test
  void givenFailedOrOldUpload_whenSwept_thenSourceDeleted() {
    c.receivedAt = Instant.now().minus(Duration.ofHours(25));
    worker.chunk(c.id);
    worker.chunk(c.id);
    verify(aws).erase(c.id);
    assertThat(s.state).isEqualTo("FAILED");
  }

  @Test
  void givenProcessedLesson_whenDraftReady_thenRecordCreatedOnlyOnConfirmationAndUndoOnce() {
    granted();
    s.finishedAt = Instant.now();
    s.state = "PROCESSING";
    c.stage = "CLEAN";
    c.transcript = "일차방정식";
    var fields =
        Map.of("scope", "일차방정식", "concepts", "", "difficulty", "", "homework", "", "next", "");
    when(aws.summarize(c.transcript)).thenReturn(fields);
    worker.session(s.id);
    assertThat(s.state).isEqualTo("DRAFT");
    verifyNoInteractions(service.records);
    var saved = mock(EasyLessonRecordService.LessonView.class);
    when(saved.lessonRecordId()).thenReturn(8L);
    when(service.records.createLesson(eq(1L), eq(46L), any(), eq("CODI"))).thenReturn(saved);
    service.confirm(owner, s.id, LessonPolicy.JSON.valueToTree(fields));
    service.confirm(owner, s.id, null);
    verify(service.records).createLesson(eq(1L), eq(46L), any(), eq("CODI"));
    service.undo(owner, s.id);
    service.undo(owner, s.id);
    verify(service.records).deleteLesson(1L, 8L);
  }

  @Test
  void givenConfirmedSevenDaysAgo_whenSwept_thenTranscriptPurgedAndLessonPreserved() {
    c.transcript = "강의";
    s.state = "CONFIRMED";
    s.draft = "{}";
    s.confirmedAt = Instant.now().minus(Duration.ofDays(7));
    worker.session(s.id);
    assertThat(c.transcript).isNull();
    assertThat(s.draft).isNull();
    verifyNoInteractions(service.records);
  }

  @Test
  void givenOtherStudents_whenPreparingModelInput_thenNamesMasked() {
    assertThat(LessonPolicy.mask("가나다와 나다가 공부했다", List.of("가나다", "나다")))
        .isEqualTo("[학생]와 [학생]가 공부했다");
  }

  @Test
  void givenExternalStudentMention_whenGroundingSummary_thenMaskNameAndRejectInventedContent() {
    String speech = "김가상과 함께 일차방정식을 공부했다";
    var response = LessonPolicy.JSON.createObjectNode();
    for (String key : LessonPolicy.FIELDS) response.put(key, "");
    response.put("scope", speech);
    response.putArray("names").add("김가상");
    assertThat(AwsLessonCloud.groundedFields(speech, response).get("scope"))
        .isEqualTo("[학생]과 함께 일차방정식을 공부했다");
    response.put("homework", "시험 준비");
    assertThatThrownBy(() -> AwsLessonCloud.groundedFields(speech, response))
        .hasMessage("요약 근거를 확인할 수 없습니다.");
  }

  @Test
  void givenAcknowledgedChunk_whenUploadRetried_thenIdempotentAndConflictOnDifferentBytes()
      throws Exception {
    granted();
    byte[] bytes = {0x1a, 0x45, (byte) 0xdf, (byte) 0xa3, 1};
    var stored = org.mockito.ArgumentCaptor.forClass(LessonChunk.class);
    service.upload(owner, s.id, 0, bytes);
    verify(service.chunks).save(stored.capture());
    when(service.chunks.findById(s.id + "-0")).thenReturn(Optional.of(stored.getValue()));
    service.upload(owner, s.id, 0, bytes);
    verify(aws).upload(s.id + "-0", bytes);
    byte[] different = bytes.clone();
    different[4] = 2;
    assertThatThrownBy(() -> service.upload(owner, s.id, 0, different)).hasMessageContaining("409");
    assertThatThrownBy(() -> service.upload(owner, s.id, 24, bytes)).hasMessageContaining("400");
  }

  @Test
  void givenPendingSession_whenConsentWithdrawn_thenRawTextAndDraftDiscarded() {
    granted();
    s.state = "DRAFT";
    s.draft = "{}";
    c.transcript = "합성 발화";
    when(service.sessions.findByAcademyIdAndStudentIdAndStateIn(12L, 46L, LessonPolicy.ACTIVE))
        .thenReturn(List.of(s));
    service.consent(owner, 1, 46, false, null, false);
    assertThat(s.state).isEqualTo("REVOKED");
    assertThat(s.draft).isNull();
    assertThat(c.transcript).isNull();
    worker.chunk(c.id);
    verify(aws).erase(c.id);
    verifyNoInteractions(service.records);
  }
}
