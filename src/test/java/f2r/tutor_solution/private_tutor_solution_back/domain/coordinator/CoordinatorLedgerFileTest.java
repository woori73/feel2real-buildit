package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyCollectionIngestResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.StatementFixtures;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

/** 거래내역 파일 → 장부 저장 초안 → 대화 동의(f2r_confirm) → 기존 저장 경로. 합성 파일만 쓴다. */
class CoordinatorLedgerFileTest {

  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 12, 10, 0);
  static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(1L, "owner", "TUTOR");
  static final AuthenticatedPrincipal OTHER = new AuthenticatedPrincipal(2L, "other", "TUTOR");
  static final JsonMapper JSON = JsonMapper.builder().build();

  CoordJobRepository jobs;
  Map<String, CoordJob> store;
  EasySiteCollectionService sites;
  CoordStatementFiles files;
  CoordinatorService service;
  EasyTutorAccessService access;

  @BeforeEach
  void setUp() {
    jobs = mock(CoordJobRepository.class);
    store = new HashMap<>();
    when(jobs.save(any())).thenAnswer(inv -> { CoordJob j = inv.getArgument(0); store.put(j.getJobId(), j); return j; });
    when(jobs.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(store.get(inv.<String>getArgument(0))));
    when(jobs.findByUserIdAndRequestId(anyLong(), anyString())).thenAnswer(inv -> store.values().stream()
        .filter(j -> j.getUserId().equals(inv.getArgument(0)) && j.getRequestId().equals(inv.getArgument(1))).findFirst());
    access = mock(EasyTutorAccessService.class);
    when(access.allowedBusinesses(any())).thenReturn(List.of(new EasyBusinessResponse(3L, "ACADEMY", "시험학원")));
    Clock clock = Clock.fixed(NOW.atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
    service = new CoordinatorService(jobs, mock(CoordJobEventRepository.class), mock(EasyAttendanceService.class), access,
        CoordStudentIdentityTest.fixture(), clock);
    sites = mock(EasySiteCollectionService.class);
    files = new CoordStatementFiles(clock);
    ReflectionTestUtils.setField(service, "ledgerFiles", new CoordLedgerFileImport(sites, clock));
    ReflectionTestUtils.setField(service, "statementFiles", files);
  }

  Map<String, Object> prepare(AuthenticatedPrincipal p, String fileId) {
    return service.requestLedgerFile(p, "grant-1", null,
        JSON.valueToTree(Map.of("fileId", fileId, "siteCode", "KB_BANK")), "https://f2r.test");
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenAttachedKbCsv_whenPrepare_thenDraftAwaitingChatConsentWithSummary() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());

    // when
    var draft = prepare(OWNER, file.fileId());

    // then
    assertThat(draft.get("kind")).isEqualTo(CoordLedgerFileImport.KIND);
    assertThat(draft.get("status")).isEqualTo(CoordJob.REVIEW_REQUIRED);
    assertThat(draft.get("planHash")).isNotNull();
    var summary = (Map<String, Object>) draft.get("summary");
    assertThat(summary).containsEntry("origin", "원장 첨부").containsEntry("institution", "KB국민은행")
        .containsEntry("count", 3).containsEntry("from", "2026-11-03").containsEntry("to", "2026-11-10");
    assertThat(((Number) summary.get("depositTotal")).longValue()).isEqualTo(1_000_000L);
    assertThat(((Number) summary.get("withdrawTotal")).longValue()).isEqualTo(2_000L);
    assertThat(draft.get("message").toString()).contains("장부에 넣을까요?");
    assertThat(draft.get("expiresAt")).isEqualTo("2026-12-12T10:30");
  }

  @Test
  void givenAttachedHometaxTaxInvoice_whenPrepare_thenEvidenceSummaryWithoutDraft() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.hometaxTaxInvoiceCsv());

    // when
    var result = prepare(OWNER, file.fileId());

    // then: 초안·저장 없이 대조용 요약만
    assertThat(result).containsEntry("status", "EVIDENCE_ONLY").containsEntry("kind", "전자세금계산서")
        .containsEntry("count", 2).doesNotContainKey("jobId");
    assertThat(result.get("message").toString()).contains("대조용");
    assertThat(store).isEmpty();
  }

  @Test
  void givenSamePrepareCalledTwice_whenPrepare_thenOneDraft() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());

    // when
    var first = prepare(OWNER, file.fileId());
    var second = prepare(OWNER, file.fileId());

    // then
    assertThat(second.get("jobId")).isEqualTo(first.get("jobId"));
    assertThat(store).hasSize(1);
  }

  @Test
  void givenFileOfAnotherOwner_whenPrepare_thenNotFound() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());

    // when & then
    assertThatThrownBy(() -> prepare(OTHER, file.fileId())).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("다시 첨부");
  }

  @Test
  void givenDraft_whenOwnerConfirmsTwiceInChat_thenSavedOnceThroughExistingPath() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());
    var draft = prepare(OWNER, file.fileId());
    when(sites.save(eq(OWNER), any())).thenReturn(new EasyCollectionIngestResponse(null, List.of()));

    // when
    var done = service.confirmFromChat(OWNER, (String) draft.get("jobId"), (String) draft.get("planHash"), "https://f2r.test");
    var again = service.confirmFromChat(OWNER, (String) draft.get("jobId"), (String) draft.get("planHash"), "https://f2r.test");

    // then
    assertThat(done.get("status")).isEqualTo(CoordJob.COMPLETED);
    assertThat(again.get("status")).isEqualTo(CoordJob.COMPLETED);
    verify(sites, times(1)).save(eq(OWNER), any());
  }

  @Test
  void givenDraft_whenAnotherOwnerConfirms_thenDenied() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());
    var draft = prepare(OWNER, file.fileId());

    // when & then
    assertThatThrownBy(() -> service.confirmFromChat(OTHER, (String) draft.get("jobId"), (String) draft.get("planHash"),
        "https://f2r.test")).isInstanceOf(RuntimeException.class);
    verify(sites, times(0)).save(any(), any());
  }

  @Test
  void givenDraftOlderThanThirtyMinutes_whenConfirm_thenExpired() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());
    var draft = prepare(OWNER, file.fileId());
    Clock later = Clock.fixed(NOW.plusMinutes(31).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
    ReflectionTestUtils.setField(service, "clock", later);

    // when & then
    assertThatThrownBy(() -> service.confirmFromChat(OWNER, (String) draft.get("jobId"), (String) draft.get("planHash"),
        "https://f2r.test")).hasMessageContaining("30분");
    verify(sites, times(0)).save(any(), any());
  }

  @Test
  void givenUnknownHeaderFile_whenPrepare_thenKoreanMessageAndNoDraft() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.unknownHeaderCsv());

    // when & then
    assertThatThrownBy(() -> prepare(OWNER, file.fileId())).hasMessageContaining("머리글(열 이름) 줄");
    assertThat(store).isEmpty();
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenTwoBusinessesAndTwoRoomFiles_whenPrepareEach_thenBusinessAskedFirstThenOneNamedDraftPerFile() throws Exception {
    // given: 교습소·출판사 두 사업체, 비서방에서 받은 카드매출 파일 두 개
    when(access.allowedBusinesses(any())).thenReturn(List.of(new EasyBusinessResponse(3L, "ACADEMY", "시험교습소"),
        new EasyBusinessResponse(4L, "COMPANY", "시험출판사")));
    var nov = files.stage(1L, "room-1-331", "xlsx", StatementFixtures.cardSalesXlsx(), "비서방 #50 · 피클");
    var dec = files.stage(1L, "room-1-332", "csv", StatementFixtures.kbStyleCsv(), "비서방 #50 · 피클");

    // when: 사업체 없이 부르면 고를 목록, 사업체를 넣으면 파일마다 초안
    var ask = service.requestLedgerFile(OWNER, "grant-1", null, JSON.valueToTree(Map.of("fileId", nov.fileId())),
        "https://f2r.test");
    var first = service.requestLedgerFile(OWNER, "grant-1", 3L, JSON.valueToTree(Map.of("fileId", nov.fileId())),
        "https://f2r.test");
    var second = service.requestLedgerFile(OWNER, "grant-1", 3L,
        JSON.valueToTree(Map.of("fileId", dec.fileId(), "siteCode", "KB_BANK")), "https://f2r.test");

    // then
    assertThat(ask).containsEntry("status", "BUSINESS_REQUIRED").containsEntry("origin", "비서방 #50 · 피클");
    assertThat((List<Map<String, Object>>) ask.get("businesses")).extracting(b -> b.get("name"))
        .containsExactly("시험교습소", "시험출판사");
    assertThat(first.get("jobId")).isNotEqualTo(second.get("jobId"));
    assertThat(store).hasSize(2);
    var summary = (Map<String, Object>) first.get("summary");
    assertThat(summary).containsEntry("businessName", "시험교습소").containsEntry("origin", "비서방 #50 · 피클");
    assertThat(summary.get("title").toString()).startsWith("시험교습소 · ");
  }
}
