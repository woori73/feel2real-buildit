package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 「비서 모으기」 목록(원장 지시 2026-12-12): 사용자가 비서방에 불러올 수 있는 바깥 AI 비서들.
 * 항목은 코드가 아니라 {@code classpath:codi/assistant-catalog.json}에 둔다(이름·잘하는 일·아쉬운 점·코디와 연결 방식·설치 주소·방에 들어오는 길·상태).
 * 잘하는 일·아쉬운 점(원장 지시 2026-12-13, 코디 첫 화면 비서 목록)은 한 줄씩, 사실만 중립적으로 쓴다(다른 비서를 깎아내리거나 확인할 수 없는 말 금지).
 * 새 비서가 나오면 이 파일만 고친다. 읽을 때 모양을 검사해 잘못된 항목이 있으면 부팅을 멈춘다.
 *
 * <p>로그인 원칙(고정 규칙): 코디와 F2R은 비밀번호를 묻거나 받거나 저장하거나 대신 입력하지 않는다. 가입·로그인은 사용자가 그 앱 안에서
 * 「Google·카카오·네이버로 계속하기」 또는 휴대폰의 자동 채우기·패스키로 한다. {@link LoginPlan}은 휴대폰 손(폰 제어 작업)이 나중에
 * 쓸 수 있는 계약으로, 앱을 열고 소셜 로그인 단추까지만 누르고 계정 고르기·생체 인증·비밀번호 칸 앞에서 멈춘다.
 */
@Component
public class AssistantCatalog {
  static final String RESOURCE = "codi/assistant-catalog.json";
  static final String PLAY = "https://play.google.com/store/apps/details?id=";
  static final String APP_STORE = "https://apps.apple.com/";
  /** 첫 화면 카드 한 줄(잘하는 일·아쉬운 점·연결 방식)의 최대 길이. 390px 화면에서 두 줄을 넘기지 않게. */
  static final int LINE_LIMIT = 60;

  /**
   * 모두의 AI 세 비서의 임무(원장 지시 2026-12-16 「범용 질문보다 그들이 잘하도록 특화된 서비스 접근 임무를 코디 설정에」).
   * 세 비서는 공공·생활 서비스에 접속해 처리하는 길을 가진 비서라, 코디는 그 서비스 일을 맡긴다. 두 도구 설명(ask_assistants·
   * assistant_task_assign)에 같은 문장으로 들어간다. 기능은 2026-12-15 출시 공개 자료 기준(휴대폰 길은 CodiPhonePlanner).
   */
  public static final String MODU_AI_MISSIONS =
      "모두의 AI 세 비서는 원장 실사용(2026-12-16)에서 대부분 대화형 챗봇으로 동작했고, 강점은 공개된 공공·생활 서비스 연결이라"
          + " 일반 의견·지식 질문보다 그 서비스 일을 맡깁니다."
          + " 에이닷올(adot-all): 정부 전자증명서 발급, KTX 시간·예매, 취업·지원 혜택 찾기."
          + " 카카오 톡톡박사(kakao-toktok): 전자증명서 117종 발급, 공유누리 공공시설 예약, 국민연금 가입 내역 조회, 연말정산 안내,"
          + " 맞춤 혜택 알림, KTX 예매, 동네 아파트 실거래가."
          + " KT 이음큐브(kt-eumcube): 소상공인 지원사업·판로·공공 납품 공고 찾기, 청약 공고 조건 분석, 정부24 민원, KTX 예매, 단계별 문제 풀이."
          + " 학원 일에는 사업자등록증명·납세증명 같은 증명서 발급, 학원·소상공인 지원사업 공고 찾기, 강사 연말정산 안내, 공공시설(강의실·체육시설) 예약을 맡깁니다."
          + " 다른 비서(피클·Muse·Claude·ChatGPT 등)가 공공·생활 서비스에 닿지 못해 막힌 일은 이 세 비서에게 넘기고, 그 결과를 다른 비서의 답과"
          + " 한데 모아 보고합니다(원장 2026-12-16: 서로의 장점을 코디가 잇는다)."
          + " 예매·결제·발급 확정은 원장 승인 뒤에 하고, 세 비서의 일반 지식 답은 다른 비서의 답·F2R 기록과 대조해 보고합니다.";
  private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,39}");
  private static final Pattern PACKAGE = Pattern.compile("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+");
  private static final Pattern IOS = Pattern.compile("https://apps\\.apple\\.com/app/id\\d{6,12}");
  /** 안내 글에 들어가면 안 되는 말(비밀번호를 묻거나 받는 문장). 「비밀번호를 묻지 않아요」처럼 부정하는 문장은 괜찮다. */
  private static final Pattern ASKS_SECRET =
      Pattern.compile("(?i)(비밀번호|password|인증번호|otp)[^.。]{0,12}(입력해|알려|보내|적어|말해|주세요)");

  /** 비서방에 들어오는 길: 비서 전용 글쓰기 링크(/r/…) 또는 F2R 연결(MCP 커넥터). */
  /**
   * LINK: 비서 전용 링크로 읽고 링크 화면 폼으로 글을 쓴다 · MCP: F2R 연결 도구로 읽고 쓴다 ·
   * READ: 링크로 읽기만 하고(폼을 보낼 수 없는 앱, 예: 퍼플렉시티 앱 2026-12-12 실기기) 답은 그 앱 대화에 남긴다.
   * 사용자가 그 답을 코디에 붙이면 코디가 「{방 이름} · 코디 전달」(RELAYED)로 대신 올린다.
   * RELAY: 링크·연결을 받지 않는 비서 앱(모두의 AI 에이닷올·톡톡박사·이음큐브, 2026-12-15). 코디 도우미가 그 앱을 이름으로 열어
   * 직접 묻고, 답을 읽어 「{방 이름} · 코디 전달」로 옮긴다(원장 지시 「셋에게 묻고 합치기」). 설치 주소가 없어도 된다.
   */
  public enum Join { LINK, MCP, READ, RELAY }

  /** AVAILABLE: 지금 설치해 부를 수 있음 · COMING: 곧 나옴(설치·초대 단추 없음). */
  public enum Status { AVAILABLE, COMING }

  /** 휴대폰 손이 멈춰야 하는 화면. 여기부터는 사용자가 직접 누른다. */
  public static final List<String> STOP_BEFORE = List.of("ACCOUNT_PICKER", "PASSWORD", "BIOMETRIC", "OTP", "PAYMENT");

  record Guide(String title, List<String> lines) {}

  record Raw(String id, String name, String goodAt, String weakAt, String connectHow, String androidPackage, String iosUrl,
      String join, String status,
      String availableFrom, String roomLabel, List<String> socialLogins) {}

  record CatalogFile(Guide loginGuide, List<Raw> assistants) {}

  /**
   * 휴대폰 손에게 주는 로그인 도우미 계약. androidPackage 앱을 열고, buttonTexts 중 하나가 보이면 그 단추만 누른 뒤
   * stopBefore 화면이 나오기 전에 멈추고 사용자에게 넘긴다. 아이디·비밀번호는 담지 않는다(담을 칸이 없다).
   */
  public record LoginPlan(String androidPackage, List<String> providers, List<String> buttonTexts,
      List<String> stopBefore) {}

  /** weakAt: 아쉬운 점 한 줄 · connectHow: 코디(비서방)와 이어지는 방식 한 줄. */
  public record Entry(String id, String name, String goodAt, String weakAt, String connectHow, String androidPackage,
      String playUrl, String iosUrl,
      Join join, Status status, String availableFrom, String roomLabel, List<String> socialLogins, LoginPlan loginPlan) {}

  public record View(String loginTitle, List<String> loginLines, List<Entry> assistants) {}

  private final View view;

  /**
   * 지금 부를 수 있는 비서마다 잘하는 일·아쉬운 점 한 줄씩(원장 2026-12-16 「모두 장단점이 있으니 코디가 잘 활용해 최적의 비서실장」).
   * 코디가 일을 나눌 때 같은 사실을 보도록 묻기·맡기기 도구 설명에 붙는다. 목록 파일(assistant-catalog.json)이 단일 출처다.
   */
  /**
   * 네이버 일의 길(원장 실사용 2026-12-16): 네이버 버드는 앱 안 브라우저로 네이버 서비스에 잘 닿고, 다른 비서는 네이버 접속이 거의 막힌다.
   * 묻기·맡기기 도구 설명에 사실로 붙는다.
   */
  public static final String NAVER_ROUTE =
      "네이버 일(네이버 검색·지도·예약·쇼핑·카페·블로그·스마트스토어 등)은 앱 안 브라우저로 네이버에 잘 닿는 네이버 버드에게 맡깁니다."
          + " 다른 비서는 원장 실사용(2026-12-16)에서 네이버 연결이 거의 막혔습니다.";

  public static String strengths() {
    var out = new StringBuilder("비서별 잘하는 일 / 아쉬운 점:");
    for (var e : new AssistantCatalog().entries()) {
      if (e.status() != Status.AVAILABLE) continue;
      out.append(' ').append(e.name()).append('(').append(e.id()).append(")=").append(e.goodAt())
          .append(" / ").append(e.weakAt()).append(';');
    }
    return out.append(" 일마다 잘하는 비서에게 나눠 맡기고 결과를 한데 모읍니다.").toString();
  }

  public AssistantCatalog() {
    this(load());
  }

  AssistantCatalog(CatalogFile file) {
    this.view = validate(file);
  }

  public View view() {
    return view;
  }

  public List<Entry> entries() {
    return view.assistants();
  }

  public Optional<Entry> find(String id) {
    if (id == null) return Optional.empty();
    String key = id.strip().toLowerCase(Locale.ROOT);
    return entries().stream().filter(entry -> entry.id().equals(key)).findFirst();
  }

  private static CatalogFile load() {
    try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
      return JsonMapper.builder().build().readValue(in, CatalogFile.class);
    } catch (IOException e) {
      throw new IllegalStateException("비서 목록(" + RESOURCE + ")을 읽지 못했습니다.", e);
    }
  }

  static View validate(CatalogFile file) {
    if (file == null || file.loginGuide() == null || file.assistants() == null || file.assistants().isEmpty())
      throw invalid("loginGuide와 assistants가 필요합니다.");
    var guide = file.loginGuide();
    require(guide.title(), 40, "loginGuide.title");
    if (guide.lines() == null || guide.lines().isEmpty()) throw invalid("loginGuide.lines가 필요합니다.");
    for (String line : guide.lines()) noSecretAsk(require(line, 200, "loginGuide.lines"));
    var ids = new HashSet<String>();
    var entries = new ArrayList<Entry>();
    for (Raw raw : file.assistants()) {
      if (raw == null || raw.id() == null || !ID.matcher(raw.id()).matches()) throw invalid("id는 소문자·숫자·- 40자 이내입니다.");
      if (!ids.add(raw.id())) throw invalid("같은 id가 두 번 있습니다: " + raw.id());
      String name = require(raw.name(), 40, raw.id() + ".name");
      String goodAt = noSecretAsk(require(raw.goodAt(), LINE_LIMIT, raw.id() + ".goodAt"));
      String weakAt = noSecretAsk(require(raw.weakAt(), LINE_LIMIT, raw.id() + ".weakAt"));
      String connectHow = noSecretAsk(require(raw.connectHow(), LINE_LIMIT, raw.id() + ".connectHow"));
      String label = require(raw.roomLabel(), AssistantRoomService.LABEL_LIMIT, raw.id() + ".roomLabel");
      AssistantRoomService.assistantLabel(label);
      Join join = enumOf(Join.class, raw.join(), raw.id() + ".join");
      Status status = enumOf(Status.class, raw.status(), raw.id() + ".status");
      String pkg = blank(raw.androidPackage()) ? null : raw.androidPackage().strip();
      if (pkg != null && !PACKAGE.matcher(pkg).matches()) throw invalid(raw.id() + ".androidPackage 모양이 아닙니다.");
      String ios = blank(raw.iosUrl()) ? null : raw.iosUrl().strip();
      if (ios != null && !IOS.matcher(ios).matches()) throw invalid(raw.id() + ".iosUrl은 앱스토어 주소여야 합니다.");
      if (status == Status.AVAILABLE && pkg == null && ios == null && join != Join.RELAY)
        throw invalid(raw.id() + "는 설치 주소가 하나는 있어야 합니다.");
      List<String> logins = raw.socialLogins() == null ? List.of()
          : raw.socialLogins().stream().map(p -> require(p, 20, raw.id() + ".socialLogins")).toList();
      entries.add(new Entry(raw.id(), name, goodAt, weakAt, connectHow, pkg, pkg == null ? null : PLAY + pkg, ios, join, status,
          blank(raw.availableFrom()) ? null : raw.availableFrom().strip(), label, logins,
          new LoginPlan(pkg, logins, buttonTexts(logins), STOP_BEFORE)));
    }
    return new View(guide.title().strip(), guide.lines().stream().map(String::strip).toList(), List.copyOf(entries));
  }

  /** 앱 첫 화면에서 찾을 소셜 로그인 단추 글(한국어·영어). 휴대폰 손은 이 중 하나와 같은 단추만 누른다. */
  static List<String> buttonTexts(List<String> providers) {
    var texts = new ArrayList<String>();
    for (String p : providers) {
      texts.add(p + "로 계속하기");
      texts.add(p + "로 로그인");
      texts.add("Continue with " + p);
      texts.add("Sign in with " + p);
    }
    return List.copyOf(texts);
  }

  private static String noSecretAsk(String text) {
    if (ASKS_SECRET.matcher(text).find()) throw invalid("안내 글에 비밀번호·인증번호를 묻는 말이 있습니다.");
    return text;
  }

  private static <E extends Enum<E>> E enumOf(Class<E> type, String value, String field) {
    try {
      return Enum.valueOf(type, value == null ? "" : value.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw invalid(field + " 값을 확인해 주세요.");
    }
  }

  private static String require(String value, int max, String field) {
    if (blank(value) || value.strip().length() > max) throw invalid(field + "는 1~" + max + "자입니다.");
    return value.strip();
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  private static IllegalStateException invalid(String reason) {
    return new IllegalStateException("비서 목록 오류: " + reason);
  }
}
