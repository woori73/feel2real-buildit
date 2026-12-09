package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.EntityManager;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.transcribe.model.*;
import tools.jackson.databind.json.JsonMapper;

class MeetingPhaseOneTest {
  private final JsonMapper json = JsonMapper.builder().build();

  static byte[] form(String... rows) throws IOException {
    var data = new ByteArrayOutputStream();
    try (var z = new ZipOutputStream(data)) {
      z.putNextEntry(new ZipEntry("mimetype"));
      z.write("application/hwp+zip".getBytes(StandardCharsets.US_ASCII));
      z.closeEntry();
      var section =
          new StringBuilder("<hs:sec xmlns:hs='urn:section' xmlns:hp='" + PlanHwpx.HP + "'>");
      section.append("<hp:p><hp:run><hp:t>공고 안내</hp:t></hp:run></hp:p><hp:p><hp:run><hp:tbl>");
      for (String s : rows) {
        section.append("<hp:tr>");
        for (String value : List.of(s, ""))
          section
              .append("<hp:tc><hp:subList><hp:p><hp:run><hp:t>")
              .append(value)
              .append("</hp:t></hp:run></hp:p></hp:subList></hp:tc>");
        section.append("</hp:tr>");
      }
      section.append("</hp:tbl></hp:run></hp:p></hs:sec>");
      z.putNextEntry(new ZipEntry("Contents/section0.xml"));
      z.write(section.toString().getBytes(StandardCharsets.UTF_8));
      z.closeEntry();
    }
    return data.toByteArray();
  }

  AnnouncementProfile profile(List<String> formats, int limit) {
    return new AnnouncementProfile(
        formats,
        limit,
        1,
        "시험 글꼴",
        11d,
        9d,
        145,
        Map.of("section0-t0-r0-c1", 4),
        List.of("section0-p0"),
        List.of("공고 안내"),
        Set.of());
  }

  @Test
  void
      givenTwoUnrelatedTemplates_whenExtractingAndFilling_thenStructureAndApprovedOutputFollowEachSource()
          throws Exception {
    var model = mock(ClaudeCodiChatEngine.class);
    var notes = new MeetingNotes(json, model);
    var one = new PlanHwpx(form("재료 선택", "실험 관찰"));
    var two = new PlanHwpx(form("재배 일지", "변화", "마무리"));
    var a = profile(List.of("docx", "pdf"), 3);
    var b = profile(List.of("hwpx"), 5);
    when(model.meetingSummary(eq(AnnouncementProfile.RULES), contains("실험 관찰")))
        .thenReturn(json.writeValueAsString(a));
    when(model.meetingSummary(eq(AnnouncementProfile.RULES), contains("재배 일지")))
        .thenReturn(json.writeValueAsString(b));
    var p = notes.profile(one, "제출 PDF 또는 DOCX");
    var q = notes.profile(two, "제출 HWPX");
    assertThat(p.output()).isEqualTo("pdf");
    assertThat(q.output()).isEqualTo("hwpx");
    assertThat(one.cells()).hasSize(5);
    assertThat(two.cells()).hasSize(7);
    for (var template : List.of(one, two)) {
      var edited =
          new PlanHwpx(template.fill(Map.of("section0-t0-r0-c1", "가명 결과"), List.of("section0-p0")));
      assertThat(edited.structure())
          .extracting(PlanHwpx.Block::text)
          .contains("가명 결과")
          .doesNotContain("공고 안내");
    }
    assertThat(p.warnings(4, false, Map.of())).isEmpty();
    assertThat(p.warnings(5, false, Map.of())).containsExactly("본문 4쪽으로 3쪽 한도를 넘습니다.");
    assertThat(q.warnings(7, true, Map.of())).containsExactly("본문 추정 6쪽으로 5쪽 한도를 넘습니다.");
  }

  @Test
  void givenPriorEdition_whenCurrentRulesChange_thenKeepNewRulesAndDiscardOldAddresses() {
    var old = profile(List.of("pdf"), 3);
    var fresh =
        new AnnouncementProfile(
            List.of("docx"),
            2,
            0,
            null,
            null,
            null,
            null,
            Map.of(),
            List.of(),
            List.of("새 공고"),
            Set.of("bodyFont"));
    var merged = fresh.defaultsFrom(old, false);
    assertThat(merged.output()).isEqualTo("docx");
    assertThat(merged.bodyPages()).isEqualTo(2);
    assertThat(merged.bodyFont()).isEqualTo(old.bodyFont());
    assertThat(fresh.defaultsFrom(old, true).bodyFont()).isNull();
    assertThat(merged.omitBlocks()).isEmpty();
    assertThat(merged.characterLimits()).isEmpty();
    var unlimited =
        new AnnouncementProfile(
            List.of(),
            null,
            null,
            null,
            null,
            null,
            null,
            Map.of(),
            List.of(),
            List.of("본문 분량 자유"),
            Set.of());
    assertThat(unlimited.defaultsFrom(old, true).bodyPages()).isNull();
    assertThat(unlimited.defaultsFrom(old, true).formats()).isEmpty();
  }

  @Test
  void givenRewrittenTemplate_whenOfficeReadsLocalHeaders_thenEveryPartAlreadyHasItsCompressedSize()
      throws Exception {
    byte[] bytes = new PlanHwpx(form("측정")).fill(Map.of("section0-t0-r0-c1", "합성 내용"));
    try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      for (ZipEntry item; (item = zip.getNextEntry()) != null; )
        assertThat(item.getCompressedSize()).isNotNegative();
    }
  }

  @Test
  void givenUnknownFormatOrForeignAddress_whenConfirming_thenAskOneQuestionOrReject()
      throws Exception {
    var rules = profile(List.of(), 2);
    assertThatThrownBy(rules::output).hasMessageContaining(AnnouncementProfile.QUESTION);
    var bad =
        new AnnouncementProfile(
            List.of("pdf"),
            null,
            null,
            null,
            null,
            null,
            null,
            Map.of(),
            List.of("other-t1"),
            List.of(),
            Set.of());
    assertThatThrownBy(() -> bad.validate(new PlanHwpx(form("기록")))).hasMessageContaining("400");
  }

  @Test
  void givenUnconfirmedOrOtherBusinessForm_whenExporting_thenNoOutput() {
    var db = mock(EntityManager.class);
    var records = new MeetingRecords(db, null, null, json);
    var owner = new MeetingRecords.Owner(1, 2, 3);
    var f = new PlanForm();
    f.ownerId = 1;
    f.academyId = 2;
    f.businessId = 3;
    f.id = "template";
    when(db.find(PlanForm.class, "template")).thenReturn(f);
    assertThatThrownBy(() -> records.export(owner, "template", 0)).hasMessageContaining("공고 프로필");
    assertThatThrownBy(() -> records.export(new MeetingRecords.Owner(1, 2, 4), "template", 0))
        .hasMessageContaining("403");
  }

  @Test
  void givenNoConsentOrStudentLesson_whenBeginning_thenNoJobIsStored() {
    var db = mock(EntityManager.class);
    var records = new MeetingRecords(db, null, null, json);
    for (var req :
        List.of(
            new MeetingRecords.Begin(false, false, "mp4", 123, null),
            new MeetingRecords.Begin(true, true, "m4a", 123, null)))
      assertThatThrownBy(() -> records.begin(new MeetingRecords.Owner(1, 2, 3), req))
          .hasMessageContaining("동의");
    verifyNoInteractions(db);
  }

  @Test
  void givenAcceptedAudio_whenSubmittingBatch_thenUseTenantKeysKoreanAndSpeakerLabels() {
    var j = new RecordJob();
    j.id = "demo";
    j.businessId = 7;
    j.ownerId = 12;
    j.format = "m4a";
    var req = MeetingCloud.startRequest("fixture-bucket", j);
    assertThat(req.media().mediaFileUri()).endsWith("/meeting/7/12/demo/source.m4a");
    assertThat(req.languageCode()).isEqualTo(LanguageCode.KO_KR);
    assertThat(req.settings().showSpeakerLabels()).isTrue();
  }

  @Test
  void givenCompletedTranscription_whenWorkerPolls_thenDeleteSourceBeforeSummarizing() {
    var db = mock(MeetingRecords.class);
    var cloud = mock(MeetingCloud.class);
    var notes = mock(MeetingNotes.class);
    var j = new RecordJob();
    j.phase = "TRANSCRIBING";
    j.consentAt = Instant.now();
    when(cloud.status(j))
        .thenReturn(
            TranscriptionJob.builder()
                .transcriptionJobStatus(TranscriptionJobStatus.COMPLETED)
                .build());
    new MeetingWorker(db, cloud, notes).process(j);
    var order = inOrder(db, cloud);
    order.verify(cloud).removeOriginal(j);
    order.verify(db).advance(j, "SUMMARIZING", 0, null);
    verifyNoInteractions(notes);
  }

  @Test
  void givenTwoMentorProposals_whenOwnerSelectsOne_thenPersistOnlyThatChangeAndReuseItsVersion()
      throws Exception {
    var db = mock(EntityManager.class);
    var records = new MeetingRecords(db, null, null, json);
    var owner = new MeetingRecords.Owner(1, 2, 3);
    var form = new PlanForm();
    form.id = "form";
    form.ownerId = 1;
    form.academyId = 2;
    form.businessId = 3;
    form.confirmed = true;
    form.template = form("관찰", "개선");
    form.profileJson = json.writeValueAsString(profile(List.of("hwpx"), 3));
    when(db.find(PlanForm.class, form.id)).thenReturn(form);
    var job = new RecordJob();
    job.id = "meeting";
    job.ownerId = 1;
    job.academyId = 2;
    job.businessId = 3;
    job.formId = form.id;
    job.phase = "DONE";
    job.consentAt = Instant.now();
    job.reportJson =
        json.writeValueAsString(
            new MeetingNotes.Report(
                List.of(),
                List.of(new MeetingNotes.Advice("변화를 측정", 65, "측정", "", "")),
                List.of(
                    new MeetingNotes.Proposal(0, "section0-t0-r0-c1", "고른 내용"),
                    new MeetingNotes.Proposal(0, "section0-t0-r1-c1", "제외할 내용"))));
    when(db.find(RecordJob.class, job.id)).thenReturn(job);
    @SuppressWarnings("unchecked")
    var query =
        (jakarta.persistence.TypedQuery<String>)
            mock(jakarta.persistence.TypedQuery.class, RETURNS_SELF);
    when(db.createQuery(anyString(), eq(String.class))).thenReturn(query);
    var persisted = org.mockito.ArgumentCaptor.forClass(PlanVersion.class);
    when(query.getSingleResult()).thenReturn("{\"section0-t0-r0-c1\":\"고른 내용\"}");
    var saved = records.apply(owner, job.id, List.of(0));
    var again = records.apply(owner, job.id, List.of(0));
    verify(db, times(1)).persist(persisted.capture());
    assertThat(saved.version()).isEqualTo(1);
    assertThat(again.version()).isEqualTo(1);
    assertThat(persisted.getValue().changesJson).contains("고른 내용").doesNotContain("제외할 내용");
    assertThat(persisted.getValue().evidenceJson).contains("65", "측정");
  }

  @Test
  void givenMentorAdviceAndPrivateProposal_whenSharing_thenOnlyAdviceAndTimeAreIncluded() {
    var report =
        new MeetingNotes.Report(
            List.of(),
            List.of(new MeetingNotes.Advice("기록을 비교해 보세요", 72, "기록", "", "")),
            List.of(new MeetingNotes.Proposal(0, "slot", "비공개 계획")));
    assertThat(report.mentorCard())
        .contains("기록을 비교해 보세요", "1:12")
        .doesNotContain("비공개 계획", "slot");
    assertThat(MeetingNotes.request("fixture", "고정 지침", "자료").system().orElseThrow().toString())
        .containsIgnoringCase("ephemeral");
  }
}
