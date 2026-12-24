package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyCollectionFreshnessService.Snapshot;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class LedgerCollectServiceTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);
  private static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  private static final byte[] CSV = ("승인일자,승인금액,승인구분,카드사,승인번호\n2026-12-12,300000,승인,가나카드,A1\n"
      + "2026-12-13,100000,취소,가나카드,A2\n").getBytes(StandardCharsets.UTF_8);

  private final EasyTutorAccessService access = mock(EasyTutorAccessService.class);
  private final EasyCollectionFreshnessService freshness = mock(EasyCollectionFreshnessService.class);
  private final EasySiteCollectionService sites = mock(EasySiteCollectionService.class);
  private final LedgerCollectService service = new LedgerCollectService(access, freshness, sites,
      Clock.fixed(TODAY.atTime(9, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE));

  private void business(long id, LocalDate collected, LocalDate latest) {
    var b = mock(f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse.class);
    when(b.businessId()).thenReturn(id);
    when(b.name()).thenReturn("학원" + id);
    when(access.allowedBusinesses(OWNER)).thenReturn(List.of(b));
    when(freshness.check(id, TODAY)).thenReturn(EasyCollectionFreshnessService.evaluate(collected == null ? List.of()
        : List.of(new Snapshot("CARD_SALES", "CREFIA_CARDSALES", collected, latest)), TODAY));
  }

  @Test
  void givenCollectedSevenDaysAgo_whenDue_thenRemindsWithLatestTransactionDay() {
    // given
    business(1L, TODAY.minusDays(7), LocalDate.of(2026, 12, 11));

    // when
    var due = service.due(OWNER);

    // then
    assertThat(due).isEqualTo(new LedgerCollectService.Due(1, LocalDate.of(2026, 12, 11)));
  }

  @Test
  void givenCollectedSixDaysAgoOrNever_whenDue_thenSilent() {
    // given / when / then
    business(1L, TODAY.minusDays(6), TODAY.minusDays(6));
    assertThat(service.due(OWNER)).isNull();
    business(1L, null, null);
    assertThat(service.due(OWNER)).isNull();
  }

  @Test
  void givenLongGap_whenStatus_thenSplitsPeriodBy31Days() {
    // given
    business(1L, LocalDate.of(2026, 11, 12), LocalDate.of(2026, 11, 11));

    // when
    var status = service.status(OWNER).getFirst();

    // then
    assertThat(status.latest()).isEqualTo("2026-11-11");
    assertThat(status.periods()).containsExactly(new LedgerCollectService.Period("2026-11-11", "2026-12-11"),
        new LedgerCollectService.Period("2026-12-12", "2026-12-24"));
  }

  @Test
  void givenCardSalesFile_whenPreview_thenShowsTotalsWithoutSaving() {
    // given
    when(sites.preview(eq(OWNER), any())).thenReturn(Map.of("newCount", 2, "existingCount", 0));

    // when
    var out = service.preview(OWNER, 1L, CSV, "a.csv");

    // then
    assertThat(out).containsEntry("count", 2).containsEntry("approvedTotal", 300000L)
        .containsEntry("canceledTotal", 100000L).containsEntry("netTotal", 200000L).containsEntry("newCount", 2);
    verify(sites, never()).save(any(), any());
  }

  @Test
  void givenDifferentNumbersThanSeen_whenSave_thenRejectsAndNeverSaves() {
    // given / when / then
    assertThatThrownBy(() -> service.save(OWNER, 1L, CSV, "a.csv", 2, 300000L)).hasMessageContaining("저장하지 않았습니다");
    verify(sites, never()).save(any(), any());
  }

  @Test
  void givenSeenNumbers_whenSave_thenUsesExistingCardSalesPathWithAllowedKey() {
    // given
    when(sites.save(eq(OWNER), any())).thenReturn(
        new f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyCollectionIngestResponse(null, List.of(), 0));

    // when
    service.save(OWNER, 1L, CSV, "a.csv", 2, 200000L);

    // then
    var sent = ArgumentCaptor.forClass(EasySiteCollectionService.SiteRowsRequest.class);
    verify(sites).save(eq(OWNER), sent.capture());
    assertThat(sent.getValue().siteCode()).isEqualTo("CREFIA_CARDSALES");
    assertThat(sent.getValue().accountRef()).isEqualTo("카드매출");
    assertThat(sent.getValue().expectedTotal()).isEqualTo(400000L);
    assertThat(sent.getValue().idempotencyKey()).matches("[A-Za-z0-9._:-]{8,100}");
  }

  @Test
  void givenBankFile_whenPreview_thenAsksForCardSalesFile() {
    // given
    byte[] bank = "거래일시,적요,출금액,입금액,잔액\n2026-12-12,이체,0,1000,5000\n".getBytes(StandardCharsets.UTF_8);

    // when / then
    assertThatThrownBy(() -> service.preview(OWNER, 1L, bank, "b.csv")).hasMessageContaining("승인내역");
  }

  @Test
  void givenWebTableXlsInKoreanEncodingWithMergedHeader_whenPreview_thenReadsRows() {
    // given
    byte[] xls = ("<html><body><table><tr><td>조회</td></tr></table><table><tr><th rowspan='2'>승인일자</th><th colspan='2'>거래</th></tr>"
        + "<tr><th>승인금액</th><th>승인번호</th></tr><tr><td>2026-12-12</td><td>300,000</td><td>A1</td></tr></table></body></html>")
        .getBytes(Charset.forName("MS949"));
    byte[] plain = ("<table><tr><th>승인일자</th><th>카드사</th><th>승인금액</th></tr>"
        + "<tr><td>2026-12-12</td><td>가나카드</td><td>300,000</td></tr></table>").getBytes(Charset.forName("MS949"));
    when(sites.preview(eq(OWNER), any())).thenReturn(Map.of("newCount", 1));

    // when
    var table = CrefiaCardSalesFileParser.readTable(xls, "a.xls");
    var out = service.preview(OWNER, 1L, plain, "a.xls");

    // then
    assertThat(table.get(1)).containsExactly("", "승인금액", "승인번호");
    assertThat(table.get(2)).containsExactly("2026-12-12", "300,000", "A1");
    assertThat(out).containsEntry("netTotal", 300000L);
  }
}
