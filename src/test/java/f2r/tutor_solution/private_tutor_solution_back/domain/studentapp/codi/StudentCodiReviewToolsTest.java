package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService.AppMe;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService.AppResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentLearningRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** 학생 코디 my_attempt_review·my_learning_record: 본인 응시만, 제출 전에는 정답 없음(가명 학생). */
class StudentCodiReviewToolsTest {
  static final long BUSINESS = 1L, ME = 7L, CODE = 3L, MY_ATTEMPT = 41L, OTHER_ATTEMPT = 99L, OPEN_ATTEMPT = 50L;

  StudentExamAppService examApp = mock(StudentExamAppService.class);
  StudentLearningRecord learning = mock(StudentLearningRecord.class);
  StudentCodiTools tools = new StudentCodiTools(examApp, mock(StudentExamResultRepository.class),
      mock(EasyLessonRecordService.class), mock(TpExamRepository.class), new ObjectMapper(), learning);
  AuthenticatedPrincipal principal = new AuthenticatedPrincipal(-ME, "app:" + CODE, "STUDENT_APP", null);
  ObjectMapper json = new ObjectMapper();
  StudentCodiTools.Turn turn;

  @BeforeEach
  void setUp() {
    var code = new StudentAppCode(BUSINESS, ME, "h", "AB", 1L, LocalDateTime.now());
    var student = EasyStudent.builder().name("가나다").school("가명중").grade((byte) 2).build();
    ReflectionTestUtils.setField(student, "studentId", ME);
    turn = tools.open(principal, new StudentCodiService.Me(code, student,
        new StudentCodiProfile(BUSINESS, ME, "anon", LocalDateTime.now())), false);
    when(examApp.me(principal)).thenReturn(new AppMe("가나다", List.of(), List.of(
        new AppResult(MY_ATTEMPT, "TP-PRACTICE-7", "iBT Set 07", 1, "2026-12-10T10:00:00", 900, 20, 30, 30, 20, "PRACTICE"))));
    when(examApp.review(principal, MY_ATTEMPT)).thenReturn(new ReviewView(MY_ATTEMPT, "iBT Set 07", "PRACTICE",
        "2026-12-10T10:00:00", false, null, null, List.of(), List.of(
            new ReviewItem(1L, "R", "Vocabulary", "The word X is closest in meaning to", "Passage text",
                null, List.of("a", "b", "c", "d"), "A", "C", false, true, "C가 맞는 이유", 1, null, 1),
            new ReviewItem(2L, "R", "Inference", "What can be inferred?", "Passage text",
                null, List.of("a", "b", "c", "d"), null, "B", false, true, "B 해설", 2, null, 1),
            new ReviewItem(3L, "R", "Detail", "Q3", "Passage text", null, List.of("a", "b"), "A", "A", true, true, "", 3, null, 1)),
        null, 20, 30));
    when(learning.teacherNotes(MY_ATTEMPT)).thenReturn(Map.of(1, "동의어 정리 다시"));
    when(examApp.review(principal, OTHER_ATTEMPT))
        .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "attempt not found"));
    when(examApp.review(principal, OPEN_ATTEMPT))
        .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "attempt is not submitted yet"));
  }

  private JsonNode run(String tool, Map<String, Object> args) throws Exception {
    return json.readTree(turn.run(tool, args));
  }

  @Test
  @DisplayName("given 내 제출 응시 when 문항 번호로 묻으면 then 지문·보기·내 답·정답·해설·선생님 메모를 준다")
  void reviewOwnItem() throws Exception {
    // when
    var out = run(StudentCodiTools.ATTEMPT_REVIEW, Map.of("attemptId", MY_ATTEMPT, "orderNo", 1));

    // then
    var item = out.path("item");
    assertThat(item.path("passage").asText()).isEqualTo("Passage text");
    assertThat(item.path("choices")).hasSize(4);
    assertThat(item.path("myAnswer").asText()).isEqualTo("A");
    assertThat(item.path("correctAnswer").asText()).isEqualTo("C");
    assertThat(item.path("explanation").asText()).isEqualTo("C가 맞는 이유");
    assertThat(item.path("teacherNote").asText()).isEqualTo("동의어 정리 다시");
    assertThat(item.path("outcome").asText()).isEqualTo("WRONG");
    assertThat(turn.cards()).singleElement().satisfies(c -> assertThat(c.toString()).contains("/naesintest/app/tp-review?attempt=41&q=1"));
  }

  @Test
  @DisplayName("given 응시 번호 없이 when 부르면 then 최근 제출 응시의 틀린 문항(무응답/오답 구분)만 준다")
  void latestWrongList() throws Exception {
    // when
    var out = run(StudentCodiTools.ATTEMPT_REVIEW, Map.of());

    // then
    assertThat(out.path("attemptId").asLong()).isEqualTo(MY_ATTEMPT);
    assertThat(out.path("wrongItems")).hasSize(2);
    assertThat(out.path("wrongItems").get(0).path("outcome").asText()).isEqualTo("WRONG");
    assertThat(out.path("wrongItems").get(1).path("outcome").asText()).isEqualTo("UNANSWERED");
    assertThat(out.path("recentAttempts").get(0).path("title").asText()).isEqualTo("iBT Set 07");
  }

  @Test
  @DisplayName("given 다른 학생의 응시 번호 when 묻으면 then 자료 없이 오류만 주고 선생님 메모도 읽지 않는다")
  void otherStudentsAttemptHidden() throws Exception {
    // when
    var out = run(StudentCodiTools.ATTEMPT_REVIEW, Map.of("attemptId", OTHER_ATTEMPT, "orderNo", 1));

    // then
    assertThat(out.has("error")).isTrue();
    assertThat(out.has("item")).isFalse();
    verify(learning, never()).teacherNotes(OTHER_ATTEMPT);
  }

  @Test
  @DisplayName("given 아직 제출 전인 응시 when 묻으면 then 정답·해설 없이 제출 뒤에 볼 수 있다고만 한다")
  void noAnswerKeyBeforeSubmission() throws Exception {
    // when
    var out = run(StudentCodiTools.ATTEMPT_REVIEW, Map.of("attemptId", OPEN_ATTEMPT, "orderNo", 1));

    // then
    assertThat(out.path("error").asText()).contains("제출");
    assertThat(out.toString()).doesNotContain("correctAnswer").doesNotContain("explanation");
  }

  @Test
  @DisplayName("given 모델이 다른 학생 번호를 넣어도 when my_learning_record then 로그인 코드의 학원·학생 기록만 읽는다")
  void learningRecordIsOwnOnly() throws Exception {
    // given
    when(learning.build(BUSINESS, ME, true)).thenReturn(Map.of("attempts", List.of(),
        "assignedUnfinished", List.of(Map.of("title", "SAT Set 02", "status", "NOT_STARTED"))));

    // when
    var out = run(StudentCodiTools.LEARNING_RECORD, Map.of("studentId", 8));

    // then
    assertThat(out.path("assignedUnfinished").get(0).path("title").asText()).isEqualTo("SAT Set 02");
    verify(learning).build(eq(BUSINESS), eq(ME), eq(true));
    verify(learning, never()).build(eq(BUSINESS), eq(8L), org.mockito.ArgumentMatchers.anyBoolean());
    verify(learning, never()).build(eq(2L), anyLong(), org.mockito.ArgumentMatchers.anyBoolean());
  }

  @Test
  void givenPreHighItemWhosePassageIsAnImage_whenAskedByOrderNo_thenImagesAreQueuedForTheModelAndPathsHidden() throws Exception {
    // given: 예비고1 응시(그림 지문). 그림은 해설과 함께 실린 바이트(ReviewView.images)에서 읽는다
    long preHigh = 72L;
    String png = java.util.Base64.getEncoder().encodeToString(StudentCodiItemImagesTest.png(40, 30));
    var item = new ReviewItem(2L, "READING", "READ_PASSAGE", "독해 19번\n[[img:/naesin/prehigh/q2.webp]]",
        "[[img:/naesin/prehigh/p2.webp]]", null, List.of("①", "②", "③", "④", "⑤"), "②", "④", false, true,
        "정답 ④ · 주제", 2, null, 1);
    when(examApp.review(principal, preHigh)).thenReturn(new ReviewView(preHigh, "예비고1 영어 1부", "NAESIN",
        "2026-12-12T10:00:00", false, null, null, List.of(), List.of(item), null, 0, 1, null,
        Map.of("/naesin/prehigh/q2.webp", png, "/naesin/prehigh/p2.webp", png)));
    tools.setItemImages(new StudentCodiItemImages(null, path -> null));

    // when
    var out = run(StudentCodiTools.ATTEMPT_REVIEW, Map.of("attemptId", preHigh, "orderNo", 2));
    var images = turn.takeImages();

    // then
    assertThat(out.path("imageDelivery").asText()).isEqualTo("pending_attachment");
    assertThat(out.path("images").asInt()).isEqualTo(2);
    assertThat(out.toString()).doesNotContain("/naesin/prehigh/").contains("[그림]");
    assertThat(images).extracting(i -> i.label()).containsExactly("2번 문항 그림 1/2", "2번 문항 그림 2/2");
    assertThat(turn.takeImages()).isEmpty();
  }

  @Test
  void givenAnotherStudentsAttempt_whenAskedByOrderNo_thenNoImageIsLoaded() throws Exception {
    // given
    var images = mock(StudentCodiItemImages.class);
    tools.setItemImages(images);

    // when
    var out = run(StudentCodiTools.ATTEMPT_REVIEW, Map.of("attemptId", OTHER_ATTEMPT, "orderNo", 2));

    // then
    assertThat(out.path("error").asText()).isNotBlank();
    assertThat(turn.takeImages()).isEmpty();
    org.mockito.Mockito.verifyNoInteractions(images);
  }

  @Test
  void givenTextOnlyItem_whenAskedByOrderNo_thenNoImageFieldsAndNothingQueued() throws Exception {
    // when
    var out = run(StudentCodiTools.ATTEMPT_REVIEW, Map.of("attemptId", MY_ATTEMPT, "orderNo", 1));

    // then
    assertThat(out.has("imageDelivery")).isFalse();
    assertThat(turn.takeImages()).isEmpty();
  }
}
