package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import f2r.tutor_solution.private_tutor_solution_back.domain.sns.config.SnsProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.instagram.InstagramApi;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.service.SnsTokenCipher;
import jakarta.annotation.PreDestroy;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 만든 광고 영상을 원장 자신의 인스타그램에 릴스로 올린다. 원장이 단추를 누를 때만 올린다.
 *
 * <p>인스타그램 서버가 영상을 가져가야 해서, 올리는 동안에만 열리는 임의 주소를 준다. 토큰은 암호화해서 두고 로그·응답에 싣지 않는다.
 */
@Service
public class AdReelInstagram {
  static final int MAX_CAPTION = 2_200;
  private static final int POLLS = 24;
  private static final Logger LOG = LoggerFactory.getLogger(AdReelInstagram.class);
  static final String LOST = "인스타그램 연결이 끊겼어요. 다시 연결해 주세요.";

  /** 화면 상태. status: NONE, SENDING, DONE, FAILED. */
  public record State(boolean open, String username, String status, String link, String reason) {}

  private record Link(long userId, String igUserId, String username, String tokenEnc, LocalDateTime expiresAt) {}

  private final JdbcTemplate jdbc;
  private final AdReels reels;
  private final InstagramApi api;
  private final SnsTokenCipher cipher;
  private final SnsProperties sns;
  private final long pollMillis;
  private final SecureRandom random = new SecureRandom();
  private final ExecutorService sending = Executors.newVirtualThreadPerTaskExecutor();

  AdReelInstagram(JdbcTemplate jdbc, AdReels reels, InstagramApi api, SnsTokenCipher cipher, SnsProperties sns,
      @Value("${app.ad-reel.instagram-poll-millis:15000}") long pollMillis) {
    this.jdbc = jdbc;
    this.reels = reels;
    this.api = api;
    this.cipher = cipher;
    this.sns = sns;
    this.pollMillis = pollMillis;
  }

  /** 인스타 앱 열쇠가 들어 있어야 단추가 보인다. */
  boolean open() {
    return sns.metaConfigured() && cipher.isConfigured();
  }

  private String callback() {
    return SnsProperties.trimSlash(sns.getPublicBaseUrl()) + "/teacher/instagram/callback";
  }

  String loginUrl(String state) {
    if (!open()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    return api.authorizeUrl(state, callback());
  }

  /** 인스타그램에서 허용하고 돌아온 뒤 계정을 잇는다. 이미 이어져 있으면 바꾼다. */
  void connect(long userId, String code) {
    String clean = code == null ? "" : code.replace("#_", "").strip();
    if (clean.isEmpty()) throw new IllegalArgumentException("code");
    var brief = api.exchangeCode(clean, callback());
    var token = api.exchangeLongLived(brief.accessToken());
    var me = api.me(token.accessToken());
    String id = me.userId() != null ? me.userId() : brief.userId();
    if (id == null || me.username() == null) throw new IllegalStateException("instagram_profile");
    LocalDateTime now = LocalDateTime.now();
    jdbc.update("INSERT INTO instagram_links (user_id, ig_user_id, username, token_enc, expires_at, refreshed_at) VALUES (?,?,?,?,?,?) AS n "
            + "ON DUPLICATE KEY UPDATE ig_user_id=n.ig_user_id, username=n.username, token_enc=n.token_enc, expires_at=n.expires_at, refreshed_at=n.refreshed_at",
        userId, id, me.username(), cipher.encrypt(token.accessToken()), until(now, token), now);
  }

  private static LocalDateTime until(LocalDateTime now, InstagramApi.TokenResult t) {
    return now.plusSeconds(t.expiresInSeconds() > 0 ? t.expiresInSeconds() : 60L * 24 * 3600);
  }

  void disconnect(long userId) {
    jdbc.update("DELETE FROM instagram_links WHERE user_id=?", userId);
  }

  private Optional<Link> link(long userId) {
    return links("WHERE user_id=? AND expires_at > ?", userId, LocalDateTime.now()).stream().findFirst();
  }

  private List<Link> links(String where, Object... args) {
    return jdbc.query("SELECT user_id, ig_user_id, username, token_enc, expires_at FROM instagram_links " + where,
        (r, i) -> new Link(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getObject(5, LocalDateTime.class)), args);
  }

  State state(long userId, long reelId) {
    reels.one(userId, reelId);
    String name = link(userId).map(Link::username).orElse(null);
    return jdbc.query("SELECT status, link, reason FROM ad_reel_posts WHERE reel_id=? ORDER BY post_id DESC LIMIT 1",
        (r, i) -> new State(open(), name, r.getString(1), r.getString(2), r.getString(3)), reelId).stream().findFirst()
        .orElseGet(() -> new State(open(), name, "NONE", null, null));
  }

  /** 올리기를 시작한다. 이미 올리는 중이면 그대로 둔다. */
  synchronized State post(long userId, long reelId, String caption) {
    String text = caption == null ? "" : caption.strip();
    if (text.length() > MAX_CAPTION) throw new IllegalArgumentException("인스타그램 글은 2,200자까지예요.");
    var reel = reels.one(userId, reelId);
    if (!reel.video() || !reel.status().equals("DONE")) throw new ResponseStatusException(HttpStatus.CONFLICT, "영상을 먼저 만들어 주세요.");
    if (!open() || link(userId).isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "인스타그램을 먼저 연결해 주세요.");
    State now = state(userId, reelId);
    if (now.status.equals("SENDING")) return now;
    byte[] raw = new byte[24];
    random.nextBytes(raw);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    LocalDateTime at = LocalDateTime.now();
    jdbc.update("INSERT INTO ad_reel_posts (reel_id, token, caption, status, claimed_at, created_at) VALUES (?,?,?,'SENDING',?,?)", reelId, token, text, at, at);
    long id = jdbc.queryForObject("SELECT post_id FROM ad_reel_posts WHERE token=?", Long.class, token);
    sending.execute(() -> send(id));
    return state(userId, reelId);
  }

  /** 인스타그램이 가져갈 영상. 올리는 동안에만 준다. */
  Optional<byte[]> media(String token) {
    return jdbc.query("SELECT r.user_id, r.reel_id FROM ad_reel_posts p JOIN ad_reels r ON r.reel_id=p.reel_id WHERE p.token=? AND p.status='SENDING'",
        (r, i) -> new long[] {r.getLong(1), r.getLong(2)}, token).stream().findFirst().map(k -> reels.video(k[0], k[1]));
  }

  private record Job(long userId, String token, String caption, String containerId, long reelId) {}

  private void send(long id) {
    long owner = 0;
    try {
      Job job = jdbc.queryForObject("SELECT r.user_id, p.token, p.caption, p.container_id, r.reel_id FROM ad_reel_posts p JOIN ad_reels r ON r.reel_id=p.reel_id WHERE p.post_id=?",
          (r, i) -> new Job(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getLong(5)), id);
      owner = job.userId;
      Link link = link(owner).orElseThrow(() -> new InstagramApi.InstagramApiException("access token missing"));
      String key = cipher.decrypt(link.tokenEnc), container = job.containerId;
      if (container == null) {
        container = api.createReelContainer(link.igUserId, key, SnsProperties.trimSlash(sns.getPublicBaseUrl()) + "/api/sns/media/reels/" + job.token + ".mp4", job.caption, reads(owner, job.reelId));
        jdbc.update("UPDATE ad_reel_posts SET container_id=? WHERE post_id=?", container, id);
      }
      String url = null;
      // 서버가 꺼졌다 켜져 다시 온 경우: 이미 올라간 것은 또 올리지 않는다.
      if (!ready(container, key)) url = publish(link.igUserId, key, container);
      jdbc.update("UPDATE ad_reel_posts SET status='DONE', link=?, reason=NULL WHERE post_id=?", url, id);
      LOG.info("Ad reel posted post={}", id);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt(); // 서버가 꺼지는 중. resume()이 이어서 한다.
    } catch (RuntimeException e) {
      String why = e instanceof InstagramApi.InstagramApiException ? String.valueOf(e.getMessage()) : e.getClass().getSimpleName();
      boolean lost = why.toLowerCase(java.util.Locale.ROOT).contains("access token");
      LOG.warn("Ad reel post failed post={} reason={}", id, why);
      if (lost && owner != 0) disconnect(owner);
      jdbc.update("UPDATE ad_reel_posts SET status='FAILED', reason=? WHERE post_id=?", lost ? LOST : "인스타그램에 올리지 못했어요. 잠시 뒤 다시 눌러 주세요.", id);
    }
  }

  /** AI 목소리가 읽어 주는 영상인지. 인스타그램에 AI 표시를 붙인다. */
  private boolean reads(long userId, long reelId) {
    var spec = reels.one(userId, reelId).spec();
    return spec != null && !"NONE".equals(spec.voice());
  }

  /** 준비될 때까지 기다린다. 이미 올라가 있으면 true. */
  private boolean ready(String container, String key) throws InterruptedException {
    for (int i = 0; i < POLLS; i++) {
      switch (api.containerStatus(container, key)) {
        case "FINISHED" -> { return false; }
        case "PUBLISHED" -> { return true; }
        case "ERROR", "EXPIRED" -> throw new IllegalStateException("container");
        default -> Thread.sleep(pollMillis);
      }
    }
    throw new IllegalStateException("timeout");
  }

  /** 답이 끊겨도 실제로 올라갔으면 실패로 보지 않는다(두 번 올리는 일을 막는다). */
  private String publish(String igUserId, String key, String container) {
    try {
      return address(api.publish(igUserId, key, container), key);
    } catch (RuntimeException e) {
      if ("PUBLISHED".equals(api.containerStatus(container, key))) return null;
      throw e;
    }
  }

  /** 주소를 못 받아도 올라간 것은 올라간 것이다. */
  private String address(String mediaId, String key) {
    try {
      String url = api.permalink(mediaId, key);
      return url.startsWith("https://") && url.length() <= 500 ? url : null;
    } catch (RuntimeException e) {
      return null;
    }
  }

  @Scheduled(fixedDelay = 60_000, initialDelay = 90_000)
  void resume() {
    LocalDateTime now = LocalDateTime.now(), old = now.minusMinutes(10);
    for (long id : jdbc.queryForList("SELECT post_id FROM ad_reel_posts WHERE status='SENDING' AND claimed_at < ?", Long.class, old))
      if (jdbc.update("UPDATE ad_reel_posts SET claimed_at=? WHERE post_id=? AND status='SENDING' AND claimed_at < ?", now, id, old) == 1) sending.execute(() -> send(id));
  }

  /** 연결은 60일마다 끊긴다. 끝나기 열흘 전부터 매일 늘려 둔다. */
  @Scheduled(cron = "0 40 4 * * *", zone = "Asia/Seoul")
  void refresh() {
    if (!open()) return;
    LocalDateTime now = LocalDateTime.now();
    for (Link l : links("WHERE expires_at > ? AND expires_at < ?", now, now.plusDays(10))) {
      try {
        var t = api.refresh(cipher.decrypt(l.tokenEnc));
        jdbc.update("UPDATE instagram_links SET token_enc=?, expires_at=?, refreshed_at=? WHERE user_id=? AND token_enc=?", cipher.encrypt(t.accessToken()), until(now, t), now, l.userId, l.tokenEnc);
      } catch (RuntimeException e) {
        LOG.warn("Instagram link refresh failed user={}", l.userId);
      }
    }
  }

  @PreDestroy
  void stop() {
    sending.shutdownNow();
  }
}
