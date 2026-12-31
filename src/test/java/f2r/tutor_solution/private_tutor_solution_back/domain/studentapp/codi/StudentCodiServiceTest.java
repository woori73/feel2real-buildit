package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.anthropic.models.messages.MessageCreateParams;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WeaknessTopic;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WeaknessView;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiStudentModels;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** 학원 전용 코디 학생 쪽: 학생 본인 범위만, 동의, 하루 한도, 요구 후보, 사용 기록. */
class StudentCodiServiceTest {
  static final long BUSINESS = 1L, ME = 7L, OTHER = 8L, CODE = 3L;

  StudentAppCodeService codes = mock(StudentAppCodeService.class);
  StudentCodiProfileRepository profiles = mock(StudentCodiProfileRepository.class);
  EasyStudentRepository students = mock(EasyStudentRepository.class);
  EasyLessonRecordService records = mock(EasyLessonRecordService.class);
  TpExamRepository exams = mock(TpExamRepository.class);
  StudentCodiUsage usage = mock(StudentCodiUsage.class);
  StudentCodiReport report = mock(StudentCodiReport.class);
  CodiStudentModels models = mock(CodiStudentModels.class);
  StudentCodiService service;
  StudentCodiProfile profile;

  @BeforeEach
  void setUp() {
    service = new StudentCodiService(codes, profiles, students, records, exams, usage, report,
        StudentCodiSettings.defaults(), models, Clock.systemDefaultZone());
    var code = new StudentAppCode(BUSINESS, ME, "h", "AB", 1L, LocalDateTime.now());
    when(codes.activeSession(CODE, ME)).thenReturn(Optional.of(code));
    var student = EasyStudent.builder().name("김하늘").school("가명중").grade((byte) 2).build();
    ReflectionTestUtils.setField(student, "studentId", ME);
    when(students.findById(ME)).thenReturn(Optional.of(student));
    profile = new StudentCodiProfile(BUSINESS, ME, "anon1234abcd", LocalDateTime.now());
    when(profiles.findByBusinessIdAndStudentId(BUSINESS, ME)).thenReturn(Optional.of(profile));
    when(usage.todayKst()).thenReturn(LocalDate.of(2026, 12, 28));
    Map<String, Object> book = new HashMap<>();
    book.put("name", "김하늘");
    book.put("lessons", List.of(new LessonView(1L, ME, null, null, "2026-12-27", "관계대명사 p.30~42", null, null, null,
        "워크북 p.40", "원장 메모: 집중력 낮음", "WEB")));
    book.put("weakness", new WeaknessView(1L, "요약", List.of(new WeaknessTopic("관계대명사 what", "HIGH", "3번")), "WEB", ""));
    book.put("wrongTopics", List.of());
    when(records.studentBook(BUSINESS, ME)).thenReturn(book);
    Map<String, Object> weekly = new HashMap<>();
    weekly.put("candidates", List.of());
    weekly.put("reflected", List.of());
    when(report.weekly(eq(BUSINESS), any())).thenReturn(weekly);
  }

  static AuthenticatedPrincipal student(long studentId, long codeId) {
    return new AuthenticatedPrincipal(-studentId, "app:" + codeId, "STUDENT_APP", null);
  }

  @Test
  @DisplayName("given 학생 A로 로그인 when 첫 화면을 열면 then 학원 학생부는 A의 사업체·학생 번호로만 읽힌다")
  void homeReadsOnlyMe() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    // when
    var home = service.home(student(ME, CODE));
    // then
    verify(records).studentBook(BUSINESS, ME);
    verify(records, never()).studentBook(anyLong(), eq(OTHER));
    assertThat(home.get("brand")).isEqualTo("F2R 학원 전용 코디");
    assertThat(home.get("callName")).isEqualTo("하늘");
    assertThat(home.toString()).doesNotContain("원장 메모").doesNotContain("김하늘");
  }

  @Test
  @DisplayName("given 다른 학생 번호로 위조한 로그인 when 첫 화면을 열면 then 코드 주인이 아니어서 401이고 학생부를 읽지 않는다")
  void forgedOtherStudentIsRejected() {
    // given: 코드 3번은 학생 7의 것. 학생 8로 바꾼 토큰
    when(codes.activeSession(CODE, OTHER)).thenReturn(Optional.empty());
    // when / then
    assertThatThrownBy(() -> service.home(student(OTHER, CODE)))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("401");
    verify(records, never()).studentBook(anyLong(), anyLong());
  }

  @Test
  @DisplayName("given 원장·일반 회원 로그인 when 학생 코디를 열면 then 학생 앱 로그인이 아니어서 401")
  void nonStudentIsRejected() {
    // given
    var owner = new AuthenticatedPrincipal(5L, "owner", "ADMIN", null);
    // when / then
    assertThatThrownBy(() -> service.home(owner)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401");
  }

  @Test
  @DisplayName("given 학생 API when 요청 모양을 보면 then 어떤 요청도 학생 번호를 받지 않는다(로그인 코드로만 정해짐)")
  void noEndpointTakesStudentId() {
    // given
    Method[] handlers = StudentCodiController.class.getDeclaredMethods();
    // when
    List<String> names = new ArrayList<>();
    for (Method m : handlers) {
      for (Parameter p : m.getParameters()) {
        var rp = p.getAnnotation(RequestParam.class);
        var pv = p.getAnnotation(PathVariable.class);
        if (rp != null || pv != null) names.add(p.getName().toLowerCase());
      }
    }
    // then
    assertThat(names).noneMatch(n -> n.contains("student") || n.contains("business"));
  }

  @Test
  @DisplayName("given 학생부 when 학생에게 보일 것만 고르면 then 수업 범위·숙제·약점만 있고 원장 메모는 없다")
  void academyPicksOnlyStudentFacing() {
    // given
    var book = records.studentBook(BUSINESS, ME);
    // when
    var a = StudentCodiService.academy(book);
    // then
    assertThat(a.lessonRange()).isEqualTo("관계대명사 p.30~42");
    assertThat(a.nextHomework()).isEqualTo("워크북 p.40");
    assertThat(a.weakTopics()).containsExactly("관계대명사 what");
    assertThat(a.toString()).doesNotContain("원장 메모");
  }

  @Test
  @DisplayName("given 만 14세 미만 when 보호자 확인 없이 시작하면 then 409, 보호자 확인이 있으면 보호자 동의로 시작")
  void under14NeedsGuardian() {
    // given / when / then
    assertThatThrownBy(() -> service.consent(student(ME, CODE), new StudentCodiService.Consent(false, false)))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
    service.consent(student(ME, CODE), new StudentCodiService.Consent(false, true));
    assertThat(profile.getConsentKind()).isEqualTo(StudentCodiProfile.GUARDIAN);
  }

  @Test
  @DisplayName("given 동의 전 when 질문하면 then 403이고 AI를 부르지 않는다")
  void askNeedsConsent() {
    // given / when / then
    assertThatThrownBy(() -> service.ask(student(ME, CODE), StudentCodiFeatures.TODAY, null, List.of(), null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
    verifyNoInteractions(models);
  }

  @Test
  @DisplayName("given 오늘 한도를 다 씀 when 칩을 누르면 then 429 안내이고 결제 안내는 없다")
  void dailyLimit() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(usage.aiCallsToday("anon1234abcd")).thenReturn(60);
    // when / then
    assertThatThrownBy(() -> service.ask(student(ME, CODE), StudentCodiFeatures.TODAY, null, List.of(), null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("429").hasMessageNotContaining("결제");
    verifyNoInteractions(models);
  }

  @Test
  @DisplayName("given 학생 1명 오늘 몫(700원)을 다 씀 when 사진 풀이나 답 비교를 하면 then 429 「오늘 코디 몫」이고 모델을 부르지 않는다")
  void studentDailyCost() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(usage.costTodayMilliwon("anon1234abcd")).thenReturn(700_000L);
    // when / then
    assertThatThrownBy(() -> service.ask(student(ME, CODE), StudentCodiFeatures.PHOTO, null, List.of(), new byte[] {1}))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("429").hasMessageContaining("오늘 코디 몫");
    assertThatThrownBy(() -> service.compare(student(ME, CODE), null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("오늘 코디 몫");
    verifyNoInteractions(models);
  }

  @Test
  @DisplayName("given 오늘 몫(700원)을 다 씀 when 글로 물으면 then 막지 않고 하이쿠만 답한다")
  void dayCostFullFallsBackToHaiku() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(usage.costTodayMilliwon("anon1234abcd")).thenReturn(700_000L);
    when(models.replyWithClaude(eq(StudentCodiService.COACH_MODEL), any(), any())).thenReturn(tier("하이쿠 답", "haiku"));
    // when
    var answer = service.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "affect 뜻", List.of(), null);
    // then
    assertThat(answer.text()).isEqualTo("하이쿠 답");
    verify(models, never()).reply(any(), any(), any(), any(), any(), any(), any());
    verify(models, never()).replyStrong(any(), any(), any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 오늘 몫을 다 쓰고 하이쿠도 못 씀 when 글로 물으면 then 비싼 자리로 넘어가지 않고 429")
  void dayCostFullWithoutHaikuStops() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(usage.costTodayMilliwon("anon1234abcd")).thenReturn(700_000L);
    // when / then
    assertThatThrownBy(() -> service.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "affect 뜻", List.of(), null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("오늘 코디 몫");
    verify(models, never()).reply(any(), any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 테라가 답하지 못함 when 글로 물으면 then 하이쿠가 이어서 답한다")
  void blockedTerraFallsBackToHaiku() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(models.reply(any(), any(), any(), any(), any(), any(), any()))
        .thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.BAD_GATEWAY, "막힘"));
    when(models.replyWithClaude(eq(StudentCodiService.COACH_MODEL), any(), any())).thenReturn(tier("하이쿠 답", "haiku"));
    // when
    var answer = service.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "affect 뜻", List.of(), null);
    // then
    assertThat(answer.text()).isEqualTo("하이쿠 답");
  }

  @Test
  @DisplayName("given 테라(light)가 답함 when 비용을 적으면 then 사진 풀이 단가가 아니라 대화 단가로 센다")
  void terraTextUsesLightRate() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(models.reply(any(), any(), any(), any(), any(), any(), any())).thenReturn(tier("답", "light"));
    // when
    service.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "affect 뜻", List.of(), null);
    // then
    var event = ArgumentCaptor.forClass(StudentCodiUsage.Event.class);
    verify(usage).record(event.capture());
    assertThat(event.getValue().costMilliwon()).isEqualTo(9000);
  }

  @Test
  @DisplayName("given 학생 1명 이번 달 몫(2만 원)을 다 씀 when 물으면 then 429 「이번 달 내 코디 몫」이고 모델을 부르지 않는다")
  void studentMonthlyCost() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(usage.costTodayMilliwon("anon1234abcd")).thenReturn(0L);
    when(usage.costMonthMilliwon("anon1234abcd")).thenReturn(20_000_000L);
    // when / then
    assertThatThrownBy(() -> service.ask(student(ME, CODE), StudentCodiFeatures.TODAY, null, List.of(), null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("이번 달 내 코디 몫");
    verifyNoInteractions(models);
  }

  @Test
  @DisplayName("given 오늘 쓴 비용 when 남은 비율을 구하면 then 0~100으로 자르고 한도 0이면 0")
  void leftPct() {
    // given / when / then
    assertThat(StudentCodiService.leftPct(0, 700)).isEqualTo(100);
    assertThat(StudentCodiService.leftPct(350_000, 700)).isEqualTo(50);
    assertThat(StudentCodiService.leftPct(699_999, 700)).isEqualTo(1);
    assertThat(StudentCodiService.leftPct(900_000, 700)).isEqualTo(0);
    assertThat(StudentCodiService.leftPct(0, 0)).isEqualTo(0);
  }

  @Test
  @DisplayName("given 학원 이번 달 비용 상한에 닿음 when 묻거나 답 비교를 하면 then 429 「이번 달 코디 사용량이 다 찼어」이고 모델을 부르지 않는다")
  void monthlyCostCap() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(usage.monthCapReached(BUSINESS)).thenReturn(true);
    // when / then
    assertThatThrownBy(() -> service.ask(student(ME, CODE), StudentCodiFeatures.TODAY, null, List.of(), null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("429")
        .hasMessageContaining("이번 달 코디 사용량이 다 찼어. 원장님께 알려 줘.");
    assertThatThrownBy(() -> service.compare(student(ME, CODE), null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("429")
        .hasMessageContaining("이번 달 코디 사용량이 다 찼어");
    verifyNoInteractions(models);
    verify(usage, never()).record(any());
  }

  @Test
  @SuppressWarnings("unchecked")
  @DisplayName("given 칩 「오늘 할 공부」 when 누르면 then 서버가 정한 문장으로 묻고 비용·응답 시간을 익명 ID로 기록한다")
  void chipAsksAndRecords() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(models.reply(any(), any(), any(), any(), any(), any(), any())).thenAnswer(inv -> {
      var build = (BiFunction<String, String, MessageCreateParams>) inv.getArgument(5);
      var params = build.apply("light-model", null);
      assertThat(params.messages().getLast().toString()).contains("오늘 할 공부를 정해 줘");
      return reply("오늘은 관계대명사 5문제!");
    });
    // when
    var answer = service.ask(student(ME, CODE), StudentCodiFeatures.TODAY, null, List.of(), null);
    // then
    assertThat(answer.text()).isEqualTo("오늘은 관계대명사 5문제!");
    var event = ArgumentCaptor.forClass(StudentCodiUsage.Event.class);
    verify(usage).record(event.capture());
    assertThat(event.getValue().anonId()).isEqualTo("anon1234abcd");
    assertThat(event.getValue().outcome()).isEqualTo("OK");
    assertThat(event.getValue().costMilliwon()).isPositive();
    assertThat(profile.getFirstUseAt()).isNotNull();
  }

  @Test
  @DisplayName("given 사진 풀이 뒤 when 비슷한 문제 then 만든 뒤 다시 풀어 정답이 같은 문제만 카드로 준다")
  void similarPracticeVerified() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(models.reply(any(), any(), any(), any(), any(), any(), any()))
        .thenReturn(reply(StudentCodiPracticeTest.MADE))
        .thenReturn(reply("{\"answers\":[\"2\",\"4\",\"1\"]}"));
    var solved = List.of(new StudentCodiService.Turn("📷 사진 풀이", "정답은 2야"));
    // when
    var answer = service.ask(student(ME, CODE), StudentCodiFeatures.SIMILAR, null, solved, null);
    // then
    assertThat(answer.text()).contains("비슷한 문제 2개");
    assertThat(answer.cards()).singleElement().satisfies(c -> assertThat(c).containsEntry("type", "PRACTICE"));
    verify(models, org.mockito.Mockito.times(2)).reply(any(), any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 내 거울의 약한 유형 when 비슷한 문제 then 푼 문제 없이 그 유형으로 만들고 정답을 다시 확인한다")
  void similarFromWeakType() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(models.reply(any(), any(), any(), any(), any(), any(), any()))
        .thenReturn(reply(StudentCodiPracticeTest.MADE)).thenReturn(reply("{\"answers\":[\"2\",\"4\",\"1\"]}"));
    // when
    var answer = service.ask(student(ME, CODE), StudentCodiFeatures.SIMILAR, "영어 「가주어」 (고1)", List.of(), null);
    // then
    assertThat(answer.text()).contains("비슷한 문제 2개");
    verify(models).reply(any(), any(), org.mockito.ArgumentMatchers.contains("영어 「가주어」 (고1)"), any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 푼 문제 없이 when 비슷한 문제 then 모델을 부르지 않고 먼저 찍으라고 한다")
  void similarNeedsSolvedProblem() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    // when / then
    assertThatThrownBy(() -> service.ask(student(ME, CODE), StudentCodiFeatures.SIMILAR, null, List.of(), null))
        .hasMessageContaining("먼저 문제를 찍어서");
    verifyNoInteractions(models);
  }

  @Test
  @DisplayName("given 수행평가 도움 when 물으면 then 하이쿠가 먼저 답하고 평소 자리는 부르지 않는다")
  void coachUsesHaikuFirst() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(models.replyWithClaude(eq(StudentCodiService.COACH_MODEL), any(), any())).thenReturn(reply("조건부터 정리해 보자."));
    // when
    var answer = service.ask(student(ME, CODE), StudentCodiFeatures.COACH, "독서 감상문 수행평가", List.of(), null);
    // then
    assertThat(answer.text()).contains("조건부터");
    verify(models, never()).reply(any(), any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 원장이 공부 연습을 끈 학생 when 비슷한 문제를 누르면 then AI를 부르지 않고 꺼져 있다고 알린다")
  void similarBlockedWhenSwitchedOff() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    profile.setFeature("STUDY", false);
    var solved = List.of(new StudentCodiService.Turn("문제", "풀이"));
    // when / then
    assertThatThrownBy(() -> service.ask(student(ME, CODE), StudentCodiFeatures.SIMILAR, null, solved, null))
        .hasMessageContaining("꺼져 있어");
    verifyNoInteractions(models);
  }

  @Test
  @DisplayName("given 직접 입력에 불편·요청 when 물으면 then 요구 후보는 분류 이름만 남고 문장은 남지 않는다")
  void typedRequestBecomesCategory() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(models.reply(any(), any(), any(), any(), any(), any(), any())).thenReturn(reply("알겠어!"));
    // when
    service.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "과학 문제도 풀어 줬으면 좋겠어", List.of(), null);
    // then
    verify(usage).contribute(BUSINESS, "anon1234abcd", 2, "REQUEST", "SUBJECT_MORE", null);
  }

  @Test
  @DisplayName("given AI 연결 실패 when 물으면 then 실패와 걸린 시간이 기록되고 오류가 화면으로 간다")
  void failureIsRecorded() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(models.reply(any(), any(), any(), any(), any(), any(), any())).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.BAD_GATEWAY));
    // when / then
    assertThatThrownBy(() -> service.ask(student(ME, CODE), StudentCodiFeatures.WEAK, null, List.of(), null))
        .isInstanceOf(ResponseStatusException.class);
    var event = ArgumentCaptor.forClass(StudentCodiUsage.Event.class);
    verify(usage).record(event.capture());
    assertThat(event.getValue().outcome()).isEqualTo("FAIL");
  }

  @Test
  @DisplayName("given 화면 보고 when AI 기능 성공을 보고하면 then 거절(성공은 서버만 기록), 중단·휴대폰 안내는 받는다")
  void clientEvents() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    // when / then
    assertThatThrownBy(() -> service.event(student(ME, CODE), StudentCodiFeatures.PHOTO, "OK", 10))
        .isInstanceOf(IllegalArgumentException.class);
    service.event(student(ME, CODE), StudentCodiFeatures.PHOTO, "ABANDON", 10);
    service.event(student(ME, CODE), "PHONE_NOTIFY", "OK", 0);
    verify(usage, times(2)).record(any());
  }

  @Test
  @DisplayName("given 새 화면 기능(답 비교 보내기·처음 안내·친구 초대) when 화면이 보고하면 then 받는다, 답 비교 성공은 서버만 기록")
  void newClientEvents() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    // when
    for (String f : List.of("ASSISTANT_SEND", "GUIDE_OPEN", "INVITE")) service.event(student(ME, CODE), f, "OK", 0);
    // then
    verify(usage, times(3)).record(any());
    assertThat(StudentCodiFeatures.LABELS).containsKeys("ASSISTANT_SEND", "GUIDE_OPEN", "INVITE");
    assertThatThrownBy(() -> service.event(student(ME, CODE), StudentCodiFeatures.COMPARE, "OK", 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 제안 글에 전화번호·메일 when 보내면 then 가려서 학년·익명 ID로 남는다")
  void ideaIsRedacted() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    // when
    service.contribute(student(ME, CODE), new StudentCodiService.Idea("SUGGESTION", "010-1234-5678로 알려 줘 a@b.co", null));
    // then
    verify(usage).contribute(BUSINESS, "anon1234abcd", 2, "SUGGESTION", "[번호]로 알려 줘 [메일]", null);
  }

  @Test
  @DisplayName("given 여러 줄로 길게 쓴 의견 when 다듬으면 then 줄바꿈까지 그대로 두고 1,000자에서만 자른다")
  void ideaTextKeepsWhatStudentWrote() {
    // given
    String written = " 글씨가 작아요.\n둘째 줄 " + "가".repeat(300) + " ";
    // when / then
    assertThat(StudentCodiService.ideaText(written)).isEqualTo(written.strip());
    assertThat(StudentCodiService.ideaText("나".repeat(1200))).hasSize(1000);
    assertThat(StudentCodiService.ideaText(" ")).isNull();
  }

  @Test
  @DisplayName("given 비서 앱에 맡기기 when 맥락을 정리하면 then 시험·범위·약점은 있고 이름은 없으며 학생 승인이 필요하다")
  void handoffHasNoName() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    profile.update(null, false, false, false, "기말고사", LocalDate.of(2027, 1, 9));
    // when
    var brief = service.handoff(student(ME, CODE));
    // then
    assertThat((String) brief.get("text")).contains("D-12", "관계대명사 p.30~42", "관계대명사 what").doesNotContain("하늘");
    assertThat(brief.get("approvalRequired")).isEqualTo(true);
  }

  @Test
  @DisplayName("given 학생이 기록 지우기 when 누르면 then 원본을 지우고 익명 ID가 바뀐다")
  void deleteRotatesAnon() {
    // given
    String before = profile.getAnonId();
    // when
    service.deleteMine(student(ME, CODE));
    // then
    verify(usage).deleteStudent(before);
    assertThat(profile.getAnonId()).isNotEqualTo(before).hasSize(12);
  }

  @Test
  @DisplayName("given 이름·별명 when 호칭을 정하면 then 별명 우선, 없으면 성을 뺀 이름")
  void callName() {
    // given / when / then
    assertThat(StudentCodiService.callName("하늘이", "김하늘")).isEqualTo("하늘이");
    assertThat(StudentCodiService.callName(null, "김하늘")).isEqualTo("하늘");
    assertThat(StudentCodiService.callName(null, "이안")).isEqualTo("이안");
    assertThat(StudentCodiService.trimTo("  a   b ", 20)).isEqualTo("a b");
  }

  @Test
  @DisplayName("given 네 글자 이상 이름 when 호칭을 정하면 then 복성이면 두 글자를 빼고, 아니면 이름 전체(첫 글자를 성으로 떼지 않는다)")
  void callNameLongNames() {
    // given / when / then
    assertThat(StudentCodiService.callName(null, "시험학생")).isEqualTo("시험학생");
    assertThat(StudentCodiService.callName(null, "남궁하늘")).isEqualTo("하늘");
    assertThat(StudentCodiService.callName(null, "제갈하늘별")).isEqualTo("하늘별");
    assertThat(StudentCodiService.callName(null, "김민수")).isEqualTo("민수");
    assertThat(StudentCodiService.callName(null, " 선우하늘 ")).isEqualTo("하늘");
    assertThat(StudentCodiService.callName("별명", "남궁하늘")).isEqualTo("별명");
  }

  @Test
  @DisplayName("given 기본 설정(방학) when 첫 화면을 열면 then 수행평가 버튼 표시값은 false")
  void performanceChipHiddenByDefault() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    // when
    var home = service.home(student(ME, CODE));
    // then
    assertThat(home.get("performanceChip")).isEqualTo(false);
  }

  @Test
  @DisplayName("given 수행평가 버튼 켬(학기 중) when 첫 화면을 열면 then 표시값 true가 내려간다")
  void performanceChipShownWhenEnabled() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    var on = new StudentCodiSettings(60, "2027-02-28", 90, 30000, 150, 750, 1500, 7500, 4500, 22500, true, 700, 20000, "", "strong-model");
    var svc = new StudentCodiService(codes, profiles, students, records, exams, usage, report, on, models,
        Clock.systemDefaultZone());
    // when
    var home = svc.home(student(ME, CODE));
    // then
    assertThat(on.performanceChip).isTrue();
    assertThat(home.get("performanceChip")).isEqualTo(true);
  }

  @Test
  @DisplayName("given 학원이 연결된 학생 when 첫 화면을 열면 then 자기 학원 홈페이지 주소가 내려간다")
  void homeCarriesOwnAcademyUrl() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    var homepage = mock(StudentAcademyHomepage.class);
    when(homepage.url(BUSINESS)).thenReturn("https://other.feel2real.co.kr/");
    var svc = new StudentCodiService(codes, profiles, students, records, exams, usage, report,
        StudentCodiSettings.defaults(), models, null, homepage, Clock.systemDefaultZone());
    // when
    var home = svc.home(student(ME, CODE));
    // then
    assertThat(home.get("academyUrl")).isEqualTo("https://other.feel2real.co.kr/");
  }

  @Test
  @SuppressWarnings("unchecked")
  @DisplayName("given 학생 도구 when 물으면 then 로그인한 학생 범위 도구가 넘어가고, 도구가 만든 카드가 답에 붙는다")
  void askPassesStudentToolsAndReturnsCards() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    var tools = new StudentCodiTools(
        mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService.class),
        mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository.class),
        records, exams, new com.fasterxml.jackson.databind.ObjectMapper());
    var withTools = new StudentCodiService(codes, profiles, students, records, exams, usage, report,
        StudentCodiSettings.defaults(), models, tools, null, Clock.systemDefaultZone());
    when(models.reply(any(), any(), any(), any(), any(), any(), any())).thenAnswer(inv -> {
      var turn = (CodiStudentModels.Tools) inv.getArgument(6);
      assertThat(turn.specs()).extracting(CodiStudentModels.ToolSpec::name)
          .containsExactly("student_mock_exams", "student_materials", "my_attempt_review", "my_learning_record", "student_phone_action");
      turn.run("student_phone_action", Map.of("app", "TIMER", "action", "START", "minutes", 25, "target", "집중"));
      return reply("25분 타이머 카드 만들었어!");
    });
    // when
    var answer = withTools.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "25분 타이머 맞춰 줘", List.of(), null, false);
    // then
    assertThat(answer.cards()).singleElement().satisfies(card -> {
      assertThat(card.get("type")).isEqualTo("PHONE_ACTION");
      assertThat(card.get("phone").toString()).contains("TIMER", "25");
    });
  }

  @Test
  @DisplayName("given 원장·일반 회원 로그인 when 학생 코디에 묻거나 비서 답 비교를 하면 then 401이고 모델·도구를 부르지 않는다")
  void nonStudentCannotAskOrCompare() {
    // given
    var owner = new AuthenticatedPrincipal(5L, "owner", "ADMIN", null);
    // when / then
    assertThatThrownBy(() -> service.ask(owner, StudentCodiFeatures.TYPED, "내 모의고사", List.of(), null, true))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("401");
    assertThatThrownBy(() -> service.compare(owner, null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("401");
    verifyNoInteractions(models);
  }

  @Test
  @DisplayName("given 동의한 학생 when 비서 두 곳의 답을 비교하면 then 비교 결과를 돌려주고 하루 한도에 한 번으로 센다")
  void compareCountsAsOneAiCall() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(models.compareAssistants(any())).thenReturn(new CodiStudentModels.Report("둘 다 금요일 (둘 다)", 100, 20));
    // when
    var out = service.compare(student(ME, CODE), null);
    // then
    assertThat(out.get("report")).isEqualTo("둘 다 금요일 (둘 다)");
    var event = ArgumentCaptor.forClass(StudentCodiUsage.Event.class);
    verify(usage).record(event.capture());
    assertThat(event.getValue().feature()).isEqualTo(StudentCodiFeatures.COMPARE);
  }

  static CodiStudentModels.Result reply(String text) {
    return new CodiStudentModels.Result(text, "fixture", "chat", 1200, 300, 3000);
  }

  private static CodiStudentModels.Result tier(String text, String tier) {
    return new CodiStudentModels.Result(text, "fixture", tier, 1000, 1000, 0);
  }

  /** 하이쿠→솔 전환 서비스: 2026-12-29(한국 날짜)부터, 지금은 주어진 시각. */
  private StudentCodiService haikuSolAt(String instant) {
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    var on = new StudentCodiSettings(60, "2027-02-28", 90, 30000, 150, 750, 1500, 7500, 4500, 22500, false, 700, 20000,
        "2026-12-29", "strong-model");
    return new StudentCodiService(codes, profiles, students, records, exams, usage, report, on, models,
        Clock.fixed(java.time.Instant.parse(instant), java.time.ZoneOffset.UTC));
  }

  @Test
  @DisplayName("given 한국 시간 12월 28일 밤 when 글로 물으면 then 아직 예전 자리가 답한다")
  void beforeSwitchDayUsesOldSeat() {
    // given
    var svc = haikuSolAt("2026-12-28T14:59:00Z");
    when(models.reply(any(), any(), any(), any(), any(), any(), any())).thenReturn(reply("예전 자리"));
    // when
    var answer = svc.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "affect 뜻", List.of(), null);
    // then
    assertThat(answer.text()).isEqualTo("예전 자리");
    verify(models, never()).replyWithClaude(any(), any(), any());
    verify(models, never()).replyStrong(any(), any(), any(), any(), any(), any(), any(), any());
  }

  @Test
  @SuppressWarnings("unchecked")
  @DisplayName("given 한국 시간 12월 29일 0시 when 쉬운 글 질문이면 then 넘기기 약속을 받은 하이쿠만 답한다")
  void haikuAnswersEasyText() {
    // given
    var svc = haikuSolAt("2026-12-28T15:00:00Z");
    when(models.replyWithClaude(eq(StudentCodiService.COACH_MODEL), any(), any())).thenAnswer(inv -> {
      var params = ((BiFunction<String, String, MessageCreateParams>) inv.getArgument(1)).apply("haiku-model", null);
      assertThat(params.system().orElseThrow().toString()).contains("[넘기기]");
      return tier("affect는 동사야.", "haiku");
    });
    // when
    var answer = svc.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "affect 뜻", List.of(), null);
    // then
    assertThat(answer.text()).isEqualTo("affect는 동사야.");
    verify(models, never()).replyStrong(any(), any(), any(), any(), any(), any(), any(), any());
    verify(models, never()).reply(any(), any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 전환 뒤 어려운 문제 when 하이쿠가 넘기면 then 솔이 답하고 표시는 안 보이며 두 비용을 모두 적는다")
  void haikuHandsHardQuestionToSol() {
    // given
    var svc = haikuSolAt("2026-12-29T03:00:00Z");
    when(models.replyWithClaude(any(), any(), any())).thenReturn(tier("[[어려움]]", "haiku"));
    when(models.replyStrong(eq("strong-model"), any(), any(), any(), any(), any(), any(), any())).thenReturn(tier("정답은 e-2", "sonnet"));
    // when
    var answer = svc.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "x^2 e^x 적분", List.of(), null);
    // then
    assertThat(answer.text()).isEqualTo("정답은 e-2");
    var event = ArgumentCaptor.forClass(StudentCodiUsage.Event.class);
    verify(usage).record(event.capture());
    assertThat(event.getValue().costMilliwon()).isEqualTo(18000 + 900);
    assertThat(event.getValue().inputTokens()).isEqualTo(2000);
  }

  /** 회원 학생으로 바꾸고 값 매기기를 붙인다. */
  private MemberCodi asMember(StudentCodiService svc) {
    var member = EasyStudent.builder().name("김하늘").school("가명중").grade((byte) 2).status(EasyStudentStatus.MEMBER).build();
    ReflectionTestUtils.setField(member, "studentId", ME);
    when(students.findById(ME)).thenReturn(Optional.of(member));
    var price = mock(MemberCodi.class);
    svc.setMemberCodi(price);
    return price;
  }

  @Test
  @DisplayName("given 회원 학생 when 하이쿠가 바로 답하면 대화 값, 솔에게 넘기면 센 모델 값 then 그 값으로 한 번만 센다")
  void memberPaysByWhoAnswered() {
    // given
    var svc = haikuSolAt("2026-12-29T03:00:00Z");
    var price = asMember(svc);
    when(models.replyWithClaude(any(), any(), any())).thenReturn(tier("쉬운 답", "haiku"), tier("[[어려움]]", "haiku"));
    when(models.replyStrong(any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(tier("정답은 e-2", "sonnet"));
    // when
    svc.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "affect 뜻", List.of(), null);
    svc.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "x^2 e^x 적분", List.of(), null);
    // then
    verify(price).charge(ME, MemberCodi.Kind.TALK);
    verify(price).charge(ME, MemberCodi.Kind.STRONG);
  }

  @Test
  @DisplayName("given 포인트가 모자란 회원 when 어려워서 넘기면 then 솔을 부르지 않고 세지도 않는다")
  void memberWithoutPointsStopsBeforeSol() {
    // given
    var svc = haikuSolAt("2026-12-29T03:00:00Z");
    var price = asMember(svc);
    org.mockito.Mockito.doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.PAYMENT_REQUIRED, "모자람"))
        .when(price).require(ME, MemberCodi.Kind.STRONG);
    when(models.replyWithClaude(any(), any(), any())).thenReturn(tier("[[어려움]]", "haiku"));
    // when / then
    assertThatThrownBy(() -> svc.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "x^2 e^x 적분", List.of(), null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("402");
    verify(models, never()).replyStrong(any(), any(), any(), any(), any(), any(), any(), any());
    verify(price, never()).charge(anyLong(), any());
  }

  @Test
  @DisplayName("given 전환 뒤 하이쿠가 넘겼는데 솔·테라가 모두 막힘 when 물으면 then 하이쿠가 넘기지 않고 직접 답한다")
  void blockedSolAndTerraReturnToHaiku() {
    // given
    var svc = haikuSolAt("2026-12-29T03:00:00Z");
    when(models.replyWithClaude(any(), any(), any())).thenReturn(tier("[[어려움]]", "haiku"), tier("하이쿠 답", "haiku"));
    when(models.reply(any(), any(), any(), any(), any(), any(), any()))
        .thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "막힘"));
    // when
    var answer = svc.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "x^2 e^x 적분", List.of(), null);
    // then
    assertThat(answer.text()).isEqualTo("하이쿠 답");
    var event = ArgumentCaptor.forClass(StudentCodiUsage.Event.class);
    verify(usage).record(event.capture());
    assertThat(event.getValue().costMilliwon()).isEqualTo(900 + 900);
  }

  @Test
  @DisplayName("given 전환 뒤 하이쿠·솔이 모두 실패 when 물으면 then 예전 자리가 이어서 답한다")
  void oldSeatIsLastResort() {
    // given
    var svc = haikuSolAt("2026-12-29T03:00:00Z");
    when(models.reply(any(), any(), any(), any(), any(), any(), any())).thenReturn(reply("이어서 답할게"));
    // when
    var answer = svc.ask(student(ME, CODE), StudentCodiFeatures.TYPED, "안녕", List.of(), null);
    // then
    assertThat(answer.text()).isEqualTo("이어서 답할게");
    verify(models).replyWithClaude(any(), any(), any());
    verify(models).replyStrong(any(), any(), any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 전환 뒤 when 비슷한 문제를 누르면 then 만들기와 검산 모두 솔이 하고 하이쿠는 부르지 않는다")
  void similarGoesStraightToSol() {
    // given
    var svc = haikuSolAt("2026-12-29T03:00:00Z");
    when(models.replyStrong(any(), any(), any(), any(), any(), any(), any(), any()))
        .thenReturn(tier(StudentCodiPracticeTest.MADE, "sonnet"))
        .thenReturn(tier("{\"answers\":[\"2\",\"4\",\"1\"]}", "sonnet"));
    // when
    svc.ask(student(ME, CODE), StudentCodiFeatures.SIMILAR, null,
        List.of(new StudentCodiService.Turn("📷 사진 풀이", "정답은 2야")), null);
    // then
    verify(models, org.mockito.Mockito.times(2)).replyStrong(any(), any(), any(), any(), any(), any(), any(), any());
    verify(models, never()).replyWithClaude(any(), any(), any());
    verify(models, never()).reply(any(), any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 동의한 학생 when 방에서 코디를 부르면 then 하이쿠 답을 주고 한도에 세며, 조용·한도 초과·동의 전이면 빈 값")
  void roomReplyCountsAndStaysQuiet() {
    // given
    var before = service.roomReply(BUSINESS, ME, "학생: 수행평가요");
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(models.replyWithClaude(any(), any(), any())).thenReturn(
        new CodiStudentModels.Result("주제부터 정해 볼까?", "m", "haiku", 100, 20, 0), new CodiStudentModels.Result("[[조용]]", "m", "haiku", 100, 5, 0));
    // when
    var spoke = service.roomReply(BUSINESS, ME, "학생: 수행평가요");
    var quiet = service.roomReply(BUSINESS, ME, "학생: 선생님 감사합니다");
    when(usage.aiCallsToday("anon1234abcd")).thenReturn(StudentCodiSettings.defaults().dailyLimit);
    var full = service.roomReply(BUSINESS, ME, "학생: 수행평가요");
    // then
    assertThat(before).isEmpty();
    assertThat(spoke).contains("주제부터 정해 볼까?");
    assertThat(quiet).isEmpty();
    assertThat(full).isEmpty();
    verify(models, org.mockito.Mockito.times(2)).replyWithClaude(any(), any(), any());
    verify(usage, org.mockito.Mockito.times(2)).record(org.mockito.ArgumentMatchers.argThat(e -> "ROOM_CODI".equals(e.feature()) && "OK".equals(e.outcome())));
  }
}
