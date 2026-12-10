package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.io.IOException;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
class CodiTaskCatalog {
  record Card(String id, String chip, String title, String desc, String startText,
              List<String> tools, String connect) {}
  record Listing(List<Card> cards, Set<String> personal, Map<String, Long> counts) {}
  record ToolCard(String id, String label) {}

  private final List<Card> cards;
  private final Set<String> ids;
  private final String toolMap;
  private final CodiAppAccess access;
  private final JdbcTemplate db;
  private final CodiMemories memories;

  CodiTaskCatalog(ObjectMapper json, CodiAppAccess access, JdbcTemplate db, CodiMemories memories) throws IOException {
    this.access = access;
    this.db = db;
    this.memories = memories;
    try (var input = new ClassPathResource("codi/task_catalog.json").getInputStream()) {
      cards = List.of(json.readValue(input, Card[].class));
    }
    ids = Set.copyOf(cards.stream().map(Card::id).toList());
    if (ids.size() != cards.size()) throw new IllegalStateException("Duplicate catalog card");
    var toolOwners = new HashMap<String, List<String>>();
    for (var card : cards) for (var tool : card.tools())
      toolOwners.computeIfAbsent(tool, ignored -> new ArrayList<>()).add(card.id());
    var entries = new ArrayList<ToolCard>();
    toolOwners.forEach((tool, owners) -> {
      var label = CodiToolActivity.knownLabel(tool);
      // Shared tools and the generic fallback label do not identify a specific task.
      if (label != null && owners.size() == 1) entries.add(new ToolCard(owners.getFirst(), label));
    });
    toolMap = json.writeValueAsString(entries);
  }

  /** 개인 비서(학원 업무 공간 없음)에 보일 카드: 개인 도구만 쓰고, 바로 시작할 수 있고(학원 PC·금고 로그인 불필요), 학원·학생 일을 말하지 않는 것만. */
  static boolean personalCard(Card card) {
    return f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp.PERSONAL_TOOLS.containsAll(card.tools())
        && "READY".equals(card.connect())
        && ACADEMY_WORDS.stream().noneMatch(word -> (card.chip() + " " + card.title()).contains(word));
  }

  private static final List<String> ACADEMY_WORDS = List.of("학원", "학생", "학부모", "강사", "수강료", "교재", "출결", "채점");

  @Transactional(readOnly = true)
  Listing list(AuthenticatedPrincipal owner) {
    long academy = access.requireWorkspace(owner);
    var visible = academy == CodiAppAccess.PERSONAL ? cards.stream().filter(CodiTaskCatalog::personalCard).toList() : cards;
    var personal = new LinkedHashSet<String>();
    var allowed = memories.catalogTopics(owner.userId(), academy, personal);
    // Older conversational summaries have no per-category provenance.
    if (personal.size() < 2 && allowed.size() == CodiMemories.Category.values().length) {
      var excerpts = db.query("""
          SELECT LEFT(t.question,160), LEFT(t.reply,160) FROM codi_agent_turns t
          JOIN codi_agent_rooms r ON r.id=t.room_id WHERE r.owner_id=? AND r.academy_id=?
          AND (t.model IS NULL OR t.model NOT LIKE '공유 자료%')
          ORDER BY t.id DESC LIMIT 20
          """, (rs, i) -> CodiConversationSummary.add("", rs.getString(1), rs.getString(2)),
          owner.userId(), academy);
      for (var excerpt : excerpts) addTopics(personal, excerpt);
    }
    // Typed activity can also summarize conversations without reading their unclassified text.
    if (personal.size() < 2 && !allowed.isEmpty()) {
      var recentTools = db.query("""
          SELECT step.label FROM (SELECT t.tool_steps FROM codi_agent_turns t
            JOIN codi_agent_rooms r ON r.id=t.room_id WHERE r.owner_id=? AND r.academy_id=?
            AND t.tool_steps IS NOT NULL ORDER BY t.id DESC LIMIT 20) recent
          JOIN JSON_TABLE(recent.tool_steps, '$[*]' COLUMNS(label VARCHAR(90) PATH '$.label',
            status VARCHAR(16) PATH '$.status')) step ON step.status='done'
          """, (rs, i) -> rs.getString(1), owner.userId(), academy);
      for (var label : recentTools) {
        if (personal.size() >= 2) break;
        if (allowed.contains(CodiMemories.Category.STUDENT)) {
          switch (label) {
            case "출결 이력 확인" -> personal.add("attendance");
            case "채점 대기 확인", "채점 초안 준비" -> personal.add("grading");
            case "학생부 확인" -> personal.add("weakness");
          }
        }
        if (allowed.contains(CodiMemories.Category.OWNER) && label.equals("지원 공고 확인")) personal.add("academy-support");
      }
    }
    var shown = visible.stream().map(Card::id).collect(java.util.stream.Collectors.toSet());
    personal.retainAll(shown);
    var counts = new HashMap<>(counts());
    counts.keySet().retainAll(shown);
    return new Listing(visible, personal, counts);
  }

  // Only curated IDs leave this function, never an excerpt, subject, name or number.
  static void addTopics(Set<String> selected, String text) {
    for (var topic : TOPICS.entrySet()) {
      if (selected.size() >= 2) return;
      if (topic.getValue().stream().anyMatch(text::contains)) selected.add(topic.getKey());
    }
  }

  private static final Map<String, List<String>> TOPICS = Map.ofEntries(
      Map.entry("hiring", List.of("강사 채용", "강사 모집", "고용지원금")),
      Map.entry("homepage", List.of("홈페이지", "학원 사이트")),
      Map.entry("weakness", List.of("약점", "오답")), Map.entry("consult", List.of("상담 일정", "학부모 상담")),
      Map.entry("poster", List.of("포스터")), Map.entry("notice", List.of("학부모 안내문")),
      Map.entry("event", List.of("설명회")), Map.entry("exercise", List.of("운동 계획")),
      Map.entry("travel", List.of("출장")), Map.entry("tax-pack", List.of("세무사")),
      Map.entry("tuition", List.of("수강료")), Map.entry("attendance", List.of("출결", "미등원")));

  Map<String, Long> counts() {
    return db.query("""
        SELECT id, COUNT(DISTINCT owner_id) AS owners FROM (
          SELECT card_id COLLATE utf8mb4_bin AS id, owner_id FROM codi_task_starts
          UNION ALL
          SELECT mapping.card COLLATE utf8mb4_bin, r.owner_id FROM codi_agent_turns t
          JOIN codi_agent_rooms r ON r.id=t.room_id
          JOIN JSON_TABLE(t.tool_steps, '$[*]' COLUMNS(
            label VARCHAR(90) PATH '$.label', status VARCHAR(16) PATH '$.status')) steps ON steps.status='done'
          JOIN JSON_TABLE(?, '$[*]' COLUMNS(
            card VARCHAR(64) PATH '$.id', label VARCHAR(90) PATH '$.label')) mapping ON mapping.label=steps.label
        ) activity GROUP BY id HAVING COUNT(DISTINCT owner_id)>=10
        """, rs -> {
          var counts = new HashMap<String, Long>();
          while (rs.next()) counts.put(rs.getString("id"), rs.getLong("owners"));
          return counts;
        }, toolMap);
  }

  @Transactional
  void start(AuthenticatedPrincipal owner, String id) {
    long academy = access.requireWorkspace(owner);
    if (!ids.contains(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    if (academy == CodiAppAccess.PERSONAL && cards.stream().noneMatch(c -> c.id().equals(id) && personalCard(c)))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    db.update("INSERT INTO codi_task_starts(card_id,owner_id) VALUES (?,?) ON DUPLICATE KEY UPDATE card_id=card_id",
        id, owner.userId());
  }
}
