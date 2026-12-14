package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentLearningRecord;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** 원장·강사 코디 f2r_student_book의 학습 기록과 결과 검토 링크(그 학원 기록에서만, 가명). */
class CoordLearningRecordBookTest {
  static final long MY_ACADEMY = 3L, OTHER_ACADEMY = 4L, STUDENT = 11L;

  EasyLessonRecordService records = mock(EasyLessonRecordService.class);
  StudentLearningRecord learning = mock(StudentLearningRecord.class);
  CoordRecordActions actions = new CoordRecordActions(records, mock(EasyStudentRepository.class),
      mock(CoordStudentIdentity.class), mock(CoordGradingEvents.class));

  @BeforeEach
  void setUp() {
    ReflectionTestUtils.setField(actions, "learning", learning);
    var book = new LinkedHashMap<String, Object>();
    book.put("name", "가나다");
    book.put("school", "가명중");
    when(records.studentBook(MY_ACADEMY, STUDENT)).thenReturn(book);
  }

  @Test
  @DisplayName("given 내 학원 학생의 최근 TOEIC 응시(3번 틀림) when 학생부를 보면 then 학습 기록과 그 학원 결과 검토 링크(attempt·q)가 붙는다")
  void bookCarriesReviewLinkForOwnAcademy() {
    // given
    when(learning.build(MY_ACADEMY, STUDENT, false)).thenReturn(Map.of(
        "attempts", List.of(Map.of("attemptId", 41L, "title", "TOEIC Set 07",
            "wrongItems", List.of(Map.of("no", "3", "tag", "Part 5 품사", "outcome", "WRONG")))),
        "assignedUnfinished", List.of(Map.of("title", "SAT Set 02", "status", "NOT_STARTED"))));

    // when
    var book = actions.book(MY_ACADEMY, STUDENT);

    // then
    assertThat(book.get("reviewPath")).isEqualTo("/dashboard/exam-results?businessId=3&attempt=41&q=3");
    assertThat(book.get("learningRecord").toString()).contains("SAT Set 02").contains("Part 5 품사");
    assertThat(book.get("displayName")).isEqualTo("가○다");
    verify(learning, never()).build(eq(OTHER_ACADEMY), anyLong(), anyBoolean());
  }

  @Test
  @DisplayName("given 반 배정(버전 고정) 응시가 가장 최근 when 링크를 만들면 then 그 학원 배정 현황 화면으로 간다")
  void classAssignmentLinksToAssignmentScreen() {
    // given
    Map<String, Object> record = Map.of("attempts", List.of(Map.of("attemptId", 50L, "assignmentId", 12L, "wrongItems", List.of())));

    // when
    String path = CoordRecordActions.latestReviewPath(MY_ACADEMY, record);

    // then
    assertThat(path).isEqualTo("/dashboard/exam-assignments?businessId=3&assignmentId=12");
  }

  @Test
  @DisplayName("given 응시가 없는 학생 when 링크를 만들면 then 링크를 주지 않는다")
  void noAttemptNoLink() {
    // when / then
    assertThat(CoordRecordActions.latestReviewPath(MY_ACADEMY, Map.of("attempts", List.of()))).isNull();
  }
}
