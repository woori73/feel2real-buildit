package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@DisplayName("CoordRecordActions — 학생부 말 명령(수업 기록·채점 기록) 초안·실행·되돌리기")
class CoordRecordActionsTest {

  static final JsonMapper JSON = JsonMapper.builder().build();
  EasyLessonRecordService records;
  CoordRecordActions actions;
  CoordGradingEvents gradingEvents;

  @BeforeEach
  void setUp() {
    records = mock(EasyLessonRecordService.class);
    EasyStudentRepository students = mock(EasyStudentRepository.class);
    EasyStudent s = EasyStudent.builder().name("김민수").status(EasyStudentStatus.ENROLLED).build();
    ReflectionTestUtils.setField(s, "studentId", 11L);
    when(students.findById(11L)).thenReturn(Optional.of(s));
    Clock clock = Clock.fixed(LocalDateTime.of(2026, 11, 20, 18, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
    var identities = mock(CoordStudentIdentity.class);
    when(identities.require(eq(3L), eq(s), any())).thenReturn(
        new CoordStudentIdentity.Candidate(11L, "김○수", 2, List.of("가반"), "test-ref"));
    gradingEvents = mock(CoordGradingEvents.class);
    actions = new CoordRecordActions(records, students, identities, gradingEvents, clock);
  }

  ObjectNode args() {
    return JSON.createObjectNode().put("studentId", 11);
  }

  @Test
  @DisplayName("given 날짜 없이 수업 범위·숙제 when LESSON 초안 then 오늘 날짜, AI 제목은 가린 이름")
  void lessonDraft() {
    // given & when
    var d = actions.prepare("RECORD", 3L, "lesson", args().put("lessonRange", "능률 3과 p.40~45")
        .put("homeworkCheck", "done").put("nextHomework", "p.46~47"));

    // then
    assertThat(d.kind()).isEqualTo(CoordRecordActions.LESSON_RECORD);
    assertThat(d.aiTitle()).isEqualTo("김○수 · 2026-11-20 수업 기록 · 수업 범위: 능률 3과 p.40~45 / 숙제: 다 해 옴 / 낸 숙제: p.46~47");
    assertThat(d.title()).startsWith("김민수");
  }

  @Test
  @DisplayName("given 전체 20·틀린 2문항(맞은 수 없음) when GRADING 초안 then 맞은 수 18로 계산, 제목에 점수·틀린 번호")
  void gradingDraftComputesCorrect() {
    // given
    var a = args().put("subjectArea", "문법").put("totalCount", 20).put("feedback", "관계대명사 복습");
    a.putArray("wrongItems").add(JSON.createObjectNode().put("no", "3").put("topic", "관계대명사").put("reason", "what/that"))
        .add(JSON.createObjectNode().put("no", "7").put("topic", "시제"));

    // when
    var d = actions.prepare("RECORD", 3L, "GRADING", a);

    // then
    assertThat(d.plan()).containsEntry("correctCount", 18);
    assertThat(d.aiTitle()).contains("김○수", "학년", "반", "문법", "2026-11-20 채점 기록", "18/20", "틀린 문항 3,7");
    assertThat(d.title()).isEqualTo(d.aiTitle()).doesNotContain("김민수");
  }

  @Test
  @DisplayName("시험 식별자는 날짜가 달라도 같고, 식별자 없는 사건은 학생·사업체·수업 날짜로 구분한다")
  void gradingEventKeysFollowRealTarget() {
    // given
    var one = args().put("examRef", " ENG-12 ").put("gradedOn", "2026-11-19");
    var next = one.deepCopy().put("gradedOn", "2026-11-20");
    // when
    var original = actions.prepare("RECORD", 3L, "GRADING", one).plan();
    var changedDay = actions.prepare("RECORD", 3L, "GRADING", next).plan();
    // then
    assertThat(original).containsEntry("gradingEventKey", changedDay.get("gradingEventKey")).doesNotContainKey("examRef");
    assertThat(original.get("gradingEventKey")).isNotEqualTo(CoordGradingEvents.key(3, 11, "2026-11-19", "OTHER"));
    String dateKey = CoordGradingEvents.key(3, 11, "2026-11-19", null);
    assertThat(dateKey).isNotIn(CoordGradingEvents.key(3, 12, "2026-11-19", null),
        CoordGradingEvents.key(4, 11, "2026-11-19", null), CoordGradingEvents.key(3, 11, "2026-11-20", null));
    var dateOnly = actions.prepare("RECORD", 3L, "GRADING", args().put("lessonDate", "2026-11-19")).plan();
    assertThat(dateOnly).containsEntry("gradedOn", "2026-11-19").containsEntry("gradingEventKey", dateKey);
  }

  @Test
  @DisplayName("채점에 연결한 수업 기록은 실제 학생과 날짜가 일치해야 하며 미리보기에는 그 반이 나온다")
  void gradingPreviewUsesTheLinkedLesson() {
    // given
    var lesson = new LessonView(19L, 11L, 72L, "B반", "2026-11-19", null, null, null, null, null, null, "WEB");
    when(records.lesson(3L, 19L)).thenReturn(lesson);
    when(records.lesson(3L, 20L)).thenReturn(
        new LessonView(20L, 99L, 72L, "B반", "2026-11-19", null, null, null, null, null, null, "WEB"));
    var request = args().put("lessonRecordId", 19L).put("subjectArea", "문법");
    // when / then
    var draft = actions.prepare("RECORD", 3L, "GRADING", request);
    assertThat(draft.plan()).containsEntry("classId", 72L).containsEntry("gradedOn", "2026-11-19");
    assertThat(draft.title()).contains("김○수", "B반", "과목 문법", "2026-11-19").doesNotContain("김민수");
    assertThatThrownBy(() -> actions.prepare("RECORD", 3L, "GRADING", request.deepCopy().put("lessonRecordId", 20L)))
        .hasMessageContaining("학생이 일치");
    assertThatThrownBy(() -> actions.prepare("RECORD", 3L, "GRADING", request.deepCopy().put("lessonDate", "2026-11-20")))
        .hasMessageContaining("날짜가 일치");
  }

  @Test
  @DisplayName("given 이상한 값 when 초안 then 거절(없는 action·잘못된 숙제 확인·날짜 형식·내용 없음·학생 없음)")
  void draftRejectsInvalid() {
    // given & when & then
    assertThatThrownBy(() -> actions.prepare("RECORD", 3L, "DELETE", args())).hasMessageContaining("action");
    assertThatThrownBy(() -> actions.prepare("RECORD", 3L, "LESSON", args().put("homeworkCheck", "maybe")))
        .hasMessageContaining("homeworkCheck");
    assertThatThrownBy(() -> actions.prepare("RECORD", 3L, "LESSON", args().put("lessonDate", "11월 20일").put("lessonRange", "x")))
        .hasMessageContaining("YYYY-MM-DD");
    assertThatThrownBy(() -> actions.prepare("RECORD", 3L, "LESSON", args())).hasMessageContaining("하나는");
    assertThatThrownBy(() -> actions.prepare("RECORD", 3L, "LESSON", JSON.createObjectNode())).hasMessageContaining("studentId");
  }

  @Test
  @DisplayName("given 채점 초안 when 실행 후 되돌리기 then MCP 출처로 저장, 학생부 링크(사진 올리기) 반환, 되돌리면 삭제")
  void gradingExecuteAndUndo() {
    // given
    var a = args().put("totalCount", 10).put("correctCount", 9);
    a.putArray("wrongItems").add(JSON.createObjectNode().put("no", "4"));
    var d = actions.prepare("RECORD", 3L, "GRADING", a);
    when(gradingEvents.createOnce(any(), any())).thenAnswer(call ->
        new CoordGradingEvents.Saved(call.<java.util.function.LongSupplier>getArgument(1).getAsLong(), false));
    when(records.createGrading(eq(3L), eq(11L), any(), eq("MCP"))).thenReturn(
        new GradingView(55L, 11L, null, "2026-11-20", null, null, 10, 9, List.of(new WrongItem("4", null, null)), null, "GRADED", "MCP", List.of()));

    // when
    Map<String, Object> r = actions.execute(d.kind(), JSON.valueToTree(d.plan()));
    actions.undo(d.kind(), JSON.valueToTree(d.plan()), JSON.valueToTree(r));

    // then
    verify(records).createGrading(3L, 11L, new GradingForm(null, "2026-11-20", null, null, 10, 9,
        List.of(new WrongItem("4", null, null)), null, "GRADED"), "MCP");
    assertThat(r).containsEntry("linkPath", "/easy/records?businessId=3&studentId=11&grading=55");
    verify(records).deleteGrading(3L, 55L);
  }

  @Test
  @DisplayName("given 수업 초안 when 실행 후 되돌리기 then 수업 기록 생성·삭제")
  void lessonExecuteAndUndo() {
    // given
    var d = actions.prepare("RECORD", 3L, "LESSON", args().put("lessonDate", "2026-11-19").put("teacherNote", "집중 좋음"));
    when(records.createLesson(eq(3L), eq(11L), any(), eq("MCP"))).thenReturn(
        new LessonView(77L, 11L, null, null, "2026-11-19", null, null, null, null, null, "집중 좋음", "MCP"));

    // when
    Map<String, Object> r = actions.execute(d.kind(), JSON.valueToTree(d.plan()));
    actions.undo(d.kind(), JSON.valueToTree(d.plan()), JSON.valueToTree(r));

    // then
    verify(records).createLesson(3L, 11L, new LessonForm(null, "2026-11-19", null, null, null, null, "집중 좋음"), "MCP");
    verify(records).deleteLesson(3L, 77L);
  }

  @Test
  @DisplayName("given 학생부 when AI용 조회 then 이름은 가리고 학교는 뺀다")
  void bookMasks() {
    // given
    when(records.studentBook(3L, 11L)).thenReturn(new java.util.LinkedHashMap<>(Map.of(
        "studentId", 11L, "name", "김민수", "school", "가짜중", "gradings", List.of())));

    // when
    Map<String, Object> out = actions.book(3L, 11L);

    // then
    assertThat(out).containsEntry("displayName", "김○수").doesNotContainKeys("name", "school");
  }

  @Test
  @DisplayName("given 채점 전 기록 사진 when AI용 사진 묶음 then 종류 라벨·이미지 순서가 같고 채점 안내가 있다, 사진 없으면 거절")
  void photosBundle() throws Exception {
    // given
    when(records.grading(3L, 9L)).thenReturn(new GradingView(9L, 11L, null, "2026-11-20", "문법", "3과", null, null,
        List.of(), null, "PENDING", "WEB", List.of()));
    when(records.photosForAi(3L, 9L)).thenReturn(List.of(
        new EasyLessonRecordService.AiPhoto(1L, "QUESTION", new byte[] {1}),
        new EasyLessonRecordService.AiPhoto(2L, "STUDENT", new byte[] {2})));
    when(records.grading(3L, 10L)).thenReturn(new GradingView(10L, 11L, null, "2026-11-20", null, null, null, null,
        List.of(), null, "PENDING", "WEB", List.of()));
    when(records.photosForAi(3L, 10L)).thenReturn(List.of());

    // when
    var bundle = actions.photos(3L, 9L);

    // then
    assertThat(bundle.labels()).containsExactly("문제지 #1", "학생 답안 #2");
    assertThat(bundle.images()).hasSize(2);
    assertThat(bundle.meta().get("instruction").toString()).contains("추측하지", "f2r_grading_save");
    assertThatThrownBy(() -> actions.photos(3L, 10L)).hasMessageContaining("사진이 없습니다");
  }

  @Test
  @DisplayName("given 약점 정리 when 저장 then 기존 학생부 화면 주소를 돌려준다")
  void saveWeakness() {
    var w = args().put("summary", "관계대명사 약함");
    w.putArray("topics").add(JSON.createObjectNode().put("topic", "관계대명사").put("level", "HIGH"));
    when(records.saveWeakness(eq(3L), eq(11L), eq("관계대명사 약함"), any(), eq("MCP"))).thenReturn(
        new EasyLessonRecordService.WeaknessView(4L, "관계대명사 약함",
            List.of(new EasyLessonRecordService.WeaknessTopic("관계대명사", "HIGH", null)), "MCP", "2026-11-20"));

    Map<String, Object> n = actions.saveWeakness(3L, w);

    assertThat(n).containsEntry("noteId", 4L).containsEntry("bookPath", "/easy/records?businessId=3&studentId=11");
  }
}
