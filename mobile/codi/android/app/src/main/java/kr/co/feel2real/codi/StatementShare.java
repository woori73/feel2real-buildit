package kr.co.feel2real.codi;

/** 다른 앱에서 공유받은 문서(은행·카드 거래내역 엑셀·CSV, PDF)의 형식. 코디 대화 첨부로 붙인다. */
final class StatementShare {
  /** 은행 앱이 보내는 거래내역 파일 한도. 서버도 같은 한도로 읽는다. */
  static final int MAX_BYTES = 10 * 1024 * 1024;

  private StatementShare() {}

  /** 공유 MIME 형식 → 파일 확장자. 받지 않는 형식이면 null. */
  static String extension(String mime) {
    if (mime == null) return null;
    return switch (mime) {
      case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx";
      case "application/vnd.ms-excel" -> "xls";
      case "text/csv", "text/comma-separated-values" -> "csv";
      case "application/pdf" -> "pdf";
      default -> null;
    };
  }
}
