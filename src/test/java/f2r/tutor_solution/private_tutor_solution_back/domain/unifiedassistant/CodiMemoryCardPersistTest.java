package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRateLimit;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * 2026-12-14 원장 실사용: 답 아래 「기억했어요 … [취소]」 카드가 다른 앱에 갔다 돌아오면 사라졌다(기억은 저장돼 있음).
 * 카드는 턴과 함께 저장되고(V1234 memory_cards), 다시 그릴 때 지금 기억 상태에 맞춰 [취소]·「취소됨」·「고친 기억」으로 보인다.
 */
class CodiMemoryCardPersistTest {
  static final Instant NOW = Instant.parse("2026-12-14T03:00:00Z");
  static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  static final long ACADEMY = 3L;
  static final String ROOM = UUID.randomUUID().toString();

  final JdbcTemplate db = new JdbcTemplate(new DriverManagerDataSource(
      "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
  final JsonMapper json = JsonMapper.builder().build();
  final CodiMemories memories = mock(CodiMemories.class);
  final CodiAgentConversation conversation = new CodiAgentConversation(memories, mock(DashboardAttendanceService.class),
      mock(CodiMessages.class), mock(CodiAgentMcp.class), mock(McpRateLimit.class), json, db,
      mock(TransactionTemplate.class), InstantSource.fixed(NOW));

  @BeforeEach
  void givenTables() {
    db.execute("CREATE TABLE codi_agent_rooms (id VARCHAR(36) PRIMARY KEY, owner_id BIGINT, academy_id BIGINT,"
        + " grant_id VARCHAR(64), conversation_id VARCHAR(36), inflight_id VARCHAR(36), inflight_until TIMESTAMP(6))");
    db.execute("CREATE TABLE codi_agent_turns (id BIGINT PRIMARY KEY AUTO_INCREMENT, room_id VARCHAR(36), conversation_id VARCHAR(36),"
        + " request_id VARCHAR(36), question MEDIUMTEXT, reply MEDIUMTEXT, model VARCHAR(100), decisions MEDIUMTEXT,"
        + " created_at TIMESTAMP(6), tool_steps MEDIUMTEXT, view_cards MEDIUMTEXT, attachment_sources MEDIUMTEXT,"
        + " phone_card MEDIUMTEXT, memory_cards MEDIUMTEXT)");
    db.update("INSERT INTO codi_agent_rooms(id,owner_id,academy_id) VALUES (?,?,?)", ROOM, OWNER.userId(), ACADEMY);
  }

  /** 압축이 바로 저장한 기억과 함께 턴을 저장한다(라이브 답과 같은 카드를 같은 JSON으로). */
  void turnWithRemembered(CodiMemories.Remembered... remembered) {
    var cards = CodiAgentConversation.withRememberedCards(List.of(), List.of(remembered));
    db.update("INSERT INTO codi_agent_turns(room_id,conversation_id,request_id,question,reply,model,decisions,created_at,memory_cards)"
            + " VALUES (?,?,?,?,?,?,'[]',?,?)",
        ROOM, ROOM, UUID.randomUUID().toString(), "비서실장 조사해 줘", "조사 결과입니다.", "Claude",
        Timestamp.from(NOW.minusSeconds(3600)), json.writeValueAsString(cards));
  }

  static CodiMemories.Card memory(String id, String subject, String note) {
    return new CodiMemories.Card(id, CodiMemories.Category.OWNER, subject, note, NOW);
  }

  List<CodiWorkAgent.Card> reloadedCards() {
    return conversation.resume(OWNER, ACADEMY).getFirst().turns().getFirst().cards();
  }

  @Test
  void givenSavedTurnWithMemoryCardStillUnchanged_whenReloadingConversation_thenCardAndCancelChoiceComeBack() {
    // given: 답 아래 「기억했어요」 카드가 턴과 함께 저장됐고, 기억은 그대로다
    turnWithRemembered(new CodiMemories.Remembered(memory("m-1", "목표 · 비서실장", "코디를 비서실장으로"), null));
    when(memories.current(eq(OWNER), any())).thenReturn(Map.of("m-1", memory("m-1", "목표 · 비서실장", "코디를 비서실장으로")));
    // when: 다른 앱에 갔다 돌아와 대화를 다시 그린다
    var cards = reloadedCards();
    // then: 방금 받은 답과 같은 카드와 [취소]가 보인다
    assertThat(cards).hasSize(1);
    var card = cards.getFirst();
    assertThat(card.id()).isEqualTo("m-1");
    assertThat(card.type()).isEqualTo(CodiAgentConversation.MEMORY_SAVED);
    assertThat(card.summary()).isEqualTo("기억했어요: 목표 · 비서실장 · 코디를 비서실장으로");
    assertThat(card.status()).isEqualTo("saved");
    assertThat(card.choices()).containsExactly(new CodiWorkAgent.Choice("OWNER", "취소"));
  }

  @Test
  void givenUpdatedMemoryCardSaved_whenReloadingConversation_thenPreviousValueSurvivesForCancelToRestore() {
    // given: 기존 카드를 갱신한 기억(이전 값 포함)
    turnWithRemembered(new CodiMemories.Remembered(memory("m-2", "말투", "짧게 존댓말"),
        new CodiMemories.Draft(CodiMemories.Category.OWNER, "말투", "길게 설명")));
    when(memories.current(eq(OWNER), any())).thenReturn(Map.of("m-2", memory("m-2", "말투", "짧게 존댓말")));
    // when
    var card = reloadedCards().getFirst();
    // then: [취소]가 되돌릴 이전 값이 다시 그린 카드에도 있다
    assertThat(card.choices()).hasSize(1);
    assertThat(card.previous()).isEqualTo(Map.of("category", "OWNER", "subject", "말투", "note", "길게 설명"));
  }

  @Test
  void givenMemoryAlreadyCancelled_whenReloadingConversation_thenCardShowsCancelledWithoutCancelButton() {
    // given: 새 기억을 [취소]로 지웠다(기억 화면에서 지운 것도 같다)
    turnWithRemembered(new CodiMemories.Remembered(memory("m-3", "목표 · 비서실장", "코디를 비서실장으로"), null));
    when(memories.current(eq(OWNER), any())).thenReturn(Map.of());
    // when
    var card = reloadedCards().getFirst();
    // then: 오류 없이 「취소됨」으로 보이고 다시 누를 [취소]가 없다
    assertThat(card.status()).isEqualTo(CodiAgentConversation.MEMORY_CANCELLED);
    assertThat(card.choices()).isEmpty();
    assertThat(card.summary()).isEqualTo("기억했어요: 목표 · 비서실장 · 코디를 비서실장으로");
  }

  @Test
  void givenUpdatedMemoryRestoredByCancel_whenReloadingConversation_thenCardShowsCancelled() {
    // given: 갱신한 기억을 [취소]로 이전 값에 되돌렸다
    turnWithRemembered(new CodiMemories.Remembered(memory("m-4", "말투", "짧게 존댓말"),
        new CodiMemories.Draft(CodiMemories.Category.OWNER, "말투", "길게 설명")));
    when(memories.current(eq(OWNER), any())).thenReturn(Map.of("m-4", memory("m-4", "말투", "길게 설명")));
    // when
    var card = reloadedCards().getFirst();
    // then
    assertThat(card.status()).isEqualTo(CodiAgentConversation.MEMORY_CANCELLED);
    assertThat(card.choices()).isEmpty();
  }

  @Test
  void givenMemoryEditedLater_whenReloadingConversation_thenCardIsDisabledSoCancelCannotOverwriteTheEdit() {
    // given: 그 뒤 기억 화면에서 내용을 고쳤다
    turnWithRemembered(new CodiMemories.Remembered(memory("m-5", "목표 · 비서실장", "코디를 비서실장으로"), null));
    when(memories.current(eq(OWNER), any())).thenReturn(Map.of("m-5", memory("m-5", "목표 · 비서실장", "내년 봄까지 완성")));
    // when
    var card = reloadedCards().getFirst();
    // then
    assertThat(card.status()).isEqualTo(CodiAgentConversation.MEMORY_CHANGED);
    assertThat(card.choices()).isEmpty();
    assertThat(card.undoable()).isFalse();
  }

  @Test
  void givenMemoryLookupFails_whenReloadingConversation_thenStoredCardStillShowsInsteadOfDisappearing() {
    // given
    turnWithRemembered(new CodiMemories.Remembered(memory("m-6", "목표 · 비서실장", "코디를 비서실장으로"), null));
    when(memories.current(eq(OWNER), any())).thenThrow(new IllegalStateException("down"));
    // when
    var cards = reloadedCards();
    // then
    assertThat(cards).hasSize(1);
    assertThat(cards.getFirst().status()).isEqualTo("saved");
  }

  @Test
  void givenTurnWithoutMemoryCards_whenReloadingConversation_thenNoMemoryLookupAndNoCards() {
    // given: 예전 턴(memory_cards NULL)
    db.update("INSERT INTO codi_agent_turns(room_id,conversation_id,request_id,question,reply,model,decisions,created_at)"
        + " VALUES (?,?,?,?,?,?,'[]',?)", ROOM, ROOM, UUID.randomUUID().toString(), "안녕", "안녕하세요", "Claude",
        Timestamp.from(NOW.minusSeconds(60)));
    // when
    var cards = reloadedCards();
    // then
    assertThat(cards).isEmpty();
    org.mockito.Mockito.verifyNoInteractions(memories);
  }
}
