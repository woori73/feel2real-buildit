package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Only server-defined labels, ordinal numbers and outcomes reach the browser or history. */
final class CodiToolActivity implements Consumer<String> {
  record Step(int index, String label, String status, String summary) {}
  private static final Map<String,String> LABELS = Map.ofEntries(
      Map.entry("save_parent_notice_draft","학부모 안내문 초안 준비"),
      Map.entry("academy_homepage_draft","홈페이지 작업본 편집"), Map.entry("academy_homepage_read","홈페이지 확인"),
      Map.entry("f2r_tax_filing_pack","세금 신고 자료 준비"), Map.entry("f2r_tax_accountant_pack","세무사 자료 준비"),
      Map.entry("f2r_pc_task_request","PC 작업 요청"), Map.entry("studio_image","이미지 제작"),
      Map.entry("f2r_tuition_status","수강료 현황 확인"), Map.entry("f2r_ledger_summary","장부 요약 확인"),
      Map.entry("f2r_class_list","반과 수업 확인"), Map.entry("f2r_attendance_check","출결 이력 확인"),
      Map.entry("f2r_student_search","학생 찾기"), Map.entry("f2r_student_book","학생부 확인"),
      Map.entry("f2r_grading_pending","채점 대기 확인"), Map.entry("f2r_grading_photos","채점 자료 확인"),
      Map.entry("f2r_grading_save","채점 초안 준비"), Map.entry("f2r_attendance_mark","출결 초안 준비"),
      Map.entry("f2r_gov_support_list","지원 공고 확인"), Map.entry("get_final_context","시험 범위 확인"),
      Map.entry("f2r_lecture_request","인강 제작 요청 준비"),
      // 했던 일 기록이 「F2R 도구」 대신 무엇을 했는지 읽히게(2026-12-14).
      Map.entry("phone_task","휴대폰 도우미 조작"), Map.entry("phone_screen_read","휴대폰 화면 읽기"),
      Map.entry("phone_ask_device_assistant","휴대폰 비서에게 묻기"), Map.entry("assistant_room_list","비서방 목록 확인"),
      Map.entry("assistant_room_read","비서방 읽기"), Map.entry("assistant_room_post","비서방 글 준비"),
      Map.entry("assistant_task_assign","비서에게 맡기기 준비"), Map.entry("assistant_task_status","맡긴 일 확인"),
      Map.entry("codi_past_conversations","지난 대화 찾기"), Map.entry("codi_pending_approvals","승인 대기 확인"),
      Map.entry("browser_open","앱 안 브라우저 열기"), Map.entry("browser_read","웹 페이지 읽기"),
      Map.entry("browser_click","웹 페이지 누르기"), Map.entry("browser_type","웹 페이지 입력"),
      Map.entry("browser_back","웹 페이지 뒤로"), Map.entry("browser_screenshot","웹 페이지 화면 사진"));
  static String knownLabel(String tool) { return LABELS.get(tool); }

  private final Map<String,Step> calls = new LinkedHashMap<>();
  private final Consumer<String> text;
  private final Consumer<Step> notify;

  CodiToolActivity(Consumer<String> text, Consumer<Step> notify) {
    this.text = text;
    this.notify = notify;
  }

  public void accept(String value) { text.accept(value); }

  void start(String server, String id, String tool) {
    if ((!server.equals("f2r") && !server.equals("wiki")) || calls.containsKey(id)) return;
    var step = new Step(calls.size()+1, LABELS.getOrDefault(tool,"F2R 도구"), "running", "");
    calls.put(id,step);
    notify.accept(step);
  }

  void result(String id, boolean failed, String summary) {
    var old = calls.get(id);
    if (old == null || !old.status().equals("running")) return;
    boolean error = failed || ERROR_RESULT.equals(summary);
    var step = new Step(old.index(), old.label(), error ? "failed" : "done",
        error ? (failed ? "결과를 받지 못했습니다." : ERROR_RESULT) : summary);
    calls.put(id,step);
    notify.accept(step);
  }

  /** 서버가 정한 진행 단계(예: 사진 나눠 읽기). label·summary에는 서버 고정 문구만 넣는다. 같은 id면 같은 줄을 고친다. */
  void progress(String id, String label, String summary, boolean done) {
    var old = calls.get(id);
    var step = new Step(old == null ? calls.size() + 1 : old.index(), label, done ? "done" : "running", summary);
    calls.put(id, step);
    notify.accept(step);
  }

  // Only structural counts may leave this boundary. Never use provider text as a label or summary.
  static String summarize(com.anthropic.models.beta.messages.BetaMcpToolResultBlock result) {
    return summarize(text(result));
  }

  /** Claude 도구 결과의 글(한 덩어리일 때만). 없으면 null. */
  static String text(com.anthropic.models.beta.messages.BetaMcpToolResultBlock result) {
    var content = result._content().asKnown().orElse(null);
    if (content == null) return null;
    return content.string().orElseGet(() -> content.betaMcpToolResultBlock()
        .filter(parts -> parts.size() == 1).flatMap(parts -> parts.getFirst()._text().asKnown()).orElse(""));
  }

  /** 도구 결과 글(공급자 공통)에서 건수만 읽어 서버 고정 문구로. 오류 결과면 실패 문구. */
  static String summarize(String text) {
    if (text == null) return RECEIVED;
    if (reportsError(text)) return ERROR_RESULT;
    if (text.length() <= 65536 && (text.startsWith("{") || text.startsWith("["))) {
      try {
        var data = JSON.readTree(text);
        if (data.isArray()) return count(data.size());
        for (String key : List.of("items", "rows", "classes", "students", "records", "entries", "matches", "drafts",
            "posts", "rooms", "tasks")) {
          if (data.path(key).isArray()) return count(data.get(key).size());
        }
      } catch (com.fasterxml.jackson.core.JsonProcessingException ignored) { /* Unstructured result. */ }
    }
    return RECEIVED;
  }

  static final String RECEIVED = "도구에서 결과를 받았습니다.";
  static final String ERROR_RESULT = "도구가 오류를 돌려주었습니다.";

  /**
   * F2R 도구는 막힌 요청을 MCP 오류가 아니라 정상 결과 {"error": "..."}로 돌려준다(McpGateway). 공급자는 이것을 성공으로 표시하므로
   * 그대로 두면 단계 기록이 「완료」가 되어 다음 턴에 실패가 성공처럼 남는다(2026-12-13 실사용). 맨 위 error 값이 있으면 실패다.
   */
  static boolean reportsError(String text) {
    if (text == null || text.length() > 65536 || !text.stripLeading().startsWith("{")) return false;
    try {
      var data = JSON.readTree(text);
      return data.isObject() && data.hasNonNull("error") && !data.get("error").asText("").isBlank();
    } catch (com.fasterxml.jackson.core.JsonProcessingException ignored) {
      return false;
    }
  }

  private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();
  private static String count(int size) { return size == 0 ? "해당 항목이 없습니다." : "결과 " + size + "건을 확인했습니다."; }

  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiToolActivity.class);
  enum Outcome { COMPLETED, APPROVED, CANCELLED, FAILED }

  static String modelLabel(String model, String provider) {
    return model != null && model.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,79}") ? model : provider;
  }

  static void record(String model, Outcome outcome, int clicks, java.time.Instant started, java.time.Instant end) {
    if (model == null || started == null) return;
    LOG.info("codi_work_result model={} outcome={} clicks={} elapsed_ms={}",
        modelLabel(model, "unknown"), outcome, clicks, Math.max(0, java.time.Duration.between(started, end).toMillis()));
  }

  void finish() { List.copyOf(calls.keySet()).forEach(id -> result(id, true, "")); }
  List<Step> steps() { return List.copyOf(calls.values()); }
}
