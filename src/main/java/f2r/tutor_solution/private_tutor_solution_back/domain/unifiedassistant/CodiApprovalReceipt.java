package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import java.net.URI;
import java.util.*;
import tools.jackson.databind.JsonNode;

/** Only the public message, status and navigation fields of an approved operation enter chat. */
final class CodiApprovalReceipt {
  static final String DEFAULT = "승인한 요청을 처리했습니다.";
  private static final Map<String,String> STATUS = Map.ofEntries(
      Map.entry("DRAFT","초안"), Map.entry("PENDING","대기 중"), Map.entry("QUEUED","대기 중"),
      Map.entry("PROCESSING","처리 중"), Map.entry("COMPLETED","완료"), Map.entry("SUCCESS","완료"),
      Map.entry("SAVED","저장됨"), Map.entry("APPROVED","승인됨"), Map.entry("FAILED","실패"),
      Map.entry("CANCELLED","취소됨"));

  static String format(JsonNode result) {
    String message = plain(result, "message"), status = plain(result, "status");
    var lines = new ArrayList<String>();
    if (!message.isEmpty()) lines.add(message);
    if (!status.isEmpty()) lines.add("상태 · " + STATUS.getOrDefault(status, status));
    if (lines.isEmpty()) lines.add(DEFAULT);
    lines.addAll(links(result));
    return String.join("\n", lines);
  }

  static String recorded(JsonNode result) {
    var lines = new ArrayList<String>();
    lines.add("승인한 내용을 기록했습니다.");
    lines.addAll(links(result));
    return String.join("\n", lines);
  }

  private static List<String> links(JsonNode result) {
    var values = new LinkedHashMap<String,String>();
    values.put("카톡 공유 화면 열기", result.path("sendPageUrl").asString(""));
    values.put("공유 화면 열기", result.path("shareUrl").asString(""));
    values.put("대시보드 열기", result.path("dashboardUrl").asString(""));
    values.put("결과 열기", result.path("url").asString(""));
    var details = result.path("result");
    values.put("후속 작업 화면 열기", details.path("linkUrl").asString(""));
    values.put("학생부 열기", details.path("bookUrl").asString(""));
    values.put("학생 초대 화면 열기", details.path("inviteCardUrl").asString(""));
    var seen = new HashSet<String>();
    var lines = new ArrayList<String>();
    values.forEach((label, url) -> {
      if (safeUrl(url) && seen.add(url)) lines.add("[" + label + "](" + url + ")");
    });
    return lines;
  }

  private static String plain(JsonNode result, String key) {
    String text = result.path(key).asString("").strip();
    if (text.matches("(?s).*(?:[{}<>\\[\\]]|\\b(?:requestId|planHash|[a-z]+(?:_[a-z0-9]+)+)\\b|://).*")) return "";
    return McpRedaction.text(text);
  }

  private static boolean safeUrl(String value) {
    if (value.isBlank() || value.matches("(?s).*[\\s()\\\\\\[\\]<>].*") || value.startsWith("//")) return false;
    try {
      var url = URI.create(value);
      return value.startsWith("/") || ("https".equalsIgnoreCase(url.getScheme())
          && url.getHost() != null && url.getRawUserInfo() == null);
    } catch (IllegalArgumentException invalid) {
      return false;
    }
  }
}
