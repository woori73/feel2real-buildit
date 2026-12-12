package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 내 폰 연결 열쇠와 스위치. 열쇠는 사용자마다 하나, 발급 때 한 번만 보여 주고 sha256만 저장한다.
 *
 * <p>스위치는 세 겹이다: 서버 설정(codi.phone-portal.enabled) · 관리자 전체 스위치(phone_portal_switch) · 사용자 본인 스위치.
 * 하나라도 꺼지면 휴대폰 접속을 받지 않고 휴대폰 작업도 하지 않는다.
 */
@Service
public class PhonePortalAccess {
  static final String TOKEN_PREFIX = "f2rp_";
  private static final SecureRandom RANDOM = new SecureRandom();

  public record Status(boolean available, boolean issued, boolean enabled, boolean online, String tokenHint, Instant lastSeen) {}

  public record Issued(String token, String hint) {
    @Override
    public String toString() {
      return "Issued[hint=" + hint + "]";
    }
  }

  private final PhonePortalStore store;
  private final PhonePortalConnections connections;
  private final InstantSource clock;
  private final boolean configEnabled;
  /** 휴대폰 작업이 필요했는데 아직 연결 전인 사용자(코디 화면이 설치 카드를 다시 띄운다). 메모리에만 둔다. */
  private final java.util.Set<Long> needed = java.util.concurrent.ConcurrentHashMap.newKeySet();
  /** 연결 뒤 이어서 할 휴대폰 작업 목표(사용자당 하나, 메모리에만, 한 번 읽으면 지운다). */
  private final java.util.Map<Long, String> resume = new java.util.concurrent.ConcurrentHashMap<>();
  static final int MAX_RESUME = 300;

  PhonePortalAccess(PhonePortalStore store, PhonePortalConnections connections, InstantSource clock,
      @Value("${codi.phone-portal.enabled:true}") boolean configEnabled) {
    this.store = store;
    this.connections = connections;
    this.clock = clock;
    this.configEnabled = configEnabled;
  }

  static String sha256(String value) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  /** 서버 설정과 관리자 스위치가 모두 켜져 있는가. */
  public boolean globalEnabled() {
    return configEnabled && store.globalEnabled();
  }

  /** 동의를 받은 뒤 새 열쇠를 만든다. 예전 열쇠와 그 연결은 바로 끊긴다. */
  public Issued issue(long userId, boolean consent) {
    if (!consent) throw new IllegalArgumentException("consent_required");
    if (!globalEnabled()) throw new IllegalStateException("phone_portal_off");
    byte[] raw = new byte[32];
    RANDOM.nextBytes(raw);
    String token = TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    String hint = token.substring(token.length() - 4);
    store.saveToken(userId, sha256(token), hint, clock.instant());
    connections.disconnect(userId);
    needed.remove(userId);
    return new Issued(token, hint);
  }

  /** 「연결 끊기」: 열쇠를 지우고 지금 연결을 닫는다. */
  public void revoke(long userId) {
    store.revoke(userId, clock.instant());
    connections.disconnect(userId);
  }

  /** 사용자 본인 스위치. 끄면 휴대폰 연결을 닫고 다시 켤 때까지 받지 않는다. */
  public void setEnabled(long userId, boolean enabled) {
    store.setEnabled(userId, enabled);
    if (!enabled) connections.disconnect(userId);
  }

  /** 관리자 전체 스위치. 끄면 모든 연결을 닫는다. */
  public void setGlobal(long adminId, boolean enabled) {
    store.setGlobal(enabled, adminId, clock.instant());
    if (!enabled) connections.disconnectAll();
  }

  /** 휴대폰이 보낸 Authorization 머리글(Bearer 열쇠)로 사용자를 찾는다. 끊긴 열쇠·꺼진 스위치는 비어 있다. */
  public Optional<Long> authenticate(String authorization) {
    if (authorization == null || !authorization.startsWith("Bearer ")) return Optional.empty();
    String token = authorization.substring(7).strip();
    if (!token.startsWith(TOKEN_PREFIX) || token.length() > 100 || !globalEnabled()) return Optional.empty();
    return store.deviceByTokenHash(sha256(token))
        .filter(PhonePortalStore.Device::active)
        .filter(PhonePortalStore.Device::enabled)
        .map(PhonePortalStore.Device::userId);
  }

  /** 이 사용자가 지금 휴대폰 작업을 할 수 있는 상태인가(스위치·열쇠). 연결 여부는 따로 본다. */
  public boolean usable(long userId) {
    return globalEnabled() && store.device(userId).filter(PhonePortalStore.Device::active)
        .filter(PhonePortalStore.Device::enabled).isPresent();
  }

  /** 휴대폰 작업을 시켰는데 연결 전이었다: 설치 카드를 다시 보여 줄 표시. */
  public void markNeeded(long userId) {
    needed.add(userId);
  }

  /** 휴대폰 작업을 시켰는데 연결 전·접속 끊김이었다: 연결 카드를 띄우고, 연결되면 그 목표를 이어서 한다(빈 목표면 잇지 않음). */
  public void markNeeded(long userId, String goal) {
    needed.add(userId);
    String text = goal == null ? "" : goal.strip();
    if (text.isEmpty()) resume.remove(userId);
    else resume.put(userId, text.length() > MAX_RESUME ? text.substring(0, MAX_RESUME) : text);
  }

  /** 설치 카드를 다시 보여 줘야 하는가(한 번 읽으면 지운다). */
  public boolean takeNeeded(long userId) {
    return needed.remove(userId);
  }

  /** 연결 뒤 이어서 할 목표(한 번 읽으면 지운다). 없으면 null. */
  public String takeResume(long userId) {
    return resume.remove(userId);
  }

  /**
   * 열쇠·스위치는 그대로인데 지금 접속만 없고, 방금(RECENT 안)까지 붙어 있었다 = 도우미가 스스로 다시 붙는 중이다.
   * 배포·재시작, 다른 앱에 간 동안의 잠깐 끊김이 여기에 든다. 이때 화면은 「다시 연결 중」만 보이고 새 열쇠를 만들지 않는다
   * (새 열쇠는 도우미가 쥔 열쇠를 무효로 만들어 오히려 연결을 끊는다).
   */
  public boolean reconnecting(Status status) {
    return status.available() && status.issued() && status.enabled() && !status.online() && status.lastSeen() != null
        && status.lastSeen().isAfter(clock.instant().minus(PhoneTaskLoop.RECENT));
  }

  public Status status(long userId) {
    var device = store.device(userId);
    boolean issued = device.map(PhonePortalStore.Device::active).orElse(false);
    return new Status(globalEnabled(), issued, device.map(PhonePortalStore.Device::enabled).orElse(true),
        issued && connections.online(userId), issued ? device.get().tokenHint() : null,
        device.map(PhonePortalStore.Device::lastSeen).orElse(null));
  }
}
