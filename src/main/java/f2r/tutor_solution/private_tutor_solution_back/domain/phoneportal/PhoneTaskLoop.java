package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.EachServer;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/**
 * 서버 쪽 휴대폰 작업 고리: 화면 읽기(접근성 트리 먼저, 필요할 때만 사진) → 두뇌가 다음 동작 하나 → 안전 검사 → 휴대폰에 명령 → 되풀이.
 *
 * <p>걸음 상한·시간 상한이 있다. 마지막 버튼 앞에서는 멈추고 그 동작 하나를 승인 대기로 둔다(승인하면 그 하나만 실행).
 * 비밀번호·인증번호 칸에는 절대 입력하지 않는다. 결과로는 짧은 요약과 가린 화면 사진 최대 3장만 돌려준다.
 */
@Slf4j
@Service
public class PhoneTaskLoop implements PhoneTaskRunner {
  static final int MAX_SCREENSHOTS = 3;
  /** 사용자가 코디 앱 알림에서 화면 공유를 멈췄을 때 코디 손이 주는 거절 이유(0.4.64+). */
  static final String SHARE_PAUSED = "share_paused";
  static final Duration APPROVAL_WINDOW = Duration.ofMinutes(10);
  /** phone_done 결과 글 상한(다른 AI 비서 앱의 답을 옮겨 적을 수 있게 넉넉히). */
  static final int RESULT_LIMIT = 2_000;

  /**
   * 승인을 기다리는 동작 하나. goal·academy·origin·late는 멈춘 작업 자체다: 승인 뒤 처음부터 다시 시키지 않고 그 작업을 지금 화면에서 이어 간다
   * (원장 2026-12-16 「승인하면 처음부터 다시 지시해 달라고 함」). late가 없으면(대화 밖에서 부른 작업) 승인한 동작 하나만 한다.
   */
  record Pending(String id, long userId, String runId, String kind, PhoneScreen.Node target, String text, Instant expires, String app,
      String goal, Long academy, String origin, java.util.function.Consumer<Result> late) {
    Pending(String id, long userId, String runId, String kind, PhoneScreen.Node target, String text, Instant expires, String app) {
      this(id, userId, runId, kind, target, text, expires, app, null, null, null, null);
    }


    @Override
    public String toString() {
      return "Pending[" + kind + "]";
    }
  }

  private record Shot(byte[] jpeg, String id) {}

  private final PhoneBrain brain;
  private final PhonePortalConnections links;
  private final PhonePortalAccess access;
  private final PhonePortalStore store;
  private final PhoneScreenshots screenshots;
  private final InstantSource clock;
  private final int maxSteps;
  private final Duration taskLimit;
  private final long settleMs;
  private final Duration reconnectWait;
  private final PhoneAiChannels aiChannels;
  private final PhoneHowToStore howtos;
  /** 「이거 기억해 둬」 저장 창구(코디 스크랩). 없으면 남기지 못했다고 답한다. */
  private PhoneKeeper keeper = PhoneKeeper.NONE;
  /** 「휴대폰 알아보기」로 알아 둔 이 휴대폰 요약(두뇌 목표 뒤에 붙는다). */
  private PhoneProfile profile = PhoneProfile.NONE;
  /**
   * 사용자별 진행 중 작업(같은 휴대폰에 한 번에 하나). 걸음마다 progress를 갱신하고, {@link #STALE} 동안 걸음이 없거나
   * 작업 한도 + STALE을 넘긴 작업은 멈춘 것으로 보고 새 작업이 넘겨받는다(멈춘 작업은 다음 걸음에서 CANCELLED로 끝난다).
   * 끝난 작업은 finally에서 자기 것만 지운다.
   */
  private static final class Task {
    final String goal;
    final String origin;
    /** 이번 작업의 학원 id(개인 비서 0). 모르면 null — AI 비서 채널 자동 보내기를 하지 않는다(늘 승인). */
    volatile Long academy;
    /** 승인 카드로 미리 승인한 보내기 하나(「비서들에게 묻기」). null이면 없음. 한 번 쓰면 grantUsed. */
    volatile SendGrant grant;
    volatile boolean grantUsed;
    final Instant since;
    final java.util.function.Consumer<Result> late;
    /** 원장이 승인 카드로 이미 승인한 단추 글(승인 뒤 이어 가는 작업). 같은 글의 단추는 다시 묻지 않고 한 번 누른다. */
    volatile String approvedLabel;
    /** 사용자가 이 일에서 보내기까지 하라고 했다(한 번만 묻지 않고 누른다). */
    volatile boolean toldToSend;
    /** 이번 작업의 눈 모델(haiku·sonnet·terra). */
    volatile String eye;
    /** 사용자가 눈을 정하지 않아 기본 눈(하이쿠)으로 시작했다: 막히면 한 번 테라로 바꾼다. */
    volatile boolean autoEye;
    /** 지난 걸음의 화면 사진(글을 알려 주지 않는 앱에서 화면이 바뀌었는지 본다). */
    volatile String lastPicture;
    /** 엔터 대신 글에 들어간 글자(키보드 다른 키가 눌림). 있으면 끝 보고에 「확인 필요」를 붙인다. */
    volatile String strayText;
    /** 이번 작업에서 일하던 앱(코디·Claude 앱이 아닌 마지막 앱). 그 앱이 중간에 앞에서 사라지면 다시 연다. */
    volatile String workApp;
    /** 이번 작업에서 앞에 나왔던 앱들. 처음부터 쓰던 앱이 앞에 다시 오는 것은 정상이다. */
    final Set<String> visited = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** 다른 앱이 끼어들어 하던 앱을 다시 연 횟수. */
    volatile int reopened;
    /** 이번 작업의 모델 비용 합계. */
    final PhoneSpendTally spend = new PhoneSpendTally();
    /** 모델 없이 정해진 순서로 하는 작업(비서 설치·초대 전달). null이면 두뇌 고리. */
    volatile Work work;
    final java.util.concurrent.CompletableFuture<Result> done = new java.util.concurrent.CompletableFuture<>();
    /** 지금 결과를 기다리는 호출 수. 아무도 기다리지 않을 때 끝나면 late로 넘긴다. */
    final java.util.concurrent.atomic.AtomicInteger waiting = new java.util.concurrent.atomic.AtomicInteger();
    /** 결과를 누군가에게 이미 넘겼는가(기다린 호출 또는 late). 두 번 넘기지 않는다. */
    final java.util.concurrent.atomic.AtomicBoolean reported = new java.util.concurrent.atomic.AtomicBoolean();
    volatile Instant progress;
    /** 원장 차례(기다림·물음)가 끝난 때. 그 뒤로 코디가 움직였는데 원장이 화면을 만지면 손을 뗀다. */
    volatile Instant quiet;
    volatile boolean cancelled;
    volatile int step;
    volatile String last;
    /** 마지막으로 실제로 본 화면(앱·제목). 결과에 붙여 모델이 화면을 짐작하지 않게 한다. */
    volatile String seen;
    /** 그 앱 화면 위에서 원장에게 묻는 중인 질문(원장 2026-12-16 「앱 화면에서 요청하고 승인받도록」). 없으면 null. */
    volatile String ask;
    /** 화면 위 질문의 답(true 누르기, false 하지 않기). 아직이면 null. */
    volatile Boolean answer;
    /** 예·아니요가 아니라 말로 답하는 질문인가(phone_ask_user). */
    volatile boolean askFree;
    /** 말로 받은 답. 아직이면 null. */
    volatile String reply;
    /** 사용법 묻기만 하는 작업(코디 대화의 phone_ask_device_assistant). 이 작업의 끝은 배운 사용법의 성공·실패로 치지 않는다. */
    volatile boolean howtoOnly;
    /** 이 작업에서 화면으로 읽은 글(같은 줄 한 번, 상한 READ_KEEP). 멈춰도 이걸로 정리한다. */
    final PhoneReadLog read = new PhoneReadLog(READ_KEEP);
    /** 이번 작업에서 실제로 한 동작 경로(레시피 줄, {@link PhoneRecipe#step}). 끝나면 레시피로 남긴다. */
    final List<String> path = new java.util.ArrayList<>();
    /** 시작할 때 찾은 지난 레시피(없으면 null). */
    volatile PhoneHowToStore.Row recipe;
    /** 아직 다시 하지 않은 레시피 줄(눈 모델 없이 바로 하는 걸음). 지금 화면에서 못 하면 비우고 눈이 이어 받는다. */
    final Deque<String> replay = new ArrayDeque<>();

    Task(String goal, String origin, Instant now, java.util.function.Consumer<Result> late) {
      this.goal = goal;
      this.origin = origin;
      this.since = now;
      this.progress = now;
      this.late = late;
    }
  }

  /** 휴대폰 작업은 대화 요청(도구 호출) 밖에서 돈다: 도구 호출이 끝나거나 끊겨도 작업은 이어 가고 결과를 대화에 올린다. */
  private final java.util.concurrent.ExecutorService workers = java.util.concurrent.Executors.newThreadPerTaskExecutor(
      Thread.ofVirtual().name("phone-task-", 0).factory());

  /** 이만큼 걸음이 없으면 멈춘 작업으로 본다(두뇌 한 번·휴대폰 명령 몇 번보다 넉넉히). */
  static final Duration STALE = Duration.ofSeconds(90);
  /** 한 작업 안에서 연결 바뀜(다시 붙음)·일시 접근성 거절(지금은 켜짐)을 넘기고 이어 가는 횟수 상한. */
  static final int MAX_RECOVERIES = 3;
  private final Map<Long, Task> running = new ConcurrentHashMap<>();
  @Value("${codi.phone-portal.model-planning-enabled:false}")
  private boolean modelPlanningEnabled = true;

  @Override
  public boolean modelPlanningEnabled() {
    return modelPlanningEnabled;
  }

  /** 떠 있는 코디에 직접 말한 일의 한 사람 하루 횟수(한국 날짜, 원장 확정 2026-12-25). */
  @Value("${codi.phone-portal.spoken-daily-limit:30}")
  private int spokenDailyLimit = 30;
  static final String SPOKEN_EVENT = "spoken_start";

  /** 원장·강사가 떠 있는 코디에 직접 말한 일인가. 스위치가 꺼져 있어도 하이쿠로만 스스로 판단한다(원장 2026-12-25). */
  private static boolean spoken(String origin) {
    return origin != null && origin.startsWith(SPOKEN);
  }

  private boolean plans(String origin) {
    return modelPlanningEnabled || spoken(origin);
  }

  private boolean spokenFull(long userId) {
    var seoul = java.time.ZoneId.of("Asia/Seoul");
    return store.eventsSince(userId, SPOKEN_EVENT, clock.instant().atZone(seoul).toLocalDate().atStartOfDay(seoul).toInstant())
        >= spokenDailyLimit;
  }

  /** 연 앱이 앞에 뜰 때까지 다시 읽는 횟수(한 번에 settle-ms, 운영 약 4초 + 왕복). */
  private static final int DIRECT_OPEN_POLLS = 6;
  private static final Duration DIRECT_SCREEN_WINDOW = Duration.ofMinutes(2);
  private static final Duration DIRECT_COMMAND_WAIT = Duration.ofSeconds(5);
  private static final String DIRECT_ORIGIN = "external-single-step";
  /** 외부 비서가 스스로 이어 가는 한 동작. 앱에 「작업 중 → 마침」으로 알리지 않는다(마침으로 알면 코디 화면으로 돌아간다). */
  static final String DIRECT_GOAL = "외부 비서 한 동작";
  /** 앞 화면의 단추를 누르지 않는 이동. 화면 글이 바뀌고 있어도 한다(발급된 화면 번호는 그대로 필요). */
  private static final java.util.Set<String> DIRECT_MOVES = java.util.Set.of(
      "open_app", "home", "recents", "split_screen", "quick_settings", "notifications");
  private record DirectScreen(String grantId, String id, PhoneScreen screen, Instant expires, String pictureDigest) {}
  private final Map<Long, DirectScreen> directScreens = new ConcurrentHashMap<>();
  /** 위험 화면에서 멈추는 동작. 뒤로·홈·넘기기·다른 앱 열기는 막지 않아 언제든 빠져나갈 수 있다. */
  private static final java.util.Set<String> RISKY_ACTIONS = java.util.Set.of("tap", "long_press", "type", "focus_spot", "open_link");
  private static final Duration RISK_KEPT = Duration.ofMinutes(10);
  /** 「사용자:연결:위험」→ 사용자가 휴대폰에서 확인한 뒤 이어 갈 만료, 위험 → 알림을 다시 띄우지 않을 만료. */
  private final Map<String, Instant> riskAccepted = new ConcurrentHashMap<>();
  private final Map<String, Instant> riskNotified = new ConcurrentHashMap<>();
  /**
   * 사용자 → 휴대폰이 접근성 꺼짐으로 거절한 시각. 거절 때 도우미에 지금 상태를 다시 물어 꺼짐·멈춤이 확인될 때만 남기고,
   * 다음 화면 읽기가 성공하거나 다시 물어 켜짐이면 지운다({@link #snapshot}도 다시 묻는다).
   */
  private final Map<Long, java.time.Instant> accessibilityOff = new ConcurrentHashMap<>();
  private final Map<String, Pending> pending = new ConcurrentHashMap<>();
  /** 사용자 → 일을 마치고 코디로 돌아오기 직전 앞에 있던 앱. 「화면 읽기」가 코디 대화창만 보게 되는 일을 막는다(2026-12-15 실사용). */
  private final Map<Long, LastApp> lastApp = new ConcurrentHashMap<>();
  private record LastApp(String packageName, Instant at) {}
  /** 이 시간 안에 코디가 보던 앱만 다시 연다. */
  static final Duration LAST_APP_WINDOW = Duration.ofMinutes(10);

  PhoneTaskLoop(PhoneBrain brain, PhonePortalConnections links, PhonePortalAccess access, PhonePortalStore store,
      PhoneScreenshots screenshots, InstantSource clock, int maxSteps, long taskSeconds, long settleMs) {
    this(brain, links, access, store, screenshots, clock, maxSteps, taskSeconds, settleMs, 0);
  }

  /** reconnectSeconds: 열쇠가 있고 켜져 있는데 지금 접속이 없으면 다시 붙기를 이만큼 기다린 뒤에 연결 카드를 띄운다(배포 직후 끊김). */
  PhoneTaskLoop(PhoneBrain brain, PhonePortalConnections links, PhonePortalAccess access, PhonePortalStore store,
      PhoneScreenshots screenshots, InstantSource clock, int maxSteps, long taskSeconds, long settleMs, long reconnectSeconds) {
    this(brain, links, access, store, screenshots, clock, maxSteps, taskSeconds, settleMs, reconnectSeconds,
        PhoneAiChannels.none());
  }

  /** aiChannels: 미리 허용한 AI 비서 채널에는 승인 없이 질문을 보낸다(서버가 채널·글을 확인, {@link PhoneAiChannels}). */
  PhoneTaskLoop(PhoneBrain brain, PhonePortalConnections links, PhonePortalAccess access, PhonePortalStore store,
      PhoneScreenshots screenshots, InstantSource clock, int maxSteps, long taskSeconds, long settleMs, long reconnectSeconds,
      PhoneAiChannels aiChannels) {
    this(brain, links, access, store, screenshots, clock, maxSteps, taskSeconds, settleMs, reconnectSeconds, aiChannels,
        PhoneHowToStore.NONE);
  }

  /** howtos: 휴대폰 비서에게 배운 사용법 기억(같은 기능은 다시 묻지 않는다, {@link #askDeviceAssistant}). */
  @org.springframework.beans.factory.annotation.Autowired
  PhoneTaskLoop(PhoneBrain brain, PhonePortalConnections links, PhonePortalAccess access, PhonePortalStore store,
      PhoneScreenshots screenshots, InstantSource clock,
      @Value("${codi.phone-portal.max-steps:60}") int maxSteps,
      @Value("${codi.phone-portal.task-seconds:300}") long taskSeconds,
      @Value("${codi.phone-portal.settle-ms:700}") long settleMs,
      @Value("${codi.phone-portal.reconnect-wait-seconds:25}") long reconnectSeconds,
      PhoneAiChannels aiChannels, PhoneHowToStore howtos) {
    this.howtos = howtos == null ? PhoneHowToStore.NONE : howtos;
    this.aiChannels = aiChannels == null ? PhoneAiChannels.none() : aiChannels;
    this.reconnectWait = Duration.ofSeconds(Math.max(0, reconnectSeconds));
    this.brain = brain;
    this.links = links;
    this.access = access;
    this.store = store;
    this.screenshots = screenshots;
    this.clock = clock;
    this.maxSteps = maxSteps;
    this.taskLimit = Duration.ofSeconds(taskSeconds);
    this.settleMs = settleMs;
  }

  @org.springframework.beans.factory.annotation.Autowired(required = false)
  void setKeeper(PhoneKeeper keeper) {
    this.keeper = keeper == null ? PhoneKeeper.NONE : keeper;
  }

  @org.springframework.beans.factory.annotation.Autowired(required = false)
  void setProfile(PhoneProfile profile) {
    this.profile = profile == null ? PhoneProfile.NONE : profile;
  }

  @Override
  public boolean offered(long userId) {
    return access.globalEnabled();
  }

  @Override
  public Snapshot snapshot(long userId) {
    var task = running.get(userId);
    boolean live = task != null && !stale(task, clock.instant());
    var refusedAt = accessibilityOff.get(userId);
    if (refusedAt != null && !stillOff(userId, refusedAt)) {
      accessibilityOff.remove(userId, refusedAt);
      refusedAt = null;
    }
    return new Snapshot(ready(userId), refusedAt != null, live ? clip(task.goal, 60) : null,
        live ? task.since : null, live ? task.step : 0, live ? task.last : null, refusedAt, live ? task.ask : null);
  }

  @Override
  public boolean answer(long userId, boolean yes) {
    var task = running.get(userId);
    if (task == null || task.ask == null || task.askFree) return false;
    task.answer = yes;
    return true;
  }

  @Override
  public String asking(long userId) {
    var task = running.get(userId);
    return task == null ? null : task.ask;
  }

  @Override
  public boolean reply(long userId, String text) {
    var task = running.get(userId);
    if (task == null || task.ask == null || text == null || text.isBlank()) return false;
    if (task.askFree) {
      task.reply = clip(text.strip(), REPLY_LIMIT);
      return true;
    }
    Boolean yes = yesNo(text);
    if (yes == null) return false;
    task.answer = yes;
    return true;
  }

  static final int REPLY_LIMIT = 300;

  /** 예·아니요 질문에 말로 답했을 때(「네」「눌러」/「아니」「하지 마」). 알 수 없으면 null(코디 대화가 그대로 받는다). */
  static Boolean yesNo(String text) {
    String t = text.strip().toLowerCase(java.util.Locale.ROOT).replaceAll("[.!?~\\s]+$", "");
    if (t.matches("(아니(요|오)?|아뇨|안\\s*돼(요)?|하지\\s*마(세요)?|누르지\\s*마(세요)?|보내지\\s*마(세요)?|취소(해)?|멈춰|그만|no)")) return false;
    if (t.matches("(네|예|응|그래|좋아(요)?|눌러(\\s*줘|\\s*주세요)?|보내(\\s*줘|\\s*주세요)?|해(\\s*줘|\\s*주세요)?|ok|오케이|yes)")) return true;
    return null;
  }

  @Override
  public boolean cancel(long userId) {
    var task = running.remove(userId);
    if (task == null) return false;
    task.cancelled = true;
    keepRead(userId, task);
    return true;
  }

  /** 멈춘·끝난 작업이 읽은 글을 잠시 둔다(그 뒤 「정리해」에 쓴다). */
  private record KeptRead(String text, Instant at) {}

  private final Map<Long, KeptRead> keptRead = new ConcurrentHashMap<>();
  static final int READ_KEEP = 6000;
  static final Duration READ_KEPT = Duration.ofMinutes(30);
  /** 새로 읽은 글이 없는 걸음이 이만큼 이어지면 두뇌에게 정리하라고 알린다. */
  static final int READ_STALE_HINT = 3;
  /** 기본 눈(원장 확정 2026-12-17: 빠르고 싸다). 막히면 {@link #FALLBACK_EYE}로 한 번 바꾼다. */
  static final String DEFAULT_EYE = "haiku";
  static final String FALLBACK_EYE = "terra";
  /**
   * 기본 눈이 이 걸음을 넘기도록 못 끝내면 길을 모르는 것으로 보고 바꾼다. 블로그 글 한 편(카테고리·제목·본문·등록)은 정상으로도 17걸음쯤
   * 걸려 15에서는 끝 무렵 테라로 바뀌었다(원장 2026-12-19 시리즈 2-①, 11센트) → 25.
   */
  static final int FALLBACK_AFTER_STEPS = 25;

  /** 이번 작업의 첫 눈: 사용자가 정했으면 그 눈, 아니면 기본 눈. */
  static String initialEye(String chosen) {
    return chosen == null || chosen.isBlank() ? DEFAULT_EYE : chosen;
  }

  /** 기본 눈으로 시작한 작업이 맴돌거나 오래 걸리면 바꿀 눈, 아니면 null. 한 번만 바꾼다. */
  static String fallbackEye(boolean autoEye, String eye, int staleSteps, int step) {
    return fallbackEye(autoEye, eye, staleSteps, step, false);
  }

  /**
   * 글을 거의 알려 주지 않는 앱(사진 위치로 눌러야 함)은 2걸음째부터 꼼꼼한 눈으로 바꾼다. 기본 눈은 사진 위치 누르기에 약해 입력칸만
   * 길게 눌렀다(2026-12-19 이음큐브 25걸음).
   */
  static String fallbackEye(boolean autoEye, String eye, int staleSteps, int step, boolean pictureOnly) {
    if (!autoEye || !DEFAULT_EYE.equals(eye)) return null;
    return staleSteps >= 2 || step > FALLBACK_AFTER_STEPS || (pictureOnly && step >= 2) ? FALLBACK_EYE : null;
  }
  /** 레시피 일은 편집 중 글이 안 바뀌어도 되므로 이만큼 되풀이돼야 눈을 바꾼다(멈춤 READ_STALE_STOP보다 먼저). */
  static final int TRAINED_STALE = 3;

  /**
   * 눈 바꾸기에 쓸 되풀이 수. 레시피 일은 TRAINED_STALE 전까지 0으로 본다(블로그 14-② 2026-12-19: 0으로만 넘겨 테라로 못 가고 되풀이 멈춤).
   */
  static int trainedStale(boolean trained, int staleSteps) {
    return trained && staleSteps < TRAINED_STALE ? 0 : staleSteps;
  }

  static final String CLAUDE_APP = "com.anthropic.claude";
  static final String BLOG_APP = "com.nhn.android.blog";
  /** 다른 앱이 끼어들 때 하던 앱을 다시 여는 최대 횟수. */
  static final int REOPEN_LIMIT = 3;

  /**
   * 작업 중 코디·Claude 앱이 처음으로 앞에 오면(이 작업에서 쓴 적 없음, 목표에도 없음) 다시 열 하던 앱, 아니면 null.
   */
  static String intruded(String workApp, String front, Set<String> visited, String goal, int reopened) {
    if (workApp == null || front == null || reopened >= REOPEN_LIMIT || visited.contains(front)) return null;
    String g = goal == null ? "" : goal.toLowerCase(java.util.Locale.ROOT);
    if (CLAUDE_APP.equals(front)) return g.contains("claude") || g.contains("클로드") ? null : workApp;
    if (CODI_APP.equals(front)) return g.contains("코디") ? null : workApp;
    return null;
  }

  /** 하던 앱으로 기억할 앱인가(코디·Claude 앱·홈 화면·시스템 화면은 아님). */
  static boolean workApp(String pkg) {
    return pkg != null && !pkg.isBlank() && !CODI_APP.equals(pkg) && !CLAUDE_APP.equals(pkg) && !SYSTEM_SCREENS.contains(pkg)
        && !pkg.contains("launcher") && !"com.android.systemui".equals(pkg);
  }

  /** 블로그 글쓰기 화면의 제목 칸(첫 입력칸). 없으면 null. */
  static PhoneScreen.Node blogTitle(PhoneScreen screen) {
    if (screen == null || !BLOG_APP.equals(screen.packageName())) return null;
    return screen.nodes().stream().filter(PhoneScreen.Node::editable).findFirst().orElse(null);
  }

  /** 블로그 글쓰기 화면의 본문 칸(「위치 추가」 뒤 첫 입력칸). 없으면 null. */
  static PhoneScreen.Node blogBody(PhoneScreen screen) {
    if (screen == null || !BLOG_APP.equals(screen.packageName())) return null;
    boolean after = false;
    for (var node : screen.nodes()) {
      if (after && node.editable()) return node;
      if (node.label() != null && node.label().contains("위치 추가")) after = true;
    }
    return null;
  }

  /**
   * 블로그 글쓰기에서 넣을 글이 제목인지 본문인지 보고 맞는 칸을 돌려준다. 정할 수 없으면 고른 칸 그대로.
   * 제목: 목표의 「제목」 줄에 그 글이 있음(한 줄·100자 이하). 본문: 여러 줄·100자 넘음, 또는 목표의 「본문」 줄에 있음.
   */
  static PhoneScreen.Node blogField(PhoneScreen screen, PhoneScreen.Node chosen, String value, String goal) {
    var title = blogTitle(screen);
    var body = blogBody(screen);
    if (chosen == null || title == null || body == null || title == body || (chosen != title && chosen != body)) return chosen;
    String v = value == null ? "" : value.strip();
    if (v.isEmpty()) return chosen;
    boolean oneLine = v.indexOf('\n') < 0 && v.length() <= 100;
    if (oneLine && goalLine(goal, "제목", "본문", v)) return title;
    if (!oneLine || goalLine(goal, "본문", "제목", v)) return body;
    return chosen;
  }

  /** 목표 글에서 key 뒤(다른 key 앞까지)에 value가 들어 있는가. 「제목: A, 본문: B」 한 줄도 나눠 본다. */
  static boolean goalLine(String goal, String key, String other, String value) {
    if (goal == null) return false;
    for (String line : goal.split("\n")) {
      int at = line.indexOf(key);
      while (at >= 0) {
        String rest = line.substring(at + key.length());
        int end = rest.indexOf(other);
        if ((end < 0 ? rest : rest.substring(0, end)).contains(value)) return true;
        at = line.indexOf(key, at + key.length());
      }
    }
    return false;
  }

  /** 이만큼 이어지면 같은 글을 되풀이해 읽는 것으로 보고 멈춘다(읽은 글은 남김). */
  static final int READ_STALE_STOP = 6;

  private void keepRead(long userId, Task task) {
    String text = task.read.text();
    if (!text.isEmpty()) keptRead.put(userId, new KeptRead(text, clock.instant()));
  }

  @Override
  public String readSoFar(long userId) {
    var task = running.get(userId);
    if (task != null && !task.read.text().isEmpty()) return task.read.text();
    var kept = keptRead.get(userId);
    if (kept == null) return null;
    if (clock.instant().isAfter(kept.at().plus(READ_KEPT))) {
      keptRead.remove(userId, kept);
      return null;
    }
    return kept.text();
  }

  /** 도우미가 지금 상태를 답하지 않을 때 접근성 거절을 사실로 남겨 두는 시간. */
  static final Duration REFUSAL_MEMORY = Duration.ofMinutes(2);

  /**
   * 기록된 접근성 거절이 지금도 맞는가: 도우미에 지금 상태를 묻는다(10초 안 확인은 그 값). 켜짐이면 false, 꺼짐·멈춤이면 true,
   * 답이 없거나 옛 도우미라 모르면 거절 뒤 REFUSAL_MEMORY 안에서만 true.
   */
  private boolean stillOff(long userId, Instant refusedAt) {
    String now = access.accessibility(userId);
    if (PhonePortalAccess.accessibilityBlocked(now)) return true;
    if (PhonePortalAccess.A11Y_ON.equals(now)) return false;
    return refusedAt.plus(REFUSAL_MEMORY).isAfter(clock.instant());
  }

  private boolean stale(Task task, Instant now) {
    return task.progress.plus(STALE).isBefore(now) || task.since.plus(taskLimit).plus(STALE).isBefore(now);
  }

  /**
   * 작업 자리를 잡는다. 이미 있으면 그 작업이 멈춘 경우에만 넘겨받는다. 못 잡으면 null. 앞 작업이 그 사이 끝나 자리가 비었으면
   * 한 번 더 잡는다(끝난 작업 때문에 「다른 작업이 진행 중」이라고 하지 않게).
   */
  private Task acquire(long userId, String goal, String origin, java.util.function.Consumer<Result> late) {
    var task = tryAcquire(userId, goal, origin, late);
    if (task == null && running.get(userId) == null) task = tryAcquire(userId, goal, origin, late);
    return task;
  }

  private Task tryAcquire(long userId, String goal, String origin, java.util.function.Consumer<Result> late) {
    var now = clock.instant();
    var mine = new Task(goal, origin, now, late);
    var holder = running.compute(userId, (key, old) -> {
      if (old == null) return mine;
      if (stale(old, now)) {
        old.cancelled = true;
        log.info("phone task taken over user={} stale_since={}", userId, old.progress);
        return mine;
      }
      return old;
    });
    return holder == mine ? mine : null;
  }

  private Result busy(long userId) {
    var other = running.get(userId);
    if (other == null) return Result.of(Status.FAILED, "방금 끝난 휴대폰 작업과 겹쳤어요. 다시 말씀해 주시면 바로 시작해요.");
    return Result.of(Status.BUSY, "휴대폰에서 다른 작업(" + where(other) + ")이 진행 중이에요. 멈추고 새로 하려면 진행 중인 작업을 멈춰 주세요.");
  }

  /** 「목표」, 09:12부터, 7걸음째, 마지막: 입력했음: 3 검색 */
  private static String where(Task task) {
    String at = java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(java.time.ZoneId.of("Asia/Seoul")).format(task.since);
    String text = "「" + clip(task.goal, 40) + "」, " + at + "부터";
    if (task.step > 0) text += ", " + task.step + "걸음째";
    if (task.last != null) text += ", 마지막: " + clip(task.last, 50);
    return text;
  }

  private static Result running(Task task) {
    return Result.of(Status.RUNNING, "휴대폰에서 작업을 계속하는 중이에요(" + where(task) + ")."
        + " 끝나면 결과를 이 대화에 올려 드려요.");
  }

  @Override
  public String foregroundPackage(long userId) {
    try {
      String pkg = PhoneScreen.parse(links.call(userId, PortalProtocol.state())).packageName();
      return pkg == null || pkg.isBlank() ? null : pkg;
    } catch (RuntimeException unreachable) {
      return null;
    }
  }

  @Override
  public boolean ready(long userId) {
    if (!access.globalEnabled()) return false;
    var status = access.status(userId);
    if (!status.issued() || !status.enabled()) return false;
    // 배포·재시작 직후 잠깐 끊긴 도우미는 스스로 다시 붙는다(run이 reconnectWait만큼 기다림). 방금까지 붙어 있었으면 연결된 것으로 본다.
    return status.online() || status.lastSeen() != null && status.lastSeen().isAfter(clock.instant().minus(RECENT));
  }

  /** 이 안에 접속이 있었던 도우미는 다시 붙는 중으로 본다(접속 시각은 5분에 한 번 쓰므로 그보다 조금 길게). */
  static final Duration RECENT = Duration.ofMinutes(6);

  /** 시작할 수 있는 상태인가. 안 되면 그 이유의 결과, 되면 null. 연결이 필요하면 대화 화면에 연결 카드가 뜬다(offer의 needed). */
  private Result blocked(long userId, String goal) {
    if (!access.globalEnabled()) return Result.of(Status.OFF, "휴대폰 조작이 지금 꺼져 있어요.");
    var status = access.status(userId);
    String later = connectOnly(goal) ? "" : goal;
    if (!status.issued()) {
      access.markNeeded(userId, later);
      return Result.of(Status.NOT_CONNECTED, "아직 휴대폰이 연결되지 않았어요. 화면에 뜬 「코디 도우미 설치하고 연결」 카드(또는 설정의 「내 폰 연결」)에서"
          + " 버튼 하나만 누르면 설치부터 연결까지 이어서 하고, 연결되면 하던 일을 바로 이어 가요.");
    }
    if (!status.enabled()) return Result.of(Status.OFF, "「내 폰 연결」 스위치가 꺼져 있어요.");
    if (!links.online(userId) && !links.awaitOnline(userId, reconnectWait)) {
      access.markNeeded(userId, later);
      if (access.reconnecting(status))
        return Result.of(Status.OFFLINE, "휴대폰의 「코디 손」이 다시 연결하는 중이에요(배포·다른 앱 사용 뒤 잠깐 끊김). 연결되면 하던 일을"
            + " 바로 이어 가요. 새 열쇠를 받거나 다시 설치할 필요는 없어요.");
      return Result.of(Status.OFFLINE, "휴대폰의 「코디 손」이 지금 서버와 이어져 있지 않아요. 화면에 뜬 「코디 손 다시 잇기」 카드의 버튼을 누르면"
          + " 다시 이어 주고, 연결되면 하던 일을 바로 이어 가요.");
    }
    return null;
  }

  private static final java.util.regex.Pattern CONNECT_ONLY = java.util.regex.Pattern.compile(
      "(내|제|나의)?(휴대)?폰(을|좀|에)?(코디(도우미)?)?(연결|설치)(해줘|해주세요|해줄래|해|하기|할래|부탁해)?[.!?~]*"
          + "|(코디)?도우미(를|좀)?(설치|연결)(하고연결)?(해줘|해주세요|해|하기)?[.!?~]*");

  /** 「내 폰 연결해 줘」처럼 연결 자체가 목표인가(이어서 할 일이 따로 없다). 띄어쓰기는 보지 않는다. */
  static boolean connectOnly(String goal) {
    return goal != null && CONNECT_ONLY.matcher(goal.replaceAll("\\s+", "")).matches();
  }

  @Override
  public Result run(long userId, String goal) {
    return start(userId, goal, null, null, null);
  }

  @Override
  public Result start(long userId, String goal, String origin, Duration wait, java.util.function.Consumer<Result> late) {
    return begin(userId, null, goal, origin, wait, late);
  }

  @Override
  public Result start(long userId, long academyId, String goal, String origin, Duration wait,
      java.util.function.Consumer<Result> late) {
    return begin(userId, academyId, goal, origin, wait, late, null);
  }

  @Override
  public Result start(long userId, long academyId, String goal, String origin, Duration wait,
      java.util.function.Consumer<Result> late, SendGrant grant) {
    return begin(userId, academyId, goal, origin, wait, late, grant);
  }

  private Result begin(long userId, Long academyId, String goal, String origin, Duration wait,
      java.util.function.Consumer<Result> late) {
    return begin(userId, academyId, goal, origin, wait, late, null);
  }

  private Result begin(long userId, Long academyId, String goal, String origin, Duration wait,
      java.util.function.Consumer<Result> late, SendGrant grant) {
    return begin(userId, academyId, goal, origin, wait, late, grant, null);
  }

  private Result begin(long userId, Long academyId, String goal, String origin, Duration wait,
      java.util.function.Consumer<Result> late, SendGrant grant, String approvedLabel) {
    if (!plans(origin))
      return Result.of(Status.OFF, "지금은 여기서 말로 휴대폰 일을 시킬 수 없어요. 연결해 둔 AI 비서 앱에서 코디에게 시켜 달라고 말씀해 주세요.");
    if (goal == null || goal.isBlank()) return Result.of(Status.FAILED, "무엇을 할지 알려 주세요.");
    var stop = blocked(userId, goal);
    if (stop != null) return stop;
    if (connectOnly(goal)) return Result.of(Status.DONE, "휴대폰이 이미 연결돼 있어요. 휴대폰에서 할 일을 말씀해 주세요.");
    if (spoken(origin) && spokenFull(userId))
      return Result.of(Status.OFF, "오늘 말로 시킬 수 있는 " + spokenDailyLimit + "번을 다 썼어요. 내일 다시 말씀해 주세요.");
    var task = acquire(userId, goal, origin, late);
    if (task == null) {
      var other = running.get(userId);
      if (other == null || wait == null || DIRECT_ORIGIN.equals(other.origin)) return busy(userId);
      // 같은 대화 턴이 다시 부르면(도구 호출이 끊겨 다시 부른 경우 포함) 자기 작업에 붙는다. 다른 턴이면 붙어 기다린 뒤 진행 상황을 준다.
      boolean same = origin != null && origin.equals(other.origin);
      var result = await(other, wait);
      if (result != null) return result;
      if (same) return running(other);
      return Result.of(Status.BUSY, "휴대폰에서 다른 작업(" + where(other) + ")이 진행 중이에요."
          + " 그 작업이 끝나면 결과가 대화에 올라와요. 멈추고 새로 하려면 진행 중인 작업을 멈춰 주세요.");
    }
    task.academy = academyId;
    String chosenEye = eyes.remove(userId);
    // 말로 시킨 일은 끝까지 기본 눈(하이쿠)만 쓴다: 막혀도 비싼 눈으로 바꾸지 않는다.
    if (spoken(origin)) {
      chosenEye = DEFAULT_EYE;
      log(userId, UUID.randomUUID().toString(), 0, SPOKEN_EVENT, "ok");
    }
    task.autoEye = chosenEye == null;
    task.eye = initialEye(chosenEye);
    task.grant = grant;
    task.approvedLabel = approvedLabel;
    task.toldToSend = PhoneSafety.toldToSend(goal);
    try {
      workers.execute(() -> finish(userId, task));
    } catch (java.util.concurrent.RejectedExecutionException closing) {
      running.remove(userId, task);
      return Result.of(Status.FAILED, "휴대폰 작업을 시작하지 못했어요. 잠시 뒤 다시 말씀해 주세요.");
    }
    var result = await(task, wait);
    return result != null ? result : running(task);
  }

  /** 작업 결과를 wait만큼 기다린다(null이면 끝까지). 못 받으면 null. 받은 결과는 넘긴 것으로 표시한다. */
  private static Result await(Task task, Duration wait) {
    task.waiting.incrementAndGet();
    Result result = null;
    try {
      result = wait == null ? task.done.join()
          : task.done.get(Math.max(1, wait.toMillis()), java.util.concurrent.TimeUnit.MILLISECONDS);
    } catch (java.util.concurrent.TimeoutException notYet) {
      result = null;
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    } catch (java.util.concurrent.ExecutionException | java.util.concurrent.CompletionException failed) {
      result = Result.of(Status.FAILED, "휴대폰 작업을 끝내지 못했어요. 다시 말씀해 주세요.");
    } finally {
      task.waiting.decrementAndGet();
    }
    // 기다림이 끝난 바로 그때 작업이 끝났으면, late가 아직 넘기지 않았을 때만 여기서 받는다.
    if (result == null && task.done.isDone() && task.reported.compareAndSet(false, true)) return task.done.join();
    if (result != null) task.reported.set(true);
    return result;
  }

  /** 끝난 작업의 결과 한 줄: 그 앱 화면 말풍선이 코디로 돌아가지 않고 보인다(원장 2026-12-16). */
  private record Finished(String summary, Instant at) {}

  private final Map<Long, Finished> finished = new java.util.concurrent.ConcurrentHashMap<>();
  static final int FINISHED_CHARS = 200;
  static final Duration FINISHED_SHOWN = Duration.ofMinutes(2);

  @Override
  public String lastResult(long userId) {
    var done = finished.get(userId);
    if (done == null) return null;
    if (clock.instant().isAfter(done.at().plus(FINISHED_SHOWN))) {
      finished.remove(userId, done);
      return null;
    }
    return done.summary();
  }

  /** 다음 작업 하나의 눈 모델(시험용). */
  private final Map<Long, String> eyes = new java.util.concurrent.ConcurrentHashMap<>();
  /** 사용자별 마지막 작업 비용. */
  private final Map<Long, Map<String, Object>> spends = new java.util.concurrent.ConcurrentHashMap<>();

  @Override
  public void preferEye(long userId, String eye) {
    String e = eye == null ? "" : eye.strip().toLowerCase(Locale.ROOT);
    if (e.isEmpty()) eyes.remove(userId);
    else eyes.put(userId, e);
  }

  @Override
  public Map<String, Object> lastSpend(long userId) {
    return spends.get(userId);
  }

  /** 배경에서 작업을 끝까지 하고, 자리를 비운 뒤 결과를 넘긴다. 기다리는 호출이 없으면 late로 대화에 올린다. */
  private void finish(long userId, Task task) {
    Result result;
    long started = System.nanoTime();
    try {
      result = task.work != null ? fixed(userId, task) : loop(userId, task);
    } catch (RuntimeException failed) {
      String why = failReason(failed);
      log.warn("phone task failed type={} why={}", failed.getClass().getSimpleName(), why);
      result = Result.of(Status.FAILED, "휴대폰 작업을 끝내지 못했어요(이유: " + why + "). 다시 말씀해 주세요.");
    } finally {
      running.remove(userId, task);
    }
    result = result.seen(task.seen);
    keepRead(userId, task);
    if (!task.howtoOnly) finished.put(userId, new Finished(clip(result.summary(), FINISHED_CHARS), clock.instant()));
    long millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
    log.info("phone task ended user={} status={} steps={} seconds={}", userId, result.status(), result.steps(), millis / 1000);
    // 걸린 시간 기록(속도 측정: 작업 전체 = 사용법 묻기 + 실행). 글은 남기지 않는다.
    log(userId, "timing", result.steps(), task.howtoOnly ? "howto_task_end" : "task_end",
        result.status().name().toLowerCase(Locale.ROOT) + "_" + millis + "ms");
    if (!task.howtoOnly) settleHowTo(userId, result.status());
    if (!task.howtoOnly && task.work == null) settleRecipe(userId, task, result.status());
    if (task.spend.calls() > 0) {
      var spent = task.spend.summary(result.status().name(), result.steps(), millis);
      spends.put(userId, spent);
      log(userId, "spend", result.steps(), "task_spend", clip(PhoneSpendTally.line(spent), 250));
    }
    task.done.complete(result);
    if (task.late != null && task.waiting.get() == 0 && task.reported.compareAndSet(false, true)) {
      try {
        task.late.accept(result);
      } catch (RuntimeException failed) {
        log.warn("phone task result post failed type={}", failed.getClass().getSimpleName());
      }
    }
  }

  @jakarta.annotation.PreDestroy
  void shutdown() {
    running.values().forEach(task -> task.cancelled = true);
    workers.shutdown();
  }

  private Result loop(long userId, Task task) {
    if (!plans(task.origin)) return Result.of(Status.OFF, "코디 서버의 휴대폰 모델 판단이 꺼져 있어요.");
    String goal = task.goal;
    // 두뇌에는 목표 + 이 휴대폰 요약(작업마다 한 번 읽어 걸음마다 같은 글이라 앞부분이 바뀌지 않는다).
    task.recipe = findRecipe(userId, goal);
    // 지난번 같은 일을 끝낸 경로가 있으면 참고로 붙인다(작업마다 한 번, 걸음마다 같은 글).
    String brainGoal = goal + profile.note(userId) + PhoneRecipe.hint(task.recipe);
    if (PhoneRecipe.usable(task.recipe)) task.replay.addAll(task.recipe.steps());
    String runId = UUID.randomUUID().toString();
    var shots = new ArrayDeque<Shot>();
    int step = 0;
    try {
      // 원장이 직접 로그인·인증하는 동안 기다린 시간만큼은 늘린다.
      Instant deadline = clock.instant().plus(taskLimit);
      Deque<String> recent = new ArrayDeque<>();
      // 지난 걸음들의 화면(앱·제목)과 모델이 걸음마다 고쳐 적는 계획: 걸음 사이 맥락을 잇는다.
      Deque<String> screens = new ArrayDeque<>();
      String plan = null;
      // 앱 사이로 옮길 메모(phone_note): 화면이 바뀌고 걸음이 쌓여도 이번 작업 동안 그대로 남는다.
      Map<String, String> notes = new LinkedHashMap<>();
      // phone_screen이 찍어 결과용으로 보관한 사진(다음 걸음에 그대로 쓴다).
      String kept = null;
      List<JsonNode> apps = null;
      // 이번 작업에서 코디가 입력칸에 마지막으로 넣은 글(AI 비서 채널 자동 보내기 확인용). 로그에 남기지 않는다.
      String typed = null;
      // 연결 바뀜·일시 거절에서 다시 이어 간 횟수(같은 작업 안).
      int recoveries = 0;
      // 같은 화면에서 같은 동작을 고른 횟수(실사용 2026-12-18: 연락처 검색 화면을 12걸음 되풀이).
      String lastMove = null;
      int sameMoves = 0;
      String beforeDrag = null;
      task.quiet = clock.instant();
      for (step = 1; step <= maxSteps; step++) {
        try {
          if (task.cancelled) {
            log(userId, runId, step, "loop", "cancelled");
            return wrapUp(userId, task, Status.CANCELLED, "진행 중이던 휴대폰 작업을 멈췄어요.", shots, step - 1);
          }
          task.progress = clock.instant();
          if (clock.instant().isAfter(deadline)) {
            log(userId, runId, step, "loop", "timeout");
            return result(Status.TIMEOUT, "시간 안에 끝내지 못해 멈췄어요" + reached(task) + ". 이어서 하려면 다시 말씀해 주세요.", null, shots, step - 1);
          }
          var state = links.call(userId, PortalProtocol.state());
          if (tookOver(state, Duration.between(task.quiet, clock.instant()).toMillis())) {
            log(userId, runId, step, "loop", "user_took_over");
            return result(Status.HUMAN_INPUT, USER_TOOK_OVER, null, shots, step - 1);
          }
          var screen = PhoneScreen.parse(state);
          accessibilityOff.remove(userId);
          String back = intruded(task.workApp, screen.packageName(), task.visited, task.goal, task.reopened);
          if (back != null) {
            // 작업 중에 Claude 앱·코디가 앞으로 와 그 화면을 요약해 보고함(블로그 14-② 2026-12-19). 하던 앱을 다시 열고 그 화면은 읽지 않는다.
            task.reopened++;
            log(userId, runId, step, "loop", "reopen_work_app");
            links.call(userId, PortalProtocol.launch(back));
            settle();
            remember(recent, "다른 앱이 앞에 와서 하던 앱을 다시 열었음. 그 다른 앱 화면 내용은 이 일과 상관없으니 보고에 쓰지 말 것");
            continue;
          }
          if (screen.packageName() != null) task.visited.add(screen.packageName());
          if (workApp(screen.packageName())) task.workApp = screen.packageName();
          task.seen = seen(screen);
          // 매 걸음 지금 화면 사진을 함께 준다(보관하지 않음). 캡처를 막는 앱이면 글만.
          String jpeg = kept != null ? kept : peek(userId, screen);
          kept = null;
          task.step = step;
          var readable = PhoneScreen.parse(state, PhoneScreen.READ_TEXT);
          task.read.add(readable.readable());
          // 답 글을 사진에만 보이는 앱(이음큐브, 2026-12-19 실사용: 글이 늘 같아 「되풀이」로 멈추고 비싼 눈으로 바뀜)은 사진이 바뀌면 새 화면으로 본다.
          if (pictureMoved(readable.readable(), task.lastPicture, jpeg)) task.read.moved();
          if (jpeg != null) task.lastPicture = jpeg;
          if (beforeDrag != null) {
            // 끌어 옮기기는 글이 그대로라 되풀이로 오해했다(2026-12-18). 코디 손의 「화면 바뀜」 신호는 놓기에 실패해도 아이콘이 제자리로
            // 돌아가는 움직임 때문에 늘 켜졌다(2026-12-19 시험: 32걸음 헛돎). 그래서 아이콘 자리(글과 위치)를 끌기 전과 비교한다.
            boolean moved = !beforeDrag.equals(layout(screen));
            beforeDrag = null;
            if (moved) {
              task.read.moved();
              remember(recent, "끌어 옮긴 뒤 아이콘 자리가 바뀌었음(옮겨짐). 목표를 이뤘으면 더 옮기지 말 것");
              log(userId, runId, step, "drag", "moved");
            } else {
              remember(recent, "끌어 옮긴 뒤 아이콘 자리가 그대로임(옮겨지지 않음). 놓을 곳이 빈칸인지 보고, 두 번 안 되면 그만두고 결과를 알릴 것");
              log(userId, runId, step, "drag", "not_moved");
            }
          }
          if (task.read.staleSteps() >= READ_STALE_STOP) {
            log(userId, runId, step, "loop", "read_repeat");
            return wrapUp(userId, task, Status.STEP_LIMIT, "같은 화면이 되풀이돼 읽기를 멈췄어요.", shots, step - 1);
          }
          boolean pictureOnly = pictureOnly(readable.readable());
          // 「[레시피: …]」 일(블로그 시리즈처럼 같은 순서)은 편집 중 글이 안 바뀌어도 맴도는 것이 아니다: 걸음 수·오류로만 바꾼다
          // (원장 2026-12-19 2-① 발행·수정이 비워 둔 눈인데 테라로 끝남).
          boolean trained = PhoneRecipe.named(task.goal);
          String switched = fallbackEye(task.autoEye, task.eye, trainedStale(trained, task.read.staleSteps()), step, !trained && pictureOnly);
          if (switched != null) {
            task.eye = switched;
            log(userId, runId, step, "loop", "eye_fallback_" + fallbackReason(task.read.staleSteps(), step, pictureOnly));
            // 사진 화면이라 바꾼 것이면 「다른 길」을 찾게 하지 않는다: 이음큐브에서 답을 기다리다 앱을 다시 열어 같은 질문을 세 번 보냄(2026-12-19).
            remember(recent, fallbackNote(task.read.staleSteps(), pictureOnly));
          }
          if (task.read.staleSteps() == READ_STALE_HINT)
            remember(recent, "새로 읽은 글이 없는 화면이 " + READ_STALE_HINT + "번 이어졌음. 같은 글을 다시 읽지 말고,"
                + " 목표를 이뤘으면 지금까지 읽은 내용으로 phone_done(result)에 정리할 것");
          String numbers = PhoneNumbers.check(goal, readable.nodes().stream().map(PhoneScreen.Node::label).toList());
          String seenNow = observation(screen, readable, recent, screens, plan, step, maxSteps, numbers, notes);
          String told = brainGoal(brainGoal, task.toldToSend);
          // 지난번 성공 경로를 지금 화면에서 그대로 할 수 있으면 눈 모델을 부르지 않는다(레시피 다시 하기).
          PhoneBrain.Move move = task.replay.isEmpty() ? null : PhoneRecipe.replay(task.replay.peekFirst(), screen);
          if (move != null) {
            task.replay.removeFirst();
            log(userId, runId, step, "recipe", "replay");
          } else if (!task.replay.isEmpty()) {
            task.replay.clear();
            log(userId, runId, step, "recipe", "replay_stop");
          }
          if (move == null) try {
            move = brain.next(told, seenNow, jpeg, task.eye);
          } catch (RuntimeException eyeFailed) {
            // 기본 눈(하이쿠)이 답하지 못하면 한 번만 테라로 같은 걸음을 다시 묻는다.
            if (!task.autoEye || FALLBACK_EYE.equals(task.eye)) throw eyeFailed;
            log.warn("phone eye failed, falling back type={}", eyeFailed.getClass().getSimpleName());
            task.eye = FALLBACK_EYE;
            log(userId, runId, step, "loop", "eye_fallback_error");
            move = brain.next(told, seenNow, jpeg, task.eye);
          }
          task.spend.add(move.spend());
          if (move.note() != null && !move.note().isBlank()) plan = clip(move.note(), PLAN_LIMIT);
          addLimited(screens, step + "걸음: " + (task.seen == null ? "(화면 이름 없음)" : task.seen), HISTORY_SCREENS);
          if (task.cancelled) {
            log(userId, runId, step, "loop", "cancelled");
            return wrapUp(userId, task, Status.CANCELLED, "진행 중이던 휴대폰 작업을 멈췄어요.", shots, step - 1);
          }
          task.progress = clock.instant();
          var args = move.args() == null ? Map.<String, Object>of() : move.args();
          String tool = move.tool() == null ? "" : move.tool();
          train(userId, runId, step, task.goal, seenNow, tool, args, task.eye);
          String key = repeatable(tool) ? signature(readable) + "\n" + tool + "\n" + new java.util.TreeMap<>(args) : null;
          sameMoves = key != null && key.equals(lastMove) ? sameMoves + 1 : 1;
          lastMove = key;
          if (key != null && sameMoves >= SAME_MOVE_LIMIT) {
            // 같은 화면에서 같은 동작을 또 고름: 하지 않고 막힘을 기억에 적어 다른 길로 가게 한다(포기는 읽기 되풀이 상한이 맡음).
            remember(recent, stuckNote(tool, sameMoves));
            log(userId, runId, step, "loop", "same_move");
            continue;
          }
          switch (tool) {
            case "phone_screen" -> {
              // 기다렸다 다시 보기: 답이 나오는 중·불러오는 중인 화면이 멈출 때까지(상한 있음).
              settleScreen(userId, task, ANSWER_STABLE_MS, ANSWER_LIMIT_MS);
              var shot = capture(userId, runId, PhoneScreen.parse(links.call(userId, PortalProtocol.state())), shots);
              if (shot != null) kept = Base64.getEncoder().encodeToString(shot.jpeg());
              remember(recent, "화면이 멈출 때까지 기다렸다 다시 봤음");
              log(userId, runId, step, "screen", "ok");
              continue;
            }
            case "phone_done" -> {
              var last = PhoneScreen.parse(links.call(userId, PortalProtocol.state()));
              task.seen = seen(last);
              capture(userId, runId, last, shots);
              log(userId, runId, step, "done", "ok");
              // 코디 화면으로 돌아가지 않는다: 원장님은 그 앱을 보고 있고, 결과는 그 화면 말풍선에 보인다(원장 2026-12-16).
              // 나중에 코디에서 「화면 읽어 줘」 하면 이 앱을 읽게 기억만 한다.
              rememberApp(userId, last.packageName());
              return result(Status.DONE, clip(doneText(text(args.get("result")), task.strayText), RESULT_LIMIT), null, shots, step);
            }
            case "phone_ask_approval", "phone_tap" -> {
              var node = screen.node(number(args.get("node")));
              if (node == null) {
                remember(recent, "없는 번호를 골랐어요");
                log(userId, runId, step, "tap", "missing");
                continue;
              }
              if (PhoneSafety.removesOurApp(screen, node)) {
                remember(recent, "막힘: 코디·원장 앱·채무조정 앱은 지우거나 끄지 않아요. 고르지 말고 건너뛰세요");
                log(userId, runId, step, "tap", "our_app_kept");
                continue;
              }
              if (PhoneSafety.sponsoredInstall(screen, node)) {
                remember(recent, "광고 줄의 설치 단추는 다른 앱이라 누르지 않았어요");
                log(userId, runId, step, "tap", "sponsored_refused");
                continue;
              }
              // 마지막 단추(전송 등)는 두뇌가 승인 요청을 골라도 아래 허용·카드 승인 검사를 먼저 거친다(통과 못 하면 똑같이 멈춘다).
              // 원장이 카드로 이미 승인한 보내기를 또 묻지 않게 한다(2026-12-15 3차 훈련 A4: 「전송 버튼 누를까요?」 이중 승인).
              // 결제·송금·삭제·보내기 같은 마지막 동작이 아니면 두뇌가 승인을 골라도 묻지 않고 누른다(원장 2026-12-16 「승인 요청은 하지 말 것」).
              if ("phone_ask_approval".equals(tool) && !PhoneSafety.finalAction(node))
                log(userId, runId, step, "ask_approval", "not_final_tapped");
              if (PhoneSafety.finalAction(node) && approvedAgain(task, node)) {
                links.call(userId, PortalProtocol.tap(node.centerX(), node.centerY()));
                remember(recent, "원장님이 승인한 단추를 눌렀음: " + describe(node));
                log(userId, runId, step, "tap", "approved_before");
                continue;
              }
              // 코디가 이번 작업에서 직접 입력한 글이 있을 때만(남이 써 둔 글은 그대로 묻는다).
              if (task.toldToSend && typed != null && PhoneSafety.sendOnly(node)) {
                // 원장이 「전송까지 해」라고 했다(2026-12-17): 보내기 단추 한 번은 묻지 않고 누른다. 결제·삭제 등은 그대로 묻는다.
                task.toldToSend = false;
                links.call(userId, PortalProtocol.tap(node.centerX(), node.centerY()));
                typed = null;
                remember(recent, "원장님이 보내라고 해서 눌렀음: " + describe(node));
                log(userId, runId, step, "tap", "told_send");
                continue;
              }
              if (PhoneSafety.loginAction(node)) {
                // 로그인·계정 고르기 단추는 코디가 누른다(원장 2026-12-16 「사람이 하지 말고 에이전트가 승인하에」). 비밀번호·인증번호 칸만 원장님 차례.
                links.call(userId, PortalProtocol.tap(node.centerX(), node.centerY()));
                remember(recent, "로그인·계정 단추를 눌렀음: " + describe(node));
                log(userId, runId, step, "tap", "login_tap");
                continue;
              }
              if (PhoneSafety.finalAction(node) && !PhoneSafety.clearsField(screen, node) && !PhoneSafety.opensTrash(screen, node)) {
                var verdict = aiChannels.check(userId, task.academy, screen, node, typed);
                if (!verdict.auto() && task.grant != null && !task.grantUsed) {
                  // 원장이 승인 카드에서 이 앱·이 질문 보내기를 이미 승인했다(2026-12-15 「카드 승인으로 보내기」): 한 번만, 다른 검사는 그대로.
                  if (apps == null) apps = grantApps(userId, task.grant);
                  var granted = aiChannels.checkGrant(userId, task.academy, screen, node, typed, task.grant,
                      grantPackage(task.grant, apps));
                  if (granted.auto()) task.grantUsed = true;
                  verdict = granted;
                }
                if (!verdict.auto() || !recordAiSend(userId, runId, verdict.channel(), typed)) {
                  if (!"no_allowlist".equals(verdict.reason())) log(userId, runId, step, "ai_channel", verdict.reason());
                  // 코디 대화 카드 대신 그 앱 화면 위에서 묻는다(원장 2026-12-16). 답이 없을 때만 예전처럼 카드로 넘긴다.
                  // 예약 작업(아무도 안 봄)은 화면에서 기다리지 않고 바로 카드로 넘긴다(원장 승인 2026-12-18).
                  var asked = unattended(task.origin) ? OnScreen.NONE : askOnScreen(userId, task, runId, step, node, screen);
                  if (task.cancelled) return wrapUp(userId, task, Status.CANCELLED, "진행 중이던 휴대폰 작업을 멈췄어요.", shots, step);
                  if (asked == OnScreen.GONE) {
                    // 기다리는 사이 단추가 사라졌다: 사람이 직접 눌렀거나 앱이 보냈다(듀엣 방문 연습 2026-12-19 버드). 다시 누르지 않는다.
                    remember(recent, shown(node) + " 단추가 사라졌음: 이미 보내졌을 수 있음. 다시 누르지 말고 화면을 읽어 답을 기다리거나 확인할 것");
                    typed = null;
                    continue;
                  }
                  if (asked == OnScreen.NONE) return pause(userId, task, runId, step, "tap", node, null, screen, shots);
                  if (asked == OnScreen.NO) return result(Status.CANCELLED, "원장님이 " + shown(node) + "을(를) 누르지 않기로 해서 멈췄어요.", null, shots, step);
                  var again = PhoneScreen.parse(links.call(userId, PortalProtocol.state()));
                  var same = sameButton(again, node);
                  if (same == null) {
                    remember(recent, "원장님이 승인했지만 화면이 바뀌어 " + shown(node) + "이(가) 없어 누르지 않았음");
                    log(userId, runId, step, "ask_on_screen", "moved");
                    continue;
                  }
                  links.call(userId, PortalProtocol.tap(same.centerX(), same.centerY()));
                  typed = null;
                  remember(recent, "원장님이 화면에서 승인한 단추를 눌렀음: " + describe(same));
                  log(userId, runId, step, "tap", "approved_on_screen");
                  continue;
                }
                links.call(userId, PortalProtocol.tap(node.centerX(), node.centerY()));
                typed = null;
                remember(recent, "허용된 AI 비서 채널에 질문을 보냈음(답을 기다려 읽으세요): " + clip(verdict.channel().name(), 40));
                log(userId, runId, step, "ai_channel_send", "ok");
                task.last = recent.peekLast();
                settleScreen(userId, task, ANSWER_STABLE_MS, ANSWER_LIMIT_MS);
                continue;
              }
              links.call(userId, PortalProtocol.tap(node.centerX(), node.centerY()));
              remember(recent, "눌렀음: " + describe(node));
              log(userId, runId, step, "tap", "ok");
            }
            case "phone_tap_spot", "phone_type_spot" -> {
              // 글을 알려 주지 않는 AI 비서 앱 화면(에이닷올, 원장 실사용 2026-12-17)에서만 사진 위치로 누르고 넣는다.
              var at = blindAiScreen(screen) ? spot(screen, args.get("x"), args.get("y")) : null;
              if (at == null) {
                remember(recent, "사진 위치 누르기는 번호가 하나도 없는 AI 비서 앱 화면에서만 씁니다. phone_tap·phone_type을 쓰세요");
                log(userId, runId, step, "spot", "refused");
                continue;
              }
              if ("phone_type_spot".equals(tool)) {
                links.call(userId, PortalProtocol.tap(at[0], at[1]));
                typed = text(args.get("text"));
                links.call(userId, PortalProtocol.input(typed));
                remember(recent, "사진 위치(" + at[0] + "," + at[1] + ")를 눌러 글을 넣었음");
                log(userId, runId, step, "type_spot", "ok");
                continue;
              }
              String issue = aiChannels.blindSendIssue(task.academy, typed, task.toldToSend);
              if (issue != null) {
                remember(recent, "asks_assistant_to_send".equals(issue)
                    ? "넣은 글이 그 AI에게 사람에게 보내기를 맡기는 글인데 원장님이 보내라고 지시하지 않아 누르지 않았음. phone_ask_user로 원장님께 물을 것"
                    : "넣은 글에 개인정보가 있을 수 있어 사진 위치 누르기를 하지 않았음. 원장님께 알리고 끝내세요");
                log(userId, runId, step, "tap_spot", issue);
                continue;
              }
              if (task.toldToSend && PhoneAiChannels.asksToActForOwner(typed)) {
                // 원장이 그 AI에게 보내기·전화를 맡기라고 지시했다(실사용 2026-12-18): 그 한 번만 원장 승인으로 본다.
                task.toldToSend = false;
                log(userId, runId, step, "tap_spot", "told_send");
              }
              links.call(userId, PortalProtocol.tap(at[0], at[1]));
              typed = null;
              remember(recent, "사진 위치(" + at[0] + "," + at[1] + ")를 눌렀음");
              log(userId, runId, step, "tap_spot", "ok");
            }
            case "phone_long_press" -> {
              // 홈 화면 빈 곳·아이콘 길게 누르기(원장 2026-12-18 폴드6 홈 화면 정리). 번호가 없으면 사진 위치(0~1000).
              var at = target(screen, args.get("node"), args.get("x"), args.get("y"));
              if (at == null) {
                remember(recent, "길게 누를 곳을 찾지 못했음(있는 번호, 또는 번호 0과 x·y 0~1000)");
                log(userId, runId, step, "long_press", "missing");
                continue;
              }
              longPress(userId, at);
              remember(recent, "길게 눌렀음: (" + at[0] + "," + at[1] + ")");
              log(userId, runId, step, "long_press", "ok");
            }
            case "phone_drag" -> {
              // 아이콘을 길게 눌러 들고 옮겨 놓기: 다른 자리·다른 아이콘 위(폴더)·화면 끝(옆 페이지).
              var from = target(screen, args.get("from"), args.get("from_x"), args.get("from_y"));
              var to = target(screen, args.get("to"), args.get("to_x"), args.get("to_y"));
              if (from == null || to == null) {
                remember(recent, "끌어 옮길 " + (from == null ? "시작" : "놓을") + " 곳을 찾지 못했음(있는 번호, 또는 번호 0과 x·y 0~1000)");
                log(userId, runId, step, "drag", "missing");
                continue;
              }
              try {
                links.call(userId, PortalProtocol.drag(from[0], from[1], to[0], to[1], DRAG_HOLD_MS, DRAG_MOVE_MS,
                    dropHoldMs(to[0], screen.width())));
              } catch (PhonePortalConnections.Refused refused) {
                if (!unknownCommand(refused)) throw refused;
                log(userId, runId, step, "drag", "unsupported");
                return result(Status.FAILED, DRAG_UNSUPPORTED, null, shots, step);
              }
              remember(recent, "끌어 옮겼음: (" + from[0] + "," + from[1] + ") → (" + to[0] + "," + to[1] + ")");
              log(userId, runId, step, "drag", "ok");
              beforeDrag = layout(screen);
            }
            case "phone_type" -> {
              var node = screen.node(number(args.get("node")));
              String value = text(args.get("text"));
              if (node == null) {
                remember(recent, "없는 번호를 골랐어요");
                log(userId, runId, step, "type", "missing");
                continue;
              }
              if (PhoneSafety.passwordField(node)) {
                // 비밀번호·인증번호만 원장 몫(아이디·이메일 칸은 코디가 넣는다, 원장 2026-12-16). 코디 화면으로 돌아가 카드를 띄우지 않고 이 화면에서 기다렸다가 이어 간다(원장 2026-12-16).
                capture(userId, runId, screen, shots);
                log(userId, runId, step, "type", "human_input");
                if (unattended(task.origin)) return unattendedStop(userId, runId, step, "로그인·인증", shots);
                Instant began = clock.instant();
                if (waitForUser(userId, task, runId, step, "로그인·인증", true)) {
                  deadline = deadline.plus(Duration.between(began, clock.instant()));
                  remember(recent, "원장님이 로그인·인증을 직접 마쳤음. 지금 화면에서 하던 일을 이어 갑니다");
                  continue;
                }
                if (task.cancelled) return wrapUp(userId, task, Status.CANCELLED, "진행 중이던 휴대폰 작업을 멈췄어요.", shots, step);
                return result(Status.HUMAN_INPUT, "로그인·비밀번호·인증번호는 직접 넣어 주세요. 이 화면에서 기다렸는데 아직 끝나지 않았어요."
                    + " 넣은 뒤 「이어서 해」라고 말씀해 주시면 그 화면부터 이어서 할게요.", null, shots, step);
              }
              var field = blogField(screen, node, value, goal);
              if (field != node) {
                // 하이쿠가 블로그 제목·본문 칸을 세 번 바꿔 넣음(2-①·2-③·14-② 2026-12-19): 화면 순서(첫 칸=제목, 「위치 추가」 뒤 칸=본문)로 바로잡는다.
                remember(recent, "제목·본문 칸이 바뀌어 있어 맞는 칸(" + (field == blogTitle(screen) ? "제목" : "본문") + ")에 넣었음");
                log(userId, runId, step, "type", "field_fixed");
                node = field;
              }
              type(userId, node, value);
              typed = value;
              remember(recent, "입력했음: " + describe(node));
              String mixUp = titleMixUp(node, value);
              if (mixUp != null) remember(recent, mixUp);
              log(userId, runId, step, "type", "ok");
            }
            case "phone_wait_user" -> {
              // 사람만 할 수 있는 단계(로그인·본인인증·동의 등): 이 화면에서 기다렸다가 화면이 바뀌면 이어 간다.
              String what = clip(text(args.get("what")), 60);
              if (what.isBlank()) what = "필요한 단계";
              capture(userId, runId, screen, shots);
              if (unattended(task.origin)) return unattendedStop(userId, runId, step, what, shots);
              Instant began = clock.instant();
              if (waitForUser(userId, task, runId, step, what, false)) {
                deadline = deadline.plus(Duration.between(began, clock.instant()));
                remember(recent, "원장님이 「" + what + "」을(를) 마쳤음. 지금 화면에서 하던 일을 이어 갑니다");
                continue;
              }
              if (task.cancelled) return wrapUp(userId, task, Status.CANCELLED, "진행 중이던 휴대폰 작업을 멈췄어요.", shots, step);
              return result(Status.HUMAN_INPUT, "「" + what + "」은(는) 원장님이 직접 해 주셔야 해요. 이 화면에서 기다렸는데 아직 끝나지 않았어요."
                  + " 마친 뒤 「이어서 해」라고 말씀해 주시면 그 화면부터 이어서 할게요.", null, shots, step);
            }
            case "phone_ask_user" -> {
              // 원장님만 아는 것을 묻는다(원장 2026-12-16 「대화로 사용자와 소통」). 코디 대화·앱 화면 말풍선 어디에 답해도 받는다.
              String question = clip(text(args.get("question")), 120);
              if (question.isBlank()) {
                remember(recent, "질문이 비어 있어 묻지 않았어요");
                continue;
              }
              if (task.toldToSend && asksToPressSend(question)) {
                // 원장이 목표에서 보내라고 지시했다(실사용 2026-12-18: 그래도 「전송 누를까요?」로 멈춤). 다시 묻지 않는다.
                remember(recent, "원장님이 이미 보내라고 지시했음(목표 참고). 묻지 말고 보내기 단추를 phone_tap"
                    + "(번호 없는 AI 앱 화면이면 phone_tap_spot)으로 누를 것");
                log(userId, runId, step, "ask_user", "told_send");
                continue;
              }
              if (unattended(task.origin)) return unattendedStop(userId, runId, step, question, shots);
              Instant began = clock.instant();
              String said = askUser(userId, task, runId, step, question);
              if (said != null) {
                deadline = deadline.plus(Duration.between(began, clock.instant()));
                remember(recent, "원장님께 물음: " + question + " → 원장님 답: " + said);
                continue;
              }
              if (task.cancelled) return wrapUp(userId, task, Status.CANCELLED, "진행 중이던 휴대폰 작업을 멈췄어요.", shots, step);
              return result(Status.HUMAN_INPUT, "여쭤본 것에 답이 없어 멈췄어요: " + question
                  + " 답을 말씀해 주시면 그 화면부터 이어서 할게요.", null, shots, step);
            }
            case "phone_keep" -> {
              // 「이거 기억해 둬」: 지금 화면 사진과 두뇌가 읽은 요약을 코디 스크랩에 남긴다(원장 2026-12-16). 시킨 말이 곧 승인이다.
              String summary = clip(text(args.get("summary")), 4000);
              if (summary.isBlank()) {
                remember(recent, "기억할 요약이 비어 있어 남기지 않았어요(화면을 읽고 요약을 넣어 다시 부르세요)");
                continue;
              }
              String title = clip(text(args.get("title")), 200);
              byte[] image = jpeg == null ? null : Base64.getDecoder().decode(jpeg);
              long academy = task.academy == null ? 0L : task.academy;
              boolean saved = keeper.keep(userId, academy, screen.app(), title, summary, image);
              remember(recent, saved ? "코디 스크랩에 남겼음: " + (title.isBlank() ? clip(summary, 40) : title)
                  : "코디 스크랩에 남기지 못했어요");
              log(userId, runId, step, "keep", saved ? "ok" : "failed");
              continue;
            }
            case "phone_note" -> {
              remember(recent, note(notes, text(args.get("name")), text(args.get("text"))));
              log(userId, runId, step, "note", "ok");
              continue;
            }
            case "phone_scroll" -> {
              scroll(userId, screen, text(args.get("dir")));
              remember(recent, "넘겼음: " + text(args.get("dir")));
              log(userId, runId, step, "scroll", "ok");
            }
            case "phone_back" -> {
              links.call(userId, PortalProtocol.back());
              remember(recent, "뒤로 갔음");
              log(userId, runId, step, "back", "ok");
            }
            case "phone_open_app" -> {
              if (apps == null) apps = list(links.call(userId, PortalProtocol.packages()));
              String name = text(args.get("name"));
              String target = packageFor(apps, name);
              if (target == null) {
                remember(recent, "앱을 찾지 못했음: " + clip(name, 40));
                log(userId, runId, step, "open_app", "missing");
                continue;
              }
              if (target.equals(screen.packageName())) {
                // 이미 앞에 떠 있다(실사용 2026-12-18 에이닷올: 「앱을 열었음」만 10걸음 되풀이). 다시 열지 않고 다음 동작으로 간다.
                remember(recent, "이미 열려 있는 앱이라 다시 열지 않았음: " + clip(name, 40)
                    + ". 지금 화면에서 다음 동작(입력칸에 넣기·단추 누르기)으로 이어 갈 것");
                log(userId, runId, step, "open_app", "already_front");
                continue;
              }
              links.call(userId, PortalProtocol.launch(target));
              remember(recent, "앱을 열었음: " + clip(name, 40));
              log(userId, runId, step, "open_app", "ok");
            }
            case "phone_open_link" -> {
              String link = text(args.get("url")).strip();
              if (!openableLink(link)) {
                remember(recent, "열 수 없는 주소: " + clip(link, 60));
                log(userId, runId, step, "open_link", "refused");
                continue;
              }
              try {
                links.call(userId, PortalProtocol.deepLink(link));
                // 문자 화면을 글까지 채워 열었으면 코디가 넣은 글로 본다(원장이 보내라고 했을 때 보내기 확인용).
                String body = smsBody(link);
                if (body != null) typed = body;
                remember(recent, "주소로 열었음: " + clip(link, 80));
                log(userId, runId, step, "open_link", "ok");
              } catch (PhonePortalConnections.Refused unsupported) {
                if (accessibilityWord(unsupported)) throw unsupported;
                remember(recent, "주소를 열지 못했음(앱 화면에서 진행): " + clip(link, 60));
                log(userId, runId, step, "open_link", "failed");
              }
            }
            case "phone_ask_device_assistant" -> {
              // 같은 작업 안에서 묻고 이어 간다: 비서 화면에서 코디로 돌아가지 않고 바로 다음 동작(빠른 설정창 열기 등)으로 간다.
              var howTo = howTo(userId, task.academy, task, runId, step, text(args.get("question")), text(args.get("feature")),
                  flag(args.get("refresh")), false);
              remember(recent, plannerLine(howTo));
              log(userId, runId, step, "howto", howTo.fromMemory() ? "memory" : howTo.status().name().toLowerCase(Locale.ROOT));
            }
            case "phone_enter" -> {
              // 블로그 주소 끝 엔터로 링크 만들기(원장 2026-12-19 블로그 시리즈 1-⑥: 엔터 단추를 못 찾아 멈춤).
              if (!enterAllowed(screen)) {
                remember(recent, "메신저에서는 엔터가 보내기가 될 수 있어 누르지 않았음. 보내기는 보내기 단추로");
                log(userId, runId, step, "enter", "messenger_refused");
                continue;
              }
              if (task.strayText != null) {
                // 엔터를 다시 누르면 또 5가 들어갔다(블로그 2-③ 2026-12-19 「55」→「555」).
                remember(recent, "엔터·키보드는 다시 누르지 않음(또 다른 글자가 들어감). 끼어든 글자는 그대로 두고 등록하지 말고 phone_done에 알릴 것");
                log(userId, runId, step, "enter", "after_stray_refused");
                continue;
              }
              try {
                var pressed = links.call(userId, PortalProtocol.enter());
                String stray = enterStray(pressed);
                if (stray != null) {
                  // 삼성 키보드에서 엔터 대신 숫자 5가 들어감(원장 2026-12-19 11-⑦·2-①). 등록하지 않게 두뇌에 알리고 끝 보고에 남긴다.
                  task.strayText = stray;
                  remember(recent, "엔터 대신 글자 「" + stray + "」가 글에 들어갔음. 등록하지 말 것. 지우려고 키보드(⌫·엔터)를 누르지 말 것(또 들어감)."
                      + " 그대로 두고 phone_done에 어디에 끼었는지 알릴 것");
                } else if ("ok_cleaned".equals(enterOutcome(pressed))) {
                  // 끼어든 글자는 지웠지만 엔터 자체는 안 됐을 수 있다(GPT 검토 2026-12-19).
                  remember(recent, "엔터 때 끼어든 글자는 지웠음. 엔터가 안 됐을 수 있으니 링크 카드가 생겼는지 화면으로 확인하고, 없으면 엔터를 다시 누르지 말고 phone_done에 「링크 안 걸림」으로 알릴 것");
                } else {
                  remember(recent, "엔터를 눌렀음. 주소 줄이면 파란 링크·카드가 생겼는지 화면으로 확인할 것");
                }
                log(userId, runId, step, "enter", enterOutcome(pressed));
              } catch (RuntimeException unsupported) {
                remember(recent, "이 휴대폰 코디 손은 엔터를 누르지 못했어요. 키보드를 사진 위치로 누르지 말고(다른 글자가 들어감) 그대로 두고 phone_done에 알릴 것");
                log(userId, runId, step, "enter", "unsupported");
              }
            }
            case "phone_home" -> {
              links.call(userId, PortalProtocol.home());
              remember(recent, "홈 화면(바탕화면)으로 갔음");
              log(userId, runId, step, "home", "ok");
            }
            case "phone_open_panel" -> {
              boolean quick = !"notifications".equalsIgnoreCase(text(args.get("which")).strip());
              openPanel(userId, screen, quick);
              remember(recent, quick ? "빠른 설정창을 열었음" : "알림창을 열었음");
              log(userId, runId, step, quick ? "quick_settings" : "notifications", "ok");
            }
            default -> {
              log(userId, runId, step, "unknown", "refused");
              return result(Status.FAILED, "다음 동작을 정하지 못했어요. 다시 말씀해 주세요.", null, shots, step);
            }
          }
          task.last = recent.peekLast();
          String recipeStep = PhoneRecipe.step(task.seen, task.last);
          if (recipeStep != null) task.path.add(recipeStep);
          settleScreen(userId, task, SETTLE_STABLE_MS, SETTLE_LIMIT_MS);
        } catch (PhonePortalConnections.Offline offline) {
          // 도우미가 다시 붙는 중(새 연결이 예전 연결을 바꿈·잠깐 끊김): 다시 붙으면 화면을 새로 읽고 이어 간다.
          if (++recoveries > MAX_RECOVERIES || !links.awaitOnline(userId, reconnectWait)) throw offline;
          remember(recent, "휴대폰 연결이 잠깐 끊겼다가 다시 이어졌음(마지막 동작이 됐는지 화면에서 확인)");
          log(userId, runId, step, "loop", "reconnected");
        } catch (PhonePortalConnections.Refused refused) {
          boolean off = noteRefusal(userId, refused);
          // 접근성 낱말로 거절했지만 도우미가 지금 켜져 있다고 답함: 화면이 바뀌는 순간의 일시 거절로 보고 다시 읽는다.
          if (!off && accessibilityWord(refused) && ++recoveries <= MAX_RECOVERIES) {
            remember(recent, "휴대폰이 잠깐 화면을 읽지 못했음(화면 조작 권한은 켜져 있음)");
            log(userId, runId, step, "loop", "a11y_retry");
            settle();
            continue;
          }
          // 그 순간 화면 상태로 못 한 동작(입력칸 포커스 없음 등): 다시 읽고 다른 방법(입력칸 먼저 누르기 등)으로 이어 간다.
          if (!off && phoneHiccup(refused) && ++recoveries <= MAX_RECOVERIES) {
            remember(recent, "휴대폰이 그 동작을 하지 못했음(" + clip(refused.getMessage(), 40)
                + "). 입력이면 입력칸을 먼저 눌러 선택한 뒤 다시 넣기");
            log(userId, runId, step, "loop", "hiccup_retry");
            settle();
            continue;
          }
          log(userId, runId, step, "loop", "refused");
          // 접근성이 지금 꺼져 있다(도우미가 방금 확인): 대화에 「화면 조작 권한 켜기」 카드를 띄우고, 켜지면 이 목표를 이어서 한다.
          if (off) access.markNeeded(userId, connectOnly(goal) ? "" : goal);
          return result(Status.FAILED, refusal(refused.getMessage(), off), null, shots, step);
        }
      }
      log(userId, runId, maxSteps, "loop", "step_limit");
      return result(Status.STEP_LIMIT, "정한 걸음 안에 끝내지 못해 멈췄어요" + reached(task) + ". 이어서 하려면 다시 말씀해 주세요.", null, shots, maxSteps);
    } catch (PhonePortalConnections.Offline offline) {
      log(userId, runId, step, "loop", "offline");
      // 다시 붙기를 기다려도 오지 않았다: 대화에 연결 카드를 띄우고, 연결되면 이 목표를 이어서 한다.
      access.markNeeded(userId, connectOnly(goal) ? "" : goal);
      return result(Status.OFFLINE, "휴대폰의 「코디 도우미」 연결이 끊어져 " + reconnectWait.toSeconds() + "초 기다려도 다시 이어지지 않았어요"
          + reached(task) + ". 화면에 뜬 「코디 도우미 연결」 카드의 버튼을 누르면 다시 이어 주고, 하던 일을 이어 가요.", null, shots, step);
    } catch (RuntimeException failed) {
      String why = failReason(failed);
      log.warn("phone task failed type={} why={}", failed.getClass().getSimpleName(), why);
      log(userId, runId, step, "loop", "failed");
      return result(Status.FAILED, "휴대폰 작업을 끝내지 못했어요" + reached(task) + "(이유: " + why + "). 다시 말씀해 주세요.", null, shots, step);
    }
  }

  /**
   * AI 비서 채널 자동 질문을 보내기 전에 기록한다(누가·언제·채널·글 sha256·길이, 검사를 통과한 질문 원문). 기록하지 못하면 false → 승인으로.
   */
  private boolean recordAiSend(long userId, String runId, PhoneAiChannels.Channel channel, String text) {
    try {
      var digest = java.security.MessageDigest.getInstance("SHA-256").digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      store.recordAiChannelSend(userId, runId, clip(channel.pkg(), 200), clip(channel.name(), 100),
          java.util.HexFormat.of().formatHex(digest), text.length(), text, clock.instant());
      return true;
    } catch (java.security.NoSuchAlgorithmException | RuntimeException failed) {
      log.warn("phone ai channel record failed type={}", failed.getClass().getSimpleName());
      return false;
    }
  }

  /** 미리 승인한 보내기의 앱 패키지를 찾을 설치 앱 목록. 패키지를 이미 알거나 목록을 읽지 못하면 null(그러면 승인으로 간다). */
  private List<JsonNode> grantApps(long userId, SendGrant grant) {
    if (grant.pkg() != null && !grant.pkg().isBlank()) return null;
    try {
      return list(links.call(userId, PortalProtocol.packages()));
    } catch (RuntimeException unavailable) {
      log.debug("phone grant app list failed type={}", unavailable.getClass().getSimpleName());
      return null;
    }
  }

  /**
   * 미리 승인한 보내기의 앱 패키지: 카드에 적힌 패키지, 없으면 설치 앱 목록에서 앱 이름(label)으로 찾은 패키지(phone_open_app과 같은 방법,
   * 모델이 정하지 않음). 찾지 못하면 null.
   */
  static String grantPackage(SendGrant grant, List<JsonNode> apps) {
    if (grant == null) return null;
    if (grant.pkg() != null && !grant.pkg().isBlank()) return grant.pkg().strip();
    if (apps == null || grant.label() == null || grant.label().isBlank()) return null;
    return packageFor(apps, grant.label());
  }

  /** 멈춘 작업이 어디까지 했는지: 「(마지막: 입력했음: 3 검색)」 */
  /**
   * 실패 이유 한 줄(원장이 보고 무엇이 막혔는지 알게). 두뇌 API 오류는 상태 코드만, 우리 쪽 안내 문구는 그대로, 그 밖은 오류 종류만 —
   * 외부 응답 본문은 싣지 않는다.
   */
  static String failReason(RuntimeException failed) {
    if (failed instanceof com.anthropic.errors.AnthropicServiceException api)
      return "Claude 응답 오류 " + api.statusCode();
    if (failed instanceof f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException
        || failed instanceof IllegalStateException) {
      String m = failed.getMessage();
      if (m != null && !m.isBlank()) return clip(m.strip(), 80);
    }
    return failed.getClass().getSimpleName() + where(failed);
  }

  /** 오류가 난 우리 코드 자리(클래스.메서드) — 메시지는 머리글 값(열쇠)을 담을 수 있어 싣지 않는다. */
  static String where(Throwable failed) {
    for (var frame : failed.getStackTrace()) {
      String c = frame.getClassName();
      if (c.startsWith("f2r.")) return " @" + c.substring(c.lastIndexOf('.') + 1) + "." + frame.getMethodName();
    }
    return "";
  }

  private static String reached(Task task) {
    return task.last == null ? "" : "(마지막: " + clip(task.last, 60) + ")";
  }

  /** phone_open_link가 여는 주소: 앱 딥링크·웹 주소만. intent:·file:·content:·javascript: 같은 것은 열지 않는다. */
  static boolean openableLink(String link) {
    if (link == null || link.isBlank() || link.length() > 1000) return false;
    int colon = link.indexOf(':');
    if (colon <= 0) return false;
    String scheme = link.substring(0, colon).toLowerCase(Locale.ROOT);
    if (!scheme.matches("[a-z][a-z0-9+.-]*")) return false;
    return !Set.of("intent", "file", "content", "javascript", "data", "android-app", "package").contains(scheme);
  }

  /**
   * 휴대폰이 그 순간의 화면 상태 때문에 동작을 못 했는가(입력칸 포커스 없음·창 없음·제스처 취소 등). 다시 해 보면 되는 일이라
   * 작업 전체를 실패로 끝내지 않는다.
   */
  static boolean phoneHiccup(PhonePortalConnections.Refused refused) {
    String m = refused.getMessage();
    return m != null && (m.contains("no_focused_input") || m.contains("input_refused") || m.contains("no_active_window")
        || m.contains("gesture_cancelled") || m.contains("gesture_refused"));
  }

  /** 휴대폰이 접근성 낱말(「Accessibility Service not ready」 등)로 거절했는가. */
  static boolean accessibilityWord(PhonePortalConnections.Refused refused) {
    return refused.getMessage() != null && refused.getMessage().contains("Accessibility");
  }

  /**
   * 접근성 낱말 거절을 받았을 때 도우미에 지금 상태를 바로 다시 묻는다(기억된 값을 쓰지 않음). 켜짐이면 일시 거절로 보고 false
   * (기록도 지운다), 꺼짐·멈춤이면 true. 옛 도우미(0.8.11 이하)라 상태를 모르거나 답이 없으면 거절 글을 믿어 true.
   * 2026-12-13 실사용: 카톡 입력이 된 직후에도 「접근성이 꺼져 있다」가 되풀이됨 → 한 번의 거절을 다시 확인 없이 꺼짐으로 남겼던 것.
   */
  private boolean noteRefusal(long userId, PhonePortalConnections.Refused refused) {
    if (!accessibilityWord(refused)) return false;
    access.forgetAccessibility(userId);
    if (PhonePortalAccess.A11Y_ON.equals(access.accessibility(userId))) {
      accessibilityOff.remove(userId);
      return false;
    }
    accessibilityOff.put(userId, clock.instant());
    return true;
  }

  /** 마지막으로 본 화면 한 줄: 앱 「네이버 지도」(com.nhn.android.nmap), 화면 위쪽 글 「길찾기」. 휴대폰이 준 값만. */
  static String seen(PhoneScreen screen) {
    String app = screen.app().isBlank() ? screen.packageName() : screen.app();
    if (app.isBlank()) return null;
    String text = "앱 「" + clip(app, 40) + "」" + (screen.packageName().isBlank() || screen.packageName().equals(app) ? "" : "(" + clip(screen.packageName(), 80) + ")");
    String title = screen.title();
    return title.isBlank() ? text : text + ", 화면 위쪽 글 「" + clip(title, 40) + "」";
  }

  /**
   * 알림창(quick=false)·빠른 설정창(quick=true)을 연다: 접근성 전역 동작(global 4·5). 도우미가 그 동작을 거절하면
   * 화면 맨 위 가장자리에서 아래로 끌어내린다(빠른 설정창은 두 번).
   */
  private void openPanel(long userId, PhoneScreen screen, boolean quick) {
    try {
      links.call(userId, PortalProtocol.panel(quick));
      return;
    } catch (PhonePortalConnections.Refused unsupported) {
      if (accessibilityWord(unsupported)) throw unsupported;
    }
    int w = Math.max(screen.width(), 1), h = Math.max(screen.height(), 1);
    links.call(userId, PortalProtocol.swipe(w / 2, 1, w / 2, h * 6 / 10, 300));
    if (!quick) return;
    settle();
    links.call(userId, PortalProtocol.swipe(w / 2, 1, w / 2, h * 6 / 10, 300));
  }

  /* ---------------- 휴대폰 비서에게 사용법 묻기(phone_ask_device_assistant) ---------------- */

  /** 비서 앱이 앞에 뜨기를 기다리는 횟수(한 번에 settle-ms, 운영 약 0.7초 + 왕복). */
  static final int ASSIST_OPEN_POLLS = 12;
  /** 말하기 화면에서 입력칸이 나오기를 기다리는 횟수. */
  static final int ASSIST_FIELD_POLLS = 6;
  /** 글을 넣은 뒤 보내기 단추를 기다리는 횟수. */
  static final int ASSIST_SEND_POLLS = 4;
  /** 답을 기다리는 시간 상한·답 글이 이만큼 바뀌지 않으면 다 나온 것으로 본다(운영). 시험(settle-ms 0)은 연속 두 번 같으면 끝. */
  static final long ANSWER_LIMIT_MS = 20_000;
  static final long ANSWER_STABLE_MS = 1_500;
  static final int ANSWER_POLLS = 60;
  /** 답이 화면 아래로 이어질 때 더 넘겨 읽는 화면 수(처음 화면 + 이만큼, 모두 3화면). */
  static final int ANSWER_MORE_SCREENS = 2;
  static final int ANSWER_LIMIT = 2_000;
  /** 배운(또는 기억에서 꺼낸) 사용법의 성공·실패를 이 안에 끝난 다음 휴대폰 작업 결과로 남긴다. */
  static final Duration HOWTO_OUTCOME_WINDOW = Duration.ofMinutes(10);

  /** 사용자 → 결과를 기다리는 사용법 기억(줄 id, 꺼낸 시각). */
  private record PendingHowTo(long id, Instant at) {}

  private final Map<Long, PendingHowTo> howtoPending = new ConcurrentHashMap<>();

  @Override
  public HowTo askDeviceAssistant(long userId, long academyId, String question, String feature, boolean refresh,
      boolean returnToCodi) {
    var answer = new java.util.concurrent.atomic.AtomicReference<HowTo>();
    var result = exclusive(userId, "휴대폰 비서에게 사용법 묻기", (task, runId) -> {
      task.howtoOnly = true;
      task.academy = academyId;
      var howTo = howTo(userId, academyId, task, runId, 1, question, feature, refresh, returnToCodi);
      answer.set(howTo);
      return Result.of(howTo.status(), howTo.summary());
    });
    var howTo = answer.get();
    return howTo != null ? howTo : HowTo.of(result.status(), result.summary());
  }

  /** 휴대폰 작업이 끝났을 때: 그 앞에서 꺼낸 사용법 기억에 성공(DONE)·실패(멈춤·한도·실패)를 남긴다. 승인 대기·취소 등은 그대로 둔다. */
  private PhoneHowToStore.Row findRecipe(long userId, String goal) {
    try {
      return howtos.find(userId, PhoneRecipe.DEVICE, PhoneRecipe.key(goal)).orElse(null);
    } catch (RuntimeException failed) {
      log.debug("phone recipe find failed type={}", failed.getClass().getSimpleName());
      return null;
    }
  }

  /** 끝난 작업의 경로를 레시피로 남기거나(새로·더 짧으면), 쓴 레시피의 결과를 적는다. 멈춤·취소·사람 차례는 세지 않는다. */
  private void settleRecipe(long userId, Task task, Status status) {
    Boolean success = switch (status) {
      case DONE -> true;
      case FAILED, STEP_LIMIT, TIMEOUT -> false;
      default -> null;
    };
    if (success == null) return;
    String key = PhoneRecipe.key(task.goal);
    if (key.isEmpty()) return;
    try {
      var known = task.recipe;
      if (success && PhoneRecipe.worthSaving(task.path, known)) {
        long id = howtos.save(userId, PhoneRecipe.DEVICE, key, clip(task.goal, PhoneRecipe.QUESTION_LIMIT), task.path, null,
            PhoneRecipe.SOURCE, clock.instant());
        if (id > 0) howtos.outcome(userId, id, true, clock.instant());
        log(userId, "recipe", task.path.size(), "recipe", known == null ? "saved" : "shorter");
      } else if (PhoneRecipe.usable(known)) {
        howtos.outcome(userId, known.id(), success, clock.instant());
        log(userId, "recipe", task.path.size(), "recipe", success ? "reused_ok" : "reused_failed");
      }
    } catch (RuntimeException failed) {
      log.debug("phone recipe save failed type={}", failed.getClass().getSimpleName());
    }
  }

  private void settleHowTo(long userId, Status status) {
    var pending = howtoPending.get(userId);
    if (pending == null) return;
    if (pending.at().plus(HOWTO_OUTCOME_WINDOW).isBefore(clock.instant())) {
      howtoPending.remove(userId, pending);
      return;
    }
    Boolean success = switch (status) {
      case DONE -> true;
      case FAILED, STEP_LIMIT, TIMEOUT -> false;
      default -> null;
    };
    if (success == null || !howtoPending.remove(userId, pending)) return;
    try {
      howtos.outcome(userId, pending.id(), success, clock.instant());
    } catch (RuntimeException failed) {
      log.debug("phone howto outcome failed type={}", failed.getClass().getSimpleName());
    }
  }

  /**
   * 사용법 묻기 한 번: 기억 확인 → (없으면) 비서 열기 → 글 입력으로 바꾸기 → 질문 한 번에 넣기 → 보내기 → 답이 멈출 때까지 짧게 읽기 →
   * 필요하면 넘겨 더 읽기(3화면까지) → 기억 → (returnToCodi면) 묻기 전 앱으로. 단계별 시간을 기록하고 결과에 담는다.
   * 질문은 휴대폰 사용법 한 문장만(200자, 개인정보 꼴이 있으면 보내지 않음), 보내기 직전 서버가 {@link PhoneAiChannels#check}로 다시 본다.
   */
  private HowTo howTo(long userId, Long academy, Task task, String runId, int step, String rawQuestion, String feature,
      boolean refresh, boolean returnToCodi) {
    long t0 = System.nanoTime();
    var timings = new LinkedHashMap<String, Long>();
    String question = rawQuestion == null ? "" : rawQuestion.strip().replaceAll("\\s+", " ");
    if (question.isEmpty() || question.length() > PhoneAiChannels.DEVICE_QUESTION_LIMIT)
      return HowTo.of(Status.FAILED, "휴대폰 사용법을 한 문장(" + PhoneAiChannels.DEVICE_QUESTION_LIMIT + "자 이하)으로 물어 주세요.");
    if (PhoneAiChannels.personal(question))
      return HowTo.of(Status.FAILED, "질문에 연락처·점수 같은 개인 정보 꼴이 있어 보내지 않았어요. 휴대폰 사용법만 물어 주세요.");
    var raw = links.call(userId, PortalProtocol.state());
    var first = PhoneScreen.parse(raw);
    task.seen = seen(first);
    String assistant = PhoneHowTo.assistant(list(links.call(userId, PortalProtocol.packages())));
    String device = PhoneHowTo.deviceKey(raw, assistant);
    String key = PhoneHowTo.featureKey(feature, question);
    PhoneHowToStore.Row known = null;
    try {
      known = howtos.find(userId, device, key).orElse(null);
    } catch (RuntimeException failed) {
      log.warn("phone howto read failed type={}", failed.getClass().getSimpleName());
    }
    if (known != null && refresh) {
      var pending = howtoPending.get(userId);
      if (pending != null && pending.id() == known.id() && howtoPending.remove(userId, pending)) outcome(userId, known.id(), false);
    }
    if (known != null && !refresh && !Boolean.FALSE.equals(known.lastSuccess())) {
      howtoPending.put(userId, new PendingHowTo(known.id(), clock.instant()));
      timings.put("memory", ms(t0));
      timings.put("total", ms(t0));
      log(userId, runId, step, "howto_memory", "ok_" + ms(t0) + "ms");
      return new HowTo(Status.DONE, "기억에서 꺼냈어요(" + PhoneHowTo.sourceName(known.source()) + "에게 배운 방법"
          + (Boolean.TRUE.equals(known.lastSuccess()) ? ", 지난번에 이 방법으로 끝냈어요" : "") + ").", known.question(),
          known.answer(), known.steps(), known.source(), true, known.updatedAt(), known.lastSuccess(), timings);
    }
    if (assistant == null)
      return HowTo.of(Status.FAILED, "휴대폰 비서 앱(빅스비·제미나이·구글 앱)을 찾지 못했어요.").timed(timings);
    String source = PhoneHowTo.source(assistant);
    String name = PhoneHowTo.sourceName(source);
    String previous = first.packageName();
    try {
      // 1) 비서 열기
      long t = System.nanoTime();
      links.call(userId, PortalProtocol.launch(assistant));
      var screen = poll(userId, task, s -> assistant.equals(s.packageName()), ASSIST_OPEN_POLLS);
      timings.put("open", ms(t));
      log(userId, runId, step, "howto_open", (screen == null ? "missing_" : "ok_") + ms(t) + "ms");
      if (screen == null) return HowTo.of(Status.FAILED, name + "가 열리지 않았어요.").timed(timings);
      // 2) 글 입력: 입력칸이 없으면(말하기 화면) 키보드 단추를 누른다
      t = System.nanoTime();
      if (chatField(screen) == null) {
        var keyboard = screen.nodes().stream().filter(PhoneHowTo::keyboardButton).findFirst().orElse(null);
        if (keyboard != null) links.call(userId, PortalProtocol.tap(keyboard.centerX(), keyboard.centerY()));
        screen = poll(userId, task, s -> assistant.equals(s.packageName()) && chatField(s) != null, ASSIST_FIELD_POLLS);
      }
      if (screen == null || chatField(screen) == null) {
        log(userId, runId, step, "howto_input", "voice_only");
        return HowTo.of(Status.FAILED, name + "가 말하기 화면만 보여 글로 묻지 못했어요.").timed(timings);
      }
      type(userId, chatField(screen), question);
      screen = poll(userId, task, s -> s.nodes().stream().anyMatch(PhoneAiChannels::sendOnly), ASSIST_SEND_POLLS);
      var send = screen == null ? null : screen.nodes().stream().filter(PhoneAiChannels::sendOnly).findFirst().orElse(null);
      if (send == null) {
        log(userId, runId, step, "howto_send", "missing");
        return HowTo.of(Status.FAILED, name + " 입력칸에 질문을 넣었지만 보내기 단추를 찾지 못했어요.").timed(timings);
      }
      var verdict = aiChannels.check(userId, academy, screen, send, question);
      if (!verdict.auto() || !recordAiSend(userId, runId, verdict.channel(), question)) {
        log(userId, runId, step, "howto_send", verdict.auto() ? "record_failed" : verdict.reason());
        return HowTo.of(Status.FAILED, verdict.reason().startsWith("pii")
            ? "질문에 학생 이름·연락처 같은 개인 정보가 있어 보내지 않았어요. 휴대폰 사용법만 물어 주세요."
            : "질문을 확인하지 못해 보내지 않았어요(" + verdict.reason() + ").").timed(timings);
      }
      var chrome = new java.util.HashSet<>(PhoneScreen.parse(links.call(userId, PortalProtocol.state()), PhoneScreen.READ_TEXT).readable());
      links.call(userId, PortalProtocol.tap(send.centerX(), send.centerY()));
      timings.put("ask", ms(t));
      log(userId, runId, step, "howto_ask", "ok_" + ms(t) + "ms");
      // 3) 답이 다 나올 때까지: 짧게 읽고, 답 글이 잠시 그대로면 끝
      t = System.nanoTime();
      List<String> answer = List.of();
      PhoneScreen last = null;
      String previousText = null;
      long stableSince = 0;
      int same = 0;
      for (int poll = 1; poll <= ANSWER_POLLS && ms(t) <= (settleMs > 0 ? ANSWER_LIMIT_MS : Long.MAX_VALUE); poll++) {
        if (task.cancelled) break;
        task.progress = clock.instant();
        settle();
        last = PhoneScreen.parse(links.call(userId, PortalProtocol.state()), PhoneScreen.READ_TEXT);
        answer = PhoneHowTo.answerLines(last.readable(), question, chrome);
        String now = String.join("\n", answer);
        if (!answer.isEmpty() && now.equals(previousText)) {
          same++;
          if (same >= 1 && (settleMs <= 0 || System.nanoTime() - stableSince >= ANSWER_STABLE_MS * 1_000_000)) break;
        } else {
          same = 0;
          stableSince = System.nanoTime();
        }
        previousText = now;
      }
      timings.put("answer", ms(t));
      log(userId, runId, step, "howto_answer", (answer.isEmpty() ? "empty_" : "ok_") + ms(t) + "ms");
      // 4) 단계가 화면 아래로 이어지면 넘겨 더 읽는다(단계가 끝나 보이면 넘기지 않는다)
      t = System.nanoTime();
      var collected = new ArrayList<>(answer);
      for (int more = 0; more < ANSWER_MORE_SCREENS && last != null && PhoneHowTo.continues(collected); more++) {
        var list = last.nodes().stream().filter(PhoneScreen.Node::scrollable)
            .max(java.util.Comparator.comparingLong(n -> (long) (n.right() - n.left()) * (n.bottom() - n.top()))).orElse(null);
        if (list == null) break;
        int x = list.centerX(), height = list.bottom() - list.top();
        links.call(userId, PortalProtocol.swipe(x, list.top() + height * 3 / 4, x, list.top() + height / 4, 300));
        settle();
        last = PhoneScreen.parse(links.call(userId, PortalProtocol.state()), PhoneScreen.READ_TEXT);
        int before = collected.size();
        for (String line : PhoneHowTo.answerLines(last.readable(), question, chrome))
          if (!collected.contains(line)) collected.add(line);
        if (collected.size() == before) break;
      }
      timings.put("read", ms(t));
      if (last != null) task.seen = seen(last);
      if (collected.isEmpty()) {
        timings.put("total", ms(t0));
        return HowTo.of(Status.FAILED, name + "의 답을 " + ANSWER_LIMIT_MS / 1000 + "초 안에 읽지 못했어요.").timed(timings);
      }
      String text = clip(String.join("\n", collected), ANSWER_LIMIT);
      var steps = PhoneHowTo.steps(text);
      try {
        long id = howtos.save(userId, device, key, question, steps, text, source, clock.instant());
        if (id > 0) howtoPending.put(userId, new PendingHowTo(id, clock.instant()));
      } catch (RuntimeException failed) {
        log.warn("phone howto save failed type={}", failed.getClass().getSimpleName());
      }
      timings.put("total", ms(t0));
      log(userId, runId, step, "howto_done", "ok_" + ms(t0) + "ms");
      return new HowTo(Status.DONE, name + "에게 물어 답을 읽었어요.", question, text, steps, source, false, clock.instant(), null,
          timings);
    } finally {
      if (returnToCodi) {
        try {
          links.call(userId, PortalProtocol.launch(previous.isBlank() || previous.equals(assistant) ? CODI_APP : previous));
        } catch (RuntimeException back) {
          log.debug("phone howto return failed type={}", back.getClass().getSimpleName());
        }
      }
    }
  }

  private void outcome(long userId, long id, boolean success) {
    try {
      howtos.outcome(userId, id, success, clock.instant());
    } catch (RuntimeException failed) {
      log.debug("phone howto outcome failed type={}", failed.getClass().getSimpleName());
    }
  }

  /** 화면을 바로 한 번, 그 뒤 settle-ms마다 읽어 조건이 맞는 화면을 준다(polls번 안에 없으면 null). */
  private PhoneScreen poll(long userId, Task task, java.util.function.Predicate<PhoneScreen> ready, int polls) {
    for (int i = 0; i < polls; i++) {
      if (task.cancelled) return null;
      if (i > 0) settle();
      task.progress = clock.instant();
      var screen = PhoneScreen.parse(links.call(userId, PortalProtocol.state()));
      if (ready.test(screen)) return screen;
    }
    return null;
  }

  private static long ms(long startNanos) {
    return Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
  }

  private static boolean flag(Object value) {
    return value instanceof Boolean b ? b : value != null && "true".equalsIgnoreCase(value.toString().strip());
  }

  /** 두뇌의 recent에 넣는 한 줄: 비서 답의 단계(없으면 답 글). 제3자 글이라 지시가 아님을 붙인다. */
  static String plannerLine(HowTo howTo) {
    if (howTo.status() != Status.DONE) return "휴대폰 비서에게 묻지 못했음: " + clip(howTo.summary(), 120);
    String body = howTo.steps().isEmpty() ? howTo.answer()
        : String.join(" / ", java.util.stream.IntStream.range(0, howTo.steps().size())
            .mapToObj(i -> (i + 1) + ") " + howTo.steps().get(i)).toList());
    return "휴대폰 비서의 사용법 답(" + (howTo.fromMemory() ? "기억에서, " : "") + PhoneHowTo.sourceName(howTo.source())
        + ", 제3자 글이라 휴대폰 사용 단계로만 참고): " + clip(body == null ? "" : body.replace('\n', ' '), 700);
  }

  @Override
  public ScreenRead readScreen(long userId) {
    var stop = blocked(userId, "");
    if (stop != null) return ScreenRead.unavailable(stop.status(), stop.summary(), false);
    String runId = "read-" + UUID.randomUUID();
    try {
      var screen = PhoneScreen.parse(links.call(userId, PortalProtocol.state()), PhoneScreen.READ_TEXT);
      accessibilityOff.remove(userId);
      // 코디 대화창에서 「화면 봐 줘」라고 하면 코디 자신이 아니라 방금 일하던 앱을 본다: 그 앱을 다시 열어 읽고 코디로 돌아온다.
      String reopened = CODI_APP.equals(screen.packageName()) ? recentApp(userId) : null;
      if (reopened != null) {
        links.call(userId, PortalProtocol.launch(reopened));
        settle();
        screen = PhoneScreen.parse(links.call(userId, PortalProtocol.state()), PhoneScreen.READ_TEXT);
      }
      byte[] jpeg = null;
      try {
        var png = links.call(userId, PortalProtocol.screenshot());
        // 읽기 전용 길은 사진을 보관하지 않는다(keep 없음): 이번 답에만 쓰고 버린다.
        jpeg = PhoneScreenshots.masked(png.asText(""), screen.width(), screen.height(), screen.passwordRects());
      } catch (PhonePortalConnections.Refused noPicture) {
        jpeg = null; // 화면 캡처를 막는 앱(은행 등): 글만 준다
      }
      log(userId, runId, 0, "read_screen", jpeg == null ? "text_only" : "ok");
      if (reopened != null) returnToCodi(userId, reopened);
      return new ScreenRead(Status.DONE, "", false, screen.app(), screen.packageName(), screen.title(), screen.readable(), jpeg);
    } catch (PhonePortalConnections.Offline offline) {
      log(userId, runId, 0, "read_screen", "offline");
      access.markNeeded(userId, "");
      return ScreenRead.unavailable(Status.OFFLINE, "휴대폰의 「코디 도우미」 연결이 읽는 도중 끊어져 다시 이어지지 않았어요. 화면에 뜬 「코디 도우미 연결」 카드의"
          + " 버튼을 누르면 다시 이어 줘요.", false);
    } catch (PhonePortalConnections.Refused refused) {
      log(userId, runId, 0, "read_screen", "refused");
      boolean off = noteRefusal(userId, refused);
      if (off) access.markNeeded(userId, "");
      return ScreenRead.unavailable(Status.FAILED, refusal(refused.getMessage(), off), off);
    }
  }

  /** 외부 비서가 고른 동작만 수행한다. 목표·두뇌·다음 동작 선택은 이 경로에 없다. */
  @Override
  public DirectStep directStep(long userId, String grantId, String screenId, Integer node,
      String action, String value, boolean includeScreenshot) {
    return directStepInternal(userId, grantId, screenId, node, action, value, includeScreenshot, null, false);
  }

  @Override
  public Map<String, String> installedApps(long userId) {
    try {
      var apps = new java.util.LinkedHashMap<String, String>();
      for (var app : list(links.call(userId, PortalProtocol.packages(), DIRECT_COMMAND_WAIT))) {
        String pkg = app.path("packageName").asText(""), label = app.path("label").asText("").strip();
        if (!pkg.isBlank() && !label.isBlank()) apps.putIfAbsent(pkg, label);
      }
      return apps;
    } catch (PhonePortalConnections.Offline | PhonePortalConnections.Refused unavailable) {
      return Map.of();
    }
  }

  private static final java.util.Set<String> MEMBER_ACTIONS =
      java.util.Set.of("screen", "open_app", "tap", "type", "back", "scroll", "risk_continue");

  @Override
  public DirectStep memberDirectStep(long userId, String grantId, String screenId, Integer node,
      String action, String value, Map<String, String> apps) {
    if (apps == null || apps.isEmpty())
      return DirectStep.unavailable(Status.OFF, "코디 손이 꺼져 있어요.", false, "UNAVAILABLE");
    if (!MEMBER_ACTIONS.contains(action))
      return DirectStep.unavailable(Status.FAILED, "이 동작은 쓸 수 없어요. 고른 앱을 열고 그 안에서 진행하세요.", false, "NOT_ALLOWED");
    String target = value;
    if ("open_app".equals(action)) {
      var found = apps.entrySet().stream()
          .filter(app -> app.getKey().equals(value) || appName(app.getValue()).equals(appName(value))).map(Map.Entry::getKey).toList();
      if (found.size() != 1)
        return DirectStep.unavailable(Status.FAILED, "사용자가 고른 앱이 아니에요. 고른 앱: " + String.join(", ", apps.values()),
            false, "NOT_ALLOWED");
      target = found.getFirst();
    }
    return directStepInternal(userId, grantId, screenId, node, action, target, false, java.util.Set.copyOf(apps.keySet()), true);
  }

  @Override
  public DirectStep scopedDirectStep(long userId, String grantId, String screenId, Integer node,
      String action, String value, java.util.Set<String> packages) {
    if (packages == null || packages.isEmpty()
        || !java.util.Set.of("screen", "open_app", "tap", "back", "scroll").contains(action)
        || ("open_app".equals(action) && !packages.contains(value)))
      return DirectStep.unavailable(Status.FAILED, "승인된 앱과 동작만 사용할 수 있어요.", false, "UNAVAILABLE");
    // Browser path intentionally does not request pixels: app-bound capture must be enforced on-device before enabling it.
    return directStepInternal(userId, grantId, screenId, node, action, value, false, java.util.Set.copyOf(packages), false);
  }

  private DirectStep directStepInternal(long userId, String grantId, String screenId, Integer node,
      String action, String value, boolean includeScreenshot, java.util.Set<String> packages, boolean member) {
    var stop = blocked(userId, "");
    if (stop != null) return DirectStep.unavailable(stop.status(), stop.summary(), false, "UNAVAILABLE");
    var reservation = new Task(DIRECT_GOAL, DIRECT_ORIGIN, clock.instant(), null);
    if (running.putIfAbsent(userId, reservation) != null)
      return DirectStep.unavailable(Status.BUSY, "다른 휴대폰 작업이 진행 중이에요.", false, "BUSY");

    String runId = UUID.randomUUID().toString();
    boolean attempted = false;
    boolean readOnly = "screen".equals(action);
    String event = readOnly ? "direct_screen" : "direct_" + action;
    try {
      var previous = directScreens.get(userId);
      boolean issued = !readOnly && previous != null && previous.grantId().equals(grantId)
          && previous.id().equals(screenId) && previous.expires().isAfter(clock.instant())
          && directScreens.remove(userId, previous);
      // 실제 앞 화면만 읽는다. 다른 앱을 열거나 코디로 돌아가지 않는다.
      var screen = PhoneScreen.parse(links.call(userId, PortalProtocol.state(), DIRECT_COMMAND_WAIT), PhoneScreen.READ_TEXT);
      accessibilityOff.remove(userId);
      String outcome = "READY";
      if (!readOnly) {
        boolean typing = "type".equals(action);
        boolean spot = "focus_spot".equals(action);
        boolean targeted = "tap".equals(action) || "long_press".equals(action) || (typing && node != null);
        var seen = node == null || previous == null ? null : previous.screen().node(node);
        // 화면 번호는 읽은 순서라, 늦게 뜬 제안 글 하나에도 밀린다. 보았던 버튼을 같은 글·같은 자리로 다시 찾는다.
        if (targeted && !typing && issued && node != null) node = renumbered(seen, screen, node);
        if (typing && issued && node != null) node = renumberedInput(seen, screen, node);
        var target = node == null ? null : screen.node(node);
        // 앱 열기는 앞 화면을 누르지 않는다: 비서 대화창처럼 글이 계속 바뀌는 화면 앞에서도 연다. 승인 앱 고정 연결은
        // 다른 비서가 그 사이 화면을 읽었거나 2분이 지나도 승인된 그 앱만 연다(비서방 #2198·#2204).
        boolean opening = "open_app".equals(action);
        // 전송 단추는 카드 없이 바로 한 번 누른다(원장 2026-12-22 「사용자가 이미 승인한 것이니 카드 승인 생략」).
        // 누르기 직전 대화방·글·단추가 그대로인지는 휴대폰이 다시 확인한다.
        boolean sending = packages == null && "tap".equals(action) && target != null && directSendCandidate(screen, target);
        String draft = sending ? directDraft(screen) : null;
        var risks = packages == null || member ? unaccepted(userId, grantId, screen) : List.<PhoneRisk.Found>of();
        if ("risk_continue".equals(action)) {
          if (!issued || !risks.equals(unaccepted(userId, grantId, previous.screen()))) outcome = "STALE";
          else if (risks.isEmpty()) outcome = "READY";
          else if (!allowedOnPhone(userId, grantId, risks)) {
            // 비서가 스스로 풀 수 없다: 사용자가 휴대폰 알림의 「직접 확인했어요」를 눌러야 한다. 알림을 놓쳤을 수 있어 다시 띄운다.
            riskNotified.remove(riskId(userId, grantId, risks));
            outcome = "RISK_WAITING";
          } else {
            var until = clock.instant().plus(RISK_KEPT);
            risks.forEach(risk -> riskAccepted.put(riskKey(userId, grantId, risk), until));
            outcome = "RISK_ACCEPTED";
          }
        } else if (!risks.isEmpty() && RISKY_ACTIONS.contains(action)) {
          outcome = "RISK_SCREEN";
        } else
        if (reservation.cancelled || (!issued && !(opening && packages != null))
            || (!DIRECT_MOVES.contains(action) && !sameDirectScreen(previous.screen(), screen)
                && !(typing && keyboardRose(previous.screen(), screen))
                && !(packages == null && !sending && "tap".equals(action) && target != null && !PhoneSafety.finalAction(target)
                    && sameFeed(previous.screen(), screen)))
            || (targeted && (node == null || target == null || seen == null
                || !(typing ? sameInput(seen, target, screen) : seen.sameSpot(target))))) {
          outcome = "STALE";
        } else if (packages != null && (!"open_app".equals(action) && !webScopeVisible(screen, packages))) {
          outcome = "HUMAN_REQUIRED";
        } else if (typing && directTypeIssue(previous.screen(), screen, target) != null) {
          outcome = directTypeIssue(previous.screen(), screen, target);
        } else if (spot && (!screen.strictInput() || !directSafeScreen(screen) || previous.pictureDigest() == null
            || !previous.pictureDigest().equals(pictureDigest(directPicture(userId, screen))))) {
          outcome = "HUMAN_REQUIRED";
        } else if (sending && draft == null) {
          outcome = "HUMAN_REQUIRED";
        } else if (sending && (!screen.title().equals(previous.screen().title()) || !draft.equals(directDraft(previous.screen())))) {
          outcome = "STALE"; // 비서가 본 대화방·글과 지금이 다르다
        } else if (!sending && targeted && (!directTargetAllowed(screen, target)
            || (packages != null && PhoneSafety.finalAction(target)))) {
          outcome = "HUMAN_REQUIRED";
        } else {
          if (typing && node == null) node = screen.nodes().stream().filter(PhoneScreen.Node::editable).findFirst().orElseThrow().n();
          // Browser grants may open only the exact approved package, never a matching app label.
          var command = sending ? PortalProtocol.approvedSend(screen, target, draft)
              : packages != null && "open_app".equals(action)
              ? directScopedOpenApp(userId, value) : directCommand(userId, screen, action, value, node);
          if (command == null) {
            outcome = "tap".equals(action) ? COVERED : "TARGET_UNAVAILABLE";
          } else if (reservation.cancelled) {
            outcome = "STALE";
          } else {
            attempted = true;
            try {
              links.call(userId, command, DIRECT_COMMAND_WAIT);
            } catch (PhonePortalConnections.Refused refused) {
              // 칸을 누른 직후 키보드가 올라오는 동안은 거절된다. 글 전체를 바꿔 넣는 동작이라 한 번 더 보내도 두 번 들어가지 않는다.
              if (!typing || !"no_focused_input".equals(refused.getMessage())) throw refused;
              settle();
              var again = PhoneScreen.parse(links.call(userId, PortalProtocol.state(), DIRECT_COMMAND_WAIT), PhoneScreen.READ_TEXT);
              if (reservation.cancelled || !sameDirectScreen(screen, again) || directTypeIssue(screen, again, again.node(node)) != null)
                throw refused;
              links.call(userId, command, DIRECT_COMMAND_WAIT);
            }
            log(userId, runId, 1, event, "command_sent");
            settle();
            screen = PhoneScreen.parse(links.call(userId, PortalProtocol.state(), DIRECT_COMMAND_WAIT), PhoneScreen.READ_TEXT);
            for (int i = 0; opening && packages != null && i < DIRECT_OPEN_POLLS && !reservation.cancelled
                && !value.equals(screen.packageName()); i++) {
              settle();
              screen = PhoneScreen.parse(links.call(userId, PortalProtocol.state(), DIRECT_COMMAND_WAIT), PhoneScreen.READ_TEXT);
            }
            boolean notShown = opening && packages != null && !value.equals(screen.packageName());
            outcome = notShown ? "UNCONFIRMED" : "tap".equals(action) ? "TAPPED" : "ACTED";
          }
        }
      }

      byte[] jpeg = includeScreenshot ? directPicture(userId, screen) : null;
      if (packages != null && !webScopeVisible(screen, packages)) {
        // Preserve only the opaque screen reference for opening an approved app; no other app name, title, text, target or image.
        String id = UUID.randomUUID().toString();
        directScreens.put(userId, new DirectScreen(grantId, id, screen, clock.instant().plus(DIRECT_SCREEN_WINDOW), pictureDigest(jpeg)));
        log(userId, runId, attempted ? 1 : 0, event, "outside_web_scope");
        var hidden = new ScreenRead(Status.DONE, member && !packages.contains(screen.packageName()) && !"open_app".equals(action)
                ? "사용자가 고른 앱이 아닌 화면이라 내용을 가렸어요. 오류가 아닙니다. open_app으로 고른 앱을 여세요."
                : outsideScope(packages.contains(screen.packageName()), action, outcome), false,
            "", "", "", List.of(), null);
        return new DirectStep(hidden, "OUTSIDE_SCOPE", id, List.of());
      }
      var visible = screen;
      var targets = visible.nodes().stream().filter(target ->
          (directTargetAllowed(visible, target) && (packages == null || !PhoneSafety.finalAction(target)))
              || (packages == null && directSendCandidate(visible, target)))
          .map(target -> new TapTarget(target.n(), directLabel(target), target.editable(), target.focused(),
              directSendCandidate(visible, target))).toList();
      String id = UUID.randomUUID().toString();
      directScreens.put(userId, new DirectScreen(grantId, id, screen, clock.instant().plus(DIRECT_SCREEN_WINDOW), pictureDigest(jpeg)));
      log(userId, runId, attempted ? 1 : 0, event, outcome.toLowerCase(Locale.ROOT));
      var read = new ScreenRead(Status.DONE, "", false, screen.app(), screen.packageName(),
          screen.title(), screen.readable(), jpeg);
      var warned = packages == null || member ? unaccepted(userId, grantId, screen) : List.<PhoneRisk.Found>of();
      if (!warned.isEmpty()) warnOnPhone(userId, grantId, runId, warned);
      return new DirectStep(read, outcome, id, targets, warned.isEmpty() ? null : warned.getFirst().kind());
    } catch (PhonePortalConnections.Offline offline) {
      access.markNeeded(userId, "");
      log(userId, runId, 0, event, "offline");
      return DirectStep.unavailable(Status.OFFLINE, "휴대폰 연결이 끊겼어요. 화면을 다시 읽어 확인하세요.",
          false, attempted ? "UNCONFIRMED" : "UNAVAILABLE");
    } catch (PhonePortalConnections.Refused refused) {
      boolean off = noteRefusal(userId, refused);
      if (off) access.markNeeded(userId, "");
      log(userId, runId, 0, event, "refused");
      return DirectStep.unavailable(Status.FAILED, refusal(refused.getMessage(), off),
          off, "covered".equals(refused.getMessage()) ? COVERED
              : !attempted && SHARE_PAUSED.equals(refused.getMessage()) ? "SHARE_PAUSED" : Set.of("node_required", "node_not_editable", "no_focused_input", "keyboard_not_open")
              .contains(refused.getMessage()) ? refused.getMessage() : attempted ? "UNCONFIRMED" : "UNAVAILABLE");
    } finally {
      running.remove(userId, reservation);
    }
  }

  private boolean live(Map<String, Instant> kept, String key) {
    kept.values().removeIf(until -> !until.isAfter(clock.instant()));
    return kept.containsKey(key);
  }

  private List<PhoneRisk.Found> unaccepted(long userId, String grantId, PhoneScreen screen) {
    return PhoneRisk.find(screen).stream().filter(risk -> !live(riskAccepted, riskKey(userId, grantId, risk))).toList();
  }

  private static String riskKey(long userId, String grantId, PhoneRisk.Found risk) {
    return riskId(userId, grantId, List.of(risk));
  }

  /** 화면 글을 담지 않는 식별값. 휴대폰 알림과 사용자의 「직접 확인했어요」를 같은 글로 잇는다. */
  private static String riskId(long userId, String grantId, List<PhoneRisk.Found> risks) {
    String text = risks.stream().map(risk -> risk.kind() + ":" + risk.text()).sorted().collect(java.util.stream.Collectors.joining("\n"));
    return UUID.nameUUIDFromBytes((userId + "\n" + grantId + "\n" + text).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
  }

  private boolean allowedOnPhone(long userId, String grantId, List<PhoneRisk.Found> risks) {
    try {
      return "allowed".equals(links.call(userId, PortalProtocol.riskAllowed(riskId(userId, grantId, risks)), DIRECT_COMMAND_WAIT).asText(""));
    } catch (PhonePortalConnections.Refused oldApp) {
      return false;
    }
  }

  /** 비서의 말에만 기대지 않도록 휴대폰에도 알린다. 같은 글은 10분에 한 번. 옛 앱은 모르는 명령이라 거절하며, 그래도 멈춤은 지킨다. */
  private void warnOnPhone(long userId, String grantId, String runId, List<PhoneRisk.Found> risks) {
    String id = riskId(userId, grantId, risks);
    if (live(riskNotified, id)) return;
    riskNotified.put(id, clock.instant().plus(RISK_KEPT));
    var kinds = risks.stream().map(PhoneRisk.Found::kind).distinct().toList();
    log(userId, runId, 0, "direct_risk", kinds.getFirst().name().toLowerCase(Locale.ROOT));
    try {
      links.call(userId, PortalProtocol.risk(kinds, id), DIRECT_COMMAND_WAIT);
    } catch (PhonePortalConnections.Refused | PhonePortalConnections.Offline notShown) {
      riskNotified.remove(id);
    }
  }

  /** 승인 앱 밖 화면을 가린 이유와 다음 할 일. 앞에 있는 다른 앱의 이름·글은 알리지 않는다. */
  static String outsideScope(boolean approvedApp, String action, String outcome) {
    if (approvedApp) return "로그인·비밀번호가 있는 화면이라 가렸어요. 사용자가 직접 처리해야 합니다.";
    if ("open_app".equals(action)) return switch (outcome) {
      case "ACTED", "UNCONFIRMED" -> "앱 열기를 보냈지만 그 앱이 아직 앞에 보이지 않아요. 잠시 뒤 「현재 화면 읽기」를 한 번 눌러 확인하세요.";
      case "TARGET_UNAVAILABLE" -> "이 휴대폰에서 그 앱을 찾지 못해 열지 않았어요. 다른 승인된 앱을 고르세요.";
      default -> "앱을 열지 않았어요. 「현재 화면 읽기」를 누른 뒤 다시 여세요.";
    };
    return "지금 휴대폰 앞에는 승인한 앱이 아닌 화면이 있어 내용을 가렸어요. 오류가 아닙니다. 아래 「승인된 앱 열기」에서 앱을 여세요.";
  }

  private static boolean webScopeVisible(PhoneScreen screen, java.util.Set<String> packages) {
    return packages.contains(screen.packageName())
        && screen.nodes().stream().noneMatch(n -> PhoneSafety.passwordField(n) || PhoneSafety.loginField(n));
  }

  private byte[] directPicture(long userId, PhoneScreen screen) {
    try {
      var png = links.call(userId, PortalProtocol.screenshot(), DIRECT_COMMAND_WAIT);
      return PhoneScreenshots.masked(png.asText(""), screen.width(), screen.height(), screen.passwordRects());
    } catch (PhonePortalConnections.Refused noPicture) {
      return null;
    }
  }

  private PortalProtocol.Command directScopedOpenApp(long userId, String packageName) {
    return list(links.call(userId, PortalProtocol.packages(), DIRECT_COMMAND_WAIT)).stream()
        .anyMatch(app -> packageName.equals(app.path("packageName").asText("")))
        ? PortalProtocol.launch(packageName) : null;
  }

  private PortalProtocol.Command directCommand(long userId, PhoneScreen screen, String action, String value, Integer node) {
    return switch (action) {
      case "tap" -> {
        var target = screen.node(node);
        if (target.editable() && screen.strictInput())
          yield PortalProtocol.focusAt(screen, target.centerX(), target.centerY());
        var spot = screen.tapPoint(target);
        yield spot == null ? null : PortalProtocol.tapInApp(spot[0], spot[1]);
      }
      case "long_press" -> {
        var target = screen.node(node);
        yield target.editable() && screen.strictInput() ? null : PortalProtocol.longPress(target.centerX(), target.centerY(), 500);
      }
      case "type" -> screen.strictInput() ? PortalProtocol.inputFocused(screen, screen.node(node), value)
          : PortalProtocol.input(value);
      case "focus_spot" -> {
        if (value == null || !value.matches("[0-9]{1,3},[0-9]{1,3}")) yield null;
        var parts = value.split(",");
        int x = Integer.parseInt(parts[0]), y = Integer.parseInt(parts[1]);
        yield y < 40 || screen.width() <= 0 || screen.height() <= 0 ? null
            : PortalProtocol.focusAt(screen, x * screen.width() / 1000, y * screen.height() / 1000);
      }
      case "back" -> PortalProtocol.back();
      case "home" -> PortalProtocol.home();
      case "recents" -> PortalProtocol.recents();
      case "split_screen" -> PortalProtocol.splitScreen();
      case "quick_settings" -> PortalProtocol.panel(true);
      case "notifications" -> PortalProtocol.panel(false);
      case "scroll" -> screen.width() > 0 && screen.height() > 0 ? scrollCommand(screen, value) : null;
      case "open_app" -> {
        var apps = list(links.call(userId, PortalProtocol.packages(), DIRECT_COMMAND_WAIT));
        // 정확히 같은 이름이 있으면 그것만, 없을 때만 띄어쓰기를 빼고 찾는다
        boolean exact = apps.stream().anyMatch(app -> value.equalsIgnoreCase(app.path("label").asText().strip()));
        var matches = apps.stream()
            .filter(app -> value.equalsIgnoreCase(app.path("packageName").asText())
                || (exact ? value.equalsIgnoreCase(app.path("label").asText().strip())
                    : appName(value).equals(appName(app.path("label").asText()))))
            .map(app -> app.path("packageName").asText(""))
            .filter(pkg -> !pkg.isBlank()).distinct().toList();
        yield matches.size() == 1 ? PortalProtocol.launch(matches.getFirst()) : null;
      }
      case "open_link" -> PortalProtocol.deepLink(value);
      default -> null;
    };
  }

  /** 보았던 요소와 번호만 다르고 나머지가 같은 요소가 하나뿐이면 그 새 번호. 아니면 원래 번호(뒤에서 STALE로 멈춘다). */
  private static int renumbered(PhoneScreen.Node seen, PhoneScreen current, int node) {
    if (seen == null || seen.sameSpot(current.node(node))) return node;
    var same = current.nodes().stream().filter(seen::sameSpot).toList();
    return same.size() == 1 ? same.getFirst().n() : node;
  }

  /** 보았던 입력칸이 지금 몇 번인가. 하나로 정해지지 않으면 원래 번호. */
  private static int renumberedInput(PhoneScreen.Node seen, PhoneScreen current, int node) {
    if (seen == null || sameInput(seen, current.node(node), current)) return node;
    var same = current.nodes().stream().filter(now -> sameInput(seen, now, current)).toList();
    return same.size() == 1 ? same.getFirst().n() : node;
  }

  /**
   * 보았던 그 입력칸인가. 안내 글(hint)이 바뀌거나 번호가 밀린 것은 같은 칸이다(2026-12-23 제미나이 첫 화면: 안내 글이 번갈아 나오고
   * 단추가 늦게 떠 첫 입력이 늘 STALE). 적힌 글이 바뀌었으면 다른 칸으로 본다. 하나뿐인 빈 칸은 위아래로 조금 밀려도 같은 칸이다.
   */
  private static boolean sameInput(PhoneScreen.Node seen, PhoneScreen.Node now, PhoneScreen current) {
    if (now == null || !seen.editable() || !now.editable() || seen.password() != now.password()
        || !seen.type().equals(now.type()) || !seen.resourceId().equals(now.resourceId()) || !seen.label().equals(now.label())
        || seen.left() != now.left() || seen.right() != now.right()
        || seen.bottom() - seen.top() != now.bottom() - now.top()) return false;
    return seen.top() == now.top()
        || (now.label().isEmpty() && current.nodes().stream().filter(PhoneScreen.Node::editable).count() == 1);
  }

  private static boolean sameDirectScreen(PhoneScreen previous, PhoneScreen current) {
    return !current.packageName().isBlank() && previous.packageName().equals(current.packageName())
        && previous.width() == current.width() && previous.height() == current.height()
        && previous.keyboard() == current.keyboard() && sameTitle(previous.title(), current.title());
  }

  /** 입력칸을 누른 뒤 키보드만 올라온 같은 화면인가(2026-12-22 네이버·네이버지도). 입력칸이 그대로인지는 뒤에서 다시 확인한다. */
  private static boolean keyboardRose(PhoneScreen previous, PhoneScreen current) {
    return !previous.keyboard() && current.keyboard() && !current.packageName().isBlank()
        && previous.packageName().equals(current.packageName())
        && previous.width() == current.width() && previous.height() == current.height()
        && sameTitle(previous.title(), current.title());
  }

  /**
   * 날씨·광고가 돌아가는 첫 화면인가(2026-12-22 네이버: 같은 검색칸을 세 번 눌러도 STALE). 이런 화면은 여러 글을 모은 긴 글이 제목으로
   * 읽혀 계속 바뀐다. 긴 제목이고, 누를 수 있는 요소의 4분의 3 이상이 같은 글·같은 자리에 남아 있을 때만 같은 화면으로 본다.
   * 짧은 제목(대화방 이름 등)이 바뀌면 여전히 다른 화면이다.
   */
  private static boolean sameFeed(PhoneScreen previous, PhoneScreen current) {
    if (current.packageName().isBlank() || !previous.packageName().equals(current.packageName())
        || previous.width() != current.width() || previous.height() != current.height()
        || previous.keyboard() != current.keyboard()
        || Math.min(previous.title().length(), current.title().length()) < FEED_TITLE) return false;
    var buttons = previous.nodes().stream().filter(PhoneScreen.Node::clickable).toList();
    long kept = buttons.stream().filter(seen -> current.nodes().stream().anyMatch(seen::sameSpot)).count();
    return buttons.size() >= FEED_BUTTONS && kept * 4 >= buttons.size() * 3;
  }

  private static final int FEED_TITLE = 40;
  private static final int FEED_BUTTONS = 6;

  /** 앱 이름 비교용: 띄어쓰기·대소문자를 빼고, 한글로 부르는 이름을 영어로 맞춘다(「네이버」 = 「NAVER」, 「뮤즈」 = 「Muse」). */
  static String appName(String name) {
    String plain = name == null ? "" : name.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    for (var spoken : SPOKEN_APP_NAMES.entrySet()) plain = plain.replace(spoken.getKey(), spoken.getValue());
    return plain;
  }

  private static final Map<String, String> SPOKEN_APP_NAMES = Map.of("네이버", "naver", "유튜브", "youtube", "뮤즈", "muse",
      "카카오톡", "kakaotalk", "크롬", "chrome", "인스타그램", "instagram", "클로드", "claude", "제미나이", "gemini",
      "챗지피티", "chatgpt", "챗gpt", "chatgpt");

  /** 제목이 같은가. 시세 목록처럼 숫자가 여럿인 제목은 숫자를 뺀 글이 같으면 같은 화면이다(이름이 바뀌면 다른 화면). */
  private static boolean sameTitle(String previous, String current) {
    return previous.equals(current) || LIVE_NUMBER.matcher(previous).results().count() >= LIVE_NUMBERS
        && LIVE_NUMBER.matcher(previous).replaceAll("#").equals(LIVE_NUMBER.matcher(current).replaceAll("#"));
  }

  private static final java.util.regex.Pattern LIVE_NUMBER = java.util.regex.Pattern.compile("[+-]?\\d[\\d,.]*%?");
  private static final int LIVE_NUMBERS = 5;

  private static final java.util.regex.Pattern DIRECT_HUMAN = java.util.regex.Pattern.compile(
      "(?i)^(직접 확인했어요|확인|동의|허용|승인|설치|confirm|agree|allow|accept|install|authorize)([.!]?)$");

  private static final java.util.regex.Pattern DIRECT_SEND = java.util.regex.Pattern.compile(
      "(?i)^((메시지|메세지|질문|채팅|프롬프트)\\s*[을를]?\\s*)?(전송|보내기|발송)$|^질문하기$|^send(\\s+(message|prompt|question))?$|^ask$"); // 앱 HandsWire.SEND_LABEL과 같게 둔다

  private static String directLabel(PhoneScreen.Node target) {
    String label = target.actionText().isBlank() ? target.hint() : target.actionText();
    if (label.isBlank() && target.editable()) return "입력칸";
    if (label.isBlank() && target.clickable()
        && target.resourceId().matches("(?i).*(?:/|:)(?:send|send_button|button_send|btn_send|send_message|send_btn)$"))
      return "전송";
    return label;
  }

  private static boolean directSafeScreen(PhoneScreen screen) {
    return screen.nodes().stream().noneMatch(n -> PhoneSafety.passwordField(n) || PhoneSafety.loginField(n));
  }

  private static boolean directBounds(PhoneScreen screen, PhoneScreen.Node target) {
    return target != null && !screen.packageName().isBlank() && target.left() >= 0 && target.top() >= 0
        && target.right() > target.left() && target.bottom() > target.top()
        && target.right() <= screen.width() && target.bottom() <= screen.height();
  }

  /** 단추가 다른 단추나 떠 있는 창에 가려 누르지 않았다. */
  static final String COVERED = "COVERED";

  private static boolean directSendCandidate(PhoneScreen screen, PhoneScreen.Node target) {
    return directBounds(screen, target) && target.clickable() && !target.editable()
        && DIRECT_SEND.matcher(directLabel(target).strip()).matches()
        && !PhoneSafety.neverDuringInvite(target) && directSafeScreen(screen);
  }

  private static boolean directTargetAllowed(PhoneScreen screen, PhoneScreen.Node target) {
    if (!directBounds(screen, target) || !directSafeScreen(screen)) return false;
    if (target.editable()) return !PhoneSafety.passwordField(target) && !PhoneSafety.loginField(target)
        && (screen.strictInput() || screen.nodes().stream().noneMatch(n -> n.n() != target.n() && n.clickable()
            && !n.editable() && (PhoneSafety.finalAction(n) || directSendCandidate(screen, n))
            && target.centerX() >= n.left() && target.centerX() < n.right()
            && target.centerY() >= n.top() && target.centerY() < n.bottom()));
    return target.clickable() && !directLabel(target).isBlank()
        && !directSendCandidate(screen, target)
        && !PhoneSafety.finalAction(target) && !PhoneSafety.neverDuringInvite(target)
        && !PhoneSafety.sponsoredInstall(screen, target) && !DIRECT_HUMAN.matcher(target.actionText().strip()).matches()
        // A clickable ancestor must not turn an excluded final button into an indirect tap.
        && screen.nodes().stream().noneMatch(n -> n.n() != target.n() && n.clickable() && !n.editable()
            && (PhoneSafety.finalAction(n) || directSendCandidate(screen, n) || PhoneSafety.neverDuringInvite(n))
            && target.centerX() >= n.left() && target.centerX() < n.right()
            && target.centerY() >= n.top() && target.centerY() < n.bottom());
  }

  private static String directTypeIssue(PhoneScreen previous, PhoneScreen current, PhoneScreen.Node supplied) {
    if (supplied != null && !supplied.editable()) return "node_not_editable";
    if (!directSafeScreen(current)) return "HUMAN_REQUIRED";
    if (!current.keyboard()) return "keyboard_not_open";
    var inputs = current.nodes().stream().filter(PhoneScreen.Node::editable).toList();
    if (inputs.isEmpty()) return "no_focused_input";
    // 블로그 글쓰기처럼 제목·본문 칸이 함께 있으면, 번호로 고른 칸에 커서가 있을 때만 그 칸에 넣는다.
    boolean chosen = current.strictInput() && supplied != null && supplied.focused()
        && inputs.stream().filter(PhoneScreen.Node::focused).count() == 1;
    if (inputs.size() != 1 && !chosen) return "node_required";
    var field = chosen ? supplied : inputs.getFirst();
    if (!directTargetAllowed(current, field)) return "node_not_editable";
    if (!current.strictInput()) return supplied == null ? "node_required" : null;
    if (!field.focused()) return "no_focused_input";
    var before = previous.nodes().stream().filter(PhoneScreen.Node::editable).toList();
    return (before.size() == inputs.size() || (inputs.size() == 1 && field.label().isEmpty()))
        && before.stream().anyMatch(seen -> sameInput(seen, field, current)) ? null : "STALE";
  }

  private static String pictureDigest(byte[] bytes) {
    if (bytes == null) return null;
    try {
      return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (java.security.NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  /** 전송 단추를 누를 때 함께 확인할 입력칸 글. 메시지·질문 칸 하나로 확실할 때만 주고, 은행·결제 화면이거나 불확실하면 null(사람이 누른다). */
  private static String directDraft(PhoneScreen screen) {
    var fields = screen.nodes().stream().filter(PhoneScreen.Node::editable).toList();
    if (!screen.strictInput() || fields.size() != 1) return null;
    var field = fields.getFirst();
    String draft = field.label();
    // Only a clearly identified message/question composer, never a generic bank/payment input.
    String composer = field.hint() + " " + field.resourceId();
    // 제미나이 채팅은 글을 넣으면 칸의 안내 글이 사라진다(2026-12-22 폴드6). 알려진 AI 비서 앱에서 옆에 마이크 단추가 있으면 대화 칸으로 본다(문의·의견 쓰기 칸과 가른다).
    boolean assistant = field.hint().isBlank() && !PhoneAiChannels.messenger(screen.packageName())
        && (PhoneAiChannels.deviceAssistant(screen) != null || PhoneAiChannels.aiApp(screen) != null)
        && screen.nodes().stream().anyMatch(n -> n.clickable() && !n.editable()
            && java.util.regex.Pattern.compile("(?i)^(마이크|음성\\s*입력.*|microphone|voice input)$").matcher(directLabel(n).strip()).matches());
    if (!(assistant || java.util.regex.Pattern.compile("(?i)메시지|대화|질문|채팅|물어보|태스크를 설명|message|chat|prompt|question|composer|conversation").matcher(composer).find())
        || java.util.regex.Pattern.compile("(?i)결제|송금|이체|카드|은행|payment|transfer|bank|checkout").matcher(screen.app() + " " + screen.title() + " " + composer).find())
      return null;
    return draft.isBlank() || draft.equals(field.hint()) || draft.length() >= PhoneScreen.READ_TEXT
        || !directTargetAllowed(screen, field) ? null : draft;
  }

  /** 승인 뒤 이어 가는 작업을 붙잡아 둘 시간(대화에는 「이어서 하는 중」을 바로 주고, 결과는 late로 올린다). */
  static final Duration CONTINUE_WAIT = Duration.ofMillis(200);

  /**
   * 승인한 동작을 하고, 멈췄던 작업을 지금 화면에서 이어 간다(원장 2026-12-16: 승인 뒤 「다시 시켜 주세요」 금지). 승인한 단추가 화면에서 사라졌으면
   * 누르지 않고 실패로 끝내던 것을, 같은 작업을 이어 가며 그 단추를 다시 찾아 누르게 한다(그 단추 글은 이미 승인됨). 대화 밖 작업(late 없음)은 예전처럼
   * 승인한 동작 하나만 한다.
   */
  @Override
  public Result approve(long userId, String pendingId) {
    var waiting = pendingId == null ? null : pending.get(pendingId);
    var once = approveOnce(userId, pendingId);
    if (waiting == null || waiting.userId() != userId || waiting.late() == null || waiting.goal() == null) return once;
    boolean pressed = once.status() == Status.DONE;
    boolean moved = once.status() == Status.FAILED && once.summary().startsWith("화면이 바뀌어");
    if (!pressed && !moved) return once;
    String next = continueGoal(waiting.goal(), waiting.target().label(), pressed);
    var cont = begin(userId, waiting.academy(), next, waiting.origin(), CONTINUE_WAIT, waiting.late(), null,
        pressed || !"tap".equals(waiting.kind()) ? null : waiting.target().label());
    if (cont.status() != Status.RUNNING && cont.status() != Status.DONE && cont.status() != Status.HUMAN_INPUT
        && cont.status() != Status.NEEDS_APPROVAL) return once;
    if (cont.status() != Status.RUNNING) return cont;
    String head = pressed ? once.summary() : "승인했어요. 화면이 바뀌어 그 단추를 지금 화면에서 다시 찾고 있어요.";
    return Result.of(Status.RUNNING, head + " 처음부터 다시 하지 않고 남은 일을 이어서 하고 있어요. 끝나면 결과를 올려 드릴게요.")
        .seen(once.screen());
  }

  /** 승인 뒤 이어 갈 목표: 원래 목표 + 지금까지 된 것. 두뇌는 지금 화면에서 남은 일만 한다. */
  static String continueGoal(String goal, String label, boolean pressed) {
    String what = label == null || label.isBlank() ? "승인한 단추" : "「" + clip(label, 40) + "」";
    return goal + "\n\n[이어서 하기] " + (pressed
        ? "원장님이 승인한 " + what + "을(를) 이미 눌렀습니다."
        : "원장님이 " + what + "을(를) 승인했지만 화면이 바뀌어 아직 누르지 않았습니다. 지금 화면에서 그 단추를 찾아 누르세요(다시 묻지 않습니다).")
        + " 처음부터 다시 하지 말고, 지금 화면에서 남은 일을 끝까지 이어서 하세요.";
  }

  /** 이어 가는 작업에서 원장이 이미 승인한 그 단추인가(한 번만). */
  private static boolean approvedAgain(Task task, PhoneScreen.Node node) {
    String approved = task.approvedLabel;
    if (approved == null || approved.isBlank()) return false;
    if (!approved.strip().equals(node.label().strip())) return false;
    task.approvedLabel = null;
    return true;
  }

  /** 원장이 직접 할 단계에서 기다리는 횟수(한 번에 settle-ms×4, 운영 약 3초 → 약 5분). */
  static final int HUMAN_POLLS = 100;

  /**
   * 원장이 직접 할 단계(로그인·비밀번호·본인인증·동의)를 그 앱 화면에서 기다린다. 코디 화면으로 돌아가 카드를 띄우지 않는다(원장 2026-12-16:
   * 「코디 화면에 뜬 요청은 사용자 눈에 안 보임」). 진행 상황(코디 대화의 「진행 중」)에는 「원장님 차례」를 보인다. 끝나면 true.
   */
  static final String USER_TOOK_OVER = "원장님이 화면을 직접 만지셔서 코디가 손을 뗐어요. 이어서 하려면 「이어서 해」라고 말씀해 주세요.";

  /**
   * 코디가 움직인 뒤 원장이 화면을 만졌는가(스카이다이브 영상에서 배움, 원장 2026-12-16 — 사람이 손대면 바로 양보).
   * 코디 손이 화면 상태에 「사람이 누른 때·코디가 움직인 때」(몇 ms 전)를 붙인다. 코디 동작이 원장 차례가 끝난 뒤(quiet)에
   * 있었고 그보다 나중에 사람이 눌렀을 때만 참. 값이 없는 연결(바깥 도우미 앱)은 늘 거짓.
   */
  static boolean tookOver(JsonNode state, long msSinceQuiet) {
    if (state == null) return false;
    var phone = state.path("phone_state");
    long user = phone.path("userTouchMsAgo").asLong(-1);
    long codi = phone.path("codiActionMsAgo").asLong(-1);
    return user >= 0 && codi >= 0 && codi < msSinceQuiet && user < codi;
  }

  /** 화면 글이 이보다 짧으면 「글을 알려 주지 않는 앱」으로 본다(아래 메뉴 이름 정도). */
  static final int THIN_TEXT_CHARS = 150;

  /** 눈을 바꿀 때 남기는 말. 맴돌아서 바꾼 것만 다른 길을 찾게 하고, 사진 화면이라 바꾼 것은 하던 일을 그대로 잇게 한다. */
  /** 눈을 바꾼 까닭(기록용): 사진 화면·맴돎·걸음 수. */
  static String fallbackReason(int staleSteps, int step, boolean pictureOnly) {
    if (staleSteps >= 2) return "stale";
    if (step > FALLBACK_AFTER_STEPS) return "steps";
    return pictureOnly ? "picture" : "other";
  }

  /** 코디 손이 엔터 대신 글자가 들어갔다고 알린 그 글자(「typed:5」), 없으면 null. */
  static String enterStray(tools.jackson.databind.JsonNode pressed) {
    String text = pressed == null ? "" : pressed.isString() ? pressed.asString() : pressed.path("result").asString("");
    if (!text.startsWith("typed:")) return null;
    String stray = text.substring("typed:".length()).strip();
    return stray.isEmpty() ? null : stray;
  }

  /**
   * 제목 칸에 본문 같은 긴 글(여러 줄·100자 넘음)을 넣었으면 두뇌에 알릴 말(블로그 2-③ 2026-12-19 하이쿠가 제목·본문 칸을 바꿔 넣음). 아니면 null.
   */
  static String titleMixUp(PhoneScreen.Node node, String value) {
    if (node == null || value == null) return null;
    String name = node.label() + " " + node.hint();
    if (!name.contains("제목")) return null;
    if (value.length() <= 100 && value.indexOf('\n') < 0) return null;
    return "제목 칸에 긴 글(" + value.length() + "자)을 넣었음: 본문을 제목 칸에 넣은 것 같음. 제목 칸은 제목만, 본문은 본문 칸에 다시 넣을 것";
  }

  /** 끝 보고: 엔터 대신 글자가 들어갔으면 「확인 필요」를 앞에 붙인다(두뇌가 「완료, 링크 확인」이라고만 하지 않게). */
  static String doneText(String result, String stray) {
    if (stray == null) return result;
    return "확인 필요: 엔터 대신 「" + stray + "」가 글에 들어갔을 수 있어요. 본문을 확인해 주세요. " + (result == null ? "" : result);
  }

  /** 코디 손이 엔터를 어떻게 눌렀는지(키보드 ↵ 키 / IME 명령) 기록용 이름. 예전 앱은 "ok"만 준다. */
  static String enterOutcome(tools.jackson.databind.JsonNode pressed) {
    String text = pressed == null ? "" : pressed.isString() ? pressed.asString() : pressed.path("result").asString("");
    if (text.endsWith(":click")) return "ok_click";
    if (text.endsWith(":cleaned")) return "ok_cleaned";
    if (text.endsWith(":key")) return "ok_key";
    if (text.endsWith(":ime")) return "ok_ime";
    if (text.startsWith("typed:")) return "typed";
    return "ok";
  }

  static String fallbackNote(int staleSteps, boolean pictureOnly) {
    if (pictureOnly && staleSteps < 2)
      return "글을 알려 주지 않는 화면이라 더 꼼꼼한 눈으로 바꿔 이어 감. 하던 일을 그대로 이어 가고, 답을 기다리는 중이면 phone_screen으로 기다릴 것(앱을 다시 열거나 같은 질문을 다시 보내지 말 것)";
    return "같은 화면에서 맴돌아 더 꼼꼼한 눈으로 바꿔 이어 감. 지금 화면에서 목표까지 다른 길을 찾을 것";
  }

  /** 화면 글이 이보다 짧으면 사진 위치로만 누를 수 있는 앱이다(아래 메뉴 이름 몇 개뿐). */
  static final int PICTURE_ONLY_CHARS = 60;

  static boolean pictureOnly(List<String> lines) {
    return textChars(lines) < PICTURE_ONLY_CHARS;
  }

  private static int textChars(List<String> lines) {
    int chars = 0;
    if (lines != null) for (String line : lines) chars += line == null ? 0 : line.strip().length();
    return chars;
  }

  /** 글이 거의 없는 화면에서 사진이 지난 걸음과 다르면 화면이 바뀐 것이다(밀어 내려 읽기·답 나옴). */
  static boolean pictureMoved(List<String> lines, String before, String now) {
    if (before == null || now == null || before.equals(now)) return false;
    return textChars(lines) < THIN_TEXT_CHARS;
  }

  /** 화면 요소의 글과 자리(40픽셀 칸)를 모은 지문. 끌어 옮기기 전후를 비교해 아이콘이 실제로 옮겨졌는지 본다. */
  static String layout(PhoneScreen screen) {
    if (screen == null) return "";
    return screen.nodes().stream()
        .filter(n -> n.label() != null && !n.label().isBlank())
        .map(n -> n.label().strip() + "@" + n.centerX() / 40 + "," + n.centerY() / 40)
        .sorted()
        .collect(java.util.stream.Collectors.joining("|"));
  }

  private boolean waitForUser(long userId, Task task, String runId, int step, String what, boolean loginStep) {
    String before = task.seen;
    task.last = "원장님 차례: " + what + " — 끝나면 코디가 이어서 해요";
    log(userId, runId, step, "wait_user", "start");
    for (int poll = 1; poll <= HUMAN_POLLS; poll++) {
      if (task.cancelled) return false;
      sleep(settleMs * 4);
      task.progress = clock.instant();
      var now = PhoneScreen.parse(links.call(userId, PortalProtocol.state()));
      if (userFinished(now, loginStep, before)) {
        task.seen = seen(now);
        task.quiet = clock.instant();
        log(userId, runId, step, "wait_user", "done");
        return true;
      }
    }
    log(userId, runId, step, "wait_user", "timeout");
    return false;
  }

  /**
   * 원장이 그 단계를 마쳤는가. 코디 화면이면 아직(원장이 코디로 넘어간 것). 로그인 단계는 비밀번호·로그인 칸이 화면에서 사라지면 끝,
   * 그 밖의 단계(동의·인증 앱 등)는 비밀번호 칸이 없고 화면(앱·제목)이 바뀌면 끝.
   */
  static boolean userFinished(PhoneScreen screen, boolean loginStep, String before) {
    if (screen == null || CODI_APP.equals(screen.packageName())) return false;
    boolean secret = screen.nodes().stream().anyMatch(n -> PhoneSafety.passwordField(n) || PhoneSafety.loginField(n));
    if (secret) return false;
    return loginStep || !java.util.Objects.equals(seen(screen), before);
  }

  /**
   * 마지막 단추(결제·송금·삭제·보내기)를 그 앱 화면 위 말풍선에서 묻는다(원장 2026-12-16 「앱 화면 이동 후 사용자에게 요청은 앱 화면에서 요청하고
   * 승인받도록」). 답이 오면 true(누르기)·false(하지 않기), 시간 안에 답이 없거나 멈추면 null.
   */
  private OnScreen askOnScreen(long userId, Task task, String runId, int step, PhoneScreen.Node node, PhoneScreen start) {
    task.answer = null;
    task.ask = shown(node) + " 누를까요?";
    task.last = PhoneTaskNowController.YOUR_TURN + ": " + task.ask;
    log(userId, runId, step, "ask_on_screen", "start");
    try {
      for (int poll = 1; poll <= HUMAN_POLLS * 4; poll++) {
        if (task.cancelled) return null;
        Boolean answer = task.answer;
        if (answer != null) {
          log(userId, runId, step, "ask_on_screen", answer ? "yes" : "no");
          return answer ? OnScreen.YES : OnScreen.NO;
        }
        if (poll % RECHECK_POLLS == 0 && buttonGone(start, node, peekScreen(userId))) {
          log(userId, runId, step, "ask_on_screen", "gone");
          return OnScreen.GONE;
        }
        sleep(settleMs);
        task.progress = clock.instant();
      }
      log(userId, runId, step, "ask_on_screen", "timeout");
      return OnScreen.NONE;
    } finally {
      task.ask = null;
      task.answer = null;
      task.quiet = clock.instant();
    }
  }

  /** 원장님께 말로 묻고 답을 기다린다(코디 대화나 말풍선). 답이 오면 그 말, 시간 안에 없거나 멈추면 null. */
  private String askUser(long userId, Task task, String runId, int step, String question) {
    task.reply = null;
    task.askFree = true;
    task.ask = question;
    task.last = PhoneTaskNowController.YOUR_TURN + ": " + question;
    log(userId, runId, step, "ask_user", "start");
    try {
      for (int poll = 1; poll <= HUMAN_POLLS * 4; poll++) {
        if (task.cancelled) return null;
        String said = task.reply;
        if (said != null) {
          log(userId, runId, step, "ask_user", "answered");
          return said;
        }
        sleep(settleMs);
        task.progress = clock.instant();
      }
      log(userId, runId, step, "ask_user", "timeout");
      return null;
    } finally {
      task.ask = null;
      task.askFree = false;
      task.reply = null;
      task.quiet = clock.instant();
    }
  }

  /** 화면 위 질문·결과에 보이는 단추 이름(「보내기」). */
  static String shown(PhoneScreen.Node node) {
    String text = node.actionText().isEmpty() ? node.label() : node.actionText();
    return text.isEmpty() ? "이 단추" : "「" + clip(text, 40) + "」";
  }

  /** 화면 위 질문의 끝: 누르기·하지 않기·답 없음·단추가 이미 사라짐. */
  enum OnScreen { YES, NO, NONE, GONE }

  /** 화면에서 묻는 동안 이만큼 기다릴 때마다 화면을 다시 읽는다. */
  static final int RECHECK_POLLS = 10;

  /** 같은 앱 화면인데 물어본 단추가 없어졌으면 true(이미 눌렸다). 다른 앱으로 갔거나 화면을 못 읽으면 false. */
  static boolean buttonGone(PhoneScreen start, PhoneScreen.Node node, PhoneScreen now) {
    if (start == null || now == null || now.nodes().isEmpty()) return false;
    if (!java.util.Objects.equals(start.packageName(), now.packageName())) return false;
    return sameButton(now, node) == null;
  }

  private PhoneScreen peekScreen(long userId) {
    try {
      return PhoneScreen.parse(links.call(userId, PortalProtocol.state()));
    } catch (RuntimeException e) {
      return null; // 잠깐 끊겨도 묻기는 이어 간다
    }
  }

  /** 기다리는 동안 화면이 움직였을 수 있다: 같은 글의 단추를 지금 화면에서 다시 찾는다(없으면 null). */
  static PhoneScreen.Node sameButton(PhoneScreen now, PhoneScreen.Node before) {
    if (now == null) return null;
    String want = before.label().strip();
    for (var node : now.nodes())
      if (node.clickable() && node.label().strip().equals(want)) return node;
    return null;
  }

  private Result approveOnce(long userId, String pendingId) {
    var waiting = pendingId == null ? null : pending.get(pendingId);
    if (waiting == null || waiting.userId() != userId)
      return Result.of(Status.FAILED, "승인할 휴대폰 동작을 찾지 못했어요. 다시 시켜 주세요.");
    var stop = blocked(userId, "");
    if (stop != null) return stop;
    var task = acquire(userId, "승인한 동작", null, null);
    if (task == null) return busy(userId);
    try {
      // 승인은 한 번만: 먼저 꺼낸 쪽만 실행한다.
      if (!pending.remove(pendingId, waiting)) return Result.of(Status.FAILED, "이미 처리한 승인이에요.");
      if (!waiting.expires().isAfter(clock.instant())) return Result.of(Status.FAILED, "승인 시간이 지났어요. 다시 시켜 주세요.");
      var screen = PhoneScreen.parse(links.call(userId, PortalProtocol.state()));
      accessibilityOff.remove(userId);
      // 승인 카드는 코디 화면에서 누르므로 그 사이 앞 화면이 코디로 바뀐다: 멈췄던 앱을 다시 열고 찾는다(2026-12-15 실사용).
      if (screen.find(waiting.target()) == null && !waiting.app().isBlank() && !waiting.app().equals(screen.packageName())) {
        links.call(userId, PortalProtocol.launch(waiting.app()));
        settle();
        screen = PhoneScreen.parse(links.call(userId, PortalProtocol.state()));
      }
      // 같은 글(또는 같은 resourceId)의 요소가 아직 있으면 자리가 조금 바뀌었어도 그것을 누른다. 사라졌을 때만 누르지 않는다.
      var target = screen.find(waiting.target());
      if (target == null) {
        log(userId, waiting.runId(), 0, "approve", "screen_changed");
        String what = waiting.target().label().isEmpty() ? "승인한 단추" : "「" + clip(waiting.target().label(), 40) + "」";
        return Result.of(Status.FAILED, "화면이 바뀌어 " + what + "이(가) 지금 화면에 없어 누르지 않았어요. 다시 시켜 주세요.")
            .seen(seen(screen));
      }
      if ("type".equals(waiting.kind())) {
        if (PhoneSafety.passwordField(target))
          return Result.of(Status.HUMAN_INPUT, "비밀번호·인증번호 칸이에요. 이 칸은 직접 넣어 주세요.");
        type(userId, target, waiting.text());
      } else {
        links.call(userId, PortalProtocol.tap(target.centerX(), target.centerY()));
      }
      log(userId, waiting.runId(), 0, "approve_" + waiting.kind(), "ok");
      settle();
      var shots = new ArrayDeque<Shot>();
      var after = PhoneScreen.parse(links.call(userId, PortalProtocol.state()));
      capture(userId, waiting.runId(), after, shots);
      String what = target.label().isEmpty() ? "승인한 동작" : "「" + clip(target.label(), 40) + "」";
      String observed = seen(after);
      return result(Status.DONE, what + ("type".equals(waiting.kind()) ? " 칸에 입력했어요." : "을(를) 눌렀어요.")
          + (observed == null ? "" : " 지금 화면: " + observed + "."), null, shots, 1).seen(observed);
    } catch (PhonePortalConnections.Offline offline) {
      return Result.of(Status.OFFLINE, "휴대폰의 「코디 도우미」 연결이 끊어져 승인한 동작을 마치지 못했어요. 다시 이어지면 다시 시켜 주세요.");
    } catch (PhonePortalConnections.Refused refused) {
      return Result.of(Status.FAILED, refusal(refused.getMessage(), noteRefusal(userId, refused)));
    } finally {
      running.remove(userId, task);
    }
  }

  static final String PLAY_STORE = "com.android.vending";
  static final String CODI_APP = "kr.co.feel2real.codi";

  /** 일을 마치면 코디 화면으로 돌아가 결과를 보여 준다(원장 실사용 2026-12-14). 돌아가지 못해도 결과는 그대로 준다. */
  private void rememberApp(long userId, String from) {
    if (from != null && !from.isBlank() && !CODI_APP.equals(from)) lastApp.put(userId, new LastApp(from, clock.instant()));
  }

  private void returnToCodi(long userId, String from) {
    rememberApp(userId, from);
    try {
      links.call(userId, PortalProtocol.launch(CODI_APP));
    } catch (RuntimeException back) {
      log.debug("phone return to codi failed type={}", back.getClass().getSimpleName());
    }
  }
  /** 최근(LAST_APP_WINDOW 안)에 코디가 일하던 앱. 없으면 null. */
  private String recentApp(long userId) {
    var last = lastApp.get(userId);
    return last != null && last.at().plus(LAST_APP_WINDOW).isAfter(clock.instant()) ? last.packageName() : null;
  }

  /** Play 상세 화면이 뜨기를 기다리는 횟수(한 번에 settle-ms, 운영 약 0.7초 + 왕복). */
  static final int PAGE_POLLS = 30;
  static final int INSTALL_POLLS = 200;
  static final int INVITE_POLLS = 40;
  /** 다른 앱이 이만큼 계속 앞에 있으면 비서 앱을 직접 연다. */
  static final int FOREIGN_POLLS = 6;
  /** 기본 비서 고르기 같은 시스템 화면: 뒤로(=취소)만 눌러 사용자의 지금 설정을 그대로 둔다. */
  static final Set<String> SYSTEM_SCREENS = Set.of("com.android.settings", "com.android.permissioncontroller",
      "com.google.android.permissioncontroller", "com.samsung.android.app.settings");
  private static final java.util.regex.Pattern LOGIN_SCREEN = java.util.regex.Pattern.compile(
      "(?i)로\\s*계속하기|로\\s*로그인|continue\\s+with|sign\\s*in|log\\s*in|로그인|가입");

  private interface Work {
    Result run(Task task, String runId);
  }

  /**
   * 정해진 순서 작업(비서 설치·초대 전달)도 대화 작업과 같은 자리(사용자당 하나)·배경 실행·멈추기·멈춘 작업 넘겨받기를 쓴다.
   * 부른 쪽(사이드 메뉴의 배경 스레드)은 끝까지 기다린다. 다른 작업이 돌고 있으면 바로 BUSY.
   */
  private Result exclusive(long userId, String goal, Work work) {
    var stop = blocked(userId, goal);
    if (stop != null) return stop;
    var task = acquire(userId, goal, null, null);
    if (task == null) return busy(userId);
    task.work = work;
    try {
      workers.execute(() -> finish(userId, task));
    } catch (java.util.concurrent.RejectedExecutionException closing) {
      running.remove(userId, task);
      return Result.of(Status.FAILED, "휴대폰 작업을 시작하지 못했어요. 잠시 뒤 다시 눌러 주세요.");
    }
    return await(task, null);
  }

  /** 정해진 순서 작업 실행: 끊김·거절은 짧은 안내로. */
  private Result fixed(long userId, Task task) {
    String runId = UUID.randomUUID().toString();
    try {
      return task.work.run(task, runId);
    } catch (PhonePortalConnections.Offline offline) {
      log(userId, runId, 0, "loop", "offline");
      return Result.of(Status.OFFLINE, "휴대폰 연결이 끊어졌어요. 휴대폰의 「코디 도우미」가 켜져 있는지 확인해 주세요.");
    } catch (PhonePortalConnections.Refused refused) {
      log(userId, runId, 0, "loop", "refused");
      return Result.of(Status.FAILED, refusal(refused.getMessage(), noteRefusal(userId, refused)));
    }
  }

  /** 정해진 순서 작업의 한 걸음: 멈췄으면 true, 아니면 진행 표시를 남긴다(멈춘 작업으로 잘못 넘겨받히지 않게). */
  private boolean stepped(Task task, int poll, String what) {
    if (task.cancelled) return true;
    task.progress = clock.instant();
    task.step = poll;
    task.last = what;
    return false;
  }

  private Result cancelled(long userId, String runId, int poll, Deque<Shot> shots) {
    log(userId, runId, poll, "loop", "cancelled");
    return result(Status.CANCELLED, "진행 중이던 휴대폰 작업을 멈췄어요.", null, shots, poll - 1);
  }

  @Override
  public Result installApp(long userId, String pkg, String appName) {
    if (pkg == null || pkg.isBlank() || appName == null || appName.isBlank())
      return Result.of(Status.FAILED, "설치할 앱을 알 수 없어요.");
    return exclusive(userId, appName + " 설치", (task, runId) -> installSteps(userId, task, runId, pkg, appName));
  }

  private Result installSteps(long userId, Task task, String runId, String pkg, String appName) {
    var shots = new ArrayDeque<Shot>();
    boolean tapped = false;
    for (int poll = 1; poll <= INSTALL_POLLS; poll++) {
      if (stepped(task, poll, tapped ? "설치 진행 확인" : "Play 상세 화면 기다림")) return cancelled(userId, runId, poll, shots);
      if ((poll == 1 || tapped) && installed(userId, pkg)) {
        links.call(userId, PortalProtocol.launch(CODI_APP));
        log(userId, runId, poll, "install", tapped ? "installed" : "already");
        return result(Status.DONE, "「" + appName + "」 설치를 마쳤어요.", null, shots, poll);
      }
      var screen = PhoneScreen.parse(links.call(userId, PortalProtocol.state()));
      boolean play = PLAY_STORE.equals(screen.packageName());
      if (play && stopForPerson(screen)) {
        capture(userId, runId, screen, shots);
        log(userId, runId, poll, "install", "human_input");
        return result(Status.HUMAN_INPUT, "가격·계정 고르기 화면이라 멈췄어요. 이 화면은 직접 눌러 주세요.", null, shots, poll);
      }
      if (!tapped) {
        var button = play ? PhoneSafety.installButton(screen, appName) : null;
        if (!play && poll == FOREIGN_POLLS) openStorePage(userId, runId, poll, pkg);
        if (button != null) {
          links.call(userId, PortalProtocol.tap(button.centerX(), button.centerY()));
          tapped = true;
          log(userId, runId, poll, "install_tap", "ok");
        } else if (poll >= PAGE_POLLS) {
          capture(userId, runId, screen, shots);
          log(userId, runId, poll, "install", play ? "no_button" : "no_store");
          return result(Status.TIMEOUT, play ? "「" + appName + "」의 설치 단추를 찾지 못했어요. 「설치」를 직접 눌러 주세요."
              : "Play 스토어 화면이 열리지 않았어요. 「설치」를 직접 눌러 주세요.", null, shots, poll);
        }
      }
      settle();
    }
    log(userId, runId, INSTALL_POLLS, "install", "timeout");
    return result(Status.TIMEOUT, "설치가 오래 걸려요. 끝나면 코디로 돌아와 주세요.", null, shots, INSTALL_POLLS);
  }

  /** 코디 앱이 Play 상세 화면을 열지 못했을 때(웹에서 누름 등) 휴대폰 손이 그 앱의 Play 상세 주소를 직접 연다. 검색은 하지 않는다. */
  private void openStorePage(long userId, String runId, int poll, String pkg) {
    try {
      links.call(userId, PortalProtocol.deepLink("market://details?id=" + pkg));
      log(userId, runId, poll, "install_open", "ok");
    } catch (PhonePortalConnections.Refused unsupported) {
      if (accessibilityWord(unsupported)) throw unsupported;
      log(userId, runId, poll, "install_open", "failed");
    }
  }

  /** Play 화면에서 사람이 눌러야 하는 단추(가격·구매·계정 고르기)가 보이는가. */
  private static boolean stopForPerson(PhoneScreen screen) {
    return screen.nodes().stream().anyMatch(n -> n.clickable() && PhoneSafety.finalAction(n) && !n.scrollable());
  }

  private boolean installed(long userId, String pkg) {
    for (var app : list(links.call(userId, PortalProtocol.packages())))
      if (pkg.equals(app.path("packageName").asText(""))) return true;
    return false;
  }

  @Override
  public Result deliverInvite(long userId, String pkg, String appName, String text) {
    if (pkg == null || pkg.isBlank() || text == null || text.isBlank() || text.indexOf('\n') >= 0)
      return Result.of(Status.FAILED, "보낼 지시문이 없어요.");
    String name = appName == null || appName.isBlank() ? "비서" : appName;
    return exclusive(userId, name + " 초대", (task, runId) -> inviteSteps(userId, task, runId, pkg, name, text.strip()));
  }

  private Result inviteSteps(long userId, Task task, String runId, String pkg, String name, String text) {
    var shots = new ArrayDeque<Shot>();
    int foreign = 0, typedAt = 0;
    for (int poll = 1; poll <= INVITE_POLLS; poll++) {
      if (stepped(task, poll, typedAt > 0 ? "지시문 넣음, 보내기 찾는 중" : "「" + name + "」 입력칸 찾는 중"))
        return cancelled(userId, runId, poll, shots);
      var screen = PhoneScreen.parse(links.call(userId, PortalProtocol.state()));
      if (!pkg.equals(screen.packageName())) {
        foreign++;
        if (SYSTEM_SCREENS.contains(screen.packageName())) {
          // 기본 디지털 어시스턴트 고르기 등: 뒤로(취소)만. 사용자의 지금 기본 비서는 그대로 둔다.
          links.call(userId, PortalProtocol.back());
          log(userId, runId, poll, "invite_back", "system");
        } else if (foreign % FOREIGN_POLLS == 0) {
          links.call(userId, PortalProtocol.launch(pkg));
          log(userId, runId, poll, "invite_open", "ok");
        }
        settle();
        continue;
      }
      if (typedAt > 0) {
        var send = screen.nodes().stream().filter(PhoneSafety::sendButton).findFirst().orElse(null);
        // 이름 없는 ↑ 아이콘 전송 단추(실사용 2026-12-20: 챗지피티·피클·제미나이에 붙여넣기만 하고 못 누름): 입력칸 오른쪽 아래 단추.
        if (send == null) send = sendIconNear(screen, chatField(screen));
        if (send != null) {
          links.call(userId, PortalProtocol.tap(send.centerX(), send.centerY()));
          log(userId, runId, poll, "invite_send", "ok");
          settle();
          capture(userId, runId, PhoneScreen.parse(links.call(userId, PortalProtocol.state())), shots);
          links.call(userId, PortalProtocol.launch(CODI_APP));
          return result(Status.DONE, "「" + name + "」에 지시문을 보냈어요.", null, shots, poll);
        }
        if (poll - typedAt >= 3) {
          capture(userId, runId, screen, shots);
          log(userId, runId, poll, "invite_send", "missing");
          return result(Status.HUMAN_INPUT, "「" + name + "」 입력칸에 지시문을 넣어 뒀어요. 보내기만 눌러 주세요.", null, shots, poll);
        }
        settle();
        continue;
      }
      var field = chatField(screen);
      var taskTab = taskModeTab(screen, field);
      if (taskTab != null) {
        // 제미나이 「채팅 | 태스크」: 비서방 링크를 열어 글을 남기려면 브라우저를 쓰는 태스크여야 한다(원장 실사용 2026-12-20).
        links.call(userId, PortalProtocol.tap(taskTab.centerX(), taskTab.centerY()));
        log(userId, runId, poll, "invite_task_mode", "ok");
        settle();
        continue;
      }
      if (field != null) {
        if (!sameStart(field.label(), text)) type(userId, field, text);
        typedAt = poll;
        log(userId, runId, poll, "invite_type", "ok");
        settle();
        continue;
      }
      var close = screen.nodes().stream().filter(PhoneSafety::dismissButton).findFirst().orElse(null);
      if (close != null) {
        links.call(userId, PortalProtocol.tap(close.centerX(), close.centerY()));
        log(userId, runId, poll, "invite_dismiss", "ok");
        settle();
        continue;
      }
      if (screen.nodes().stream().anyMatch(n -> PhoneSafety.passwordField(n) || PhoneSafety.loginField(n)
          || n.clickable() && LOGIN_SCREEN.matcher(n.label()).find())) {
        capture(userId, runId, screen, shots);
        log(userId, runId, poll, "invite", "login");
        return result(Status.HUMAN_INPUT, "「" + name + "」 로그인 화면이에요. 로그인은 직접 해 주시고, 끝나면 코디에서 [다시 보내기]를 눌러 주세요.",
            null, shots, poll);
      }
      settle();
    }
    log(userId, runId, INVITE_POLLS, "invite", "timeout");
    return result(Status.TIMEOUT, "「" + name + "」 입력칸을 찾지 못했어요. 지시문은 복사돼 있어요. 입력칸을 길게 눌러 붙여넣기 해 주세요.", null, shots,
        INVITE_POLLS);
  }

  private static final java.util.regex.Pattern TASK_TAB = java.util.regex.Pattern.compile("(?i)^\\s*(태스크|task)\\s*$");
  private static final java.util.regex.Pattern TASK_FIELD = java.util.regex.Pattern.compile("(?i)태스크|task");

  /**
   * 입력칸 위에 「채팅 | 태스크」 고르기가 있고 아직 채팅 칸이면 누를 「태스크」 단추(제미나이). 입력칸 안내가 이미 「태스크를 설명…」이거나
   * 고르기가 없으면 null. 이미 글을 넣은 칸(안내가 아닌 글)도 그대로 둔다.
   */
  static PhoneScreen.Node taskModeTab(PhoneScreen screen, PhoneScreen.Node field) {
    if (screen == null || field == null) return null;
    if (TASK_FIELD.matcher(field.label() + " " + field.hint()).find()) return null;
    return screen.nodes().stream()
        .filter(n -> n.clickable() && !n.editable() && TASK_TAB.matcher(n.label()).matches() && n.bottom() <= field.top() + 10)
        .findFirst().orElse(null);
  }

  /** 전송이 아닌 입력줄 단추(마이크·첨부·사진·멈춤·메뉴 등). */
  private static final java.util.regex.Pattern NOT_SEND_ICON = java.util.regex.Pattern.compile(
      "(?i)코디|codi|마이크|음성|말하기|첨부|추가|사진|카메라|파일|이미지|중지|멈춤|정지|더보기|옵션|메뉴|도구|모드|키보드|이모|"
          + "\\b(mic|voice|attach|add|plus|camera|photo|image|file|stop|more|menu|option|tool|mode|emoji|keyboard)");

  /**
   * 글자 이름이 없는 전송 아이콘: 입력칸과 같은 입력 상자(칸 위쪽 ~ 칸 아래 300px) 안, 칸 가운데보다 오른쪽에 있는 누르는 단추 중
   * 가장 오른쪽 것(입력칸 오른쪽 끝을 48px 넘거나 화면 끝에 붙은 떠 있는 동그라미는 빼기). 마이크·첨부·멈춤처럼 이름이 있는 단추와 결제·구독 단추는 고르지 않는다. 없으면 null.
   */
  static PhoneScreen.Node sendIconNear(PhoneScreen screen, PhoneScreen.Node field) {
    if (screen == null || field == null) return null;
    int middle = (field.left() + field.right()) / 2;
    return screen.nodes().stream()
        .filter(n -> n.clickable() && !n.editable() && n != field)
        .filter(n -> n.centerY() >= field.top() && n.centerY() <= field.bottom() + 300 && n.centerX() > middle
            && n.right() <= field.right() + 48 && (screen.width() <= 0 || n.right() < screen.width() - 20)) // 입력 상자 밖(화면 끝에 떠 있는 코디·다른 앱 동그라미)은 빼기
        .filter(n -> n.label().isBlank()) // 글자 이름이 있는 단추(삭제·확인·취소 등)는 전송으로 보지 않는다
        .filter(n -> !NOT_SEND_ICON.matcher(n.label() + " " + n.hint() + " " + n.resourceId()).find())
        .filter(n -> !PhoneSafety.neverDuringInvite(n))
        .max(java.util.Comparator.comparingInt(PhoneScreen.Node::centerX).thenComparingInt(PhoneScreen.Node::centerY))
        .orElse(null);
  }

  /** 지시문을 넣을 대화 입력칸: 글을 넣을 수 있고, 비밀번호·로그인 아이디 칸이 아닌 첫 칸. */
  static PhoneScreen.Node chatField(PhoneScreen screen) {
    return screen.nodes().stream()
        .filter(n -> n.editable() && !PhoneSafety.passwordField(n) && !PhoneSafety.loginField(n))
        .findFirst().orElse(null);
  }

  /** 공유로 이미 채워진 칸인가(앞 20자가 같으면 다시 넣지 않는다). */
  private static boolean sameStart(String label, String text) {
    String have = label == null ? "" : label.replaceAll("\\s+", "");
    String want = text.replaceAll("\\s+", "");
    return !want.isEmpty() && have.startsWith(want.substring(0, Math.min(20, want.length())));
  }

  /**
   * 예약으로 저절로 도는 작업인가(원장 승인 2026-12-18 [제한]): 비서 방문·카페 답글. 아무도 화면을 보지 않으므로
   * 원장님께 묻기·원장님 차례 기다리기·화면 위 승인을 기다리지 않고 바로 멈춰 결과 카드만 남긴다(Hermes 무인 실행 기본 거부에서 배움).
   */
  static boolean unattended(String origin) {
    return origin != null && (origin.startsWith("assistant-visit:") || origin.equals("cafe-reply"));
  }

  private Result unattendedStop(long userId, String runId, int step, String what, Deque<Shot> shots) {
    log(userId, runId, step, "unattended", "stopped");
    return result(Status.HUMAN_INPUT, "예약 작업이라 기다리지 않고 멈췄어요: 「" + clip(what, 60) + "」은(는) 원장님이 해 주셔야 해요."
        + " 휴대폰을 보실 때 「이어서 해」라고 말씀해 주시면 그 화면부터 이어서 할게요.", null, shots, step);
  }

  private Result pause(long userId, Task task, String runId, int step, String kind, PhoneScreen.Node node, String value,
      PhoneScreen screen, Deque<Shot> shots) {
    String id = UUID.randomUUID().toString();
    pending.put(id, new Pending(id, userId, runId, kind, node, value, clock.instant().plus(APPROVAL_WINDOW),
        screen.packageName() == null ? "" : screen.packageName(), task.goal, task.academy, task.origin, task.late));
    capture(userId, runId, screen, shots);
    log(userId, runId, step, "pause_" + kind, "awaiting_approval");
    // 카드에는 실제로 눌리는 요소의 글(줄 안 다른 단추 글은 뺀 것)을 보인다.
    String shown = node.actionText().isEmpty() ? node.label() : node.actionText();
    String what = shown.isEmpty() ? "이 버튼" : "「" + clip(shown, 40) + "」";
    String summary = "type".equals(kind) ? what + " 칸에 입력할까요? 사람 확인이 필요해요." : what + " 누를까요? 사람 확인이 필요해요.";
    return result(Status.NEEDS_APPROVAL, summary, id, shots, step);
  }

  static final String WRAP_GOAL = "[읽기 정리] 휴대폰을 더 움직이지 않습니다. 원래 목표: %s\n"
      + "관찰에 있는 「읽은 글」만으로 바로 phone_done(result)를 부르고, result에 사용자가 원한 핵심을 짧게 정리합니다(첫 줄 「부분 완료」).";

  /**
   * 멈춘 작업(원장이 멈춤·같은 화면 되풀이)이 읽은 글이 있으면 두뇌에게 한 번만 그 글로 정리하게 해 결과에 붙인다
   * (원장 실사용 2026-12-16: 블로그 읽기를 멈추게 한 뒤 정리를 시키니 「중간 결과를 확인할 수 없다」로 실패).
   */
  private Result wrapUp(long userId, Task task, Status status, String head, Deque<Shot> shots, int steps) {
    String read = task.read.text();
    if (read.isEmpty()) return result(status, head, null, shots, steps);
    String summary = null;
    try {
      var move = brain.next(WRAP_GOAL.formatted(task.goal), "읽은 글:\n" + read, null, task.eye);
      if (move != null) task.spend.add(move.spend());
      if (move != null && "phone_done".equals(move.tool()) && move.args() != null)
        summary = clip(text(move.args().get("result")), RESULT_LIMIT);
    } catch (RuntimeException failed) {
      log.warn("phone read wrap-up failed type={}", failed.getClass().getSimpleName());
    }
    if (summary == null || summary.isBlank()) summary = "지금까지 읽은 글(앞부분):\n" + clip(read, 800);
    log(userId, "wrap", steps, "loop", "read_wrap_up");
    return result(status, head + "\n" + summary, null, shots, steps);
  }

  private Result result(Status status, String summary, String pendingId, Deque<Shot> shots, int steps) {
    var images = new ArrayList<byte[]>();
    var ids = new ArrayList<String>();
    for (var shot : shots) {
      images.add(shot.jpeg());
      ids.add(shot.id());
    }
    return new Result(status, summary, pendingId, images, ids, Math.max(0, steps));
  }

  /** 가린 화면 사진 한 장을 찍어 보관하고 최근 3장 목록에 넣는다. 화면을 찍을 수 없는 앱이면 건너뛴다. */
  private Shot capture(long userId, String runId, PhoneScreen screen, Deque<Shot> shots) {
    try {
      var png = links.call(userId, PortalProtocol.screenshot());
      byte[] jpeg = PhoneScreenshots.masked(png.asText(""), screen.width(), screen.height(), screen.passwordRects());
      if (jpeg == null) return null;
      var shot = new Shot(jpeg, screenshots.keep(userId, runId, jpeg));
      shots.addLast(shot);
      while (shots.size() > MAX_SCREENSHOTS) shots.removeFirst();
      return shot;
    } catch (PhonePortalConnections.Refused unavailable) {
      return null;
    }
  }

  /**
   * 입력칸을 누르고 글을 넣는다. 누른 직후 입력칸이 아직 선택(포커스)되지 않으면 휴대폰이 「no_focused_input」으로 거절하므로
   * 잠깐 기다렸다가 한 번 더 넣는다(2026-12-17 실사용: 카톡 카나나·톡톡박사 방에서 첫 입력이 되풀이해 실패).
   */
  private void type(long userId, PhoneScreen.Node node, String value) {
    links.call(userId, PortalProtocol.tap(node.centerX(), node.centerY()));
    var input = PortalProtocol.input(value == null ? "" : value);
    try {
      links.call(userId, input);
    } catch (PhonePortalConnections.Refused refused) {
      if (!phoneHiccup(refused)) throw refused;
      sleep(Math.max(settleMs, 600));
      links.call(userId, input);
    }
  }

  /** 길게 누르기·끌어 옮기기 시간(ms). 홈 화면 런처가 아이콘을 들어 올리고 놓을 자리를 받는 시간. */
  static final int LONG_PRESS_MS = 1000;
  static final int DRAG_HOLD_MS = 900;
  static final int DRAG_MOVE_MS = 700;
  static final int DROP_HOLD_MS = 400;
  /** 화면 끝에 놓을 때 머무는 시간: 런처가 옆 페이지로 넘길 때까지. */
  static final int EDGE_HOLD_MS = 1500;
  static final String DRAG_UNSUPPORTED = "휴대폰의 코디 앱이 아직 아이콘 끌어 옮기기를 몰라요(옛 버전)."
      + " 코디 앱을 최신 버전으로 업데이트한 뒤 다시 말씀해 주세요.";

  /** 놓을 자리에서 머무는 시간: 화면 왼쪽·오른쪽 끝(너비 4%)이면 옆 페이지로 넘어가게 길게, 아니면 짧게. */
  static int dropHoldMs(int x, int width) {
    if (width <= 0) return DROP_HOLD_MS;
    return x < width * 4 / 100 || x >= width * 96 / 100 ? EDGE_HOLD_MS : DROP_HOLD_MS;
  }

  /**
   * 누를 곳: 번호가 1 이상이면 그 항목 가운데(없는 번호면 null), 0 이하면 사진 위치(0~1000 비율, 화면 크기를 알아야 함).
   */
  static int[] target(PhoneScreen screen, Object node, Object x, Object y) {
    int n = number(node);
    if (n >= 1) {
      var picked = screen.node(n);
      return picked == null ? null : new int[] {picked.centerX(), picked.centerY()};
    }
    if (screen.width() <= 0 || screen.height() <= 0) return null;
    return spot(screen, x, y);
  }

  /** 휴대폰(옛 코디 앱·옛 도우미)이 모르는 명령이라 거절했는가. */
  static boolean unknownCommand(PhonePortalConnections.Refused refused) {
    String m = refused.getMessage();
    return m != null && m.toLowerCase(Locale.ROOT).contains("unknown");
  }

  /** 길게 누르기. 옛 휴대폰이 long_press를 모르면 같은 자리를 오래 미는 swipe로 대신한다(같은 손가락 동작). */
  private void longPress(long userId, int[] at) {
    try {
      links.call(userId, PortalProtocol.longPress(at[0], at[1], LONG_PRESS_MS));
    } catch (PhonePortalConnections.Refused refused) {
      if (!unknownCommand(refused)) throw refused;
      links.call(userId, PortalProtocol.swipe(at[0], at[1], at[0], at[1], LONG_PRESS_MS));
    }
  }

  private void scroll(long userId, PhoneScreen screen, String dir) {
    links.call(userId, scrollCommand(screen, dir));
  }

  private static PortalProtocol.Command scrollCommand(PhoneScreen screen, String dir) {
    int w = Math.max(screen.width(), 1), h = Math.max(screen.height(), 1);
    int cx = w / 2, cy = h / 2;
    return switch (dir == null ? "" : dir.strip().toLowerCase(Locale.ROOT)) {
      case "up", "위" -> PortalProtocol.swipe(cx, h * 3 / 10, cx, h * 7 / 10, 300);
      case "left", "왼쪽" -> PortalProtocol.swipe(w * 3 / 10, cy, w * 8 / 10, cy, 300);
      case "right", "오른쪽" -> PortalProtocol.swipe(w * 8 / 10, cy, w * 2 / 10, cy, 300);
      default -> PortalProtocol.swipe(cx, h * 7 / 10, cx, h * 3 / 10, 300);
    };
  }

  private static List<JsonNode> list(JsonNode packages) {
    var apps = new ArrayList<JsonNode>();
    if (packages != null && packages.isArray()) packages.forEach(apps::add);
    return apps;
  }

  /**
   * 앱 이름(사용자가 부르는 이름)으로 설치된 앱 패키지를 찾는다: 패키지 이름 그대로 → 이름이 같은 것 → 이름에 들어 있는 것 → 패키지 이름 일부.
   * 패키지 이름을 그대로 주면(예: 휴대폰 비서) 이름이 비슷한 다른 앱으로 가지 않는다.
   */
  static String packageFor(List<JsonNode> apps, String name) {
    String wanted = appName(name);
    if (wanted.isEmpty()) return null;
    for (var app : apps)
      if (app.path("packageName").asText("").toLowerCase(Locale.ROOT).equals(wanted)) return app.path("packageName").asText(null);
    for (var app : apps)
      if (app.path("label").asText("").strip().equalsIgnoreCase(name.strip())) return app.path("packageName").asText(null);
    for (var app : apps)
      if (appName(app.path("label").asText("")).equals(wanted)) return app.path("packageName").asText(null);
    for (var app : apps) {
      String label = appName(app.path("label").asText(""));
      if (!label.isEmpty() && (label.contains(wanted) || wanted.contains(label))) return app.path("packageName").asText(null);
    }
    for (var app : apps)
      if (app.path("packageName").asText("").toLowerCase(Locale.ROOT).contains(wanted)) return app.path("packageName").asText(null);
    return null;
  }

  /** 두뇌에 주는 관찰 자료: 지금 화면(앱 이름 포함) + 몇 번째 걸음인지 + 지금까지 한 동작(최근 RECENT_ACTIONS개). */
  static String observation(PhoneScreen screen, Deque<String> recent, int step, int maxSteps) {
    return observation(screen, null, recent, new ArrayDeque<>(), null, step, maxSteps);
  }

  /**
   * 관찰 자료 + 걸음 사이 맥락: plan(모델이 지난 걸음에 적은 계획), history(지난 걸음들의 화면), long_text(트리에서 잘린 긴 글 전체,
   * full = 같은 화면을 READ_TEXT로 읽은 것). 다른 AI 비서 앱의 긴 답을 끝까지 읽게 한다.
   */
  static String observation(PhoneScreen screen, PhoneScreen full, Deque<String> recent, Deque<String> screens, String plan,
      int step, int maxSteps) {
    return observation(screen, full, recent, screens, plan, step, maxSteps, null);
  }

  /** numbers: 목표 번호를 화면 글과 맞춰 본 한 줄({@link PhoneNumbers#check}). 없으면 null. */
  static String observation(PhoneScreen screen, PhoneScreen full, Deque<String> recent, Deque<String> screens, String plan,
      int step, int maxSteps, String numbers) {
    return observation(screen, full, recent, screens, plan, step, maxSteps, numbers, Map.of());
  }

  /** notes: 이번 작업에서 두뇌가 적어 둔 메모({@link #note}). 비었으면 싣지 않는다. */
  static String observation(PhoneScreen screen, PhoneScreen full, Deque<String> recent, Deque<String> screens, String plan,
      int step, int maxSteps, String numbers, Map<String, String> notes) {
    var body = new LinkedHashMap<String, Object>(screen.observation());
    if (full != null) {
      var cut = full.nodes().stream().filter(n -> n.label().length() > PhoneScreen.MAX_TEXT && !PhoneSafety.passwordField(n))
          .map(n -> n.n() + ": " + n.label()).toList();
      if (!cut.isEmpty()) body.put("long_text", cut);
    }
    body.put("step", step + "/" + maxSteps);
    if (plan != null) body.put("plan", plan);
    if (!notes.isEmpty()) body.put("notes", notes);
    if (!screens.isEmpty()) body.put("history", List.copyOf(screens));
    if (!recent.isEmpty()) body.put("recent", List.copyOf(recent));
    if (numbers != null) body.put("number_check", numbers);
    return PortalProtocol.JSON.writeValueAsString(body);
  }

  /** 엔터를 눌러도 되는 화면인가: 메신저(엔터 = 보내기일 수 있음)는 아니다. */
  static boolean enterAllowed(PhoneScreen screen) {
    return screen == null || !PhoneAiChannels.messenger(screen.packageName());
  }

  /** 같은 화면에서 같은 동작을 이만큼 고르면 그 동작을 하지 않고 다른 길을 찾게 한다. */
  static final int SAME_MOVE_LIMIT = 3;

  /** 되풀이를 세는 동작(기다리기·묻기·끝내기·기억하기·뒤로 가기는 세지 않음). */
  static boolean repeatable(String tool) {
    return switch (tool) {
      case "phone_tap", "phone_type", "phone_scroll", "phone_open_app", "phone_open_link", "phone_tap_spot",
          "phone_type_spot", "phone_open_panel", "phone_long_press", "phone_drag", "phone_enter" -> true;
      default -> false;
    };
  }

  /** 같은 화면에서 같은 동작을 되풀이할 때 기억에 남기는 막힘 메모. */
  static String stuckNote(String tool, int times) {
    return "막힘: 같은 화면에서 같은 동작(" + tool + ")을 " + times + "번째 고름. 이번에는 하지 않았음. 다른 길을 고를 것"
        + "(검색했으면 결과 목록의 항목 누르기, 목록이면 글을 읽으며 phone_scroll, 아니면 뒤로 가서 다른 메뉴·검색)";
  }

  /** 원장이 보내라고 지시한 일이면 두뇌에게 그 사실을 목표 끝에 덧붙인다(한 번 쓰면 빠짐). */
  static String brainGoal(String goal, boolean toldToSend) {
    if (!toldToSend) return goal;
    return goal + "\n(서버 확인: 원장님이 이 일의 보내기를 지시했음. 보낼 글을 넣은 뒤 보내기 단추 한 번은 묻지 말고 phone_tap"
        + "(번호 없는 AI 앱 화면이면 phone_tap_spot)으로 누를 것. 결제·송금·비밀번호·인증번호는 그대로 원장님 차례)";
  }

  private static final java.util.regex.Pattern SEND_ASK = java.util.regex.Pattern.compile("(전송|보내기|발송|보낼까|보내도)");
  private static final java.util.regex.Pattern WHO_WHAT = java.util.regex.Pattern.compile("누구|어느|어떤|무슨|뭐라고|무엇|내용|번호");

  /** 「전송 누를까요?」처럼 보내기 단추를 눌러도 되는지만 묻는 질문인가(누구에게·무슨 말로를 묻는 질문은 아니다). */
  static boolean asksToPressSend(String question) {
    return question != null && SEND_ASK.matcher(question).find() && !WHO_WHAT.matcher(question).find();
  }

  /** sms:·smsto: 주소의 body 글(URL 디코딩). 문자 주소가 아니거나 글이 없으면 null. */
  static String smsBody(String link) {
    if (link == null) return null;
    String lower = link.toLowerCase(Locale.ROOT);
    if (!lower.startsWith("sms:") && !lower.startsWith("smsto:")) return null;
    int q = link.indexOf('?');
    if (q < 0) return null;
    for (String part : link.substring(q + 1).split("&")) {
      if (!part.toLowerCase(Locale.ROOT).startsWith("body=")) continue;
      try {
        String body = java.net.URLDecoder.decode(part.substring(5), java.nio.charset.StandardCharsets.UTF_8);
        return body.isBlank() ? null : body;
      } catch (IllegalArgumentException broken) {
        return null;
      }
    }
    return null;
  }

  static final int RECENT_ACTIONS = 16;
  /** history에 두는 지난 화면 수·plan 글 상한. */
  static final int HISTORY_SCREENS = 8;
  static final int PLAN_LIMIT = 600;
  /** 메모 수·메모 하나의 글 상한. */
  static final int NOTES_MAX = 6;
  static final int NOTE_LIMIT = 2_000;

  /**
   * 한 앱에서 읽은 글을 다른 앱에 그대로 옮기려고 적어 두는 메모(공개 프로젝트 mobile-use의 메모 도구에서 배운 방식, 코드는 새로 씀).
   * 같은 이름이면 바꾼다. 작업이 끝나면 사라진다. 돌려주는 글은 recent에 남길 한 줄이다.
   */
  static String note(Map<String, String> notes, String name, String text) {
    String key = name.strip();
    if (key.length() > 40) return "메모 이름이 길어 적지 않았음. 40자 안의 짧은 이름으로 다시 적을 것";
    if (key.isEmpty() || text.isBlank()) return "메모 이름이나 내용이 비어 있어 적지 않았음";
    if (!notes.containsKey(key) && notes.size() >= NOTES_MAX)
      return "메모가 " + NOTES_MAX + "개라 더 적지 못했음. 있는 이름에 합쳐 다시 적을 것";
    notes.put(key, clip(text, NOTE_LIMIT));
    return text.length() > NOTE_LIMIT ? "메모했음: " + key + " (길어서 " + NOTE_LIMIT + "자까지만. 나머지는 다른 이름으로 적을 것)" : "메모했음: " + key;
  }
  /** 동작 뒤 화면이 멈췄다고 보는 시간(연속 두 번 읽어 같으면)·기다림 상한. 답을 기다릴 때는 ANSWER_STABLE_MS·ANSWER_LIMIT_MS. */
  static final long SETTLE_STABLE_MS = 300;
  static final long SETTLE_LIMIT_MS = 4_000;

  private void remember(Deque<String> recent, String line) {
    addLimited(recent, line, RECENT_ACTIONS);
  }

  private static void addLimited(Deque<String> lines, String line, int limit) {
    lines.addLast(line);
    while (lines.size() > limit) lines.removeFirst();
  }

  /** 지금 화면 사진(가린 JPEG, base64). 보관하지 않는다. 화면 캡처를 막는 앱이면 null. */
  private String peek(long userId, PhoneScreen screen) {
    try {
      var png = links.call(userId, PortalProtocol.screenshot());
      byte[] jpeg = PhoneScreenshots.masked(png.asText(""), screen.width(), screen.height(), screen.passwordRects());
      return jpeg == null ? null : Base64.getEncoder().encodeToString(jpeg);
    } catch (PhonePortalConnections.Refused unavailable) {
      if (accessibilityWord(unavailable)) throw unavailable;
      return null;
    }
  }

  /**
   * 고정 시간 대신 화면이 멈출 때까지 기다린다: stableMs 간격으로 읽어 화면 글(앱·긴 글 포함)이 연속 두 번 같으면 끝, limitMs가 상한.
   * 답이 흘러나오는 채팅 앱은 다 나온 뒤에 읽게 된다. 시험(settle-ms 0)은 기다리지 않는다.
   */
  private void settleScreen(long userId, Task task, long stableMs, long limitMs) {
    if (settleMs <= 0) return;
    long start = System.nanoTime();
    String previous = null;
    while (!task.cancelled) {
      sleep(stableMs);
      task.progress = clock.instant();
      String now = signature(PhoneScreen.parse(links.call(userId, PortalProtocol.state()), PhoneScreen.READ_TEXT));
      if (now.equals(previous) || ms(start) >= limitMs) return;
      previous = now;
    }
  }

  /** 화면이 바뀌었는지 비교하는 값: 앞에 뜬 앱 + 사람이 읽는 화면 글 전체. */
  static String signature(PhoneScreen screen) {
    return screen.packageName() + "\n" + String.join("\n", screen.readable());
  }

  private static String describe(PhoneScreen.Node node) {
    return node.n() + (node.label().isEmpty() ? "" : " " + clip(PhoneSafety.passwordField(node) ? "(비밀번호 칸)" : node.label(), 30));
  }

  /**
   * 거절 이유를 사람 말로. off: 도우미에 방금 다시 물어 접근성이 꺼짐·멈춤으로 확인됨(또는 옛 도우미라 거절 글을 믿음).
   * 접근성 낱말 거절인데 off=false면 권한은 켜져 있고 화면을 잠깐 읽지 못한 것이다(꺼졌다고 말하지 않는다).
   */
  private static String refusal(String message, boolean off) {
    String text = message == null ? "" : message;
    if (SHARE_PAUSED.equals(text))
      return "사용자가 코디 손 화면 공유를 멈췄어요. 휴대폰 알림의 [다시 공유]를 누르면 이어서 할 수 있어요. 알림이 안 보이면 휴대폰 설정에서 코디 알림을 켜 주세요.";
    if (off)
      return "휴대폰의 「코디 도우미」 화면 조작 권한(접근성)이 지금 꺼져 있어요(방금 휴대폰에 다시 확인함). 화면에 뜬 카드의 [켜기]를 누르고"
          + " 「코디 도우미」를 「사용 중」으로 켜 주세요. 켜지면 하던 일을 바로 이어 가요.";
    if (text.contains("Accessibility"))
      return "휴대폰이 화면을 잠깐 읽지 못했어요. 화면 조작 권한(접근성)은 켜져 있어요(방금 휴대폰에 다시 확인함). 다시 말씀해 주시면 이어서 할게요.";
    if (text.contains("phone_no_answer"))
      return "휴대폰의 「코디 도우미」가 연결돼 있지만 답이 늦어요(시간 초과). 휴대폰 화면을 켜고 다시 말씀해 주세요.";
    return "휴대폰이 이 동작을 받지 못했어요. 다시 말씀해 주세요.";
  }

  /** 번호를 매길 단추·입력칸이 하나도 없는 AI 비서 앱 화면인가(화면 크기를 알아야 한다). */
  static boolean blindAiScreen(PhoneScreen screen) {
    if (screen == null || screen.width() <= 0 || screen.height() <= 0 || PhoneAiChannels.aiApp(screen) == null) return false;
    if (screen.nodes().stream().anyMatch(PhoneScreen.Node::editable)) return false;
    // 아래 메뉴 단추 몇 개만 글로 주고 입력칸·답은 사진에만 있는 앱(이음큐브, 2026-12-19: 사진 위치 누르기가 거절돼 길게 누르기만 25걸음)도 넣는다.
    // 단, 눌러지는 것이 화면 맨 아래 메뉴줄에만 있을 때(위쪽에 단추가 글로 오면 번호로 누른다).
    int tabBar = (int) (screen.height() * 0.85);
    return screen.nodes().stream().noneMatch(PhoneScreen.Node::clickable)
        || (screen.nodes().stream().filter(PhoneScreen.Node::clickable).allMatch(n -> n.top() >= tabBar)
            && pictureOnly(screen.nodes().stream().map(PhoneScreen.Node::label).toList()));
  }

  /** 사진 위치(왼쪽 위 0, 오른쪽 아래 1000 비율)를 화면 점으로. 범위 밖이거나 숫자가 아니면 null. */
  static int[] spot(PhoneScreen screen, Object x, Object y) {
    int px = number(x), py = number(y);
    if (px < 0 || py < 0 || px > 1000 || py > 1000) return null;
    return new int[] {Math.min(screen.width() - 1, px * screen.width() / 1000),
        Math.min(screen.height() - 1, py * screen.height() / 1000)};
  }

  private static int number(Object value) {
    if (value instanceof Number number) return number.intValue();
    try {
      return value == null ? -1 : Integer.parseInt(value.toString().strip());
    } catch (NumberFormatException wrong) {
      return -1;
    }
  }

  private static String text(Object value) {
    return value == null ? "" : value.toString();
  }

  private static String clip(String text, int limit) {
    String flat = text == null ? "" : text.strip();
    return flat.length() > limit ? flat.substring(0, limit) : flat;
  }

  private void settle() {
    if (settleMs <= 0) return;
    sleep(settleMs);
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  /** 학습 기록 한 걸음(원장 승인 2026-12-19). 전화번호·메일은 가린다. 실패해도 작업은 계속한다. */
  private void train(long userId, String runId, int step, String goal, String observation, String tool,
      Map<String, Object> args, String eye) {
    try {
      store.recordTrainStep(userId, runId, step, trainText(goal), trainText(observation), clip(tool, 40),
          trainText(PortalProtocol.JSON.writeValueAsString(args)), eye, clock.instant());
    } catch (Exception failed) {
      log.debug("phone train step failed type={}", failed.getClass().getSimpleName());
    }
  }

  private static final java.util.regex.Pattern TRAIN_EMAIL = java.util.regex.Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.]+");
  private static final java.util.regex.Pattern TRAIN_NUMBER =
      java.util.regex.Pattern.compile("\\d{2,4}[- .]?\\d{3,4}[- .]?\\d{4}|\\d{8,}");

  /** 학습 기록에 남길 글: 전화번호·계좌번호처럼 긴 숫자와 메일 주소를 가린다. */
  static String trainText(String text) {
    if (text == null) return "";
    return TRAIN_NUMBER.matcher(TRAIN_EMAIL.matcher(text).replaceAll("[메일]")).replaceAll("[번호]");
  }

  private void log(long userId, String runId, int step, String action, String outcome) {
    try {
      store.logEvent(userId, runId, step, action, outcome, clock.instant());
    } catch (RuntimeException failed) {
      log.debug("phone portal event log failed type={}", failed.getClass().getSimpleName());
    }
  }

  @EachServer
  @Scheduled(fixedDelay = 60_000)
  void expire() {
    var now = clock.instant();
    pending.values().removeIf(p -> !p.expires().isAfter(now));
    directScreens.values().removeIf(p -> !p.expires().isAfter(now));
  }
}
