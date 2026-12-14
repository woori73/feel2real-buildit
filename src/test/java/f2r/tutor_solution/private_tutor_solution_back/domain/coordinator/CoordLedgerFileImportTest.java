package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyCollectionIngestResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionService.SiteRowsRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.StatementFixtures;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class CoordLedgerFileImportTest {

  static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(1L, "owner", "TUTOR");
  static final JsonMapper JSON = JsonMapper.builder().build();

  EasySiteCollectionService sites;
  CoordLedgerFileImport importer;
  CoordStatementFiles files;

  @BeforeEach
  void setUp() {
    sites = mock(EasySiteCollectionService.class);
    Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 12, 10, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
    importer = new CoordLedgerFileImport(sites, clock);
    files = new CoordStatementFiles(Clock.fixed(Instant.parse("2026-12-12T01:00:00Z"), KstTime.ZONE));
  }

  @Test
  void givenKbStyleCsv_whenPrepareWithSiteCode_thenSummaryCarriesInstitutionPeriodCountTotalsAndOrigin() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());

    // when
    var draft = importer.prepare(OWNER, 7L, file, "KB_BANK", null, null);

    // then
    assertThat(draft.kind()).isEqualTo(CoordLedgerFileImport.KIND);
    assertThat(draft.aiTitle()).isEqualTo("KB국민은행 거래내역 · 2026-11-03 ~ 2026-11-10 · 3건 · 입금 1,000,000원 · 출금 2,000원"
        + " → 장부 저장 · 출처 원장 첨부");
    assertThat(draft.plan()).containsEntry("dataset", "BANK_ACCOUNT").containsEntry("accountRef", "KB국민은행 통장")
        .containsEntry("count", 3).containsEntry("grossTotal", 1_002_000L).containsEntry("origin", "원장 첨부");
  }

  @Test
  void givenBankFileWithoutSiteCode_whenPrepare_thenAsksWhichBank() {
    // given
    var file = files.stage(1L, "req-1", "xlsx", uncheck(StatementFixtures::shinhanStyleXlsx));

    // when & then
    assertThatThrownBy(() -> importer.prepare(OWNER, 7L, file, null, null, null)).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("siteCode");
    assertThatThrownBy(() -> importer.prepare(OWNER, 7L, file, "SHINHAN_CARD", null, null))
        .hasMessageContaining("은행 siteCode가 아닙니다");
  }

  @Test
  void givenAccountNumberAsAccountRef_whenPrepare_thenRejected() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());

    // when & then
    assertThatThrownBy(() -> importer.prepare(OWNER, 7L, file, "KB_BANK", "123-456789-01", null))
        .hasMessageContaining("전체 번호");
  }

  @Test
  void givenCardSalesFromAssistantRoom_whenPrepare_thenCrefiaDatasetAndRoomOrigin() {
    // given
    var file = files.stage(1L, "req-1", "xlsx", uncheck(StatementFixtures::cardSalesXlsx), "비서방 #3 · 시험비서");

    // when
    var draft = importer.prepare(OWNER, 7L, file, "KB_BANK", null, null);

    // then
    assertThat(draft.plan()).containsEntry("siteCode", "CREFIA_CARDSALES").containsEntry("dataset", "CARD_SALES")
        .containsEntry("accountRef", "카드매출");
    assertThat(draft.aiTitle()).contains("승인 500,000원").contains("취소 200,000원").endsWith("출처 비서방 #3 · 시험비서");
  }

  @Test
  void givenOwnerScreenTotalsDifferent_whenPrepare_thenRejectedWithoutDraft() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());

    // when & then
    assertThatThrownBy(() -> importer.prepare(OWNER, 7L, file, "KB_BANK", null,
        new CoordLedgerFileImport.Expected(3, 1_100_000L, null)))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("저장하지 않았습니다");
    assertThat(importer.prepare(OWNER, 7L, file, "KB_BANK", null, new CoordLedgerFileImport.Expected(3, 1_000_000L, 2_000L)))
        .isNotNull();
  }

  @Test
  void givenSameFileUploadedTwice_whenPrepare_thenSameIdempotencyKey() {
    // given
    var first = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());
    var second = files.stage(1L, "req-2", "csv", StatementFixtures.kbStyleCsv());

    // when
    var a = importer.prepare(OWNER, 7L, first, "KB_BANK", null, null);
    var b = importer.prepare(OWNER, 7L, second, "KB_BANK", null, null);
    var otherAccount = importer.prepare(OWNER, 7L, second, "KB_BANK", "국민-적금", null);

    // then
    assertThat(a.plan().get("idempotencyKey")).isEqualTo(b.plan().get("idempotencyKey"));
    assertThat(otherAccount.plan().get("idempotencyKey")).isNotEqualTo(a.plan().get("idempotencyKey"));
  }

  @Test
  void givenPreparedPlan_whenExecute_thenCallsExistingSaveWithCountAndGrossTotal() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());
    var plan = JSON.valueToTree(importer.prepare(OWNER, 7L, file, "KB_BANK", "국민-운영통장", null).plan());
    when(sites.save(eq(OWNER), any())).thenReturn(new EasyCollectionIngestResponse(null, List.of()));

    // when
    var result = importer.execute(OWNER, 7L, plan);

    // then
    var captor = ArgumentCaptor.forClass(SiteRowsRequest.class);
    verify(sites).save(eq(OWNER), captor.capture());
    var request = captor.getValue();
    assertThat(request.businessId()).isEqualTo(7L);
    assertThat(request.siteCode()).isEqualTo("KB_BANK");
    assertThat(request.dataset()).isEqualTo("BANK_ACCOUNT");
    assertThat(request.accountRef()).isEqualTo("국민-운영통장");
    assertThat(request.from()).isEqualTo("2026-11-03");
    assertThat(request.to()).isEqualTo("2026-11-10");
    assertThat(request.expectedCount()).isEqualTo(3);
    assertThat(request.expectedTotal()).isEqualTo(1_002_000L);
    assertThat(request.rows()).hasSize(3);
    assertThat(request.rows().get(0).balance()).isEqualTo(1_500_000L);
    assertThat(result.get("label")).asString().contains("새로 넣을 거래가 없습니다");
  }

  @Test
  void givenSomeRowsAlreadyInLedger_whenPrepare_thenCardTitleShowsNewAndExcludedCountsFromFullFileCheck() {
    // given
    var file = files.stage(1L, "req-1", "xlsx", uncheck(StatementFixtures::cardSalesXlsx));
    when(sites.preview(eq(OWNER), any())).thenReturn(java.util.Map.of("newCount", 1, "existingCount", 2,
        "summary", "새로 넣을 1건 · 100,000원 / 이미 장부에 있어 제외 2건 · 600,000원"));

    // when
    var draft = importer.prepare(OWNER, 7L, file, null, null, null);

    // then
    var captor = ArgumentCaptor.forClass(SiteRowsRequest.class);
    verify(sites).preview(eq(OWNER), captor.capture());
    assertThat(captor.getValue().businessId()).isEqualTo(7L);
    assertThat(captor.getValue().expectedCount()).isEqualTo(captor.getValue().rows().size());
    assertThat(draft.aiTitle()).contains("→ 장부 저장 · 새로 넣을 1건 · 100,000원 / 이미 장부에 있어 제외 2건 · 600,000원 · 출처");
    assertThat(draft.plan()).containsEntry("newCount", 1).containsEntry("existingCount", 2);
  }

  @Test
  void givenSaveExcludedExistingRows_whenExecute_thenLabelReportsExcludedCountAndTotal() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());
    var plan = JSON.valueToTree(importer.prepare(OWNER, 7L, file, "KB_BANK", null, null).plan());
    var run = mock(f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyCollectionRunResponse.class);
    when(run.acceptedCount()).thenReturn(1);
    when(run.duplicateCount()).thenReturn(2);
    when(sites.save(eq(OWNER), any())).thenReturn(new EasyCollectionIngestResponse(run, List.of(), 0, 2, 1_000_000L));

    // when
    var result = importer.execute(OWNER, 7L, plan);

    // then
    assertThat(result.get("label")).asString().isEqualTo("장부 저장 · 새 거래 1건 · 이미 장부에 있어 제외 2건 · 1,000,000원");
    assertThat(result).containsEntry("existingCount", 2).containsEntry("existingTotal", 1_000_000L);
  }

  @Test
  void givenMismatchedTotalsAtSave_whenExecute_thenSaveErrorPropagatesSoNothingIsStored() {
    // given
    var file = files.stage(1L, "req-1", "csv", StatementFixtures.kbStyleCsv());
    var plan = (tools.jackson.databind.node.ObjectNode) JSON.valueToTree(importer.prepare(OWNER, 7L, file, "KB_BANK", null, null).plan());
    plan.put("grossTotal", 999L);
    when(sites.save(eq(OWNER), any())).thenAnswer(inv -> {
      EasySiteCollectionService.SiteRowsRequest r = inv.getArgument(1);
      throw new IllegalArgumentException("금액 합계가 맞지 않습니다. 사이트 " + r.expectedTotal() + "원");
    });

    // when & then
    assertThatThrownBy(() -> importer.execute(OWNER, 7L, plan)).hasMessageContaining("금액 합계가 맞지 않습니다");
  }

  interface Maker { byte[] make() throws Exception; }

  static byte[] uncheck(Maker maker) {
    try {
      return maker.make();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
