package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DailyAttendance;
import java.net.URI;
import java.time.LocalDate;
import java.util.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Collects only display data from authenticated gateway results for one conversation turn. */
public final class CodiViewCards {
  public record Row(String label, Long value, String detail, String url) {
    Row(String label, long value) {
      this(label, value, null, null);
    }
  }

  public record Action(String label, String fill) {}

  public record View(
      String type,
      String title,
      List<Row> rows,
      List<Row> series,
      List<Action> actions,
      @com.fasterxml.jackson.annotation.JsonInclude(
              com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
          DailyAttendance.Sheet attendance) {}

  private enum Kind {
    ATTENDANCE_VIEW("출결", "결석 안내 만들기", "결석 학부모 안내문을 만들어 줘"),
    TUITION_VIEW("수강료 현황", "미납 안내 만들기", "미납 안내 문구를 만들어 줘"),
    GRADING_VIEW("채점 결과", "약점 문제 만들기", "이 결과로 약점 문제를 만들어 줘"),
    LEDGER_VIEW("장부 요약", "세무 자료 준비", "세무사에게 보낼 자료를 묶어 줘"),
    LEDGER_REVIEW("확인할 거래", "추천대로 검토", "추천 근거가 있는 거래를 모아서 승인 전에 보여 줘"),
    SUPPORT_LIST("지원 공고", "신청 준비", "이 공고들의 신청 준비물을 정리해 줘"),
    LECTURE_STATUS("제작 현황", null, null),
    SCREEN_FIND("이 화면입니다", null, null);

    final String title;
    final List<Action> actions;

    Kind(String title, String label, String fill) {
      this.title = title;
      this.actions = label == null ? List.of() : List.of(new Action(label, fill));
    }
  }

  private static final Map<String, Kind> TOOLS =
      Map.ofEntries(
          Map.entry("f2r_attendance_check", Kind.ATTENDANCE_VIEW),
          Map.entry("f2r_tuition_status", Kind.TUITION_VIEW),
          Map.entry("f2r_student_book", Kind.GRADING_VIEW),
          Map.entry("f2r_grading_save", Kind.GRADING_VIEW),
          Map.entry("f2r_ledger_questions", Kind.LEDGER_REVIEW),
          Map.entry("f2r_ledger_summary", Kind.LEDGER_VIEW),
          Map.entry("f2r_gov_support_list", Kind.SUPPORT_LIST),
          Map.entry("f2r_lecture_status", Kind.LECTURE_STATUS),
          Map.entry("f2r_pc_task_list", Kind.LECTURE_STATUS),
          Map.entry(McpGateway.SCREEN_FIND, Kind.SCREEN_FIND));
  public static final String MODEL_HINT =
      "이 결과는 보기 카드(표)로도 답 아래에 함께 보인다.";

  private final Map<String, View> latest = new LinkedHashMap<>();

  public List<View> list() {
    return List.copyOf(latest.values());
  }

  /** 비서방에 영상 올리기 카드의 기본 조각 크기(MB). */
  public static final int ROOM_VIDEO_SPLIT_MB = 30;
  public static final String ROOM_VIDEO_UPLOAD = "ROOM_VIDEO_UPLOAD";

  /**
   * 비서방에 휴대폰 영상 올리기 카드(코디 앱 codi_video_to_room.js가 그린다). 행: 「roomId」(null이면 최근 방)·「splitMb」.
   * 표시 자료만 담는다(파일은 사용자가 카드에서 고른다).
   */
  void roomVideo(String tool, Long roomId, int splitMb) {
    latest.remove(tool);
    latest.put(tool, new View(ROOM_VIDEO_UPLOAD, "비서방에 올리기",
        List.of(new Row("roomId", roomId, null, null), new Row("splitMb", (long) splitMb, null, null)), List.of(), List.of(), null));
  }

  void begin(String tool) {
    latest.remove(tool);
  }

  boolean accept(String tool, Object result, ObjectMapper json) {
    Kind kind = TOOLS.get(tool);
    if (kind == null) return false;
    latest.remove(tool);
    try {
      JsonNode stages = json.createObjectNode();
      if (result instanceof McpCodiApps.Result app) {
        if (tool.equals("f2r_pc_task_list")) stages = json.valueToTree(app.card()).path("stages");
        result = tool.equals("f2r_grading_save") ? app.card() : app.text();
      }
      if (kind == Kind.ATTENDANCE_VIEW && result instanceof DailyAttendance.Sheet sheet) {
        latest.put(
            tool,
            new View(kind.name(), kind.title, List.of(), List.of(), kind.actions, sheet));
        return true;
      }
      JsonNode data = json.valueToTree(result);
      List<Row> rows = new ArrayList<>(), series = new ArrayList<>();
      switch (kind) {
        case ATTENDANCE_VIEW -> attendance(data, rows);
        case TUITION_VIEW -> {
          rows.add(new Row("납부액", number(data, "totalPaid")));
          rows.add(new Row("미납액", number(data, "totalBalance")));
          rows.add(new Row("미납 인원", number(data, "notFullyPaidCount")));
        }
        case GRADING_VIEW -> grading(data, rows);
        case LEDGER_VIEW -> {
          var d = data.path("dashboard");
          var source = d.isObject() ? d : data;
          rows.add(
              new Row(
                  d.isObject() ? "수입" : "분개 수익",
                  number(source, d.isObject() ? "income" : "revenue")));
          rows.add(new Row(d.isObject() ? "지출" : "분개 비용", number(source, "expense")));
          rows.add(
              new Row(
                  d.isObject() ? "남은 돈" : "분개 손익",
                  number(source, d.isObject() ? "profit" : "netIncome")));
          for (var point : d.path("monthly")) {
            String month = java.time.YearMonth.parse(point.path("month").asText()).toString();
            series.add(new Row(month, number(point, "profit")));
          }
        }
        case LEDGER_REVIEW -> {
          rows.add(new Row(data.path("monthLabel").asText(data.path("month").asText()) + " 거래 " + number(data,"total") + "건", null,
              "자동 정리 " + number(data,"autoReady") + "건 · 확인 필요 " + number(data,"needsCheck") + "건", null));
          for (var item : data.path("questions")) {
            var label = item.path("suggested").path("label").asText("");
            rows.add(new Row(item.path("date").asText() + " · " + item.path("merchant").asText(),
                number(item,"amount"), (label.isEmpty() ? "" : "추천 " + label + " · ") + item.path("reason").asText(),null));
          }
          rows.add(new Row("승인 전 저장 0건",null,"승인 전에는 장부에 아무것도 저장되지 않습니다.",null));
        }
        case SUPPORT_LIST -> notices(data, rows);
        case LECTURE_STATUS -> progress(data, stages, rows);
        case SCREEN_FIND -> screens(data, rows);
      }
      if (!rows.isEmpty()
          || (kind == Kind.SUPPORT_LIST && data.path("items").isArray())
          || (kind == Kind.LECTURE_STATUS
              && data.path("open").isArray()
              && data.path("open").isEmpty()))
        latest.put(
            tool,
            new View(
                kind.name(),
                kind.title,
                List.copyOf(rows),
                List.copyOf(series),
                kind == Kind.LECTURE_STATUS ? progressActions(rows) : kind.actions,
                null));
    } catch (RuntimeException invalidResult) {
      // Optional presentation must never interrupt the answer. Payloads may include private fields.
    }
    return latest.containsKey(tool);
  }

  private static long number(JsonNode n, String key) {
    var value = n.path(key);
    if (!value.isNumber()) throw new IllegalArgumentException();
    long number = value.decimalValue().longValueExact();
    if (number < -9007199254740991L || number > 9007199254740991L)
      throw new IllegalArgumentException();
    return number;
  }

  private static final Map<String, String> EVENTS =
      Map.of(
          "CHECK_IN", "등원", "ABSENT", "결석", "LATE", "지각", "EARLY_LEAVE", "조퇴", "CHECK_OUT", "하원");

  private static void attendance(JsonNode data, List<Row> rows) {
    if (!data.path("events").isArray()) return;
    LocalDate day = LocalDate.parse(data.path("date").asText());
    Map<String, Long> counts = new LinkedHashMap<>();
    for (var event : data.path("events")) {
      String label = EVENTS.get(event.path("eventType").asText(""));
      if (label != null) counts.merge(label, 1L, Long::sum);
    }
    String masked = data.path("displayName").asText("");
    String date = day.toString();
    counts.forEach(
        (label, count) ->
            rows.add(
                new Row(
                    label + " 기록",
                    count,
                    label.equals("결석") && masked.matches("[가-힣]?○{1,8}[가-힣]?")
                        ? date + " · " + masked
                        : date,
                    null)));
    if (data.path("events").isEmpty()) rows.add(new Row("조회한 학생의 출결 기록", 0L, day.toString(), null));
  }

  private static final Set<String> TOPICS =
      Set.of(
          "어휘", "문법", "독해", "서술형", "듣기", "작문", "계산", "도형", "함수", "확률", "논술", "개념", "문장 구조",
          "분류 없음");

  private static void grading(JsonNode data, List<Row> rows) {
    // Topics and question labels can be entered by a person. Never echo free text.
    Map<String, Long> topics = new LinkedHashMap<>();
    for (var entry : data.path("wrongTopics")) {
      var label = entry.path("topic").asText("");
      topics.merge(
          TOPICS.contains(label) ? label : "기타 유형", number(entry, "count"), Math::addExact);
    }
    var grades = data.path("gradings");
    if (grades.isArray() && !grades.isEmpty()) data = grades.get(0);
    if (data.hasNonNull("correctCount") && data.hasNonNull("totalCount")) {
      long correct = number(data, "correctCount"), total = number(data, "totalCount");
      if (correct < 0 || total < correct) throw new IllegalArgumentException();
      rows.add(new Row("정답", correct));
      rows.add(new Row("문항", total));
    }
    var wrong = new ArrayList<String>();
    boolean aggregate = topics.isEmpty();
    for (var item : data.path("wrongItems")) {
      String no = item.path("no").asText("");
      if (no.matches("[1-9][0-9]{0,2}(?:-[1-9][0-9]?)?")) wrong.add(no);
      if (aggregate) {
        String label = item.path("topic").asText("");
        topics.merge(TOPICS.contains(label) ? label : "기타 유형", 1L, Long::sum);
      }
    }
    topics.forEach((label, count) -> rows.add(new Row(label + " 오답", count)));
    if (!wrong.isEmpty()) rows.add(new Row("틀린 번호", null, String.join(", ", wrong), null));
  }

  private static String publicText(JsonNode item, String key) {
    String text = item.path(key).asText("").strip();
    if (text.length() > 200 || text.matches("(?s).*([<>@]|https?://|[0-9](?:[ .-]*[0-9]){6,}).*"))
      return "";
    return text;
  }

  private static String officialUrl(String raw) {
    try {
      URI uri = URI.create(raw);
      if ("https".equals(uri.getScheme())
          && Set.of("www.bizinfo.go.kr", "bizinfo.go.kr").contains(uri.getHost())
          && uri.getRawUserInfo() == null
          && uri.getPort() == -1
          && uri.getFragment() == null
          && uri.getPath().equals("/web/lay1/bbs/S1T122C128/AS/74/view.do")
          && Objects.toString(uri.getRawQuery(), "").matches("pblancId=PBLN_[0-9]{8,20}"))
        return uri.toASCIIString();
    } catch (RuntimeException invalid) {
      /* no link */
    }
    return null;
  }

  private static void notices(JsonNode data, List<Row> rows) {
    var items = data.path("items");
    if (!items.isArray()) return;
    items
        .valueStream()
        .sorted(Comparator.comparing(n -> n.path("applyEndDate").asText("9999-12-31")))
        .forEach(
            item -> {
              String title = publicText(item, "title");
              if (title.isBlank()) return;
              String date =
                  item.hasNonNull("applyEndDate")
                      ? LocalDate.parse(item.path("applyEndDate").asText()).toString()
                      : "마감일 확인 필요";
              String target = publicText(item, "target");
              rows.add(
                  new Row(
                      title,
                      null,
                      target.isBlank() ? date : date + " · " + target,
                      officialUrl(item.path("url").asText(""))));
            });
  }

  private static final Map<String, String> STAGES =
      Map.ofEntries(
          Map.entry("queued", "접수"),
          Map.entry("review_required", "승인 대기"),
          Map.entry("approved", "제작 대기"),
          Map.entry("conti", "콘티"),
          Map.entry("running", "제작 중"),
          Map.entry("completed", "완료"),
          Map.entry("failed", "실패"),
          Map.entry("cancelled", "취소"),
          Map.entry("expired", "만료"),
          Map.entry("rejected", "반려"));

  private static void progress(JsonNode data, JsonNode stages, List<Row> rows) {
    if (data.hasNonNull("status")) {
      String stage = STAGES.get(data.path("status").asText());
      if (stage != null) rows.add(new Row("현재 단계", null, stage, null));
      return;
    }
    Map<String, Long> counts = new LinkedHashMap<>();
    List<Row> failures = new ArrayList<>();
    for (String group : List.of("open", "done"))
      for (var job : data.path(group)) {
        String stage = STAGES.get(job.path("status").asText(""));
        String phase = stages.path(job.path("jobId").asText("")).asText("");
        if ("제작 중".equals(stage) && Set.of("REVIEW", "REVISE").contains(phase)) stage = "검수";
        if ("제작 중".equals(stage) && "PUBLISH".equals(phase)) stage = "승인 대기";
        if (stage != null) counts.merge(stage, 1L, Long::sum);
        // 실패는 숫자만으로는 무엇이 왜 안 됐는지 알 수 없다(원장 2026-12-11): 무엇을 만들던 작업인지와 이유 한 줄.
        if ("실패".equals(stage) && failures.size() < 3)
          failures.add(new Row(FAILED_JOB, null, jobLine(job, true), null));
      }
    counts.forEach((label, count) -> rows.add(new Row(label, count)));
    rows.addAll(failures);
  }

  /** 실패한 작업 한 줄의 label. 화면(codi_view_cards.js)이 이 줄을 「실패한 작업」 목록으로 그린다. */
  static final String FAILED_JOB = "실패한 작업";

  private static final Map<String, String> JOB_TYPES =
      Map.of(
          "WORKSHEET", "학습지", "EXPECTED", "예상문제", "JIKBO", "직보", "WEEKLY", "주간 시험지", "OTHER", "기타 자료",
          "HIT_REPORT", "적중률 리포트");

  /** 「예상문제 · 가명중 2학년 기말 · 이유」. 사람이 쓴 글은 publicText로 거르고 짧게 자른다. */
  static String jobLine(JsonNode job, boolean withReason) {
    List<String> parts = new ArrayList<>();
    parts.add(JOB_TYPES.getOrDefault(job.path("type").asText(""), "문제제작"));
    var exam = job.path("exam");
    String target =
        String.join(
                " ",
                publicText(exam, "school"),
                publicText(exam, "grade"),
                publicText(exam, "semester"),
                publicText(exam, "exam"))
            .replaceAll("\\s+", " ")
            .strip();
    if (!target.isEmpty()) parts.add(clip(target, 40));
    if (withReason) {
      String reason = publicText(job, "error");
      parts.add(reason.isEmpty() ? "이유 기록 없음" : "이유: " + clip(reason, 80));
    }
    return String.join(" · ", parts);
  }

  private static String clip(String text, int max) {
    return text.length() <= max ? text : text.substring(0, max - 1) + "…";
  }

  /** 다음 일: 실패가 있으면 다시 맡기기, 아직 진행 중이면 완성 알림, 모두 끝났으면 단추 없음. */
  private static List<Action> progressActions(List<Row> rows) {
    boolean failed = rows.stream().anyMatch(r -> FAILED_JOB.equals(r.label()));
    boolean open =
        rows.stream()
            .anyMatch(
                r ->
                    r.value() != null && r.value() > 0
                        && Set.of("접수", "승인 대기", "제작 대기", "콘티", "제작 중", "검수").contains(r.label())
                    || "현재 단계".equals(r.label())
                        && !Set.of("완료", "실패", "취소", "만료", "반려").contains(r.detail()));
    List<Action> out = new ArrayList<>();
    if (failed) out.add(new Action("실패한 작업 다시 맡기기", "실패한 문제제작 작업의 이유를 확인하고 고쳐서 다시 맡겨 줘"));
    if (open) out.add(new Action("완성 알림", "완성되면 알려 줘"));
    return List.copyOf(out);
  }

  /** 화면 찾기: 이름·하는 일과 같은 사이트 안 주소만 담는다(화면 목록은 고정 데이터). */
  private static void screens(JsonNode data, List<Row> rows) {
    for (var item : data.path("screens")) {
      String path = item.path("path").asText("");
      if (!path.matches("/(?!/)[A-Za-z0-9._~/%?=&-]*")) continue;
      rows.add(new Row(item.path("name").asText(""), null, item.path("purpose").asText(""), path));
      if (rows.size() == 3) return;
    }
  }
}
