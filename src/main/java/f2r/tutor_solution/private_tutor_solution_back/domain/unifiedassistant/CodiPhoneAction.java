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
  static final String DESCRIPTION =
      "원장 휴대폰의 앱을 조작할 카드를 띄웁니다. 실행은 원장이 카드에서 방식을 고르고 승인해야 하며, 서버는 아무것도 보내지 않습니다.";

  /** 도구 입력 형식. 두 엔진(agent·work)이 같은 값을 쓰고, 순서를 고정해 도구 캐시가 깨지지 않게 한다. */
  static Map<String, Map<String, Object>> schema() {
    var fields = new LinkedHashMap<String, Map<String, Object>>();
    fields.put("app", Map.of("type", "string", "enum",
        java.util.List.of("KAKAOTALK", "MAP", "YOUTUBE", "ASSISTANT_A", "ASSISTANT_B", "ASSISTANT_3", "ASSISTANT_4", "ASSISTANT_5", "ASSISTANTS", "ROBOT",
            "ALARM", "TIMER", "CALENDAR", "NAVIGATE", "PHONE", "SMS", "EMAIL")));
    fields.put("action", Map.of("type", "string", "enum",
        java.util.List.of("SEND", "SEARCH", "DELEGATE", "START", "STOP", "HOME", "SET", "ADD", "ROUTE", "DIAL", "COMPOSE"),
        "description", "KAKAOTALK=SEND, MAP·YOUTUBE=SEARCH, ASSISTANT_A/B/ASSISTANTS=DELEGATE, ROBOT=START·STOP·HOME,"
            + " ALARM=SET, TIMER=START, CALENDAR=ADD, NAVIGATE=SEARCH·ROUTE, PHONE=DIAL, SMS·EMAIL=COMPOSE"));
    fields.put("target", Map.of("type", "string", "description", "카톡 단체 채팅방 이름(원장 혼자 있는 방은 「나와의 채팅」), 지도·유튜브 검색어·목적지,"
        + " 알람·타이머 이름, 일정 제목, 또는 전화·문자·메일 받는 사람을 부르는 말(번호·주소 금지). 원장이 말한 그대로, 80자 이내"));
    fields.put("message", Map.of("type", "string", "description", "카톡·문자·메일로 보낼 문장 전체, 일정 메모, 또는 외부 비서에게 맡길 지시. 1000자 이내"));
    fields.put("record", Map.of("type", "boolean", "description", "원장이 이 작업의 화면 녹화를 원하면 true"));
    fields.put("mode", Map.of("type", "string", "enum", java.util.List.of("DIRECT", "SHARE"),
        "description", "원장이 「공유로」라고 하면 SHARE, 「직접」「휴대폰으로」라고 하거나 말이 없으면 DIRECT"));
    fields.put("when", Map.of("type", "string", "description", "ALARM은 HH:mm, CALENDAR는 yyyy-MM-ddTHH:mm(한국 시각, 오늘 날짜 기준으로 계산)"));
    fields.put("minutes", Map.of("type", "integer", "description", "TIMER 길이 또는 CALENDAR 일정 길이(분). 1~1440"));
    fields.put("subject", Map.of("type", "string", "description", "EMAIL 제목. 100자 이내"));
    return fields;
  }

  /** 두 엔진의 시스템 프롬프트에 같은 문장으로 들어간다(캐시되는 고정 문구). */
  static final String RULES = String.join(" ",
      "원장 휴대폰의 앱으로 보내기·검색·위임·기본 기능은 phone_action 하나로 합니다. 사용자 차례 끝의 [기기 상태]가 꺼져 있으면 카톡·외부 비서 카드는 공유로 보내기만 됩니다.",
      "원장이 「공유로」라고 하면 mode=SHARE, 「직접」「휴대폰으로」라고 하거나 말이 없으면 mode=DIRECT로 부르세요.",
      "특정 낱말이 없어도 뜻으로 판단하세요. 예: 「휴강 안내 카톡으로 넣어 줘」「단톡방에 공지 올려」「중2반 방에 내일 휴강이라고 전해 줘」는 모두 KAKAOTALK SEND,",
      "「근처 카페 찾아서 알려 줘」처럼 코디가 지도 결과를 읽어 와야 하면 MAP SEARCH, 「관계대명사 강의 틀어 줘」는 YOUTUBE SEARCH, 「다른 비서들한테 설명회 일정 알아보라고 해」는 ASSISTANTS DELEGATE, 「청소 돌려」는 ROBOT START.",
      "카톡은 단체 채팅방이나 원장 혼자 있는 「나와의 채팅」에만 보냅니다. 「내 카톡」「나한테」처럼 원장 본인에게 보내라는 뜻이면 target을 「나와의 채팅」으로 하세요. 방 이름(target)이 없으면 먼저 물으세요. 보낼 문장(message)은 원장 요청의 사실로만 완성하고 날짜·시간·연락처를 지어내지 마세요.",
      "공개 조사·여행 준비를 알아서 맡아 달라면 계획과 비서가 조사할 부분을 나누고 phone_action DELEGATE 카드로 제안하세요. 비서 번호 1·2는 ASSISTANT_A·B, 3~5는 ASSISTANT_3~5입니다. 두 곳 또는 세 곳을 골라 비교하면 ASSISTANTS입니다. 공개 자료는 공식 공유로만 넘기며 보내기는 원장이 합니다.",
      "외부 비서에게는 공개 정보 검색만 맡기고 학생 이름·성적·출결·장부 같은 학원 자료를 넣지 마세요. 화면 녹화는 원장이 원할 때만 record=true.",
      "phone_action은 카드를 띄울 뿐입니다. 원장이 [휴대폰에서 직접 실행] 또는 [공유로 보내기]를 고르고 승인해야 보내지므로 「보냈습니다」라고 말하지 말고 「승인하시면 보냅니다」라고 하세요.",
      "원장이 문장을 고치면 새로 phone_action을 호출하세요. 이전 승인은 새 문장에 쓰이지 않습니다.",
      "휴대폰 기본 기능은 공식 방법으로 기본 앱을 열 뿐 화면을 조작하지 않으며 시연 앱·스토어 앱 모두 됩니다:",
      "「내일 7시 반 알람」은 ALARM SET when=07:30, 「5분 타이머」는 TIMER START minutes=5,",
      "「금요일 3시 학부모 상담 일정 넣어 줘」는 CALENDAR ADD target=일정 제목 when=그 날짜T15:00,",
      "「학원 위치 지도에서 열어 줘」는 NAVIGATE SEARCH, 「학원까지 길 안내해 줘」는 NAVIGATE ROUTE,",
      "「예시 어머님께 전화 걸어 줘」는 PHONE DIAL, 「보강 안내 문자 써 줘」는 SMS COMPOSE, 「설명회 안내 메일 써 줘」는 EMAIL COMPOSE.",
      "전화번호·메일 주소는 절대 넣지 마세요. 받는 사람은 원장이 휴대폰 연락처에서 직접 고르고, 통화·전송·저장 버튼도 원장이 누릅니다. target에는 받는 사람을 부르는 말만 적으세요.");

  static final String PRIVATE_NOTICE = "학생 정보는 외부 비서에 넘기지 않습니다. 학부모·장부 정보도 코디 안에서만 처리해요.";
  static final String HANDOFF_RULES = String.join("\n",
      "찾기·정리만, 보내기·결제·송금·예약·주문·제출·삭제 금지",
      "광고·뉴스레터 제외",
      "어느 계정을 봤는지 먼저 적어 주세요(주소 대신 별칭).",
      "로그인이 필요하면 원장이 직접, 끝나면 로그아웃",
      "끝나면 결과 전체를 공유 → 코디로 보내 주세요");

  static boolean restricted(String text) {
    return text != null && (PRIVATE.matcher(text).find()
        || !text.equals(f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction.text(text)));
  }

  enum App {
    KAKAOTALK("카카오톡"),
    MAP("네이버 지도"),
    YOUTUBE("유튜브"),
    ASSISTANT_A("외부 AI 비서 A"),
    ASSISTANT_B("외부 AI 비서 B"),
    ASSISTANT_3("비서 3"), ASSISTANT_4("비서 4"), ASSISTANT_5("비서 5"),
    ASSISTANTS("외부 AI 비서 비교"),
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
      return "DELEGATE".equals(action) ? message + "\n\n" + HANDOFF_RULES : message;
    }

    boolean needsApproval() {
      return "SEND".equals(action) || "DELEGATE".equals(action);
    }

    /** 채팅에 보이는 카드 문구. 보낼 문장은 전체를 보인다. */
    String summary() {
      return switch (app) {
        case KAKAOTALK -> "카카오톡 · 방: " + target + "\n보낼 문장:\n" + message + "\n" + howToSend();
        case MAP -> "네이버 지도에서 「" + target + "」을 찾습니다.";
        case YOUTUBE -> "유튜브에서 「" + target + "」을 찾습니다.";
        case ASSISTANT_A, ASSISTANT_B, ASSISTANT_3, ASSISTANT_4, ASSISTANT_5, ASSISTANTS -> app.label + "에게 맡길 지시:\n[코디 위임] " + outgoing()
            + "\n비서 앱이 열리면 직접 보내 주세요.";
        case ROBOT -> "로봇청소기: " + robotLabel(action);
        case ALARM -> "알람 " + when + (target.isEmpty() ? "" : " 「" + target + "」") + "\n" + OPEN_HINT + " 시계 앱에서 확인합니다.";
        case TIMER -> "타이머 " + minutes + "분" + (target.isEmpty() ? "" : " 「" + target + "」") + "\n" + OPEN_HINT + " 시계 앱이 열립니다.";
        case CALENDAR -> "일정 「" + target + "」 " + when.replace('T', ' ') + " (" + minutes + "분)"
            + (message.isEmpty() ? "" : "\n메모: " + message) + "\n" + OPEN_HINT + " 캘린더에서 원장님이 저장을 누르면 들어갑니다.";
        case NAVIGATE -> ("ROUTE".equals(action) ? "길 안내: " : "지도에서 찾기: ") + target + "\n" + OPEN_HINT;
        case PHONE -> "전화 걸기" + (target.isEmpty() ? "" : " · " + target)
            + "\n" + OPEN_HINT + " 받는 사람은 휴대폰 연락처에서 고르고, 통화 버튼은 원장님이 누릅니다.";
        case SMS -> "문자" + (target.isEmpty() ? "" : " · " + target) + "\n보낼 문장:\n" + message
            + "\n" + OPEN_HINT + " 받는 사람은 휴대폰 연락처에서 고르고, 전송은 원장님이 누릅니다. 아직 보내지 않았습니다.";
        case EMAIL -> "메일" + (target.isEmpty() ? "" : " · " + target) + (subject.isEmpty() ? "" : "\n제목: " + subject)
            + "\n본문:\n" + message
            + "\n" + OPEN_HINT + " 받는 사람은 휴대폰 연락처에서 고르고, 전송은 원장님이 누릅니다. 아직 보내지 않았습니다.";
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
              + "|[가-힣]{2,4}\\s+(학생|군|양)(?![가-힣])|(의|이)\\s*(점수|성적|등수)|(학생|아이)\\s*(점수|성적|등수)|\\d{1,3}\\s*점(?![가-힣])");

  /** phoneReady=false(스토어 앱 등)여도 카드는 만든다: 공유로 보내기만 보인다. 공유할 수 없는 로봇청소기만 거절한다. */
  static Plan parse(Map<String, Object> args, boolean phoneReady) {
    App app;
    try {
      app = App.valueOf(text(args, "app", 20).toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("지원하지 않는 앱입니다.");
    }
    String action = text(args, "action", 20).toUpperCase(Locale.ROOT);
    String target = text(args, "target", 80).strip();
    String message = text(args, "message", 1000).strip();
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
      case ASSISTANT_A, ASSISTANT_B, ASSISTANT_3, ASSISTANT_4, ASSISTANT_5, ASSISTANTS -> {
        require("DELEGATE".equals(action), "외부 비서에게는 지시 보내기만 할 수 있어요.");
        if (message.startsWith("[코디 위임]")) message = message.substring("[코디 위임]".length()).strip();
        require(!message.isEmpty() && message.length() <= 480, "외부 비서에게 맡길 일을 500자 이내로 알려 주세요.");
        require(!restricted(target + " " + message), PRIVATE_NOTICE);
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

  private static String alarmTime(String when) {
    try {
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

  private static void noContacts(String text) {
    require(!PHONE.matcher(text).find() && !EMAIL.matcher(text).find(), "전화번호·메일 주소는 휴대폰 조작에 넣지 않아요.");
  }

  private static void require(boolean ok, String message) {
    if (!ok) throw new IllegalArgumentException(message);
  }

  private static String text(Map<String, Object> args, String key, int max) {
    Object value = args.get(key);
    String s = value == null ? "" : value.toString();
    if (s.length() > max) throw new IllegalArgumentException(key + " 값이 너무 깁니다.");
    return s;
  }

  static String robotLabel(String action) {
    return switch (action) {
      case "START" -> "청소 시작";
      case "STOP" -> "청소 정지";
      default -> "충전대 복귀";
    };
  }

  /** 이번 요청에서 휴대폰 조작을 쓸 수 있는지 모델에 알리는 한 줄(캐시 경계 뒤, 사용자 차례에만 붙는다). */
  static String readinessNote(boolean ready) {
    return ready
        ? "\n\n[기기 상태] 원장 휴대폰 조작 사용 가능(phone_action)."
        : "\n\n[기기 상태] 휴대폰 직접 조작 꺼짐. 카톡·외부 비서 카드는 [공유로 보내기]로만 보낼 수 있고 로봇청소기는 움직일 수 없습니다."
            + " 알람·타이머·일정·지도·전화·문자·메일은 코디 앱에서 기본 앱으로 열 수 있습니다.";
  }
}
