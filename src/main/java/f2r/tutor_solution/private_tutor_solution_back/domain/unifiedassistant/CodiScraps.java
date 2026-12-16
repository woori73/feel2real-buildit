package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneKeeper;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 코디 스크랩(원장 2026-12-16 「인스타·스레드·유튜브에서 좋은 글을 시키면 캡처해서 기억」).
 * 휴대폰 작업이 화면 캡처와 요약을 남기고({@link PhoneKeeper}), 대화가 「저장한 글」을 물으면 맞는 것을 찾아 붙인다.
 */
@Service
public class CodiScraps implements PhoneKeeper {
  static final int TITLE_LIMIT = 200;
  static final int SUMMARY_LIMIT = 4000;
  /** 코디가 만든 문서 본문 한도(TEXT 열 64KB 안). */
  static final int DOCUMENT_LIMIT = 20_000;
  static final String DOCUMENT_APP = "코디 문서";
  /** 화면 사진은 이 크기까지만 남긴다(넘으면 글만). */
  static final int IMAGE_LIMIT = 900_000;
  static final int RECALL_LIMIT = 5;
  static final String RECALL_HEADER = "\n[코디 스크랩] 원장님이 휴대폰 화면에서 기억해 두라고 한 글의 요약(최근 것부터).\n";
  private static final Pattern ASKS = Pattern.compile(
      ".*(스크랩|저장한|저장해 ?둔|기억해 ?둔|기억한|캡처|캡쳐|모아 ?둔|요약해 ?둔|담아 ?둔|지난번에? 본).*");
  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

  public record Item(String id, String app, String title, String summary, boolean image, Instant createdAt) {}

  private final CodiScrapRepository scraps;
  private final CodiScrapImageRepository images;
  private final InstantSource clock;
  private final ObjectMapper json;

  CodiScraps(CodiScrapRepository scraps, CodiScrapImageRepository images, InstantSource clock, ObjectMapper json) {
    this.scraps = scraps;
    this.images = images;
    this.clock = clock;
    this.json = json;
  }

  @Override
  @Transactional
  public boolean keep(long userId, long academyId, String app, String title, String summary, byte[] image) {
    return save(userId, academyId, app, title, clip(summary, SUMMARY_LIMIT), image) != null;
  }

  /** 코디가 쓴 문서(요약·정리)를 남기고 id를 준다. 본문이 비면 빈 값. 한글 파일은 {@link #hwpx}로 받는다. */
  @Transactional
  public Optional<String> document(long userId, long academyId, String title, String body) {
    return Optional.ofNullable(save(userId, academyId, DOCUMENT_APP, title, clip(body, DOCUMENT_LIMIT), null));
  }

  /** 내 스크랩·문서 한 건을 한글(HWPX) 파일로. 남의 것이거나 없으면 빈 값. */
  @Transactional(readOnly = true)
  public Optional<Document> hwpx(long userId, long academyId, String id) {
    return scraps.findById(id).filter(s -> s.ownerId == userId && s.academyId == academyId)
        .map(s -> new Document(fileName(s.title), CodiHwpx.build(s.title, s.summary)));
  }

  public record Document(String fileName, byte[] bytes) {}

  /** 파일 이름: 제목에서 쓸 수 없는 글자를 빼고 .hwpx. */
  public static String fileName(String title) {
    String t = title == null ? "" : title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("\\s+", " ").strip();
    if (t.length() > 60) t = t.substring(0, 60).strip();
    return (t.isEmpty() ? "코디 문서" : t) + ".hwpx";
  }

  private String save(long userId, long academyId, String app, String title, String text, byte[] image) {
    if (text.isBlank()) return null;
    var scrap = new CodiScrap();
    scrap.id = UUID.randomUUID().toString();
    scrap.ownerId = userId;
    scrap.academyId = academyId;
    scrap.sourceApp = clip(app, 120);
    scrap.title = titleOf(title, text);
    scrap.summary = text;
    boolean withImage = image != null && image.length > 0 && image.length <= IMAGE_LIMIT;
    scrap.hasImage = withImage;
    scrap.createdAt = clock.instant();
    scraps.save(scrap);
    if (withImage) {
      var photo = new CodiScrapImage();
      photo.scrapId = scrap.id;
      photo.jpeg = image;
      images.save(photo);
    }
    return scrap.id;
  }

  /** 최근 스크랩 목록(사진은 빼고 있는지만). */
  @Transactional(readOnly = true)
  public List<Item> list(long userId, long academyId) {
    return scraps.findTop200ByOwnerIdAndAcademyIdOrderByCreatedAtDesc(userId, academyId).stream().map(CodiScraps::item).toList();
  }

  @Transactional(readOnly = true)
  public Optional<byte[]> image(long userId, long academyId, String id) {
    return scraps.findById(id).filter(s -> s.ownerId == userId && s.academyId == academyId)
        .flatMap(s -> images.findById(s.id)).map(photo -> photo.jpeg);
  }

  @Transactional
  public boolean delete(long userId, long academyId, String id) {
    var found = scraps.findById(id).filter(s -> s.ownerId == userId && s.academyId == academyId);
    found.ifPresent(s -> {
      images.deleteById(s.id);
      scraps.delete(s);
    });
    return found.isPresent();
  }

  /** 대화 질문에 붙일 스크랩 자료(물은 게 아니거나 없으면 빈 글). */
  @Transactional(readOnly = true)
  public String recall(long userId, long academyId, String question) {
    if (!asks(question)) return "";
    var picked = pick(list(userId, academyId), question);
    if (picked.isEmpty()) return "";
    var rows = new ArrayList<Map<String, String>>();
    for (var item : picked) {
      var row = new LinkedHashMap<String, String>();
      row.put("날짜", item.createdAt().atZone(SEOUL).toLocalDate().toString());
      row.put("앱", item.app() == null ? "" : item.app());
      row.put("제목", item.title());
      row.put("요약", clip(item.summary(), SUMMARY_LIMIT));
      rows.add(row);
    }
    try {
      return RECALL_HEADER + json.writeValueAsString(rows);
    } catch (Exception e) {
      return "";
    }
  }

  /** 저장해 둔 글을 묻는 말인가. */
  static boolean asks(String question) {
    return question != null && ASKS.matcher(question.replace('\n', ' ')).matches();
  }

  /** 질문의 낱말이 제목·요약·앱에 들어 있는 것부터, 없으면 최근 것부터 몇 개. */
  static List<Item> pick(List<Item> items, String question) {
    var words = Arrays.stream(question.split("[\\s,.!?·「」『』\"']+"))
        .map(w -> w.replaceAll("(에서|에게|으로|이랑|하고|이나|은|는|이|가|을|를|에|의|도|로|와|과)$", ""))
        .filter(w -> w.length() >= 2 && !ASKS.matcher(w).matches()).toList();
    var scored = new ArrayList<Map.Entry<Item, Integer>>();
    for (var item : items) {
      String hay = (item.title() + " " + item.summary() + " " + (item.app() == null ? "" : item.app())).toLowerCase(Locale.ROOT);
      int hits = 0;
      for (var w : words) if (hay.contains(w.toLowerCase(Locale.ROOT))) hits++;
      scored.add(Map.entry(item, hits));
    }
    boolean anyHit = scored.stream().anyMatch(e -> e.getValue() > 0);
    return scored.stream()
        .filter(e -> !anyHit || e.getValue() > 0)
        .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
        .limit(RECALL_LIMIT).map(Map.Entry::getKey).toList();
  }

  static String titleOf(String title, String summary) {
    String t = clip(title, TITLE_LIMIT);
    if (!t.isBlank()) return t;
    String first = summary.strip().split("\n", 2)[0];
    return clip(first, 60);
  }

  static String clip(String text, int limit) {
    if (text == null) return "";
    String t = text.strip();
    return t.length() <= limit ? t : t.substring(0, limit);
  }

  private static Item item(CodiScrap s) {
    return new Item(s.id, s.sourceApp, s.title, s.summary, s.hasImage, s.createdAt);
  }
}
