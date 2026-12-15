package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantCatalog.Entry;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.CodiOwnerAssistant.Reach;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 원장마다 코디가 고르는 비서 묶음(원장 결정 2026-12-15, docs/codi/CODI_ASK_ASSISTANTS_r1.md §비서 고르기).
 *
 * <ul>
 *   <li>고정 비서 7곳(에이닷올·톡톡박사·이음큐브·제미나이·피클·뮤즈·네이버 버드): 늘 고른다(목록 파일의 tier FIXED). 버드는 앱이 나오기 전(COMING)까지 후보에서 빠진다.</li>
 *   <li>선택 비서(ChatGPT dots·Claude 듀엣·그록): 원장이 설정에서 켤 때만 고른다. 기본 꺼짐.</li>
 *   <li>추가한 비서: 원장이 이름과 닿는 길(비서방 링크 또는 휴대폰 앱)을 적어 더한다. 선택 비서처럼 켜고 끈다(더하면 켜짐).
 *       고치기·지우기 가능, 지우기는 줄을 바로 지운다(물리 삭제).</li>
 * </ul>
 * 이름을 말해 묻는 일은 이 묶음과 관계없이 목록의 어느 비서든 된다(꺼진 비서도). 묶음은 자동으로 고를 때만 쓴다.
 */
@Service
public class AssistantLineup {
  /** 추가한 비서의 id 머리(목록 id와 겹치지 않게). */
  static final String ADDED_PREFIX = "my-";
  static final int ADDED_LIMIT = 20;
  static final int GOOD_AT_LIMIT = AssistantCatalog.LINE_LIMIT;
  static final int APP_NAME_LIMIT = 40;

  /** 추가·고치기 입력. enabled가 null이면 그대로(새로 더하면 켜짐). */
  public record Form(String name, Reach reach, String androidPackage, String appName, String goodAt, Boolean enabled) {}

  /** 설정 화면 한 줄. id: 목록 id 또는 「my-번호」, label: 원장이 부르는 이름. */
  public record Row(String id, String name, String label, String goodAt, String join, boolean enabled, boolean coming,
      String reach, String androidPackage, String appName) {}

  public record View(List<Row> fixed, List<Row> optional, List<Row> added, String note) {}

  private final AssistantCatalog catalog;
  private final CodiOwnerAssistantRepository rows;

  public AssistantLineup(AssistantCatalog catalog, CodiOwnerAssistantRepository rows) {
    this.catalog = catalog;
    this.rows = rows;
  }

  // ---------------------------------------------------------------- 고르기에 쓰는 것

  /** 목록의 모든 비서 + 이 원장이 추가한 비서(꺼진 것도). 이름으로 묻기·답 맞추기에 쓴다. */
  public List<Entry> entries(long owner) {
    var out = new ArrayList<>(catalog.entries());
    for (var row : rows.findByOwnerUserIdOrderByIdAsc(owner)) if (row.added()) out.add(entryOf(row));
    return out;
  }

  public Optional<Entry> find(long owner, String id) {
    if (id == null) return Optional.empty();
    String key = id.strip().toLowerCase(Locale.ROOT);
    if (!key.startsWith(ADDED_PREFIX)) return catalog.find(key);
    return entries(owner).stream().filter(e -> e.id().equals(key)).findFirst();
  }

  /** 자동으로 고를 후보: 지금 부를 수 있는 고정 비서 + 켠 선택 비서 + 켠 추가 비서(이 순서). */
  public List<Entry> pool(long owner) {
    var saved = rows.findByOwnerUserIdOrderByIdAsc(owner);
    return pool(catalog.entries(), saved);
  }

  static List<Entry> pool(List<Entry> catalogEntries, List<CodiOwnerAssistant> saved) {
    var out = new ArrayList<Entry>();
    for (var e : catalogEntries)
      if (e.status() == AssistantCatalog.Status.AVAILABLE && e.tier() == AssistantCatalog.Tier.FIXED) out.add(e);
    for (var e : catalogEntries)
      if (e.status() == AssistantCatalog.Status.AVAILABLE && e.tier() == AssistantCatalog.Tier.OPTIONAL
          && switchedOn(saved, e.id())) out.add(e);
    for (var row : saved) if (row.added() && row.isEnabled()) out.add(entryOf(row));
    return out;
  }

  private static boolean switchedOn(List<CodiOwnerAssistant> saved, String catalogId) {
    return saved.stream().anyMatch(r -> catalogId.equals(r.getCatalogId()) && r.isEnabled());
  }

  /** 추가한 비서 줄 → 비서 항목. ROOM_LINK는 비서방 링크 비서(LINK), APP은 코디가 대신 묻는 비서(RELAY). */
  static Entry entryOf(CodiOwnerAssistant row) {
    boolean app = Reach.APP.name().equals(row.getReach());
    String pkg = row.getAndroidPackage();
    String goodAt = row.getGoodAt() == null || row.getGoodAt().isBlank() ? "원장님이 추가한 비서" : row.getGoodAt();
    String relayHow = app && row.getAppName() != null && !row.getAppName().isBlank()
        ? "「" + row.getAppName() + "」 앱을 phone_open_app으로 여세요(이름: " + row.getAppName() + ")." : null;
    return new Entry(ADDED_PREFIX + row.getId(), row.getName(), goodAt, "원장님이 추가한 비서라 지난 기록으로 배워요",
        app ? "코디 도우미가 앱에 묻고 답을 비서방에 옮겨요" : "비서방 전용 링크를 열어 읽고 글을 남겨요", pkg,
        pkg == null ? null : AssistantCatalog.PLAY + pkg, null, app ? AssistantCatalog.Join.RELAY : AssistantCatalog.Join.LINK,
        AssistantCatalog.Status.AVAILABLE, null, row.getName(), List.of(),
        new AssistantCatalog.LoginPlan(pkg, List.of(), List.of(), AssistantCatalog.STOP_BEFORE),
        AssistantCatalog.Tier.OPTIONAL, row.getName(), relayHow);
  }

  // ---------------------------------------------------------------- 설정 화면

  @Transactional(readOnly = true)
  public View view(long owner) {
    var saved = rows.findByOwnerUserIdOrderByIdAsc(owner);
    var fixed = new ArrayList<Row>();
    var optional = new ArrayList<Row>();
    for (var e : catalog.entries()) {
      if (e.tier() == AssistantCatalog.Tier.FIXED) fixed.add(row(e, true));
      else if (e.tier() == AssistantCatalog.Tier.OPTIONAL) optional.add(row(e, switchedOn(saved, e.id())));
    }
    var added = new ArrayList<Row>();
    for (var r : saved)
      if (r.added())
        added.add(new Row(ADDED_PREFIX + r.getId(), r.getName(), r.getName(), r.getGoodAt(), entryOf(r).join().name(),
            r.isEnabled(), false, r.getReach(), r.getAndroidPackage(), r.getAppName()));
    return new View(fixed, optional, added,
        "코디가 일마다 고정 비서와 켠 비서 중 가장 잘할 두 곳에 함께 묻고, 먼저 맞게 끝낸 답으로 이어 가요.");
  }

  private static Row row(Entry e, boolean enabled) {
    return new Row(e.id(), e.name(), e.tierLabel() == null ? e.name() : e.tierLabel(), e.goodAt(), e.join().name(), enabled,
        e.status() != AssistantCatalog.Status.AVAILABLE, null, e.androidPackage(), null);
  }

  /** 선택 비서 켜기/끄기. 선택 비서가 아니면 400. */
  @Transactional
  public View setOptional(long owner, String catalogId, boolean enabled) {
    var entry = catalog.find(catalogId).filter(e -> e.tier() == AssistantCatalog.Tier.OPTIONAL)
        .orElseThrow(() -> bad("켜고 끌 수 있는 선택 비서가 아닙니다."));
    var now = now();
    var row = rows.findByOwnerUserIdAndCatalogId(owner, entry.id()).orElse(null);
    if (row == null) rows.save(CodiOwnerAssistant.optional(owner, entry.id(), enabled, now));
    else {
      row.switchTo(enabled, now);
      rows.save(row);
    }
    return view(owner);
  }

  @Transactional
  public View add(long owner, Form raw) {
    var saved = rows.findByOwnerUserIdOrderByIdAsc(owner);
    if (saved.stream().filter(CodiOwnerAssistant::added).count() >= ADDED_LIMIT)
      throw bad("추가한 비서는 " + ADDED_LIMIT + "곳까지 둘 수 있어요. 안 쓰는 비서를 지워 주세요.");
    var form = validate(raw, catalog.entries(), saved, null);
    rows.save(CodiOwnerAssistant.added(owner, form, now()));
    return view(owner);
  }

  @Transactional
  public View edit(long owner, String id, Form raw) {
    var row = added(owner, id);
    var form = validate(raw, catalog.entries(), rows.findByOwnerUserIdOrderByIdAsc(owner), row.getId());
    row.edit(form, now());
    rows.save(row);
    return view(owner);
  }

  /** 추가한 비서 지우기: 줄을 바로 지운다(물리 삭제). 지난 묻기 기록은 남는다. */
  @Transactional
  public View delete(long owner, String id) {
    rows.delete(added(owner, id));
    return view(owner);
  }

  private CodiOwnerAssistant added(long owner, String id) {
    String key = id == null ? "" : id.strip().toLowerCase(Locale.ROOT);
    long number;
    try {
      number = Long.parseLong(key.startsWith(ADDED_PREFIX) ? key.substring(ADDED_PREFIX.length()) : key);
    } catch (NumberFormatException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "추가한 비서를 찾을 수 없습니다.");
    }
    return rows.findByIdAndOwnerUserId(number, owner).filter(CodiOwnerAssistant::added)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "추가한 비서를 찾을 수 없습니다."));
  }

  /**
   * 입력 검사: 이름(20자, 「원장」「코디」 아님, 목록·다른 추가 비서 이름과 겹치지 않음) · 닿는 길 · 앱 패키지 모양 ·
   * 앱으로 닿으면 패키지나 앱 이름 하나는 있음 · 잘하는 일 60자 · 비밀번호를 묻는 글 없음. 앞뒤 공백은 자른다.
   */
  static Form validate(Form raw, List<Entry> catalogEntries, List<CodiOwnerAssistant> saved, Long selfId) {
    if (raw == null) throw bad("비서 이름과 닿는 길을 적어 주세요.");
    String name;
    try {
      name = AssistantRoomService.assistantLabel(raw.name());
    } catch (ResponseStatusException e) {
      throw bad("비서 이름은 20자 이내로 적어 주세요(「원장」「코디」는 쓸 수 없어요).");
    }
    String key = key(name);
    boolean taken = catalogEntries.stream().anyMatch(e -> key(e.name()).equals(key) || key(e.roomLabel()).equals(key)
        || e.tierLabel() != null && key(e.tierLabel()).equals(key))
        || saved.stream().anyMatch(r -> r.added() && !r.getId().equals(selfId) && key(r.getName()).equals(key));
    if (taken) throw bad("「" + name + "」은 이미 있는 비서 이름이에요. 다른 이름을 써 주세요.");
    if (raw.reach() == null) throw bad("닿는 길(비서방 링크 또는 휴대폰 앱)을 골라 주세요.");
    String pkg = blank(raw.androidPackage()) ? null : raw.androidPackage().strip();
    if (pkg != null && (pkg.length() > 150 || !AssistantCatalog.PACKAGE.matcher(pkg).matches()))
      throw bad("앱 패키지는 com.example.app 모양으로 적어 주세요.");
    String appName = blank(raw.appName()) ? null : raw.appName().strip();
    if (appName != null && appName.length() > APP_NAME_LIMIT) throw bad("앱 이름은 " + APP_NAME_LIMIT + "자 이내로 적어 주세요.");
    if (raw.reach() == Reach.APP && pkg == null && appName == null) throw bad("휴대폰 앱으로 닿으려면 앱 이름이나 패키지를 적어 주세요.");
    String goodAt = blank(raw.goodAt()) ? null : raw.goodAt().strip();
    if (goodAt != null && goodAt.length() > GOOD_AT_LIMIT) throw bad("잘하는 일은 " + GOOD_AT_LIMIT + "자 이내로 적어 주세요.");
    try {
      for (String text : new String[] {name, appName, goodAt}) if (text != null) AssistantCatalog.noSecretAsk(text);
    } catch (IllegalStateException e) {
      throw bad("비밀번호·인증번호를 묻는 글은 넣을 수 없어요.");
    }
    return new Form(name, raw.reach(), pkg, appName, goodAt, raw.enabled());
  }

  private static String key(String text) {
    return text == null ? "" : text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
  }

  private static boolean blank(String text) {
    return text == null || text.isBlank();
  }

  private static LocalDateTime now() {
    return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
  }

  private static ResponseStatusException bad(String reason) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
  }
}
