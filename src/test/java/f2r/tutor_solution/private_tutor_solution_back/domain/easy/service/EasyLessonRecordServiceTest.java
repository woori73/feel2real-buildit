package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyGradingRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyClassRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyGradingPhotoRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyGradingRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyLessonRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyWeaknessNoteRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

@DisplayName("EasyLessonRecordService — 학생부 수업·채점 기록 검증·오답 집계·사진 형식")
class EasyLessonRecordServiceTest {

  EasyGradingRecordRepository gradings;
  EasyGradingPhotoRepository photos;
  FileStorage storage;
  EasyWeaknessNoteRepository weaknesses;
  EasyLessonRecordService service;
  EasyBusiness biz;

  @BeforeEach
  void setUp() {
    EasyLessonRecordRepository lessons = mock(EasyLessonRecordRepository.class);
    gradings = mock(EasyGradingRecordRepository.class);
    photos = mock(EasyGradingPhotoRepository.class);
    EasyStudentRepository students = mock(EasyStudentRepository.class);
    EasyBusinessRepository businesses = mock(EasyBusinessRepository.class);
    storage = mock(FileStorage.class);
    weaknesses = mock(EasyWeaknessNoteRepository.class);
    service = new EasyLessonRecordService(lessons, gradings, photos, students, businesses,
        mock(EasyClassRepository.class), mock(EasyAttendanceService.class), storage, weaknesses,
        mock(f2r.tutor_solution.private_tutor_solution_back.infrastructure.image.ImageSanitizer.class));
    biz = EasyBusiness.builder().code("A").name("학원").active(true).build();
    ReflectionTestUtils.setField(biz, "businessId", 3L);
    EasyStudent s = EasyStudent.builder().name("김민수").status(EasyStudentStatus.ENROLLED).build();
    ReflectionTestUtils.setField(s, "studentId", 11L);
    when(businesses.findById(3L)).thenReturn(Optional.of(biz));
    when(students.findById(11L)).thenReturn(Optional.of(s));
    when(lessons.save(any())).thenAnswer(i -> i.getArgument(0));
    when(gradings.save(any())).thenAnswer(i -> i.getArgument(0));
  }

  @Test
  @DisplayName("given 아무 내용 없는 수업 기록 when 저장 then 거절, 잘못된 숙제 확인·날짜도 거절")
  void lesson_requiresContent() {
    // given & when & then
    assertThatThrownBy(() -> service.createLesson(3L, 11L, new LessonForm(null, "2026-11-20", " ", null, null, null, null), "WEB"))
        .hasMessageContaining("하나는");
    assertThatThrownBy(() -> service.createLesson(3L, 11L, new LessonForm(null, "2026-11-20", "3과", "MAYBE", null, null, null), "WEB"))
        .hasMessageContaining("숙제 확인");
    assertThatThrownBy(() -> service.createLesson(3L, 11L, new LessonForm(null, "11/20", "3과", null, null, null, null), "WEB"))
        .hasMessageContaining("YYYY-MM-DD");
  }

  @Test
  @DisplayName("given 수업 범위·숙제 when 저장 then 날짜·내용·숙제 확인 라벨이 담긴다")
  void lesson_saves() {
    // given & when
    var v = service.createLesson(3L, 11L, new LessonForm(null, "2026-11-20", " 능률 3과 ", "partial", "p.30~35", "p.36", null), "MCP");

    // then
    assertThat(v.lessonDate()).isEqualTo("2026-11-20");
    assertThat(v.lessonRange()).isEqualTo("능률 3과");
    assertThat(v.homeworkCheckLabel()).isEqualTo("일부 해 옴");
    assertThat(v.source()).isEqualTo("MCP");
  }

  @Test
  @DisplayName("given 맞은 수가 전체보다 많음·내용 없음 when 채점 저장 then 거절")
  void grading_validatesCounts() {
    // given & when & then
    assertThatThrownBy(() -> service.createGrading(3L, 11L,
        new GradingForm(null, "2026-11-20", "문법", null, 10, 11, List.of(), null, null), "WEB")).hasMessageContaining("많습니다");
    assertThatThrownBy(() -> service.createGrading(3L, 11L,
        new GradingForm(null, "2026-11-20", "문법", null, null, null, List.of(), " ", "GRADED"), "WEB")).hasMessageContaining("하나는");
  }

  @Test
  @DisplayName("given 틀린 문항 when 채점 저장 then JSON으로 저장되고 다시 읽힌다(긴 이유는 300자로 자름)")
  void grading_wrongItemsRoundTrip() {
    // given
    String longReason = "가".repeat(400);

    // when
    GradingView v = service.createGrading(3L, 11L, new GradingForm(null, "2026-11-20", "문법", "능률 3과", 20, 18,
        List.of(new WrongItem("3", "관계대명사", "what/that 혼동"), new WrongItem("7", null, longReason)), "관계대명사 복습", null), "MCP");

    // then
    assertThat(v.wrongItems()).hasSize(2);
    assertThat(v.wrongItems().get(0)).isEqualTo(new WrongItem("3", "관계대명사", "what/that 혼동"));
    assertThat(v.wrongItems().get(1).reason()).hasSize(300);
  }

  @Test
  @DisplayName("given 여러 채점 when 오답 집계 then 유형별 횟수(유형 없으면 분야) 많은 순, 마지막 날짜")
  void wrongTopics() {
    // given
    var a = new GradingView(1L, 11L, null, "2026-11-18", "문법", null, 10, 8,
        List.of(new WrongItem("1", "관계대명사", ""), new WrongItem("2", "시제", "")), null, "GRADED", "WEB", List.of());
    var b = new GradingView(2L, 11L, null, "2026-11-20", "문법", null, 10, 8,
        List.of(new WrongItem("4", "관계대명사", ""), new WrongItem("5", null, "")), null, "GRADED", "WEB", List.of());

    // when
    var topics = EasyLessonRecordService.wrongTopics(List.of(b, a));

    // then
    assertThat(topics.get(0)).isEqualTo(new EasyLessonRecordService.TopicCount("관계대명사", 2, "2026-11-20"));
    assertThat(topics).extracting(EasyLessonRecordService.TopicCount::topic).containsExactly("관계대명사", "문법", "시제");
  }

  @Test
  @DisplayName("given 파일 앞부분 when 이미지 판별 then JPEG·PNG·WebP만, 나머지(PDF·실행 파일)는 거절")
  void imageExtension() {
    // given & when & then
    assertThat(EasyLessonRecordService.imageExtension(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0})).isEqualTo("jpg");
    assertThat(EasyLessonRecordService.imageExtension(new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A})).isEqualTo("png");
    assertThat(EasyLessonRecordService.imageExtension("RIFF0000WEBPVP8 ".getBytes())).isEqualTo("webp");
    assertThat(EasyLessonRecordService.imageExtension("%PDF-1.7".getBytes())).isNull();
    assertThat(EasyLessonRecordService.imageExtension(new byte[] {0x4D, 0x5A, 0, 0})).isNull();
  }

  @Test
  @DisplayName("given 다른 사업체 채점·PDF 파일 when 사진 올리기 then 거절하고 저장소에 쓰지 않는다")
  void addPhoto_rejects() throws Exception {
    EasyGradingRecord mine = EasyGradingRecord.builder().business(biz).gradedOn(java.time.LocalDate.now()).build();
    when(gradings.lockForPhoto(3L, 5L)).thenReturn(Optional.empty());
    when(gradings.lockForPhoto(3L, 6L)).thenReturn(Optional.of(mine));

    // when & then
    assertThatThrownBy(() -> service.addPhoto(3L, 5L, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, "STUDENT", 1L))
        .hasMessageContaining("다른 사업체");
    assertThatThrownBy(() -> service.addPhoto(3L, 6L, "%PDF-1.7".getBytes(), "STUDENT", 1L)).hasMessageContaining("JPEG");
    verify(storage, never()).saveImage(any(), any(), any(), any());
  }

  @Test
  void rejectsEleventhPhotoBeforeWriting() throws Exception {
    var grading = EasyGradingRecord.builder().business(biz).build();
    when(gradings.lockForPhoto(3L, 6L)).thenReturn(Optional.of(grading));
    when(photos.findByGrading_GradingIdOrderByPhotoIdAsc(6L))
        .thenReturn(java.util.Collections.nCopies(EasyLessonRecordService.MAX_PHOTOS, null));
    byte[] jpegHeader = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    assertThatThrownBy(() -> service.addPhoto(3L, 6L, jpegHeader, "STUDENT", 1L))
        .hasMessageContaining("10장");
    verify(storage, never()).saveImage(any(), any(), any(), any());
    verify(photos, never()).save(any());
  }

  @Test
  @DisplayName("given 채점 준비(PENDING) when 결과 없이 저장 then 통과, 나중에 결과 저장하면 GRADED·맞은 수 자동 계산")
  void pendingThenResult() {
    // given
    GradingView pending = service.createGrading(3L, 11L,
        new GradingForm(null, "2026-11-20", "문법", "능률 3과", null, null, List.of(), null, "pending"), "WEB");
    EasyGradingRecord saved = EasyGradingRecord.builder().business(biz)
        .student(EasyStudent.builder().name("김민수").status(EasyStudentStatus.ENROLLED).build())
        .gradedOn(java.time.LocalDate.of(2026, 11, 20)).subjectArea("문법").status("PENDING").build();
    ReflectionTestUtils.setField(saved.getStudent(), "studentId", 11L);
    ReflectionTestUtils.setField(saved, "gradingId", 8L);
    when(gradings.findById(8L)).thenReturn(Optional.of(saved));

    // when
    GradingView done = service.saveResult(3L, 8L, new EasyLessonRecordService.ResultForm(10, null,
        List.of(new WrongItem("3", "관계대명사", "what")), "복습", null));

    // then
    assertThat(pending.status()).isEqualTo("PENDING");
    assertThat(done.status()).isEqualTo("GRADED");
    assertThat(done.correctCount()).isEqualTo(9);
    assertThat(done.subjectArea()).isEqualTo("문법");
  }

  @Test
  @DisplayName("given 잘못된 사진 종류·채점 상태·약점 정도 when 저장 then 거절")
  void rejectsBadKindStatusLevel() {
    // given
    EasyGradingRecord mine = EasyGradingRecord.builder().business(biz).student(null).gradedOn(java.time.LocalDate.now()).build();
    ReflectionTestUtils.setField(mine, "gradingId", 6L);
    when(gradings.lockForPhoto(3L, 6L)).thenReturn(Optional.of(mine));

    // when & then
    assertThatThrownBy(() -> service.addPhoto(3L, 6L, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, "SELFIE", 1L))
        .hasMessageContaining("사진 종류");
    assertThatThrownBy(() -> service.createGrading(3L, 11L,
        new GradingForm(null, "2026-11-20", null, null, 1, 1, List.of(), null, "DONE"), "WEB")).hasMessageContaining("채점 상태");
    assertThatThrownBy(() -> service.saveWeakness(3L, 11L, "관계대명사 약함",
        List.of(new EasyLessonRecordService.WeaknessTopic("관계대명사", "VERY", null)), "MCP")).hasMessageContaining("HIGH");
    assertThatThrownBy(() -> service.saveWeakness(3L, 11L, " ", List.of(), "MCP")).hasMessageContaining("약점 정리");
  }

  private EasyGradingRecord appGrading(long id, String day, int total, int correct, List<WrongItem> wrong) {
    EasyStudent st = EasyStudent.builder().name("김민수").status(EasyStudentStatus.ENROLLED).build();
    ReflectionTestUtils.setField(st, "studentId", 11L);
    EasyGradingRecord g = EasyGradingRecord.builder().business(biz).student(st).gradedOn(java.time.LocalDate.parse(day))
        .subjectArea("디지털 모의고사").material("기말 1회 · 1번째 응시").totalCount(total).correctCount(correct)
        .wrongItems(EasyLessonRecordService.wrongJson(wrong)).feedback("재원생 앱 자동 기록").status("GRADED").source("APP")
        .build();
    ReflectionTestUtils.setField(g, "gradingId", id);
    return g;
  }

  @SuppressWarnings("unchecked")
  private List<GradingView> bookGradings() {
    return (List<GradingView>) service.studentBook(3L, 11L).get("gradings");
  }

  @Test
  @DisplayName("given 문항을 하나도 풀지 않은 앱 응시(0/3, 모두 「내 답 없음」) when 학생부 then 미응시로 보이고 점수·오답 집계에서 빠진다")
  void studentBook_emptyAppAttemptIsNotTaken() {
    // given
    when(gradings.findByBusiness_BusinessIdAndStudent_StudentIdOrderByGradedOnDescGradingIdDesc(3L, 11L)).thenReturn(List.of(
        appGrading(1L, "2026-12-05", 3, 0, List.of(new WrongItem("1", "", "내 답 없음 · 정답 ②"),
            new WrongItem("2", "", "내 답 없음 · 정답 ③"), new WrongItem("3", "", "내 답 없음 · 정답 ①")))));

    // when
    var book = service.studentBook(3L, 11L);
    var g = bookGradings().get(0);

    // then
    assertThat(g.status()).isEqualTo(EasyLessonRecordService.NOT_TAKEN);
    assertThat(g.totalCount()).isNull();
    assertThat(g.correctCount()).isNull();
    assertThat(g.wrongItems()).isEmpty();
    assertThat((List<?>) book.get("wrongTopics")).isEmpty();
  }

  @Test
  @DisplayName("given 제한 시간을 넘겨 제출된 앱 응시 when 학생부 then 시간 초과로 보이고 점수·오답 집계에서 빠진다")
  void studentBook_lateAppAttemptIsTimeout() {
    // given
    when(gradings.findByBusiness_BusinessIdAndStudent_StudentIdOrderByGradedOnDescGradingIdDesc(3L, 11L)).thenReturn(List.of(
        appGrading(2L, "2026-12-08", 3, 1, List.of(new WrongItem("1", "어법", "내 답 ① · 정답 ②"),
            new WrongItem("2", "", "내 답 없음 · 정답 ③")))));
    service.setAppTimeouts(ids -> java.util.Set.of(2L));

    // when
    var book = service.studentBook(3L, 11L);
    var g = bookGradings().get(0);

    // then
    assertThat(g.status()).isEqualTo(EasyLessonRecordService.TIMEOUT);
    assertThat(g.totalCount()).isNull();
    assertThat(g.wrongItems()).isEmpty();
    assertThat((List<?>) book.get("wrongTopics")).isEmpty();
  }

  @Test
  @DisplayName("given 정답 없는 문항(녹음·서술형 — 「정답 없음」)이 섞인 앱 응시 when 학생부 then 그 문항은 틀린 문항·전체 수에서 빠진다")
  void studentBook_keylessItemsExcluded() {
    // given
    when(gradings.findByBusiness_BusinessIdAndStudent_StudentIdOrderByGradedOnDescGradingIdDesc(3L, 11L)).thenReturn(List.of(
        appGrading(3L, "2026-12-09", 4, 1, List.of(new WrongItem("2", "어법", "내 답 ① · 정답 ②"),
            new WrongItem("3", "", "내 답 [녹음 응답 저장됨 — 길이 12KB] · 정답 없음"), new WrongItem("4", "", "내 답 없음 · 정답 없음")))));

    // when
    var book = service.studentBook(3L, 11L);
    var g = bookGradings().get(0);

    // then
    assertThat(g.status()).isEqualTo("GRADED");
    assertThat(g.totalCount()).isEqualTo(2);
    assertThat(g.correctCount()).isEqualTo(1);
    assertThat(g.wrongItems()).extracting(WrongItem::no).containsExactly("2");
    assertThat((List<EasyLessonRecordService.TopicCount>) book.get("wrongTopics"))
        .containsExactly(new EasyLessonRecordService.TopicCount("어법", 1, "2026-12-09"));
  }

  @Test
  @DisplayName("given 정상 앱 응시와 원장 채점(WEB) when 학생부 then 둘 다 그대로(GRADED·점수·틀린 문항 유지)")
  void studentBook_normalRecordsUnchanged() {
    // given
    EasyGradingRecord web = EasyGradingRecord.builder().business(biz).student(appGrading(9L, "2026-12-01", 1, 1, List.of()).getStudent())
        .gradedOn(java.time.LocalDate.parse("2026-12-01")).subjectArea("문법").totalCount(10).correctCount(0)
        .wrongItems(EasyLessonRecordService.wrongJson(List.of(new WrongItem("1", "시제", "내 답 없음 · 정답 없음"))))
        .status("GRADED").source("WEB").build();
    ReflectionTestUtils.setField(web, "gradingId", 5L);
    when(gradings.findByBusiness_BusinessIdAndStudent_StudentIdOrderByGradedOnDescGradingIdDesc(3L, 11L)).thenReturn(List.of(
        appGrading(4L, "2026-12-10", 3, 2, List.of(new WrongItem("1", "어법", "내 답 ① · 정답 ②"))), web));
    service.setAppTimeouts(ids -> java.util.Set.of());

    // when
    var list = bookGradings();

    // then
    assertThat(list.get(0).status()).isEqualTo("GRADED");
    assertThat(list.get(0).totalCount()).isEqualTo(3);
    assertThat(list.get(0).correctCount()).isEqualTo(2);
    assertThat(list.get(0).wrongItems()).hasSize(1);
    assertThat(list.get(1).status()).isEqualTo("GRADED");
    assertThat(list.get(1).totalCount()).isEqualTo(10);
    assertThat(list.get(1).wrongItems()).hasSize(1);
  }
}
