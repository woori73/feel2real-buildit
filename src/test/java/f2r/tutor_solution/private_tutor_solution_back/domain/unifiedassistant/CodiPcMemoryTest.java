package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** 2026-12-25 원장: 같은 계정이면 휴대폰 코디와 PC 코디가 기억을 함께 쓴다. */
class CodiPcMemoryTest {
  static final Instant NOW = Instant.parse("2026-12-25T01:00:00Z");
  static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(7L, "owner", "ADMIN");
  static final AuthenticatedPrincipal OTHER = new AuthenticatedPrincipal(8L, "other", "ADMIN");
  static final String ROOM = UUID.randomUUID().toString();

  final JdbcTemplate db = new JdbcTemplate(new DriverManagerDataSource(
      "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
  final CodiMemories memories = mock(CodiMemories.class);
  final CodiAppAccess access = mock(CodiAppAccess.class);
  final CodiPcMemory pc = new CodiPcMemory(memories, access, db, InstantSource.fixed(NOW));

  @BeforeEach
  void givenTables() {
    db.execute("CREATE TABLE codi_agent_rooms (id VARCHAR(36) PRIMARY KEY, owner_id BIGINT, academy_id BIGINT,"
        + " conversation_id VARCHAR(36), UNIQUE(owner_id, academy_id))");
    db.execute("CREATE TABLE codi_agent_turns (id BIGINT PRIMARY KEY AUTO_INCREMENT, room_id VARCHAR(36), conversation_id VARCHAR(36),"
        + " request_id VARCHAR(36), question MEDIUMTEXT, reply MEDIUMTEXT, model VARCHAR(100), decisions MEDIUMTEXT, created_at TIMESTAMP(6))");
    db.update("INSERT INTO codi_agent_rooms(id,owner_id,academy_id) VALUES (?,7,3)", ROOM);
    when(access.requireWorkspace(any())).thenReturn(3L);
    when(memories.context(any(), anyString(), anyBoolean()))
        .thenAnswer(call -> new CodiMemories.Recall(call.getArgument(1) + "\n[코디 기억] 말투: 짧게", List.of()));
  }

  void phoneTurn(String question, String reply) {
    db.update("INSERT INTO codi_agent_turns(room_id,conversation_id,request_id,question,reply,model,decisions,created_at) VALUES (?,?,?,?,?,'Claude','[]',?)",
        ROOM, ROOM, UUID.randomUUID().toString(), question, reply, Timestamp.from(NOW.minusSeconds(60)));
  }

  @Test
  void givenPhoneTalkAndCards_whenPcStarts_thenPcKnowsBoth() {
    // given
    phoneTurn("내일 수업 준비물 정리해 줘", "단어장과 3과 지문이에요.");
    // when
    String memory = pc.recall(OWNER, "준비물 메모장에 써 줘");
    // then
    assertThat(memory).startsWith("[코디 기억] 말투: 짧게").contains("휴대폰 · 사용자: 내일 수업 준비물 정리해 줘 · 코디: 단어장과 3과 지문이에요.");
  }

  @Test
  void givenPcAnswer_whenSavedTwice_thenOnceInTheSameRoomWithoutChangingThePhonesConversation() {
    // given
    var id = UUID.randomUUID();
    // when
    pc.save(OWNER, id, "1번 문제 풀어 줘", "정답은 ②예요. 연락은 010-1234-5678");
    pc.save(OWNER, id, "1번 문제 풀어 줘", "정답은 ②예요.");
    // then
    var row = db.queryForMap("SELECT room_id,conversation_id,reply FROM codi_agent_turns");
    assertThat(row.get("ROOM_ID")).isEqualTo(ROOM);
    assertThat(row.get("CONVERSATION_ID")).isEqualTo(CodiPcMemory.conversation(ROOM).toString());
    assertThat(row.get("REPLY").toString()).contains("②").doesNotContain("1234-5678");
    assertThat(db.queryForObject("SELECT conversation_id FROM codi_agent_rooms", String.class)).isNull();
    assertThat(pc.recall(OWNER, "아까 답 뭐였지")).contains(" PC · 사용자: 1번 문제 풀어 줘");
  }

  @Test
  void givenAnswersOnPc_whenLookingBack_thenNewestFirstAndOnlyMine() {
    // given
    phoneTurn("휴대폰 질문", "휴대폰 답");
    pc.save(OWNER, UUID.randomUUID(), "1번", "②");
    pc.save(OWNER, UUID.randomUUID(), "2번", "④");
    // when / then
    assertThat(pc.answers(OWNER)).extracting(CodiPcMemory.Answer::question).containsExactly("2번", "1번");
    assertThat(pc.answers(OTHER)).isEmpty();
  }

  @Test
  void givenRememberCommand_whenSaving_thenItBecomesACardOfTheSharedMemory() {
    // given
    when(memories.learn(OWNER, "월요일은 단어 시험을 먼저 본다", "월요일은 단어 시험을 먼저 본다")).thenReturn(true);
    // when / then
    assertThat(pc.remember(OWNER, "월요일은 단어 시험을 먼저 본다")).isTrue();
    assertThat(pc.remember(OWNER, " ")).isFalse();
  }
}
