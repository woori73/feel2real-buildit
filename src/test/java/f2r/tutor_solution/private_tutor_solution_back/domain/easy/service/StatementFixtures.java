package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * 합성 거래내역 파일(실제 계좌·이름·거래 없음). 열 이름은 국민·신한 은행 거래내역 내려받기 화면의 흔한 항목명을 바탕으로 한 가정이며,
 * 원장이 실파일 머리글 줄을 보내 주면 맞춰 고친다.
 */
public final class StatementFixtures {

  private StatementFixtures() {}

  /** 국민은행 모양 CSV(CP949): 위에 조회 정보 줄, 계좌번호 줄, 머리글, 거래 3건, 합계 줄. */
  public static byte[] kbStyleCsv() {
    return kbStyleCsv("2000", "1000000");
  }

  /** 합계 줄의 출금·입금 값을 바꿔 빠진 줄이 있는 파일을 흉내 낸다. */
  public static byte[] kbStyleCsv(String footerOut, String footerIn) {
    String text = String.join("\r\n",
        "거래내역조회",
        "계좌번호,000-00-0000-000",
        "조회기간,2026.11.01 ~ 2026.11.30",
        "",
        "거래일시,적요,보낸분/받는분,송금메모,출금액(원),입금액(원),잔액(원),거래점",
        "2026.11.03 09:12:44,타행이체,가나다학부모,11월 수강료,0,500000,1500000,인터넷",
        "2026.11.05 14:00:01,체크카드,문구점,,2000,0,1498000,",
        "2026.11.10 18:30:00,타행이체,라마바학부모,,0,500000,1998000,인터넷",
        "합계,,,," + footerOut + "," + footerIn + ",,");
    return text.getBytes(Charset.forName("MS949"));
  }

  /** 신한은행 모양 XLSX: 거래일자·거래시간이 나뉘고 「(원)」 표기, 상대계좌번호 열이 있다. */
  public static byte[] shinhanStyleXlsx() throws Exception {
    String[] header = {"거래일자", "거래시간", "적요", "출금(원)", "입금(원)", "내용", "잔액(원)", "거래점명", "상대계좌번호"};
    Object[][] body = {
        {"2026-11-02", "10:00:00", "전자금융", 330000, null, "임대료", 2670000, "본점", "111222333444"},
        {"2026-11-25", "11:30:00", "카드대금", 120000, null, "신한카드", 2550000, "본점", null},
        {"2026-11-28", "09:00:00", "이자", null, 1234, "결산이자", 2551234, null, null},
    };
    return xlsx(new String[] {"거래내역 조회", "예금주 시험"}, header, body);
  }

  /** 여신금융협회 카드매출 모양 XLSX: 승인 2건 + 취소 1건. */
  public static byte[] cardSalesXlsx() throws Exception {
    String[] header = {"승인일자", "승인시간", "카드사", "카드번호", "승인번호", "승인구분", "할부", "승인금액", "원거래일자"};
    Object[][] body = {
        {"2026-11-03", "10:15:00", "신한카드", "1234-56**-****-7890", "30001111", "승인", "일시불", 200000, null},
        {"2026-11-04", "11:00:00", "KB국민카드", "9999-88**-****-1111", "30002222", "승인", "03", 300000, null},
        {"2026-11-05", "09:00:00", "신한카드", "1234-56**-****-7890", "30001111", "승인취소", "일시불", -200000, "2026-11-03"},
    };
    return xlsx(new String[] {"가맹점 승인내역 조회"}, header, body);
  }

  /** 카드사 사용내역 모양 CSV(CP949): 이용일자·가맹점명·이용금액, 카드번호 열, 사용 2건 + 취소 1건(음수), 합계 줄. */
  public static byte[] cardUsageCsv() {
    String text = String.join("\r\n",
        "이용내역 조회",
        "조회기간,2026.11.01 ~ 2026.11.30",
        "이용일자,이용카드,가맹점명,이용금액,할부,승인번호,취소여부",
        "2026.11.04,본인 1234-****-****-5678,가나문구,33000,일시불,71110001,",
        "2026.11.12,본인 1234-****-****-5678,다라교재,120000,03,71110002,",
        "2026.11.15,본인 1234-****-****-5678,가나문구,-33000,일시불,71110001,Y",
        "합계,,,120000,,,");
    return text.getBytes(Charset.forName("MS949"));
  }

  /** 홈택스 사업용 신용카드 매입 모양 XLSX: 공급가액·세액·합계, 가맹점사업자번호·공제여부 열. */
  public static byte[] hometaxCardXlsx() throws Exception {
    String[] header = {"승인일자", "카드번호", "가맹점명", "가맹점사업자번호", "공급가액", "세액", "봉사료", "합계", "공제여부"};
    Object[][] body = {
        {"2026-11-04", "1234-****-****-5678", "가나문구", "000-00-00000", 30000, 3000, 0, 33000, "공제"},
        {"2026-11-12", "1234-****-****-5678", "다라교재", "000-00-00001", 109091, 10909, 0, 120000, "공제"},
    };
    return xlsx(new String[] {"사업용 신용카드 사용내역"}, header, body);
  }

  /** 홈택스 전자세금계산서(매입) 모양 CSV: 합계 열 없이 공급가액 + 세액. */
  public static byte[] hometaxTaxInvoiceCsv() {
    String text = String.join("\n",
        "작성일자,승인번호,공급자사업자등록번호,공급자상호,공급받는자사업자등록번호,공급받는자상호,공급가액,세액,분류",
        "2026-11-01,20261101-00000001,000-00-00002,마바임대,000-00-00003,시험학원,300000,30000,일반",
        "2026-11-20,20261120-00000002,000-00-00004,사아인쇄,000-00-00003,시험학원,50000,5000,일반");
    return text.getBytes(StandardCharsets.UTF_8);
  }

  /** 홈택스 현금영수증(매입) 모양 CSV. */
  public static byte[] hometaxCashReceiptCsv() {
    String text = String.join("\n",
        "매출일시,가맹점명,공급가액,부가세,봉사료,총금액,승인번호,발급수단,거래구분",
        "2026-11-07 10:00:00,자차카페,9091,909,0,10000,90000001,휴대전화,승인거래",
        "2026-11-08 11:00:00,자차카페,-9091,-909,0,-10000,90000002,휴대전화,취소거래");
    return text.getBytes(StandardCharsets.UTF_8);
  }

  /** 머리글 이름을 알 수 없는 표. */
  public static byte[] unknownHeaderCsv() {
    return "날,무엇,얼마\n2026-11-01,수강료,500000\n".getBytes(StandardCharsets.UTF_8);
  }

  private static byte[] xlsx(String[] titles, String[] header, Object[][] body) throws Exception {
    try (var wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
      var sheet = wb.createSheet("거래내역");
      int r = 0;
      for (String title : titles) sheet.createRow(r++).createCell(0).setCellValue(title);
      r++;
      var head = sheet.createRow(r++);
      for (int c = 0; c < header.length; c++) head.createCell(c).setCellValue(header[c]);
      for (Object[] values : body) {
        var row = sheet.createRow(r++);
        for (int c = 0; c < values.length; c++) {
          Object v = values[c];
          if (v instanceof Number n) row.createCell(c).setCellValue(n.doubleValue());
          else if (v != null) row.createCell(c).setCellValue(v.toString());
        }
      }
      wb.write(out);
      return out.toByteArray();
    }
  }
}
