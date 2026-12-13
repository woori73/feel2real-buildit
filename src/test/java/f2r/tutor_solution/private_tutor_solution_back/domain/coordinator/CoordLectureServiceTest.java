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

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@SuppressWarnings("unchecked")
@DisplayName("CoordLectureService — 코디 인강 콘티 수명주기(요청·콘티 저장·버전·현황)")
class CoordLectureServiceTest {

  static final JsonMapper JSON = JsonMapper.builder().build();
  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "admin", "ADMIN");
  static final AuthenticatedPrincipal TUTOR = new AuthenticatedPrincipal(9L, "tutor", "TUTOR");

  final Map<String, CoordJob> store = new LinkedHashMap<>();
  final List<CoordJobEvent> history = new ArrayList<>();
  final Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 2, 10, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
  CoordLectureService service;
  CodiProductionUsage usage;
  CoordJobRepository jobs;
  CoordJobEventRepository events;

  @BeforeEach
  void setUp() {
    jobs = mock(CoordJobRepository.class);
    events = mock(CoordJobEventRepository.class);
    when(jobs.save(any())).thenAnswer(i -> {
      CoordJob j = i.getArgument(0);
      store.put(j.getJobId(), j);
      return j;
    });
    when(jobs.findById(anyString())).thenAnswer(i -> Optional.ofNullable(store.get(i.<String>getArgument(0))));
    when(jobs.findLockedByJobIdAndKind(anyString(), eq(CoordLectureService.KIND)))
        .thenAnswer(i -> Optional.ofNullable(store.get(i.<String>getArgument(0))));
    when(jobs.findByUserIdAndRequestId(anyLong(), anyString())).thenAnswer(i -> store.values().stream()
        .filter(j -> j.getUserId().equals(i.<Long>getArgument(0)) && j.getRequestId().equals(i.getArgument(1)))
        .findFirst());
    when(events.save(any())).thenAnswer(i -> {
      history.add(i.getArgument(0));
      return i.getArgument(0);
    });
    when(events.findAllByJobIdOrderByAtAscEventIdAsc(anyString())).thenAnswer(i -> history.stream()
        .filter(e -> e.getJobId().equals(i.getArgument(0))).toList());
    usage = mock(CodiProductionUsage.class);
    when(usage.account(ADMIN)).thenReturn(new CodiProductionUsage.Account(0, 1));
    when(usage.account(TUTOR)).thenReturn(new CodiProductionUsage.Account(100, 50));
    service = new CoordLectureService(jobs, events, usage, clock);
    files = mock(FactoryFiles.class);
    service.setFactoryFiles(files);
  }

  static final String FILE_ID = "af430cc2-029c-4086-953a-2c2c6b9f1734";
  FactoryFiles files;

  ObjectNode finishArgs(String outcome, int actualSeconds, boolean withDownload) {
    return finishArgs(outcome, actualSeconds, withDownload ? "https://feel2real.co.kr/factory/files/" + FILE_ID : null);
  }

  ObjectNode finishArgs(String outcome, int actualSeconds, String url) {
    ObjectNode a = JSON.createObjectNode().put("outcome", outcome).put("summary", "20초 인강 렌더 완료")
        .put("actualSeconds", actualSeconds);
    if (url != null) {
      a.putArray("downloads").add(JSON.createObjectNode().put("label", "20초 인강 mp4").put("url", url));
    }
    return a;
  }

  String approved(int lengthSec) {
    String jobId = requested(lengthSec);
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));
    String token = (String) service.approve(ADMIN, jobId, null).get("confirm_token");
    service.approve(ADMIN, jobId, token);
    return jobId;
  }

  ObjectNode req(String requestId, int lengthSec) {
    return JSON.createObjectNode().put("requestId", requestId).put("concept", "덕명중 L5 관계대명사")
        .put("lengthSec", lengthSec).put("style", "CHALK");
  }

  ArrayNode scenes(int... secs) {
    ArrayNode arr = JSON.createArrayNode();
    int no = 1;
    for (int s : secs) {
      arr.add(JSON.createObjectNode().put("no", no++).put("sec", s).put("screen", "칠판: who/which/that")
          .put("narration", "관계대명사는 앞 명사를 꾸며 줍니다."));
    }
    return arr;
  }

  String requested(int lengthSec) {
    return (String) service.request(ADMIN, "Claude", req("lec-0001", lengthSec)).get("jobId");
  }

  @Test
  @DisplayName("given 관리자·올바른 입력 / when 인강 요청 / then CONTI 상태·버전 0·빈 장면으로 생성된다")
  void request_createsContiJob() {
    // given + when
    Map<String, Object> out = service.request(ADMIN, "Claude", req("lec-0001", 20));

    // then
    assertThat(out.get("status")).isEqualTo(CoordLectureService.CONTI);
    assertThat(out.get("lengthSec")).isEqualTo(20);
    assertThat(out.get("style")).isEqualTo("CHALK");
    assertThat(out.get("contiVersion")).isEqualTo(0);
    assertThat((List<?>) out.get("scenes")).isEmpty();
    assertThat(store).hasSize(1);
    assertThat(store.values().iterator().next().getKind()).isEqualTo(CoordLectureService.KIND);
  }

  @Test
  @DisplayName("given 같은 requestId / when 두 번 요청 / then 같은 작업을 돌려주고 중복 생성하지 않는다")
  void request_sameRequestIdIsIdempotent() {
    // given
    String first = requested(20);

    // when
    Map<String, Object> again = service.request(ADMIN, "Claude", req("lec-0001", 20));

    // then
    assertThat(again.get("jobId")).isEqualTo(first);
    assertThat(store).hasSize(1);
  }

  @Test
  @DisplayName("given lengthSec가 범위 밖 / when 요청 / then 거부한다")
  void request_rejectsBadLength() {
    // given + when + then
    assertThatThrownBy(() -> service.request(ADMIN, "Claude", req("lec-0001", 5)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 학원 원장 / when 요청 / then 자기 학원 인강을 만들고 본인은 조회할 수 있다(2단계 개방)")
  void request_tutorCreatesForOwnAcademy() {
    // given + when
    Map<String, Object> out = service.request(TUTOR, "Claude", req("lec-0001", 20));

    // then
    assertThat(out.get("status")).isEqualTo(CoordLectureService.CONTI);
    String jobId = (String) out.get("jobId");
    assertThat(service.status(TUTOR, jobId).get("jobId")).isEqualTo(jobId);
  }

  @Test
  @DisplayName("given 학원 원장이 만든 인강 / when 다른 학원(관리자 계정)이 조회 / then 테넌트 격리로 거부된다")
  void status_tenantIsolated() {
    // given
    String jobId = (String) service.request(TUTOR, "Claude", req("lec-0001", 20)).get("jobId");

    // when + then (ADMIN academyId 0 != TUTOR academyId 100, userId도 다름)
    assertThatThrownBy(() -> service.status(ADMIN, jobId)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @DisplayName("given 콘티 저장된 인강 / when 토큰 없이 승인 호출 / then 요금 고지와 confirm_token을 주고 상태는 그대로다")
  void approve_firstCallReturnsQuoteAndToken() {
    // given
    String jobId = requested(20);
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));

    // when
    Map<String, Object> out = service.approve(ADMIN, jobId, null);

    // then
    assertThat(out.get("needsConfirm")).isEqualTo(true);
    assertThat(out.get("confirm_token")).isNotNull();
    assertThat(out.get("status")).isEqualTo(CoordLectureService.CONTI);
    Map<?, ?> summary = (Map<?, ?>) out.get("summary");
    assertThat(summary.get("lectureMinutes")).isEqualTo(1);
    assertThat(summary.get("estimatedCostWon")).isEqualTo(CoordLectureService.WON_PER_MINUTE);
  }

  @Test
  @DisplayName("given 요금을 확인함 / when 같은 토큰으로 승인 / then approved(렌더 대기)로 넘어간다")
  void approve_secondCallApproves() {
    // given
    String jobId = requested(20);
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));
    String token = (String) service.approve(ADMIN, jobId, null).get("confirm_token");

    // when
    Map<String, Object> out = service.approve(ADMIN, jobId, token);

    // then
    assertThat(out.get("status")).isEqualTo(CoordJob.APPROVED);
  }

  @Test
  @DisplayName("given 클라우드 작업자 호출이 설정됨 / when 콘티를 최종 승인 / then 그 인강 id·LECTURE로 작업자를 부르고 요금 확인 단계에서는 부르지 않는다")
  void approve_dispatchesCloudWorkerOnlyWhenApproved() {
    // given
    CodiWorkerDispatch dispatch = org.mockito.Mockito.mock(CodiWorkerDispatch.class);
    service.setWorkerDispatch(dispatch);
    String jobId = requested(20);
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));
    String token = (String) service.approve(ADMIN, jobId, null).get("confirm_token");
    org.mockito.Mockito.verifyNoInteractions(dispatch);

    // when
    service.approve(ADMIN, jobId, token);

    // then
    org.mockito.Mockito.verify(dispatch).jobReady(jobId, CoordLectureService.KIND, CoordJob.APPROVED);
  }

  @Test
  @DisplayName("given 콘티 미저장 / when 승인 / then 거부한다")
  void approve_requiresConti() {
    // given + when + then
    String jobId = requested(20);
    assertThatThrownBy(() -> service.approve(ADMIN, jobId, null)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("given 승인 뒤 콘티를 고침 / when 옛 토큰으로 승인 / then 콘티가 바뀌어 재승인이 필요하다")
  void approve_tokenStaleAfterContiChange() {
    // given
    String jobId = requested(20);
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));
    String oldToken = (String) service.approve(ADMIN, jobId, null).get("confirm_token");
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(10, 10))); // 해시 변경

    // when + then
    assertThatThrownBy(() -> service.approve(ADMIN, jobId, oldToken)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("given 승인된 인강 / when 콘티를 고침 / then 승인이 무효가 되어 conti로 돌아간다")
  void contiSave_afterApprovalInvalidatesApproval() {
    // given
    String jobId = approved(20);
    assertThat(service.status(ADMIN, jobId).get("status")).isEqualTo(CoordJob.APPROVED);

    // when
    Map<String, Object> out = service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(10, 10)));

    // then
    assertThat(out.get("status")).isEqualTo(CoordLectureService.CONTI);
  }

  @Test
  @DisplayName("given 승인된 인강 / when 작업자가 가져가 완료(링크·길이) / then completed·사용량 기록·결과에 다운로드가 남는다")
  void claim_finish_recordsUsageAndDownloads() {
    // given
    String jobId = approved(20);
    service.claim(ADMIN, jobId, "ACADEMY_PC", "GPU-LECTURE-1");
    assertThat(service.status(ADMIN, jobId).get("status")).isEqualTo(CoordJob.RUNNING);

    // when
    Map<String, Object> out = service.finish(ADMIN, jobId, finishArgs("DONE", 18, true));

    // then
    assertThat(out.get("status")).isEqualTo(CoordJob.COMPLETED);
    org.mockito.Mockito.verify(usage).recordLectureCompletion(0L, jobId, 18);
    Map<?, ?> result = (Map<?, ?>) out.get("result");
    assertThat((List<?>) result.get("downloads")).hasSize(1);
    verify(files).requireJobFile(jobId, FILE_ID);
  }

  @Test
  @DisplayName("given 렌더 중 / when 올린 파일이 아닌 링크(Studio 등)로만 완료 / then 거부한다 — 학원 원장이 열 수 없음")
  void finish_requiresUploadedFactoryFile() {
    // given
    String jobId = approved(20);
    service.claim(ADMIN, jobId, "ACADEMY_PC", "GPU-LECTURE-1");

    // when + then
    assertThatThrownBy(() -> service.finish(ADMIN, jobId,
        finishArgs("DONE", 18, "https://feel2real.co.kr/api/studio/files/" + FILE_ID + "/content")))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("f2r_lecture_upload_begin");
    assertThat(service.status(ADMIN, jobId).get("status")).isEqualTo(CoordJob.RUNNING);
  }

  @Test
  @DisplayName("given 다른 작업에 올린 파일 / when 완료 / then requireJobFile이 막아 완료되지 않는다")
  void finish_rejectsOtherJobsFile() {
    // given
    String jobId = approved(20);
    service.claim(ADMIN, jobId, "ACADEMY_PC", "GPU-LECTURE-1");
    doThrow(new IllegalArgumentException("이 작업에 올린 결과 파일만")).when(files).requireJobFile(jobId, FILE_ID);

    // when + then
    assertThatThrownBy(() -> service.finish(ADMIN, jobId, finishArgs("DONE", 18, true)))
        .isInstanceOf(IllegalArgumentException.class);
    org.mockito.Mockito.verify(usage, org.mockito.Mockito.never()).recordLectureCompletion(anyLong(), anyString(), org.mockito.ArgumentMatchers.anyInt());
  }

  @Test
  @DisplayName("given MCP 연결로 가져감 / when 같은 연결·upload_session으로 업로드 확인 / then 통과하고 다른 값은 거부한다")
  void claim_bindsUploadSession() {
    // given
    String jobId = approved(20);

    // when
    String token = (String) service.claim(ADMIN, jobId, "ACADEMY_PC", "s", "grant-1").get("upload_session");

    // then
    assertThat(token).matches("[a-f0-9-]{36}");
    assertThat(service.authorizeUpload(ADMIN, jobId, "grant-1", token)).isNotBlank();
    assertThatThrownBy(() -> service.authorizeUpload(ADMIN, jobId, "grant-2", token))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.authorizeUpload(ADMIN, jobId, "grant-1", java.util.UUID.randomUUID().toString()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @DisplayName("given 승인만 되고 렌더 전 / when 업로드 확인 / then 409로 거부한다")
  void authorizeUpload_requiresRunning() {
    // given
    String jobId = approved(20);

    // when + then
    assertThatThrownBy(() -> service.authorizeUpload(ADMIN, jobId, "grant-1", java.util.UUID.randomUUID().toString()))
        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
  }

  @Test
  @DisplayName("given 렌더 중 / when downloads 없이 완료 / then 거부한다")
  void finish_requiresDownloads() {
    // given
    String jobId = approved(20);
    service.claim(ADMIN, jobId, "ACADEMY_PC", "GPU-LECTURE-1");

    // when + then
    assertThatThrownBy(() -> service.finish(ADMIN, jobId, finishArgs("DONE", 18, false)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 승인된 인강 / when 학원 원장이 렌더 가져가기 시도 / then 작업자 도구는 관리자 전용이라 거부된다")
  void claim_adminOnly() {
    // given
    String jobId = approved(20);

    // when + then
    assertThatThrownBy(() -> service.claim(TUTOR, jobId, "ACADEMY_PC", "s")).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @DisplayName("given 콘티 상태 인강 / when 취소 / then cancelled가 되고 렌더·완료는 일어나지 않는다")
  void cancel_softCancelsConti() {
    // given
    String jobId = requested(20);
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));

    // when
    Map<String, Object> out = service.cancel(ADMIN, jobId);

    // then
    assertThat(out.get("status")).isEqualTo(CoordJob.CANCELLED);
    assertThatThrownBy(() -> service.claim(ADMIN, jobId, "ACADEMY_PC", "s")).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("given CONTI 작업 / when 목표 길이에 맞는 장면 저장 / then 버전이 1 오르고 장면이 담긴다")
  void contiSave_storesScenesAndBumpsVersion() {
    // given
    String jobId = requested(20);

    // when
    Map<String, Object> out = service.contiSave(ADMIN, jobId,
        JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));

    // then
    assertThat(out.get("contiVersion")).isEqualTo(1);
    assertThat((List<?>) out.get("scenes")).hasSize(3);
    assertThat(history).anyMatch(e -> CoordLectureService.ACTOR.equals(e.getActor())
        && e.getMessage().contains("콘티 v1"));
  }

  @Test
  @DisplayName("given CONTI 작업 / when 장면 시간 합이 목표와 크게 다름 / then 거부한다")
  void contiSave_rejectsWhenDurationOff() {
    // given
    String jobId = requested(20);

    // when + then (합계 60초 = 20초의 3배)
    assertThatThrownBy(() -> service.contiSave(ADMIN, jobId,
        JSON.createObjectNode().set("scenes", scenes(30, 30))))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 콘티를 두 번 저장 / when 콘티 읽기 / then 최신 장면과 버전별 기록(history)을 돌려준다")
  void contiRead_returnsLatestAndHistory() {
    // given
    String jobId = requested(20);
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(10, 10)));
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));

    // when
    Map<String, Object> out = service.contiRead(ADMIN, jobId);

    // then
    assertThat(out.get("contiVersion")).isEqualTo(2);
    assertThat((List<?>) out.get("scenes")).hasSize(3);
    assertThat((List<?>) out.get("history")).hasSize(3); // 요청 + 저장 2회
  }

  @Test
  @DisplayName("given 콘티 승인 확정 / when 같은 토큰으로 승인 / then 한도 검사 뒤 예상 길이(20초)를 예약한다")
  void approve_checksQuotaAndReservesOnConfirm() {
    // given
    String jobId = requested(20);
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));
    String token = (String) service.approve(ADMIN, jobId, null).get("confirm_token");

    // when
    service.approve(ADMIN, jobId, token);

    // then
    verify(usage).reserveLecture(0L, 20);
  }

  @Test
  @DisplayName("given 이번 달 한도 초과 / when 승인 확정 / then 승인이 거부되고 상태는 conti 그대로다")
  void approve_rejectedWhenOverQuota() {
    // given
    String jobId = requested(20);
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));
    String token = (String) service.approve(ADMIN, jobId, null).get("confirm_token");
    doThrow(new IllegalStateException("이번 달 인강 한도를 넘습니다.")).when(usage).reserveLecture(0L, 20);

    // when + then
    assertThatThrownBy(() -> service.approve(ADMIN, jobId, token)).isInstanceOf(IllegalStateException.class);
    assertThat(service.status(ADMIN, jobId).get("status")).isEqualTo(CoordLectureService.CONTI);
  }

  @Test
  @DisplayName("given 승인된 인강 / when 취소 / then 예약을 환원한다")
  void cancel_releasesReservation() {
    // given
    String jobId = approved(20);

    // when
    service.cancel(ADMIN, jobId);

    // then
    verify(usage).releaseLectureReservation(eq(0L), any(), eq(20));
  }

  @Test
  @DisplayName("given 승인된 인강 / when 콘티를 고쳐 승인 무효 / then 예약을 환원한다")
  void contiSave_afterApprovalReleasesReservation() {
    // given
    String jobId = approved(20);

    // when
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(10, 10)));

    // then
    verify(usage).releaseLectureReservation(eq(0L), any(), eq(20));
  }

  @Test
  @DisplayName("given 렌더 실패 / when finish FAILED / then 예약을 환원한다")
  void finish_failedReleasesReservation() {
    // given
    String jobId = approved(20);
    service.claim(ADMIN, jobId, "ACADEMY_PC", "s");

    // when
    service.finish(ADMIN, jobId, finishArgs("FAILED", 1, false));

    // then
    verify(usage).releaseLectureReservation(eq(0L), any(), eq(20));
  }

  @Test
  @DisplayName("given 완료 / when finish DONE / then 완료분(18초)을 기록하고 예약(20초)을 환원한다")
  void finish_doneRecordsAndReleasesReservation() {
    // given
    String jobId = approved(20);
    service.claim(ADMIN, jobId, "ACADEMY_PC", "s");

    // when
    service.finish(ADMIN, jobId, finishArgs("DONE", 18, true));

    // then
    verify(usage).recordLectureCompletion(0L, jobId, 18);
    verify(usage).releaseLectureReservation(eq(0L), any(), eq(20));
  }

  /** 같은 저장소를 쓰되 시계만 hours 뒤인 서비스(멈춤 판정용). */
  CoordLectureService later(int hours) {
    CoordLectureService s = new CoordLectureService(jobs, events, usage, Clock.offset(clock, Duration.ofHours(hours)));
    s.setFactoryFiles(files);
    return s;
  }

  String rendering() {
    String jobId = approved(20);
    service.claim(ADMIN, jobId, "ACADEMY_PC", "s");
    return jobId;
  }

  @Test
  @DisplayName("given 하루 넘게 변화 없는 렌더 중 인강 / when 원장이 취소 / then cancelled·예약 환원·사용량 무효·「멈춘 인강 취소」 기록")
  void cancel_stalledRunningReleasesAndVoids() {
    // given
    String jobId = rendering();

    // when
    Map<String, Object> out = later(25).cancel(ADMIN, jobId);

    // then
    assertThat(out.get("status")).isEqualTo(CoordJob.CANCELLED);
    verify(usage).releaseLectureReservation(eq(0L), any(), eq(20));
    verify(usage).voidLectureUsage(jobId);
    assertThat(history.getLast().getMessage()).isEqualTo("멈춘 인강 취소(예약 환원·청구 없음)");
  }

  @Test
  @DisplayName("given 방금 렌더를 시작한 인강 / when 취소 / then 거부되고 렌더 중 그대로·예약 유지")
  void cancel_freshRunningRefused() {
    // given
    String jobId = rendering();

    // when + then
    assertThatThrownBy(() -> later(2).cancel(ADMIN, jobId)).isInstanceOf(IllegalStateException.class);
    assertThat(store.get(jobId).getStatus()).isEqualTo(CoordJob.RUNNING);
    verify(usage, never()).releaseLectureReservation(anyLong(), any(), org.mockito.ArgumentMatchers.anyInt());
  }

  @Test
  @DisplayName("given 렌더 중이고 20시간 뒤 진행률 보고 / when 25시간 뒤 취소 / then 진행률도 변화로 보아 멈춤이 아니라 거부된다")
  void cancel_progressCountsAsChange() {
    // given
    String jobId = rendering();
    later(20).progress(ADMIN, jobId, 60, "장면 6/10");

    // when + then
    assertThatThrownBy(() -> later(25).cancel(ADMIN, jobId)).isInstanceOf(IllegalStateException.class);
    assertThat(store.get(jobId).getStatus()).isEqualTo(CoordJob.RUNNING);
  }

  @Test
  @DisplayName("given 멈춰서 취소된 인강 / when 늦게 끝난 작업자가 finish·progress / then 거부되고 상태·사용량이 바뀌지 않는다")
  void finish_onCancelledRecordsNoUsage() {
    // given
    String jobId = rendering();
    later(25).cancel(ADMIN, jobId);

    // when + then
    assertThatThrownBy(() -> later(26).finish(ADMIN, jobId, finishArgs("DONE", 18, true)))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("취소한 인강");
    assertThatThrownBy(() -> later(26).progress(ADMIN, jobId, 90, "거의 끝"))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("취소한 인강");
    assertThat(store.get(jobId).getStatus()).isEqualTo(CoordJob.CANCELLED);
    verify(usage, never()).recordLectureCompletion(anyLong(), anyString(), org.mockito.ArgumentMatchers.anyInt());
  }

  @Test
  @DisplayName("given 취소된 인강 / when f2r_lecture_usage_record(작업자 사용량 기록) / then 거부하고 기록하지 않는다")
  void recordWorkerUsage_refusesCancelled() {
    // given
    String jobId = rendering();
    later(25).cancel(ADMIN, jobId);

    // when + then
    assertThatThrownBy(() -> service.recordWorkerUsage(jobId, 0L, 18)).isInstanceOf(IllegalStateException.class);
    verify(usage, never()).recordLectureCompletion(anyLong(), anyString(), org.mockito.ArgumentMatchers.anyInt());
  }

  @Test
  @DisplayName("given coord_jobs에 없는 작업 ID / when 작업자 사용량 기록 / then 그대로 기록한다(외부 파이프라인 호환)")
  void recordWorkerUsage_unknownJobStillRecords() {
    // given + when
    service.recordWorkerUsage("ext-job", 0L, 75);

    // then
    verify(usage).recordLectureCompletion(0L, "ext-job", 75);
  }

  @Test
  @DisplayName("given 다른 학원 원장이 맡긴 멈춘 렌더 인강 / when 관리자 계정이 원장 취소 / then 본인 작업이 아니라 거부된다")
  void cancel_otherUsersStalledJobRefused() {
    // given
    String jobId = (String) service.request(TUTOR, "Claude", req("lec-0002", 20)).get("jobId");
    service.contiSave(TUTOR, jobId, JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));
    String token = (String) service.approve(TUTOR, jobId, null).get("confirm_token");
    service.approve(TUTOR, jobId, token);
    service.claim(ADMIN, jobId, "ACADEMY_PC", "s");

    // when + then
    assertThatThrownBy(() -> later(25).cancel(ADMIN, jobId)).isInstanceOf(AccessDeniedException.class);
    assertThat(store.get(jobId).getStatus()).isEqualTo(CoordJob.RUNNING);
  }

  @Test
  @DisplayName("given 없는 jobId / when 현황 조회 / then 접근이 거부된다")
  void status_unknownJobDenied() {
    // given + when + then
    assertThatThrownBy(() -> service.status(ADMIN, "no-such-job"))
        .isInstanceOf(AccessDeniedException.class);
  }
}
