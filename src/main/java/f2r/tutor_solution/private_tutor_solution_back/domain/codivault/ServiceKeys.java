package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * 「열쇠 한곳」. 서버 열쇠를 코디 금고 키로 봉인해 두고, 쓰는 곳은 {@link #lookup}으로 「금고 값 먼저, 없으면 기존 환경변수」를 읽는다.
 *
 * <ul>
 *   <li>금고가 비어 있으면 지금 동작 그대로(환경변수)다.
 *   <li>값은 응답·로그·예외 어디에도 내지 않는다. 화면에는 넣음/비어 있음과 바꾼 날만 보인다.
 *   <li>읽은 값은 30초 동안 메모리에 두고, 이 서버에서 바꾸면 바로 버린다(재시작 없이 다음 호출부터 새 값).
 *   <li>관리자(ADMIN)만 바꾸고 지운다.
 * </ul>
 */
@Service
public class ServiceKeys {
  static final long CACHE_MILLIS = 30_000;
  static final int MAX_LENGTH = 8192;
  private static final Logger LOG = LoggerFactory.getLogger(ServiceKeys.class);
  private static volatile ServiceKeys current;

  private final ServiceKeySecretRepository repository;
  private final CodiVaultCipher cipher;
  private final GithubPrivateRepo github;
  private final String workerRepo;
  private final Function<String, String> env;
  private final Clock clock;
  private final Map<ServiceKey, Cached> cache = new ConcurrentHashMap<>();

  private record Cached(String value, long at) {}

  /** 화면 한 줄. 값은 담지 않는다. */
  public record Row(String name, String label, String usedFor, String apply, String status, String statusLabel,
      LocalDateTime updatedAt, String note, String warning) {}

  @Autowired
  public ServiceKeys(ServiceKeySecretRepository repository, CodiVaultCipher cipher, GithubPrivateRepo github,
      @Value("${codi.worker.repo:${F2R_WORKER_REPO:woori73/f2r-worker}}") String workerRepo) {
    this(repository, cipher, github, workerRepo, System::getenv, Clock.system(KstTime.ZONE));
  }

  ServiceKeys(ServiceKeySecretRepository repository, CodiVaultCipher cipher, GithubPrivateRepo github, String workerRepo,
      Function<String, String> env, Clock clock) {
    this.repository = repository;
    this.cipher = cipher;
    this.github = github;
    this.workerRepo = workerRepo == null ? "" : workerRepo.strip();
    this.env = env;
    this.clock = clock;
  }

  @PostConstruct
  void register() {
    current = this;
  }

  @PreDestroy
  void unregister() {
    if (current == this) current = null;
  }

  /**
   * 금고 값이 있으면 그 값, 없으면 {@code fallback}(지금까지 쓰던 환경변수·설정 값). Spring 밖(단위 테스트)이나 금고를 읽지 못하면 fallback.
   */
  public static String lookup(ServiceKey key, String fallback) {
    ServiceKeys keys = current;
    String value = keys == null ? null : keys.vaultValue(key);
    return value != null ? value : fallback;
  }

  /** 금고에 든 값. 없거나 읽지 못하면 null(→ 환경변수). */
  String vaultValue(ServiceKey key) {
    long now = clock.millis();
    Cached hit = cache.get(key);
    if (hit != null && now - hit.at() < CACHE_MILLIS) return hit.value();
    String value = null;
    try {
      if (cipher.ready()) {
        value = repository.findById(key.name()).filter(ServiceKeySecret::hasValue)
            .map(s -> new String(cipher.open(s.getCipherText(), ServiceKeySecret.aad(key.name())), StandardCharsets.UTF_8))
            .orElse(null);
      }
    } catch (RuntimeException e) {
      // 값·예외 원문은 남기지 않는다. 환경변수로 돌아간다.
      LOG.warn("service-key read failed name={} reason={}", key.name(), e.getClass().getSimpleName());
    }
    cache.put(key, new Cached(value, now));
    return value;
  }

  public List<Row> rows(AuthenticatedPrincipal principal) {
    requireAdmin(principal);
    List<Row> rows = new ArrayList<>();
    for (ServiceKey key : ServiceKey.values()) {
      rows.add(row(key, repository.findById(key.name()).orElse(null)));
    }
    return rows;
  }

  /** 넣기·바꾸기. GitHub 열쇠면 비공개 작업자 저장소 secret에도 넣는다. 돌려주는 줄에는 값이 없다. */
  public Row save(AuthenticatedPrincipal principal, String name, String value) {
    requireAdmin(principal);
    ServiceKey key = ServiceKey.parse(name);
    String clean = clean(value);
    ServiceKeySecret secret = repository.findById(key.name()).orElseGet(() -> new ServiceKeySecret(key));
    secret.seal(cipher.seal(clean.getBytes(StandardCharsets.UTF_8), ServiceKeySecret.aad(key.name())),
        CodiVaultCipher.KEY_VERSION, principal.userId(), now());
    repository.save(secret);
    cache.remove(key);
    if (key.githubSecret()) {
      String reason = github.syncToGithub(workerRepo, key.name(), clean, githubToken());
      secret.github(reason == null ? "GitHub에 넣음" : reason, reason == null ? now() : null);
      repository.save(secret);
    }
    LOG.info("service-key saved name={} by={}", key.name(), principal.userId());
    return row(key, secret);
  }

  /** 지우기. 금고 값만 지우고 서버 환경변수로 돌아간다. GitHub secret은 그대로 둔다. */
  public Row clear(AuthenticatedPrincipal principal, String name) {
    requireAdmin(principal);
    ServiceKey key = ServiceKey.parse(name);
    ServiceKeySecret secret = repository.findById(key.name()).orElse(null);
    if (secret != null && secret.hasValue()) {
      secret.clear(principal.userId(), now());
      repository.save(secret);
    }
    cache.remove(key);
    LOG.info("service-key cleared name={} by={}", key.name(), principal.userId());
    return row(key, secret);
  }

  /** 비공개 작업자 저장소에 쓰는 GitHub 열쇠(금고 먼저, 없으면 F2R_WORKER_DISPATCH_TOKEN). */
  String githubToken() {
    return lookup(ServiceKey.F2R_WORKER_GITHUB_TOKEN, blankToNull(env.apply("F2R_WORKER_DISPATCH_TOKEN")));
  }

  String workerRepo() {
    return workerRepo;
  }

  private Row row(ServiceKey key, ServiceKeySecret secret) {
    boolean set = secret != null && secret.hasValue();
    boolean fromEnv = key.fallbackEnvNames().stream().anyMatch(n -> blankToNull(env.apply(n)) != null);
    String status = set ? "SET" : fromEnv ? "ENV" : "EMPTY";
    String statusLabel = set ? "넣음" : fromEnv ? "비어 있음 — 서버 설정 사용 중" : "비어 있음";
    String note = null;
    if (set && key.apply() == ServiceKey.Apply.RESTART) {
      note = VaultBootKeys.loaded(key.name()) ? "적용 중" : "다음 서버 재시작 때 적용";
    } else if (set && key.githubSecret()) {
      note = secret.getGithubStatus();
    }
    String apply = switch (key.apply()) {
      case NOW -> "바로 적용";
      case RESTART -> "재시작 때 적용";
      case GITHUB -> "GitHub(비공개 저장소)";
    };
    return new Row(key.name(), key.label(), key.usedFor(), apply, status, statusLabel,
        secret == null ? null : secret.getUpdatedAt(), note, key.warning());
  }

  static void requireAdmin(AuthenticatedPrincipal principal) {
    if (principal == null || !"ADMIN".equals(principal.role())) {
      throw new AccessDeniedException("관리자만 열쇠를 볼 수 있습니다.");
    }
  }

  static String clean(String value) {
    String v = value == null ? "" : value.strip();
    if (v.isEmpty()) throw new IllegalArgumentException("값을 붙여 넣어 주세요.");
    if (v.length() > MAX_LENGTH) throw new IllegalArgumentException("값이 너무 깁니다.");
    if (v.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("줄바꿈 없이 한 줄로 붙여 넣어 주세요.");
    return v;
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s;
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock).withNano(0);
  }
}
