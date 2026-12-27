package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyClassMemberRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyClassRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamAssignment;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamAssignmentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamViewerRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppPrincipals;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamAssignmentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamItemCheckRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamVersions;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

/** 반·학생 묶음 배정의 TestPrep 세트: 초안 → 확정 → 학생 앱 배정 목록(가명 학생, 무DB). */
class TestPrepSetAssignmentTest {
  static final long BUSINESS = 1L, STUDENT = 7L, OTHER_BUSINESS = 2L;
  static final String SET = "TP-PRACTICE-SET-07";
  static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(9L, "owner", "TUTOR");

  EasyTutorAccessService access = mock(EasyTutorAccessService.class);
  EasyStudentRepository students = mock(EasyStudentRepository.class);
  CoordIdentityRepository identity = mock(CoordIdentityRepository.class);
  ExamVersions versions = mock(ExamVersions.class);
  JdbcTemplate jdbc = mock(JdbcTemplate.class);
  StudentExamAssignmentRepository studentAssignments = mock(StudentExamAssignmentRepository.class);
  TpExamRepository exams = mock(TpExamRepository.class);
  TpQuestionRepository questions = mock(TpQuestionRepository.class);
  StudentExamAdminService admin = new StudentExamAdminService(studentAssignments, mock(StudentExamResultRepository.class),
      mock(StudentExamViewerRepository.class), mock(StudentAppCodeService.class), students, exams, questions,
      mock(UserRepository.class), new ObjectMapper(), mock(TpAttemptRepository.class), mock(StudentExamItemCheckRepository.class));
  ExamAssignments service = new ExamAssignments(access, mock(EasyClassRepository.class), mock(EasyClassMemberRepository.class),
      students, identity, versions, mock(TpExamAssignmentRepository.class), mock(TpAttemptRepository.class),
      mock(TestPrepService.class), jdbc, mock(StudentAppCodeService.class), new ObjectMapper(), admin);
  List<StudentExamAssignment> saved = new ArrayList<>();
  TpExam set = TpExam.create(SET, "PRACTICE", "iBT Set 07", null, null, 3600, "PUBLISHED");

  @BeforeEach
  void setUp() {
    set.setExamId(70L);
    var student = EasyStudent.builder().name("가나다").grade((byte) 2).build();
    ReflectionTestUtils.setField(student, "studentId", STUDENT);
    when(students.findAllById(List.of(STUDENT))).thenReturn(List.of(student));
    when(students.findById(STUDENT)).thenReturn(Optional.of(student));
    CoordIdentityRepository.Row linked = mock(CoordIdentityRepository.Row.class);
    when(linked.getStudentId()).thenReturn(STUDENT);
    when(identity.rows(eq(BUSINESS), anyCollection(), eq(false))).thenReturn(List.of(linked));
    when(jdbc.queryForList(contains("select kind from tp_exams"), eq(String.class), eq(SET))).thenReturn(List.of("PRACTICE"));
    when(jdbc.queryForObject(contains("select title from tp_exams"), eq(String.class), eq(SET))).thenReturn("iBT Set 07");
    when(exams.findByExamCodeAndStatus(SET, "PUBLISHED")).thenReturn(Optional.of(set));
    when(studentAssignments.findByBusinessIdAndStudentIdAndExamCode(BUSINESS, STUDENT, SET))
        .thenAnswer(i -> saved.stream().findFirst());
    when(studentAssignments.save(any(StudentExamAssignment.class))).thenAnswer(i -> {
      saved.add(i.getArgument(0));
      return i.getArgument(0);
    });
  }

  private ExamAssignments.Request group(long business) {
    return new ExamAssignments.Request(business, SET, null, "토요반 묶음", List.of(STUDENT), null, null);
  }

  @Test
  @DisplayName("given iBT 세트와 학생 묶음 when 초안을 만들면 then 버전 없이 TestPrep 세트 초안이 되고 아직 배정하지 않는다")
  void prepareTestPrepSet() {
    // when
    var draft = service.prepare(OWNER, group(BUSINESS));

    // then
    assertThat(draft.testPrepSet()).isTrue();
    assertThat(draft.kind()).isEqualTo("PRACTICE");
    assertThat(draft.versionHash()).isNull();
    assertThat(draft.maskedNames()).containsExactly("가○다");
    verify(versions, never()).captureLatest(any());
    verify(studentAssignments, never()).save(any());
  }

  @Test
  @DisplayName("given 확정한 iBT 세트 초안 when 학생 앱 목록을 보면 then 그 세트가 PRACTICE 종류로 보인다")
  void confirmedSetAppearsForStudent() {
    // given
    var draft = service.prepare(OWNER, group(BUSINESS));
    var result = service.confirmSet(OWNER, draft);
    StudentAppCodeService codes = mock(StudentAppCodeService.class);
    var code = new StudentAppCode(BUSINESS, STUDENT, "h".repeat(64), "QT", 9L, LocalDateTime.now());
    ReflectionTestUtils.setField(code, "codeId", 3L);
    when(codes.activeSession(3L, STUDENT)).thenReturn(Optional.of(code));
    when(studentAssignments.findByBusinessIdAndStudentIdAndRemovedAtIsNullOrderByAssignedAtDesc(BUSINESS, STUDENT))
        .thenReturn(saved);
    when(questions.countByExamId(70L)).thenReturn(20L);
    var app = new StudentExamAppService(codes, studentAssignments, mock(StudentExamResultRepository.class),
        mock(TestPrepService.class), exams, questions, mock(TpAttemptRepository.class), mock(EasyLessonRecordService.class),
        students, new ObjectMapper(), mock(ExamAssignments.class),
        mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.OpenExamPoints.class));

    // when
    var me = app.me(StudentAppPrincipals.of(code));

    // then
    assertThat(result.added()).isEqualTo(1);
    assertThat(result.kindLabel()).isEqualTo("iBT");
    assertThat(me.exams()).singleElement().satisfies(e -> {
      assertThat(e.examCode()).isEqualTo(SET);
      assertThat(e.kind()).isEqualTo("PRACTICE");
      assertThat(e.questionCount()).isEqualTo(20L);
    });
  }

  @Test
  @DisplayName("given 이미 배정된 학생 when 같은 세트를 다시 확정하면 then 새로 넣지 않는다")
  void confirmTwiceKeepsOneAssignment() {
    // given
    var draft = service.prepare(OWNER, group(BUSINESS));
    service.confirmSet(OWNER, draft);

    // when
    var again = service.confirmSet(OWNER, draft);

    // then
    assertThat(again.added()).isZero();
    assertThat(saved).hasSize(1);
  }

  @Test
  @DisplayName("given 다른 학원 when TestPrep 세트 초안을 만들면 then 거절하고 배정하지 않는다")
  void otherAcademyRejected() {
    // given
    doThrow(new AccessDeniedException("x")).when(access).requireAllowedBusiness(OWNER, OTHER_BUSINESS);

    // when / then
    assertThatThrownBy(() -> service.prepare(OWNER, group(OTHER_BUSINESS))).isInstanceOf(AccessDeniedException.class);
    verify(studentAssignments, never()).save(any());
    verify(jdbc, never()).queryForList(contains("select kind"), eq(String.class), eq(SET));
  }
}
