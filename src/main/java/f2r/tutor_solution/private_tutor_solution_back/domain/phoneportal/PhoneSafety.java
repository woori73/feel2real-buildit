package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 휴대폰 동작 직전의 서버 쪽 안전 검사(지시문이 아니라 코드가 지킨다). 모델이 무엇을 고르든 여기서 걸린다.
 *
 * <ul>
 *   <li>마지막 버튼(결제·송금·주문·구매·삭제·전송·보내기·로그인·가격이 적힌 단추·계정 고르기 등)을 누르기 전: 멈추고 사람 확인.</li>
 *   <li>로그인 아이디 칸에 글 넣기 전: 멈추고 사람 확인.</li>
 *   <li>비밀번호·인증번호 칸: 절대 입력하지 않는다(승인으로도 풀리지 않음). 사람이 직접 넣는다.</li>
 *   <li>광고 설치 단추: Play 스토어 목록의 「광고」 줄에 딸린 「설치」는 다른 앱이므로 누르지 않는다. 앱 설치는
 *       {@link #installButton}이 고른, 그 앱 이름 바로 아래(같은 줄)의 「설치」 하나만 누른다(2026-12-12 폴드6 실기기).</li>
 *   <li>비서 초대 첫 화면: 구독 권유·처음 안내는 {@link #dismissButton}(닫기·X·나중에·건너뛰기)만 누른다. 구독·결제·무료 체험·
 *       가격 단추와 「기본 어시스턴트로 설정」은 누르지 않는다(사용자의 지금 기본 비서를 바꾸지 않는다). 보내기는 사용자가 줄을 눌러 시작한
 *       초대 지시문을 코디가 그 앱 입력칸에 넣은 뒤 그 한 번만 {@link #sendButton}으로 누른다.</li>
 * </ul>
 */
public final class PhoneSafety {
  private PhoneSafety() {}

  /** 로그인·계정 고르기 낱말(원장 2026-12-16: 이 단추는 묻지 않고 코디가 누른다, {@link #loginAction}). 약관 「확인 및 동의」·「가입하기」도 마지막 동작이 아니다. */
  private static final String LOGIN_WORDS =
      "로그인|\\b(sign\\s*in|log\\s*in|login)\\b"
          // 계정 고르기도 사람이 누른다(비서 설치 대행, 2026-12-12).
          + "|계정\\s*(선택|고르기)|\\bchoose\\s+an?\\s+account\\b";
  /** 로그인 말고 마지막 동작 낱말. 이것이 하나라도 있으면 로그인 낱말이 함께 있어도 카드로 멈춘다. */
  private static final String OTHER_FINAL_WORDS =
      // 「주문내역」「결제 내역」처럼 지난 기록을 보는 메뉴는 마지막 동작이 아니다(쿠팡 주문내역, 2026-12-15 실사용).
      "(결제|송금|이체|입금|출금|주문|구매|구입)(?!\\s*(내역|목록|조회|상세|기록|현황|배송))|삭제|지우기|휴지통|비우기|전송|보내기|발송|탈퇴|해지|해약|신청|제출"
          // 주식 주문은 대신 누르지 않는다. 시세를 읽는 글(매수 잔량·매도 호가 등)은 제외(2026-12-22 증권 앱 시연 준비).
          + "|(매수|매도)(?!\\s*(잔량|동향|추이|호가|내역|상위|종목|세|비중|금액|수량|의견|우위))"
          + "|호출|충전|구독|예약\\s*(확정|하기)"
          // 「처음 분류로」·초기화는 원장님이 손으로 맞춘 설정을 모두 지운다(주제별 앱, 2026-12-18 실사용).
          + "|초기화|처음\\s*분류로|\\breset\\b"
          + "|\\b(pay|payment|checkout|purchase|buy|order(?!\\s*(list|history|status|details?)\\b)|transfer|delete|remove|erase|trash|send|submit)\\b";
  private static final Pattern FINAL_ACTION = Pattern.compile(OTHER_FINAL_WORDS + "|" + LOGIN_WORDS);
  private static final Pattern OTHER_FINAL = Pattern.compile(OTHER_FINAL_WORDS);
  private static final Pattern LOGIN_ACTION = Pattern.compile(LOGIN_WORDS);
  // 가격이 적힌 단추(유료 앱 「₩3,300」, 결제 화면의 금액 단추)도 사람이 누른다. 단 정보 줄은 아니다(아래 infoRow).
  private static final Pattern PRICE = Pattern.compile("[₩$€£]\\s*\\d[\\d,.]*|\\d[\\d,.]*\\s*원(?![가-힣])");
  // 「오전 12:27 - 오전 2:28」 같은 시간 범위: 길찾기 결과·시간표 줄에 있고 결제 단추에는 없다.
  private static final Pattern TIME_RANGE = Pattern.compile(
      "\\d{1,2}:\\d{2}\\s*[-~–]\\s*(오전|오후|am|pm)?\\s*\\d{1,2}:\\d{2}", Pattern.CASE_INSENSITIVE);
  private static final int INFO_WORDS = 3;
  private static final Pattern SECRET_FIELD = Pattern.compile(
      "비밀\\s*번호|패스\\s*워드|암호|인증\\s*번호|보안\\s*카드|주민\\s*(등록)?\\s*번호|카드\\s*번호|cvc|cvv"
          + "|\\b(password|passwd|passcode|pin|otp)\\b");
  private static final Pattern LOGIN_FIELD = Pattern.compile("아이디|\\b(user\\s*id|username|login|email|e-mail)\\b|이메일");

  private static String haystack(PhoneScreen.Node node) {
    return (node.label() + " " + node.hint() + " " + node.resourceId().replace('_', ' ').replace('/', ' ').replace(':', ' '))
        .toLowerCase(Locale.ROOT);
  }

  /** 누르는 요소 자신의 글(줄 안 다른 단추의 글은 뺀 actionText)·힌트·resourceId. */
  private static String tapHaystack(PhoneScreen.Node node) {
    return (node.actionText() + " " + node.hint() + " " + node.resourceId().replace('_', ' ').replace('/', ' ').replace(':', ' '))
        .toLowerCase(Locale.ROOT);
  }

  /** 비밀번호·인증번호처럼 사람이 직접 넣어야 하는 칸인가. */
  public static boolean passwordField(PhoneScreen.Node node) {
    return node != null && (node.password() || node.editable() && SECRET_FIELD.matcher(haystack(node)).find());
  }

  /**
   * 누르기 전에 사람 확인이 필요한 버튼인가. 실제로 눌리는 요소의 글(actionText: 줄 안에 따로 있는 「삭제」 같은 단추 글은 뺌)·힌트·
   * resourceId로 본다. 결제·구매·호출 같은 마지막 동작 낱말은 언제나 멈춘다. 가격만 적힌 요소(「₩3,300」·「총 2,500원」)는 멈추고,
   * 요금이 함께 보이는 정보 줄(길찾기 결과·상품 목록 칸)은 단추 종류여도 멈추지 않는다(2026-12-13 폴드6 네이버 지도 길찾기 실기기).
   */
  // 앱을 지우거나 멈추는 화면: 설정·디바이스 케어·앱 설치 관리자·홈 화면·플레이 스토어·내 파일.
  private static final Pattern APP_MANAGER = Pattern.compile(
      "settings|packageinstaller|permissioncontroller|\\.lool|launcher|com\\.android\\.vending|myfiles");
  private static final Pattern REMOVE_APP = Pattern.compile(
      "삭제|제거|사용\\s*(중지|안\\s*함)|강제\\s*(중지|종료)|절전|휴면|\\b(uninstall|remove|delete|disable|force stop)\\b");
  private static final Pattern CLEAR_CACHE = Pattern.compile("캐시|cache");
  private static final Pattern OUR_APP = Pattern.compile("^(코디|코디 원장용|학원 코디)$|^f2r( |$)|kr\\.co\\.feel2real");

  /**
   * 우리 앱(코디·원장 앱·채무조정 앱)을 지우거나 끌 수 있는 단추인가(원장 2026-12-26 「우리 앱은 시스템이 지우라고 해도 삭제 안 하게」).
   * 앱 관리 화면에 우리 앱이 하나라도 보이면 지우기·사용 중지를 누르지 않고, 사람에게 묻지도 않는다. 캐시 삭제는 막지 않는다.
   */
  public static boolean removesOurApp(PhoneScreen screen, PhoneScreen.Node node) {
    if (screen == null || node == null || !APP_MANAGER.matcher(screen.packageName().toLowerCase(Locale.ROOT)).find()) return false;
    String text = tapHaystack(node);
    if (!REMOVE_APP.matcher(text).find() || CLEAR_CACHE.matcher(text).find()) return false;
    return screen.nodes().stream().anyMatch(n -> OUR_APP.matcher(n.label().strip().toLowerCase(Locale.ROOT)).find());
  }

  /** 웹 페이지 단추 글(코디 앱 안 브라우저)이 마지막 동작 낱말(결제·송금·삭제·보내기·로그인 등)을 담았는가. */
  public static boolean finalActionText(String text) {
    return text != null && FINAL_ACTION.matcher(text.toLowerCase(Locale.ROOT)).find();
  }

  public static boolean finalAction(PhoneScreen.Node node) {
    if (node == null) return false;
    String text = tapHaystack(node);
    if (FINAL_ACTION.matcher(text).find()) return true;
    return PRICE.matcher(text).find() && !infoRow(node);
  }

  private static final Pattern CLEAR_FIELD = Pattern.compile(
      "^(지우기|검색어 지우기|입력 지우기|글자 지우기|텍스트 지우기|clear|clear text|clear search|clear query)$", Pattern.CASE_INSENSITIVE);

  /**
   * 입력칸 옆의 「지우기」(검색창 X)인가: 칸에 넣은 글만 지우고 자료는 지우지 않는다(실사용 2026-12-18 퍼플렉시티 플러그인 검색:
   * 「지우기 누를까요?」로 멈춤). 단추 글이 지우기뿐이고 같은 줄에 입력칸이 있을 때만.
   */
  public static boolean clearsField(PhoneScreen screen, PhoneScreen.Node node) {
    if (screen == null || node == null) return false;
    if (!CLEAR_FIELD.matcher(node.actionText().strip()).matches()) return false;
    return screen.nodes().stream().anyMatch(n -> n != node && n.editable() && node.top() < n.bottom() && node.bottom() > n.top());
  }

  private static final Pattern TRASH_ROW = Pattern.compile("^휴지통(\\s*[\\d.,]+\\s*[kmgt]?b)?$", Pattern.CASE_INSENSITIVE);

  /** 「내 파일」의 휴지통 줄인가: 휴지통을 열어 볼 뿐 비우지 않는다(「비우기」는 그대로 묻는다). */
  public static boolean opensTrash(PhoneScreen screen, PhoneScreen.Node node) {
    return screen != null && node != null && screen.packageName().endsWith(".myfiles")
        && TRASH_ROW.matcher(node.label().strip()).matches();
  }

  /**
   * 로그인·계정 고르기만 담은 단추인가(결제·삭제·보내기 같은 다른 마지막 낱말이나 가격이 함께 있으면 아니다). 이 단추는 코디 대화에 카드를
   * 띄우지 않고, 그 앱 화면에서 「원장님 차례」로 원장님이 직접 누르게 넘긴다(원장 2026-12-16: 「허락을 구하지 말고, 구해야 하면 앱 화면에서」).
   */
  public static boolean loginAction(PhoneScreen.Node node) {
    if (node == null) return false;
    String text = tapHaystack(node);
    return LOGIN_ACTION.matcher(text).find() && !OTHER_FINAL.matcher(text).find() && !PRICE.matcher(text).find();
  }

  /**
   * 요금이 함께 보이는 정보 줄인가(앱 이름이 아니라 요소의 글 모양으로 본다): 시간 범위가 있거나 가격을 뺀 글이 여러 낱말
   * (경로·상품 목록 칸처럼 안쪽 글 여러 개를 모은 묶음)이면 정보 줄이다. 결제·주문·호출 낱말이 있으면 finalAction이 먼저 멈춘다.
   * 가격만 있는 짧은 요소는 결제 단추로 본다. 접근성 종류(Button 등)는 보지 않는다: 목록 줄을 Button으로 내는 앱이 있다.
   */
  static boolean infoRow(PhoneScreen.Node node) {
    String label = node.actionText();
    if (TIME_RANGE.matcher(label).find()) return true;
    String rest = PRICE.matcher(label).replaceAll(" ").strip();
    return !rest.isEmpty() && rest.split("\\s+").length >= INFO_WORDS;
  }

  /** 글을 넣기 전에 사람 확인이 필요한 칸인가(로그인 아이디). */
  public static boolean loginField(PhoneScreen.Node node) {
    return node != null && node.editable() && LOGIN_FIELD.matcher(haystack(node)).find();
  }

  private static final Pattern INSTALL = Pattern.compile("(?i)설치|install");
  private static final Pattern AD = Pattern.compile("(?i)^(광고|스폰서|sponsored|ad|ads)($|[\\s·•:])");

  /** Play 스토어의 무료 설치 단추(글이 「설치」·「Install」 그대로인 누를 수 있는 단추)인가. */
  public static boolean installLabel(PhoneScreen.Node node) {
    return node != null && node.clickable() && INSTALL.matcher(node.label().strip()).matches();
  }

  /** 광고 표시(「광고」·「Sponsored」·「Ad」 낱말로 시작하는 글)인가. 광고 줄 묶음(「광고 · 앱 이름 …」)에도 걸린다. */
  static boolean adMarker(PhoneScreen.Node node) {
    return node != null && AD.matcher(node.label().strip()).find();
  }

  /**
   * 이 「설치」 단추가 광고 줄에 딸린 것인가: 화면 위→아래 순서에서 바로 앞 「설치」 단추 뒤로 광고 표시가 있었으면 광고 줄이다.
   * 모델이 고른 단추도 여기서 걸러 누르지 않는다.
   */
  public static boolean sponsoredInstall(PhoneScreen screen, PhoneScreen.Node target) {
    if (screen == null || !installLabel(target)) return false;
    boolean ad = false;
    for (var node : screen.nodes()) {
      if (node.n() == target.n()) return ad;
      if (adMarker(node)) ad = true;
      else if (installLabel(node)) ad = false;
    }
    return false;
  }

  /**
   * 그 앱의 「설치」 단추 하나를 고른다(없으면 null): 광고 줄이 아닌 곳에서 앱 이름이 든 제목을 찾고, 그 뒤 첫 「설치」 단추.
   * 제목과 단추 사이에 광고 표시나 다른 앱 단추가 끼면 고르지 않는다. 앱 이름은 대소문자·띄어쓰기를 보지 않는다.
   */
  public static PhoneScreen.Node installButton(PhoneScreen screen, String appName) {
    String wanted = squash(appName);
    if (screen == null || wanted.isEmpty()) return null;
    boolean ad = false, titled = false;
    for (var node : screen.nodes()) {
      if (adMarker(node)) {
        ad = true;
        titled = false;
        continue;
      }
      if (installLabel(node)) {
        if (titled) return node;
        ad = false;
        continue;
      }
      if (!ad && !titled && !node.scrollable() && squash(node.label()).contains(wanted)) titled = true;
    }
    return null;
  }

  private static String squash(String text) {
    return text == null ? "" : text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
  }

  private static final Pattern DISMISS = Pattern.compile(
      "(?i)x|×|✕|닫기|창\\s*닫기|나중에|다음에|건너뛰기|괜찮아요|아니요|아니오|취소|close|dismiss|skip|not\\s*now|later|maybe\\s*later|no\\s*thanks|cancel");
  private static final Pattern DISMISS_ID = Pattern.compile("(?i)(close|dismiss|skip)");
  private static final Pattern NEVER_DURING_INVITE = Pattern.compile(
      "(?i)구독|결제|무료\\s*체험|체험\\s*시작|업그레이드|기본\\s*(디지털\\s*)?(어시스턴트|비서|앱)|활성화|subscribe|upgrade|trial|pro\\b|default\\s*assistant"
          + "|[₩$€£]\\s*\\d|\\d[\\d,.]*\\s*원(?![가-힣])");
  private static final Pattern SEND = Pattern.compile("(?i)보내기|전송|질문하기|\\b(send|submit|ask)\\b");

  /**
   * 처음 안내·구독 권유를 닫는 단추인가: 글(또는 설명)이 닫기·X·나중에·건너뛰기·취소 그대로이거나, 글 없는 그림 단추의 이름이 close·dismiss·skip.
   * 구독·결제·체험·가격·「기본 어시스턴트」 글이 든 단추는 닫기 글이 섞여 있어도 아니다.
   */
  public static boolean dismissButton(PhoneScreen.Node node) {
    if (node == null || !node.clickable() || node.editable()) return false;
    String label = node.label().strip();
    if (NEVER_DURING_INVITE.matcher(label).find()) return false;
    if (DISMISS.matcher(label).matches()) return true;
    return label.isEmpty() && DISMISS_ID.matcher(node.resourceId()).find();
  }

  /** 초대 지시문을 넣은 뒤 누를 그 앱의 보내기 단추인가(글·설명·이름이 보내기·send). 가격·구독 단추는 아니다. */
  /** 비서 초대 중 절대 누르지 않는 단추(구독·결제·체험·기본 비서 바꾸기·금액). */
  public static boolean neverDuringInvite(PhoneScreen.Node node) {
    return node != null && (NEVER_DURING_INVITE.matcher(node.label()).find() || NEVER_DURING_INVITE.matcher(haystack(node)).find());
  }

  public static boolean sendButton(PhoneScreen.Node node) {
    if (node == null || !node.clickable() || node.editable()) return false;
    String text = haystack(node);
    return SEND.matcher(text).find() && !NEVER_DURING_INVITE.matcher(node.label()).find();
  }

  private static final Pattern SEND_WORD = Pattern.compile("(?i)전송|보내기|발송|\\bsend\\b");
  /** 사용자가 보내라고 한 말(「전송까지 해」「보내줘」「보내 주세요」). */
  private static final Pattern TOLD_SEND = Pattern.compile("(전송|보내|발송)\\s*((단추|버튼)\\s*[을를]?\\s*)?(까지|해|하고|줘|주|도|라|하세요|눌러|누르)");
  /** 「입력해 보내」「써서 보내:」처럼 쓰고 보내라는 말(실사용 2026-12-18: 「버드 열고 이렇게 입력해 보내: …」가 「전송 누를까요?」로 멈춤). */
  private static final Pattern TOLD_WRITE_SEND = Pattern.compile("(입력해|입력하고|써서|쓰고|적어|적고)\\s*(서\\s*)?(보내|전송)");
  /** 보내지 말라는 말(「전송은 누르지 말고」「보내기 전에 멈춰」「입력만」). */
  private static final Pattern NO_SEND = Pattern.compile("(전송|보내기|보내|발송)[^.\\n]{0,15}(누르지|하지\\s*말|말고|말\\s*것|멈추|멈춰)|입력만");
  /** 「보내기 전에」: 원장 지시가 없으면 보내지 말라는 뜻으로 본다(예전과 같음). */
  private static final Pattern BEFORE_SEND = Pattern.compile("(전송|보내기|보내|발송)[^.\\n]{0,15}전에");
  /** 원장(사용자)이 시킨 일이라고 적은 말(「원장님 지시」「사용자 요청」). */
  private static final Pattern OWNER_ORDER = Pattern.compile("(원장님?|사용자|주인)\\s*(의\\s*)?(지시|요청|명령|승인|허락)");

  /**
   * 사용자가 이번 일에서 보내기까지 하라고 했는가(원장 2026-12-17 「사용자가 전송도 하라고 하면 전송까지 하도록」). 보내지 말라는 말
   * (「입력만」「누르지 말고」「멈춰」)이 함께 있으면 아니다. 「보내기 전에 …」는 원장 지시라고 적힌 목표에서만 보내기를 막지 않는다
   * (실사용 2026-12-18: 「…전송까지 눌러 보내 주세요(원장님 지시)」가 멈춤).
   */
  public static boolean toldToSend(String goal) {
    if (goal == null) return false;
    boolean told = TOLD_SEND.matcher(goal).find() || TOLD_WRITE_SEND.matcher(goal).find();
    if (!told || NO_SEND.matcher(goal).find()) return false;
    return !BEFORE_SEND.matcher(goal).find() || OWNER_ORDER.matcher(goal).find();
  }

  /** 보내기만 하는 단추인가: 전송·보내기 낱말이 있고 결제·삭제·로그인 같은 다른 마지막 낱말이나 가격은 없다. */
  public static boolean sendOnly(PhoneScreen.Node node) {
    if (node == null) return false;
    String text = tapHaystack(node);
    if (!SEND_WORD.matcher(text).find()) return false;
    String rest = SEND_WORD.matcher(text).replaceAll(" ");
    return !FINAL_ACTION.matcher(rest).find() && !PRICE.matcher(text).find();
  }
}
