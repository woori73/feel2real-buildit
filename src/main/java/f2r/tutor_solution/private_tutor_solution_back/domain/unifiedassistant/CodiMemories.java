package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInviteCipher;
import java.text.Normalizer;
import java.time.Instant;
import java.time.InstantSource;
import java.util.*;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class CodiMemories {
  public static final String TOOL = "f2r_person_memory_prepare";
  static final String NOTICE = "입력한 내용은 AI 학습에 쓰이지 않습니다.";
  static final String VERSION = "2026-12-09";
  // Accept punctuation and spaces between digits as well as pasted full-width digits.
  private static final Pattern RESIDENT =
      Pattern.compile(
          "(?<![0-9])[0-9](?:[\\s.‐‑–—-]*[0-9]){5}[\\s.‐‑–—-]*[1-8](?:[\\s.‐‑–—-]*[0-9]){6}(?![0-9])");
  private static final Pattern NUMBER =
      Pattern.compile("(?<![0-9])[0-9](?:[\\s.‐‑–—-]*[0-9]){7,}(?![0-9])");
  private static final Pattern VAULT =
      Pattern.compile(
          "비밀\\s*번호|비번|패스워드|인증서\\s*암호|카드\\s*번호|password|private[ _-]*key|api[ _-]*key|access["
              + " _-]*token",
          Pattern.CASE_INSENSITIVE);
  private final CodiAppAccess access;
  private final CodiMemoryRepository cards;
  private final CodiMemoryChoiceRepository choices;
  private final StudentInviteCipher cipher;
  private final InstantSource clock;
  private final ObjectMapper json;

  public enum Category {
    OWNER(true),
    STUDENT(true),
    CONTACT(false),
    ACCOUNT(false);
    final boolean defaultOn;

    Category(boolean defaultOn) {
      this.defaultOn = defaultOn;
    }

    boolean privateValue() {
      return this == CONTACT || this == ACCOUNT;
    }
  }

  record Choice(boolean enabled, long revision) {}

  record Card(String id, Category category, String subject, String note, Instant updatedAt) {
    @Override
    public String toString() {
      return "CodiMemoryCard";
    }
  }

  record Settings(Map<Category, Choice> choices, List<Card> cards, String notice, String version) {}

  public record Draft(Category category, String subject, String note) {
    @Override
    public String toString() {
      return "CodiMemoryDraft";
    }
  }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "기억할 항목과 내용을 확인해 주세요.");
  }

  static String clean(String value) {
    return Normalizer.normalize(Objects.toString(value, ""), Normalizer.Form.NFKC).strip();
  }

  static void rejectResident(String value) {
    if (RESIDENT.matcher(clean(value)).find())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "주민등록번호는 기억할 수 없어요.");
  }

  private static boolean privateText(String value) {
    String withoutDates =
        value.replaceAll("(?<![0-9])(?:19|20)[0-9]{2}-[0-9]{2}-[0-9]{2}(?![0-9])", "날짜");
    return VAULT.matcher(value).find()
        || NUMBER.matcher(withoutDates).find()
        || !McpRedaction.text(withoutDates).equals(withoutDates);
  }

  static Draft validate(Draft input) {
    if (input == null || input.category() == null) throw invalid();
    String subject = clean(input.subject()), note = clean(input.note());
    if (subject.isBlank()
        || subject.length() > 100
        || subject.contains("\n")
        || privateText(subject)
        || note.isBlank()
        || note.length() > 1000) throw invalid();
    rejectResident(subject);
    rejectResident(note);
    if (VAULT.matcher(note).find()) throw invalid();
    switch (input.category()) {
      case OWNER, STUDENT -> {
        if (privateText(note)) throw invalid();
      }
      case CONTACT -> {
        if (!note.matches("01[0-9](?:[ .-]*[0-9]){7,8}")) throw invalid();
        note = note.replaceAll("[ .-]", "");
      }
      case ACCOUNT -> {
        if (looksLikePaymentCard(note.replaceAll("[ -]", ""))) throw invalid();
        if (!note.matches("[0-9]+(?:[ -][0-9]+)*")
            || !note.replaceAll("[ -]", "").matches("[0-9]{8,16}")) throw invalid();
      }
    }
    return new Draft(input.category(), subject, note);
  }

  private static boolean looksLikePaymentCard(String digits) {
    if (!digits.matches("[0-9]{15,16}")) return false;
    int sum = 0;
    boolean doubleDigit = false;
    for (int i = digits.length() - 1; i >= 0; i--) {
      int n = digits.charAt(i) - '0';
      if (doubleDigit) n = n * 2 > 9 ? n * 2 - 9 : n * 2;
      sum += n;
      doubleDigit = !doubleDigit;
    }
    return sum % 10 == 0;
  }

  private Choice choice(long owner, long academy, Category type) {
    return choices
        .findFirstByOwnerIdAndAcademyIdAndCategoryOrderByIdDesc(owner, academy, type)
        .map(c -> new Choice(c.enabled, c.id))
        .orElseGet(() -> new Choice(type.defaultOn, 0));
  }

  private Choice enabled(long owner, long academy, Category type) {
    var c = choice(owner, academy, type);
    if (!c.enabled()) throw new ResponseStatusException(HttpStatus.CONFLICT, "이 항목의 기억이 꺼져 있어요.");
    return c;
  }

  @Transactional
  public void configure(
      AuthenticatedPrincipal p, Category type, boolean on, boolean erase, String consent) {
    long academy = access.requireWorkspace(p);
    cards.lockOwner(p.userId());
    if (on && erase) throw invalid();
    if (choice(p.userId(), academy, type).enabled() != on) {
      if (on && !VERSION.equals(consent))
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "동의 내용을 확인해 주세요.");
      var event = new CodiMemoryChoice();
      event.ownerId = p.userId();
      event.academyId = academy;
      event.category = type;
      event.enabled = on;
      event.decidedAt = clock.instant();
      event.noticeVersion = on ? VERSION : null;
      choices.save(event);
    }
    if (erase) cards.deleteByOwnerIdAndAcademyIdAndCategory(p.userId(), academy, type);
  }

  @Transactional(readOnly = true)
  public Settings settings(AuthenticatedPrincipal p) {
    long academy = access.requireWorkspace(p);
    var states = new EnumMap<Category, Choice>(Category.class);
    for (var type : Category.values()) states.put(type, choice(p.userId(), academy, type));
    return new Settings(
        states,
        cards.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(p.userId(), academy).stream()
            .map(c -> display(c, false))
            .toList(),
        NOTICE,
        VERSION);
  }

  Set<Category> catalogTopics(long owner, long academy, Set<String> selected) {
    var allowed = EnumSet.noneOf(Category.class);
    for (var category : Category.values())
      if (choice(owner, academy, category).enabled()) allowed.add(category);
    for (var memory : cards.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(owner, academy)) {
      if (selected.size() >= 2) break;
      if (!allowed.contains(memory.category) || memory.category.privateValue()) continue;
      var card = display(memory, false);
      CodiTaskCatalog.addTopics(selected, card.subject() + " " + card.note());
    }
    return allowed;
  }

  private Card display(CodiPersonMemory c, boolean full) {
    String note = cipher.decrypt(c.noteEnc, c.cipherContext(), c.ownerId);
    if (c.category.privateValue() && !full) note = "•••• " + note.substring(note.length() - 4);
    return new Card(c.id, c.category, c.subject, note, c.updatedAt);
  }

  /**
   * 사용자가 기억(OWNER 「호칭」 카드)에 정한 호칭. 「선생님이라고 불러 줘」처럼 적었으면 호칭만 남긴다.
   * 카드가 없거나, 기억이 꺼져 있거나, 호칭으로 보기 어려울 만큼 길면 빈 글(호칭 없이 말한다).
   */
  @Transactional(readOnly = true)
  public String address(AuthenticatedPrincipal p) {
    long academy = access.requireWorkspace(p);
    if (!choice(p.userId(), academy, Category.OWNER).enabled()) return "";
    return cards.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(p.userId(), academy).stream()
        .filter(c -> c.category == Category.OWNER && "호칭".equals(c.subject.replaceAll("\\s+", "")))
        .map(c -> addressOf(display(c, true).note()))
        .filter(value -> !value.isEmpty())
        .findFirst()
        .orElse("");
  }

  static String addressOf(String note) {
    String value = clean(note).replaceFirst("\\s*(이)?라고.*$", "").strip();
    return value.isEmpty() || value.length() > 12 || value.contains("\n") ? "" : value;
  }

  @Transactional(readOnly = true)
  public Card reveal(AuthenticatedPrincipal p, UUID id) {
    long academy = access.requireWorkspace(p);
    var c =
        cards
            .findByIdAndOwnerIdAndAcademyId(id.toString(), p.userId(), academy)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    enabled(p.userId(), academy, c.category);
    return display(c, true);
  }

  @Transactional(readOnly = true)
  public List<Card> export(AuthenticatedPrincipal p, Category type) {
    long academy = access.requireWorkspace(p);
    return cards.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(p.userId(), academy).stream()
        .filter(c -> c.category == type)
        .map(c -> display(c, true))
        .toList();
  }

  /**
   * 지금 남아 있는 기억 카드(id → 내용). 다시 그린 「기억했어요」 카드가 아직 그대로인지·취소됐는지·나중에 고쳤는지 가리는 데 쓴다.
   * 없는 id(지운 카드)는 결과에 없다.
   */
  @Transactional(readOnly = true)
  public Map<String, Card> current(AuthenticatedPrincipal p, java.util.Collection<String> ids) {
    if (ids == null || ids.isEmpty()) return Map.of();
    long academy = access.requireWorkspace(p);
    var found = new java.util.HashMap<String, Card>();
    for (var c : cards.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(p.userId(), academy))
      if (ids.contains(c.id)) found.put(c.id, display(c, true));
    return Map.copyOf(found);
  }

  @Transactional
  public void erase(AuthenticatedPrincipal p, Category type, UUID id) {
    long academy = access.requireWorkspace(p);
    cards.lockOwner(p.userId());
    if (id == null) cards.deleteByOwnerIdAndAcademyIdAndCategory(p.userId(), academy, type);
    else
      cards.delete(
          cards
              .findByIdAndOwnerIdAndAcademyId(id.toString(), p.userId(), academy)
              .filter(c -> c.category == type)
              .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
  }

  @Transactional
  public void save(
      AuthenticatedPrincipal p, UUID id, Draft input, Long expectedRevision, boolean edit) {
    long academy = access.requireWorkspace(p);
    cards.lockOwner(p.userId());
    var draft = validate(input);
    var permission = enabled(p.userId(), academy, draft.category());
    if (expectedRevision != null && permission.revision() != expectedRevision)
      throw new ResponseStatusException(HttpStatus.CONFLICT, "기억 설정이 바뀌었어요. 다시 확인해 주세요.");
    var existing = cards.findById(id.toString());
    if (existing.isPresent()
        && (existing.get().ownerId != p.userId()
            || existing.get().academyId != academy
            || existing.get().category != draft.category()))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    if (edit && existing.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    if (!edit && existing.isPresent()) return;
    var card = existing.orElseGet(CodiPersonMemory::new);
    card.id = id.toString();
    card.ownerId = p.userId();
    card.academyId = academy;
    card.category = draft.category();
    card.subject = draft.subject();
    card.noteEnc = cipher.encrypt(draft.note(), card.cipherContext(), p.userId());
    card.updatedAt = clock.instant();
    cards.save(card);
  }

  static String maskAccountInput(String message) {
    if (!message.contains("계좌")) return message;
    return message.replaceAll("(?<![0-9])[0-9](?:[. -]*[0-9]){7,15}(?![0-9])", "[계좌번호]");
  }

  static Category privateEntry(String message) {
    String q = clean(message).replaceAll("\\s+", "");
    if (!(q.endsWith("기억해") || q.endsWith("기억해줘") || q.endsWith("기억해줘요"))) return null;
    if (q.contains("계좌")) return Category.ACCOUNT;
    if (q.contains("연락처") || q.contains("전화번호")) return Category.CONTACT;
    return null;
  }

  public static Map<String, Object> definition() {
    return Map.of(
        "name",
        TOOL,
        "description",
        "코디 기억 카드(승인 카드)를 만든다. category=OWNER: 사용자 자신과 사용자의 일(일에 관한 사실·결정·진행 중인 일, 습관·일정, 호칭·말투 예시·자주 쓰는 표현·판단 기준·목표, 목표는 대상 「목표 · 짧은 이름」),"
            + " category=STUDENT: 학생·학부모별 학습·상담 메모(대상에 사람 이름과 관계, 예: 민수 어머님). 전화번호·계좌 값은 서버가 기억에 넣지 않고 코디 기억 설정에서 사용자가 입력한다.",
        "inputSchema",
        Map.of(
            "type",
            "object",
            "additionalProperties",
            false,
            "required",
            List.of("category", "subject", "note"),
            "properties",
            Map.of(
                "category",
                Map.of("type", "string", "enum", List.of("OWNER", "STUDENT")),
                "subject",
                Map.of("type", "string"),
                "note",
                Map.of("type", "string"))),
        "annotations",
        Map.of("readOnlyHint", false));
  }

  public JsonNode prepare(AuthenticatedPrincipal p, JsonNode args) {
    if (args == null || !args.isObject() || args.size() != 3) throw invalid();
    var draft = validate(json.treeToValue(args, Draft.class));
    if (draft.category().privateValue()) throw invalid();
    long revision = enabled(p.userId(), access.requireWorkspace(p), draft.category()).revision();
    return json.createObjectNode()
        .put("category", draft.category().name())
        .put("subject", draft.subject())
        .put("note", draft.note())
        .put("revision", revision);
  }

  // 자동 압축에서 학생 성적 원문은 기억 후보로 올리지 않는다(학생부가 정본).
  private static final Pattern SCORE =
      Pattern.compile("(?<![0-9])[0-9]{1,3}\\s*(?:점|등급)|성적|석차|백분위|오답\\s*[0-9]");

  /** 자동 압축 요약에 알려 줄 기존 기억 대상(켜진 습관·학생 항목만, 내용 없이 이름만). 같은 대상이면 같은 이름을 쓰게 한다. */
  @Transactional(readOnly = true)
  public List<String> subjects(AuthenticatedPrincipal p) {
    long academy = access.requireWorkspace(p);
    var allowed = new EnumMap<Category, Boolean>(Category.class);
    return cards.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(p.userId(), academy).stream()
        .filter(c -> !c.category.privateValue()
            && allowed.computeIfAbsent(c.category, t -> choice(p.userId(), academy, t).enabled()))
        .map(c -> c.subject)
        .distinct()
        .limit(30)
        .toList();
  }

  /**
   * 자동 압축이 고른 기억 후보를 걸러 저장할 값으로 바꾼다.
   * 연락처·계좌·꺼진 항목·검사에 걸린 값·학생 성적은 뺀다. 같은 항목·대상 카드가 있으면 새로 만들지 않고
   * replaces(기존 카드 id)를 붙여 그 카드를 갱신하게 한다. 내용까지 같으면 뺀다.
   */
  @Transactional(readOnly = true)
  public List<JsonNode> candidates(AuthenticatedPrincipal p, List<Draft> drafts) {
    long academy = access.requireWorkspace(p);
    var existing = cards.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(p.userId(), academy);
    var seen = new HashSet<String>();
    var out = new ArrayList<JsonNode>();
    for (var raw : drafts) {
      if (out.size() >= 3) break;
      Draft draft;
      try {
        draft = validate(raw);
      } catch (ResponseStatusException rejected) {
        continue;
      }
      if (draft.category().privateValue()) continue;
      if (draft.category() == Category.STUDENT && SCORE.matcher(draft.note()).find()) continue;
      var permission = choice(p.userId(), academy, draft.category());
      if (!permission.enabled()) continue;
      String key = draft.subject().replaceAll("\\s+", "");
      if (!seen.add(draft.category() + "/" + key)) continue;
      var same = existing.stream()
          .filter(c -> c.category == draft.category() && c.subject.replaceAll("\\s+", "").equals(key))
          .findFirst();
      var node = json.createObjectNode()
          .put("category", draft.category().name())
          .put("subject", draft.subject())
          .put("note", draft.note())
          .put("revision", permission.revision());
      if (same.isPresent()) {
        String before = display(same.get(), true).note();
        if (before.equals(draft.note())) continue;
        node.put("replaces", same.get().id)
            .put("previousSubject", same.get().subject)
            .put("previousNote", before);
      }
      out.add(node);
    }
    return List.copyOf(out);
  }

  /**
   * 자동 압축 기억(원장 결정 2026-12-10): 후보를 승인 카드 없이 바로 저장한다. 기억은 업무 기록이 아니라 사용자를
   * 아는 것이고, 답 아래 [취소]와 기억 화면에서 언제든 고치고 지울 수 있다. 꺼진 항목·제외 규칙은 candidates를 따른다.
   * 같은 대상 카드는 갱신한다. 저장한 카드와 갱신 전 값을 돌려준다(화면의 「기억했어요」 줄과 [취소]).
   */
  /** 자동 저장 결과. previous는 기존 카드를 갱신했을 때만 있고(이전 대상·내용), [취소]가 그 값으로 되돌린다. 새 카드면 null. */
  record Remembered(Card card, Draft previous) {
    @Override
    public String toString() {
      return "CodiRememberedMemory";
    }
  }

  @Transactional
  public List<Remembered> remember(AuthenticatedPrincipal p, List<Draft> drafts) {
    var saved = new ArrayList<Remembered>();
    for (var args : candidates(p, drafts)) {
      boolean replace = args.hasNonNull("replaces");
      var id = replace ? UUID.fromString(args.get("replaces").asText()) : UUID.randomUUID();
      var draft = new Draft(Category.valueOf(args.path("category").asText()),
          args.path("subject").asText(), args.path("note").asText());
      save(p, id, draft, args.required("revision").asLong(), replace);
      saved.add(new Remembered(
          new Card(id.toString(), draft.category(), draft.subject(), draft.note(), clock.instant()),
          replace ? new Draft(draft.category(), args.path("previousSubject").asText(), args.path("previousNote").asText()) : null));
    }
    return List.copyOf(saved);
  }

  /**
   * 할 줄 아는 것(2026-12-14): 성공한 길을 OWNER 기억 카드로 남긴다(승인 없이, 사용자가 기억 설정에서 보고 지운다). 같은 대상 카드가 있으면
   * 내용과 저장 시각을 새로 써서 최근에 쓴 길이 앞에 오게 한다. 사용자 기억이 꺼져 있거나 검사에 걸리면 남기지 않는다(false).
   * 대화 저장과 따로 돌도록 새 트랜잭션에서 쓴다.
   */
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
  public boolean learn(AuthenticatedPrincipal p, String subject, String note) {
    long academy = access.requireWorkspace(p);
    Draft draft;
    try {
      draft = validate(new Draft(Category.OWNER, subject, note));
    } catch (ResponseStatusException rejected) {
      return false;
    }
    if (!choice(p.userId(), academy, Category.OWNER).enabled()) return false;
    cards.lockOwner(p.userId());
    var card = cards.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(p.userId(), academy).stream()
        .filter(c -> c.category == Category.OWNER && c.subject.equals(draft.subject()))
        .findFirst()
        .orElseGet(() -> {
          var created = new CodiPersonMemory();
          created.id = UUID.randomUUID().toString();
          created.ownerId = p.userId();
          created.academyId = academy;
          created.category = Category.OWNER;
          return created;
        });
    card.subject = draft.subject();
    card.noteEnc = cipher.encrypt(draft.note(), card.cipherContext(), p.userId());
    card.updatedAt = clock.instant();
    cards.save(card);
    return true;
  }

  @Transactional
  public void approve(AuthenticatedPrincipal p, String id, JsonNode args) {
    save(
        p,
        UUID.fromString(id),
        new Draft(
            Category.valueOf(args.path("category").asText()),
            args.path("subject").asText(),
            args.path("note").asText()),
        args.required("revision").asLong(),
        false);
  }

  record Recall(String prompt, List<String> privateValues) {
    /** prompt에서 질문 뒤에 붙은 기억 자료(머리말 포함). 기억이 없으면 빈 글. */
    String memory(String question) {
      return prompt.startsWith(question) ? prompt.substring(question.length()) : "";
    }

    String forTranscript(String reply) {
      for (String value : privateValues) {
        String digits = value.replaceAll("[^0-9]", "");
        String pattern = String.join("[ .-]*", digits.split(""));
        reply = reply.replaceAll(pattern, "•••• " + digits.substring(digits.length() - 4));
      }
      return McpRedaction.text(reply);
    }

    @Override
    public String toString() {
      return "CodiMemoryRecall";
    }
  }

  @Transactional(readOnly = true)
  public Recall context(AuthenticatedPrincipal p, String question, boolean firstTurn) {
    long academy = access.requireWorkspace(p);
    String query = clean(question).replaceAll("\\s+", "");
    var allowed = new EnumMap<Category, Choice>(Category.class);
    var result = new ArrayList<Map<String, String>>();
    var privateValues = new ArrayList<String>();
    var privateCandidates = new EnumMap<Category, List<CodiPersonMemory>>(Category.class);
    boolean recentStudentAdded = false;
    int knowHow = 0;
    for (var c : cards.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(p.userId(), academy)) {
      if (!allowed.computeIfAbsent(c.category, t -> choice(p.userId(), academy, t)).enabled())
        continue;
      // 할 줄 아는 것은 최근에 쓴 것부터 몇 줄만(프롬프트를 짧게).
      if (c.category == Category.OWNER && CodiWorkLog.knowHow(c.subject) && ++knowHow > CodiWorkLog.KNOW_HOW_LIMIT)
        continue;
      boolean mentions = query.contains(c.subject.replaceAll("\\s+", ""));
      if (c.category != Category.OWNER
          && !mentions
          && !(firstTurn && c.category == Category.STUDENT && !recentStudentAdded)) continue;
      if (c.category == Category.STUDENT) recentStudentAdded = true;
      if (c.category == Category.CONTACT && !(query.contains("연락처") || query.contains("전화번호")))
        continue;
      if (c.category == Category.ACCOUNT && !query.contains("계좌")) continue;
      if (c.category.privateValue()) {
        if (query.matches(".*(알려|보여|조회|확인|찾아|몇번|뭐|무엇|어떻게되|[?？]).*"))
          privateCandidates.computeIfAbsent(c.category, k -> new ArrayList<>()).add(c);
        continue;
      }
      result.add(entry(c.subject, c.category, display(c, true).note(), c.updatedAt));
    }
    for (var matches : privateCandidates.values()) {
      if (matches.size() != 1) {
        result.add(Map.of("확인 필요", "번호 후보가 여럿입니다. 코디 기억 설정에서 대상 카드를 골라 주세요."));
        continue;
      }
      var match = matches.getFirst();
      String value = display(match, true).note();
      privateValues.add(value);
      result.add(entry(match.subject, match.category, value, match.updatedAt));
    }
    if (result.isEmpty()) return new Recall(question, List.of());
    return new Recall(question + RECALL_HEADER + json.writeValueAsString(result), List.copyOf(privateValues));
  }

  /**
   * 기억 자료 머리말. 자동 압축 기억(2026-12-10)은 사용자가 승인한 것이 아니므로 「승인한」이라 부르지 않는다. 기억은 그때까지의 맥락이고
   * 지금 요청이 우선이다 — 예전에 「분석은 다른 비서에게 맡김」이 기억으로 남아 나중의 「분석자료 만들어」를 위임으로 바꾼 일(2026-12-11).
   */
  static final String RECALL_HEADER = "\n[코디 기억] 사용자가 저장했거나 지난 대화를 정리하며 코디가 남긴 기록(날짜는 마지막 저장일).\n";

  private static final java.time.format.DateTimeFormatter SAVED_ON = java.time.format.DateTimeFormatter.ISO_LOCAL_DATE;

  /** 기억 한 줄: 대상·항목·내용과 저장일(한국 날짜, 모르면 빈 값). 순서를 고정해 같은 기억은 같은 글이 된다. */
  static Map<String, String> entry(String subject, Category category, String note, Instant updatedAt) {
    var row = new LinkedHashMap<String, String>();
    row.put("대상", subject);
    row.put("항목", category.name());
    row.put("내용", note);
    row.put("저장일", updatedAt == null ? "" : SAVED_ON.format(updatedAt.atZone(
        f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE)));
    return row;
  }
}
