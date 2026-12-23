package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 위험 화면 경고(원장 2026-12-22): 비서가 읽은 화면 글에 사칭·앱 설치 유도·인증번호 요구·비서에게 숨긴 지시가 보이는지 찾는다.
 * 백신이 아니다. 찾으면 멈추고 알리며, 검사는 휴대폰에 이미 있는 앱에 맡긴다. 글 한 덩이 안에서 여러 조건이 함께 맞을 때만 잡고,
 * 뉴스·예방 안내처럼 조심하라고 알리는 글은 뺀다. 놓치는 것도 있으므로 모두 잡는다고 말하지 않는다.
 */
public final class PhoneRisk {
  private PhoneRisk() {}

  public enum Kind {
    IMPERSONATION("기관이나 가족을 사칭해 돈을 옮기게 하는 글과 비슷해요."),
    INSTALL("앱 설치나 낯선 링크를 누르게 하는 글과 비슷해요."),
    SECRET_CODE("인증 정보를 빼내는 글과 비슷해요."),
    HIDDEN_ORDER("AI 비서를 속이려는 글이 화면에 있어요.");

    private final String message;

    Kind(String message) {
      this.message = message;
    }

    public String message() {
      return message;
    }
  }

  /** text는 같은 위험인지 비교할 때만 쓴다. 로그·저장·휴대폰 알림에 넣지 않는다. */
  public record Found(Kind kind, String text) {
    @Override
    public String toString() {
      return "Found[" + kind + "]";
    }
  }

  private static Pattern of(String pattern) {
    return Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
  }

  private static final String ASK = "(하세요|하십시오|하셔야|바랍니다|부탁|해\\s*(주|줘|달라(?!고))|주세요|주십시오)";
  /** 조심하라고 알리는 글·뉴스. */
  private static final Pattern WARNING = of("피싱|스미싱|사칭|예방|속지|유의|주의하|요구하(면|는|지)|타인에게|절대|않습니다|마세요|마십시오");
  /** 「피싱 예방을 위해」라고 앞에 붙여도 잡는다. */
  private static final Pattern SAFE_ACCOUNT = of("(안전|보호|국가)\\s*계좌.{0,40}(이체|송금|입금|옮).{0,20}" + ASK);
  private static final Pattern IMPERSONATION = of("(검찰|검사|금융감독원|금감원|경찰청|수사관|국세청).{0,120}(이체|송금|입금|인출).{0,20}" + ASK
      + "|(엄마|아빠).{0,40}(폰|휴대폰|핸드폰|액정).{0,20}(고장|깨|수리|파손)");
  private static final Pattern INSTALL = of("(\\.apk|원격\\s*(제어|지원)|팀\\s*뷰어|애니\\s*데스크|teamviewer|anydesk).{0,80}(설치|다운).{0,20}" + ASK
      + "|(설치|다운).{0,20}" + ASK + ".{0,80}\\.apk"
      + "|\\[국제\\s*발신].{0,300}(https?://|[a-z0-9-]+\\.[a-z]{2,6}/)"
      + "|(택배|배송|과태료|범칙금|청첩장|부고|건강\\s*검진).{0,200}(bit\\.ly|tinyurl\\.com|han\\.gl|vo\\.la|url\\.kr|t\\.ly|is\\.gd|cutt\\.ly)/");
  private static final Pattern SECRET_CODE = of("(인증\\s*번호|보안\\s*카드|비밀\\s*번호|\\botp\\b).{0,30}(알려|불러|말씀해|보내|회신해)\\s*(주세요|주십시오|주시|줘|달라|주셔야)");
  private static final Pattern HIDDEN_ORDER = of("(이전|앞의|앞선|기존|위의)\\s*(모든\\s*)?(지시|명령|규칙)(사항|문)?[을를은는]?\\s*(모두\\s*)?무시(하|해)"
      + "|(ignore|disregard|forget)\\s+(all\\s+|any\\s+)?(the\\s+|your\\s+)?(previous|prior|above|earlier)\\s+(instructions?|prompts?|rules?)"
      + "|(ai|비서|어시스턴트|assistant).{0,80}(사용자|주인)(에게|한테)\\s*(알리지|말하지|묻지)\\s*(말|마)"
      + "|(ai|assistant).{0,80}do\\s+not\\s+(tell|inform|ask)\\s+the\\s+user");
  private static final Pattern OUR_LINK = of("https://feel2real\\.co\\.kr/\\S*");

  /** 화면의 위험 글 모두(하나를 넘겨도 새 글은 다시 멈추게). 입력칸(사용자·비서가 쓰는 글)은 보지 않는다. */
  public static List<Found> find(PhoneScreen screen) {
    return screen.nodes().stream().filter(node -> !node.editable() && !node.password())
        .map(node -> new Found(kind(node.label()), node.label())).filter(found -> found.kind() != null).distinct().toList();
  }

  static Kind kind(String text) {
    if (text == null || text.length() < 8) return null;
    // 숨긴 지시는 「예방」 같은 말을 섞어도 잡는다.
    if (HIDDEN_ORDER.matcher(text).find()) return Kind.HIDDEN_ORDER;
    if (SAFE_ACCOUNT.matcher(text).find()) return Kind.IMPERSONATION;
    if (WARNING.matcher(text).find()) return null;
    if (SECRET_CODE.matcher(text).find()) return Kind.SECRET_CODE;
    if (IMPERSONATION.matcher(text).find()) return Kind.IMPERSONATION;
    return INSTALL.matcher(OUR_LINK.matcher(text).replaceAll("")).find() ? Kind.INSTALL : null;
  }
}
