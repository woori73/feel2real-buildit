package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Separate, owner-approved browser enrollment. Ordinary room tokens cannot authorize phone access. */
@Service
public class AssistantRoomPhoneLinks {
  private static final String SETUP = "wpc1_";
  private static final String SESSION = "wps1_";
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final Pattern SECRET = Pattern.compile("[A-Za-z0-9_-]{43}");
  private static final Map<String, String> PROVIDERS = Map.of(
      "bird", "웹손 · 네이버 버드", "pickle", "웹손 · 피클");
  // Only reviewed low-risk apps in the first release.
  static final Map<String, String> APPS = Map.of(
      "com.sec.android.app.popupcalculator", "삼성 계산기",
      "com.google.android.calculator", "Google 계산기",
      "com.android.calculator2", "Android 계산기",
      "com.sec.android.app.clockpackage", "삼성 시계",
      "com.google.android.deskclock", "Google 시계");

  private final AssistantRoomService rooms;
  private final AssistantRoomRepository roomRepository;
  private final AssistantRoomLinkRepository repository;
  private final AssistantRoomLinks forms;
  private final PhoneTaskRunner phone;

  public AssistantRoomPhoneLinks(AssistantRoomService rooms, AssistantRoomRepository roomRepository,
      AssistantRoomLinkRepository repository, AssistantRoomLinks forms, PhoneTaskRunner phone) {
    this.rooms = rooms;
    this.roomRepository = roomRepository;
    this.repository = repository;
    this.forms = forms;
    this.phone = phone;
  }

  public record Issued(long linkId, String label, String path, String expiresAt, boolean phoneControl) {}
  public record Form(String requestId, String nonce) {}
  public record SetupView(String label, Map<String, String> apps, Form form) {}
  record Bound(long linkId, String cookie) {}
  public record View(String label, Map<String, String> apps, Form form, PhoneTaskRunner.DirectStep step) {}
  record Scope(Set<String> packages) {}
  record Authorized(AssistantRoomLink link, long userId, Set<String> packages) {}

  @Transactional
  public Issued issue(AuthenticatedPrincipal owner, long roomId, String provider, List<String> packages) {
    var room = rooms.room(owner, roomId);
    if (!room.isOpen()) throw missing();
    String label = PROVIDERS.get(provider == null ? "" : provider);
    if (label == null || packages == null || packages.isEmpty() || packages.size() > APPS.size()
        || packages.stream().anyMatch(p -> p == null || !APPS.containsKey(p)))
      throw bad("비서와 승인 앱을 선택해 주세요.");
    var now = rooms.now();
    for (var old : repository.findByRoomIdAndLabelAndRevokedAtIsNull(roomId, label)) {
      old.revoke(now);
      repository.save(old);
    }
    String ticket = mint(SETUP, Set.copyOf(packages));
    var saved = repository.save(AssistantRoomLink.issue(roomId, label, AssistantRoomLinks.hash(ticket),
        now, now.plusMinutes(10)));
    return new Issued(saved.getId(), label, "/r/phone/setup/" + ticket,
        AssistantRoomService.kst(saved.getExpiresAt()), true);
  }

  @Transactional(readOnly = true)
  SetupView setup(String ticket) {
    Scope scope = parse(ticket, SETUP);
    var link = repository.findByTokenHash(AssistantRoomLinks.hash(ticket)).orElseThrow(AssistantRoomPhoneLinks::missing);
    requireLink(link);
    return new SetupView(link.getLabel(), names(scope.packages()), form(link));
  }

  @Transactional
  Bound bind(String ticket, String requestId, String nonce) {
    Scope scope = parse(ticket, SETUP);
    var link = repository.lockByTokenHash(AssistantRoomLinks.hash(ticket)).orElseThrow(AssistantRoomPhoneLinks::missing);
    requireLink(link);
    requireForm(link, requestId, nonce);
    String session = mint(SESSION, scope.packages());
    // Single-use ticket becomes a persistent, revocable browser credential.
    link.bindPhoneBrowser(AssistantRoomLinks.hash(session), rooms.now().plusYears(10));
    link.used(rooms.now());
    repository.save(link);
    return new Bound(link.getId(), session);
  }

  @Transactional(readOnly = true)
  View view(long linkId, String cookie) {
    var auth = authorize(linkId, cookie, false);
    return new View(auth.link().getLabel(), names(auth.packages()), form(auth.link()), null);
  }

  @Transactional
  View step(long linkId, String cookie, String requestId, String nonce,
      String action, String screenId, Integer node, String value) {
    // Lock this grant for the accepted single action. Revocation admits no further calls.
    var auth = authorize(linkId, cookie, true);
    requireForm(auth.link(), requestId, nonce);
    String key = action == null ? "" : action;
    String input = value == null ? "" : value;
    boolean hasScreen = screenId != null && screenId.matches("[0-9a-fA-F-]{36}");
    boolean valid = switch (key) {
      case "screen" -> (screenId == null || screenId.isBlank()) && node == null && input.isEmpty();
      case "tap" -> hasScreen && node != null && node > 0 && node <= 150 && input.isEmpty();
      case "open_app" -> hasScreen && node == null && auth.packages().contains(input);
      case "back" -> hasScreen && node == null && input.isEmpty();
      case "scroll" -> hasScreen && node == null && Set.of("up", "down", "left", "right").contains(input);
      default -> false;
    };
    if (!valid) throw bad("허용된 화면 번호와 한 동작을 선택해 주세요.");
    var result = phone.scopedDirectStep(auth.userId(), "web-phone:" + linkId,
        "screen".equals(key) ? null : screenId, node, key, input, auth.packages());
    auth.link().used(rooms.now());
    repository.save(auth.link());
    return new View(auth.link().getLabel(), names(auth.packages()), form(auth.link()), redact(result));
  }

  private Authorized authorize(long id, String cookie, boolean lock) {
    Scope scope = parse(cookie, SESSION);
    var link = (lock ? repository.lockById(id) : repository.findById(id))
        .orElseThrow(AssistantRoomPhoneLinks::missing);
    if (!constant(link.getTokenHash(), AssistantRoomLinks.hash(cookie))) throw missing();
    var room = requireLink(link);
    return new Authorized(link, room.getOwnerUserId(), scope.packages());
  }

  private AssistantRoom requireLink(AssistantRoomLink link) {
    if (!PROVIDERS.containsValue(link.getLabel()) || !link.usable(rooms.now())) throw missing();
    var room = roomRepository.findById(link.getRoomId()).orElseThrow(AssistantRoomPhoneLinks::missing);
    if (!room.isOpen()) throw missing();
    return room;
  }

  private Form form(AssistantRoomLink link) {
    String id = UUID.randomUUID().toString();
    return new Form(id, forms.nonce(link.getTokenHash(), id));
  }

  private void requireForm(AssistantRoomLink link, String id, String nonce) {
    if (id == null || !id.matches("[0-9a-fA-F-]{36}") || nonce == null
        || !constant(forms.nonce(link.getTokenHash(), id), nonce)) throw bad("페이지를 새로 열어 주세요.");
  }

  private static boolean constant(String a, String b) {
    return a != null && b != null && MessageDigest.isEqual(a.getBytes(StandardCharsets.US_ASCII),
        b.getBytes(StandardCharsets.US_ASCII));
  }

  private static String mint(String prefix, Set<String> packages) {
    byte[] random = new byte[32];
    RANDOM.nextBytes(random);
    String selected = String.join(",", packages.stream().sorted().toList());
    return prefix + Base64.getUrlEncoder().withoutPadding().encodeToString(random) + "."
        + Base64.getUrlEncoder().withoutPadding().encodeToString(selected.getBytes(StandardCharsets.US_ASCII));
  }

  private static Scope parse(String token, String prefix) {
    if (token == null || token.length() > 512 || !token.startsWith(prefix)) throw missing();
    String[] parts = token.substring(prefix.length()).split("\\.", -1);
    if (parts.length != 2 || !SECRET.matcher(parts[0]).matches()) throw missing();
    try {
      Set<String> packages = Set.copyOf(List.of(new String(Base64.getUrlDecoder().decode(parts[1]),
          StandardCharsets.US_ASCII).split(",", -1)));
      if (packages.isEmpty() || !APPS.keySet().containsAll(packages)) throw missing();
      return new Scope(packages);
    } catch (IllegalArgumentException invalid) {
      throw missing();
    }
  }

  private static Map<String, String> names(Set<String> packages) {
    var result = new LinkedHashMap<String, String>();
    packages.stream().sorted().forEach(pkg -> result.put(pkg, APPS.get(pkg)));
    return result;
  }

  private static PhoneTaskRunner.DirectStep redact(PhoneTaskRunner.DirectStep r) {
    var s = r.screen();
    var safe = new PhoneTaskRunner.ScreenRead(s.status(), safeText(s.summary()),
        s.accessibilityOff(), safeText(s.app()), s.packageName(),
        safeText(s.title()),
        s.lines().stream().map(AssistantRoomPhoneLinks::safeText).toList(), null);
    return new PhoneTaskRunner.DirectStep(safe, r.outcome(), r.screenId(), r.targets().stream()
        .map(t -> new PhoneTaskRunner.TapTarget(t.node(), safeText(t.label()), t.editable()))
        .toList());
  }

  private static String safeText(String text) {
    return McpRedaction.text(McpRedaction.withoutCredentials(java.util.Objects.toString(text, "")));
  }

  static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "웹 제어 연결이 없거나 해제되었습니다.");
  }

  static ResponseStatusException bad(String reason) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
  }
}
