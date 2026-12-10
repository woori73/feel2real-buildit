package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 학생 코디의 휴대폰 조작 도구(student_phone_action). 원장 코디의 phone_action과 같은 카드·같은 검사(CodiPhoneAction)를 쓴다
 * (원장 결정 2026-12-10: 학생도 원장 앱의 휴대폰 기능을 쓴다). 서버는 실행하지 않고 카드만 만든다 — 보내기·위임은 원장과 같이
 * 기기에서 학생이 한 번 승인해야 실행된다.
 *
 * <p>학생에게 닫힌 것은 자료 범위뿐이다: 학원 기기(로봇청소기)는 움직이지 않는다. 학생 쪽에만 있는 것은 앱 이름으로 열기(OPEN_APP)와
 * 링크 열기(LINK) 두 가지다(https만, 연락처·번호 없음).
 */
public final class CodiStudentPhone {
  private CodiStudentPhone() {}

  public static final String TOOL = "student_phone_action";
  public static final String CARD = CodiPhoneAction.CARD;
  public static final String DESCRIPTION =
      "학생 휴대폰에서 할 일을 카드로 준비합니다. 알람·타이머·일정·앱 열기·링크 열기·지도·유튜브·전화·문자·메일·카카오톡·외부 AI 비서에게 맡기기. "
          + "서버는 실행하지 않습니다. 보내기·위임은 학생이 카드에서 한 번 승인해야 실행되므로 \"보냈어\"라고 말하지 말고 \"승인하면 보낼게\"라고 하세요. "
          + "전화번호·메일 주소는 넣지 않습니다(받는 사람은 휴대폰 연락처에서 학생이 고릅니다).";

  /**
   * 앱 이름 → 그 앱이 여는 공식 주소(설치돼 있으면 휴대폰이 앱으로 연다). 목록에 없으면 카드는 안내만 한다.
   * 학생 앱(원장 결정 2026-12-10): 인스타그램(com.instagram.android)·틱톡(com.zhiliaoapp.musically)은 공식 https 주소가 앱 링크로 열린다.
   */
  static final Map<String, String> APP_LINKS = Map.of(
      "유튜브", "https://www.youtube.com",
      "인스타그램", "https://www.instagram.com",
      "틱톡", "https://www.tiktok.com",
      "네이버", "https://m.naver.com",
      "구글 클래스룸", "https://classroom.google.com",
      "EBSi", "https://www.ebsi.co.kr",
      "클래스카드", "https://www.classcard.net",
      "구글 캘린더", "https://calendar.google.com");

  /** 카드: type=PHONE_ACTION, status=먼저 권할 방식(phone_intent·phone_share 등), approval=기기에서 한 번 승인이 필요한가. */
  public record Card(String type, String summary, String status, boolean approval, Map<String, String> phone) {}

  /** 도구 입력 형식(순서 고정 — 도구 정의 캐시가 깨지지 않게). 원장 phone_action에서 로봇청소기를 빼고 앱 열기·링크를 더했다. */
  public static Map<String, Object> schema() {
    var owner = CodiPhoneAction.schema();
    var fields = new LinkedHashMap<String, Object>();
    fields.put("app", Map.of("type", "string", "enum", List.of("ALARM", "TIMER", "CALENDAR", "OPEN_APP", "LINK", "NAVIGATE",
        "MAP", "YOUTUBE", "PHONE", "SMS", "EMAIL", "KAKAOTALK", "ASSISTANT_A", "ASSISTANT_B", "ASSISTANTS")));
    fields.put("action", Map.of("type", "string", "enum",
        List.of("SET", "START", "ADD", "OPEN", "SEARCH", "ROUTE", "DIAL", "COMPOSE", "SEND", "DELEGATE"),
        "description", "ALARM=SET, TIMER=START, CALENDAR=ADD, OPEN_APP·LINK=OPEN, MAP·YOUTUBE=SEARCH, NAVIGATE=SEARCH·ROUTE,"
            + " PHONE=DIAL, SMS·EMAIL=COMPOSE, KAKAOTALK=SEND, ASSISTANT_A/B/ASSISTANTS=DELEGATE"));
    fields.put("target", Map.of("type", "string", "description", "알람·타이머 이름, 일정 제목, 열 앱 이름, 링크 제목, 검색어·목적지,"
        + " 카톡 방 이름, 받는 사람을 부르는 말(번호·주소 금지). 80자 이내"));
    fields.put("url", Map.of("type", "string", "description", "LINK일 때 열 https 주소. 500자 이내"));
    for (String key : List.of("message", "mode", "when", "minutes", "subject")) fields.put(key, owner.get(key));
    return Map.of("type", "object", "properties", fields, "required", List.of("app", "action"), "additionalProperties", false);
  }

  /** 값만 확인해 카드를 만든다. 잘못된 값·학원 기기는 IllegalArgumentException(학생에게 보일 한 줄). */
  public static Card card(Map<String, Object> args, boolean phoneReady) {
    Map<String, Object> in = args == null ? Map.of() : args;
    String app = String.valueOf(in.getOrDefault("app", "")).strip().toUpperCase(Locale.ROOT);
    String action = String.valueOf(in.getOrDefault("action", "")).strip().toUpperCase(Locale.ROOT);
    String target = text(in, "target", 80);
    switch (app) {
      case "ROBOT" -> throw new IllegalArgumentException("로봇청소기는 학원 기기라 학생 코디에서는 움직이지 않아요.");
      case "OPEN_APP" -> {
        require("OPEN".equals(action), "앱은 열기만 할 수 있어요.");
        require(!target.isEmpty() && target.length() <= 40, "열 앱 이름을 알려 줘.");
        CodiPhoneAction.noContacts(target);
        String url = APP_LINKS.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(target))
            .map(Map.Entry::getValue).findFirst().orElse("");
        String summary = "「" + target + "」 앱 열기\n" + (url.isEmpty()
            ? "홈 화면에서 「" + target + "」을 눌러 열어 줘."
            : "[열기]를 누르면 「" + target + "」이 열려.");
        return new Card(CARD, summary, "phone_intent", false, phone("OPEN_APP", target, url));
      }
      case "LINK" -> {
        require("OPEN".equals(action), "링크는 열기만 할 수 있어요.");
        String url = safeUrl(text(in, "url", 500));
        CodiPhoneAction.noContacts(target);
        return new Card(CARD, "링크 열기: " + (target.isEmpty() ? url : target + "\n" + url), "phone_intent", false,
            phone("LINK", target, url));
      }
      default -> {
        var owner = new LinkedHashMap<String, Object>(in);
        owner.remove("url");
        var plan = CodiPhoneAction.parse(owner, phoneReady);
        return new Card(CARD, plan.summary(), plan.cardStatus(), plan.needsApproval(), plan.device());
      }
    }
  }

  /** https만, 사용자 정보(아이디:비밀번호@) 없음. */
  static String safeUrl(String raw) {
    URI uri;
    try {
      uri = new URI(raw.strip());
    } catch (URISyntaxException e) {
      throw new IllegalArgumentException("https 링크만 열 수 있어요.");
    }
    require("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null,
        "https 링크만 열 수 있어요.");
    CodiPhoneAction.noContacts(uri.toString());
    return uri.toString();
  }

  private static Map<String, String> phone(String app, String target, String url) {
    var values = new LinkedHashMap<String, String>();
    values.put("app", app);
    values.put("action", "OPEN");
    values.put("target", target);
    values.put("message", "");
    values.put("record", "false");
    if (!url.isEmpty()) values.put("url", url);
    return values;
  }

  private static String text(Map<String, Object> args, String key, int max) {
    Object value = args.get(key);
    String s = value == null ? "" : value.toString().strip();
    if (s.length() > max) throw new IllegalArgumentException(key + " 값이 너무 길어.");
    return s;
  }

  private static void require(boolean ok, String message) {
    if (!ok) throw new IllegalArgumentException(message);
  }
}
