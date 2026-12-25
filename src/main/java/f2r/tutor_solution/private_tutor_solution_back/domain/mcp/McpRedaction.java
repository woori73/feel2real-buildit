package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.util.Collection;
import java.util.Comparator;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** MCP 응답에서 개인·금융 식별정보를 줄인다. 휴리스틱이므로 권한 검사를 대체하지 않는다(최소 노출 보조 수단). */
public final class McpRedaction {
  private McpRedaction() {}

  private static final Pattern PHONE =
      Pattern.compile("(?<!\\d)(01[016789])[- .]?(\\d{3,4})[- .]?(\\d{4})(?!\\d)");
  private static final Pattern INTERNATIONAL_PHONE =
      Pattern.compile(
          "(?<![\\d+])\\+82[- .]?(?:(?:\\(0\\)|0)[- .]?)?(1[016789]|2|[3-6][1-5]|70|50[2-8])[-"
              + " .]?(\\d{3,4})[- .]?(\\d{4})(?!\\d)");
  // Identifier-shaped free text is ambiguous; conservatively mask 10..19 contiguous digits.
  // JSON numeric amounts/IDs remain numbers unless their field explicitly identifies PII.
  // Digits right after an underscore are the tail of a code, not PII (e.g. public notice id
  // PBLN_000000000128296 in a source link, 2026-12-14). Phones still match PHONE first.
  private static final Pattern LONG_NUMBER = Pattern.compile("(?<![\\d*_])\\d{10,19}(?![\\d*])");
  private static final Pattern CARD = Pattern.compile("(?<!\\d)(?:\\d{4}[- ]){3}(\\d{4})(?!\\d)");
  private static final Pattern EMAIL =
      Pattern.compile("(?<![A-Za-z0-9._%+-])([A-Za-z0-9._%+-])[A-Za-z0-9._%+-]*@([A-Za-z0-9.-]+\\.[A-Za-z]{2,})");
  private static final Pattern RRN = Pattern.compile("(?<!\\d)(\\d{6})[- ]?([1-8])\\d{6}(?!\\d)");
  private static final Pattern ACCOUNT =
      Pattern.compile(
          "(?<![\\d-])(?!(?:19|20)\\d{2}-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12]\\d|3[01])(?!\\d))(\\d{2,6})-(\\d{2,6})-(\\d{2,8})(?![\\d-])");
  // Standalone SHA-256/SHA-1 digests and UUIDs are verification identifiers, not PII. Their hex
  // digits can contain 10+ digit runs that LONG_NUMBER would corrupt (~23% of SHA-256 values).
  // Account, card and phone numbers are digits with separators, so these hex tokens (SHA-1 needs a
  // letter) are never PII-shaped.
  private static final Pattern DIGEST_OR_UUID =
      Pattern.compile(
          "(?<![0-9A-Za-z])(?:[0-9a-f]{64}|(?=[0-9a-f]*[a-f])[0-9a-f]{40}|[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12})(?![0-9A-Za-z])",
          Pattern.CASE_INSENSITIVE);
  static final Pattern SECRET_KEY =
      Pattern.compile(
          "(?i).*(password|secret|auth.?key|api.?key|access.?token|refresh.?token|credential|cookie|storage_key).*");
  private static final Pattern PII_KEY =
      Pattern.compile(
          "(?i).*(phone|mobile|tel|email|account.?(no|number)|card.?(no|number)|resident|rrn|ssn).*");

  private static final Pattern EXPLICIT_CREDENTIAL =
      Pattern.compile("(?i)((?:비밀번호|암호|password|api[ _-]?key|api[ _-]?키|secret[ _-]?key) *[:=] *)[^\\s,;]+");
  /**
   * 열쇠 모양: Anthropic·OpenAI(sk-, sk-ant-), AWS(AKIA), GitHub(ghp_·gho_·ghu_·ghs_·ghr_·github_pat_),
   * Google API(AIza), Slack(xox*), F2R 내 폰 연결 열쇠(f2rp_).
   */
  private static final Pattern PROVIDER_KEY =
      Pattern.compile(
          "(?<![A-Za-z0-9_-])(?:sk-ant-[A-Za-z0-9_-]{16,}|sk-[A-Za-z0-9_-]{16,}|AKIA[A-Z0-9]{16}"
              + "|gh[opusr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|AIza[0-9A-Za-z_-]{35}"
              + "|xox[abposr]-[A-Za-z0-9-]{10,}|f2rp_[A-Za-z0-9_-]{16,})(?![A-Za-z0-9_-])");
  /** 세 마디 JWT(머리·내용이 모두 {"로 시작하는 base64url). */
  private static final Pattern JWT =
      Pattern.compile("(?<![A-Za-z0-9_-])eyJ[A-Za-z0-9_-]{5,}\\.eyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]*");
  /** 「Bearer 열쇠」 머리글 값. 열쇠 글자(영문·숫자·._~+/=-) 8자 이상만. */
  private static final Pattern BEARER = Pattern.compile("(?i)(\\bBearer\\s+)[A-Za-z0-9._~+/=-]{8,}");
  /** PEM 개인키 덩어리. 끝 줄이 잘렸으면 글 끝까지 가린다. */
  private static final Pattern PRIVATE_KEY_PEM =
      Pattern.compile("-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----[\\s\\S]*?(?:-----END [A-Z0-9 ]*PRIVATE KEY-----|\\z)");
  /** 비서 전용 글쓰기 링크(/r/ + 43자 토큰, AssistantRoomLinks)와 학생 앱 입장 링크(/s/ + 43자 열쇠). */
  private static final Pattern ROOM_LINK_TOKEN = Pattern.compile("(/[rs]/)[A-Za-z0-9_-]{43}(?![A-Za-z0-9_-])");
  private static final Pattern WEB_PHONE_TICKET = Pattern.compile("wpc1_[A-Za-z0-9_-]{43}\\.[A-Za-z0-9_-]+");
  private static final Pattern WEB_PHONE_SESSION = Pattern.compile("wps1_[A-Za-z0-9_-]{43}\\.[A-Za-z0-9_-]+");

  public static String withoutCredentials(String text) {
    String clean = PRIVATE_KEY_PEM.matcher(text).replaceAll("[가림]");
    clean = EXPLICIT_CREDENTIAL.matcher(clean).replaceAll("$1[가림]");
    clean = JWT.matcher(clean).replaceAll("[가림]");
    clean = BEARER.matcher(clean).replaceAll("$1[가림]");
    clean = WEB_PHONE_SESSION.matcher(clean).replaceAll("[가림]");
    clean = WEB_PHONE_TICKET.matcher(clean).replaceAll("[가림]");
    return PROVIDER_KEY.matcher(clean).replaceAll("[가림]");
  }

  /**
   * 비서방 글쓰기 링크 토큰을 가린다. 초대 지시문처럼 링크를 일부러 건네는 글이 있어 {@link #withoutCredentials}에는 넣지 않고,
   * 여러 비서가 함께 읽는 비서방 글에만 쓴다.
   */
  public static String withoutRoomLinks(String text) {
    return text == null ? null : WEB_PHONE_TICKET.matcher(ROOM_LINK_TOKEN.matcher(text).replaceAll("$1[가림]")).replaceAll("[가림]");
  }

  private static final Pattern HANGUL_NAME = Pattern.compile("[가-힣]{2,5}");
  /** 두 글자 이름 뒤에 붙어도 이름으로 보는 조사·호칭. 그 밖의 한글이 이어지면 낱말 일부로 보고 가리지 않는다. */
  private static final String TWO_CHAR_TAIL =
      "(?:이가|이는|이를|이의|이도|이랑|이한테|이에게|에게|한테|학생|이|가|은|는|을|를|의|께|도|만|와|과|랑|씨|님|군|양)";

  /**
   * 명단의 학생 이름(띄어쓰기를 뺀 한글 2~5자)과 글자 그대로 같은 이름을 「성○○」로 가린다.
   * 이름 앞에 한글이 붙어 있으면(낱말 가운데) 가리지 않는다. 두 글자 이름은 뒤에 한글이 이어지면 조사·호칭일 때만 가린다
   * (예: 명단 「이다」가 「이다음」을 가리지 않게).
   */
  public static String maskNames(String text, Collection<String> names) {
    if (text == null || text.isEmpty() || names == null || names.isEmpty()) return text;
    var wanted = names.stream().filter(Objects::nonNull).map(n -> n.replaceAll("\\s+", ""))
        .filter(n -> HANGUL_NAME.matcher(n).matches()).distinct()
        .sorted(Comparator.comparingInt(String::length).reversed()).toList();
    String out = text;
    for (String name : wanted) {
      String tail = name.length() == 2 ? "(?=$|[^가-힣]|" + TWO_CHAR_TAIL + "(?![가-힣]))" : "";
      out = Pattern.compile("(?<![가-힣])" + Pattern.quote(name) + tail).matcher(out)
          .replaceAll(Matcher.quoteReplacement(name.charAt(0) + "○".repeat(name.length() - 1)));
    }
    return out;
  }

  static boolean sensitiveKey(String key) {
    return key != null && PII_KEY.matcher(key).matches();
  }

  /** 자유 텍스트 안의 전화번호·이메일·주민번호·계좌번호 형태를 가린다. */
  public static String text(String value) {
    if (value == null || value.isEmpty()) return value;
    // Canonical file hashes/UUIDs must remain usable for original-byte verification and links.
    // Explicit PII field names still fall through value()'s whole-value masking below.
    if (value.matches("(?i)[a-f0-9]{64}")
        || value.matches("(?i)[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}")) return value;
    var protectedToken = DIGEST_OR_UUID.matcher(value);
    var result = new StringBuilder();
    int last = 0;
    while (protectedToken.find()) {
      result
          .append(mask(value.substring(last, protectedToken.start())))
          .append(protectedToken.group());
      last = protectedToken.end();
    }
    return result.append(mask(value.substring(last))).toString();
  }

  private static String mask(String value) {
    String out = RRN.matcher(value).replaceAll("$1-*******");
    out = INTERNATIONAL_PHONE.matcher(out).replaceAll("+82-$1-****-$3");
    out = PHONE.matcher(out).replaceAll("$1-****-$3");
    out = CARD.matcher(out).replaceAll("****-****-****-$1");
    final String card = out;
    var urls = new java.util.ArrayList<int[]>();
    for (var u = WEB_URL.matcher(card); u.find(); ) urls.add(new int[] {u.start(), u.end()});
    out =
        LONG_NUMBER
            .matcher(card)
            .replaceAll(
                m ->
                    articleNumberInUrl(card, urls, m.start())
                        ? m.group()
                        : "*".repeat(m.group().length() - 4)
                            + m.group().substring(m.group().length() - 4));
    out = EMAIL.matcher(out).replaceAll("$1***@$2");
    return ACCOUNT.matcher(out).replaceAll("$1-****-$3");
  }

  /** 웹 주소(http·https). 주소 안의 긴 숫자는 기사 번호 같은 식별자라 가리지 않는다(원장 승인 2026-12-14 — 출처 링크가 깨짐). */
  private static final Pattern WEB_URL = Pattern.compile("(?i)https?://[^\\s<>\"'()\\[\\]]+");

  /**
   * at 위치의 긴 숫자가 웹 주소 안에 있고, 그 값의 이름(?·& 뒤 = 앞)이 전화·계좌·카드 같은 개인정보 이름이 아니면 true.
   * 주소 안이라도 phone=…·account_no=… 값은 그대로 가린다. 전화·카드·주민번호 모양은 이 함수와 상관없이 앞에서 가린다.
   */
  static boolean articleNumberInUrl(String text, java.util.List<int[]> urls, int at) {
    for (int[] u : urls) {
      if (at < u[0] || at >= u[1]) continue;
      String before = text.substring(u[0], at);
      int eq = before.lastIndexOf('=');
      int sep = Math.max(before.lastIndexOf('?'), before.lastIndexOf('&'));
      if (eq > sep && sep >= 0 && PII_KEY.matcher(before.substring(sep + 1, eq)).matches()) return false;
      return true;
    }
    return false;
  }

  /** 키 이름이 개인·금융 식별정보를 가리키면 값 전체를 마지막 4자만 남기고 가린다. */
  static String value(String key, String value) {
    if (value == null || value.isBlank()) return value;
    if (PII_KEY.matcher(key).matches()) {
      String t = text(value);
      if (!t.equals(value)) return t;
      int keep = Math.min(4, value.length() / 2);
      return "*".repeat(value.length() - keep) + value.substring(value.length() - keep);
    }
    // Git SHA-1 may contain a 10..19 digit run. Preserve only explicit commit fields,
    // after the PII-key branch; ordinary account/card/free-text values still get masking.
    if (key.matches("(?i)(commit|commit_?sha|source_?commit|head_?sha|base_?sha)")
        && value.matches("(?i)[a-f0-9]{40}")
        && Pattern.compile("[a-f]", Pattern.CASE_INSENSITIVE).matcher(value).find()) return value;
    return text(value);
  }
}
