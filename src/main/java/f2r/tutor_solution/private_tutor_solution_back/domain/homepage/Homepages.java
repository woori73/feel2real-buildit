package f2r.tutor_solution.private_tutor_solution_back.domain.homepage;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.dto.AcademyPageSettingsUpdateRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.dto.AcademyResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyPageSettings;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyWorkingCopyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyWorkingCopyService.State;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.image.ImageSanitizer;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import jakarta.annotation.PreDestroy;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.concurrent.DelegatingSecurityContextRunnable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * 원장 앱의 「홈페이지 만들기」. 말 한마디 → 작업본에 저장 → 미리 보기 → 발행. 공개 홈페이지는 {@link #publish}에서만 바뀐다.
 *
 * <p>만들기와 말로 고치기는 포인트를 쓰고, 못 만들면 바로 돌려준다. 모양·색·사진·되돌리기·발행은 무료다.
 */
@Service
public class Homepages {
  /** builderDraft에 담는 칸 이름. */
  public static final String KEY = "pageJson";
  static final int MAKE_PRICE = 1_000, EDIT_PRICE = 50, MAX_ASK = 2_000;
  private static final int STALE_MINUTES = 6;
  private static final Logger LOG = LoggerFactory.getLogger(Homepages.class);
  /** AI에게 함께 보내는 예전 홈페이지 글. 이미 확인된 사실이라 다시 적지 않아도 된다. */
  private static final Map<String, String> KNOWN = Map.of("principalName", "원장", "principalCareer", "원장 약력", "principalDesc", "원장 소개",
      "monthlyTuition", "월 수강료", "operationYears", "가르친 기간", "introFeatures", "특징", "philosophyItem1", "가르치는 방식 1", "philosophyItem2", "가르치는 방식 2");

  public record Job(long id, String kind, String status, String note) {}

  public record View(boolean open, int points, int makePrice, int editPrice, String academy, String url, String address, boolean ownAddress, boolean published,
      boolean changed, long revision, HomepageSpec page, List<String> photos, Job job, boolean undo) {}

  private final JdbcTemplate jdbc;
  private final TransactionTemplate tx;
  private final PointService points;
  private final HomepageWriter writer;
  private final AcademyService academies;
  private final AcademyWorkingCopyService drafts;
  private final FileStorage files;
  private final ImageSanitizer images;
  private final ExecutorService working = Executors.newVirtualThreadPerTaskExecutor();

  Homepages(JdbcTemplate jdbc, TransactionTemplate tx, PointService points, HomepageWriter writer, AcademyService academies, AcademyWorkingCopyService drafts, FileStorage files, ImageSanitizer images) {
    this.jdbc = jdbc;
    this.tx = tx;
    this.points = points;
    this.writer = writer;
    this.academies = academies;
    this.drafts = drafts;
    this.files = files;
    this.images = images;
  }

  View view(AuthenticatedPrincipal p) {
    rescue(p.userId());
    AcademyResponse academy = academies.getMine(p).orElse(null);
    Job job = jdbc.query("SELECT job_id, kind, status, note FROM homepage_jobs WHERE user_id=? ORDER BY job_id DESC LIMIT 1",
        (r, i) -> new Job(r.getLong(1), r.getString(2), r.getString(3), r.getString(4)), p.userId()).stream().findFirst().orElse(null);
    if (academy == null) return new View(writer.available(), points.balance(p.userId()), MAKE_PRICE, EDIT_PRICE, null, null, "", false, false, false, 0, null, tokens(p.userId()), job, false);
    State draft = drafts.open(p);
    HomepageSpec page = page(draft.pageSettings());
    boolean own = !AcademyService.isTemporaryHandle(academy.handle()), published = academy.status().name().equals("PUBLISHED");
    return new View(writer.available(), points.balance(p.userId()), MAKE_PRICE, EDIT_PRICE, academy.name(), academy.publicUrl(), own ? academy.handle() : page == null ? "" : page.address(), own,
        published, draft.dirty() || !published, draft.revision(), page, tokens(p.userId()), job, page != null && undoable(p.userId()) != null);
  }

  /** 만들기 또는 말로 고치기. 같은 요청 번호는 한 번만 받는다. */
  View ask(AuthenticatedPrincipal p, String requestId, boolean fresh, String ask) {
    long user = p.userId();
    String text = ask == null ? "" : ask.strip();
    if (!writer.available()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "지금은 만들 수 없어요. 잠시 뒤 다시 해 주세요.");
    if (text.isEmpty()) throw new IllegalArgumentException(fresh ? "어떤 학원인지 적어 주세요." : "무엇을 고칠지 적어 주세요.");
    if (text.length() > MAX_ASK) throw new IllegalArgumentException("2,000자까지 적을 수 있어요.");
    if (requestId == null || !requestId.matches("[A-Za-z0-9-]{8,64}")) throw new IllegalArgumentException("다시 눌러 주세요.");
    AcademyResponse academy = mine(p);
    HomepageSpec now = page(drafts.open(p).pageSettings());
    if (!fresh && now == null) throw new IllegalArgumentException("먼저 홈페이지를 만들어 주세요.");
    rescue(user);
    int price = fresh ? MAKE_PRICE : EDIT_PRICE;
    Long id = tx.execute(s -> {
      jdbc.queryForObject("SELECT user_id FROM users WHERE user_id=? FOR UPDATE", Long.class, user); // 같은 사람이 두 번 눌러도 차례로 본다.
      if (jdbc.queryForObject("SELECT COUNT(*) FROM homepage_jobs WHERE user_id=? AND request_id=?", Integer.class, user, requestId) > 0) return null;
      if (jdbc.queryForObject("SELECT COUNT(*) FROM homepage_jobs WHERE user_id=? AND status='WRITING'", Integer.class, user) > 0)
        throw new ResponseStatusException(HttpStatus.CONFLICT, "지금 만드는 중이에요. 끝난 뒤 다시 눌러 주세요.");
      if (points.balance(user) < price) throw new ResponseStatusException(HttpStatus.CONFLICT, "포인트가 모자랍니다. 충전한 뒤 다시 해 주세요.");
      try {
        jdbc.update("INSERT INTO homepage_jobs (user_id, request_id, kind, ask, price, status, before_json, created_at) VALUES (?,?,?,?,?,'WRITING',?,?)",
            user, requestId, fresh ? "MAKE" : "EDIT", text, price, now == null ? null : now.json(), LocalDateTime.now());
      } catch (DuplicateKeyException e) {
        return null;
      }
      long made = jdbc.queryForObject("SELECT job_id FROM homepage_jobs WHERE user_id=? AND request_id=?", Long.class, user, requestId);
      points.spend(user, price, "homepage:" + made, fresh ? "홈페이지 만들기" : "홈페이지 고치기");
      return made;
    });
    // 작업본 저장이 로그인한 사람을 확인하므로, 뒤에서 쓰는 일에도 로그인 정보를 이어 준다.
    if (id != null) working.execute(new DelegatingSecurityContextRunnable(() -> write(p, id, facts(academy), text, fresh ? null : now, price)));
    return view(p);
  }

  private void write(AuthenticatedPrincipal p, long id, String facts, String ask, HomepageSpec now, int price) {
    try {
      List<String> tokens = new ArrayList<>();
      List<byte[]> photos = new ArrayList<>();
      for (String token : tokens(p.userId())) {
        photos.add(small(photo(token)));
        tokens.add(token);
      }
      HomepageWriter.Written w = writer.write(facts, ask, now, tokens, photos);
      tx.executeWithoutResult(s -> {
        if (jdbc.update("UPDATE homepage_jobs SET status='DONE', note=? WHERE job_id=? AND status='WRITING'", w.note(), id) == 0) return; // 늦게 온 답은 버린다(이미 돌려줬다).
        // 쓰는 동안 사진을 지웠을 수 있다. 남아 있는 사진만 쓴다.
        List<String> left = tokens(p.userId());
        HomepageSpec made = w.spec().photos(t -> left.contains(t) ? t : "", List.of());
        save(p, HomepageSpec.checked(made.photos(t -> t, rest(made, left))));
      });
    } catch (IOException | RuntimeException e) {
      LOG.warn("Homepage failed job={} reason={}", id, e.getClass().getSimpleName());
      failed(p.userId(), id, price);
    }
  }

  private void failed(long user, long id, int price) {
    tx.executeWithoutResult(s -> {
      if (jdbc.update("UPDATE homepage_jobs SET status='FAILED' WHERE job_id=? AND status='WRITING'", id) > 0)
        points.unspend(user, price, "homepage-back:" + id, "홈페이지 만들기 취소", user);
    });
  }

  /** 쓰던 서버가 꺼졌으면 포인트를 돌려주고 다시 누를 수 있게 한다. */
  private void rescue(long user) {
    jdbc.query("SELECT job_id, price FROM homepage_jobs WHERE user_id=? AND status='WRITING' AND created_at < ?",
        (r, i) -> new long[] {r.getLong(1), r.getInt(2)}, user, LocalDateTime.now().minusMinutes(STALE_MINUTES)).forEach(j -> failed(user, j[0], (int) j[1]));
  }

  /** 모양과 색만 바꾼다(무료). */
  View dress(AuthenticatedPrincipal p, String look, String color) {
    if (look != null && !HomepageSpec.LOOKS.contains(look) || color != null && !HomepageSpec.COLORS.contains(color)) throw new IllegalArgumentException("없는 모양이에요.");
    save(p, current(p).dressed(look, color));
    return view(p);
  }

  /** 마지막으로 말한 것을 되돌린다. 처음 만든 것은 되돌리지 않는다. */
  View undo(AuthenticatedPrincipal p) {
    Long id = undoable(p.userId());
    if (id == null) throw new IllegalArgumentException("되돌릴 것이 없어요.");
    tx.executeWithoutResult(s -> {
      HomepageSpec before = HomepageSpec.read(jdbc.queryForObject("SELECT before_json FROM homepage_jobs WHERE job_id=?", String.class, id));
      List<String> left = tokens(p.userId());
      HomepageSpec kept = before.photos(t -> left.contains(t) ? t : "", List.of());
      jdbc.update("UPDATE homepage_jobs SET status='UNDONE' WHERE job_id=?", id);
      save(p, HomepageSpec.checked(kept.photos(t -> t, rest(kept, left))));
    });
    return view(p);
  }

  private Long undoable(long user) {
    return jdbc.query("SELECT job_id FROM homepage_jobs WHERE user_id=? AND status='DONE' AND before_json IS NOT NULL ORDER BY job_id DESC LIMIT 1", (r, i) -> r.getLong(1), user).stream().findFirst().orElse(null);
  }

  View addPhotos(AuthenticatedPrincipal p, List<MultipartFile> photos) throws IOException {
    mine(p);
    if (photos == null || photos.isEmpty()) throw new IllegalArgumentException("사진을 골라 주세요.");
    if (tokens(p.userId()).size() + photos.size() > HomepageSpec.MAX_PHOTOS) throw new IllegalArgumentException("사진은 " + HomepageSpec.MAX_PHOTOS + "장까지 넣을 수 있어요.");
    for (MultipartFile f : photos) {
      byte[] jpeg;
      try {
        jpeg = images.reencodeToJpeg(f); // 찍은 곳 같은 숨은 정보가 여기서 빠진다.
      } catch (IOException e) {
        throw new IllegalArgumentException("열 수 없는 사진이 있어요. 다른 사진을 골라 주세요.");
      }
      String key = files.saveImage(p.userId(), "homepage.jpg", jpeg);
      jdbc.update("INSERT INTO homepage_photos (user_id, token, storage_key, created_at) VALUES (?,?,?,?)", p.userId(), UUID.randomUUID().toString().replace("-", ""), key, LocalDateTime.now());
    }
    regallery(p);
    return view(p);
  }

  /** 사진을 뺀다. 발행된 홈페이지가 쓰는 사진 파일은 남겨 두어, 다시 발행하기 전까지 화면이 비지 않게 한다. */
  View removePhoto(AuthenticatedPrincipal p, String token) {
    if (jdbc.update("UPDATE homepage_photos SET removed=TRUE WHERE token=? AND user_id=?", token, p.userId()) == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    regallery(p);
    return view(p);
  }

  private void regallery(AuthenticatedPrincipal p) {
    HomepageSpec now = page(drafts.open(p).pageSettings());
    if (now == null) return;
    List<String> left = tokens(p.userId());
    HomepageSpec kept = now.photos(t -> left.contains(t) ? t : "", List.of());
    save(p, HomepageSpec.checked(kept.photos(t -> t, rest(kept, left))));
  }

  byte[] photo(String token) throws IOException {
    String key = jdbc.queryForList("SELECT storage_key FROM homepage_photos WHERE token=?", String.class, token).stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    return files.readPage(key, "IMAGE", 0);
  }

  /** 공개한다. 임시 주소를 쓰던 학원은 이때 주소를 정한다. */
  View publish(AuthenticatedPrincipal p, long revision, String address, boolean force) {
    tx.executeWithoutResult(s -> {
      current(p);
      AcademyResponse academy = mine(p);
      if (AcademyService.isTemporaryHandle(academy.handle())) academies.chooseAddress(p, address);
      drafts.publish(p, revision, force);
      academies.publishIfDraft(p);
    });
    return view(p);
  }

  private AcademyResponse mine(AuthenticatedPrincipal p) {
    return academies.getMine(p).orElseThrow(() -> new IllegalArgumentException("학원 이름을 먼저 등록해 주세요."));
  }

  private HomepageSpec current(AuthenticatedPrincipal p) {
    HomepageSpec now = page(drafts.open(p).pageSettings());
    if (now == null) throw new IllegalArgumentException("먼저 홈페이지를 만들어 주세요.");
    return now;
  }

  private void save(AuthenticatedPrincipal p, HomepageSpec spec) {
    Map<String, String> patch = new HashMap<>();
    patch.put(KEY, spec.json());
    drafts.save(p, drafts.open(p).revision(), null, new AcademyPageSettingsUpdateRequest(null, null, null, null, null, null, null, patch));
  }

  private static HomepageSpec page(AcademyPageSettings settings) {
    String json = settings == null || settings.builderDraft() == null ? null : settings.builderDraft().get(KEY);
    return json == null || json.isBlank() ? null : HomepageSpec.read(json);
  }

  private List<String> tokens(long user) {
    return jdbc.queryForList("SELECT token FROM homepage_photos WHERE user_id=? AND removed=FALSE ORDER BY photo_id", String.class, user);
  }

  private static List<String> rest(HomepageSpec spec, List<String> all) {
    return all.stream().filter(t -> !spec.placed().contains(t)).toList();
  }

  static String facts(AcademyResponse a) {
    StringBuilder b = new StringBuilder("학원 이름: ").append(a.name());
    if (a.regions() != null && !a.regions().isEmpty()) b.append("\n지역: ").append(a.regions().stream().map(r -> r.displayName()).filter(d -> d != null && !d.contains("미정")).collect(Collectors.joining(", ")));
    if (a.subjects() != null && !a.subjects().isEmpty()) b.append("\n과목: ").append(a.subjects().stream().map(s -> s.nameKo()).collect(Collectors.joining(", ")));
    AcademyPageSettings s = a.pageSettings();
    if (s != null && s.businessInfo() != null) {
      line(b, "전화", s.businessInfo().phone());
      line(b, "주소", s.businessInfo().address());
      line(b, "대표", s.businessInfo().representative());
    }
    if (s != null && s.builderDraft() != null) KNOWN.keySet().stream().sorted().forEach(k -> line(b, KNOWN.get(k), s.builderDraft().get(k)));
    if (a.lessons() != null) a.lessons().stream().limit(12).forEach(l -> line(b, "수업 " + l.name(), l.description()));
    return b.toString();
  }

  private static void line(StringBuilder b, String name, String value) {
    if (value != null && !value.isBlank()) b.append('\n').append(name).append(": ").append(value.strip());
  }

  /** AI에게 보일 작은 사진(긴 변 800px). */
  static byte[] small(byte[] jpeg) throws IOException {
    BufferedImage in = ImageIO.read(new ByteArrayInputStream(jpeg));
    if (in == null) throw new IOException("photo");
    double k = Math.min(1, 800d / Math.max(in.getWidth(), in.getHeight()));
    BufferedImage out = new BufferedImage(Math.max(1, (int) (in.getWidth() * k)), Math.max(1, (int) (in.getHeight() * k)), BufferedImage.TYPE_INT_RGB);
    var g = out.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.drawImage(in, 0, 0, out.getWidth(), out.getHeight(), null);
    g.dispose();
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    ImageIO.write(out, "jpg", bytes);
    return bytes.toByteArray();
  }

  @PreDestroy
  void stop() {
    working.shutdownNow();
  }
}
