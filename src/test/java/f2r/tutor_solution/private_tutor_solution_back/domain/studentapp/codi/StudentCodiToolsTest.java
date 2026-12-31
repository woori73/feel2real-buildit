package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiStudentModels;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsChatService;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonView;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService.AppExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService.AppMe;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService.AppResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** 학생 코디 도구 세 개: 로그인한 학생 본인 자료만, 학생 이름·원장 메모·연락처 없음, 휴대폰 카드는 안전한 값만. */
class StudentCodiToolsTest {
  static final long BUSINESS = 1L, ME = 7L, OTHER = 8L, CODE = 3L;

  StudentExamAppService examApp = mock(StudentExamAppService.class);
  StudentExamResultRepository results = mock(StudentExamResultRepository.class);
  EasyLessonRecordService lessons = mock(EasyLessonRecordService.class);
  TpExamRepository tpExams = mock(TpExamRepository.class);
  StudentCodiTools tools = new StudentCodiTools(examApp, results, lessons, tpExams, new ObjectMapper());
  AuthenticatedPrincipal principal = new AuthenticatedPrincipal(-ME, "app:" + CODE, "STUDENT_APP", null);
  StudentCodiTools.Turn turn;

  @BeforeEach
  void setUp() {
    var code = new StudentAppCode(BUSINESS, ME, "h", "AB", 1L, LocalDateTime.now());
    var student = EasyStudent.builder().name("김하늘").school("가명중").grade((byte) 2).build();
    ReflectionTestUtils.setField(student, "studentId", ME);
    var me = new StudentCodiService.Me(code, student, new StudentCodiProfile(BUSINESS, ME, "anon", LocalDateTime.now()));
    turn = tools.open(principal, me, false);
    when(examApp.me(principal)).thenReturn(new AppMe("김하늘", List.of(
        new AppExam("TP-NAESIN-APM2-2602-R03", "2학기 모의고사 3회", 20, 0, null, null, null, null, "NAESIN"),
        new AppExam("TP-NAESIN-APM2-2602-R02", "2학기 모의고사 2회", 20, 0, null, null, null, 55L, "NAESIN"),
        new AppExam("TP-NAESIN-APM2-2602-R01", "2학기 모의고사 1회", 20, 1, 80, 100, "2026-12-01T10:00:00", null, "NAESIN")),
        List.of(new AppResult(41L, "TP-NAESIN-APM2-2602-R01", "2학기 모의고사 1회", 1, "2026-12-01T10:00:00", 900, 80, 100,
            20, 16, "NAESIN"),
            new AppResult(42L, "TP-TOEIC-1", "토익 1회", 1, "2026-11-30T10:00:00", 900, 50, 100, 10, 5, "TOEIC"))));
    var stored = StudentExamResult.builder().businessId(BUSINESS).studentId(ME).attemptId(41L)
        .examCode("TP-NAESIN-APM2-2602-R01").examTitle("2학기 모의고사 1회").attemptNo(1)
        .wrongItems("[{\"no\":\"3\",\"topic\":\"관계대명사 what\",\"reason\":\"내 답 ② · 정답 ④\"}]").build();
    when(results.findByBusinessIdAndStudentIdOrderBySubmittedAtDesc(BUSINESS, ME)).thenReturn(List.of(stored));
    when(examApp.review(principal, 42L)).thenReturn(new ReviewView(42L, "토익 1회", "TOEIC", "2026-11-30T10:00:00", false,
        null, null, List.of(), List.of(
            new ReviewItem(1L, "R", "어휘", "p", "b", null, List.of(), "A", "B", false, true, "", 1, null, 1),
            new ReviewItem(2L, "R", "어휘", "p", "b", null, List.of(), "C", "C", true, true, "", 2, null, 1)),
        null, 50, 100));
  }

  @Test
  @DisplayName("given 배정 시험 셋(안 봄·푸는 중·제출) when student_mock_exams then 상태·점수·틀린 문항·앱 링크와 링크 카드가 나온다")
  void mockExamsHappyPath() throws Exception {
    // when
    String out = turn.run(StudentCodiTools.MOCK_EXAMS, Map.of());
    // then
    var json = new ObjectMapper().readTree(out);
    assertThat(json.path("exams").get(0).path("status").asText()).isEqualTo("NOT_STARTED");
    assertThat(json.path("exams").get(0).path("link").asText()).isEqualTo("/student");
    assertThat(json.path("exams").get(1).path("status").asText()).isEqualTo("IN_PROGRESS");
    assertThat(json.path("exams").get(1).path("link").asText()).isEqualTo("/naesintest/app/run?attempt=55");
    assertThat(json.path("exams").get(2).path("status").asText()).isEqualTo("SUBMITTED");
    var first = json.path("results").get(0);
    assertThat(first.path("score").asText()).isEqualTo("80/100");
    assertThat(first.path("wrong").get(0).path("topic").asText()).isEqualTo("관계대명사 what");
    assertThat(first.path("reviewLink").asText()).isEqualTo("/naesintest/app/review?attempt=41");
    var toeic = json.path("results").get(1);
    assertThat(toeic.path("wrong")).hasSize(1);
    assertThat(toeic.path("wrong").get(0).path("reason").asText()).isEqualTo("내 답 A · 정답 B");
    assertThat(toeic.path("reviewLink").asText()).isEqualTo("/naesintest/app/tp-review?attempt=42");
    assertThat(out).doesNotContain("김하늘");
    assertThat(turn.cards()).singleElement().satisfies(card -> {
      assertThat(card.get("type")).isEqualTo("STUDENT_LINKS");
      assertThat(card.get("links").toString()).contains("이어서 풀기", "/naesintest/app/run?attempt=55", "틀린 문제 해설");
    });
  }

  @Test
  @DisplayName("given 모델이 다른 학생 번호를 인자로 넣음 when 도구를 부르면 then 로그인한 학생 자료만 읽고 다른 학생 자료는 읽지 않는다")
  void otherStudentIsNeverRead() {
    // given
    Map<String, Object> forged = Map.of("studentId", OTHER, "status", "ALL");
    when(lessons.studentBook(BUSINESS, ME)).thenReturn(new HashMap<>(Map.of("lessons", List.of(), "gradings", List.of())));
    // when
    turn.run(StudentCodiTools.MOCK_EXAMS, forged);
    turn.run(StudentCodiTools.MATERIALS, Map.of("studentId", OTHER, "kind", "ALL"));
    // then
    verify(examApp).me(principal);
    verify(results).findByBusinessIdAndStudentIdOrderBySubmittedAtDesc(BUSINESS, ME);
    verify(results, never()).findByBusinessIdAndStudentIdOrderBySubmittedAtDesc(anyLong(), eq(OTHER));
    verify(lessons).studentBook(BUSINESS, ME);
    verify(lessons, never()).studentBook(anyLong(), eq(OTHER));
  }

  @Test
  @DisplayName("given 접속 코드가 폐기됨 when student_mock_exams then 401 사유만 오류로 돌려주고 자료는 없다")
  void revokedSessionReturnsError() {
    // given
    when(examApp.me(principal)).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED,
        "접속 코드로 다시 로그인해 주세요."));
    // when
    String out = turn.run(StudentCodiTools.MOCK_EXAMS, Map.of());
    // then
    assertThat(out).contains("error").contains("다시 로그인").doesNotContain("exams");
    assertThat(turn.cards()).isEmpty();
  }

  @Test
  @DisplayName("given 우리 학교 자료·수업 기록·채점 학습지 when student_materials then 제목·요약·링크만, 원장 메모·피드백·연락처는 없다")
  void materialsHappyPath() {
    // given
    when(tpExams.findByKindAndStatusOrderByExamIdAsc(TestPrepService.KIND_NAESIN, "PUBLISHED")).thenReturn(List.of(
        TpExam.create("TP-NAESIN-APM2-2602-R01", "NAESIN", "가명중 2학년 기말 예상문제 1회", "Lesson 7", "", 600, "PUBLISHED"),
        TpExam.create("TP-NAESIN-SGM2-2602-R01", "NAESIN", "다른중 2학년 기말 1회", "Lesson 7", "", 600, "PUBLISHED")));
    var book = new HashMap<String, Object>();
    book.put("name", "김하늘");
    book.put("lessons", List.of(new LessonView(1L, ME, 2L, "중2 A반", "2026-12-27", "관계대명사 p.30~42", "DONE", "완료",
        null, "워크북 p.40", "원장 메모: 어머님 010-1111-2222", "WEB")));
    book.put("gradings", List.of(
        new GradingView(1L, ME, null, "2026-12-20", "영어", "관계대명사 학습지", 20, 15, List.of(), "원장 피드백 비밀", "GRADED",
            "WEB", List.of()),
        new GradingView(2L, ME, null, "2026-12-21", "디지털 모의고사", "모의고사 1회", 20, 16, List.of(), "", "GRADED", "APP",
            List.of())));
    when(lessons.studentBook(BUSINESS, ME)).thenReturn(book);
    // when
    String out = turn.run(StudentCodiTools.MATERIALS, Map.of());
    // then
    assertThat(out).contains("가명중 2학년 기말 예상문제 1회", "/naesintest/school/apgujeong-m2", "관계대명사 p.30~42", "워크북 p.40",
        "관계대명사 학습지", "15/20");
    assertThat(out).doesNotContain("다른중").doesNotContain("원장 메모").doesNotContain("010-1111-2222")
        .doesNotContain("원장 피드백").doesNotContain("김하늘").doesNotContain("모의고사 1회").doesNotContain("중2 A반");
    assertThat(turn.cards()).singleElement().satisfies(card -> assertThat(card.get("summary")).isEqualTo("우리 학교 자료"));
  }

  @Test
  @DisplayName("given 알람 요청 when student_phone_action then 원장과 같은 PHONE_ACTION 카드가 생기고 서버는 실행하지 않는다")
  void phoneActionHappyPath() {
    // when
    String out = turn.run(CodiStudentPhoneTool(), Map.of("app", "ALARM", "action", "SET", "when", "07:30", "target", "등교"));
    // then
    assertThat(out).contains("\"prepared\":true").contains("\"approvalRequired\":false");
    assertThat(turn.cards()).singleElement().satisfies(card -> {
      assertThat(card.get("type")).isEqualTo("PHONE_ACTION");
      assertThat(card.get("status")).isEqualTo("phone_intent");
      assertThat(card.get("phone").toString()).contains("ALARM", "07:30");
    });
  }

  @Test
  @DisplayName("given 학원 기기(로봇청소기)·전화번호·http 링크 when student_phone_action then 카드 없이 이유만 돌려준다")
  void phoneActionOutsideTheStudentSetIsRejected() {
    // when
    String robot = turn.run(CodiStudentPhoneTool(), Map.of("app", "ROBOT", "action", "START"));
    String number = turn.run(CodiStudentPhoneTool(), Map.of("app", "SMS", "action", "COMPOSE", "target", "010-1234-5678",
        "message", "안녕"));
    String link = turn.run(CodiStudentPhoneTool(), Map.of("app", "LINK", "action", "OPEN", "url", "http://example.com"));
    // then
    assertThat(robot).contains("error").contains("학원 기기");
    assertThat(number).contains("error").doesNotContain("010-1234-5678");
    assertThat(link).contains("error").contains("https");
    assertThat(turn.cards()).isEmpty();
  }

  @Test
  @DisplayName("given 원장 도구 이름 when 학생 도구로 부르면 then 없는 도구라고 답하고 아무것도 읽지 않는다")
  void ownerToolNameIsNotAvailable() {
    // when
    String out = turn.run("f2r_student_search", Map.of("name", "김"));
    // then
    assertThat(out).contains("error");
    assertThat(turn.specs()).extracting(s -> s.name())
        .containsExactly("student_mock_exams", "student_materials", "my_attempt_review", "my_learning_record", "student_phone_action");
    verify(examApp, never()).me(any());
    verify(lessons, never()).studentBook(anyLong(), anyLong());
  }

  @Test
  @DisplayName("given 배정받은 해설서와 개념 정리 when 도구를 부르면 then 본인 자료 단추와 개념 카드가 나오고 O·X의 답은 모델에 가지 않는다")
  void sheetsAndTopics() {
    // given
    var packs = mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudyPackAppExams.class);
    when(packs.sheets(BUSINESS, ME)).thenReturn(List.of(
        new f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudyPackAppExams.Sheet(
            "p1", "PACK-p1", "가명고 예상문제", true, false, true)));
    tools.setPacks(packs);
    tools.setTopics(new StudentCodiTopics(new f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyTopics(),
        "", String.valueOf(ME)));
    // when
    String sheets = turn.run("student_materials", Map.of("kind", "PACK"));
    String topic = turn.run("study_topic", Map.of("query", "기본량", "subject", "통합과학"));
    // then
    assertThat(sheets).contains("가명고 예상문제").doesNotContain("lessons");
    assertThat(topic).contains("과학의 기본량").doesNotContain("\"ox\"");
    assertThat(turn.specs()).extracting(s -> s.name()).contains("study_topic");
    assertThat(turn.cards()).extracting(c -> c.get("type")).containsExactly("STUDY_SHEET", "STUDY_TOPIC");
    verify(lessons, never()).studentBook(anyLong(), anyLong());
  }

  @Test
  void givenOpenPassages_whenAsked_thenToolIsShownAndAnswers() {
    // given
    var passages = mock(StudentCodiPassages.class);
    when(passages.books(ME)).thenReturn(List.of("견본 3월"));
    when(passages.find(ME, "견본 3월", "33", "")).thenReturn(Map.of("message", "찾음"));
    assertThat(turn.specs()).extracting(s -> s.name()).doesNotContain("passage_guide");
    tools.setPassages(passages);
    // when / then
    assertThat(turn.specs()).extracting(s -> s.name()).contains("passage_guide").doesNotContain("study_topic");
    assertThat(turn.run("passage_guide", Map.of("book", "견본 3월", "no", "33"))).contains("찾음");
  }

  private static String CodiStudentPhoneTool() {
    return f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiStudentPhone.TOOL;
  }

  @Test
  @DisplayName("given 입시 도구 when 설명을 읽으면 then EBS·유튜브 영상 정리도 여기서 찾는다고 알려 준다")
  void admissionsToolMentionsVideos() {
    // given
    var spec = StudentCodiTools.ADMISSIONS_SPEC;

    // when
    String text = spec.toString();

    // then
    assertThat(text).contains("EBS·유튜브 입시 영상 정리");
  }

  @Test
  @DisplayName("given 입시 기능이 켜진 중2 학생 when admissions_search를 부르면 then 2028 제도로 찾고 공식 용어를 함께 넘기며 근거와 출처 제목을 준다")
  void admissionsSearchUsesTheSharedDatabase() throws Exception {
    // given
    var admissions = mock(AdmissionsChatService.class);
    when(admissions.retrieve("미대 가려면 실기 봐야 해?", 2028, List.of("예체능", "실기전형"))).thenReturn(new AdmissionsChatService.Retrieval(
        true, null, 2028, "- 예체능 계열 입시", "", List.of(new AdmissionsChatService.AnswerSource("해설", "예체능 계열 입시 (2026-12-05)", "https://x", "article:58")), "규칙"));
    tools.setAdmissions(admissions);
    var opened = tools.open(principal, me(null), false);
    // when
    var json = new ObjectMapper().readTree(opened.run(StudentCodiTools.ADMISSIONS_SEARCH,
        Map.of("question", "미대 가려면 실기 봐야 해?", "terms", List.of("예체능", "실기전형"))));
    // then
    assertThat(opened.specs()).extracting(CodiStudentModels.ToolSpec::name).contains(StudentCodiTools.ADMISSIONS_SEARCH);
    assertThat(json.path("evidence").asText()).contains("예체능 계열 입시");
    assertThat(json.path("sources").get(0).asText()).isEqualTo("예체능 계열 입시 (2026-12-05)");
    assertThat(json.path("studentGrade").asText()).isEqualTo("중2");
  }

  @Test
  @DisplayName("given 원장님이 입시 기능을 끈 학생 when 도구 목록을 보고 불러 보면 then 입시 검색이 없고 찾지 않는다")
  void admissionsSearchFollowsTheFeatureSwitch() {
    // given
    var admissions = mock(AdmissionsChatService.class);
    tools.setAdmissions(admissions);
    var opened = tools.open(principal, me("ADMISSIONS"), false);
    // when
    String out = opened.run(StudentCodiTools.ADMISSIONS_SEARCH, Map.of("question", "수시가 뭐야"));
    // then
    assertThat(opened.specs()).extracting(CodiStudentModels.ToolSpec::name).doesNotContain(StudentCodiTools.ADMISSIONS_SEARCH);
    assertThat(out).contains("없는 도구");
    org.mockito.Mockito.verifyNoInteractions(admissions);
  }

  private static StudentCodiService.Me me(String off) {
    var student = EasyStudent.builder().name("김하늘").school("가명중").grade((byte) 2).build();
    ReflectionTestUtils.setField(student, "studentId", ME);
    var profile = new StudentCodiProfile(BUSINESS, ME, "anon", LocalDateTime.now());
    if (off != null) profile.setFeature(off, false);
    return new StudentCodiService.Me(new StudentAppCode(BUSINESS, ME, "h", "AB", 1L, LocalDateTime.now()), student, profile);
  }
}
