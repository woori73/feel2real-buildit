package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 지피지기 자료의 영문 내부 표시를 한글로 바꾼다(원장 지시 2026-12-23). 외부 비서가 표시를 답에 그대로 옮겨 적기 때문이다.
 * DB 값은 그대로 두고 내보낼 때만 바꾼다. 모르는 표시는 지우지 않고 그대로 둔다.
 */
final class McpNewstartLabels {
  private McpNewstartLabels() {}

  private static final Map<String, String> SOURCES = Map.ofEntries(
      Map.entry("OFFICIAL_CURRENT", "공식 자료(현재)"),
      Map.entry("OFFICIAL_HISTORICAL", "공식 자료(과거)"),
      Map.entry("AUDIT", "운영자 점검"),
      Map.entry("EBOOK", "전자책"),
      Map.entry("CAFE_ARTICLE", "카페 글"),
      Map.entry("CAFE_COMMENT", "카페 댓글"),
      Map.entry("CASE", "실제 사례"),
      Map.entry("OPERATOR_KNOWLEDGE", "운영자 경험"),
      Map.entry("DERIVED_RULE", "사례에서 정리한 내용"),
      Map.entry("RULE", "운영 정리"),
      Map.entry("CHAT_DISCOVERY", "회원 대화"),
      Map.entry("REQUEST_DISCOVERY", "질문 요청"));

  private static final Map<String, String> CONFIDENCES = Map.of(
      "HIGH", "높음",
      "MEDIUM", "보통",
      "LOW", "낮음",
      "OFFICIAL", "공식 확인",
      "OPERATOR_STATED", "운영자가 말한 내용",
      "INFERENCE", "추론",
      "CASE_SINGLE", "사례 1건",
      "CASE_EXPERIENCE", "실제 경험",
      "UNCONFIRMED_CASE", "결과 확인 안 됨");

  /** 본문·요약·태그에 섞인 표시. 일반 영어 낱말과 헷갈리지 않는 것만 둔다. */
  private static final Map<String, String> TEXT_CODES = Map.ofEntries(
      Map.entry("NOT_CHECKED", "확인 전"),
      Map.entry("NOT_REQUIRED", "확인 불필요"),
      Map.entry("SECURED_DEBT", "담보 채무"),
      Map.entry("MORTGAGE_HOUSE", "주택 담보"),
      Map.entry("PROPERTY_VALUATION", "재산 평가"),
      Map.entry("REGIONAL_DEDUCTION", "지역 공제"),
      Map.entry("STAFF_ANSWER", "운영자 답변"),
      Map.entry("MEMBER_COMMENTER", "댓글 회원"),
      Map.entry("OPERATOR_GUIDE", "운영자 안내"),
      Map.entry("OPERATOR_KNOWLEDGE", "운영자 경험"),
      Map.entry("OPERATOR_PREDICTION", "운영자 예측"),
      Map.entry("DERIVED_RULE", "사례에서 정리한 내용"),
      Map.entry("CAFE_ARTICLE", "카페 글"),
      Map.entry("CAFE_COMMENT", "카페 댓글"),
      Map.entry("RESULT_CONFIRMED", "결과 확인"),
      Map.entry("RESULT_PARTIAL", "결과 일부 확인"),
      Map.entry("CONFLICT_REVIEW", "운영자 검토"),
      Map.entry("NEEDS_CHECK", "확인 필요"));
  private static final Pattern CODE = Pattern.compile("(?<![A-Za-z0-9_])[A-Z]+(?:_[A-Z]+)+(?![A-Za-z0-9_])");

  static String source(String code) {
    return label(SOURCES, code);
  }

  static String confidence(String code) {
    return label(CONFIDENCES, code);
  }

  static String text(String raw) {
    if (raw == null) return null;
    return CODE.matcher(raw).replaceAll(m -> Matcher.quoteReplacement(TEXT_CODES.getOrDefault(m.group(), m.group())));
  }

  private static String label(Map<String, String> labels, String code) {
    return code == null ? null : labels.getOrDefault(code.strip().toUpperCase(Locale.ROOT), code);
  }
}
