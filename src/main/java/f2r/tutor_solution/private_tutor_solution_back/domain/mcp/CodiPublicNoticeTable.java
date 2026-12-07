package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.net.URI;
import java.util.Comparator;
import java.util.List;
import tools.jackson.databind.JsonNode;

/** Display the rows actually returned by the authorized tool for a deadline-list request. */
public final class CodiPublicNoticeTable {
  private CodiPublicNoticeTable() {}

  public static boolean requested(String question) {
    return question.strip().matches("(?:정부\\s*지원\\s*)?공고(?:들)?(?:를|는)?\\s*마감(?:일)?\\s*순(?:서)?(?:으로|대로)?(?:\\s*(?:표로|정리|보여|알려|해|주|줘|세요))*[.?!]?");
  }

  static String render(JsonNode result) {
    var items = result.path("items");
    if (!items.isArray()) return null;
    if (items.isEmpty()) return "조회한 조건에 맞는 정부지원 공고가 없습니다.";
    var sorted = items.valueStream()
        .sorted(Comparator.comparing((JsonNode row) -> !row.path("matchedProfiles").valueStream()
                .anyMatch(profile -> "ACADEMY".equals(profile.asText())))
            .thenComparing(row -> row.path("applyEndDate").asText("9999-12-31")))
        .limit(10).toList();
    var table = new StringBuilder("| 사업명 | 대상 | 마감 | 지원 내용 | 확인 필요 | 링크 |\n|---|---|---|---|---|---|");
    for (var row : sorted) {
      var fields = List.of(cell(row,"title"), cell(row,"target"), cell(row,"applyEndDate"),
          cell(row,"summary"), "신청 자격·지역 요건", link(row.path("url").asText("")));
      table.append("\n| ").append(String.join(" | ", fields)).append(" |");
    }
    if (items.size() > sorted.size()) table.append("\n\n총 ").append(items.size())
        .append("건 중 학원 관련 공고를 우선해 ").append(sorted.size()).append("건을 표시했습니다.");
    return table.toString();
  }

  private static String cell(JsonNode row, String field) {
    String text = row.path(field).asText("").replace('|', '｜').replaceAll("\\s+", " ").strip()
        .replace('[', '［').replace(']', '］').replace('*', '＊');
    return text.isEmpty() ? "확인 필요" : text;
  }

  private static String link(String raw) {
    try {
      var uri = URI.create(raw);
      if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getRawUserInfo() == null)
        return "[공고 안내](" + uri.toASCIIString().replace("(", "%28").replace(")", "%29") + ")";
    } catch (IllegalArgumentException ignored) { }
    return "링크 확인 필요";
  }
}
