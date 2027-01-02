package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Only server-defined labels, ordinal numbers and outcomes reach history. The one exception is the live 「생각 중」 line:
 * its reasoning-summary headline is shown on screen only and replaced by a fixed phrase before anything is saved.
 */
final class CodiToolActivity implements Consumer<String> {
  record Step(int index, String label, String status, String summary) {}
  private static final Map<String,String> LABELS = Map.ofEntries(
      Map.entry("save_parent_notice_draft","학부모 안내문 초안 준비"),
      Map.entry("academy_homepage_draft","홈페이지 작업본 편집"), Map.entry("academy_homepage_read","홈페이지 확인"),
      Map.entry("f2r_tax_filing_pack","세금 신고 자료 준비"), Map.entry("f2r_status_report","2월 신고 숫자 준비"), Map.entry("f2r_vat_report","부가세 계산"), Map.entry("f2r_tax_accountant_pack","세무사 자료 준비"),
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
      Map.entry("codi_past_conversations","지난 대화 찾기"), Map.entry("codi_document_make","한글 문서 만들기"), Map.entry("codi_pending_approvals","승인 대기 확인"),
      Map.entry("browser_open","앱 안 브라우저 열기"), Map.entry("browser_read","웹 페이지 읽기"),
      Map.entry("browser_click","웹 페이지 누르기"), Map.entry("browser_type","웹 페이지 입력"),
      Map.entry("browser_back","웹 페이지 뒤로"), Map.entry("browser_screenshot","웹 페이지 화면 사진"));
  static String knownLabel(String tool) { return LABELS.get(tool); }

  private final Map<String,Step> calls = new LinkedHashMap<>();
  /** 화면에만 보이고 대화 기록(steps)에는 남지 않는 줄(생각 중·도구 준비). */
  private final java.util.Set<String> live = new java.util.HashSet<>();
  private String thinkingShown;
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

  static final String THINKING_STEP = "thinking";
  static final String THINKING_LABEL = "생각 중";
  static final String THINKING_DONE = "생각을 정리했습니다.";
  static final String TOOLS_LABEL = "도구 준비";
  static final String TOOLS_DONE = "도구를 준비했습니다.";
  static final String WEB_LABEL = "웹 검색";
  static final String WEB_DONE = "검색을 마쳤습니다.";
  static final int HEADLINE_CHARS = 80;

  /**
   * 모델이 답 전에 생각하는 동안 「생각 중」 한 줄을 띄운다. summary: 지금까지 받은 생각 요약 글(없으면 빈 줄).
   * 요약의 제목 한 줄만 화면에 잠깐 보이고, 생각이 끝나면 서버 고정 문구로 바뀐다. 이 줄은 대화 기록에 남지 않는다.
   */
  void thinking(String summary) {
    String headline = headline(summary);
    var old = calls.get(THINKING_STEP);
    if (old != null && old.status().equals("running") && headline.equals(thinkingShown)) return;
    thinkingShown = headline;
    live.add(THINKING_STEP);
    progress(THINKING_STEP, THINKING_LABEL, headline, false);
  }

  /** 생각이 끝났다(답 글·도구 호출로 넘어감). 「생각 중」 줄이 돌고 있을 때만 고친다. */
  void thought() {
    var old = calls.get(THINKING_STEP);
    thinkingShown = null;
    if (old != null && old.status().equals("running")) progress(THINKING_STEP, THINKING_LABEL, THINKING_DONE, true);
  }

  /** 화면에만 잠깐 보이는 진행 줄(도구 준비 등). 대화 기록에는 남지 않는다. */
  void liveProgress(String id, String label, String summary, boolean done) {
    live.add(id);
    progress(id, label, summary, done);
  }

  /** 생각 요약 글에서 화면에 보일 제목 한 줄: 마지막 「**제목**」, 없으면 첫 줄. 길면 자른다. */
  static String headline(String summary) {
    if (summary == null || summary.isBlank()) return "";
    String text = summary.strip();
    int close = text.lastIndexOf("**");
    int open = close > 0 ? text.lastIndexOf("**", close - 1) : -1;
    String line = open >= 0 && close > open + 2 ? text.substring(open + 2, close) : text.lines().findFirst().orElse("");
    line = line.replace("**", "").replace('#', ' ').strip();
    return line.length() <= HEADLINE_CHARS ? line : line.substring(0, HEADLINE_CHARS - 1) + "…";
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

  void finish() {
    thought();
    List.copyOf(calls.keySet()).forEach(id -> {
      if (live.contains(id)) {
        var old = calls.get(id);
        if (old.status().equals("running")) progress(id, old.label(), "", true);
      } else result(id, true, "");
    });
  }

  /** 대화 기록에 남길 줄(화면에만 잠깐 보인 생각 중·도구 준비 줄은 뺀다). */
  List<Step> steps() {
    return calls.entrySet().stream().filter(e -> !live.contains(e.getKey())).map(Map.Entry::getValue).toList();
  }
}
