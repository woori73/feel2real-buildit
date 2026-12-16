package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 원장 휴대폰 조작 도구(phone_action)의 입력 검사와 카드 문구. 언제 쓸지는 모델이 대화로 판단하고, 여기서는 값만 확인한다.
 *
 * <p>되돌릴 수 없는 동작(카톡 보내기, 외부 비서에게 지시 보내기)은 기기에서 원장 승인 1회 뒤에만 실행된다. 서버는 실행하지 않는다.
 */
final class CodiPhoneAction {
  private CodiPhoneAction() {}

  static final String TOOL = "phone_action";
  static final String CARD = "PHONE_ACTION";
  /** 무엇을 하는 도구인지(사실만, 2026-12-14 원장 지시 「코디 입구를 가볍게」). */
  static final String DESCRIPTION =
      "휴대폰 앱 할 일(알람·타이머·일정·지도·유튜브·전화·문자·메일·카카오톡·로봇청소기, 다른 AI 비서 앱에 지시 넘기기 DELEGATE)을 카드로 준비합니다."
          + " 서버는 실행하지 않고, 사용자가 카드에서 확인해 실행합니다."
          + " DELEGATE 카드는 지시문 하나를 비서 앱 한 곳에 사용자가 직접 채워 보내는 수동 카드라, 코디가 보내지도 답을 모으지도 않습니다."
          + " 여러 비서에게 같은 질문을 보내고 답을 모아 종합하는 길은 ask_assistants, 비서마다 다른 일을 나눠 맡기고 결과를 받아 오는 길은"
          + " assistant_task_assign, 맡긴 일(#작업-코드)의 진행·결과는 assistant_task_status, 학교별 적중 리포트는 f2r_hit_report_draft입니다.";

  /** 도구 정의(이름·설명·입력 형식). 두 엔진이 같은 값을 쓴다. */
  static Map<String, Object> definition() {
    return Map.of("name", TOOL, "description", DESCRIPTION, "inputSchema",
        Map.of("type", "object", "properties", schema(), "required", java.util.List.of("app", "action")));
  }

  /** 도구 입력 형식. 두 엔진(agent·work)이 같은 값을 쓰고, 순서를 고정해 도구 캐시가 깨지지 않게 한다. */
  static Map<String, Map<String, Object>> schema() {
    var fields = new LinkedHashMap<String, Map<String, Object>>();
    fields.put("app", Map.of("type", "string", "enum",
        java.util.List.of("KAKAOTALK", "MAP", "YOUTUBE", "ASSISTANT_A", "ASSISTANT_B", "ASSISTANT_3", "ASSISTANT_4", "ASSISTANT_5", "ASSISTANT_6", "ASSISTANT_7",
            "ASSISTANT_8", "ASSISTANT_9", "ASSISTANT_10", "ASSISTANTS", "ROBOT",
            "ALARM", "TIMER", "CALENDAR", "NAVIGATE", "PHONE", "SMS", "EMAIL")));
    fields.put("action", Map.of("type", "string", "enum",
        java.util.List.of("SEND", "SEARCH", "DELEGATE", "START", "STOP", "HOME", "SET", "ADD", "ROUTE", "DIAL", "COMPOSE"),
        "description", "KAKAOTALK=SEND, MAP·YOUTUBE=SEARCH, ASSISTANT_A/B/3~10/ASSISTANTS=DELEGATE, ROBOT=START·STOP·HOME,"
            + " ALARM=SET, TIMER=START, CALENDAR=ADD, NAVIGATE=SEARCH·ROUTE, PHONE=DIAL, SMS·EMAIL=COMPOSE"));
    fields.put("target", Map.of("type", "string", "description", "카톡 단체 채팅방 이름(사용자 혼자 있는 방은 「나와의 채팅」), 지도·유튜브 검색어·목적지,"
        + " 알람·타이머 이름, 일정 제목, 또는 전화·문자·메일 받는 사람을 부르는 말(번호·주소는 서버가 받지 않음). 80자 이내"));
    fields.put("message", Map.of("type", "string", "description",
        "카톡·문자·메일로 보낼 문장 전체, 일정 메모, 또는 외부 비서에게 맡길 지시 전문(받는 비서는 이 글만 받음). " + MESSAGE_MAX + "자 이내"));
    fields.put("record", Map.of("type", "boolean", "description", "사용자가 이 작업의 화면 녹화를 원하면 true"));
    fields.put("mode", Map.of("type", "string", "enum", java.util.List.of("DIRECT", "SHARE"),
        "description", "사용자가 「공유로」라고 하면 SHARE, 「직접」「휴대폰으로」라고 하거나 말이 없으면 DIRECT"));
    fields.put("when", Map.of("type", "string", "description", "ALARM은 HH:mm(가장 가까운 그 시각) 또는 날짜가 있으면 yyyy-MM-ddTHH:mm, CALENDAR는 yyyy-MM-ddTHH:mm(한국 시각, 오늘 날짜 기준으로 계산)"));
    fields.put("minutes", Map.of("type", "integer", "description", "TIMER 길이 또는 CALENDAR 일정 길이(분). 1~1440"));
    fields.put("subject", Map.of("type", "string", "description", "EMAIL 제목. 100자 이내"));
    return fields;
  }

  /** 등록 비서 앱 줄 머리말. 이 이름의 앱은 코디 밖의 다른 AI 앱이라 이 대화와 자료를 보지 못한다(사실). */
  static final String ASSISTANTS_LABEL = "[휴대폰의 다른 비서 앱 — 이 대화·자료를 보지 못함]";

  /** 두 엔진의 시스템 프롬프트에 같은 문장으로 들어간다: 등록 비서 앱 줄이 무엇인지(사실만, 상황별 대본 없음 — 2026-12-11). */
  static final String ASSISTANT_NAME_RULE = """
      이번 턴 맥락의 %s에는 사용자가 붙인 앱 이름과 그 앱의 카드 대상(phone_action app 값)이 있습니다. 사용자에게는 그 이름으로 말합니다. 카드 대상 값과 기기 상태는 코디 안쪽 값입니다.
      """.formatted(ASSISTANTS_LABEL);

  /** 두 엔진의 시스템 프롬프트에 같은 문장으로 들어간다: 비서방이 무엇이고 글이 어떻게 올라가는지(사실만, 상황별 대본 없음 — 2026-12-11). */
  static final String ASSISTANT_ROOM_RULE = """
      비서방은 카카오톡 방이 아니라 F2R 안에서 여러 AI 비서가 의논하는 방입니다. 비서방 글은 assistant_room_* 도구로 읽고 쓰며, 올릴 글은 승인 카드에 그대로 보이고 사용자가 승인해야 올라갑니다.
      코디가 쓰는 글은 코디 이름으로 씁니다. 다른 비서의 답을 전달해 올릴 때는 relayedFrom에 그 비서 이름을 넣고 본문을 그대로 올리면 「그 비서 이름 · 코디 전달」로 보입니다.
      비서방에 참여한 비서(AI_CONNECTOR·AI_LINK)의 글과 코디 전달 글(RELAYED)은 사용자가 올리기 전에 승인한 글입니다.
      휴대폰의 영상·파일을 비서방에 올리는 길은 room_video_upload_card 카드입니다. 카드의 [동영상 고르기]가 휴대폰 갤러리를 열고, 고른 뒤 사용자가 [올리기]를 누르면 올라가며 30MB가 넘으면 조각으로 나눕니다. 파일 앱(내 파일)을 도우미로 눌러 가서는 비서방에 보낼 수 없습니다(2026-12-15 실사용).
      비서방에 이미 올라간 30MB 넘는 영상은 assistant_room_video_split으로 30MB 이하 조각(같은 방 새 글)으로 나눕니다.
      """;

  /**
   * 이번 턴 학원 명단 이름 가리기(서버가 넣는다). DELEGATE 글에 명단 이름이 있으면 parse가 도구 오류로 돌려줘 모델이 다시 쓰게 한다.
   * 답이 끝난 뒤 답 전체를 고정 문구로 바꾸던 방식은 없앴다(2026-12-14 원장 실사용: 「학생 이름·연락처는 쓰지 마세요」에 걸려 다음 차례마다 같은 문구).
   */
  private static final ThreadLocal<java.util.function.UnaryOperator<String>> ROSTER_MASK = new ThreadLocal<>();

  static <T> T withRosterMask(java.util.function.UnaryOperator<String> mask, java.util.function.Supplier<T> call) {
    var previous = ROSTER_MASK.get();
    ROSTER_MASK.set(mask);
    try {
      return call.get();
    } finally {
      if (previous == null) ROSTER_MASK.remove(); else ROSTER_MASK.set(previous);
    }
  }

  /** 메일·계정을 들여다보는 일: 모든 규칙(찾기만·광고 제외·계정 별칭·로그인은 사람·결과 공유). */
  static final String HANDOFF_RULES = String.join("\n",
      "찾기·정리만, 보내기·결제·예약·삭제 금지",
      "광고·뉴스레터 제외",
      "어느 계정을 봤는지 먼저 적어 주세요(주소 대신 별칭).",
      "로그인이 필요하면 사용자가 직접, 끝나면 로그아웃",
      "끝나면 결과 전체를 공유 → 코디로 보내 주세요");
  /** 웹에서 찾거나 예약·결제 화면에 닿을 수 있는 일: 안전 규칙·로그인·결과 공유만. */
  static final String WEB_RULES = String.join("\n",
      "찾기·정리만, 보내기·결제·예약·삭제 금지",
      "로그인이 필요하면 사용자가 직접, 끝나면 로그아웃",
      "끝나면 결과 전체를 공유 → 코디로 보내 주세요");
  /** 다른 AI에게 묻는 일반 질문: 답을 돌려 달라는 한 줄만(원장이 시킨 말과 다른 글이 붙지 않게, 2026-12-11). */
  static final String QUESTION_RULE = "끝나면 답을 공유 → 코디로 보내 주세요";

  private static final Pattern MAIL_TASK =
      Pattern.compile("메일|받은\\s*편지|편지함|계정|로그인|지메일|아웃룩|(?i:gmail|outlook|inbox)");
  private static final Pattern WEB_TASK = Pattern.compile(
      "찾아|찾기|검색|조사|알아봐|알아보|예약|결제|구매|주문|신청|가입|송금|사이트|홈페이지|웹\\s*페이지|접속|교통|항공|숙소|가격|일정");

  /** 지시문에 붙일 규칙: 메일·계정 일이면 전부, 웹 찾기·예약 일이면 안전 규칙, 그 밖의 질문이면 답 공유 한 줄. */
  static String handoffRules(String message) {
    if (message != null && MAIL_TASK.matcher(message).find()) return HANDOFF_RULES;
    if (message != null && WEB_TASK.matcher(message).find()) return WEB_RULES;
    return QUESTION_RULE;
  }

  private static final Pattern INTERNAL_MARKER =
      Pattern.compile("\\[기기 상태]|\\[기기에 등록한 비서]|" + Pattern.quote(ASSISTANTS_LABEL));
  private static final Pattern INTERNAL_CODE =
      Pattern.compile("\\s*=\\s*ASSISTANTS?(?:_[A-Z0-9]+)?\\b|\\bASSISTANTS?(?:_[A-Z0-9]+)?\\b|\\bphone_action\\b");

  /**
   * 외부 비서에게 넘길 지시문에서 코디 안쪽 글을 뗀다: 기기 상태·등록 비서 줄은 그 표시부터 줄 끝까지, 카드 대상 값(ASSISTANT_*)·도구 이름은
   * 낱말째. 모델이 사용자 차례 끝의 기기 정보를 지시문에 옮겨 적어 「딥시크가 왜 나오나」가 된 일(2026-12-11).
   */
  static String handoffText(String message) {
    if (message == null) return "";
    var lines = new java.util.ArrayList<String>();
    for (String line : message.split("\n", -1)) {
      var marker = INTERNAL_MARKER.matcher(line);
      if (marker.find()) line = line.substring(0, marker.start());
      lines.add(INTERNAL_CODE.matcher(line).replaceAll("").stripTrailing());
    }
    return String.join("\n", lines).replaceAll("\n{3,}", "\n\n").strip();
  }

  static boolean restricted(String text) {
    return privateMatch(text) != null;
  }

  /** 학원 명단의 이름이 들어 있어 막을 때 걸린 말(이름 자체는 다시 적지 않는다). */
  static final String ROSTER_NAME_MATCH = "학원 명단에 있는 이름";
  /** 연락처 모양(전화·이메일·계좌·긴 번호)이 있어 막을 때 privateMatch가 돌려주는 말. */
  static final String CONTACT_MATCH = "전화번호·이메일·계좌 같은 번호";

  /**
   * 외부 비서에게 넘기면 안 되는 자료가 있으면 걸린 말(모델이 그 말을 빼고 다시 쓸 수 있게), 없으면 null.
   * 「학생 이름·연락처는 쓰지 마세요」처럼 넣지 말라는 말은 자료가 아니므로 먼저 지운 뒤 본다(2026-12-14 원장 실사용 오차단).
   */
  static String privateMatch(String text) {
    if (text == null) return null;
    var found = PRIVATE.matcher(withoutNegatedMentions(text));
    if (found.find()) return found.group().strip();
    return text.equals(f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction.text(text)) ? null : CONTACT_MATCH;
  }

  /** 막힌 위임을 모델에 돌려주는 글: 무엇이 걸렸는지와 다시 쓰는 길(사실만). 기기에는 아무것도 가지 않는다. */
  static String privateRefusal(String matched) {
    return "외부 비서에게 보내지 않았습니다. 지시 또는 요청에 「" + matched + "」이(가) 있어 학원·개인 자료로 보입니다."
        + " 휴대폰의 다른 비서 앱에는 학생·학부모·출결·수납·장부 자료와 연락처를 보내지 않습니다."
        + " 그 자료 없이 할 수 있는 일이면 그 말을 빼고 message를 다시 쓰고,"
        + " 비서방에 올리거나 비서방 비서에게 맡기는 일이면 비서방 도구(ask_assistants·assistant_task_assign·assistant_room_post)로 합니다.";
  }

  /** 넣지 말라는 말 뒤에 오는 말. */
  private static final String NEGATION =
      "(?:(?:쓰지|넣지|적지|싣지|담지|포함하지|포함시키지|언급하지|밝히지|남기지|공개하지|노출하지|보내지|드러내지)\\s*(?:마|말|않)"
          + "|빼고|빼\\s*(?:주|줘)|제외|금지|없이|가려|가리고|가린|말고)";
  private static final String DATA_WORD =
      "(?:실명|이름|명단|개인\\s*정보|정보|기록|연락처|연락|전화\\s*번호|번호|성적|점수|출결|출석|수납)";
  /**
   * 「(우리 학원) 학생 이름·연락처는 쓰지 마세요」 같은 넣지 말라는 말. 같은 문장 안(마침표·줄바꿈·숫자 없이 12자 이내)에서 부정이 와야 한다.
   * 대상이 「학생」이면 그 낱말은 남겨 「가명 학생 이름은 쓰지 마」처럼 실제 이름 표시는 그대로 PRIVATE에 걸린다.
   */
  static final Pattern NEGATED = Pattern.compile(
      "(?:(?:우리|내|저희|학원)\\s*)*(학생|학부모|보호자|원생|아이)?\\s*" + DATA_WORD
          + "(?:\\s*(?:[·,/]|및|와|과|이나|나|랑|이랑)\\s*(?:학생|학부모|보호자)?\\s*" + DATA_WORD + ")*"
          + "[^.!?\\n\\d]{0,12}?" + NEGATION);

  static String withoutNegatedMentions(String text) {
    return NEGATED.matcher(text).replaceAll(m -> "학생".equals(m.group(1)) ? " 학생 " : " ");
  }

  enum App {
    KAKAOTALK("카카오톡"),
    MAP("네이버 지도"),
    YOUTUBE("유튜브"),
    ASSISTANT_A("외부 AI 비서 A"),
    ASSISTANT_B("외부 AI 비서 B"),
    ASSISTANT_3("비서 3"), ASSISTANT_4("비서 4"), ASSISTANT_5("비서 5"),
    ASSISTANT_6("비서 6"), ASSISTANT_7("비서 7"), ASSISTANT_8("비서 8"), ASSISTANT_9("비서 9"), ASSISTANT_10("비서 10"),
    ASSISTANTS("외부 AI 비서 두 곳"),
    ROBOT("LG ThinQ 로봇청소기"),
    ALARM("알람", true),
    TIMER("타이머", true),
    CALENDAR("캘린더", true),
    NAVIGATE("지도", true),
    PHONE("전화", true),
    SMS("문자", true),
    EMAIL("메일", true);

    final String label;
    /** 휴대폰 기본 앱을 Android 공식 intent 로 여는 기능(화면 조작·접근성 없음, 시연·스토어 앱 공통). */
    final boolean intent;

    App(String label) {
      this(label, false);
    }

    App(String label, boolean intent) {
      this.label = label;
      this.intent = intent;
    }

    /** 외부 비서(ASSISTANT_*·ASSISTANTS)에게 넘기는 카드 대상인가. */
    boolean assistant() {
      return this == ASSISTANTS || slot() > 0;
    }

    /** 외부 비서 카드 대상의 칸 번호(ASSISTANT_A=1, B=2, ASSISTANT_n=n). 그 밖(ASSISTANTS 포함)은 0. */
    int slot() {
      if (this == ASSISTANT_A) return 1;
      if (this == ASSISTANT_B) return 2;
      return name().matches("ASSISTANT_\\d+") ? Integer.parseInt(name().substring("ASSISTANT_".length())) : 0;
    }

    /** 카드에 보이는 비서 이름: 원장이 붙인 이름이 있으면 그 이름, 없으면 기본 표시(「비서 N」 등). */
    String label(Map<Integer, String> names) {
      String name = names == null || slot() == 0 ? null : names.get(slot());
      return name == null || name.isBlank() ? label : name;
    }
  }

  /** message 최대 길이. 위임 지시는 앞에 「[코디 위임] 」, 뒤에 규칙 줄이 붙어도 위임 검토(plan 1800자) 안에 든다. */
  static final int MESSAGE_MAX = 1000;

  /** 위임 카드에 붙는 사실 한 줄: 이번 턴에 첨부가 있었으면 그 첨부는 받는 비서에게 가지 않는다(공유는 글만 넘긴다). */
  static final String ATTACHMENTS_STAY = "첨부한 사진·파일은 함께 가지 않습니다. 받는 비서에게 필요하면 그 앱에서 직접 첨부해 주세요.";

  /** 위임(DELEGATE)이고 이번 턴에 첨부가 있었으면 글 끝에 ATTACHMENTS_STAY를 붙인다. 그 밖에는 그대로. */
  static String withAttachmentNote(String text, Plan plan, boolean attached) {
    if (text == null || plan == null || !attached || !"DELEGATE".equals(plan.action())) return text;
    return text + "\n" + ATTACHMENTS_STAY;
  }

  /** 외부 비서 칸 수(기기 비서 설정과 같다). 1~5는 예전 뜻 그대로다. */
  static final int MAX_ASSISTANTS = 10;

  /**
   * 모델 답 끝에 붙은 위임 카드 문구를 원장이 붙인 비서 이름으로 바꾼다. 끝이 카드 문구가 아니면(다른 카드·이미 바뀜) 그대로 둔다.
   */
  static String named(String visible, Plan plan, Map<Integer, String> names) {
    if (visible == null || plan == null) return visible;
    String plain = plan.summary(), renamed = plan.summary(names);
    return plain.equals(renamed) || !visible.endsWith(plain)
        ? visible : visible.substring(0, visible.length() - plain.length()) + renamed;
  }

  /** 기기로 넘기는 구조화된 값. 낱말이 아니라 이 값으로 앱·동작을 고른다. */
  /**
   * direct: 이 요청을 보낸 앱에서 휴대폰 직접 조작이 가능한가(시연 앱 + phoneReady). share: 원장이 「공유로」를 골랐는가. 방식은 카드
   * 상태로만 알리고, 기기로 넘기는 값(device)은 두 방식이 같다.
   */
  record Plan(App app, String action, String target, String message, boolean record, boolean direct, boolean share,
      String when, int minutes, String subject) {
    Plan(App app, String action, String target, String message) {
      this(app, action, target, message, false, true, false);
    }

    Plan(App app, String action, String target, String message, boolean record, boolean direct, boolean share) {
      this(app, action, target, message, record, direct, share, "", 0, "");
    }

    /**
     * 카드 상태: 먼저 권할 방식. 공유만 되는 앱(스토어)·「공유로」 요청은 공유, 그 밖에는 직접 실행을 먼저 권한다. 기본 기능(intent)은 코디 앱에서
     * 기본 앱을 여는 것뿐이라 phone_intent.
     */
    String cardStatus() {
      if ("DELEGATE".equals(action)) return "phone_share_only";
      if (app.intent) return "phone_intent";
      return !direct ? "phone_share_only" : share ? "phone_share" : "phone_direct";
    }

    Map<String, String> device() {
      var values = new LinkedHashMap<String, String>();
      values.put("app", app.name());
      values.put("action", action);
      values.put("target", target);
      values.put("message", outgoing());
      values.put("record", Boolean.toString(record));
      // 기본 기능의 선택 값. 공통 형식(app·action·target·message·record)은 그대로 두고 있을 때만 붙인다.
      if (!when.isEmpty()) values.put("when", when);
      if (minutes > 0) values.put("minutes", Integer.toString(minutes));
      if (!subject.isEmpty()) values.put("subject", subject);
      return values;
    }

    String outgoing() {
      return "DELEGATE".equals(action) ? message + "\n\n" + handoffRules(message) : message;
    }

    boolean needsApproval() {
      return "SEND".equals(action) || "DELEGATE".equals(action);
    }

    /** 채팅에 보이는 카드 문구. 보낼 문장은 전체를 보인다. */
    String summary() {
      return summary(Map.of());
    }

    /** 외부 비서 카드는 원장이 붙인 이름(names: 칸 번호 → 이름)으로 부른다. 이름이 없으면 「비서 N」. */
    String summary(Map<Integer, String> names) {
      return switch (app) {
        case KAKAOTALK -> "카카오톡 · 방: " + target + "\n보낼 문장:\n" + message + "\n" + howToSend();
        case MAP -> "네이버 지도에서 「" + target + "」을 찾습니다.";
        case YOUTUBE -> "유튜브에서 「" + target + "」을 찾습니다.";
        case ASSISTANT_A, ASSISTANT_B, ASSISTANT_3, ASSISTANT_4, ASSISTANT_5, ASSISTANT_6, ASSISTANT_7, ASSISTANT_8,
            ASSISTANT_9, ASSISTANT_10, ASSISTANTS -> app.label(names) + "에게 맡길 지시:\n[코디 위임] " + message;
        case ROBOT -> "로봇청소기: " + robotLabel(action);
        case ALARM -> "알람 " + when.replace('T', ' ') + (target.isEmpty() ? "" : " 「" + target + "」") + "\n" + OPEN_HINT
            + " 코디가 직접 맞춥니다(처음 한 번 알람 권한 허용).";
        case TIMER -> "타이머 " + minutes + "분" + (target.isEmpty() ? "" : " 「" + target + "」") + "\n" + OPEN_HINT + " 시계 앱이 열립니다.";
        case CALENDAR -> "일정 「" + target + "」 " + when.replace('T', ' ') + " (" + minutes + "분)"
            + (message.isEmpty() ? "" : "\n메모: " + message) + "\n" + OPEN_HINT + " 캘린더에서 저장을 누르면 들어갑니다.";
        case NAVIGATE -> ("ROUTE".equals(action) ? "길 안내: " : "지도에서 찾기: ") + target + "\n" + OPEN_HINT;
        case PHONE -> "전화 걸기" + (target.isEmpty() ? "" : " · " + target)
            + "\n" + OPEN_HINT + " 받는 사람은 휴대폰 연락처에서 고르고, 통화 버튼은 직접 누릅니다.";
        case SMS -> "문자" + (target.isEmpty() ? "" : " · " + target) + "\n보낼 문장:\n" + message
            + "\n" + OPEN_HINT + " 받는 사람은 휴대폰 연락처에서 고르고, 전송 버튼은 직접 누릅니다. 아직 보내지 않았습니다.";
        case EMAIL -> "메일" + (target.isEmpty() ? "" : " · " + target) + (subject.isEmpty() ? "" : "\n제목: " + subject)
            + "\n본문:\n" + message
            + "\n" + OPEN_HINT + " 받는 사람은 휴대폰 연락처에서 고르고, 전송 버튼은 직접 누릅니다. 아직 보내지 않았습니다.";
      };
    }

    private String howToSend() {
      return (direct ? "[휴대폰에서 직접 실행] 또는 [공유로 보내기]" : "[공유로 보내기]")
          + "를 고르고 승인하시면 보냅니다. 아직 보내지 않았습니다.";
    }
  }

  static final String OPEN_HINT = "[휴대폰에서 직접 실행]을 누르면 코디 앱이 기본 앱을 엽니다.";

  private static final Pattern PHONE = Pattern.compile("(?<!\\d)(01[016789]|0\\d{1,2})[-.\\s]?\\d{3,4}[-.\\s]?\\d{4}(?!\\d)");
  private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
  // 1:1 대화는 방 이름으로 거르지 않는다(「…님」 단체방도 있음). 기기가 방 화면의 본인 방 표시·참여 인원으로 나와의 채팅·단체방만 허용한다.
  // 외부 비서에게 넘기면 안 되는 실제 학원·개인 자료(기기 ChiefOfStaff.PRIVATE 와 같은 기준). 공개 검색의 「고등학생」 같은 낱말은 통과.
  static final Pattern PRIVATE =
      Pattern.compile(
          "출결|출석부|결석|지각|등원|하원|수납|미납|원비|수강료|장부|매출|입금|계좌|상담\\s*기록|주민등록|성적표"
              + "|(우리|내|학원)\\s*(학생|원생|아이|학부모)|원생|(?:학생|학부모|보호자)[:：]\\s*[가-힣]{2,4}|[가-힣]{2,4}\\s*(?:어머님|아버님)|학부모\\s*(연락|번호|전화|이름|명단)|학생\\s*(이름|명단|정보|기록|연락)"
              + "|[가-힣]{2,4}(?<![고며]|는데|지만|니까|해서|하면)\\s+(학생|군|양)(?![가-힣])|(의|이)\\s*(점수|성적|등수)|(학생|아이)\\s*(점수|성적|등수)|\\d{1,3}\\s*점(?![가-힣])");

  /** 위임 지시의 최소 낱말 수. 받는 비서가 그 글만 보고 할 일을 알려면 적어도 대상·할 일·결과가 있어야 한다. */
  static final int DELEGATE_MIN_WORDS = 3;
  /** 띄어 쓰지 않는 글(일본어·중국어 등)은 낱말 수 대신 공백을 뺀 글자 수로 본다. */
  static final int DELEGATE_MIN_CHARS = 12;

  /**
   * 위임 message가 받는 비서 혼자 할 수 있는 지시 글이 아니면(낱말 {@value #DELEGATE_MIN_WORDS}개 미만이면서 공백 뺀 글자
   * {@value #DELEGATE_MIN_CHARS}자 미만) 모델에 돌려줄 도구 오류 글, 맞으면 null.
   * 사용자에게 막는 글이 아니라 모델이 지시 전문을 다시 쓰거나 직접 하게 하는 값 오류다. 지시가 「NO」 한 낱말·학교 이름 한 줄로 넘어간
   * 일(2026-12-11) — 값이 비어 있지만 않으면 무엇이든 카드·기기 글이 됐다. 낱말 뜻은 보지 않는다.
   */
  static String notInstruction(String message, String target) {
    String text = message == null ? "" : message.strip();
    int words = text.isEmpty() ? 0 : text.split("\\s+").length;
    if (words >= DELEGATE_MIN_WORDS || text.replaceAll("\\s+", "").length() >= DELEGATE_MIN_CHARS) return null;
    String shown = text.length() > 40 ? text.substring(0, 40) + "…" : text;
    return "message는 받는 비서에게 가는 지시 전문이어야 합니다(지금 「" + shown + "」, 낱말 " + words + "개)."
        + " 받는 비서는 이 대화·첨부·F2R 자료를 보지 못하고 message 글만 받습니다."
        + " 할 일·필요한 자료·원하는 결과를 문장으로 쓴 message면 넘어갑니다. 코디 도구로 할 수 있는 일은 코디가 직접 할 수 있습니다."
        + (target == null || target.isBlank() ? "" : " target 값은 받는 비서에게 가지 않습니다.");
  }

  /** phoneReady=false(스토어 앱 등)여도 카드는 만든다: 공유로 보내기만 보인다. 공유할 수 없는 로봇청소기만 거절한다. */
  static Plan parse(Map<String, Object> args, boolean phoneReady) {
    App app;
    try {
      app = App.valueOf(text(args, "app", 20).toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("지원하지 않는 앱입니다.");
    }
    String action = text(args, "action", 20).toUpperCase(Locale.ROOT);
    // 위임에서 target은 쓰지 않는다(받는 비서에게 가지 않음). 모델이 지시를 target에 적어도 길이 오류로 헷갈리지 않게 한도를 message와 같게 둔다.
    String target = text(args, "target", app.assistant() ? MESSAGE_MAX : 80).strip();
    String message = text(args, "message", MESSAGE_MAX).strip();
    switch (app) {
      case KAKAOTALK -> {
        require("SEND".equals(action), "카카오톡은 채팅방에 보내기만 할 수 있어요.");
        require(!target.isEmpty() && target.length() <= 50, "보낼 채팅방 이름을 알려 주세요.");
        require(!message.isEmpty(), "보낼 문장을 알려 주세요.");
        noContacts(target + " " + message);
      }
      case MAP, YOUTUBE -> {
        require("SEARCH".equals(action), "검색만 할 수 있어요.");
        require(!target.isEmpty(), "찾을 말을 알려 주세요.");
        noContacts(target);
        message = "";
      }
      case ASSISTANT_A, ASSISTANT_B, ASSISTANT_3, ASSISTANT_4, ASSISTANT_5, ASSISTANT_6, ASSISTANT_7, ASSISTANT_8,
            ASSISTANT_9, ASSISTANT_10, ASSISTANTS -> {
        require("DELEGATE".equals(action), "외부 비서에게는 지시 보내기만 할 수 있어요.");
        // 코디 손이 켜져 있으면 사람이 옮겨 보내는 수동 카드 대신 코디 손이 직접 보낸다(원장 2026-12-16 「코디가 손 기능을 자각 못함」).
        if (CodiMessages.handsReady()) throw new IllegalArgumentException(HANDS_ROUTE);
        message = handoffText(message);
        if (message.startsWith("[코디 위임]")) message = message.substring("[코디 위임]".length()).strip();
        require(!message.isEmpty(), "외부 비서에게 맡길 일을 알려 주세요.");
        String blocked = privateMatch(target + " " + message);
        var roster = ROSTER_MASK.get();
        if (blocked == null && roster != null && !message.equals(roster.apply(message))) blocked = ROSTER_NAME_MATCH;
        if (blocked != null) throw new IllegalArgumentException(privateRefusal(blocked));
        String unclear = notInstruction(message, target);
        if (unclear != null) throw new IllegalArgumentException(unclear);
        noContacts(message);
        target = "";
      }
      case ROBOT -> {
        if (!phoneReady)
          throw new IllegalStateException("이 앱에서는 휴대폰 직접 조작이 꺼져 있어 로봇청소기를 움직일 수 없어요. 코디 시연 앱에서 휴대폰 시연 설정을 확인해 주세요.");
        require(action.equals("START") || action.equals("STOP") || action.equals("HOME"), "청소 시작·정지·충전대 복귀만 할 수 있어요.");
        target = "";
        message = "";
      }
      case ALARM, TIMER, CALENDAR, NAVIGATE, PHONE, SMS, EMAIL -> {
        return intentPlan(app, action, target, message, args);
      }
    }
    // 화면 녹화는 원장이 원할 때만(뜻으로 판단). 기기에서 시스템 동의창을 한 번 더 거친다.
    boolean record = Boolean.TRUE.equals(args.get("record")) || "true".equals(String.valueOf(args.get("record")));
    // 방식: 원장이 「공유로」라고 하면 SHARE(모델이 뜻으로 판단). 직접 조작이 꺼진 앱은 공유만.
    boolean share = "SHARE".equalsIgnoreCase(String.valueOf(args.get("mode")));
    return new Plan(app, action, target, message, record, phoneReady, share);
  }

  /** 기본 기능: 값만 확인한다. 번호·주소는 받지 않고(받는 사람은 기기 연락처 선택), 되돌릴 수 없는 버튼은 기본 앱에서 원장이 누른다. */
  private static Plan intentPlan(App app, String action, String target, String message, Map<String, Object> args) {
    String when = text(args, "when", 25).strip();
    String subject = text(args, "subject", 100).strip();
    int minutes = minutes(args.get("minutes"));
    noContacts(target + " " + message + " " + subject);
    switch (app) {
      case ALARM -> {
        require("SET".equals(action), "알람은 맞추기만 할 수 있어요.");
        when = alarmTime(when);
        require(target.length() <= 40, "알람 이름은 40자 이내로 알려 주세요.");
        message = subject = "";
        minutes = 0;
      }
      case TIMER -> {
        require("START".equals(action), "타이머는 시작만 할 수 있어요.");
        require(minutes >= 1 && minutes <= 1440, "타이머 시간을 분으로 알려 주세요(1~1440분).");
        require(target.length() <= 40, "타이머 이름은 40자 이내로 알려 주세요.");
        when = message = subject = "";
      }
      case CALENDAR -> {
        require("ADD".equals(action), "일정은 추가만 할 수 있어요.");
        require(!target.isEmpty(), "일정 제목을 알려 주세요.");
        try {
          when = LocalDateTime.parse(when).withSecond(0).withNano(0).toString();
        } catch (DateTimeParseException e) {
          throw new IllegalArgumentException("일정 날짜와 시각을 알려 주세요.");
        }
        if (minutes == 0) minutes = 60;
        require(minutes >= 1 && minutes <= 1440, "일정 길이는 1~1440분이에요.");
        require(message.length() <= 500, "일정 메모는 500자 이내로 알려 주세요.");
        subject = "";
      }
      case NAVIGATE -> {
        require("SEARCH".equals(action) || "ROUTE".equals(action), "지도는 찾기와 길 안내만 할 수 있어요.");
        require(!target.isEmpty(), "찾을 곳을 알려 주세요.");
        when = message = subject = "";
        minutes = 0;
      }
      case PHONE -> {
        require("DIAL".equals(action), "전화는 거는 화면을 여는 것만 할 수 있어요.");
        when = message = subject = "";
        minutes = 0;
      }
      case SMS -> {
        require("COMPOSE".equals(action), "문자는 작성 화면을 여는 것만 할 수 있어요.");
        require(!message.isEmpty(), "보낼 문장을 알려 주세요.");
        when = subject = "";
        minutes = 0;
      }
      default -> {
        require("COMPOSE".equals(action), "메일은 작성 화면을 여는 것만 할 수 있어요.");
        require(!message.isEmpty(), "메일 본문을 알려 주세요.");
        when = "";
        minutes = 0;
      }
    }
    return new Plan(app, action, target, message, false, true, false, when, minutes, subject);
  }

  /** 알람 시각: 날짜가 있으면 yyyy-MM-ddTHH:mm(그날 그 시각), 없으면 HH:mm(가장 가까운 그 시각). */
  static String alarmTime(String when) {
    try {
      if (when.matches("\\d{4}-\\d{2}-\\d{2}T\\d{1,2}:\\d{2}.*")) {
        String day = java.time.LocalDate.parse(when.substring(0, 10)).toString();
        return day + "T" + alarmTime(when.substring(11));
      }
      String time = when.contains("T") ? when.substring(when.indexOf('T') + 1) : when;
      if (time.matches("\\d:\\d{2}.*")) time = "0" + time;
      return LocalTime.parse(time.length() > 5 ? time.substring(0, 5) : time).toString();
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("알람 시각을 알려 주세요(예: 07:30).");
    }
  }

  private static int minutes(Object value) {
    if (value == null || value.toString().isBlank()) return 0;
    try {
      return (int) Math.round(Double.parseDouble(value.toString()));
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("시간(분)은 숫자로 알려 주세요.");
    }
  }

  static void noContacts(String text) {
    require(!PHONE.matcher(text).find() && !EMAIL.matcher(text).find(), "전화번호·메일 주소는 휴대폰 조작에 넣지 않아요.");
  }

  private static void require(boolean ok, String message) {
    if (!ok) throw new IllegalArgumentException(message);
  }

  /**
   * 길이를 넘으면 한도와 지금 길이를 함께 돌려준다. 「값이 너무 깁니다」만 돌려주자 모델이 다시 부르면서 지시문을 학교 이름 한 낱말로
   * 줄여 버린 일(2026-12-11) — 얼마나 줄이면 되는지 알면 내용을 지키며 줄인다.
   */
  private static String text(Map<String, Object> args, String key, int max) {
    Object value = args.get(key);
    // 참·거짓·목록·객체가 글자로 바뀌어 지시·문장이 되지 않게 한다(예: message=false → 「false」).
    if (value instanceof Boolean || value instanceof Map || value instanceof java.util.Collection)
      throw new IllegalArgumentException(key + "는 글(문자열)로 넣어 주세요.");
    String s = value == null ? "" : value.toString();
    if (s.length() > max)
      throw new IllegalArgumentException(key + "는 " + max + "자 이내여야 합니다(지금 " + s.length() + "자). 내용은 지키고 길이만 줄여 다시 불러 주세요.");
    return s;
  }

  static String robotLabel(String action) {
    return switch (action) {
      case "START" -> "청소 시작";
      case "STOP" -> "청소 정지";
      default -> "충전대 복귀";
    };
  }

  /** 도우미가 할 수 있는 일과 휴대폰 도구 이름(사실). 연결됨 줄에 붙인다(2026-12-12 실사용: 「권한이 꺼져 있다」 오답). */
  /** 기기 상태 줄의 「코디 손 켜짐」 표시. 이 글이 이번 턴 맥락에 있으면 위임 수동 카드 대신 코디 손 길로 보낸다. */
  static final String HANDS_ON = "「코디 손」 연결됨";
  /** 코디 손이 켜진 턴에 위임 수동 카드(DELEGATE)를 부르면 모델에게 돌려주는 말. 모델이 이 말을 보고 코디 손 길로 다시 부른다. */
  static final String HANDS_ROUTE = "코디 손이 연결돼 있어 사람이 옮겨 보내는 위임 카드는 쓰지 않습니다. 코디 손이 직접 보냅니다:"
      + " 같은 질문을 여러 비서에게 → ask_assistants, 비서마다 다른 일 → assistant_task_assign,"
      + " 비서 앱 한 곳을 열어 묻고 답 읽어 오기 → phone_task. 그중 하나로 다시 부르세요.";
  static final String HELPER_CAN = "할 수 있는 일: 아무 앱 열기, 화면 읽기·화면 사진, 누르기·글 넣기·넘기기·뒤로 가기(파일·갤러리·설정 앱 탐색 포함)."
      + " 휴대폰 도구: phone_task(조작), phone_screen_read(지금 화면 읽기), phone_ask_device_assistant(휴대폰 비서에게 사용법 묻기)."
      + " 다른 AI 비서 앱 여러 곳에 묻기(ask_assistants)·일 맡기기(assistant_task_assign)도 연결돼 있으면 코디 손이 그 앱들을 차례로 열어 보낸다.";
  /**
   * 연결 전 사실(원장 실사용 2026-12-16: 0.4.36에서 「도우미 연결이 필요합니다」라고 말로만 답하고 [연결] 카드가 안 떠
   * 일이 멈췄다). 연결 전에도 phone_task를 부르면 연결 카드가 뜨고, 연결되면 같은 일을 이어 간다.
   */
  static final String HELPER_CONNECT = "연결 전에도 phone_task를 부르면 대화 화면에 [연결] 카드가 바로 뜨고(코디 앱 0.4.36부터는 별도 앱 설치 없이"
      + " 코디 앱 안의 「코디 손」 켜기), 원장님이 켜면 같은 일을 이어 간다.";
  /**
   * 코디 앱 자기 기능(사실, 원장 실사용 2026-12-16: 「손이 편리한데 코디는 자기 기능을 아직 모름」). 기기 상태 줄 끝에 붙어 두 엔진이 같은
   * 사실을 본다. 0.4.36부터 화면 조작은 코디 앱 안의 「코디 손」이고, 코디 앱 밖에서는 떠 있는 코디로 말하고 멈춘다.
   */
  static final String CODI_SELF = "\n[코디 앱 기능] 「코디 손」: 0.4.36부터 코디 앱 안에 든 화면 조작(별도 도우미 앱 없음, 설정의 접근성에서 「코디 손」 켜기)."
      + " 떠 있는 코디: 코디 앱을 나가 다른 앱을 보면 화면 오른쪽 아래에 「🎤 코디」 단추가 떠 있고, 누르면 [말하기]·[보내기]·[코디 열기]·[닫기]가 나온다."
      + " 거기서 한 말은 이 대화로 오고 답은 그 앱 화면 위에 보인다. 코디 손이 일하는 동안은 위쪽 줄에 진행이 보이고 [정지]로 멈춘다."
      + " 코디 전화(음성 대화) 중에는 마스코트로 바뀐다([말 보내기]·[화면 보여주기]·[끝내기]). 코디 대화 화면의 ↑ 단추는 일하는 동안 ■ 정지로 바뀌어 누르면 대화와 휴대폰 일을 함께 멈춘다.";
  private static final java.time.format.DateTimeFormatter HH_MM =
      java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(java.time.ZoneId.of("Asia/Seoul"));

  /**
   * helper: 「코디 손」(내 폰 연결, 예전 이름 「코디 도우미」) 상태. null = 이 턴에 phone_task 없음(기존 한 줄만). 연결 여부·접근성 거절·진행 중 작업·할 수 있는 일을
   * 사실로만 알리고, 어느 도구를 쓸지는 모델이 정한다(낱말로 고르지 않는다). 도우미가 있는 턴의 ready=false(스토어 앱 등) 줄은 phone_action
   * 카드의 직접 실행만 꺼졌다는 뜻이라, 휴대폰 권한이 꺼진 것으로 읽히지 않게 따로 적는다(2026-12-12 실사용: 「권한이 꺼져 있다」 오답).
   */
  static String readinessNote(boolean ready,
      f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Snapshot helper) {
    if (helper == null) return readinessNote(ready);
    var line = new StringBuilder("\n[기기 상태] ").append(helper.ready() ? HANDS_ON : "「코디 손」 연결 안 됨");
    if (helper.ready() && helper.accessibilityOff())
      line.append(", ").append(helper.accessibilityOffAt() == null ? "마지막 시도" : HH_MM.format(helper.accessibilityOffAt()) + " 시도")
          .append("에서 접근성 꺼짐으로 거절됨");
    if (helper.ready() && helper.runningGoal() != null)
      line.append(", 진행 중 작업 「").append(helper.runningGoal()).append("」(").append(HH_MM.format(helper.runningSince())).append("부터")
          .append(helper.runningStep() > 0 ? ", " + helper.runningStep() + "걸음째" : "")
          .append(helper.runningLast() != null ? ", 마지막: " + helper.runningLast() : "").append(")");
    line.append(".");
    if (helper.ready()) line.append(" ").append(HELPER_CAN);
    else line.append(" ").append(HELPER_CONNECT);
    return line.append(readinessNote(ready)).append(CODI_SELF).toString();
  }

  /** 이번 요청을 보낸 앱에서 phone_action 카드의 직접 실행이 되는지(사실 한 줄, 이번 턴 맥락 블록에만 붙는다). */
  static String readinessNote(boolean ready) {
    return ready ? "\n[기기 상태] phone_action 직접 실행 가능." : "\n[기기 상태] phone_action 직접 실행 꺼짐(카드는 공유로 보냄).";
  }

  /** 저장된 답에서 카드 문구 앞에 붙는 표시. 모델 기록에는 카드 내용이 남고, 방금 받은 답의 화면 글에서는 이 표시부터 떼어 카드로만 보인다. */
  static final String CARD_RECORD = "[phone_action 카드 — 화면에는 카드로만 보임]\n";
  /** 모델이 카드만 만들고 글을 쓰지 않았을 때 화면 글. */
  static final String CARD_BELOW = "아래 카드에서 확인해 주세요.";

  /** 모델 글(lead)과 카드 문구를 저장용 한 글로 잇는다. 카드 문구는 CARD_RECORD 뒤에 온다. */
  static String withCard(String lead, Plan plan) {
    String text = lead == null ? "" : lead.strip();
    return (text.isEmpty() ? "" : text + "\n\n") + CARD_RECORD + plan.summary();
  }

  /**
   * 저장된 답을 화면 글로. live(방금 받은 답 — 카드가 함께 나감)면 카드 문구를 떼어 모델 글만(없으면 CARD_BELOW),
   * 다시 연 대화(카드는 저장하지 않음)면 표시만 빼고 카드 문구를 글로 남긴다. 표시가 없으면 그대로.
   */
  static String visibleReply(String reply, boolean live) {
    if (reply == null) return null;
    int at = reply.indexOf(CARD_RECORD);
    if (at < 0) return reply;
    String lead = reply.substring(0, at).strip();
    if (live) return lead.isEmpty() ? CARD_BELOW : lead;
    return (lead.isEmpty() ? "" : lead + "\n\n") + reply.substring(at + CARD_RECORD.length());
  }
}
