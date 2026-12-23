package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.node.StringNode;

/**
 * 외부 AI에게 주는 NewStart·입시상담 자유 글의 개인정보 가림(2026-12-14).
 *
 * <p>{@link McpRedaction#text}(전화·이메일·주민번호·계좌·카드)에 더해, 명단이 없는 자유 글에서 사람 이름(「성명: 홍길동」, 「홍길동 씨·님」)을
 * 가린 이름(홍○동)으로, 시·구 아래 주소(동·번지·도로명 번호·동호수)를 가린다. 휴리스틱이므로 권한 검사를 대신하지 않는다.
 */
public final class McpPersonalInfoMask {
  private McpPersonalInfoMask() {}

  /** 「성명: 홍길동」처럼 이름 칸 뒤의 이름. 이름 칸 낱말 뒤에 쌍점이 있거나 성명·예금주 뒤에 띄어 쓴 경우. */
  private static final Pattern LABELED_NAME =
      Pattern.compile(
          "((?:성명|이름|실명|예금주|명의자|명의인|계약자|신청인|채무자|채권자|세대주|임차인|임대인|배우자|남편|아내)\\s*[:：]\\s*"
              + "|(?:성명|예금주)\\s+)([가-힣]{2,4})(?![가-힣])");

  /** 「홍길동 씨」「홍길동님이」. 성씨로 시작하고 일반 낱말이 아닌 2~4자 낱말만 본다. */
  private static final Pattern HONORIFIC_NAME =
      Pattern.compile("(?<![가-힣])([가-힣]{2,4})(?=\\s?(?:씨|님))");

  private static final String SURNAMES =
      "김이박최정강조윤장임한오서신권황안송류유홍전고문양손배백허남심노하곽성차주우구민진나지엄채원천방공현함변염여추도소석선설마길연위표명기반왕금옥육인맹제모탁국어은편용예봉경사부가복태목형피두감음빈동온호범좌팽승간상갈단견당화창";

  /** 「○○님」으로 자주 쓰는 일반 낱말(이름이 아님). */
  private static final Set<String> NOT_NAMES =
      Set.of(
          "회원", "고객", "작성자", "선생", "원장", "사장", "상담사", "상담원", "운영자", "매니저", "담당자", "팀장", "과장", "대리",
          "부장", "차장", "실장", "이사", "대표", "어머", "아버", "부모", "남편", "아내", "배우자", "언니", "오빠", "카페지기",
          "지피지기", "회장", "교수", "박사", "기사", "위원", "의원", "판사", "변호사", "법무사", "세무사", "직원", "주인", "손님",
          "아저", "아가", "마음", "따님", "아드님", "여러분", "모두", "우리", "저희", "당신", "자녀", "조합원", "시어머", "시아버",
          "장모", "장인", "사모", "할머", "할아버", "이모", "고모", "삼촌", "동생", "친구", "지인", "선배", "후배", "공무원",
          "주무관", "기자", "국장", "소장", "센터장", "관장", "사회복지사", "주임", "계장", "형님", "누님", "도련", "아가씨", "수고",
          "감사", "부탁", "축하", "반가", "고생", "하느", "부처", "예수", "신랑", "신부", "학부모", "어르신", "선배님", "사부");

  /** 시·구·군 뒤의 동·읍·면 이름부터 가린다(시·구까지만 남김). */
  private static final Pattern BELOW_DISTRICT =
      Pattern.compile("([가-힣]{1,10}(?:시|구|군))\\s+[가-힣]{1,8}[0-9]{0,2}(?:동|읍|면)(?![가-힣])(?:\\s*\\d+(?:-\\d+)?(?:번지)?)?");

  /** 도로명 + 건물번호(「테헤란로 123」「중앙로12번길 5」). 「생계비로 2000-3000만원」「공제로 1,384만원」 같은 금액과 「내용으로 2026-12-23」 같은 날짜는 주소가 아니다. */
  private static final Pattern ROAD =
      Pattern.compile(
          "[가-힣0-9]{1,12}(?:대로|로|길)\\s?(?!(?:19|20)\\d{2}([-./])\\s?\\d{1,2}\\1\\s?\\d{1,2}(?!\\d))\\d{1,4}(?:-\\d{1,4})?(?:번길\\s?\\d{1,4}(?:-\\d{1,4})?)?"
              + "(?!(?:,\\d{3})+\\s?[만천억원]|\\s?[-~]\\s?[\\d,]+\\s?[만천억원]|\\s?(?:\\d|개|명|년|월|일|회|차|번째|%|점|등급|학년|만|천|원|억|세|살|시간|분|건|가지|배))");

  /** 지번(「역삼동 123-4번지」). */
  private static final Pattern LOT = Pattern.compile("[가-힣]{1,8}(?:동|리|가)\\s?\\d{1,5}(?:-\\d{1,5})?\\s?번지");

  /** 동·호수(「101동 1203호」) 와 단독 호수(「1203호」). */
  private static final Pattern UNIT =
      Pattern.compile("\\d{1,4}\\s?동\\s?\\d{1,5}\\s?호|(?<![\\d제])\\d{3,5}\\s?호(?![가-힣\\d])");

  /** JSON에서 사람 이름을 담는 칸(값 전체가 이름). */
  private static final Pattern NAME_KEY =
      Pattern.compile("(?i)(name|real_?name|member_?name|user_?name|student_?name|full_?name|customer_?name|applicant)");
  /** JSON에서 작성자 닉네임·계정을 담는 칸. */
  private static final Pattern AUTHOR_KEY =
      Pattern.compile("(?i)(nick_?name|author|writer|created_?by|updated_?by|login_?id|username)");

  /** 「별명: 봄날」「닉네임 : 푸른 하늘」처럼 칸 이름 뒤의 별명·계정(띄어 쓴 두 낱말까지). */
  private static final Pattern LABELED_NICKNAME =
      Pattern.compile("((?:별명|닉네임|작성자|글쓴이|아이디)\\s*[:：]\\s*)[^\\s,;·.]+(?: [^\\s,;·.]+)?");

  /** 「봄날의곰님 글」처럼 「님」이 붙은 별명(이름 모양이 아니어도). */
  private static final Pattern NICKNAME = Pattern.compile("([가-힣A-Za-z0-9_○*]{2,20})\\s?님(?=$|[^가-힣]|[이은의께도과을만]|에게|한테)");

  /** 일부만 가린 전화·계좌·카드 번호(「123-****-789012」). 저장할 때는 남은 숫자까지 지운다. */
  private static final Pattern PARTLY_MASKED_NUMBER = Pattern.compile("[+\\d*-]*\\*{3,}[\\d*-]*");

  /** 저장할 사례 글: {@link #mask(String)}에 더해 번호는 통째로, 카페 별명은 「한 회원」으로 바꾼다. */
  public static String maskCase(String text) {
    String out = replace(PARTLY_MASKED_NUMBER, mask(text), m -> "(번호 가림)");
    out = replace(LABELED_NICKNAME, out, m -> m.group(1) + "(가림)");
    return replace(NICKNAME, out, m -> NOT_NAMES.stream().anyMatch(m.group(1)::endsWith) ? m.group() : "한 회원");
  }

  /** 자유 글 하나를 가린다. */
  public static String mask(String text) {
    if (text == null || text.isEmpty()) return text;
    String out = McpRedaction.text(text);
    out = replace(LABELED_NAME, out, m -> m.group(1) + CoordinatorService.maskName(m.group(2)));
    out = replace(HONORIFIC_NAME, out, m -> looksLikeName(m.group(1)) ? CoordinatorService.maskName(m.group(1)) : m.group());
    out = replace(UNIT, out, m -> "(동·호수 가림)");
    out = replace(LOT, out, m -> "(지번 주소 가림)");
    out = replace(BELOW_DISTRICT, out, m -> m.group(1) + " (이하 주소 가림)");
    out = replace(ROAD, out, m -> "(도로명 주소 가림)");
    return out;
  }

  /** 이미 {@link McpGateway#redact}를 거친 JSON의 모든 글 값을 가리고, 이름·작성자 칸은 값 전체를 가린다. */
  public static JsonNode mask(JsonNode node) {
    return mask(null, node);
  }

  private static JsonNode mask(String key, JsonNode node) {
    if (node == null) return null;
    if (node instanceof ObjectNode object) {
      for (String name : java.util.List.copyOf(object.propertyNames())) object.set(name, mask(name, object.get(name)));
      return object;
    }
    if (node instanceof ArrayNode array) {
      for (int i = 0; i < array.size(); i++) array.set(i, mask(key, array.get(i)));
      return array;
    }
    if (!node.isString()) return node;
    String value = node.asString();
    if (key != null && AUTHOR_KEY.matcher(key).matches()) return StringNode.valueOf(value.isBlank() ? value : "(작성자)");
    if (key != null && NAME_KEY.matcher(key).matches() && value.strip().matches("[가-힣]{2,5}"))
      return StringNode.valueOf(CoordinatorService.maskName(value.strip()));
    return StringNode.valueOf(mask(value));
  }

  static boolean looksLikeName(String word) {
    return SURNAMES.indexOf(word.charAt(0)) >= 0 && !NOT_NAMES.contains(word);
  }

  private static String replace(Pattern pattern, String text, java.util.function.Function<MatchResult, String> f) {
    return pattern.matcher(text).replaceAll(m -> Matcher.quoteReplacement(f.apply(m)));
  }
}
