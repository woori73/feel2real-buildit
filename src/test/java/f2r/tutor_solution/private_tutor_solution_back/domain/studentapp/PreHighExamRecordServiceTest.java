package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighExamRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighExamRecordService.Link;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarBank;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighPart2Store;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighPart6Store;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighReviewBuilder;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighSheet;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighSheet.Answer;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyBank;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

/** 예비고1 응시 → 새 응시 기록: 연결된 학생만, 한 응시 한 줄, 무응답 구분, 자기 기록만(무DB, 가명). */
class PreHighExamRecordServiceTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Instant START = Instant.parse("2026-12-12T01:00:00Z");
  @TempDir Path temporary;

  private final StudentExamResultRepository results = mock(StudentExamResultRepository.class);
  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  private PreHighExamRecordService service;

  private static AuthenticatedPrincipal student(long id) {
    return new AuthenticatedPrincipal(id, "s" + id, "STUDENT", null);
  }

  /** 6부 1회 독해 1번 오답(②, 정답 ③), 2번 무응답, 어휘 1번 정답. */
  private static PreHighSheet sheet(UUID id) {
    return new PreHighSheet(6, "1", id, START, START.plusSeconds(3000), 2_700_000L, List.of(
        new Answer(PreHighSheet.READING, 1, 2, 3), new Answer(PreHighSheet.READING, 2, 0, 4),
        new Answer(PreHighSheet.WORD, 1, 5, 5)));
  }

  @SuppressWarnings("unchecked")
  private void linked(long userId, Long businessId, Long studentId) {
    when(jdbc.query(anyString(), any(RowMapper.class), eq(userId)))
        .thenReturn(businessId == null ? List.of() : List.of(new Link(businessId, studentId)));
  }

  @BeforeEach
  void setUp() throws Exception {
    var builder = new PreHighReviewBuilder(new PreHighEnglishStore(JSON, temporary.toString()), new PreHighPart2Store(JSON),
        new PreHighPart6Store(JSON), new PreHighGrammarBank(JSON), new PreHighVocabularyBank(JSON));
    service = new PreHighExamRecordService(results, builder, jdbc, JSON, mock(PlatformTransactionManager.class));
    when(results.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    when(results.findByAttemptKey(anyString())).thenReturn(Optional.empty());
  }

  @Test
  @DisplayName("given 원장이 가입을 승인한 재원생 when 예비고1 응시가 끝나면 then 응시 기록 한 줄(코드·제목·점수·틀린 문항·답안지)이 남는다")
  void finished_linkedStudent_records() throws Exception {
    // given
    linked(11L, 1L, 7L);
    when(results.countByBusinessIdAndStudentIdAndExamCode(1L, 7L, "prehigh:p6:r1")).thenReturn(1L);
    UUID id = UUID.randomUUID();
    // when
    service.finished(student(11L), sheet(id));
    // then
    ArgumentCaptor<StudentExamResult> saved = ArgumentCaptor.forClass(StudentExamResult.class);
    verify(results).saveAndFlush(saved.capture());
    StudentExamResult r = saved.getValue();
    assertThat(r.getBusinessId()).isEqualTo(1L);
    assertThat(r.getStudentId()).isEqualTo(7L);
    assertThat(r.getAttemptId()).isNull();
    assertThat(r.getAttemptKey()).isEqualTo(id.toString());
    assertThat(r.isPreHigh()).isTrue();
    assertThat(r.getExamCode()).isEqualTo("prehigh:p6:r1");
    assertThat(r.getExamTitle()).isEqualTo("예비고1 영어 6부 · 고2 실전 독해 1회");
    assertThat(r.getAttemptNo()).isEqualTo(2);
    assertThat(r.getTotalCount()).isEqualTo(3);
    assertThat(r.getCorrectCount()).isEqualTo(1);
    assertThat(r.getScore()).isEqualTo(1);
    assertThat(r.getMaxScore()).isEqualTo(3);
    assertThat(r.getDurationSec()).isEqualTo(2700);
    List<WrongItem> wrong = List.of(JSON.readValue(r.getWrongItems(), WrongItem[].class));
    assertThat(wrong).extracting(WrongItem::no).containsExactly("1", "2");
    assertThat(wrong.get(0).reason()).isEqualTo("내 답 ② · 정답 ③");
    assertThat(wrong.get(0).topic()).startsWith("독해 18번");
    assertThat(wrong.get(1).reason()).isEqualTo("내 답 없음 · 정답 ④");
    assertThat(JSON.readTree(r.getAnswerSheet()).get(1).get("chosen").asInt()).isZero();
  }

  @Test
  @DisplayName("given 4·7부 어휘 when 기록하면 then 화면과 같은 100점 만점(문항당 2점)")
  void record_vocabulary_scoresOutOfHundred() {
    // given
    linked(11L, 1L, 7L);
    List<Answer> answers = new java.util.ArrayList<>();
    for (int n = 1; n <= 50; n++) answers.add(new Answer(PreHighSheet.VOCAB, n, n <= 45 ? 1 : 2, 1));
    // when
    service.finished(student(11L), new PreHighSheet(4, "1", UUID.randomUUID(), START, START.plusSeconds(400), null, answers));
    // then
    ArgumentCaptor<StudentExamResult> saved = ArgumentCaptor.forClass(StudentExamResult.class);
    verify(results).saveAndFlush(saved.capture());
    assertThat(saved.getValue().getScore()).isEqualTo(90);
    assertThat(saved.getValue().getMaxScore()).isEqualTo(100);
    assertThat(saved.getValue().getDurationSec()).isEqualTo(400);
  }

  @Test
  @DisplayName("given 이미 기록된 응시 when 같은 응시를 다시 알리면 then 새 줄을 만들지 않는다")
  void finished_sameAttempt_isIdempotent() {
    // given
    linked(11L, 1L, 7L);
    UUID id = UUID.randomUUID();
    when(results.findByAttemptKey(id.toString())).thenReturn(Optional.of(mock(StudentExamResult.class)));
    // when
    service.finished(student(11L), sheet(id));
    service.finished(student(11L), sheet(id));
    // then
    verify(results, never()).saveAndFlush(any());
  }

  @Test
  @DisplayName("given 공개 이용자·학원에 연결되지 않은 회원 when 응시가 끝나면 then 기록하지 않는다(세션 응시 그대로)")
  void finished_notLinked_isNotRecorded() {
    // given
    linked(12L, null, null);
    // when
    service.finished(null, sheet(UUID.randomUUID()));
    service.finished(student(12L), sheet(UUID.randomUUID()));
    service.finished(new AuthenticatedPrincipal(-7L, "app:1", "STUDENT_APP", null), sheet(UUID.randomUUID()));
    // then
    verify(results, never()).saveAndFlush(any());
    verify(results, never()).findByAttemptKey(anyString());
  }

  @Test
  @DisplayName("given 같은 응시가 동시에 저장되어 유일 키에 걸림 when 기록하면 then 예외 없이 지나간다(학생 화면은 그대로)")
  void finished_duplicateKey_isSwallowed() {
    // given
    linked(11L, 1L, 7L);
    when(results.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk_student_exam_results_attempt_key"));
    // when / then (예외가 나오지 않는다)
    service.finished(student(11L), sheet(UUID.randomUUID()));
  }

  @Test
  @DisplayName("given 내 기록·남의 기록·TestPrep 기록 when 학생이 기록을 열면 then 내 예비고1 기록만, 나머지는 404")
  void myResult_ownPreHighOnly() {
    // given
    linked(11L, 1L, 7L);
    StudentExamResult mine = result(100L, 1L, 7L, "k-1");
    result(101L, 1L, 8L, "k-2");
    result(102L, 1L, 7L, null);
    // when / then
    assertThat(service.myResult(student(11L), 100L)).isSameAs(mine);
    assertThatThrownBy(() -> service.myResult(student(11L), 101L)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> service.myResult(student(11L), 102L)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> service.myResult(student(11L), 999L)).isInstanceOf(ResponseStatusException.class);
    linked(12L, null, null);
    assertThatThrownBy(() -> service.myResult(student(12L), 100L)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  @DisplayName("given 내 기록 when 목록을 열면 then 최근 순 기록과 틀린 문항 수, 연결 없는 회원은 빈 목록")
  void myRecords_listsOwn() {
    // given
    linked(11L, 1L, 7L);
    linked(12L, null, null);
    StudentExamResult mine = result(100L, 1L, 7L, "k-1");
    when(results.findByBusinessIdAndStudentIdAndAttemptKeyIsNotNullOrderBySubmittedAtDesc(1L, 7L)).thenReturn(List.of(mine));
    // when
    var list = service.myRecords(student(11L));
    // then
    assertThat(list).singleElement().satisfies(m -> {
      assertThat(m.resultId()).isEqualTo(100L);
      assertThat(m.wrongCount()).isEqualTo(2);
    });
    assertThat(service.myRecords(student(12L))).isEmpty();
  }

  @Test
  @DisplayName("given 저장된 답안지 when 해설을 다시 만들면 then 부·회차 자료에 내 답·정답이 붙고 제목·점수는 기록 그대로")
  void review_rebuildsFromSheet() throws Exception {
    // given
    StudentExamResult r = result(100L, 1L, 7L, "k-1");
    // when
    ReviewView rv = service.review(r, true);
    // then
    assertThat(rv.examTitle()).isEqualTo("예비고1 영어 6부 · 고2 실전 독해 1회");
    assertThat(rv.items()).hasSize(3);
    assertThat(rv.items().get(0).yourAnswer()).isEqualTo("B");
    assertThat(rv.items().get(0).correctAnswer()).isEqualTo("C");
    assertThat(rv.items().get(1).yourAnswer()).isNull();
    assertThat(rv.images()).isNotEmpty();
    assertThat(rv.totalScaled()).isEqualTo(1);
    verifyNoInteractions(jdbc);
  }

  private StudentExamResult result(long id, long businessId, long studentId, String key) {
    String sheetJson;
    try {
      sheetJson = JSON.writeValueAsString(sheet(UUID.randomUUID()).answers());
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
    StudentExamResult r = StudentExamResult.builder().businessId(businessId).studentId(studentId)
        .attemptId(key == null ? 900L : null).attemptKey(key).examCode(key == null ? "TP-TOEIC-1" : "prehigh:p6:r1")
        .examTitle("예비고1 영어 6부 · 고2 실전 독해 1회").attemptNo(1).startedAt(LocalDateTime.of(2026, 12, 12, 10, 0))
        .submittedAt(LocalDateTime.of(2026, 12, 12, 10, 50)).durationSec(2700).score(1).maxScore(3).totalCount(3)
        .correctCount(1).wrongItems("[]").answerSheet(key == null ? null : sheetJson).createdAt(LocalDateTime.now()).build();
    ReflectionTestUtils.setField(r, "resultId", id);
    when(results.findById(id)).thenReturn(Optional.of(r));
    return r;
  }
}
