package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.EventView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.StudentOverviewRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

@DisplayName("CoordinatorService — 학생 검색·출결 초안·승인")
class CoordinatorServiceTest {

  static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 19, 16, 5);
  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "owner", "ADMIN");
  static final String REQ = "8e4b5f07-7704-4d36-b7af-8347498a93d3";

  CoordJobRepository jobs;
  CoordJobEventRepository events;
  EasyAttendanceService attendance;
  EasyTutorAccessService access;
  Map<String, CoordJob> store;
  CoordinatorService service;
  CoordStudentIdentity identities;

  @BeforeEach
  void setUp() {
    jobs = mock(CoordJobRepository.class);
    events = mock(CoordJobEventRepository.class);
    attendance = mock(EasyAttendanceService.class);
    access = mock(EasyTutorAccessService.class);
    store = new HashMap<>();
    when(jobs.save(any())).thenAnswer(inv -> { CoordJob j = inv.getArgument(0); store.put(j.getJobId(), j); return j; });
    when(jobs.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(store.get(inv.<String>getArgument(0))));
    when(jobs.findByUserIdAndRequestId(anyLong(), anyString())).thenAnswer(inv -> store.values().stream()
        .filter(j -> j.getUserId().equals(inv.getArgument(0)) && j.getRequestId().equals(inv.getArgument(1))).findFirst());
    when(access.allowedBusinesses(any())).thenReturn(List.of(new EasyBusinessResponse(3L, "ACADEMY", "압구정에듀홀릭")));
    when(attendance.studentOverview(3L)).thenReturn(List.of(
        row(11L, "김민수", 2, List.of("화목 중2")), row(12L, "김민수", 3, List.of("월수 중3")), row(13L, "이수", 1, List.of())));
    identities = CoordStudentIdentityTest.fixture();
    service = new CoordinatorService(jobs, events, attendance, access, identities, clock(NOW));
  }

  @Test
  void givenClaudeAppAdminWithoutCodiAcademy_whenDailyAttendanceSelectsBusiness_thenReadsThatBusiness() {
    DailyAttendance daily = mock(DailyAttendance.class);
    org.springframework.test.util.ReflectionTestUtils.setField(service, "dailyAttendance", daily);
    var day = LocalDate.of(2026, 12, 8);
    var expected = new DailyAttendance.Sheet(day.toString(), List.of(), null, "오늘 예정된 학생 정보 없음");
    when(daily.read(7L, day, null)).thenReturn(expected);

    assertThat(service.dailyAttendance(ADMIN, 7L, null, day.toString())).isSameAs(expected);

    verify(access).requireAllowedBusiness(ADMIN, 7L);
    verify(access, never()).allowedBusinesses(any());
  }

  @Test
  @DisplayName("given 관리자 임시 비밀번호 초안 when 대화 동의 then 발송·가린 주소 안내·되돌리기 불가")
  void givenMemberTempPasswordDraft_whenConfirmedInChat_thenSentAndNotUndoable() {
    // given
    var tool = mock(CoordMemberTempPassword.class);
    org.springframework.test.util.ReflectionTestUtils.setField(service, "memberTempPasswords", tool);
    when(tool.prepare(ADMIN, "sample01", null)).thenReturn(new CoordActions.Draft(CoordMemberTempPassword.KIND,
        Map.of("userId", 10L, "loginId", "sample01", "recipient", "sample01@naver.com", "sentTo", "sa******@naver.com"),
        "임시 비밀번호 메일 발송 · 아이디 sample01", "임시 비밀번호 메일 발송 · 아이디 sample01"));
    when(tool.execute(any(), any())).thenReturn(Map.of("label", "임시 비밀번호 메일 발송", "sentTo", "sa******@naver.com"));
    var draft = service.requestMemberTempPassword(ADMIN, "test", REQ, "sample01", null, "");

    // when
    var result = service.confirmFromChat(ADMIN, (String) draft.get("jobId"), (String) draft.get("planHash"), "");

    // then
    verify(tool).execute(any(), any());
    assertThat((String) result.get("message")).contains("sa******@naver.com").doesNotContain("sample01@naver.com");
    assertThatThrownBy(() -> service.undoFromChat(ADMIN, (String) draft.get("jobId"), null, ""))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("given NewStart 상담 답변 초안 when 대화 동의 then 등록·바뀐 상태 안내·되돌리기 불가")
  void givenNewStartAnswerDraft_whenConfirmedInChat_thenAnsweredAndNotUndoable() {
    // given
    var tool = mock(CoordNewStartAnswer.class);
    org.springframework.test.util.ReflectionTestUtils.setField(service, "newStartAnswers", tool);
    when(tool.prepare(ADMIN, 29L, "답변")).thenReturn(new CoordActions.Draft(CoordNewStartAnswer.KIND,
        Map.of("consultationId", 29L, "content", "답변"), "NewStart 상담 29번 운영자 답변", "NewStart 상담 29번 운영자 답변"));
    when(tool.execute(any(), any())).thenReturn(Map.of("label", "NewStart 상담 운영자 답변", "consultationId", 29L,
        "status", "OPERATOR_ANSWERED", "statusLabel", "운영자 답변 완료"));
    var draft = service.requestNewStartAnswer(ADMIN, "test", REQ, 29L, "답변", "");

    // when
    var result = service.confirmFromChat(ADMIN, (String) draft.get("jobId"), (String) draft.get("planHash"), "");

    // then
    verify(tool).execute(any(), any());
    assertThat((String) result.get("message")).contains("상담 29번").contains("운영자 답변 완료");
    assertThatThrownBy(() -> service.undoFromChat(ADMIN, (String) draft.get("jobId"), null, ""))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> service.requestNewStartAnswer(new AuthenticatedPrincipal(5L, "pilot", "TUTOR"),
        "test", "9f4b5f07-7704-4d36-b7af-8347498a93d3", 29L, "답변", ""))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  }

  @Test
  @DisplayName("given 원장(TUTOR) when 임시 비밀번호 초안 then 거절")
  void givenTutor_whenRequestMemberTempPassword_thenDenied() {
    // given
    var tutor = new AuthenticatedPrincipal(5L, "pilot", "TUTOR");
    // when / then
    assertThatThrownBy(() -> service.requestMemberTempPassword(tutor, "test", REQ, "sample01", null, ""))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  }

  static Clock clock(LocalDateTime t) {
    return Clock.fixed(t.atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
  }

  static StudentOverviewRow row(Long id, String name, int grade, List<String> classes) {
    return new StudentOverviewRow(id, name, "가짜중", grade, classes, List.of("TUE"), "CLASS", 0, null);
  }

  Map<String, Object> mark(String type) {
    return service.requestAttendance(ADMIN, "MCP", "grant-1",
        new CoordinatorService.AttendanceRequest(REQ, null, 11L, type, null, null, null, 2, "화목 중2"), "https://f2r.test");
  }

  @Test
  @DisplayName("given 이름 when maskName then 첫·끝 글자만 남긴다")
  void maskName() {
    // given & when & then
    assertThat(CoordinatorService.maskName("김민수")).isEqualTo("김○수");
    assertThat(CoordinatorService.maskName("이수")).isEqualTo("이○");
    assertThat(CoordinatorService.maskName("남궁민수")).isEqualTo("남○○수");
    assertThat(CoordinatorService.maskName("민")).isEqualTo("○");
    assertThat(CoordinatorService.maskName(null)).isEmpty();
  }

  @Test
  @DisplayName("given 짧거나 이상한 requestId when 확인 then 거절")
  void requireRequestId() {
    // given & when & then
    assertThat(CoordinatorService.requireRequestId(" " + REQ + " ")).isEqualTo(REQ);
    assertThatThrownBy(() -> CoordinatorService.requireRequestId("abc")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CoordinatorService.requireRequestId("a b c d e f g h")).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 음성 입력처럼 띄어 쓴 이름 when 검색 then 공백을 무시하고 같은 학생을 찾는다")
  void search_ignoresSpacesInName() {
    // given & when
    Map<String, Object> spaced = service.searchStudents(ADMIN, null, "김 민 수");
    Map<String, Object> plain = service.searchStudents(ADMIN, null, "김민수");

    // then
    assertThat(spaced.get("matches")).isEqualTo(plain.get("matches"));
    assertThat(spaced.get("duplicateName")).isEqualTo(true);
    assertThat(CoordinatorService.compact(" 시험 학생 ")).isEqualTo("시험학생");
  }

  @Test
  @DisplayName("given 받아쓰기로 틀린 이름(전동혜→전동해, 김지오→김지호) when 비교 then 비슷한 이름으로 본다")
  void soundsAlike_sttMistakes() {
    // given & when & then
    assertThat(CoordinatorService.soundsAlike("전동혜", "전동해")).isTrue();
    assertThat(CoordinatorService.soundsAlike("김지오", "김지호")).isTrue();
    assertThat(CoordinatorService.soundsAlike("김지오", "김 지 호")).isTrue();
    assertThat(CoordinatorService.soundsAlike("김지오", "박지오")).isFalse();   // 성이 다르면 아님
    assertThat(CoordinatorService.soundsAlike("김지오", "김민수")).isFalse();   // 많이 다르면 아님
    assertThat(CoordinatorService.soundsAlike("김지오", "김지오")).isFalse();   // 같으면 비슷함이 아니라 일치
    assertThat(CoordinatorService.soundsAlike("김지오", "김지")).isFalse();     // 글자 수 다름
  }

  @Test
  @DisplayName("given 김민수만 있고 「김민서」로 받아씀 when 검색 then 비슷한 이름으로 김민수를 돌려주고 한 번만 확인하라고 안내")
  void search_similarNameWhenNoExactMatch() {
    // given & when
    Map<String, Object> out = service.searchStudents(ADMIN, null, "김민서");

    // then
    @SuppressWarnings("unchecked") var matches = (List<Map<String, Object>>) out.get("matches");
    assertThat(matches).isNotEmpty().allSatisfy(m -> assertThat(m.get("displayName")).isEqualTo("김○수"));
    assertThat(out).containsEntry("similarName", true).containsEntry("heardAs", "김민서");
    assertThat((String) out.get("note")).contains("맞나요?").contains("이름을 고치거나");
  }

  @Test
  @DisplayName("given 정확히 같은 이름이 있음 when 검색 then 비슷한 이름 표시를 붙이지 않는다")
  void search_exactMatchHasNoSimilarFlag() {
    // given & when
    Map<String, Object> out = service.searchStudents(ADMIN, null, "김민수");

    // then
    assertThat(out).doesNotContainKey("similarName");
  }

  @Test
  @DisplayName("given 같은 이름 2명 when 검색 then 가린 이름·학년·반과 duplicateName=true, 실명·학교는 없다")
  void search_duplicateNames() {
    // given & when
    Map<String, Object> out = service.searchStudents(ADMIN, null, "김민수");

    // then
    assertThat(out.get("duplicateName")).isEqualTo(true);
    @SuppressWarnings("unchecked") var matches = (List<Map<String, Object>>) out.get("matches");
    assertThat(matches).hasSize(2).allSatisfy(m -> {
      assertThat(m.get("displayName")).isEqualTo("김○수");
      assertThat(m).doesNotContainKeys("name", "school");
    });
    assertThat(out.toString()).doesNotContain("김민수", "가짜중");
  }

  @Test
  @DisplayName("given 일반 학원 원장 when 학생 검색 then 자기 학원의 가린 학생만 보이고 미연결 사업체는 거절")
  void givenTutor_whenSearching_thenOnlyOwnLinkedStudentsAreVisible() {
    // given
    var tutor = new AuthenticatedPrincipal(2L, "t", "TUTOR");
    var linkedIdentities = mock(CoordStudentIdentity.class);
    var ownerService = new CoordinatorService(jobs, events, attendance, access, linkedIdentities, clock(NOW));
    when(linkedIdentities.classes(3L, List.of(11L, 12L), true)).thenReturn(Map.of(11L, List.of("화목 중2")));
    when(linkedIdentities.candidate(3L, 11L, "김민수", 2, List.of("화목 중2")))
        .thenReturn(new CoordStudentIdentity.Candidate(11L, "김○수", 2, List.of("화목 중2"), "ref-11"));
    when(access.requireAllowedBusiness(tutor, 4L))
        .thenThrow(new AccessDeniedException("연결되지 않은 사업체입니다."));

    // when
    var result = ownerService.searchStudents(tutor, 3L, "김민수");

    // then
    assertThat(result.get("businessId")).isEqualTo(3L);
    @SuppressWarnings("unchecked") var matches = (List<Map<String, Object>>) result.get("matches");
    assertThat(matches).singleElement().satisfies(student -> {
      assertThat(student).containsEntry("studentId", 11L).containsEntry("displayName", "김○수");
      assertThat(student).doesNotContainKeys("name", "school");
    });
    verify(access).requireAllowedBusiness(tutor, 3L);
    assertThatThrownBy(() -> ownerService.searchStudents(tutor, 4L, "김민수"))
        .isInstanceOf(AccessDeniedException.class).hasMessage("연결되지 않은 사업체입니다.");
    verify(attendance, never()).studentOverview(4L);
  }

  @Test
  @DisplayName("given 시범 목록에 없는 일반 원장 when 다른 학원 학생 출결 조회 then 학생 연결 확인에서 거절되고 출결을 읽지 않는다")
  void givenOrdinaryOwner_whenCheckingUnlinkedStudent_thenDeniedBeforeHistoryRead() {
    // given
    var owner = new AuthenticatedPrincipal(8L, "owner", "TUTOR");
    var linked = mock(CoordStudentIdentity.class);
    var ownerService = new CoordinatorService(jobs, events, attendance, access, linked, clock(NOW));
    when(linked.requireLinkedStudent(3L, 77L)).thenThrow(new AccessDeniedException("이 학원 학생이 아닙니다."));
    when(linked.requireLinkedStudent(3L, 11L))
        .thenReturn(new CoordStudentIdentity.Candidate(11L, "김○수", 2, List.of(), "ref-11"));

    // when / then
    assertThatThrownBy(() -> ownerService.checkAttendance(owner, 3L, 77L, null))
        .isInstanceOf(AccessDeniedException.class);
    verify(attendance, never()).studentHistory(3L, 77L);
    assertThat(ownerService.checkAttendance(owner, 3L, 11L, "2026-12-08"))
        .isEqualTo(Map.of("businessId",3L,"studentId",11L,"date","2026-12-08","events",List.of()));
    verify(attendance).studentHistory(3L, 11L);
  }

  private static final AuthenticatedPrincipal PILOT = new AuthenticatedPrincipal(5L, "pilot", "TUTOR");

  private void allowPilot() {
    org.springframework.test.util.ReflectionTestUtils.setField(service, "tutorPolicy", new CoordinatorMcpPolicy("5"));
    identities = mock(CoordStudentIdentity.class);
    org.springframework.test.util.ReflectionTestUtils.setField(service, "identities", identities);
    when(identities.classes(eq(3L), any(), eq(true))).thenReturn(Map.of(11L, List.of(), 12L, List.of()));
    when(identities.candidate(eq(3L), eq(11L), anyString(), any(), any()))
        .thenReturn(new CoordStudentIdentity.Candidate(11L, "김○수", 2, List.of(), "ref-11"));
    when(identities.candidate(eq(3L), eq(12L), anyString(), any(), any()))
        .thenReturn(new CoordStudentIdentity.Candidate(12L, "김○수", 3, List.of(), "ref-12"));
    when(identities.requireLinkedStudent(3L, 11L))
        .thenReturn(new CoordStudentIdentity.Candidate(11L, "김○수", 2, List.of(), "ref-11"));
  }

  @Test
  void givenPilotWithoutClasses_whenSearching_thenTwoMaskedLinkedCandidates() {
    allowPilot();
    var result = service.searchStudents(PILOT, 3L, "김민수");
    assertThat((List<?>) result.get("matches")).hasSize(2);
    assertThat(result.get("duplicateName")).isEqualTo(true);
    assertThat(result.toString()).doesNotContain("김민수", "가짜중");
    verify(access).requireAllowedBusiness(PILOT, 3L);
    verify(identities).classes(eq(3L), any(), eq(true));
  }

  @Test
  void givenOtherBusinessOrRevokedOwnership_whenAccessing_thenDeniedBeforeStudentRead() {
    allowPilot();
    org.mockito.Mockito.doThrow(new AccessDeniedException("다른 학원"))
        .when(access).requireAllowedBusiness(PILOT, 99L);
    assertThatThrownBy(() -> service.searchStudents(PILOT, 99L, "김"))
        .isInstanceOf(AccessDeniedException.class);
    verify(attendance, never()).studentOverview(99L);
  }

  @Test
  void givenPilotDraft_whenUnconfirmedOrWrongHash_thenNoAttendanceWrite() {
    allowPilot();
    var draft = service.requestAttendance(PILOT, "MCP", "grant",
        new CoordinatorService.AttendanceRequest(REQ, 3L, 11L, "CHECK_IN", null, null, "ref-11", null, null), "https://staging.test");
    assertThat(draft.get("status")).isEqualTo("review_required");
    verify(attendance, never()).record(any(), any());
    assertThatThrownBy(() -> service.confirmFromChat(PILOT, (String) draft.get("jobId"), "wrong", ""))
        .isInstanceOf(IllegalStateException.class);
    verify(attendance, never()).record(any(), any());
  }

  @Test
  void givenPilotAndCurrentSelection_whenConfirmed_thenOneWriteAndDuplicateConfirmRejected() {
    allowPilot();
    var event = new EventView(101L, "CHECK_IN", "등원", NOW, null, "MCP", null, null);
    when(attendance.record(eq(3L), any())).thenReturn(event);
    when(attendance.studentHistory(3L, 11L)).thenReturn(List.of(event));
    var draft = service.requestAttendance(PILOT, "MCP", "grant",
        new CoordinatorService.AttendanceRequest(REQ, 3L, 11L, "CHECK_IN", null, null, "ref-11", null, null), "");
    var result = service.confirmFromChat(PILOT, (String) draft.get("jobId"), (String) draft.get("planHash"), "");
    assertThat(result.get("status")).isEqualTo("completed");
    verify(identities).requireCurrentSelection(3L, 11L, "ref-11", true);
    assertThatThrownBy(() -> service.confirmFromChat(PILOT, (String) draft.get("jobId"), (String) draft.get("planHash"), ""))
        .isInstanceOf(IllegalStateException.class);
    verify(attendance).record(eq(3L), any());
  }

  @Test
  void givenOwnerLinkRevokedAfterDraft_whenConfirming_thenNoAttendanceWrite() {
    allowPilot();
    var draft = service.requestAttendance(PILOT, "MCP", "grant",
        new CoordinatorService.AttendanceRequest(REQ, 3L, 11L, "CHECK_IN", null, null, "ref-11", null, null), "");
    org.mockito.Mockito.doThrow(new AccessDeniedException("소유권 회수"))
        .when(access).requireAllowedBusiness(PILOT, 3L);
    assertThatThrownBy(() -> service.confirmFromChat(PILOT, (String) draft.get("jobId"), (String) draft.get("planHash"), ""))
        .isInstanceOf(AccessDeniedException.class);
    verify(attendance, never()).record(any(), any());
  }

  @Test
  void givenPilot_whenTryingAnotherUsersJobOrAdminWrite_thenDenied() {
    // given
    allowPilot();
    var adminJob = new CoordJob("admin-job", 1L, 3L, REQ, "ATTENDANCE", "MCP", "g",
        "{}", "hash", NOW, NOW.plusMinutes(30));
    store.put(adminJob.getJobId(), adminJob);

    // when / then
    assertThatThrownBy(() -> service.confirmFromChat(PILOT, adminJob.getJobId(), adminJob.getPlanHash(), ""))
        .isInstanceOf(AccessDeniedException.class).hasMessage("본인 요청만 볼 수 있습니다.");
    // 원장 결정(2026-12-14): 학생·반·수강료·학생부 밖의 작업 묶음은 이 길로 만들 수 없다.
    assertThatThrownBy(() -> service.requestChange(PILOT, "MCP", "g", "PC_TASK", REQ, 3L, "CREATE", null, ""))
        .isInstanceOf(AccessDeniedException.class).hasMessage("원장에게 허용된 학원 업무만 초안으로 만들 수 있습니다.");
    assertThat(adminJob.getStatus()).isEqualTo(CoordJob.REVIEW_REQUIRED);
    verify(jobs, never()).save(any());
    verify(events, never()).save(any());
    verify(attendance, never()).record(any(), any());
  }

  @Test
  @DisplayName("given 오늘 등원 기록 없음 when 출결 초안 then review_required·승인 링크·AI에는 가린 이름, 기록은 하지 않는다")
  void mark_createsDraftWithoutRecording() {
    // given
    when(attendance.activeEventOn(3L, 11L, "CHECK_IN", NOW.toLocalDate())).thenReturn(Optional.empty());

    // when
    Map<String, Object> out = mark(null);

    // then
    assertThat(out.get("status")).isEqualTo("review_required");
    assertThat((String) out.get("approvalUrl")).startsWith("https://f2r.test/admin/coord/approvals?id=");
    assertThat(out.toString()).doesNotContain("김민수", "가짜중").contains("김○수");
    verify(attendance, never()).record(anyLong(), any());
    CoordJob job = store.values().iterator().next();
    assertThat(job.getPlanJson()).contains("김민수", "CHECK_IN", "2026-11-19T16:05");
    assertThat(job.getPlanHash()).isEqualTo(CoordinatorService.sha256(job.getPlanJson()));
    assertThat(job.getExpiresAt()).isEqualTo(NOW.plusMinutes(30));
  }

  @Test
  @DisplayName("given 같은 requestId when 두 번 요청 then 같은 작업 하나만")
  void mark_sameRequestIdIsIdempotent() {
    // given
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());

    // when
    Object first = mark(null).get("jobId");
    Object second = mark(null).get("jobId");

    // then
    assertThat(second).isEqualTo(first);
    assertThat(store).hasSize(1);
  }

  @Test
  @DisplayName("given 오늘 이미 등원 when 출결 초안 then ALREADY_RECORDED, 초안을 만들지 않는다")
  void mark_alreadyRecorded() {
    // given
    when(attendance.activeEventOn(3L, 11L, "CHECK_IN", NOW.toLocalDate())).thenReturn(Optional.of(
        new EventView(77L, "CHECK_IN", "등원", NOW.minusHours(1), null, "MANUAL", null, null)));

    // when
    Map<String, Object> out = mark("CHECK_IN");

    // then
    assertThat(out.get("status")).isEqualTo("ALREADY_RECORDED");
    assertThat(out.get("eventId")).isEqualTo(77L);
    assertThat(store).isEmpty();
  }

  @Test
  @DisplayName("given 잘못된 구분·재원생 아님 when 출결 초안 then 안내와 함께 거절")
  void mark_rejectsInvalid() {
    // given & when & then
    assertThatThrownBy(() -> mark("SLEEP")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.requestAttendance(ADMIN, "MCP", null,
        new CoordinatorService.AttendanceRequest(REQ, null, 999L, null, null, null), ""))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("재원");
  }

  @Test
  @DisplayName("given 승인 대기 초안 when jobId 없이 상태 조회 then 가린 보기·planHash로 대기 목록을 준다")
  void pendingDrafts_listsReviewRequiredWithoutJobId() {
    // given: 대화의 「승인 기다리는 초안 보여 줘」(2026-12-13 실사용: 도구가 없어 외부 비서 위임 카드가 뜸)
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    String jobId = (String) mark(null).get("jobId");
    when(jobs.findTop20ByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtAsc(eq(1L), eq(CoordJob.REVIEW_REQUIRED), any()))
        .thenReturn(List.of(store.get(jobId)));

    // when
    Map<String, Object> out = service.pendingDrafts(ADMIN, "https://f2r.test");

    // then
    assertThat(out.get("count")).isEqualTo(1);
    assertThat(out.toString()).contains(jobId, store.get(jobId).getPlanHash(), "review_required").doesNotContain("김민수");
    verify(jobs).findTop20ByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtAsc(1L, CoordJob.REVIEW_REQUIRED, NOW);
  }

  @Test
  @DisplayName("given 원장(TUTOR)의 초안 when 승인 화면 목록 then 연결된 학원 초안만 보이고 연결 안 된 학원 초안은 빠진다")
  void list_tutorSeesOnlyOwnAllowedDrafts() {
    // given: 코디 앱 원장 계정이 AI가 준 승인 링크를 열 때(2026-12-19 실사용 403)
    allowPilot();
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    String jobId = (String) mark(null).get("jobId");
    when(jobs.findTop50ByUserIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(store.get(jobId)));

    // when
    List<Map<String, Object>> shown = service.list(PILOT, "");
    when(access.requireAllowedBusiness(PILOT, 3L)).thenThrow(new AccessDeniedException("연결되지 않은 사업체입니다."));
    List<Map<String, Object>> hidden = service.list(PILOT, "");

    // then
    assertThat(shown).hasSize(1);
    assertThat(shown.getFirst().toString()).contains(jobId);
    assertThat(hidden).isEmpty();
  }

  @Test
  @DisplayName("given 초안 when 같은 planHash로 승인 then 기록·재확인 후 completed")
  void approve_records() {
    // given
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    String jobId = (String) mark(null).get("jobId");
    String hash = store.get(jobId).getPlanHash();
    var saved = new EventView(90L, "CHECK_IN", "등원", NOW, "AI", "MANUAL", null, null);
    when(attendance.record(eq(3L), any())).thenReturn(saved);
    when(attendance.studentHistory(3L, 11L)).thenReturn(List.of(saved));

    // when
    Map<String, Object> out = service.approve(ADMIN, jobId, hash, "");

    // then
    assertThat(out.get("status")).isEqualTo("completed");
    assertThat(out.toString()).contains("\"eventId\":90");
    verify(attendance).record(eq(3L), eq(new EasyAttendanceService.RecordForm(null, 11L, "CHECK_IN", "2026-11-19T16:05",
        "AI 코디네이터 요청 · 승인 owner")));
  }

  @Test
  @DisplayName("given 초안 when 다른 planHash·두 번째 승인 then 409용 IllegalState, 기록하지 않는다")
  void approve_rejectsStaleOrRepeated() {
    // given
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    String jobId = (String) mark(null).get("jobId");

    // when & then
    assertThatThrownBy(() -> service.approve(ADMIN, jobId, "deadbeef", "")).isInstanceOf(IllegalStateException.class);
    service.reject(ADMIN, jobId, "");
    assertThatThrownBy(() -> service.approve(ADMIN, jobId, store.get(jobId).getPlanHash(), ""))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("이미 처리");
    verify(attendance, never()).record(anyLong(), any());
  }

  @Test
  @DisplayName("given 승인 사이에 같은 기록이 생김 when 승인 then failed, 다시 기록하지 않는다")
  void approve_duplicateAtApproval() {
    // given
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    String jobId = (String) mark(null).get("jobId");
    when(attendance.alreadyRecordedForApproval(anyLong(), anyLong(), anyString(), any())).thenReturn(true);

    // when
    Map<String, Object> out = service.approve(ADMIN, jobId, store.get(jobId).getPlanHash(), "");

    // then
    assertThat(out.get("status")).isEqualTo("failed");
    verify(attendance, never()).record(anyLong(), any());
  }

  @Test
  @DisplayName("given 30분 지난 초안 when 승인 then expired, 기록하지 않는다")
  void approve_expired() {
    // given
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    String jobId = (String) mark(null).get("jobId");
    var later = new CoordinatorService(jobs, events, attendance, access, identities, clock(NOW.plusMinutes(31)));

    // when & then
    assertThatThrownBy(() -> later.approve(ADMIN, jobId, store.get(jobId).getPlanHash(), ""))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("30분");
    assertThat(store.get(jobId).getStatus()).isEqualTo("expired");
    verify(attendance, never()).record(anyLong(), any());
  }

  @Test
  @DisplayName("given 다른 관리자의 초안 when 조회·승인 then 거절")
  void own_onlyOwner() {
    // given
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    String jobId = (String) mark(null).get("jobId");
    var other = new AuthenticatedPrincipal(9L, "other", "ADMIN");

    // when & then
    assertThatThrownBy(() -> service.get(other, jobId, "", true)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.approve(other, jobId, "x", "")).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @DisplayName("given 초안 when 사람용·AI용 조회 then 실명·학교는 사람용에만, planHash는 확인 대기 중이면 둘 다(대화창 확인용)")
  void view_humanVsAi() {
    // given
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    String jobId = (String) mark(null).get("jobId");

    // when
    Map<String, Object> human = service.get(ADMIN, jobId, "", true);
    Map<String, Object> ai = service.get(ADMIN, jobId, "", false);

    // then
    assertThat(human.toString()).contains("김민수", "가짜중", "planHash");
    assertThat(ai.toString()).doesNotContain("김민수", "가짜중").contains("f2r_confirm");
    assertThat(ai.get("planHash")).isEqualTo(store.get(jobId).getPlanHash());
  }

  /** 초안을 만들고 대화창 확인으로 기록까지 끝낸 jobId. */
  String confirmedJob(CoordinatorService svc) {
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    Map<String, Object> draft = mark(null);
    var saved = new EventView(90L, "CHECK_IN", "등원", NOW, "AI", "MANUAL", null, null);
    when(attendance.record(eq(3L), any())).thenReturn(saved);
    when(attendance.studentHistory(3L, 11L)).thenReturn(List.of(saved));
    svc.confirmFromChat(ADMIN, (String) draft.get("jobId"), (String) draft.get("planHash"), "");
    return (String) draft.get("jobId");
  }

  @Test
  void givenAttendanceDraft_whenConfirmed_thenEveryEventIdentifiesTheMaskedTarget() {
    // given
    var captured = org.mockito.ArgumentCaptor.forClass(CoordJobEvent.class);
    // when
    confirmedJob(service);
    // then
    verify(events, org.mockito.Mockito.times(3)).save(captured.capture());
    assertThat(captured.getAllValues()).allSatisfy(event -> assertThat(event.getMessage())
        .contains("\"businessId\":3", "\"studentId\":11", "\"displayName\":\"김○수\"", "\"grade\":2")
        .doesNotContain("김민수", "가짜중"));
    assertThat(captured.getAllValues().getLast().getMessage()).contains("\"eventId\":90");
  }

  @Test
  @DisplayName("given 초안 when 대화창 확인(mark가 준 planHash) then 기록·completed, AI 응답엔 가린 이름과 취소 안내")
  void confirmFromChat_records() {
    // given
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    Map<String, Object> draft = mark(null);
    var saved = new EventView(90L, "CHECK_IN", "등원", NOW, "AI", "MANUAL", null, null);
    when(attendance.record(eq(3L), any())).thenReturn(saved);
    when(attendance.studentHistory(3L, 11L)).thenReturn(List.of(saved));

    // when
    Map<String, Object> out = service.confirmFromChat(ADMIN, (String) draft.get("jobId"), (String) draft.get("planHash"), "");

    // then
    assertThat(out.get("status")).isEqualTo("completed");
    assertThat(out.toString()).doesNotContain("김민수", "가짜중").contains("김○수", "f2r_undo");
    assertThat(out).doesNotContainKey("planHash");
    verify(attendance).record(eq(3L), eq(new EasyAttendanceService.RecordForm(null, 11L, "CHECK_IN", "2026-11-19T16:05",
        "AI 코디네이터 요청 · 대화 확인 owner")));
  }

  @Test
  @DisplayName("given 초안 when 틀린 planHash 또는 두 번째 확인 then 거절하고 다시 기록하지 않는다")
  void confirmFromChat_rejectsWrongHashOrRepeat() {
    // given
    String jobId = confirmedJob(service);
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    Map<String, Object> other = service.requestAttendance(ADMIN, "MCP", "grant-1",
        new CoordinatorService.AttendanceRequest("aaaaaaaa-0000-0000-0000-000000000002", null, 11L, "CHECK_OUT", null, null, null, 2, "화목 중2"), "");

    // when & then
    assertThatThrownBy(() -> service.confirmFromChat(ADMIN, jobId, store.get(jobId).getPlanHash(), ""))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> service.confirmFromChat(ADMIN, (String) other.get("jobId"), "0".repeat(64), ""))
        .isInstanceOf(IllegalStateException.class);
    verify(attendance).record(anyLong(), any());
  }

  @Test
  @DisplayName("given 대화창으로 기록 when 10분 안에 취소 then 출결을 취소(superseded)하고 cancelled")
  void undoFromChat_withinWindow() {
    // given
    String jobId = confirmedJob(service);
    var later = new CoordinatorService(jobs, events, attendance, access, identities, clock(NOW.plusMinutes(10)));

    // when
    Map<String, Object> out = later.undoFromChat(ADMIN, jobId, "다른 학생이었음", "");

    // then
    assertThat(out.get("status")).isEqualTo("cancelled");
    verify(attendance).cancel(3L, 90L);
    assertThat(store.get(jobId).getStatus()).isEqualTo(CoordJob.CANCELLED);
  }

  @Test
  @DisplayName("given 대화창으로 기록 when 10분이 지나 취소 또는 이미 취소한 건 then 거절하고 출결을 건드리지 않는다")
  void undoFromChat_rejectsLateOrRepeat() {
    // given
    String jobId = confirmedJob(service);
    var late = new CoordinatorService(jobs, events, attendance, access, identities, clock(NOW.plusMinutes(11)));

    // when & then
    assertThatThrownBy(() -> late.undoFromChat(ADMIN, jobId, null, "")).isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("10분");
    verify(attendance, never()).cancel(anyLong(), anyLong());
    service.undoFromChat(ADMIN, jobId, null, "");
    assertThatThrownBy(() -> service.undoFromChat(ADMIN, jobId, null, "")).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("given 확인 대기 중인 초안 when 취소 then 기록 전이라 거절")
  void undoFromChat_rejectsUnrecorded() {
    // given
    when(attendance.activeEventOn(anyLong(), anyLong(), anyString(), any())).thenReturn(Optional.empty());
    String jobId = (String) mark(null).get("jobId");

    // when & then
    assertThatThrownBy(() -> service.undoFromChat(ADMIN, jobId, null, "")).isInstanceOf(IllegalStateException.class);
    verify(attendance, never()).cancel(anyLong(), anyLong());
  }
  @Test
  @DisplayName("given 반 배정 말 명령 when 초안·대화창 확인·되돌리기 then AI에는 가린 제목만, 실행·되돌리기는 학생·반 작업으로 위임")
  void requestChange_delegatesToStudentActions() {
    // given
    var actions = mock(CoordStudentActions.class);
    when(actions.areas()).thenReturn(java.util.Set.of("STUDENT", "CLASS"));
    when(actions.kinds()).thenReturn(CoordStudentActions.KINDS);
    var svc = new CoordinatorService(jobs, events, attendance, access, identities, List.of(actions), clock(NOW));
    var args = tools.jackson.databind.json.JsonMapper.builder().build().createObjectNode().put("classId", 5).put("studentId", 11);
    when(actions.prepare(eq("CLASS"), eq(3L), eq("ASSIGN"), any())).thenReturn(new CoordActions.Draft(
        CoordStudentActions.CLASS_ASSIGN, Map.of("classId", 5, "studentId", 11), "김민수 → 화목 중2 반 배정", "김○수 → 화목 중2 반 배정"));
    when(actions.execute(eq(CoordStudentActions.CLASS_ASSIGN), any())).thenReturn(Map.of("label", "반 배정"));

    // when
    Map<String, Object> draft = svc.requestChange(ADMIN, "MCP", "g", "CLASS", REQ, null, "ASSIGN", args, "");
    Map<String, Object> done = svc.confirmFromChat(ADMIN, (String) draft.get("jobId"), (String) draft.get("planHash"), "");
    Map<String, Object> undone = svc.undoFromChat(ADMIN, (String) draft.get("jobId"), null, "");

    // then
    assertThat(draft.get("status")).isEqualTo("review_required");
    assertThat(draft.toString()).contains("김○수 → 화목 중2 반 배정", "f2r_confirm").doesNotContain("김민수");
    assertThat(done.get("status")).isEqualTo("completed");
    assertThat(undone.get("status")).isEqualTo("cancelled");
    verify(actions).undo(eq(CoordStudentActions.CLASS_ASSIGN), any(), any());
    assertThat(store.get(draft.get("jobId")).getKind()).isEqualTo(CoordStudentActions.CLASS_ASSIGN);
  }

  /* ---------------- 약점 정리(원장 허용)·채점 기록 정리 ---------------- */

  private CoordRecordActions recordActions;
  private CoordGradingCleanup cleanupActions;

  private void withRecordAndCleanupActions() {
    recordActions = mock(CoordRecordActions.class);
    when(recordActions.areas()).thenReturn(java.util.Set.of("RECORD"));
    when(recordActions.kinds()).thenReturn(java.util.Set.of(CoordRecordActions.GRADING_RECORD));
    cleanupActions = mock(CoordGradingCleanup.class);
    when(cleanupActions.areas()).thenReturn(java.util.Set.of(CoordGradingCleanup.KIND));
    when(cleanupActions.kinds()).thenReturn(java.util.Set.of(CoordGradingCleanup.KIND));
    service = new CoordinatorService(jobs, events, attendance, access, identities, List.of(recordActions, cleanupActions),
        clock(NOW));
  }

  private static tools.jackson.databind.JsonNode weaknessArgs(long studentId) {
    return tools.jackson.databind.json.JsonMapper.builder().build().valueToTree(Map.of("studentId", studentId,
        "summary", "관계대명사 약함", "topics", List.of(Map.of("topic", "관계대명사", "level", "HIGH", "evidence", "12/1 3번"))));
  }

  @Test
  @DisplayName("given 원장(TUTOR) 자기 학원 학생 when 약점 정리 저장 then 저장하고 기록을 남긴다")
  void weaknessSave_ownerOwnStudent() {
    // given
    withRecordAndCleanupActions();
    allowPilot();
    var args = weaknessArgs(11L);
    when(recordActions.saveWeakness(3L, args)).thenReturn(Map.of("studentId", 11L, "displayName", "김○수",
        "studentGrade", 2, "saved", true, "noteId", 70L, "bookPath", "/easy/records?studentId=11"));

    // when
    var result = service.weaknessSave(PILOT, 3L, args, "https://f2r.test");

    // then
    assertThat(result).containsEntry("saved", true).containsEntry("bookUrl", "https://f2r.test/easy/records?studentId=11");
    verify(identities).requireLinkedStudent(3L, 11L);
    verify(jobs).save(org.mockito.ArgumentMatchers.argThat(j -> "WEAKNESS_SAVE".equals(j.getKind())));
  }

  @Test
  @DisplayName("given 원장(TUTOR) when 다른 학원 학생·다른 학원으로 약점 정리 저장 then 거절하고 쓰지 않는다")
  void weaknessSave_ownerOtherAcademyRefused() {
    // given
    withRecordAndCleanupActions();
    allowPilot();
    when(identities.requireLinkedStudent(3L, 99L)).thenThrow(new IllegalArgumentException("이 사업체에서 대상 학생을 찾을 수 없습니다."));
    org.mockito.Mockito.doThrow(new AccessDeniedException("다른 학원")).when(access).requireAllowedBusiness(PILOT, 9L);

    // when & then
    assertThatThrownBy(() -> service.weaknessSave(PILOT, 3L, weaknessArgs(99L), ""))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.weaknessSave(PILOT, 9L, weaknessArgs(11L), ""))
        .isInstanceOf(AccessDeniedException.class);
    verify(recordActions, never()).saveWeakness(any(), any());
    verify(jobs, never()).save(any());
  }

  @Test
  @DisplayName("given 관리자 when 그 학원 학생이 아닌 학생의 약점 정리 then 거절한다")
  void weaknessSave_adminOtherAcademyStudentRefused() {
    // given
    withRecordAndCleanupActions();
    identities = mock(CoordStudentIdentity.class);
    org.springframework.test.util.ReflectionTestUtils.setField(service, "identities", identities);
    when(identities.describe(3L, 99L)).thenThrow(new IllegalArgumentException("이 사업체에서 대상 학생을 찾을 수 없습니다."));

    // when & then
    assertThatThrownBy(() -> service.weaknessSave(ADMIN, 3L, weaknessArgs(99L), ""))
        .isInstanceOf(IllegalArgumentException.class);
    verify(recordActions, never()).saveWeakness(any(), any());
  }

  @Test
  @DisplayName("given 원장(TUTOR) when 채점 기록 정리 초안 → 대화 확인 then 학생 선택 없이 학원 단위로 실행하고 약점 다시 정리할 학생 수를 알린다")
  void gradingCleanup_ownerDraftThenConfirm() {
    // given
    withRecordAndCleanupActions();
    allowPilot();
    Map<String, Object> counts = Map.of("timeoutRows", 1L, "notTakenRows", 0L, "keylessRows", 2L, "keylessItems", 3,
        "gradingRows", 2, "examResultRows", 1, "studentsAffected", 2, "weaknessToRegenerate", 1L);
    var draft = new CoordActions.Draft(CoordGradingCleanup.KIND,
        Map.of("counts", counts, "gradingIds", List.of(1L, 2L), "resultGradingIds", List.of(2L)), "정리 요약", "정리 요약");
    when(cleanupActions.prepare(CoordGradingCleanup.KIND, 3L, null, null)).thenReturn(draft);
    when(cleanupActions.execute(eq(CoordGradingCleanup.KIND), any())).thenReturn(Map.of("label", "디지털 모의고사 채점 기록 정리",
        "batchId", "b-1", "counts", counts, "weaknessStudentIds", List.of(11L)));

    // when
    var view = service.requestGradingCleanup(PILOT, "grant", REQ, 3L, "");
    @SuppressWarnings("unchecked") var summary = (Map<String, Object>) view.get("summary");
    var done = service.confirmFromChat(PILOT, (String) view.get("jobId"), (String) view.get("planHash"), "");

    // then
    assertThat(summary.get("title")).isEqualTo("정리 요약");
    assertThat(summary.get("counts").toString()).contains("timeoutRows");
    assertThat(done.get("status")).isEqualTo(CoordJob.COMPLETED);
    assertThat((String) done.get("message")).contains("백업", "약점 정리를 다시 할 학생 1명");
    verify(cleanupActions).execute(eq(CoordGradingCleanup.KIND), any());
    verify(identities, never()).requireLinkedStudent(anyLong(), anyLong());
  }

  @Test
  @DisplayName("given 확인한 채점 기록 정리 when 관리자가 10분 안 되돌리기 then 돌린 수와 선생님이 고쳐 건너뛴 수를 알린다")
  void gradingCleanup_undoReportsSkippedRows() {
    // given
    withRecordAndCleanupActions();
    var draft = new CoordActions.Draft(CoordGradingCleanup.KIND,
        Map.of("counts", Map.of("gradingRows", 2), "gradingIds", List.of(1L, 2L), "resultGradingIds", List.of()), "정리", "정리");
    when(cleanupActions.prepare(CoordGradingCleanup.KIND, 3L, null, null)).thenReturn(draft);
    when(cleanupActions.execute(eq(CoordGradingCleanup.KIND), any())).thenReturn(Map.of("label", "정리",
        "batchId", "b-1", "counts", Map.of(), "weaknessStudentIds", List.of()));
    when(cleanupActions.undoCounted(any(), any())).thenReturn(Map.of("restored", 1, "skippedChanged", 1, "skippedOldBackup", 0));
    var view = service.requestGradingCleanup(ADMIN, "grant", REQ, 3L, "");
    service.confirmFromChat(ADMIN, (String) view.get("jobId"), (String) view.get("planHash"), "");

    // when
    var undone = service.undoFromChat(ADMIN, (String) view.get("jobId"), null, "");

    // then
    assertThat(undone.get("status")).isEqualTo("cancelled");
    assertThat((String) undone.get("message")).contains("1건을 정리 전 값으로", "선생님이 고친 기록 1건은 덮어쓰지 않고")
        .doesNotContain("예전 백업");
    assertThat(undone.get("undoCounts")).isEqualTo(Map.of("restored", 1, "skippedChanged", 1, "skippedOldBackup", 0));
    verify(cleanupActions, never()).undo(any(), any(), any());
  }

  @Test
  @DisplayName("given 되돌리기 건수 when 문구 then 건너뛴 것이 없으면 돌린 수만, 예전 백업은 따로 알린다")
  void gradingCleanupUndoMessage() {
    // given
    Map<String, Integer> clean = Map.of("restored", 3, "skippedChanged", 0, "skippedOldBackup", 0);
    Map<String, Integer> old = Map.of("restored", 0, "skippedChanged", 0, "skippedOldBackup", 2);

    // when
    String a = CoordinatorService.gradingCleanupUndoMessage(clean);
    String b = CoordinatorService.gradingCleanupUndoMessage(old);

    // then
    assertThat(a).isEqualTo("채점 기록 3건을 정리 전 값으로 되돌렸습니다.");
    assertThat(b).contains("0건을", "예전 백업 2건은 안전한지 확인할 수 없어 되돌리지 않았습니다.").doesNotContain("선생님");
  }

  @Test
  @DisplayName("given 정리할 기록 없음 when 채점 기록 정리 초안 then 초안을 만들지 않고 NOTHING_TO_CLEAN")
  void gradingCleanup_nothingToClean() {
    // given
    withRecordAndCleanupActions();
    var draft = new CoordActions.Draft(CoordGradingCleanup.KIND,
        Map.of("counts", Map.of("gradingRows", 0), "gradingIds", List.of(), "resultGradingIds", List.of()), "0건", "0건");
    when(cleanupActions.prepare(CoordGradingCleanup.KIND, 3L, null, null)).thenReturn(draft);
    when(cleanupActions.nothingToClean(draft)).thenReturn(true);

    // when
    var out = service.requestGradingCleanup(ADMIN, "grant", REQ, 3L, "");

    // then
    assertThat(out).containsEntry("status", "NOTHING_TO_CLEAN");
    verify(jobs, never()).save(any());
  }

  @Test
  void givenNoBusinessId_whenOwnerAsksForOneStudentMonthlyBillDraft_thenUsesTheOnlyBusinessInsteadOfFailing() {
    // given: businessId is optional in f2r_tuition_bill_month. The owner has one business (3).
    CoordMonthlyBilling billing = mock(CoordMonthlyBilling.class);
    org.springframework.test.util.ReflectionTestUtils.setField(service, "billing", billing);
    var args = tools.jackson.databind.json.JsonMapper.builder().build().createObjectNode()
        .put("requestId", REQ).put("month", "2026-12").put("studentId", 11);
    when(billing.draft(3L, args)).thenReturn(new CoordActions.Draft(CoordMonthlyBilling.BILL,
        Map.of("month", "2026-12", "studentId", 11L, "needsBankAccount", false), "가○수 · 12월", "가○수 · 12월"));

    // when
    var out = service.requestBilling(ADMIN, "grant-1", CoordMonthlyBilling.BILL, null, args, "https://f2r.test");
    var replay = service.requestBilling(ADMIN, "grant-1", CoordMonthlyBilling.BILL, null, args, "https://f2r.test");

    // then: a draft for business 3, and the same requestId returns the same draft
    assertThat(out).containsEntry("status", CoordJob.REVIEW_REQUIRED).containsKey("jobId");
    assertThat(store.get((String) out.get("jobId")).getBusinessId()).isEqualTo(3L);
    assertThat(replay.get("jobId")).isEqualTo(out.get("jobId"));
    verify(billing).draft(3L, args);
    verify(billing, never()).businessForMatch(anyLong());
  }

  @Test
  void givenNoBusinessId_whenOwnerChecksDeposits_thenUsesTheOnlyBusinessInsteadOfFailing() {
    // given
    CoordMonthlyBilling billing = mock(CoordMonthlyBilling.class);
    org.springframework.test.util.ReflectionTestUtils.setField(service, "billing", billing);
    var args = tools.jackson.databind.json.JsonMapper.builder().build().createObjectNode()
        .put("requestId", REQ).put("month", "2026-12");
    when(billing.check(3L, java.time.YearMonth.of(2026, 12))).thenReturn(Map.of("label", "자동 기록 0건 · 확인 필요 0건 · 미납 0명"));

    // when
    var out = service.requestBilling(ADMIN, "grant-1", CoordMonthlyBilling.CHECK, null, args, "https://f2r.test");

    // then
    assertThat(out).containsEntry("status", CoordJob.COMPLETED);
    verify(billing).check(3L, java.time.YearMonth.of(2026, 12));
  }

  /** 예비고1 재원생 앱 시험 배정 초안(학생 2명, 안내 링크 없음). 남의 글을 읽은 연결이 만든 초안과 같은 모양이다. */
  private Map<String, Object> preHighDraft(CoordinatorService svc,
      f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService exams,
      f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments assignments) {
    org.springframework.test.util.ReflectionTestUtils.setField(svc, "studentExamAdmin", exams);
    org.springframework.test.util.ReflectionTestUtils.setField(svc, "examAssignments", assignments);
    when(exams.preHighOption("PREHIGH-P1-R01")).thenReturn(Optional.of(
        new f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService.ExamOption(
            "PREHIGH-P1-R01", "예비고1 모의고사 1부", 20, "PREHIGH", "예비고1")));
    when(assignments.appTarget(any(), any())).thenReturn(
        new f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments.AppTarget(
            "예비고1 반", List.of(11L, 12L), List.of("김○수", "김○수")));
    var request = new f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments.Request(
        3L, "PREHIGH-P1-R01", 5L, null, null, null, null);
    return svc.requestExamAssignment(ADMIN, "grant-1", REQ, request, false, "https://f2r.test");
  }

  @Test
  void givenExamAssignmentDraft_whenOwnerPressesApproveOnApprovalsPage_thenAssignsWithoutChatConsent() {
    // given: 원장이 로그인한 승인 화면(/admin/coord/approvals)의 [승인하고 기록]
    var exams = mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService.class);
    var assignments = mock(f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments.class);
    String jobId = (String) preHighDraft(service, exams, assignments).get("jobId");

    // when
    Map<String, Object> out = service.approve(ADMIN, jobId, store.get(jobId).getPlanHash(), "");

    // then
    assertThat(out.get("status")).isEqualTo(CoordJob.COMPLETED);
    assertThat(out.toString()).contains("재원생 앱 시험 배정 완료", "/easy/student-app");
    verify(exams).assign(3L, 11L, "PREHIGH-P1-R01", 1L);
    verify(exams).assign(3L, 12L, "PREHIGH-P1-R01", 1L);
  }

  @Test
  void givenStudyPackDraft_whenApproved_thenShowsPaperOnlyNumbersFirstAndMakesTheExamOnlyAfterConsent() {
    // given: 앱으로 갈 1문항과 종이로 풀 1문항이 있는 자료
    var exams = mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService.class);
    var assignments = mock(f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments.class);
    var packs = mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudyPackAppExams.class);
    var accounts = mock(CodiProductionUsage.class);
    for (var field : Map.of("studentExamAdmin", exams, "examAssignments", assignments, "studyPackExams", packs, "academyAccounts", accounts)
        .entrySet()) org.springframework.test.util.ReflectionTestUtils.setField(service, field.getKey(), field.getValue());
    when(accounts.account(ADMIN)).thenReturn(new CodiProductionUsage.Account(8L, 3L));
    when(packs.draft(3L, 8L, "pack-1", 20)).thenReturn(
        new f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudyPackAppExams.Draft("pack-1", "PACK-pack-1",
            "3과 예상문제", "영어", 1, 20, List.of(new f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service
                .StudyPackAppExams.PaperOnly("서답 1", "서답형")), true));
    when(assignments.appTarget(any(), any())).thenReturn(
        new f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments.AppTarget(
            "중3 반", List.of(11L), List.of("김○수")));
    when(packs.ensure(3L, "PACK-pack-1", 20)).thenReturn(Optional.of(
        mock(f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam.class)));
    var request = new f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments.Request(
        3L, null, 5L, null, null, null, null);
    // when
    var draft = service.requestStudyPackAssignment(ADMIN, "grant-1", REQ, "pack-1", 20, request, false, "https://f2r.test");
    // then
    assertThat(draft.toString()).contains("앱 1문항", "제한 시간 20분", "종이로 풀기 1문항(서답 1)", "한 문항 1점", "timeLimitMinutes=20");
    verify(packs, never()).ensure(anyLong(), anyString(), any());
    // when
    String jobId = (String) draft.get("jobId");
    var out = service.approve(ADMIN, jobId, store.get(jobId).getPlanHash(), "");
    // then
    assertThat(out.get("status")).isEqualTo(CoordJob.COMPLETED);
    var order = org.mockito.Mockito.inOrder(packs, exams);
    order.verify(packs).ensure(3L, "PACK-pack-1", 20);
    order.verify(exams).assign(3L, 11L, "PACK-pack-1", 1L);
  }

  @Test
  void givenStudentInviteDraft_whenOwnerPressesApproveOnApprovalsPage_thenCreatesInviteCard() {
    // given
    var invites = mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites.class);
    org.springframework.test.util.ReflectionTestUtils.setField(service, "studentInvites", invites);
    var mode = f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites.Mode.MISSING_ONLY;
    var counts = new f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites.Counts(2, 2, 0);
    var draft = new f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites.Draft(
        3L, 5L, List.of(11L, 12L), mode, counts);
    when(invites.prepare(ADMIN, 3L, 5L, null, mode)).thenReturn(draft);
    when(invites.confirm(eq(ADMIN), any())).thenReturn(
        new f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites.Receipt(
            "/dashboard/student-invites/b1", 2, 0, "2026-11-26T16:05"));
    String jobId = (String) service.requestStudentInvite(ADMIN, "grant-1", REQ, 3L, 5L, null, mode, "https://f2r.test").get("jobId");

    // when
    Map<String, Object> out = service.approve(ADMIN, jobId, store.get(jobId).getPlanHash(), "");

    // then
    assertThat(out.get("status")).isEqualTo(CoordJob.COMPLETED);
    assertThat(out.toString()).contains("/dashboard/student-invites/b1");
    verify(invites).confirm(eq(ADMIN), any());
  }

  @Test
  void givenExamAssignmentDraft_whenAnotherBusinessOwnerApproves_thenDeniedAndNothingAssigned() {
    // given
    var exams = mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService.class);
    var assignments = mock(f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments.class);
    String jobId = (String) preHighDraft(service, exams, assignments).get("jobId");
    var other = new AuthenticatedPrincipal(9L, "other", "ADMIN");

    // when & then
    assertThatThrownBy(() -> service.approve(other, jobId, store.get(jobId).getPlanHash(), ""))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(store.get(jobId).getStatus()).isEqualTo(CoordJob.REVIEW_REQUIRED);
    verify(exams, never()).assign(anyLong(), anyLong(), anyString(), anyLong());
  }

  @Test
  void givenExamAssignmentDraft_whenApprovedWithStaleHashOrAfter30Minutes_thenRefusedAndNothingAssigned() {
    // given
    var exams = mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService.class);
    var assignments = mock(f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments.class);
    String jobId = (String) preHighDraft(service, exams, assignments).get("jobId");
    var later = new CoordinatorService(jobs, events, attendance, access, identities, clock(NOW.plusMinutes(31)));

    // when & then
    assertThatThrownBy(() -> service.approve(ADMIN, jobId, "deadbeef", ""))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("최신");
    assertThatThrownBy(() -> later.approve(ADMIN, jobId, store.get(jobId).getPlanHash(), ""))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("30분");
    assertThat(store.get(jobId).getStatus()).isEqualTo(CoordJob.EXPIRED);
    verify(exams, never()).assign(anyLong(), anyLong(), anyString(), anyLong());
  }

  @Test
  void givenActors_whenOwnerDecisionChecked_thenOnlyChatConsentAndApprovalsPageButtonCount() {
    // given & when & then
    assertThat(CoordinatorService.ownerDecision("CHAT")).isTrue();
    assertThat(CoordinatorService.ownerDecision("USER")).isTrue();
    assertThat(CoordinatorService.ownerDecision("DASHBOARD")).isFalse();
    assertThat(CoordinatorService.ownerDecision(null)).isFalse();
  }
}
