package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalAccess;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 사이드 메뉴 「권장 비서」(원장 지시 2026-12-12): 비서방 아래에 권장 비서 목록과 그 사용자의 상태를 보여 주고,
 * 설치 안 된 비서는 한 번 눌러 설치까지 이어 간다.
 *
 * <ul>
 *   <li>상태: 서버는 「활동 중」(ACTIVE — 그 비서가 사용자 비서방에 글을 썼거나 비서 링크가 쓰였음)만 안다.
 *       「설치됨」은 휴대폰만 알므로 코디 앱이 화면에서 덧붙인다.</li>
 *   <li>설치: 코디 앱이 그 앱의 Play 상세 화면을 연다. 코디 도우미(내 폰 연결)가 지금 연결돼 있으면 모델 없이 정해진 순서
 *       ({@link PhoneTaskRunner#installApp})로 그 앱 이름 아래 무료 「설치」 하나만 누르고(광고 줄의 설치는 누르지 않음),
 *       설치가 끝나면 코디로 돌아온다. 가격 단추·계정 고르기 화면에서는 멈춘다. 연결이 없으면 사용자가 「설치」 한 번만 누른다.
 *       (2026-12-12 폴드6: 이전에는 모델이 Play를 직접 열어 패키지 이름으로 검색했고, 광고가 위에 뜬 검색 화면에서 승인 대기로
 *       멈춘 결과가 서버 기록에만 남았다.)</li>
 *   <li>초대 전달: 사용자가 초대를 누르면, 코디 도우미가 연결돼 있을 때 그 앱의 처음 안내·구독 권유를 닫기만 눌러 넘기고 입력칸에
 *       지시문을 넣어 보내기까지 누른다({@link PhoneTaskRunner#deliverInvite}).</li>
 *   <li>진행 표시(원장 지시 2026-12-13, 코디 첫 화면 비서 목록): 코디 도우미가 뒤에서 하는 설치·초대의 지금 단계와 결과 한 줄을
 *       사용자·비서별로 메모리에 잠깐({@link #PROGRESS_TTL}) 두고 목록({@link #mine})에 실어 보낸다. 화면이 그 줄을 대화 화면에 보인다.
 *       (전에는 결과가 서버 기록에만 남아 사용자가 멈춘 까닭을 몰랐다.)</li>
 *   <li>코디 도우미는 지금 접속 중이고, 마지막 시도에서 접근성 꺼짐으로 거절되지 않았을 때만 설치를 맡는다.</li>
 * </ul>
 */
@Slf4j
@Service
public class AssistantMenu {
  public enum State { ACTIVE, NONE }

  /** HELPER: 코디 도우미가 설치를 누른다 · USER: 사용자가 열린 스토어에서 누른다 · NONE: 설치할 것이 없다(곧 나옴·안드로이드 앱 없음). */
  public enum Route { HELPER, USER, NONE }

  static final String MARKET = "market://details?id=";
  /** 진행 표시를 남겨 두는 시간. 설치(최대 약 3분)와 초대를 다 보고 돌아올 만큼. */
  static final Duration PROGRESS_TTL = Duration.ofMinutes(15);

  /**
   * 코디 도우미가 뒤에서 하는 일의 단계. INSTALLING: 설치 누르는 중 · INSTALLED: 설치 끝(화면이 비서방 초대를 이어 감) ·
   * INVITING: 그 앱에 지시문 넣는 중 · INVITED: 보내기까지 누름 · STOPPED: 사람이 할 화면이거나 실패(글에 까닭).
   */
  public enum Stage { INSTALLING, INSTALLED, INVITING, INVITED, STOPPED }

  public record Progress(Stage stage, String text, Instant at) {}

  /**
   * join: READ면 링크로 읽기만 하고 답은 사용자가 코디에 붙여 옮긴다(메뉴에 한 줄로 알린다).
   * weakAt·connectHow: 첫 화면 카드의 아쉬운 점·연결 방식 한 줄. progress: 코디 도우미가 이 비서로 하는 일의 지금 단계(없으면 null).
   */
  public record Item(String id, String name, String goodAt, String weakAt, String connectHow, String androidPackage,
      String playUrl, String iosUrl, AssistantCatalog.Status status, String availableFrom, State state,
      AssistantCatalog.Join join, Progress progress) {}

  /** helper: 코디 도우미가 지금 연결돼 있어 설치를 대신 누를 수 있는가. */
  public record Mine(List<Item> assistants, boolean helper) {}

  public record InstallPlan(String assistantId, Route route, String marketUrl, String playUrl, String note) {}

  private final AssistantCatalog catalog;
  private final AssistantRoomPostRepository posts;
  private final PhonePortalAccess phone;
  private final PhoneTaskRunner phoneTasks;
  private final Executor background;
  private final Runnable pause;
  private final Clock clock;
  private final Map<Long, Map<String, Progress>> progress = new ConcurrentHashMap<>();

  @Autowired
  public AssistantMenu(AssistantCatalog catalog, AssistantRoomPostRepository posts, PhonePortalAccess phone,
      PhoneTaskRunner phoneTasks) {
    this(catalog, posts, phone, phoneTasks, Executors.newVirtualThreadPerTaskExecutor(), AssistantMenu::waitBusy);
  }

  AssistantMenu(AssistantCatalog catalog, AssistantRoomPostRepository posts, PhonePortalAccess phone,
      PhoneTaskRunner phoneTasks, Executor background) {
    this(catalog, posts, phone, phoneTasks, background, () -> {});
  }

  AssistantMenu(AssistantCatalog catalog, AssistantRoomPostRepository posts, PhonePortalAccess phone,
      PhoneTaskRunner phoneTasks, Executor background, Runnable pause) {
    this(catalog, posts, phone, phoneTasks, background, pause, Clock.systemUTC());
  }

  AssistantMenu(AssistantCatalog catalog, AssistantRoomPostRepository posts, PhonePortalAccess phone,
      PhoneTaskRunner phoneTasks, Executor background, Runnable pause, Clock clock) {
    this.catalog = catalog;
    this.posts = posts;
    this.phone = phone;
    this.phoneTasks = phoneTasks;
    this.background = background;
    this.pause = pause;
    this.clock = clock;
  }

  private static void waitBusy() {
    try {
      Thread.sleep(2_000);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  /** 메뉴 목록: 지금 부를 수 있는 비서 먼저, 곧 나올 비서 뒤. 쿼리 하나. */
  public Mine mine(AuthenticatedPrincipal owner) {
    var active = activeIds(catalog.entries(), posts.activitySignals(owner.userId()));
    var now = progressOf(owner.userId());
    var items = catalog.entries().stream()
        .sorted(Comparator.comparing(e -> e.status() == AssistantCatalog.Status.AVAILABLE ? 0 : 1))
        .map(e -> new Item(e.id(), e.name(), e.goodAt(), e.weakAt(), e.connectHow(), e.androidPackage(), e.playUrl(),
            e.iosUrl(), e.status(), e.availableFrom(), active.contains(e.id()) ? State.ACTIVE : State.NONE, e.join(),
            now.get(e.id())))
        .toList();
    return new Mine(items, helperReady(owner.userId()));
  }

  /** 설치 누름: 길을 정하고, 코디 도우미가 있으면 휴대폰 작업을 뒤에서 시작한다(응답은 기다리지 않음). */
  public InstallPlan install(AuthenticatedPrincipal owner, String assistantId) {
    var entry = catalog.find(assistantId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "비서 목록에 없는 비서입니다."));
    var plan = plan(entry, helperReady(owner.userId()));
    if (plan.route() == Route.HELPER) {
      long userId = owner.userId();
      note(userId, entry.id(), Stage.INSTALLING, "코디가 Play 스토어에서 「설치」를 누르는 중이에요.");
      background.execute(() -> {
        try {
          var result = phoneTasks.installApp(userId, entry.androidPackage(), entry.name());
          log.info("assistant install helper user={} assistant={} status={}", userId, entry.id(), result.status());
          note(userId, entry.id(), result.status() == PhoneTaskRunner.Status.DONE ? Stage.INSTALLED : Stage.STOPPED,
              installText(entry, result));
        } catch (RuntimeException e) {
          log.warn("assistant install helper failed user={} assistant={}", userId, entry.id(), e);
          note(userId, entry.id(), Stage.STOPPED, "설치를 마치지 못했어요. 열린 Play 화면에서 「설치」를 눌러 주세요.");
        }
      });
    }
    return plan;
  }

  /**
   * 초대를 누른 뒤: 코디 도우미가 연결돼 있으면 그 앱에 지시문을 넣고 보내기까지 뒤에서 맡긴다(설치 작업이 막 끝나는 중이면 잠깐 기다렸다 다시).
   * 맡겼으면 helper=true로 돌려 화면 안내를 바꾼다.
   */
  public AssistantInvites.Invite deliver(AuthenticatedPrincipal owner, AssistantInvites.Invite invite) {
    if (invite.androidPackage() == null || !helperReady(owner.userId())) return invite;
    long userId = owner.userId();
    note(userId, invite.assistantId(), Stage.INVITING, "코디가 " + invite.assistantName() + "에 지시문을 넣는 중이에요.");
    background.execute(() -> {
      try {
        PhoneTaskRunner.Result result = null;
        for (int attempt = 0; attempt < BUSY_RETRIES; attempt++) {
          result = phoneTasks.deliverInvite(userId, invite.androidPackage(), invite.assistantName(), invite.shareText());
          if (result.status() != PhoneTaskRunner.Status.BUSY) break;
          pause.run();
        }
        log.info("assistant invite helper user={} assistant={} status={}", userId, invite.assistantId(),
            result == null ? null : result.status());
        boolean sent = result != null && result.status() == PhoneTaskRunner.Status.DONE;
        note(userId, invite.assistantId(), sent ? Stage.INVITED : Stage.STOPPED, inviteText(invite, result));
      } catch (RuntimeException e) {
        log.warn("assistant invite helper failed user={} assistant={}", userId, invite.assistantId(), e);
        note(userId, invite.assistantId(), Stage.STOPPED, "지시문을 보내지 못했어요. 「비서방에 들이기」를 다시 눌러 주세요.");
      }
    });
    return invite.withHelper(true);
  }

  static final int BUSY_RETRIES = 4;

  /** 코디 도우미가 지금 접속 중이고, 마지막 시도에서 접근성 꺼짐으로 거절되지 않았는가. */
  boolean helperReady(long userId) {
    var status = phone.status(userId);
    // 방금까지 붙어 있던 코디 손이 잠깐 끊겨 스스로 다시 붙는 중이면 준비된 것으로 본다(사람에게 일을 넘기지 않고,
    // 휴대폰 작업이 연결을 기다렸다가 이어 간다). 2026-12-16 원장 실사용: 앱은 연결됨인데 코디가 「직접 물어 주세요」로 넘김.
    boolean live = status.available() && status.issued() && status.enabled() && status.online();
    if (!live && !phone.reconnecting(status)) return false;
    var snapshot = phoneTasks.snapshot(userId);
    return snapshot == null || !snapshot.accessibilityOff();
  }

  /** 이 사용자의 아직 살아 있는 진행 표시(오래된 것은 지운다). */
  Map<String, Progress> progressOf(long userId) {
    var mine = progress.get(userId);
    if (mine == null) return Map.of();
    var cutoff = clock.instant().minus(PROGRESS_TTL);
    mine.values().removeIf(p -> p.at().isBefore(cutoff));
    return Map.copyOf(mine);
  }

  private void note(long userId, String assistantId, Stage stage, String text) {
    progress.computeIfAbsent(userId, id -> new ConcurrentHashMap<>())
        .put(assistantId, new Progress(stage, text, clock.instant()));
  }

  /** 설치 결과 한 줄(순수 함수). 끝났으면 비서방으로 이어 간다고, 아니면 휴대폰 작업이 남긴 까닭 그대로. */
  static String installText(AssistantCatalog.Entry entry, PhoneTaskRunner.Result result) {
    if (result.status() == PhoneTaskRunner.Status.DONE) return entry.name() + " 설치를 마쳤어요. 비서방에 들이는 중이에요.";
    if (result.status() == PhoneTaskRunner.Status.BUSY) return "휴대폰에서 다른 일을 하는 중이에요. 끝나면 「받기」를 다시 눌러 주세요.";
    String why = result.summary();
    return why == null || why.isBlank() ? "설치를 마치지 못했어요. 열린 Play 화면에서 「설치」를 눌러 주세요." : why;
  }

  /** 초대 결과 한 줄(순수 함수). */
  static String inviteText(AssistantInvites.Invite invite, PhoneTaskRunner.Result result) {
    if (result != null && result.status() == PhoneTaskRunner.Status.DONE)
      return invite.assistantName() + "에 비서방 지시문을 보냈어요. 로그인이 필요하면 그 앱에서 직접 해 주세요.";
    String why = result == null ? null : result.summary();
    return why == null || why.isBlank() ? "지시문을 보내지 못했어요. 「비서방에 들이기」를 다시 눌러 주세요." : why;
  }

  /** 설치 길 정하기(순수 함수). */
  static InstallPlan plan(AssistantCatalog.Entry entry, boolean helperReady) {
    if (entry.status() != AssistantCatalog.Status.AVAILABLE)
      return new InstallPlan(entry.id(), Route.NONE, null, null, entry.name() + "는 곧 나와요.");
    if (entry.androidPackage() == null)
      return new InstallPlan(entry.id(), Route.NONE, null, null, "앱스토어에서 설치해 주세요.");
    String market = MARKET + entry.androidPackage();
    if (helperReady)
      return new InstallPlan(entry.id(), Route.HELPER, market, entry.playUrl(),
          "코디가 설치를 눌러요. 안 되면 「설치」를 한 번 눌러 주세요.");
    return new InstallPlan(entry.id(), Route.USER, market, entry.playUrl(), "설치를 누르면 코디가 이어서 연결해요");
  }

  /** 「활동 중」 비서 고르기(순수 함수): 글쓴이 이름이 비서 이름·방 이름으로 시작하거나, MCP 클라이언트 이름에 비서 id가 들어 있으면. */
  static Set<String> activeIds(List<AssistantCatalog.Entry> entries,
      List<? extends AssistantRoomPostRepository.ActivitySignal> signals) {
    var active = new HashSet<String>();
    for (var signal : signals) {
      String label = norm(signal.getLabel()), client = norm(signal.getClient());
      for (var entry : entries) {
        if (entry.status() != AssistantCatalog.Status.AVAILABLE) continue;
        boolean byLabel = !label.isEmpty()
            && (label.startsWith(norm(entry.roomLabel())) || label.startsWith(norm(entry.name())));
        boolean byClient = !client.isEmpty() && client.contains(entry.id());
        if (byLabel || byClient) active.add(entry.id());
      }
    }
    return active;
  }

  private static String norm(String value) {
    return value == null ? "" : value.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
  }
}
