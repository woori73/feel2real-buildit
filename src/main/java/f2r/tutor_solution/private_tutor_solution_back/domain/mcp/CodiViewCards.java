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
    LECTURE_STATUS("제작 현황", "완성 알림", "완성되면 알려 줘");

    final String title;
    final Action action;

    Kind(String title, String label, String fill) {
      this.title = title;
      this.action = new Action(label, fill);
    }
  }

  private static final Map<String, Kind> TOOLS =
      Map.of(
          "f2r_attendance_check",
          Kind.ATTENDANCE_VIEW,
          "f2r_tuition_status",
          Kind.TUITION_VIEW,
          "f2r_student_book",
          Kind.GRADING_VIEW,
          "f2r_grading_save",
          Kind.GRADING_VIEW,
          "f2r_ledger_questions",
          Kind.LEDGER_REVIEW,
          "f2r_ledger_summary",
          Kind.LEDGER_VIEW,
          "f2r_gov_support_list",
          Kind.SUPPORT_LIST,
          "f2r_lecture_status",
          Kind.LECTURE_STATUS,
          "f2r_pc_task_list",
          Kind.LECTURE_STATUS);
  public static final String MODEL_HINT =
      "보기 카드가 답 아래에 함께 보인다. 카드의 표를 글로 길게 반복하지 말고 요점만 말하라.";

  static final String CHOICES_TOOL = "codi_show_choices";

  static Map<String, Object> choicesDefinition() {
    return Map.of(
        "name", CHOICES_TOOL,
        "description", "결과를 크게 바꾸는 질문 하나 또는 현실적인 대안을 2~4개 버튼으로 표시합니다. "
            + "질문일 때는 가능한 경우 추천해 달라는 선택지도 넣으세요. 버튼은 입력창만 채웁니다. "
            + "가린 이름과 공개 정보만 쓰고 연락처·계좌·실명·링크는 입력하지 마세요.",
        "inputSchema", Map.of(
            "type", "object",
            "additionalProperties", false,
            "required", List.of("heading", "options"),
            "properties", Map.of(
                "heading", Map.of("type", "string", "maxLength", 100),
                "options", Map.of("type", "array", "minItems", 2, "maxItems", 4,
                    "items", Map.of("type", "string", "maxLength", 80)))),
        "annotations", Map.of("readOnlyHint", true));
  }

  private final Map<String, View> latest = new LinkedHashMap<>();

  boolean showChoices(JsonNode args) {
    var options = args.path("options");
    var heading = choiceText(args.path("heading"), 100);
    if (heading == null || !options.isArray() || options.size() < 2 || options.size() > 4) return false;
    var actions = new LinkedHashSet<Action>();
    for (var option : options) {
      var title = choiceText(option, 80);
      if (title == null || !actions.add(new Action(title, title))) return false;
    }
    latest.put(CHOICES_TOOL, new View("FOLLOW_UP_CHOICES", heading, List.of(), List.of(),
        List.copyOf(actions), null));
    return true;
  }

  private static String choiceText(JsonNode value, int maxLength) {
    if (!value.isTextual()) return null;
    String text = value.asText().strip();
    if (text.isEmpty() || text.length() > maxLength || text.codePoints().anyMatch(Character::isISOControl)
        || !McpRedaction.text(text).equals(text)) return null;
    if (text.contains("://") || text.contains("@")) return null;
    return text;
  }

  public List<View> list() {
    return List.copyOf(latest.values());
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
            new View(kind.name(), kind.title, List.of(), List.of(), List.of(kind.action), sheet));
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
                List.of(kind.action),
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
    for (String group : List.of("open", "done"))
      for (var job : data.path(group)) {
        String stage = STAGES.get(job.path("status").asText(""));
        String phase = stages.path(job.path("jobId").asText("")).asText("");
        if ("제작 중".equals(stage) && Set.of("REVIEW", "REVISE").contains(phase)) stage = "검수";
        if ("제작 중".equals(stage) && "PUBLISH".equals(phase)) stage = "승인 대기";
        if (stage != null) counts.merge(stage, 1L, Long::sum);
      }
    counts.forEach((label, count) -> rows.add(new Row(label, count)));
  }
}
