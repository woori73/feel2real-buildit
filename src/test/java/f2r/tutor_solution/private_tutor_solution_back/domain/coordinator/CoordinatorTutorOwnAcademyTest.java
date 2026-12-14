package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.ClassView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.MemberView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyStudentService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 원장 결정(2026-12-14): 원장(TUTOR)은 코디로 자기 학원 전체(반·학생 정보·학생부)를 관리한다. 학원 간 분리는 절대다.
 * 학원 A(사업체 3)의 원장은 학원 B(사업체 9)의 반·학생·기록을 어떤 인자로도 읽거나 바꿀 수 없다.
 * 학원은 언제나 로그인한 원장(principal)에서 정해지고, businessId 인자는 자기 학원 사업체 중 고르는 선택자일 뿐이다.
 */
@DisplayName("원장(TUTOR) 자기 학원 관리 — 반·학생 정보·학생부 열기와 학원 간 분리")
class CoordinatorTutorOwnAcademyTest {

  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);
  static final String REQ = "4c1d2e3f-0a1b-4c2d-9e8f-7a6b5c4d3e2f";
  static final long OWN = 3L;     // 학원 A의 사업체
  static final long OTHER = 9L;   // 학원 B의 사업체
  static final AuthenticatedPrincipal OWNER_A = new AuthenticatedPrincipal(8L, "owner-a", "TUTOR");
  static final JsonMapper JSON = JsonMapper.builder().build();

  CoordJobRepository jobs;
  CoordJobEventRepository events;
  EasyAttendanceService attendance;
  EasyTutorAccessService access;
  CoordStudentIdentity identities;
  EasyStudentRepository students;
  EasyStudentService studentService;
  CoordActions records;
  Map<String, CoordJob> store;
  CoordinatorService service;

  @BeforeEach
  void setUp() {
    jobs = mock(CoordJobRepository.class);
    events = mock(CoordJobEventRepository.class);
    attendance = mock(EasyAttendanceService.class);
    access = mock(EasyTutorAccessService.class);
    identities = mock(CoordStudentIdentity.class);
    students = mock(EasyStudentRepository.class);
    studentService = mock(EasyStudentService.class);
    records = mock(CoordActions.class);
    store = new HashMap<>();
    when(jobs.save(any())).thenAnswer(inv -> { CoordJob j = inv.getArgument(0); store.put(j.getJobId(), j); return j; });
    when(jobs.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(store.get(inv.<String>getArgument(0))));
    when(jobs.findByUserIdAndRequestId(anyLong(), anyString())).thenAnswer(inv -> store.values().stream()
        .filter(j -> j.getUserId().equals(inv.getArgument(0)) && j.getRequestId().equals(inv.getArgument(1))).findFirst());

    // 학원 A 원장에게는 사업체 3만 보이고, 사업체 9(학원 B)는 연결되지 않은 사업체다.
    when(access.allowedBusinesses(OWNER_A)).thenReturn(List.of(new EasyBusinessResponse(OWN, "ACADEMY", "가짜학원A")));
    doThrow(new AccessDeniedException("연결되지 않은 사업체입니다.")).when(access).requireAllowedBusiness(OWNER_A, OTHER);

    // 학원 A의 반 5·6, 학원 B의 반 99
    when(attendance.listClasses(OWN, false)).thenReturn(List.of(
        new ClassView(5L, "화목 중2", "박", null, List.of("TUE", "THU"), "16:00", "18:00", null, 10, "ACTIVE", 1),
        new ClassView(6L, "월수 중2", "박", null, List.of("MON", "WED"), null, null, null, null, "ACTIVE", 0)));
    when(attendance.listClasses(OTHER, false)).thenReturn(List.of(
        new ClassView(99L, "B학원 반", "이", null, List.of(), null, null, null, null, "ACTIVE", 4)));
    when(attendance.members(OWN, 5L)).thenReturn(List.of(new MemberView(11L, "김민수", "가짜중", 2, "ENROLLED", null)));
    when(attendance.members(OWN, 99L)).thenThrow(new IllegalArgumentException("다른 사업체의 반입니다."));

    // 학생 11 = 학원 A 학생, 학생 77 = 학원 B 학생, 학생 12 = 두 학원 모두에 기록이 있는 학생(공유 학생 원부)
    student(11L, "김민수");
    student(77L, "박비원");
    student(12L, "최공유");
    when(identities.requireLinkedStudent(OWN, 11L)).thenReturn(candidate(11L));
    when(identities.requireLinkedStudent(OWN, 12L)).thenReturn(candidate(12L));
    when(identities.requireLinkedStudent(OWN, 77L)).thenThrow(new IllegalArgumentException("이 사업체에서 대상 학생을 찾을 수 없습니다."));
    when(identities.requireCurrentSelection(eq(OWN), eq(11L), anyString(), eq(true))).thenReturn(candidate(11L));
    when(identities.requireCurrentSelection(eq(OWN), eq(12L), anyString(), eq(true))).thenReturn(candidate(12L));
    doThrow(new AccessDeniedException("다른 학원에도 기록이 있는 학생입니다."))
        .when(identities).requireOwnedOnly(eq(12L), any());

    when(records.areas()).thenReturn(java.util.Set.of("RECORD"));
    when(records.kinds()).thenReturn(java.util.Set.of(CoordRecordActions.LESSON_RECORD, CoordRecordActions.GRADING_RECORD));

    var studentActions = new CoordStudentActions(students, studentService, attendance);
    service = new CoordinatorService(jobs, events, attendance, access, identities, List.of(studentActions, records),
        CoordinatorServiceTest.clock(NOW));
    ReflectionTestUtils.setField(service, "tutorPolicy", new CoordinatorMcpPolicy(""));
  }

  private void student(long id, String name) {
    EasyStudent s = EasyStudent.builder().name(name).school("가짜중").grade((byte) 2)
        .status(EasyStudentStatus.ENROLLED).build();
    ReflectionTestUtils.setField(s, "studentId", id);
    when(students.findById(id)).thenReturn(Optional.of(s));
  }

  private static CoordStudentIdentity.Candidate candidate(long id) {
    return new CoordStudentIdentity.Candidate(id, "김○수", 2, List.of("화목 중2"), "ref-" + id);
  }

  private static ObjectNode args() {
    return JSON.createObjectNode();
  }

  private Map<String, Object> confirm(Map<String, Object> draft) {
    return service.confirmFromChat(OWNER_A, (String) draft.get("jobId"), (String) draft.get("planHash"), "");
  }

  /* ---------------- 반 목록 ---------------- */

  @Test
  @DisplayName("given 학원 A 원장 when 반 목록(사업체 생략) then 자기 학원 반만 보이고 학원 B 반은 없다")
  void givenOwnerA_whenListingClasses_thenOnlyOwnAcademyClasses() {
    // given / when
    var out = service.classes(OWNER_A, null, null, false);

    // then
    assertThat(out).containsEntry("businessId", OWN);
    assertThat(out.toString()).contains("화목 중2", "월수 중2").doesNotContain("B학원 반");
    verify(attendance, never()).listClasses(eq(OTHER), any(Boolean.class));
  }

  @Test
  @DisplayName("given 학원 A 원장 when 학원 B 사업체·학원 B 반 번호로 반 목록 then 거절하고 B 자료를 읽지 않는다")
  void givenOwnerA_whenListingOtherAcademyBusinessOrClass_thenDenied() {
    // given / when / then
    assertThatThrownBy(() -> service.classes(OWNER_A, OTHER, null, false))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.classes(OWNER_A, null, 99L, false))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("다른 사업체");
    verify(attendance, never()).listClasses(eq(OTHER), any(Boolean.class));
    verify(attendance, never()).members(eq(OTHER), anyLong());
  }

  /* ---------------- 반 바꾸기 ---------------- */

  @Test
  @DisplayName("given 학원 A 원장 when 반 만들기 초안 → 대화 확인 then 학생 선택 없이 자기 학원 사업체에 반을 만든다")
  void givenOwnerA_whenCreatingClass_thenCreatedInOwnBusiness() {
    // given
    when(attendance.createClass(eq(OWN), any())).thenReturn(
        new ClassView(7L, "토 고1", null, null, List.of("SAT"), null, null, null, null, "ACTIVE", 0));
    var draft = service.requestChange(OWNER_A, "MCP", "g", "CLASS", REQ, null, "CREATE",
        args().put("name", "토 고1").set("weekdays", JSON.createArrayNode().add("SAT")), "");

    // when
    var done = confirm(draft);

    // then
    assertThat(draft.get("status")).isEqualTo(CoordJob.REVIEW_REQUIRED);
    assertThat(done.get("status")).isEqualTo(CoordJob.COMPLETED);
    verify(attendance).createClass(eq(OWN), any());
    verify(attendance, never()).createClass(eq(OTHER), any());
  }

  @Test
  @DisplayName("given 학원 A 원장 when 자기 학원 학생을 자기 반으로 이동 초안 → 확인 then 학생 선택을 다시 확인하고 이동한다")
  void givenOwnerA_whenMovingOwnStudent_thenMovedAfterSelectionCheck() {
    // given
    var draft = service.requestChange(OWNER_A, "MCP", "g", "CLASS", REQ, OWN, "MOVE",
        args().put("studentId", 11).put("classId", 5).put("targetClassId", 6), "");

    // when
    var done = confirm(draft);

    // then
    assertThat(done.get("status")).isEqualTo(CoordJob.COMPLETED);
    verify(identities).requireCurrentSelection(OWN, 11L, "ref-11", true);
    verify(attendance).move(OWN, 5L, 11L, 6L);
  }

  @Test
  @DisplayName("given 학원 A 원장 when 학원 B 학생을 자기 반에 배정 then 거절하고 초안을 만들지 않는다")
  void givenOwnerA_whenAssigningOtherAcademyStudent_thenDenied() {
    // given / when / then
    assertThatThrownBy(() -> service.requestChange(OWNER_A, "MCP", "g", "CLASS", REQ, OWN, "ASSIGN",
        args().put("studentId", 77).put("classId", 5), ""))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("대상 학생");
    verify(jobs, never()).save(any());
    verify(attendance, never()).assign(anyLong(), anyLong(), anyLong());
  }

  @Test
  @DisplayName("given 학원 A 원장 when 학원 B 반 번호·학원 B 사업체로 배정 then 거절하고 초안을 만들지 않는다")
  void givenOwnerA_whenAssigningIntoOtherAcademyClassOrBusiness_thenDenied() {
    // given / when / then
    assertThatThrownBy(() -> service.requestChange(OWNER_A, "MCP", "g", "CLASS", REQ, OWN, "ASSIGN",
        args().put("studentId", 11).put("classId", 99), ""))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("운영 중인 반");
    assertThatThrownBy(() -> service.requestChange(OWNER_A, "MCP", "g", "CLASS", REQ, OTHER, "ASSIGN",
        args().put("studentId", 77).put("classId", 99), ""))
        .isInstanceOf(AccessDeniedException.class);
    verify(jobs, never()).save(any());
    verify(attendance, never()).listClasses(eq(OTHER), any(Boolean.class));
  }

  @Test
  @DisplayName("given 학원 A 원장의 반 배정 기록 when 10분 안에 대화창 취소 then 자기 학원 사업체에서 되돌린다")
  void givenOwnerA_whenUndoingAssignment_thenReleasedInOwnBusiness() {
    // given
    var draft = service.requestChange(OWNER_A, "MCP", "g", "CLASS", REQ, OWN, "ASSIGN",
        args().put("studentId", 11).put("classId", 6), "");
    confirm(draft);

    // when
    var undone = service.undoFromChat(OWNER_A, (String) draft.get("jobId"), null, "");

    // then
    assertThat(undone.get("status")).isEqualTo(CoordJob.CANCELLED);
    verify(attendance).assign(OWN, 6L, 11L);
    verify(attendance).release(OWN, 6L, 11L);
  }

  /* ---------------- 학생 정보 수정 ---------------- */

  @Test
  @DisplayName("given 학원 A 원장 when 자기 학원 학생 퇴원·학년 수정 초안 → 확인 then 수정한다")
  void givenOwnerA_whenUpdatingOwnStudent_thenUpdated() {
    // given
    var draft = service.requestChange(OWNER_A, "MCP", "g", "STUDENT", REQ, null, "UPDATE",
        args().put("studentId", 11).put("status", "WITHDRAWN").put("grade", 3), "");

    // when
    var done = confirm(draft);

    // then
    assertThat(done.get("status")).isEqualTo(CoordJob.COMPLETED);
    verify(identities, org.mockito.Mockito.atLeastOnce()).requireOwnedOnly(eq(11L), any());
    verify(studentService).update(eq(11L), any());
  }

  @Test
  @DisplayName("given 학원 A 원장 when 학원 B 학생 정보 수정 then 거절하고 초안을 만들지 않는다")
  void givenOwnerA_whenUpdatingOtherAcademyStudent_thenDenied() {
    // given / when / then
    assertThatThrownBy(() -> service.requestChange(OWNER_A, "MCP", "g", "STUDENT", REQ, OWN, "UPDATE",
        args().put("studentId", 77).put("name", "바꾼이름"), ""))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.requestChange(OWNER_A, "MCP", "g", "STUDENT", REQ, OTHER, "UPDATE",
        args().put("studentId", 77).put("name", "바꾼이름"), ""))
        .isInstanceOf(AccessDeniedException.class);
    verify(jobs, never()).save(any());
    verify(studentService, never()).update(anyLong(), any());
  }

  @Test
  @DisplayName("given 학원 B에도 기록이 있는 공유 학생 when 학원 A 원장이 이름·상태 수정 then 학원 B 화면이 바뀌지 않게 거절한다")
  void givenStudentSharedWithOtherAcademy_whenOwnerAUpdates_thenDenied() {
    // given / when / then
    assertThatThrownBy(() -> service.requestChange(OWNER_A, "MCP", "g", "STUDENT", REQ, OWN, "UPDATE",
        args().put("studentId", 12).put("status", "WITHDRAWN"), ""))
        .isInstanceOf(AccessDeniedException.class).hasMessageContaining("다른 학원");
    verify(jobs, never()).save(any());
    verify(studentService, never()).update(anyLong(), any());
  }

  /* ---------------- 학생부 수업 기록 ---------------- */

  @Test
  @DisplayName("given 학원 A 원장 when 자기 학원 학생 수업 기록(LESSON) 초안 then 만들고, 학원 B 학생이면 거절한다")
  void givenOwnerA_whenLessonRecord_thenOwnAllowedOtherDenied() {
    // given
    when(records.prepare(eq("RECORD"), eq(OWN), eq("LESSON"), any())).thenAnswer(inv -> {
      long sid = inv.<tools.jackson.databind.JsonNode>getArgument(3).path("studentId").asLong();
      return new CoordActions.Draft(CoordRecordActions.LESSON_RECORD,
          Map.of("businessId", OWN, "studentId", sid, "displayName", "김○수", "lessonDate", "2026-12-14"), "수업 기록", "수업 기록");
    });

    // when
    var own = service.requestChange(OWNER_A, "MCP", "g", "RECORD", REQ, OWN, "LESSON",
        args().put("studentId", 11).put("lessonRange", "1단원"), "");

    // then
    assertThat(own.get("status")).isEqualTo(CoordJob.REVIEW_REQUIRED);
    assertThatThrownBy(() -> service.requestChange(OWNER_A, "MCP", "g", "RECORD",
        "5d2e3f40-1b2c-4d3e-8f90-8b7c6d5e4f30", OWN, "LESSON", args().put("studentId", 77).put("lessonRange", "1단원"), ""))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(store).hasSize(1);
  }

  /* ---------------- 남의 초안 ---------------- */

  @Test
  @DisplayName("given 학원 B 원장이 만든 반 초안 when 학원 A 원장이 확인 then 본인 요청이 아니라 거절한다")
  void givenOtherOwnersClassDraft_whenOwnerAConfirms_thenDenied() {
    // given
    var other = new CoordJob("b-job", 99L, OTHER, REQ, CoordStudentActions.CLASS_CREATE, "MCP", "g",
        "{\"businessId\":9,\"name\":\"B반\"}", "hash", NOW, NOW.plusMinutes(30));
    store.put(other.getJobId(), other);

    // when / then
    assertThatThrownBy(() -> service.confirmFromChat(OWNER_A, "b-job", "hash", ""))
        .isInstanceOf(AccessDeniedException.class);
    verify(attendance, never()).createClass(anyLong(), any());
  }
}
