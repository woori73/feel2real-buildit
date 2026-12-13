package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalAccess;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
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
 * </ul>
 */
@Slf4j
@Service
public class AssistantMenu {
  public enum State { ACTIVE, NONE }

  /** HELPER: 코디 도우미가 설치를 누른다 · USER: 사용자가 열린 스토어에서 누른다 · NONE: 설치할 것이 없다(곧 나옴·안드로이드 앱 없음). */
  public enum Route { HELPER, USER, NONE }

  static final String MARKET = "market://details?id=";

  /** join: READ면 링크로 읽기만 하고 답은 사용자가 코디에 붙여 옮긴다(메뉴에 한 줄로 알린다). */
  public record Item(String id, String name, String goodAt, String androidPackage, String playUrl, String iosUrl,
      AssistantCatalog.Status status, String availableFrom, State state, AssistantCatalog.Join join) {}

  /** helper: 코디 도우미가 지금 연결돼 있어 설치를 대신 누를 수 있는가. */
  public record Mine(List<Item> assistants, boolean helper) {}

  public record InstallPlan(String assistantId, Route route, String marketUrl, String playUrl, String note) {}

  private final AssistantCatalog catalog;
  private final AssistantRoomPostRepository posts;
  private final PhonePortalAccess phone;
  private final PhoneTaskRunner phoneTasks;
  private final Executor background;
  private final Runnable pause;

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
    this.catalog = catalog;
    this.posts = posts;
    this.phone = phone;
    this.phoneTasks = phoneTasks;
    this.background = background;
    this.pause = pause;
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
    var items = catalog.entries().stream()
        .sorted(Comparator.comparing(e -> e.status() == AssistantCatalog.Status.AVAILABLE ? 0 : 1))
        .map(e -> new Item(e.id(), e.name(), e.goodAt(), e.androidPackage(), e.playUrl(), e.iosUrl(), e.status(),
            e.availableFrom(), active.contains(e.id()) ? State.ACTIVE : State.NONE, e.join()))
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
      background.execute(() -> {
        try {
          var result = phoneTasks.installApp(userId, entry.androidPackage(), entry.name());
          log.info("assistant install helper user={} assistant={} status={}", userId, entry.id(), result.status());
        } catch (RuntimeException e) {
          log.warn("assistant install helper failed user={} assistant={}", userId, entry.id(), e);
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
      } catch (RuntimeException e) {
        log.warn("assistant invite helper failed user={} assistant={}", userId, invite.assistantId(), e);
      }
    });
    return invite.withHelper(true);
  }

  static final int BUSY_RETRIES = 4;

  private boolean helperReady(long userId) {
    var status = phone.status(userId);
    return status.available() && status.issued() && status.enabled() && status.online();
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
