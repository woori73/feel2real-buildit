package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardGradingService;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.image.ImageSanitizer;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class CodiPhotoGradingTest {
  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(9L, "owner", "TUTOR");
  private final ParentNoticeService notices = mock(ParentNoticeService.class);
  private final DashboardAttendanceService students = mock(DashboardAttendanceService.class);
  private final DashboardGradingService records = mock(DashboardGradingService.class);
  private final CodiAgentModel model = mock(CodiAgentModel.class);
  private final CodiGradingVision.Model vision = mock(CodiGradingVision.Model.class);
  private final f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkReads reads = mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkReads.class);
  private final CodiWorkAgent agent = new CodiWorkAgent(notices, students, model,
      new AssistantModelBudget(20, 20, 3), records, vision, null, reads, null);
  private final CodiGradingPhotos photos = new CodiGradingPhotos(
      List.of(new CodiGradingPhotos.Photo("학생 답안", new byte[] { 1 })), "answer-digest");

  @Test void givenPdf_whenParsed_thenEachPageCountsAndNinePagesAreRejected() throws Exception {
    // given
    try (var document = new org.apache.pdfbox.pdmodel.PDDocument()) {
      document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
      var out = new java.io.ByteArrayOutputStream();
      document.save(out);
      var pdf = new MockMultipartFile("photos", "자료.pdf", "application/pdf", out.toByteArray());
      // when / then
      assertThat(CodiGradingPhotos.read(null, List.of(pdf)).items()).hasSize(1);
      for (int page = 1; page < 9; page++) document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
      out.reset(); document.save(out);
      var oversized = new MockMultipartFile("photos", "자료.pdf", "application/pdf", out.toByteArray());
      assertThatThrownBy(() -> CodiGradingPhotos.read(null, List.of(oversized))).hasMessageContaining("413");
    }
  }

  @Test void givenUploadedMaterial_whenAskedForSummary_thenReturnReadOnlyAnswer() {
    // given
    var offered = agent.send(owner, new CodiWorkAgent.Request(UUID.randomUUID(), null, null, null), photos);
    when(vision.describe(eq(photos), anyString())).thenReturn(new CodiGradingVision.Description("핵심 개념 두 가지입니다.","claude-sonnet-5-5"));
    when(reads.maskAttachmentText(eq(owner), anyString())).thenAnswer(call -> call.getArgument(1));
    // when
    var answer = agent.send(owner,new CodiWorkAgent.Request(UUID.randomUUID(), offered.conversationId(), "자료 요약",null));
    // then
    assertThat(answer.message()).contains("핵심 개념");
    assertThat(answer.cards()).isEmpty();
    verifyNoInteractions(students, records);
  }

  @Test void givenPhotoOnly_whenUploaded_thenOffersNextStepsWithoutRecordOrModelCall() {
    // given / when
    var answer = agent.send(owner, new CodiWorkAgent.Request(UUID.randomUUID(), null, "", null), photos);
    // then
    assertThat(answer.message()).contains("무엇을 할까요?");
    assertThat(answer.cards()).isEmpty();
    verifyNoInteractions(vision, records, students);
  }

  @Test
  void givenDuplicateNames_whenOwnerSelectsThenApprovesAndRetries_thenOnlySelectedStudentIsSaved() {
    // given
    when(notices.ownerAcademyId(owner)).thenReturn(1L);
    when(students.search(owner, new DashboardAttendanceService.Search(null, "김민수"))).thenReturn(Map.of(
        "businessId", 2L, "matches", List.of(candidate(10, 2), candidate(11, 3))));
    when(records.answerKey(owner, 1L, 2L, 11L, "ref-11", null)).thenReturn(Map.of());
    when(vision.grade(photos, Map.of())).thenReturn(result("DIRECT"));
    when(records.preview(eq(owner), eq(1L), eq(2L), eq(11L), eq("ref-11"), any(), any()))
        .thenAnswer(invocation -> new DashboardGradingService.Plan(1L, 2L, 11L, "ref-11",
            invocation.getArgument(5), LocalDate.of(2026, 12, 1), invocation.getArgument(6), "김○수 · 3학년 · 2번"));
    when(records.confirm(eq(owner), any())).thenReturn(new DashboardGradingService.Receipt(123L, false));

    // when
    var request = new CodiWorkAgent.Request(UUID.randomUUID(), null, "김민수 채점해서 저장", null);
    var choice = agent.send(owner, request, photos).cards().getFirst();
    assertThat(choice.choices()).extracting(CodiWorkAgent.Choice::label)
        .allSatisfy(label -> assertThat(label).contains("김○수").doesNotContain("김민수"));
    verifyNoInteractions(vision, records);
    assertThatThrownBy(() -> agent.send(owner, request, new CodiGradingPhotos(photos.items(), "different")))
        .isInstanceOf(ResponseStatusException.class);
    var selected = agent.send(owner, action(request.requestId(), "SELECT_STUDENT", choice.id(), choice.choices().getLast().id()));
    var card = selected.cards().getFirst();
    assertThat(card.status()).isEqualTo("review_required");
    assertThat(card.summary()).doesNotContain("김민수");
    verify(records, never()).confirm(any(), any());
    var approve = action(request.requestId(), "APPROVE", card.id(), null);

    // then
    var receipt = agent.send(owner, approve);
    assertThat(receipt.cards().getFirst().status()).isEqualTo("completed");
    assertThat(agent.send(owner, action(request.requestId(), "APPROVE", card.id(), null))).isEqualTo(receipt);
    verify(records, times(1)).confirm(eq(owner), argThat(plan -> plan.student().equals(11L)));
    verify(model, never()).workReply(any(), anyInt(), any());
  }

  @Test
  void givenPrintedExamCode_whenNoAnswerSheet_thenUseOnlyTheExistingMatchingWikiKey() {
    // given
    when(notices.ownerAcademyId(owner)).thenReturn(1L);
    when(students.search(owner, new DashboardAttendanceService.Search(null, "김민수"))).thenReturn(Map.of(
        "businessId", 2L, "matches", List.of(candidate(11, 3))));
    Map<String,Object> wiki = Map.of("examCode", "exam-1", "questions", List.of(Map.of("no", 2, "answer", "③")));
    when(records.answerKey(owner, 1L, 2L, 11L, "ref-11", null)).thenReturn(Map.of());
    when(records.answerKey(owner, 1L, 2L, 11L, "ref-11", "exam-1")).thenReturn(wiki);
    when(vision.grade(photos, Map.of())).thenReturn(Map.of("source", "INSUFFICIENT", "examCodeCandidate", "exam-1"));
    when(vision.grade(photos, wiki)).thenReturn(result("WIKI"));
    when(records.preview(eq(owner), eq(1L), eq(2L), eq(11L), eq("ref-11"), any(), any()))
        .thenAnswer(invocation -> {
          DashboardGradingService.Analysis analysis = invocation.getArgument(6);
          return new DashboardGradingService.Plan(1L, 2L, 11L, "ref-11", invocation.getArgument(5),
              LocalDate.of(2026, 12, 1), analysis, analysis.evidence());
        });

    // when / then
    var answer = agent.send(owner, new CodiWorkAgent.Request(UUID.randomUUID(), null, "김민수 채점", null), photos);
    assertThat(answer.cards().getFirst().summary()).isEqualTo("디지털 내신 Wiki (exam-1)");
    verify(records, never()).confirm(any(), any());
  }

  @Test
  void givenSpokenSentenceWithGrading_whenPhotosAttached_thenFirstWordIsSearchedAsStudentName() {
    // given: 말로 길게 요청한 문장(이름 + 설명 + 채점)
    when(notices.ownerAcademyId(owner)).thenReturn(1L);
    when(students.search(owner, new DashboardAttendanceService.Search(null, "태은"))).thenReturn(Map.of(
        "businessId", 2L, "matches", List.of(candidate(10, 2), candidate(11, 3))));

    // when
    var answer = agent.send(owner, new CodiWorkAgent.Request(UUID.randomUUID(), null,
        "태은 문제지와 답안이다 채점하고 결과를 알려 달라고", null), photos);

    // then: 400으로 거절하지 않고 그 이름으로 학생을 찾는다
    assertThat(answer.cards()).isNotEmpty();
    verify(students).search(owner, new DashboardAttendanceService.Search(null, "태은"));
  }

  @Test
  void givenSentenceWithoutGrading_whenPhotosAttached_thenDescribeWithoutStudentSearchOrRecord() {
    // given
    when(vision.describe(eq(photos), anyString())).thenReturn(
        new CodiGradingVision.Description("문제지와 답안이 첨부됐습니다.", "test"));
    when(reads.maskAttachmentText(eq(owner), anyString())).thenAnswer(call -> call.getArgument(1));
    // when
    var answer = agent.send(owner, new CodiWorkAgent.Request(UUID.randomUUID(), null,
        "태은 문제지와 답안입니다", null), photos);
    // then
    assertThat(answer.message()).isEqualTo("문제지와 답안이 첨부됐습니다.");
    assertThat(answer.cards()).isEmpty();
    verifyNoInteractions(students, records);
  }

  @Test
  void givenUnreadableAndConflictingItems_whenValidatingAnalysis_thenDiscardUncertainNumbersAndScore() {
    // given
    var response = new LinkedHashMap<>(result("KEY"));
    response.put("reviewNumbers", List.of("2"));
    response.put("unreadableNumbers", true);
    response.put("wrong", List.of(Map.of("no", "2", "topic", "어휘", "reason", "확인 필요"),
        Map.of("no", "3", "topic", "문법", "reason", "김민수 수 일치 오류")));

    // when / then
    var analysis = CodiGradingVision.analysis(response, null, "김민수");
    assertThat(analysis.total()).isNull();
    assertThat(analysis.wrong()).singleElement().satisfies(item -> {
      assertThat(item.no()).isEqualTo("3");
      assertThat(item.reason()).doesNotContain("김민수");
    });
    assertThat(analysis.review()).contains("번호를 읽을 수 없는", "2번");
    // DIRECT is invalid when a matching Wiki key existed: the model ignored the key it should have used.
    assertThatThrownBy(() -> CodiGradingVision.analysis(result("DIRECT"), "exam-9", "김민수"))
        .isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenPhotoUpload_whenDecoded_thenImageBytesArePreservedAndFakeImageIsRejected() throws Exception {
    // given / when
    var stream = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "png", stream);
    var valid = new MockMultipartFile("photos", "private-name.png", "image/png", stream.toByteArray());
    var sanitized = CodiGradingPhotos.read(new ImageSanitizer(), List.of(valid));

    // then
    assertThat(sanitized.items().getFirst().bytes()).containsExactly(stream.toByteArray());
    assertThat(sanitized.toString()).doesNotContain("private-name");
    assertThatThrownBy(() -> CodiGradingPhotos.read(new ImageSanitizer(),
        List.of(new MockMultipartFile("photos", "fake.jpg", "image/jpeg", "not a real image".getBytes()))))
        .isInstanceOf(ResponseStatusException.class);
  }

  @Test void givenLargeExamPhoto_whenPreparing_thenLongSideBecomes1600AndBytesShrink() throws Exception {
    // given: 긴 변 2400픽셀 시험지 사진(서버가 직접 줄인다. 예전에는 2,000픽셀을 넘으면 거절).
    var image = new BufferedImage(2400, 1800, BufferedImage.TYPE_INT_RGB);
    var g = image.createGraphics();
    g.setColor(java.awt.Color.WHITE);
    g.fillRect(0, 0, 2400, 1800);
    g.setColor(java.awt.Color.BLACK);
    g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.PLAIN, 28));
    for (int y = 40; y < 1800; y += 36) g.drawString("1. Which of the following best fits the passage? (A) (B) (C) " + y, 40, y);
    g.dispose();
    var png = new ByteArrayOutputStream();
    ImageIO.write(image, "jpeg", png);

    // when
    var photo = CodiGradingPhotos.read(new ImageSanitizer(), List.of(new MockMultipartFile("photos", png.toByteArray()))).items().getFirst();

    // then
    var size = new ImageSanitizer().readDimension(photo.bytes());
    assertThat(size.width()).isEqualTo(1600);
    assertThat(size.height()).isEqualTo(1200);
    assertThat(photo.mediaType().asString()).isEqualTo("image/jpeg");
    assertThat(photo.bytes().length).isLessThan(png.size());
  }

  @Test void givenSmallLightPhoto_whenFittingForModel_thenKeepOriginalPixels() throws Exception {
    // given
    var image = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
    var original = new CodiGradingPhotos.Photo("사진 1", new byte[]{1, 2, 3});

    // when
    var fitted = CodiGradingPhotos.forModel(original, image);

    // then
    assertThat(fitted).isSameAs(original);
  }

  @Test void givenJpegCommentAndTrailingBytes_whenPreparing_thenKeepOriginalCodedPixelsOnly() throws Exception {
    // given
    var jpeg = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(1500,20,BufferedImage.TYPE_INT_RGB),"jpeg",jpeg);
    byte[] pixels = jpeg.toByteArray();
    var file = new ByteArrayOutputStream();
    file.write(pixels,0,2);
    file.write(new byte[]{(byte)0xff,(byte)0xfe,0,5,1,2,3});
    file.write(pixels,2,pixels.length-2);
    file.write(new byte[]{7,8,9});
    // when
    var photo = CodiGradingPhotos.read(new ImageSanitizer(),List.of(new MockMultipartFile("photos",file.toByteArray()))).items().getFirst();
    // then: a light photo within the 1600-pixel model edge keeps its entropy-coded JPEG data unchanged
    assertThat(new ImageSanitizer().readDimension(photo.bytes()).width()).isEqualTo(1500);
    assertThat(CodiPhotoPayload.clean("test",pixels).bytes()).containsExactly(photo.bytes());
    assertThat(photo.mediaType().asString()).isEqualTo("image/jpeg");
  }

  @Test void givenUnreadableAnswer_whenFormattingItemResults_thenReturnVerdictWithoutInventingAnswer() {
    var item = Map.of("no","1","studentAnswer","확인 필요","keyAnswer","③","verdict","확인 필요","reason","필기가 흐립니다.");
    var result = CodiGradingVision.itemResults(Map.of("items",List.of(item)),"가명");
    assertThat(result).isEqualTo("1번 · 확인 필요 · 학생 답 확인 필요 · 정답 ③ · 필기가 흐립니다.");
  }

  private static Map<String, Object> candidate(long id, int grade) {
    return Map.of("studentId", id, "studentRef", "ref-" + id, "displayName", "김○수", "grade", grade, "classes", List.of("A반"));
  }

  private static Map<String, Object> result(String source) {
    return Map.of("source", source, "subject", "영어", "total", 3, "correct", 2, "matchesWiki", true,
        "wrong", List.of(Map.of("no", "2", "topic", "문법", "reason", "주어와 동사의 수가 맞지 않습니다.")),
        "reviewNumbers", List.of(), "unreadableNumbers", false);
  }

  private static CodiWorkAgent.Request action(UUID token, String action, String card, String choice) {
    return new CodiWorkAgent.Request(UUID.randomUUID(), token, null, new CodiWorkAgent.Action(action, card, choice));
  }
}
