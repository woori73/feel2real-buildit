package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import jakarta.annotation.PreDestroy;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * 원장 앱의 광고 영상. 대본 쓰기(WRITING) → 고치기(DRAFT) → 만들기(QUEUED → MAKING) → 완성(DONE).
 *
 * <p>포인트는 처음 만들 때 한 번만 빠지고, 만든 뒤 글을 고쳐 다시 만드는 것은 무료다. 첫 영상을 못 만들면 포인트를 바로 돌려준다.
 * 영상은 서버가 한 번에 하나씩 만든다. 서버가 다시 켜져도 {@link #resume()}이 이어서 만든다.
 */
@Service
public class AdReels {
  /** 원장 확정 2026-12-30: 30초 모션그래픽 한 편. */
  static final int PRICE = 1_000;
  static final int MAX_ASK = 1_000;
  private static final long MAX_VIDEO_BYTES = 60L * 1024 * 1024;
  private static final Logger LOG = LoggerFactory.getLogger(AdReels.class);
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String COLUMNS = "SELECT reel_id, user_id, ask, spec_json, status, paid, pay_no, video_key, made_at, edited_at, created_at FROM ad_reels ";

  record Row(long id, long userId, String ask, AdReelSpec spec, String status, boolean paid, int payNo, String videoKey, LocalDateTime madeAt,
      LocalDateTime editedAt, LocalDateTime createdAt) {}

  /** 화면에 보내는 한 편. {@code changed}는 영상을 만든 뒤 글을 고쳤다는 뜻이다. */
  public record View(long id, String ask, AdReelSpec spec, String status, boolean paid, boolean video, boolean changed, String version, LocalDateTime createdAt) {}

  private final JdbcTemplate jdbc;
  private final TransactionTemplate tx;
  private final PointService points;
  private final AdReelWriter writer;
  private final AdReelVideo video;
  private final AdReelVoice voice;
  private final FileStorage files;
  private final ExecutorService writing = Executors.newVirtualThreadPerTaskExecutor();
  private final ExecutorService making = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("ad-reel").daemon().priority(Thread.MIN_PRIORITY).factory());

  AdReels(JdbcTemplate jdbc, TransactionTemplate tx, PointService points, AdReelWriter writer, AdReelVideo video, AdReelVoice voice, FileStorage files) {
    this.jdbc = jdbc;
    this.tx = tx;
    this.points = points;
    this.writer = writer;
    this.video = video;
    this.voice = voice;
    this.files = files;
  }

  boolean speaks() {
    return voice.on();
  }

  boolean open() {
    return writer.available();
  }

  List<View> mine(long userId) {
    // 대본을 쓰던 서버가 꺼졌으면 다시 부탁할 수 있게 푼다.
    jdbc.update("UPDATE ad_reels SET status='WRITE_FAILED' WHERE user_id=? AND status='WRITING' AND created_at < ?", userId, LocalDateTime.now().minusMinutes(5));
    return jdbc.query(COLUMNS + "WHERE user_id=? ORDER BY reel_id DESC LIMIT 30", (r, i) -> row(r), userId).stream().map(AdReels::view).toList();
  }

  View one(long userId, long id) {
    return view(row(userId, id));
  }

  /** 대본을 부탁한다. 같은 요청 번호는 한 번만 쓴다. */
  View ask(long userId, String requestId, String academy, String legal, String ask) {
    if (!writer.available()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "지금은 광고를 만들 수 없어요. 잠시 뒤 다시 해 주세요.");
    String text = ask == null ? "" : ask.strip(), name = academy == null ? "" : academy.strip(), last = legal == null ? "" : legal.strip();
    if (text.isEmpty()) throw new IllegalArgumentException("어떤 광고가 필요한지 적어 주세요.");
    if (text.length() > MAX_ASK) throw new IllegalArgumentException("요청은 1,000자까지예요.");
    if (name.isEmpty() || name.length() > 30) throw new IllegalArgumentException("학원 이름을 30자까지 적어 주세요.");
    if (last.length() > 80) throw new IllegalArgumentException("맨 끝 작은 글은 80자까지예요.");
    if (requestId == null || !requestId.matches("[A-Za-z0-9-]{8,64}")) throw new IllegalArgumentException("다시 눌러 주세요.");
    if (points.balance(userId) < PRICE) throw new ResponseStatusException(HttpStatus.CONFLICT, "포인트가 모자랍니다. 충전한 뒤 다시 해 주세요.");
    try {
      jdbc.update("INSERT INTO ad_reels (user_id, request_id, ask, status, created_at) VALUES (?,?,?,'WRITING',?)", userId, requestId, text, LocalDateTime.now());
    } catch (DuplicateKeyException e) {
      return one(userId, id(userId, requestId));
    }
    long id = id(userId, requestId);
    writing.execute(() -> write(id, name, last, text));
    return one(userId, id);
  }

  private long id(long userId, String requestId) {
    return jdbc.queryForObject("SELECT reel_id FROM ad_reels WHERE user_id=? AND request_id=?", Long.class, userId, requestId);
  }

  private void write(long id, String academy, String legal, String ask) {
    try {
      jdbc.update("UPDATE ad_reels SET spec_json=?, status='DRAFT' WHERE reel_id=? AND status='WRITING'", json(writer.write(academy, legal, ask)), id);
    } catch (RuntimeException e) {
      LOG.warn("Ad reel script failed reel={} reason={}", id, e.getClass().getSimpleName());
      jdbc.update("UPDATE ad_reels SET status='WRITE_FAILED' WHERE reel_id=? AND status='WRITING'", id);
    }
  }

  /** 글과 색을 고친다. 만드는 중에는 고칠 수 없다. */
  View edit(long userId, long id, AdReelSpec spec) {
    row(userId, id);
    int done = jdbc.update("UPDATE ad_reels SET spec_json=?, edited_at=? WHERE reel_id=? AND user_id=? AND status IN ('DRAFT','DONE','FAILED')",
        json(AdReelSpec.checked(spec)), LocalDateTime.now(), id, userId);
    if (done == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "영상을 만드는 중이에요. 끝난 뒤 고쳐 주세요.");
    return one(userId, id);
  }

  /** 영상을 만든다. 처음 한 번만 포인트를 쓴다. 이미 만드는 중이면 그대로 둔다. */
  View make(long userId, long id) {
    boolean start = Boolean.TRUE.equals(tx.execute(s -> {
      Row r = jdbc.query(COLUMNS + "WHERE reel_id=? AND user_id=? FOR UPDATE", (q, i) -> row(q), id, userId).stream().findFirst()
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      if (r.status.equals("QUEUED") || r.status.equals("MAKING")) return false;
      if (r.spec == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "대본이 아직 없어요.");
      if (!r.paid) points.spend(userId, PRICE, "adreel:" + id + ":" + r.payNo, "광고 영상 30초");
      jdbc.update("UPDATE ad_reels SET status='QUEUED', paid=TRUE, claimed_at=NULL WHERE reel_id=?", id);
      return true;
    }));
    if (start) making.execute(() -> render(id));
    return one(userId, id);
  }

  void remove(long userId, long id) {
    Row r = row(userId, id);
    if (jdbc.update("DELETE FROM ad_reels WHERE reel_id=? AND status NOT IN ('QUEUED','MAKING')", id) == 0)
      throw new ResponseStatusException(HttpStatus.CONFLICT, "영상을 만드는 중이에요. 끝난 뒤 지워 주세요.");
    if (r.videoKey != null) files.delete(r.videoKey, "VIDEO");
  }

  byte[] still(long userId, long id, int scene) {
    AdReelSpec spec = row(userId, id).spec;
    if (spec == null || scene < 0 || scene >= spec.scenes().size()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return AdReelVideo.still(spec, scene);
  }

  byte[] video(long userId, long id) {
    Row r = row(userId, id);
    if (r.videoKey == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    try {
      return files.readSingleLimited(r.videoKey, "VIDEO", MAX_VIDEO_BYTES);
    } catch (IOException e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "영상을 불러오지 못했어요. 잠시 뒤 다시 눌러 주세요.");
    }
  }

  /** 서버가 꺼져 멈춘 영상을 이어서 만든다. */
  @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
  void resume() {
    jdbc.queryForList("SELECT reel_id FROM ad_reels WHERE (status='QUEUED' AND claimed_at IS NULL) OR (status='MAKING' AND claimed_at < ?)", Long.class,
        LocalDateTime.now().minusMinutes(10)).forEach(id -> making.execute(() -> render(id)));
  }

  void render(long id) {
    LocalDateTime now = LocalDateTime.now();
    if (jdbc.update("UPDATE ad_reels SET status='MAKING', claimed_at=? WHERE reel_id=? AND (status='QUEUED' OR (status='MAKING' AND claimed_at < ?))",
        now, id, now.minusMinutes(10)) == 0) return;
    Row r = jdbc.queryForObject(COLUMNS + "WHERE reel_id=?", (q, i) -> row(q), id);
    try {
      long began = System.nanoTime();
      byte[] made = video.make(r.spec);
      String key = files.saveRaw(r.userId, "ad-reel.mp4", new ByteArrayInputStream(made), made.length);
      if (jdbc.update("UPDATE ad_reels SET status='DONE', video_key=?, made_at=?, edited_at=NULL WHERE reel_id=? AND status='MAKING'", key, LocalDateTime.now(), id) == 0) files.delete(key, "VIDEO");
      else if (r.videoKey != null) files.delete(r.videoKey, "VIDEO");
      LOG.info("Ad reel made reel={} seconds={} bytes={}", id, (System.nanoTime() - began) / 1_000_000_000L, made.length);
    } catch (IOException | RuntimeException e) {
      LOG.warn("Ad reel failed reel={} reason={}", id, e.getClass().getSimpleName());
      failed(r);
    }
  }

  /** 받은 영상이 아직 없으면 포인트를 돌려준다. 예전 영상이 있으면 그대로 두고 다시 만들 수 있게 한다(무료). */
  private void failed(Row r) {
    tx.executeWithoutResult(s -> {
      boolean back = r.videoKey == null;
      if (jdbc.update("UPDATE ad_reels SET status='FAILED', paid=?, pay_no=pay_no+? WHERE reel_id=? AND status='MAKING'", !back, back ? 1 : 0, r.id) == 0) return;
      if (back) points.unspend(r.userId, PRICE, "adreel-back:" + r.id + ":" + r.payNo, "광고 영상 30초 취소", r.userId);
    });
  }

  private Row row(long userId, long id) {
    return jdbc.query(COLUMNS + "WHERE reel_id=? AND user_id=?", (r, i) -> row(r), id, userId).stream().findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  private static Row row(java.sql.ResultSet r) throws java.sql.SQLException {
    String spec = r.getString("spec_json");
    try {
      return new Row(r.getLong("reel_id"), r.getLong("user_id"), r.getString("ask"), spec == null ? null : JSON.readValue(spec, AdReelSpec.class),
          r.getString("status"), r.getBoolean("paid"), r.getInt("pay_no"), r.getString("video_key"), r.getObject("made_at", LocalDateTime.class),
          r.getObject("edited_at", LocalDateTime.class), r.getObject("created_at", LocalDateTime.class));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("ad_reel_spec_unreadable");
    }
  }

  private static View view(Row r) {
    return new View(r.id, r.ask, r.spec, r.status, r.paid, r.videoKey != null, r.videoKey != null && r.editedAt != null,
        r.spec == null ? "" : Integer.toHexString(r.spec.hashCode()), r.createdAt);
  }

  private static String json(AdReelSpec spec) {
    try {
      return JSON.writeValueAsString(spec);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  @PreDestroy
  void stop() {
    writing.shutdownNow();
    making.shutdownNow();
  }
}
