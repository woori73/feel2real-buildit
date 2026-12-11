package f2r.tutor_solution.private_tutor_solution_back.domain.codidevice;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 학원 기기(원장 지시 2026-12-11). 코디가 기기별 사용법·A/S 연락처·고장 대처를 기억하고, 비서방에 조사를 부탁해 답을 출처와 함께 합친다.
 * 읽기는 바로, 저장·삭제·비서방 요청은 원장 승인 카드(코디 기억과 같은 흐름)를 거친다. 비밀값은 저장하지 않는다.
 */
@Service
@RequiredArgsConstructor
public class CodiDevices {
  public static final String LIST = "f2r_device_list";
  public static final String READ = "f2r_device_read";
  public static final String SAVE = "f2r_device_save";
  public static final String ASK = "f2r_device_ask";
  public static final Set<String> READS = Set.of(LIST, READ);
  public static final Set<String> DRAFTS = Set.of(SAVE, ASK);
  static final int MAX_DEVICES = 200;
  static final int MAX_ATTACHMENTS = 5;
  static final int MAX_SOURCES = 60;
  static final int SYMPTOM_LIMIT = 500;
  static final String ROOM_TITLE = "학원 기기 조사";
  static final String ROOM_TOPIC = "코디가 학원 기기의 설명서·A/S 연락처·고장 대처를 여러 비서에게 묻는 방";
  static final String VAULT_MARK = "[코디 금고]";
  static final String MOBILE_MARK = "[개인 번호 뺌]";

  /** 기기 칸과 글자 수 상한. 이름이 그대로 도구 인자·화면 키다. */
  enum Field {
    name(60), kind(30), makerModel(100), location(60), installedOn(10), warrantyUntil(10),
    serviceContact(200), contractNote(1000), usageNote(2000), troubleshootingNote(4000), vaultItemName(60);
    final int limit;

    Field(int limit) {
      this.limit = limit;
    }

    boolean date() {
      return this == installedOn || this == warrantyUntil;
    }
  }

  enum Need {
    MANUAL("사용 설명서(공식 링크)"),
    SERVICE_CONTACT("제조사·통신사 공식 A/S 연락처와 웹사이트"),
    FIX_STEPS("이 증상의 점검·해결 순서");
    final String label;

    Need(String label) {
      this.label = label;
    }
  }

  enum By { OWNER, CODI, ASSISTANT }

  private static final Pattern SECRET = Pattern.compile(
      "(?i)((?:관리자\\s*)?(?:비밀\\s*번호|비번|암호|패스워드|핀\\s*번호|(?<![a-z])(?:pin|password|passwd|pw|passcode)(?![a-z]))"
          + "\\s*(?:은|는|이|가|:|=|：)?\\s*)((?=[^\\s,;]*[0-9A-Za-z])[^\\s,;]{3,})");
  private static final Pattern CARD = Pattern.compile("(?<!\\d)(?:\\d{4}[- ]?){3}\\d{4}(?!\\d)");
  private static final Pattern MOBILE = Pattern.compile("(?<!\\d)01[016789][- .]?\\d{3,4}[- .]?\\d{4}(?!\\d)");
  private static final Pattern RESIDENT = Pattern.compile("(?<!\\d)\\d{6}[- ]?[1-8]\\d{6}(?!\\d)");
  private static final Pattern UUID_TEXT = Pattern.compile("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}");

  private final CodiAcademyDeviceRepository devices;
  private final CodiAppAccess access;
  private final AssistantRoomService rooms;
  private final InboxService inbox;
  private final ObjectMapper json;
  private final InstantSource clock;

  /** 승인 카드에 넘길 값. args는 서버가 고친 값이며 승인 때 그대로 실행된다. */
  public record Prepared(JsonNode args, String summary, boolean vaultSuggested) {
    @Override
    public String toString() {
      return "CodiDevicePrepared";
    }
  }

  record Scrubbed(String text, boolean vault) {}

  /* ---------------- 검사 ---------------- */

  static String clean(String value) {
    return Normalizer.normalize(Objects.toString(value, ""), Normalizer.Form.NFKC).strip();
  }

  /** 비밀값(암호·PIN·카드번호)은 금고 표시로, 개인 휴대폰 번호는 뺌 표시로 바꾼다. 주민번호는 지운다. */
  static Scrubbed scrub(String value) {
    String text = clean(value);
    String before = text;
    text = McpRedaction.withoutCredentials(text).replace("[가림]", VAULT_MARK);
    text = SECRET.matcher(text).replaceAll(m -> java.util.regex.Matcher.quoteReplacement(m.group(1) + VAULT_MARK));
    text = CARD.matcher(text).replaceAll(VAULT_MARK);
    boolean vault = !text.equals(before);
    text = RESIDENT.matcher(text).replaceAll("[뺌]");
    text = MOBILE.matcher(text).replaceAll(MOBILE_MARK);
    return new Scrubbed(text, vault);
  }

  private static IllegalArgumentException invalid(String message) {
    return new IllegalArgumentException(message);
  }

  /** 칸 값 검사. 날짜는 yyyy-MM-dd, 글은 비밀값을 뺀 값. A/S 연락처에 개인 휴대폰 번호가 있으면 거절한다. */
  static Scrubbed field(Field field, JsonNode node) {
    if (node == null || node.isNull()) return new Scrubbed("", false);
    if (!node.isString()) throw invalid(field.name() + " 값은 글로 주세요.");
    if (field.date()) {
      String text = clean(node.asText());
      if (text.isEmpty()) return new Scrubbed("", false);
      try {
        return new Scrubbed(LocalDate.parse(text).toString(), false);
      } catch (DateTimeParseException e) {
        throw invalid(field.name() + " 날짜는 2026-12-11처럼 주세요.");
      }
    }
    var out = scrub(node.asText());
    if (field == Field.serviceContact && out.text().contains(MOBILE_MARK))
      throw invalid("A/S 연락처에는 개인 휴대폰 번호를 넣지 않습니다. 제조사·통신사 대표번호나 웹사이트를 넣어 주세요.");
    if (out.text().length() > field.limit) throw invalid(field.name() + "은(는) " + field.limit + "자 이내로 주세요.");
    if ((field == Field.name || field == Field.kind || field == Field.location || field == Field.vaultItemName)
        && out.text().contains("\n")) throw invalid(field.name() + "은(는) 한 줄로 주세요.");
    return out;
  }

  /* ---------------- 읽기 ---------------- */

  @Transactional(readOnly = true)
  public Map<String, Object> list(AuthenticatedPrincipal p) {
    long academy = access.requireAcademy(p);
    var rows = devices.findByAcademyIdOrderByNameAscIdAsc(academy).stream().map(this::summary).toList();
    return Map.of("devices", rows, "screenUrl", "/codi/devices");
  }

  @Transactional(readOnly = true)
  public Map<String, Object> read(AuthenticatedPrincipal p, String id) {
    long academy = access.requireAcademy(p);
    var device = owned(academy, id);
    var out = new LinkedHashMap<String, Object>(summary(device));
    out.put("installedOn", text(device.installedOn));
    out.put("contractNote", device.contractNote);
    out.put("usageNote", device.usageNote);
    out.put("troubleshootingNote", device.troubleshootingNote);
    out.put("vaultItemName", device.vaultItemName);
    out.put("attachments", attachmentIds(device).stream()
        .map(file -> Map.of("inboxId", file, "url", "/codi/inbox/" + file + "/file")).toList());
    out.put("sources", sources(device));
    out.put("note", "비밀값은 저장하지 않습니다. vaultItemName은 코디 금고 항목 이름입니다. 비서방에서 온 내용은 출처(label)를 밝혀 말하세요.");
    return out;
  }

  /** 원장 화면용 카드 값(학원 안 모든 기기). */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> cards(AuthenticatedPrincipal p) {
    long academy = access.requireAcademy(p);
    return devices.findByAcademyIdOrderByNameAscIdAsc(academy).stream().map(d -> {
      var card = new LinkedHashMap<String, Object>(summary(d));
      card.put("installedOn", text(d.installedOn));
      card.put("usageNote", d.usageNote);
      card.put("troubleshootingNote", d.troubleshootingNote);
      card.put("contractNote", d.contractNote);
      card.put("vaultItemName", d.vaultItemName);
      card.put("attachmentIds", attachmentIds(d));
      card.put("sourceLabels", sources(d).stream().map(s -> s.path("label").asText()).distinct().toList());
      return (Map<String, Object>) card;
    }).toList();
  }

  /** 원장 화면의 [삭제]. 코디 기억처럼 물리 삭제한다. */
  @Transactional
  public void delete(AuthenticatedPrincipal p, String id) {
    long academy = access.requireAcademy(p);
    devices.delete(owned(academy, id));
  }

  private Map<String, Object> summary(CodiAcademyDevice d) {
    var out = new LinkedHashMap<String, Object>();
    out.put("deviceId", d.id);
    out.put("name", d.name);
    out.put("kind", d.kind);
    out.put("makerModel", d.makerModel);
    out.put("location", d.location);
    out.put("warrantyUntil", text(d.warrantyUntil));
    out.put("serviceContact", d.serviceContact);
    out.put("updatedAt", d.updatedAt.toString());
    return out;
  }

  private static String text(LocalDate date) {
    return date == null ? "" : date.toString();
  }

  private CodiAcademyDevice owned(long academy, String id) {
    if (id == null || !UUID_TEXT.matcher(id).matches())
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "학원 기기를 찾을 수 없습니다.");
    return devices.findByIdAndAcademyId(id, academy)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "학원 기기를 찾을 수 없습니다."));
  }

  private List<String> attachmentIds(CodiAcademyDevice d) {
    var out = new ArrayList<String>();
    json.readTree(d.attachmentIds == null ? "[]" : d.attachmentIds).forEach(n -> out.add(n.asText()));
    return out;
  }

  private List<JsonNode> sources(CodiAcademyDevice d) {
    var out = new ArrayList<JsonNode>();
    json.readTree(d.sources == null ? "[]" : d.sources).forEach(out::add);
    return out;
  }

  /* ---------------- 저장 초안 → 승인 ---------------- */

  /** f2r_device_save 초안. 쓰지 않고 승인 카드에 넘길 값만 만든다. */
  @Transactional(readOnly = true)
  public Prepared prepare(AuthenticatedPrincipal p, JsonNode args) {
    long academy = access.requireAcademy(p);
    if (args == null || !args.isObject()) throw invalid("action과 fields를 주세요.");
    String action = args.path("action").asText("").toUpperCase(Locale.ROOT);
    var out = json.createObjectNode().put("action", action);
    boolean vault = false;
    String name;
    switch (action) {
      case "CREATE" -> {
        if (devices.countByAcademyId(academy) >= MAX_DEVICES) throw invalid("학원 기기는 " + MAX_DEVICES + "대까지 저장합니다.");
        var fields = fields(p, args.path("fields"), true);
        out.put("deviceId", UUID.randomUUID().toString());
        out.set("fields", fields.node());
        vault = fields.vault();
        name = fields.node().path("name").asText();
      }
      case "UPDATE" -> {
        var device = owned(academy, args.path("deviceId").asText(null));
        var fields = fields(p, args.path("fields"), false);
        out.put("deviceId", device.id).put("revision", device.updatedAt.toEpochMilli());
        out.set("fields", fields.node());
        vault = fields.vault();
        name = fields.node().path("name").asText(device.name);
      }
      case "DELETE" -> {
        var device = owned(academy, args.path("deviceId").asText(null));
        out.put("deviceId", device.id).put("revision", device.updatedAt.toEpochMilli());
        name = device.name;
      }
      default -> throw invalid("action은 CREATE·UPDATE·DELETE 중 하나입니다.");
    }
    if (!"DELETE".equals(action)) out.set("source", source(p, args.path("source")));
    if (vault) out.put("vaultSuggested", true);
    return new Prepared(out, saveSummary(action, name, out), vault);
  }

  private record Fields(ObjectNode node, boolean vault) {}

  private Fields fields(AuthenticatedPrincipal p, JsonNode input, boolean create) {
    if (!input.isObject() || input.isEmpty()) throw invalid("fields에 저장할 칸을 주세요.");
    var out = json.createObjectNode();
    boolean vault = false;
    for (String key : input.propertyNames()) {
      if ("attachmentIds".equals(key)) {
        out.set(key, attachments(p, input.get(key)));
        continue;
      }
      Field field;
      try {
        field = Field.valueOf(key);
      } catch (IllegalArgumentException e) {
        throw invalid("알 수 없는 칸입니다: " + key);
      }
      var value = field(field, input.get(key));
      vault |= value.vault();
      out.put(key, value.text());
    }
    if (create && out.path("name").asText("").isBlank()) throw invalid("기기 이름(name)을 주세요.");
    if (out.has("name") && out.path("name").asText().isBlank()) throw invalid("기기 이름은 비울 수 없습니다.");
    return new Fields(out, vault);
  }

  private JsonNode attachments(AuthenticatedPrincipal p, JsonNode ids) {
    if (!ids.isArray() || ids.size() > MAX_ATTACHMENTS) throw invalid("첨부는 자료함 파일 " + MAX_ATTACHMENTS + "개까지입니다.");
    var out = json.createArrayNode();
    var seen = new LinkedHashSet<String>();
    for (var id : ids) {
      String value = id.asText("");
      if (!UUID_TEXT.matcher(value).matches()) throw invalid("첨부는 자료함 파일 id로 주세요.");
      if (!seen.add(value)) continue;
      inbox.requireOwnedFile(p, value);
      out.add(value);
    }
    return out;
  }

  /** 출처: 원장·코디, 또는 비서방 글(서버가 글을 찾아 작성자 이름을 정한다). */
  JsonNode source(AuthenticatedPrincipal p, JsonNode input) {
    By by;
    try {
      by = input == null || input.isMissingNode() || input.isNull() ? By.CODI
          : By.valueOf(input.path("by").asText("CODI").toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw invalid("source.by는 OWNER·CODI·ASSISTANT 중 하나입니다.");
    }
    var out = json.createObjectNode();
    if (by != By.ASSISTANT) return out.put("by", by.name()).put("label", by == By.OWNER ? "원장" : "코디");
    long room = input.path("roomId").asLong(0), post = input.path("postId").asLong(0);
    if (room <= 0 || post <= 0) throw invalid("비서방 출처는 roomId와 postId를 주세요.");
    var found = rooms.post(p, room, post);
    By kind = switch (found.authorKind()) {
      case "OWNER" -> By.OWNER;
      case "CODI" -> By.CODI;
      default -> By.ASSISTANT;
    };
    return out.put("by", kind.name()).put("label", found.authorLabel()).put("roomId", room).put("postId", post);
  }

  private static String saveSummary(String action, String name, JsonNode args) {
    var lines = new ArrayList<String>();
    lines.add(switch (action) {
      case "CREATE" -> "학원 기기 새로 저장";
      case "UPDATE" -> "학원 기기 고치기";
      default -> "학원 기기 삭제";
    } + " · " + name);
    var fields = args.path("fields");
    for (var field : Field.values()) {
      if (field == Field.name || !fields.has(field.name())) continue;
      String value = fields.get(field.name()).asText();
      lines.add(label(field) + " · " + (value.isEmpty() ? "(비움)" : value.length() > 80 ? value.substring(0, 80) + "…" : value));
    }
    if (fields.has("attachmentIds")) lines.add("첨부 · 자료함 파일 " + fields.get("attachmentIds").size() + "개");
    var source = args.path("source");
    if (source.has("label"))
      lines.add("출처 · " + source.get("label").asText() + (source.has("postId") ? " (비서방 글 " + source.get("postId").asLong() + ")" : ""));
    if (args.path("vaultSuggested").asBoolean(false))
      lines.add("비밀값은 저장하지 않았어요. 코디 금고에 넣을 수 있어요.");
    return String.join("\n", lines);
  }

  static String label(Field field) {
    return switch (field) {
      case name -> "이름";
      case kind -> "종류";
      case makerModel -> "제조사·모델";
      case location -> "위치";
      case installedOn -> "설치·구입일";
      case warrantyUntil -> "보증 끝";
      case serviceContact -> "A/S 연락처";
      case contractNote -> "계정·계약 메모";
      case usageNote -> "사용법";
      case troubleshootingNote -> "고장 대처";
      case vaultItemName -> "코디 금고 항목";
    };
  }

  /** 원장이 승인 카드를 누르면 초안 값 그대로 저장한다. 값은 다시 검사한다. */
  @Transactional
  public Map<String, Object> apply(AuthenticatedPrincipal p, JsonNode args) {
    long academy = access.requireAcademy(p);
    String action = args.path("action").asText();
    String id = args.path("deviceId").asText();
    if ("DELETE".equals(action)) {
      var device = owned(academy, id);
      requireRevision(device, args);
      devices.delete(device);
      return Map.of("message", "학원 기기에서 지웠어요.", "deviceId", id);
    }
    var fields = fields(p, args.path("fields"), "CREATE".equals(action));
    var source = source(p, args.path("source"));
    Instant now = clock.instant();
    CodiAcademyDevice device;
    if ("CREATE".equals(action)) {
      if (!UUID_TEXT.matcher(id).matches()) throw invalid("기기 id를 확인해 주세요.");
      var existing = devices.findById(id);
      if (existing.isPresent()) {
        if (existing.get().academyId != academy) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return Map.of("message", "이미 저장한 기기예요.", "deviceId", id);
      }
      device = new CodiAcademyDevice();
      device.id = id;
      device.academyId = academy;
      device.createdBy = p.userId();
      device.createdAt = now;
      device.kind = device.makerModel = device.location = device.serviceContact = "";
      device.contractNote = device.usageNote = device.troubleshootingNote = device.vaultItemName = "";
      device.attachmentIds = "[]";
      device.sources = "[]";
    } else if ("UPDATE".equals(action)) {
      device = owned(academy, id);
      requireRevision(device, args);
    } else throw invalid("action을 확인해 주세요.");
    var history = json.createArrayNode();
    sources(device).forEach(history::add);
    for (String key : fields.node().propertyNames()) {
      var value = fields.node().get(key);
      if ("attachmentIds".equals(key)) device.attachmentIds = json.writeValueAsString(value);
      else set(device, Field.valueOf(key), value.asText());
      if (value.isArray() ? value.isEmpty() : value.asText().isEmpty()) continue;
      history.add(((ObjectNode) source.deepCopy()).put("field", key).put("at", now.toString()));
    }
    while (history.size() > MAX_SOURCES) history.remove(0);
    device.sources = json.writeValueAsString(history);
    device.updatedAt = now;
    devices.save(device);
    return Map.of("message", "학원 기기에 저장했어요.", "deviceId", id);
  }

  private static void requireRevision(CodiAcademyDevice device, JsonNode args) {
    if (device.updatedAt.toEpochMilli() != args.path("revision").asLong(-1))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "그사이 기기 정보가 바뀌었어요. 다시 확인해 주세요.");
  }

  private static void set(CodiAcademyDevice d, Field field, String value) {
    switch (field) {
      case name -> d.name = value;
      case kind -> d.kind = value;
      case makerModel -> d.makerModel = value;
      case location -> d.location = value;
      case installedOn -> d.installedOn = value.isEmpty() ? null : LocalDate.parse(value);
      case warrantyUntil -> d.warrantyUntil = value.isEmpty() ? null : LocalDate.parse(value);
      case serviceContact -> d.serviceContact = value;
      case contractNote -> d.contractNote = value;
      case usageNote -> d.usageNote = value;
      case troubleshootingNote -> d.troubleshootingNote = value;
      case vaultItemName -> d.vaultItemName = value;
    }
  }

  /* ---------------- 비서방 조사 요청 ---------------- */

  /** f2r_device_ask 초안. 글에는 기기 종류·모델·증상·필요한 것만 들어간다(이름·위치·메모·연락처·금고 이름 제외). */
  @Transactional(readOnly = true)
  public Prepared prepareAsk(AuthenticatedPrincipal p, JsonNode args) {
    long academy = access.requireAcademy(p);
    var device = owned(academy, args.path("deviceId").asText(null));
    var symptom = scrub(args.path("symptom").asText(""));
    if (symptom.text().length() > SYMPTOM_LIMIT) throw invalid("증상은 " + SYMPTOM_LIMIT + "자 이내로 주세요.");
    var needs = EnumSet.noneOf(Need.class);
    if (args.path("needs").isArray())
      for (var n : args.get("needs")) {
        try {
          needs.add(Need.valueOf(n.asText("").toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
          throw invalid("needs는 MANUAL·SERVICE_CONTACT·FIX_STEPS 중에서 고릅니다.");
        }
      }
    if (needs.isEmpty()) needs = EnumSet.allOf(Need.class);
    var out = json.createObjectNode().put("deviceId", device.id).put("body", askBody(device, symptom.text(), needs));
    long room = args.path("roomId").asLong(0);
    if (room > 0) {
      var transcript = rooms.read(p, room, Long.MAX_VALUE);
      if (!"OPEN".equals(transcript.room().status())) throw invalid("닫힌 비서방에는 올릴 수 없습니다.");
      out.put("roomId", room);
    }
    return new Prepared(out, "비서방에 기기 조사 요청\n" + out.get("body").asText(), symptom.vault());
  }

  static String askBody(CodiAcademyDevice device, String symptom, Set<Need> needs) {
    String body = "학원 기기 조사 요청 (코디)\n"
        + "기기 종류 · " + orUnknown(device.kind) + "\n"
        + "제조사·모델 · " + orUnknown(device.makerModel) + "\n"
        + "증상 · " + (symptom.isBlank() ? "없음(일반 정보)" : symptom.replace('\n', ' ')) + "\n"
        + "필요한 것 · " + String.join(" · ", needs.stream().map(n -> n.label).toList()) + "\n"
        + "답에는 공식 출처(제조사·통신사 홈페이지 주소)를 적고, 확인하지 못한 내용은 「확인 필요」로 표시해 주세요.\n"
        + "요청 번호 · 기기-" + device.id.substring(0, 8);
    return McpRedaction.text(body);
  }

  private static String orUnknown(String value) {
    return value == null || value.isBlank() ? "확인 필요" : value.replace('\n', ' ');
  }

  /** 승인 뒤 비서방에 「코디」 이름으로 올린다. 방을 고르지 않았으면 「학원 기기 조사」 방을 만들거나 다시 쓴다. */
  @Transactional
  public Map<String, Object> applyAsk(AuthenticatedPrincipal p, String requestId, JsonNode args) {
    long academy = access.requireAcademy(p);
    owned(academy, args.path("deviceId").asText(null));
    long room = args.path("roomId").asLong(0);
    if (room <= 0) {
      String key = UUID.nameUUIDFromBytes(("codi-device-room:" + p.userId()).getBytes(StandardCharsets.UTF_8)).toString();
      room = rooms.create(p, ROOM_TITLE, ROOM_TOPIC, key).roomId();
    }
    var post = rooms.postAsCodi(p, room, requestId, args.path("body").asText(), null);
    return Map.of("message", "비서방 「" + ROOM_TITLE + "」에 조사 요청을 올렸어요. 답이 오면 코디가 정리해 드릴게요.",
        "roomId", room, "postId", post.postId());
  }

  /* ---------------- 도구 정의 ---------------- */

  public static List<Map<String, Object>> definitions() {
    var id = Map.of("type", "string");
    var fieldProps = new LinkedHashMap<String, Object>();
    for (var field : Field.values()) fieldProps.put(field.name(), Map.of("type", "string", "maxLength", field.limit));
    fieldProps.put("attachmentIds", Map.of("type", "array", "maxItems", MAX_ATTACHMENTS, "items", Map.of("type", "string")));
    var source = Map.of("type", "object", "additionalProperties", false, "properties", Map.of(
        "by", Map.of("type", "string", "enum", List.of("OWNER", "CODI", "ASSISTANT")),
        "roomId", Map.of("type", "integer"), "postId", Map.of("type", "integer")));
    return List.of(
        tool(LIST, "학원에 등록한 전자기기(카드단말기·인터넷·인터넷전화·프린터·컴퓨터 등) 목록.",
            Map.of(), List.of(), true),
        tool(READ, "학원 기기 한 대의 사용법·A/S 연락처·고장 대처·계약 메모·첨부와 칸별 출처(누가·언제)를 읽는다.",
            Map.of("deviceId", id), List.of("deviceId"), true),
        tool(SAVE, "학원 기기를 저장·수정·삭제하는 원장 승인 카드를 만든다. 날짜는 yyyy-MM-dd."
                + " 비밀번호·PIN은 저장되지 않으니 코디 금고를 권하고 vaultItemName에 금고 항목 이름만 넣는다."
                + " attachmentIds는 코디 자료함 파일 id. 비서방 답을 반영하면 source에 by=ASSISTANT·roomId·postId.",
            Map.of("action", Map.of("type", "string", "enum", List.of("CREATE", "UPDATE", "DELETE")), "deviceId", id,
                "fields", Map.of("type", "object", "additionalProperties", false, "properties", fieldProps),
                "source", source),
            List.of("action"), false),
        tool(ASK, "학원 기기 조사(설명서·A/S 연락처·해결 순서)를 비서방의 다른 비서에게 부탁하는 원장 승인 카드를 만든다."
                + " 기기 종류·모델·증상만 올라간다. 증상에 사람 이름·연락처를 쓰지 않는다. 답은 assistant_room_read로 읽는다.",
            Map.of("deviceId", id, "symptom", Map.of("type", "string", "maxLength", SYMPTOM_LIMIT),
                "needs", Map.of("type", "array", "items", Map.of("type", "string", "enum",
                    List.of("MANUAL", "SERVICE_CONTACT", "FIX_STEPS"))),
                "roomId", Map.of("type", "integer")),
            List.of("deviceId"), false));
  }

  private static Map<String, Object> tool(String name, String description, Map<String, Object> props,
      List<String> required, boolean read) {
    return Map.of("name", name, "description", description,
        "inputSchema", Map.of("type", "object", "additionalProperties", false, "properties", props, "required", required),
        "annotations", Map.of("readOnlyHint", read));
  }
}
