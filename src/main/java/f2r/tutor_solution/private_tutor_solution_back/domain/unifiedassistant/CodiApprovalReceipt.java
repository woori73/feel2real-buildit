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

  static final String NOTICE_SAVED = "안내문 초안을 저장했습니다.";

  /** 학부모 안내문 승인 결과: 저장 사실과 그 초안을 바로 여는 「카톡으로 보내기」 링크만. */
  static String notice(JsonNode result) {
    String path = noticeSharePath(result);
    return path == null ? NOTICE_SAVED : NOTICE_SAVED + "\n[카톡으로 보내기](" + path + ")";
  }

  static String noticeSharePath(JsonNode result) {
    try {
      if (result.hasNonNull("draftId"))
        return NOTICE_PATH + "?draft=" + UUID.fromString(result.get("draftId").asString(""));
    } catch (IllegalArgumentException invalid) { /* shareUrl below */ }
    try {
      var url = URI.create(result.path("shareUrl").asString(""));
      String query = url.getRawQuery();
      if (NOTICE_PATH.equals(url.getPath()) && query != null && query.startsWith("draft="))
        return NOTICE_PATH + "?draft=" + UUID.fromString(query.substring("draft=".length()));
    } catch (IllegalArgumentException invalid) { /* no share link */ }
    return null;
  }

  private static final String NOTICE_PATH = "/dashboard/parent-notices";

  /**
   * 비서방 링크 승인 결과(assistant_room_invite_link): 만든 사실·이전 링크가 꺼진 사실·만료일, 그리고 링크 한 줄([이름](주소) 형식이라
   * 다시 열어도 남는다). 링크가 안전한 주소가 아니면 링크 줄 없이 다시 만들어 달라는 문장만 둔다.
   */
  static String inviteLink(JsonNode result) {
    String name = result.path("assistantName").asString("").replaceAll("[\\[\\]()<>\\n]", "").strip();
    String room = result.path("roomTitle").asString("").replaceAll("[\\[\\]()<>\\n]", "").strip();
    String url = result.path("inviteUrl").asString("");
    String expires = result.path("expiresAt").asString("");
    var lines = new ArrayList<String>();
    lines.add("「" + name + "」용 비서방 링크를 새로 만들었어요. 같은 이름으로 전에 준 링크는 꺼졌어요.");
    if (expires.length() >= 10) lines.add(expires.substring(0, 10) + "까지 쓸 수 있어요.");
    if (safeUrl(url)) lines.add("[" + (room.isEmpty() ? "비서방" : room) + " 링크](" + url + ")");
    else lines.add("링크를 화면에 보이지 못했어요. 다시 만들어 주세요.");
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
    // 비서들에게 묻기: 대화 화면이 이 줄을 살아 있는 「비서들에게 묻는 중」 칸으로 바꾼다(codi_ask_panel.js).
    values.put("비서들에게 묻는 중", result.path("askPanelUrl").asString(""));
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

  /**
   * 도구 결과의 message에는 사람용 문장과 모델에게 주는 안내가 섞여 올 수 있다(예: 「사용자에게 shareUrl을 주고 … 안내하세요」).
   * 화면에는 사람용 문장만 남긴다: 문장 단위로 보고, 필드 이름·도구 이름·모델 지시가 든 문장은 뺀다.
   */
  static String plain(JsonNode result, String key) {
    String text = result.path(key).asString("").strip();
    if (text.matches("(?s).*(?:[{}<>]|://).*")) return "";
    var kept = new ArrayList<String>();
    for (String sentence : text.split("(?<=[.!?。])\\s+|\\n+")) {
      String part = sentence.strip();
      if (!part.isEmpty() && !modelFacing(part)) kept.add(part);
    }
    return McpRedaction.text(String.join(" ", kept));
  }

  private static final java.util.regex.Pattern MODEL_FACING = java.util.regex.Pattern.compile(
      "[\\[\\]]|(?<![A-Za-z0-9])(?:[a-z][a-z0-9]*[A-Z][A-Za-z0-9]*|[a-z][a-z0-9]*(?:_[a-z0-9]+)+)"
          + "|사용자에게|원장에게|원장님께|안내하세요|호출하세요|부르세요|물으세요|하라고");

  private static final java.util.regex.Pattern LINK_LINE = java.util.regex.Pattern.compile("\\[[^\\]\\n]+\\]\\([^\\s()]+\\)");

  /** 이미 저장된 승인 결과(예전 형식 포함)를 다시 보일 때도 모델용 문장은 빼고 링크 줄은 그대로 둔다. */
  static String stored(String reply) {
    var lines = new ArrayList<String>();
    for (String line : reply.split("\n")) {
      String trimmed = line.strip();
      if (LINK_LINE.matcher(trimmed).matches()) { lines.add(trimmed); continue; }
      var kept = new ArrayList<String>();
      for (String sentence : trimmed.split("(?<=[.!?。])\\s+")) {
        String part = sentence.strip();
        if (!part.isEmpty() && !modelFacing(LINK_LINE.matcher(part).replaceAll(""))) kept.add(part);
      }
      if (!kept.isEmpty()) lines.add(String.join(" ", kept));
    }
    return lines.isEmpty() ? DEFAULT : String.join("\n", lines);
  }

  /** 모델에게 하는 말(필드·도구 이름, 「사용자에게 … 안내하세요」 같은 지시)인가. */
  static boolean modelFacing(String sentence) {
    return MODEL_FACING.matcher(sentence).find();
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
