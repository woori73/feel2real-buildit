package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.CollectionParsedRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionCatalog.Dataset;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionService.SiteRow;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

/** 합성 자료만 쓴다(실제 가맹점·카드번호 없음). 열 이름은 공개 안내의 항목명을 바탕으로 한 가정이다. */
class CrefiaCardSalesFileParserTest {

  private static final String[] HEADER = {"승인일자", "승인시간", "카드사", "카드번호", "승인번호", "승인구분", "할부", "승인금액", "원거래일자"};

  private static byte[] xlsx(Object[][] body) throws Exception {
    try (var wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
      var sheet = wb.createSheet("승인내역");
      sheet.createRow(0).createCell(0).setCellValue("가맹점 승인내역 조회");
      sheet.createRow(1).createCell(0).setCellValue("조회기간 2026-11-01 ~ 2026-11-30");
      var head = sheet.createRow(3);
      for (int c = 0; c < HEADER.length; c++) head.createCell(c).setCellValue(HEADER[c]);
      for (int r = 0; r < body.length; r++) {
        var row = sheet.createRow(4 + r);
        for (int c = 0; c < body[r].length; c++) {
          Object v = body[r][c];
          if (v instanceof Number n) row.createCell(c).setCellValue(n.doubleValue());
          else if (v != null) row.createCell(c).setCellValue(v.toString());
        }
      }
      wb.write(out);
      return out.toByteArray();
    }
  }

  private static final Object[][] SAMPLE = {
      {"2026-11-03", "10:15:00", "신한카드", "1234-56**-****-7890", "30001111", "승인", "일시불", 200000, null},
      {"2026.11.04", "11:00:00", "KB국민카드", "9999-88**-****-1111", "30002222", "승인", "03", 300000, null},
      {"2026-11-05", "09:00:00", "신한카드", "1234-56**-****-7890", "30001111", "승인취소", "일시불", -200000, "2026-11-03"},
      {"합계", null, null, null, null, null, null, 300000, null},
  };

  @Test
  void givenCardSalesXlsxWithTitleRowsAndFooter_whenParse_thenSaleAndCancelRowsAndTotals() throws Exception {
    // given
    byte[] file = xlsx(SAMPLE);

    // when
    var result = CrefiaCardSalesFileParser.parse(file, "승인내역.xlsx");

    // then
    assertThat(result.count()).isEqualTo(3);
    assertThat(result.grossTotal()).isEqualTo(700000);
    assertThat(result.netTotal()).isEqualTo(300000);
    assertThat(result.from()).isEqualTo(LocalDate.of(2026, 11, 3));
    assertThat(result.to()).isEqualTo(LocalDate.of(2026, 11, 5));
    assertThat(result.rows().get(0)).isEqualTo(new SiteRow("2026-11-03", "IN", 200000L, "신한카드",
        "카드매출 승인", "30001111", null, null));
    assertThat(result.rows().get(1).description()).isEqualTo("카드매출 승인 할부 03");
    assertThat(result.rows().get(2)).isEqualTo(new SiteRow("2026-11-05", "OUT", 200000L, "신한카드",
        "카드매출 취소", "30001111", null, "2026-11-03"));
  }

  @Test
  void givenCardNumberColumn_whenParse_thenCardNumberIsNeverCopiedIntoRows() throws Exception {
    // given
    byte[] file = xlsx(SAMPLE);

    // when
    var result = CrefiaCardSalesFileParser.parse(file, "a.xlsx");

    // then
    assertThat(result.ignoredColumns()).contains("카드번호", "승인시간");
    assertThat(result.rows().toString()).doesNotContain("7890").doesNotContain("1111-");
  }

  @Test
  void givenCp949Csv_whenParse_thenSameRowsAsExcel() {
    // given: 국내 사이트 CSV는 흔히 CP949로 저장된다.
    String csv = "승인일자,카드사,승인번호,승인구분,승인금액\n"
        + "20261110,현대카드,40001111,승인,\"55,000\"\n"
        + "20261111,현대카드,40001111,취소,\"55,000\"\n";
    byte[] file = csv.getBytes(Charset.forName("MS949"));

    // when
    var result = CrefiaCardSalesFileParser.parse(file, "sales.csv");

    // then
    assertThat(result.count()).isEqualTo(2);
    assertThat(result.rows().get(0).direction()).isEqualTo("IN");
    assertThat(result.rows().get(1).direction()).isEqualTo("OUT");
    assertThat(result.rows().get(1).cancelOfDate()).isNull();
    assertThat(result.netTotal()).isZero();
  }

  @Test
  void givenHtmlDisguisedAsXls_whenParse_thenAskToResaveInsteadOfGuessing() {
    // given
    byte[] file = "<html><table><tr><td>승인일자</td></tr></table></html>".getBytes(StandardCharsets.UTF_8);

    // when / then
    assertThatThrownBy(() -> CrefiaCardSalesFileParser.parse(file, "승인내역.xls"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("다시 저장");
  }

  @Test
  void givenFileWithoutCardSalesHeader_whenParse_thenRejected() {
    // given
    byte[] file = "이름,학년\n가,1\n".getBytes(StandardCharsets.UTF_8);

    // when / then
    assertThatThrownBy(() -> CrefiaCardSalesFileParser.parse(file, "x.csv"))
        .hasMessageContaining("머리글");
  }

  @Test
  void givenUnreadableDateRow_whenParse_thenStopWithLineNumberInsteadOfDropping() {
    // given
    byte[] file = "승인일자,승인금액\n2026-11-01,1000\n모름,2000\n".getBytes(StandardCharsets.UTF_8);

    // when / then
    assertThatThrownBy(() -> CrefiaCardSalesFileParser.parse(file, "x.csv"))
        .hasMessageContaining("3번째 줄");
  }

  @Test
  void givenSiteScreenTotalsDiffer_whenToRequest_thenNothingIsPrepared() throws Exception {
    // given
    var result = CrefiaCardSalesFileParser.parse(xlsx(SAMPLE), "a.xlsx");

    // when / then
    assertThatThrownBy(() -> CrefiaCardSalesFileParser.toRequest(result, 1L, "여신협회-카드매출",
        "cardsales-2026-11", 3, 310000L))
        .hasMessageContaining("저장하지 않았습니다");
  }

  @Test
  void givenMatchingScreenTotals_whenToRequestAndConvertedBySaveService_thenPassesExistingChecks() throws Exception {
    // given
    var result = CrefiaCardSalesFileParser.parse(xlsx(SAMPLE), "a.xlsx");

    // when
    var request = CrefiaCardSalesFileParser.toRequest(result, 1L, "여신협회-카드매출",
        "cardsales-2026-11", 3, 300000L);
    EasySiteCollectionService.verifyTotals(request.rows(), request.expectedCount(), request.expectedTotal());
    var site = EasySiteCollectionCatalog.find("CREFIA_CARDSALES").orElseThrow();
    var occurrence = new HashMap<String, Integer>();
    List<CollectionParsedRow> parsed = new java.util.ArrayList<>();
    for (int i = 0; i < request.rows().size(); i++) {
      parsed.add(EasySiteCollectionService.toParsedRow(i + 1, request.rows().get(i), site, Dataset.CARD_SALES,
          request.accountRef(), LocalDate.parse(request.from()), LocalDate.parse(request.to()), occurrence));
    }

    // then: 매출은 INCOME, 원거래일이 있는 취소는 원 승인과 연결된 역분개다.
    assertThat(request.siteCode()).isEqualTo("CREFIA_CARDSALES");
    assertThat(request.dataset()).isEqualTo("CARD_SALES");
    assertThat(request.expectedTotal()).isEqualTo(700000L);
    assertThat(parsed.get(0).direction()).isEqualTo("INCOME");
    assertThat(parsed.get(2).direction()).isEqualTo("INCOME");
    assertThat(parsed.get(2).rawJson()).contains("original_external_id")
        .contains(parsed.get(0).externalId().replace("#1", ""));
  }
}
