package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 미리 허용한 AI 비서 채널에 질문 보내기(원장 결정 B안 2026-12-12). 보내기는 원래 사람 승인이지만, 아래를 모두 만족할 때만 코디가 바로 누른다.
 * 하나라도 어긋나면 지금처럼 승인 카드로 멈춘다. 모델은 이 판단을 바꿀 수 없다(서버 코드가 화면 트리와 보낼 글을 직접 본다).
 *
 * <ul>
 *   <li>허용 목록이 비어 있지 않다(기본은 비어 있음 = 늘 승인). 단 휴대폰 자체 비서는 기본 허용(아래).</li>
 *   <li>지금 앞에 뜬 앱 패키지와, 화면 위쪽 제목(대화방·채널 이름)이 목록의 한 줄과 둘 다 정확히 같다(띄어쓰기만 하나로 맞춤).</li>
 *   <li>누르려는 단추가 보내기 단추이고 결제·삭제·로그인 같은 다른 마지막 동작 글이 섞여 있지 않다. 화면에 비밀번호·로그인 칸이 없다.</li>
 *   <li>보낼 글은 이번 작업에서 코디가 입력칸에 넣은 글이고, 입력칸에 지금 그 글이 그대로 들어 있다.</li>
 *   <li>그 글에 학생 이름(원장 학원 명단)·전화번호·이메일·주민번호·계좌·점수·등급이 없다. 명단을 확인할 수 없으면 승인.</li>
 * </ul>
 *
 * <p>허용 목록은 원장이 코디 설정 화면(「허용한 AI 채널」)에서 직접 넣고 지운다(원장·학원별 DB, V1225 {@code phone_ai_channels}).
 * 판단할 때마다 그 원장·학원의 목록을 새로 읽는다. 보낼 글·채널 이름·학생 이름은 로그와 동작 기록에 남기지 않는다.
 *
 * <p>휴대폰 자체 비서(제조사·OS 비서, {@link #DEVICE_ASSISTANTS})는 목록에 넣지 않아도 기본 허용 채널이다(원장 2026-12-13): 코디 도우미가
 * 설정 위치를 모를 때 그 비서에게 휴대폰 사용법을 묻고 답을 읽어 이어 간다. 제목 확인만 빠지고 나머지 검사(보내기 단추만·로그인 화면
 * 아님·코디가 넣은 글 그대로·개인정보 패턴·학생 이름)는 똑같이 하며, 짧은 질문({@link #DEVICE_QUESTION_LIMIT}자 이하)만 바로 보낸다.
 */
@Slf4j
@Component
public class PhoneAiChannels {
  /** 허용 목록 한 줄: 앱 패키지 + 화면에 보이는 채널(대화방) 이름. */
  public record Channel(String pkg, String name) {}

  /** 판단 결과. auto면 바로 보내도 된다. reason은 기록용 짧은 영문 낱말(글·이름 없음). */
  public record Verdict(boolean auto, String reason, Channel channel) {
    static Verdict approval(String reason) {
      return new Verdict(false, reason, null);
    }
  }

  /** 제목으로 보는 화면 위쪽 범위(화면 높이 대비). 아래쪽 대화 글·입력칸에 같은 글이 있어도 제목으로 치지 않는다. */
  static final double TITLE_AREA = 0.2;

  private static final Pattern SEND_WORDS = Pattern.compile("(?i)보내기|전송|질문하기|\\b(send|submit|ask)\\b");
  private static final Pattern LANDLINE =
      Pattern.compile("(?<!\\d)0(?:2|[3-6][1-5]|70)[ .-]*\\d{3,4}[ .-]*\\d{4}(?!\\d)");
  private static final Pattern MOBILE = Pattern.compile("01[016789](?:[ .-]*\\d){7,8}");
  private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
  /** 점수·등급·석차(학생 성적으로 볼 수 있는 글). 일반 질문도 걸릴 수 있지만, 걸리면 승인으로 갈 뿐이다. */
  private static final Pattern SCORE = Pattern.compile(
      "(?<![\\d.])\\d{1,3}(?:\\.\\d+)?\\s*점(?![심선])|\\d\\s*등급|석차|등수|성적표|\\d{1,3}\\s*/\\s*\\d{1,3}\\s*점");
  /** 이름(성 뺀 부분) 뒤에 붙으면 사람을 부르는 말로 보는 꼬리. */
  private static final String CALL_SUFFIX = "(학생|씨|님|군|양|이가|이는|이를|이의|이랑|이한테|이에게|이도|이만|가|는|를|의|한테|에게)";

  /**
   * 기본 허용 채널: 휴대폰에 들어 있는 비서 앱 패키지 → 기록에 남길 채널 이름. 이 앱이 앞에 떠 있으면 허용 목록·제목 없이 채널로 본다.
   * 제조사 비서(제조사 휴대폰), OS 회사 비서(그 밖의 안드로이드: 검색 앱·비서 앱).
   */
  static final Map<String, String> DEVICE_ASSISTANTS = Map.of(
      "com.samsung.android.bixby.agent", "휴대폰 비서",
      "com.google.android.googlequicksearchbox", "휴대폰 비서",
      "com.google.android.apps.bard", "휴대폰 비서");
  /**
   * 기본 허용 AI 앱(원장 결정 2026-12-15 「AI 앱 전송 자동 승인」): 다른 앱에서 「전송」마다 코디 화면으로 돌아와 승인하던 불편을 없앤다.
   * AI 비서 앱 대화창에 질문을 보내는 것만 해당하고, 사람에게 보내는 메신저·문자는 지금처럼 승인한다.
   * 앱 이름(OS가 주는 앞 앱 이름)이나 알려진 패키지로 본다. 메신저 패키지는 앱 이름으로 보지 않는다.
   */
  static final Map<String, String> AI_APP_PACKAGES = Map.of(
      "com.openai.chatgpt", "ChatGPT",
      "com.anthropic.claude", "Claude",
      "ai.perplexity.app.android", "Perplexity",
      "com.microsoft.copilot", "Copilot",
      "ai.x.grok", "Grok",
      // 원장 2026-12-17 실사용: 피클은 전송을, 버드는 실행을 원장이 대신 눌렀다. 비서방 일을 맡기는 AI 비서 앱이다.
      "com.pickle.client", "피클",
      "com.facebook.aura", "뮤즈",
      "com.naver.nep", "버드");
  private static final Pattern AI_APP_NAME = Pattern.compile(
      "(?i)에이닷|이음큐브|톡톡박사|국민비서|chatgpt|챗gpt|챗지피티|gemini|제미나이|claude|클로드|perplexity|퍼플렉시티|copilot|코파일럿"
          + "|뤼튼|wrtn|클로바|clova|grok|그록|deepseek|딥시크");
  private static final java.util.Set<String> MESSENGERS = java.util.Set.of(
      "com.kakao.talk", "com.samsung.android.messaging", "com.google.android.apps.messaging", "jp.naver.line.android",
      "org.telegram.messenger", "com.whatsapp", "com.facebook.orca", "com.discord", "com.instagram.android",
      "com.nhn.android.band", "com.android.mms");
  /** 메신저 앱인가: 엔터가 사람에게 보내기가 될 수 있어 엔터 누르기를 하지 않는다. */
  public static boolean messenger(String pkg) {
    return pkg != null && MESSENGERS.contains(pkg);
  }

  /** 카카오톡 안 AI 대화방: 화면 위쪽 제목에 이 이름이 있으면 AI 대화방으로 본다(사람 대화방은 승인). */
  private static final Pattern KAKAO_AI_ROOM = Pattern.compile("(?i)톡톡박사|AI\\s*국민비서|카나나|kanana|하츠");

  /** 휴대폰 비서에 바로 보내는 질문의 최대 길이(휴대폰 사용법 한 문장). 넘으면 승인. */
  static final int DEVICE_QUESTION_LIMIT = 200;

  /** 원장 한 명·학원 하나가 둘 수 있는 채널 수. */
  static final int MAX_CHANNELS = 20;
  static final int NAME_LIMIT = 60;
  private static final Pattern PACKAGE = Pattern.compile("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+");

  private final PhoneAiChannelStore store;
  private final PhoneStudentNames roster;
  private final PhonePortalStore events;
  private final InstantSource clock;

  @Autowired
  public PhoneAiChannels(PhoneAiChannelStore store, PhoneStudentNames roster, PhonePortalStore events, InstantSource clock) {
    this.store = store;
    this.roster = roster;
    this.events = events;
    this.clock = clock;
  }

  /** 허용 목록이 비어 있고 학원 명단을 모르는 구성(시험·기본값). 학원 작업은 늘 승인. */
  static PhoneAiChannels none() {
    return new PhoneAiChannels(EMPTY, academy -> null, null, Instant::now);
  }

  private static final PhoneAiChannelStore EMPTY = new PhoneAiChannelStore() {
    @Override public List<Row> list(long userId, long academyId) { return List.of(); }
    @Override public long add(long userId, long academyId, String appPackage, String channelName, Instant now) {
      throw new IllegalStateException("저장할 수 없어요.");
    }
    @Override public boolean delete(long userId, long academyId, long id) { return false; }
  };

  /* ---------------- 원장 설정(코디 설정 화면) ---------------- */

  /** 이 원장·학원이 허용한 채널(넣은 순서). */
  public List<PhoneAiChannelStore.Row> list(long userId, long academyId) {
    return store.list(userId, academyId);
  }

  /** 채널 한 줄을 더한다. 앱 패키지 모양·이름 길이를 보고, 같은 줄이 있으면 IllegalStateException. */
  public PhoneAiChannelStore.Row add(long userId, long academyId, String appPackage, String channelName) {
    String pkg = appPackage == null ? "" : appPackage.strip();
    String name = normalize(channelName);
    if (pkg.length() > 200 || !PACKAGE.matcher(pkg).matches()) throw new IllegalArgumentException("앱을 골라 주세요.");
    if (name.isEmpty() || name.length() > NAME_LIMIT || name.chars().anyMatch(Character::isISOControl))
      throw new IllegalArgumentException("채널 이름을 확인해 주세요.");
    if (store.list(userId, academyId).size() >= MAX_CHANNELS)
      throw new IllegalStateException("AI 채널은 " + MAX_CHANNELS + "개까지 넣을 수 있어요.");
    var now = clock.instant();
    long id = store.add(userId, academyId, pkg, name, now);
    event(userId, "ai_channel_add");
    return new PhoneAiChannelStore.Row(id, pkg, name, now);
  }

  /** 채널 한 줄을 지운다(물리 삭제). 이 원장·학원의 줄이 아니면 IllegalArgumentException. */
  public void remove(long userId, long academyId, long id) {
    if (!store.delete(userId, academyId, id)) throw new IllegalArgumentException("지울 채널을 찾지 못했어요.");
    event(userId, "ai_channel_delete");
  }

  /** 설정 변경 기록: 동작 종류만(채널 이름·앱은 남기지 않는다). */
  private void event(long userId, String action) {
    if (events == null) return;
    try {
      events.logEvent(userId, "settings", 0, action, "ok", clock.instant());
    } catch (RuntimeException failed) {
      log.debug("phone ai channel event log failed type={}", failed.getClass().getSimpleName());
    }
  }

  private List<Channel> channels(long userId, long academyId) {
    return store.list(userId, academyId).stream().map(r -> new Channel(r.appPackage(), normalize(r.channelName()))).toList();
  }

  /** 띄어쓰기를 하나로 맞추고 앞뒤를 자른다(대소문자는 그대로 = 정확히 같은 이름만). */
  static String normalize(String text) {
    return text == null ? "" : text.replaceAll("\\s+", " ").strip();
  }

  /** 지금 화면이 허용된 채널 대화방인가: 패키지가 같고, 위쪽 제목 글 하나가 채널 이름과 정확히 같다. */
  static Channel channelOn(PhoneScreen screen, List<Channel> channels) {
    if (screen == null || channels.isEmpty()) return null;
    int limit = screen.height() > 0 ? (int) (screen.height() * TITLE_AREA) : Integer.MAX_VALUE;
    for (var channel : channels) {
      if (!channel.pkg().equals(screen.packageName())) continue;
      for (var node : screen.nodes()) {
        if (node.editable() || node.top() > limit) continue;
        if (normalize(node.label()).equals(channel.name())) return channel;
      }
    }
    return null;
  }

  /** 지금 앞에 뜬 앱이 휴대폰 자체 비서면 그 기본 채널, 아니면 null. */
  static Channel deviceAssistant(PhoneScreen screen) {
    if (screen == null) return null;
    String name = DEVICE_ASSISTANTS.get(screen.packageName());
    return name == null ? null : new Channel(screen.packageName(), name);
  }

  /** 지금 화면이 AI 비서 앱 대화창(또는 카카오톡 안 AI 대화방)이면 그 채널, 아니면 null. */
  static Channel aiApp(PhoneScreen screen) {
    if (screen == null || screen.packageName() == null) return null;
    String pkg = screen.packageName();
    String known = AI_APP_PACKAGES.get(pkg);
    if (known != null) return new Channel(pkg, known);
    if ("com.kakao.talk".equals(pkg)) {
      int limit = screen.height() > 0 ? (int) (screen.height() * TITLE_AREA) : Integer.MAX_VALUE;
      for (var node : screen.nodes()) {
        if (node.editable() || node.top() > limit) continue;
        var room = KAKAO_AI_ROOM.matcher(normalize(node.label()));
        if (room.find()) return new Channel(pkg, room.group());
      }
      return null;
    }
    if (MESSENGERS.contains(pkg)) return null;
    var name = AI_APP_NAME.matcher(screen.app() == null ? "" : screen.app());
    return name.find() ? new Channel(pkg, name.group()) : null;
  }

  /** 보내기 단추이고, 보내기 낱말을 빼면 다른 마지막 동작(결제·삭제·로그인·가격 등) 글이 없다. */
  static boolean sendOnly(PhoneScreen.Node node) {
    if (!PhoneSafety.sendButton(node)) return false;
    var rest = new PhoneScreen.Node(node.n(), node.type(), strip(node.label()), strip(node.hint()), strip(node.resourceId()),
        node.left(), node.top(), node.right(), node.bottom(), node.clickable(), node.editable(), node.password(),
        node.scrollable());
    return !PhoneSafety.finalAction(rest);
  }

  private static String strip(String text) {
    return SEND_WORDS.matcher(text == null ? "" : text.replace('_', ' ')).replaceAll(" ");
  }

  /**
   * 이 보내기를 사람 승인 없이 해도 되는가.
   *
   * @param userId 휴대폰 주인(원장)
   * @param academy 이번 작업의 학원 id(개인 비서는 0). null이면 목록·명단을 확인할 수 없으므로 승인.
   * @param typed 이번 작업에서 코디가 마지막으로 입력칸에 넣은 글(없으면 null)
   */
  public Verdict check(long userId, Long academy, PhoneScreen screen, PhoneScreen.Node button, String typed) {
    if (academy == null) return Verdict.approval("academy_unknown");
    var channel = deviceAssistant(screen);
    if (channel == null) channel = aiApp(screen);
    if (channel == null) {
      List<Channel> channels;
      try {
        channels = channels(userId, academy);
      } catch (RuntimeException failed) {
        log.warn("phone ai channel list failed type={}", failed.getClass().getSimpleName());
        return Verdict.approval("allowlist_unknown");
      }
      if (channels.isEmpty()) return Verdict.approval("no_allowlist");
      channel = channelOn(screen, channels);
      if (channel == null) return Verdict.approval("not_allowed_chat");
    }
    if (button == null || !sendOnly(button)) return Verdict.approval("not_send_button");
    if (loginScreen(screen)) return Verdict.approval("login_screen");
    if (typed == null || typed.isBlank()) return Verdict.approval("no_typed_text");
    if (!fieldHolds(screen, typed)) return Verdict.approval("field_mismatch");
    if (DEVICE_ASSISTANTS.containsKey(channel.pkg()) && typed.strip().length() > DEVICE_QUESTION_LIMIT)
      return Verdict.approval("device_question_long");
    if (asksToActForOwner(typed)) return Verdict.approval("asks_assistant_to_send");
    String privacy = privacy(academy, typed);
    if (privacy != null) return Verdict.approval(privacy);
    return new Verdict(true, "auto", channel);
  }

  /**
   * 승인 카드로 미리 승인한 보내기인가(원장 결정 2026-12-15 「카드 승인으로 보내기」). 「비서들에게 묻기」 카드에서 원장이 그 앱과 그 질문을
   * 보고 승인했으므로, 허용 목록에 없어도 아래를 모두 만족하면 바로 보낸다. 하나라도 어긋나면 지금처럼 승인 카드로 멈춘다.
   *
   * <ul>
   *   <li>지금 앞 앱 패키지가 승인한 앱 패키지(grantPackage)와 같다. 카카오톡 같은 메신저면 화면 위쪽 제목에 승인한 대화방 이름(label)도 있다.</li>
   *   <li>보내기 단추만이고 로그인·비밀번호 화면이 아니다.</li>
   *   <li>이번 작업에서 코디가 입력칸에 넣은 글이 지금 입력칸에 그대로 있고, 그 글이 승인한 질문과 같다(띄어쓰기만 맞춤).</li>
   *   <li>개인정보 꼴·학생 이름이 없다(명단을 확인할 수 없으면 승인).</li>
   * </ul>
   * 한 번만 쓰는 것은 부르는 쪽(작업)이 지킨다.
   *
   * @param grantPackage 승인한 앱의 패키지(카드에 있던 것 또는 서버가 설치 앱 목록에서 이름으로 찾은 것). 모르면 null → 승인.
   */
  public Verdict checkGrant(long userId, Long academy, PhoneScreen screen, PhoneScreen.Node button, String typed,
      PhoneTaskRunner.SendGrant grant, String grantPackage) {
    if (grant == null) return Verdict.approval("no_grant");
    if (academy == null) return Verdict.approval("academy_unknown");
    if (screen == null || grantPackage == null || grantPackage.isBlank() || !grantPackage.equals(screen.packageName()))
      return Verdict.approval("grant_package");
    var channel = new Channel(grantPackage, grant.label() == null || grant.label().isBlank() ? grantPackage : normalize(grant.label()));
    if (MESSENGERS.contains(grantPackage) && !titleHas(screen, grant.label())) return Verdict.approval("grant_title");
    if (button == null || !sendOnly(button)) return Verdict.approval("not_send_button");
    if (loginScreen(screen)) return Verdict.approval("login_screen");
    if (typed == null || typed.isBlank()) return Verdict.approval("no_typed_text");
    if (!fieldHolds(screen, typed)) return Verdict.approval("field_mismatch");
    if (grant.question() == null || !normalize(typed).equals(normalize(grant.question())))
      return Verdict.approval("grant_text");
    String privacy = privacy(academy, typed);
    if (privacy != null) return Verdict.approval(privacy);
    return new Verdict(true, "grant", channel);
  }

  /** 화면에 비밀번호·로그인 칸이 있는가. */
  private static boolean loginScreen(PhoneScreen screen) {
    return screen.nodes().stream().anyMatch(n -> PhoneSafety.passwordField(n) || PhoneSafety.loginField(n));
  }

  /** 화면 위쪽(제목 영역) 글 하나에 그 대화방 이름이 들어 있는가(입력칸 제외). 이름이 비면 false. */
  static boolean titleHas(PhoneScreen screen, String room) {
    String want = normalize(room);
    if (screen == null || want.isEmpty()) return false;
    int limit = screen.height() > 0 ? (int) (screen.height() * TITLE_AREA) : Integer.MAX_VALUE;
    for (var node : screen.nodes()) {
      if (node.editable() || node.top() > limit) continue;
      if (normalize(node.label()).contains(want)) return true;
    }
    return false;
  }

  /**
   * 글을 알려 주지 않는 AI 비서 앱 화면(에이닷올 등)에서 사진 위치로 보내기 전 개인정보 검사. 학원을 모르면 "academy_unknown",
   * 사람에게 가는 보내기·송금을 시키는 글이면 "asks_assistant_to_send", 걸리면 이유 낱말, 통과하면 null. 넣은 글이 없으면 null(보낼 글이 없음).
   */
  public String blindSendIssue(Long academy, String typed) {
    return blindSendIssue(academy, typed, false);
  }

  /**
   * ownerSaidSend: 원장이 이번 목표에서 보내기까지 하라고 지시했다({@link PhoneSafety#toldToSend}). 그때는 그 AI에게 「○○에게 문자·전화해
   * 줘」를 맡기는 글도 그 한 번은 원장 승인으로 본다(실사용 2026-12-18 에이닷올). 송금·결제·주문을 시키는 글과 개인정보 검사는 그대로다.
   */
  public String blindSendIssue(Long academy, String typed, boolean ownerSaidSend) {
    if (typed == null || typed.isBlank()) return null;
    if (asksToActForOwner(typed) && !(ownerSaidSend && !asksToPay(typed))) return "asks_assistant_to_send";
    if (academy == null) return "academy_unknown";
    return privacy(academy, typed);
  }

  /** 남에게 보내기·답장·전달, 송금·결제·주문을 시키는 말(「나와의 채팅」만 받는 보내기는 제외). */
  private static final Pattern ACT_FOR_OWNER = Pattern.compile(
      "(에게|한테|께|방에|채팅방?에|단톡에)\\s*[^.\\n]{0,40}?(보내|전송|전달|발송|답장)|답장\\s*(해|보내|써)"
          + "|(송금|이체|결제|주문|구매)\\s*(해|하기|하자|진행)");

  private static final Pattern PAY_FOR_OWNER = Pattern.compile("(송금|이체|결제|주문|구매)\\s*(해|하기|하자|진행)");

  /** 송금·이체·결제·주문을 시키는 글인가(원장이 보내라고 했어도 늘 원장님께 묻는다). */
  static boolean asksToPay(String typed) {
    return typed != null && PAY_FOR_OWNER.matcher(typed).find();
  }

  /**
   * AI 비서에게 사람에게 가는 보내기·송금 같은 일을 시키는 글인가(원장 실사용 2026-12-17: 카나나는 「○○에게 보내줘」를 확인 없이 바로
   * 보낸다). 그런 질문은 AI 방이라도 자동으로 보내지 않고 원장님께 묻는다. 「나와의 채팅」만 받는 보내기는 시험용으로 허용.
   */
  static boolean asksToActForOwner(String typed) {
    if (typed == null) return false;
    String t = typed.replace("나와의 채팅방", "").replace("나와의 채팅", "");
    return ACT_FOR_OWNER.matcher(t).find();
  }

  /** 개인정보 검사: 걸리면 이유 낱말(pii_pattern·roster_unknown·pii_student), 통과하면 null. */
  private String privacy(long academy, String typed) {
    if (personal(typed)) return "pii_pattern";
    List<String> names;
    try {
      names = academy <= 0 ? List.of() : roster.names(academy);
    } catch (RuntimeException failed) {
      log.warn("phone ai channel roster failed type={}", failed.getClass().getSimpleName());
      return "roster_unknown";
    }
    if (names == null) return "roster_unknown";
    if (mentionsStudent(typed, names)) return "pii_student";
    return null;
  }

  /** 입력칸(비밀번호·로그인 칸이 아닌 첫 칸)에 지금 그 글이 그대로 있는가. 화면 글은 100자에서 잘리므로 잘린 경우 앞부분으로 본다. */
  static boolean fieldHolds(PhoneScreen screen, String typed) {
    var field = PhoneTaskLoop.chatField(screen);
    if (field == null) return false;
    String have = normalize(field.label());
    String want = normalize(typed);
    if (have.isEmpty() || want.isEmpty()) return false;
    if (have.equals(want)) return true;
    return have.length() >= PhoneScreen.MAX_TEXT && want.startsWith(have);
  }

  /** 전화번호·이메일·주민번호·카드·계좌 형태, 점수·등급 글이 있는가. */
  static boolean personal(String text) {
    if (text == null) return false;
    return !text.equals(McpRedaction.text(text)) || LANDLINE.matcher(text).find() || MOBILE.matcher(text).find()
        || EMAIL.matcher(text).find() || SCORE.matcher(text).find();
  }

  /**
   * 학생 이름이 들어 있는가(띄어쓰기 무시). 성까지 쓴 이름은 어디에 있어도, 세 글자 이상 이름의 성 뺀 부분은 홀로 쓰였거나
   * 「학생·씨·이가…」처럼 사람을 부르는 꼬리가 붙었을 때 이름으로 본다.
   */
  static boolean mentionsStudent(String text, Collection<String> names) {
    if (text == null || names == null || names.isEmpty()) return false;
    String compact = text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    var words = text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+");
    for (String raw : names) {
      if (raw == null) continue;
      String name = raw.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
      if (name.length() < 2) continue;
      if (compact.contains(name)) return true;
      if (name.length() >= 3) {
        String given = name.substring(1);
        for (String word : words) if (word.equals(given)) return true;
        if (Pattern.compile("(?<![\\p{L}])" + Pattern.quote(given) + CALL_SUFFIX).matcher(text.toLowerCase(Locale.ROOT)).find())
          return true;
      }
    }
    return false;
  }
}
