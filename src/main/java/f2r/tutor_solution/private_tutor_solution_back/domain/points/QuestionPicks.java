package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.Loader;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 변형문제 골라 받기(원장 확정 2026-12-31). 교재 → 강 → 지문 → 유형을 고르면 고른 문항만 포인트로 받는다. 한 번 받은 문항은 다시 무료다.
 *
 * <p>문항은 단 하나 폭으로 미리 조판한 PDF 조각이다. 한 강이 PDF 하나이고 문항마다 문제 쪽, 해설 쪽 차례로 두 쪽씩 들어 있다.
 */
@Service
@RequiredArgsConstructor
public class QuestionPicks {
  static final int MAX_ITEMS = 100;
  private static final Pattern KEY = Pattern.compile("([1-9]\\d?)-([A-Z_]+)");

  /** 유형 이름. 화면과 파일에 이 차례로 나온다. */
  enum Type {
    ORDER("순서", false), INSERT("문장 삽입", false), BLANK("빈칸", false), VOCAB("어휘", false), GRAMMAR("어법", false),
    TITLE("제목", false), MEANING("밑줄 뜻", false), SUMMARY("요약문", false), WRITE("배열 영작", true), FIX("틀린 곳 고치기", true);

    final String label;
    final boolean written;

    Type(String label, boolean written) {
      this.label = label;
      this.written = written;
    }
  }

  private record Item(long id, long unitId, String book, int unitNo, int price, boolean visible, int passage, Type type, int pageNo) {}

  private final JdbcTemplate jdbc;
  private final PointService points;

  /** 회원에게 보이는 강이 하나라도 있으면 메뉴를 보인다. */
  @Transactional(readOnly = true)
  public boolean open() {
    return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM question_units WHERE visible)", Boolean.class));
  }

  /** 고르는 화면에 필요한 전부. 숨긴 강은 관리자에게만 보인다. */
  @Transactional(readOnly = true)
  public Map<String, Object> shelf(long userId, boolean admin) {
    Set<Long> owned = new HashSet<>(jdbc.queryForList("SELECT item_id FROM question_owned WHERE user_id=?", Long.class, userId));
    var units = new LinkedHashMap<Long, Map<String, Object>>();
    for (Item i : items("WHERE u.visible OR ?", admin)) {
      var unit = units.computeIfAbsent(i.unitId(), id -> {
        var made = new LinkedHashMap<String, Object>();
        made.put("id", id);
        made.put("book", i.book());
        made.put("no", i.unitNo());
        made.put("price", i.price());
        made.put("visible", i.visible());
        made.put("items", new ArrayList<Map<String, Object>>());
        return made;
      });
      @SuppressWarnings("unchecked")
      var list = (List<Map<String, Object>>) unit.get("items");
      list.add(Map.of("id", i.id(), "passage", i.passage(), "type", i.type().name(), "owned", owned.contains(i.id())));
    }
    return Map.of("balance", points.balance(userId), "units", units.values(),
        "types", java.util.Arrays.stream(Type.values()).map(t -> Map.of("code", t.name(), "label", t.label, "written", t.written)).toList());
  }

  /** 아직 받지 않은 문항 값만 한 번에 뺀다. 화면에서 본 값과 다르면 빼지 않는다. */
  @Transactional
  public void buy(long userId, Collection<Long> ids, int expected, boolean admin) {
    points.lock(userId);
    var fresh = chosen(ids, admin).stream().filter(i -> !owns(userId, i.id())).toList();
    int price = fresh.stream().mapToInt(Item::price).sum();
    if (price != expected) throw new ResponseStatusException(HttpStatus.CONFLICT, "값이 바뀌었습니다. 화면을 새로 고쳐 다시 골라 주세요.");
    if (fresh.isEmpty()) return;
    if (price > 0) points.spend(userId, price, "PICK:" + userId + ":" + UUID.randomUUID(), "변형문제 " + fresh.size() + "문항");
    var now = LocalDateTime.now(Clock.systemUTC());
    jdbc.batchUpdate("INSERT INTO question_owned (user_id, item_id, created_at) VALUES (?, ?, ?)",
        fresh.stream().map(i -> new Object[] {userId, i.id(), now}).toList());
  }

  /** 받은 문항만 모아 문제와 해설을 한 파일로 만든다. */
  @Transactional(readOnly = true)
  public PointService.Download paper(long userId, Collection<Long> ids, boolean admin) {
    var picked = chosen(ids, admin);
    if (!admin && picked.stream().anyMatch(i -> !owns(userId, i.id()))) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    var sources = new HashMap<Long, byte[]>();
    picked.forEach(i -> sources.computeIfAbsent(i.unitId(),
        id -> jdbc.queryForObject("SELECT pdf FROM question_units WHERE unit_id=?", byte[].class, id)));
    String book = picked.stream().map(Item::book).distinct().collect(Collectors.joining(", "));
    try {
      var made = QuestionPickPdf.render(book, sources, picked.stream()
          .map(i -> new QuestionPickPdf.Strip(i.unitId(), i.pageNo(), i.unitNo() + "강 " + i.passage() + "번 " + i.type().label)).toList());
      return new PointService.Download(book + " 변형문제 " + picked.size() + "문항.pdf", "application/pdf", made);
    } catch (IOException e) {
      throw new IllegalStateException("변형문제 파일을 만들지 못했습니다.", e);
    }
  }

  /**
   * 한 강을 숨긴 채로 넣는다. 같은 교재·강이면 파일을 바꾸고 보임 상태는 그대로 둔다. 회원이 이미 받았을 수 있어 전에 있던 문항은 빠질 수 없다.
   *
   * @param keys PDF에 들어 있는 차례대로 {@code 지문-유형}. 예: {@code 1-ORDER,1-INSERT}
   */
  @Transactional
  public Map<String, Object> save(long adminId, int grade, String book, int unitNo, int price, List<String> keys, byte[] pdf) {
    if (grade < 7 || grade > 12 || book.isBlank() || book.length() > 80 || unitNo < 1 || unitNo > 99 || price < 0 || price > 1_000) {
      throw bad("grade_7_12, book_1_80, unit_1_99, price_0_1000");
    }
    var parsed = new LinkedHashMap<String, Integer>();
    for (String key : keys) {
      var m = KEY.matcher(key);
      if (!m.matches() || java.util.Arrays.stream(Type.values()).noneMatch(t -> t.name().equals(m.group(2)))) throw bad("bad_item: " + key);
      if (parsed.put(key, parsed.size() * 2) != null) throw bad("same_item_twice: " + key);
    }
    if (parsed.isEmpty()) throw bad("items_required");
    checkStrips(pdf, parsed.size() * 2);
    jdbc.update("""
        INSERT INTO question_units (grade, book, unit_no, price, pdf, created_by, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?) AS n
        ON DUPLICATE KEY UPDATE grade=n.grade, price=n.price, pdf=n.pdf, updated_at=n.updated_at
        """, grade, book, unitNo, price, pdf, adminId, LocalDateTime.now(Clock.systemUTC()));
    long unitId = jdbc.queryForObject("SELECT unit_id FROM question_units WHERE book=? AND unit_no=?", Long.class, book, unitNo);
    var missing = new LinkedHashSet<>(jdbc.queryForList("SELECT CONCAT(passage, '-', type) FROM question_items WHERE unit_id=?", String.class, unitId));
    missing.removeAll(parsed.keySet());
    if (!missing.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "missing_items: " + String.join(",", missing));
    parsed.forEach((key, page) -> {
      int dash = key.indexOf('-');
      jdbc.update("INSERT INTO question_items (unit_id, passage, type, page_no) VALUES (?, ?, ?, ?) AS n ON DUPLICATE KEY UPDATE page_no=n.page_no",
          unitId, Integer.parseInt(key.substring(0, dash)), key.substring(dash + 1), page);
    });
    return Map.of("unitId", unitId, "items", parsed.size(),
        "visible", jdbc.queryForObject("SELECT visible FROM question_units WHERE unit_id=?", Boolean.class, unitId));
  }

  @Transactional
  public void show(long unitId, boolean visible) {
    if (jdbc.queryForList("SELECT unit_id FROM question_units WHERE unit_id=?", unitId).isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    jdbc.update("UPDATE question_units SET visible=? WHERE unit_id=?", visible, unitId);
  }

  private static void checkStrips(byte[] pdf, int pages) {
    try (var doc = Loader.loadPDF(pdf)) {
      if (doc.getNumberOfPages() != pages) throw bad("pages_must_be_" + pages);
      for (var page : doc.getPages()) {
        var box = page.getMediaBox();
        if (box.getWidth() > QuestionPickPdf.COLUMN + 1 || box.getHeight() > QuestionPickPdf.MAX_STRIP) throw bad("strip_too_large");
      }
    } catch (IOException e) {
      throw bad("pdf_only");
    }
  }

  private List<Item> chosen(Collection<Long> ids, boolean admin) {
    var wanted = new LinkedHashSet<>(ids);
    if (wanted.isEmpty() || wanted.contains(null)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "문제를 골라 주세요.");
    if (wanted.size() > MAX_ITEMS) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "한 번에 " + MAX_ITEMS + "문항까지 받을 수 있습니다.");
    var args = new ArrayList<Object>(wanted);
    args.add(admin);
    var found = items("WHERE i.item_id IN (" + "?,".repeat(wanted.size() - 1) + "?) AND (u.visible OR ?)", args.toArray());
    if (found.size() != wanted.size()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return found;
  }

  private List<Item> items(String where, Object... args) {
    return jdbc.query("SELECT i.item_id, i.unit_id, u.book, u.unit_no, u.price, u.visible, i.passage, i.type, i.page_no"
            + " FROM question_items i JOIN question_units u ON u.unit_id=i.unit_id " + where + " ORDER BY u.book, u.unit_no, i.passage, i.page_no",
        (rs, n) -> new Item(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getInt(4), rs.getInt(5), rs.getBoolean(6), rs.getInt(7),
            Type.valueOf(rs.getString(8)), rs.getInt(9)), args);
  }

  private boolean owns(long userId, long itemId) {
    return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM question_owned WHERE user_id=? AND item_id=?)", Boolean.class, userId, itemId));
  }

  private static ResponseStatusException bad(String reason) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
  }
}
