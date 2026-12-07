package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.text.Normalizer;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
class CodiMemory {
  enum Category {
    OWNER("원장 습관·일정", true),
    STUDENT("학생 특징·학습 기록", true),
    CONTACT("학부모 연락처", false),
    ACCOUNT("계좌 정보", false);
    final String label;
    final boolean initial;

    Category(String label, boolean initial) {
      this.label = label;
      this.initial = initial;
    }

    boolean sensitive() {
      return this == CONTACT || this == ACCOUNT;
    }
  }

  static final String NOTICE = "Claude API(해외 서버)로 전송되며 학습에는 쓰이지 않습니다";
  static final String OMITTED = "기억 설정에 따라 내용을 보관하지 않았습니다.";
  private static final Pattern RESIDENT =
      Pattern.compile(
          "(?<![0-9])(?:[0-9][\\p{Z}\\s.‐‑–—-]*){6}[0-9](?:[\\p{Z}\\s.‐‑–—-]*[0-9]){6}(?![0-9])");
  private static final Pattern BANK =
      Pattern.compile("계좌|예금주|통장|은행|(?<!\\d)(?:\\d[- .]?){10,16}(?!\\d)");
  private static final Pattern CONTACT =
      Pattern.compile("연락처|전화번호|휴대폰 번호|(?:01[0-9]|\\+82[- .]?1[0-9])(?:[- .]*\\d){7,8}");
  private static final Pattern STUDENT =
      Pattern.compile("학생|수업|학습|숙제|채점|출석|결석|등원|하원|성적|약점|학년|어머[님니]|학부모");
  private final JdbcTemplate db;
  private final CodiMemoryVault vault;

  static String clean(String text) {
    return RESIDENT
        .matcher(Normalizer.normalize(Objects.toString(text, ""), Normalizer.Form.NFKC))
        .replaceAll("[개인번호 가림]");
  }

  static Category category(String text) {
    if (CONTACT.matcher(text).find()) return Category.CONTACT;
    if (BANK.matcher(text).find()) return Category.ACCOUNT;
    return STUDENT.matcher(text).find() ? Category.STUDENT : Category.OWNER;
  }

  static EnumSet<Category> tags(String question, String answer) {
    String both = question + " " + answer;
    var tags = EnumSet.noneOf(Category.class);
    if (both.matches("(?s).*(내 일정|원장|매일|습관|내일.{0,20}회의|내가|나는|저는).*")) tags.add(Category.OWNER);
    if (STUDENT.matcher(both).find()) tags.add(Category.STUDENT);
    if (CONTACT.matcher(both).find()) tags.add(Category.CONTACT);
    if (BANK.matcher(CONTACT.matcher(both).replaceAll("")).find()) tags.add(Category.ACCOUNT);
    // Ambiguous conversation may describe either the owner or a student.
    if (tags.isEmpty()) tags.addAll(EnumSet.of(Category.OWNER, Category.STUDENT));
    return tags;
  }

  static EnumSet<Category> decode(String stored) {
    var tags = EnumSet.noneOf(Category.class);
    for (var value : stored.split(",")) tags.add(Category.valueOf(value));
    return tags;
  }

  record Option(Category category, String label, boolean enabled) {}

  record Entry(String question, String answer) {}

  String room(long owner, long academy, boolean lock) {
    if (lock)
      db.update(
          "INSERT INTO codi_agent_rooms(id,owner_id,academy_id) VALUES (?,?,?) ON DUPLICATE KEY"
              + " UPDATE id=id",
          UUID.randomUUID().toString(),
          owner,
          academy);
    return db
        .query(
            "SELECT id FROM codi_agent_rooms WHERE owner_id=? AND academy_id=?"
                + (lock ? " FOR UPDATE" : ""),
            (r, n) -> r.getString(1),
            owner,
            academy)
        .stream()
        .findFirst()
        .orElse(null);
  }

  EnumMap<Category, Boolean> settings(String room) {
    var values = new EnumMap<Category, Boolean>(Category.class);
    for (var c : Category.values()) values.put(c, c.initial);
    if (room != null)
      db.query(
          "SELECT p.category,p.enabled FROM codi_memory_preferences p JOIN (SELECT category,MAX(id)"
              + " id FROM codi_memory_preferences WHERE room_id=? GROUP BY category) latest ON"
              + " latest.id=p.id",
          r -> {
            values.put(Category.valueOf(r.getString(1)), r.getBoolean(2));
          },
          room);
    return values;
  }

  List<Option> options(long owner, long academy) {
    return settings(room(owner, academy, false)).entrySet().stream()
        .map(e -> new Option(e.getKey(), e.getKey().label, e.getValue()))
        .toList();
  }

  @Transactional
  public void update(
      long owner,
      long academy,
      Category category,
      boolean enabled,
      boolean consent,
      boolean erase) {
    String room = room(owner, academy, true);
    if (enabled && !consent)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "전송 안내를 확인해 주세요.");
    db.update(
        "INSERT INTO"
            + " codi_memory_preferences(room_id,category,enabled,owner_id,changed_at,notice_version)"
            + " VALUES (?,?,?,?,?,?)",
        room,
        category.name(),
        enabled,
        owner,
        java.sql.Timestamp.from(Instant.now()),
        "overseas-api-v1");
    if (!enabled && erase) erase(room, category);
  }

  @Transactional
  public void erase(long owner, long academy, Category category) {
    erase(room(owner, academy, true), category);
  }

  private void erase(String room, Category category) {
    db.update(
        "UPDATE codi_agent_turns SET"
            + " question=?,reply=?,private_memory=NULL,memory_category='ERASED' WHERE room_id=? AND"
            + " FIND_IN_SET(?,memory_category)>0",
        OMITTED,
        OMITTED,
        room,
        category.name());
    // Before preferences existed turns were untagged. Apply the same classification to these too.
    for (var row :
        db.queryForList(
            "SELECT id,question,reply FROM codi_agent_turns WHERE room_id=? AND memory_category IS"
                + " NULL",
            room))
      if (tags((String) row.get("question"), (String) row.get("reply")).contains(category))
        db.update(
            "UPDATE codi_agent_turns SET question=?,reply=?,memory_category='ERASED' WHERE id=? AND"
                + " room_id=?",
            OMITTED,
            OMITTED,
            row.get("id"),
            room);
  }

  List<Entry> export(long owner, long academy, Category kind) {
    String room = room(owner, academy, false);
    if (room == null) return List.of();
    return entries(room, kind);
  }

  List<Entry> entries(String room, Category kind) {
    return db
        .query(
            "SELECT request_id,question,reply,private_memory,memory_category FROM codi_agent_turns"
                + " WHERE room_id=? AND (FIND_IN_SET(?,memory_category)>0 OR memory_category IS"
                + " NULL) ORDER BY id",
            (r, n) -> {
              String q = clean(r.getString(2)), a = clean(r.getString(3));
              if (r.getString(5) == null && !tags(q, a).contains(kind)) return null;
              byte[] encrypted = r.getBytes(4);
              return new Entry(
                  encrypted == null
                      ? q
                      : vault.open(room + ":" + r.getString(1) + ":" + kind, encrypted),
                  a);
            },
            room,
            kind.name())
        .stream()
        .filter(Objects::nonNull)
        .toList();
  }

  void tag(String room, UUID request, Category kind, String secret, boolean keep) {
    tag(room, request, EnumSet.of(kind), secret, keep);
  }

  void tag(String room, UUID request, EnumSet<Category> tags, String secret, boolean keep) {
    String kinds = String.join(",", tags.stream().map(Enum::name).toList());
    byte[] data =
        secret == null || !keep
            ? null
            : vault.seal(room + ":" + request + ":" + kinds, clean(secret));
    db.update(
        "UPDATE codi_agent_turns SET memory_category=?,private_memory=? WHERE room_id=? AND"
            + " request_id=?",
        keep ? kinds : "ERASED",
        data,
        room,
        request.toString());
  }
}
