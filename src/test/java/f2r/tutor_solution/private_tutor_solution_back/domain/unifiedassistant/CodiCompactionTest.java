package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

class CodiCompactionTest {
  // 시험용 작은 기준: 100토큰을 넘으면 압축, 최근 2문답·40토큰 안쪽은 원문 유지.
  final CodiCompaction compaction = new CodiCompaction(100, 40, 2);

  static CodiCompaction.Item item(long id, int hangul) {
    return new CodiCompaction.Item(id, "질".repeat(hangul), "답".repeat(hangul));
  }

  static List<CodiCompaction.Item> items(int count, int hangul) {
    var out = new ArrayList<CodiCompaction.Item>();
    for (int i = 1; i <= count; i++) out.add(item(i, hangul));
    return out;
  }

  @Test
  void givenKoreanAndLatinText_whenEstimatingTokens_thenHangulCountsPerCharAndOthersPerFourChars() {
    // given
    String korean = "안녕하세요", latin = "abcdefgh", mixed = "출결 ok";
    // when
    long k = CodiCompaction.tokens(korean), l = CodiCompaction.tokens(latin), m = CodiCompaction.tokens(mixed);
    // then
    assertThat(k).isEqualTo(5);
    assertThat(l).isEqualTo(2);
    assertThat(m).isEqualTo(2 + 1);
    assertThat(CodiCompaction.tokens(null)).isZero();
  }

  @Test
  void givenSmallConversation_whenPlanning_thenNothingIsFoldedAndAllTurnsStayRaw() {
    // given
    var pending = items(3, 10); // 60 토큰
    // when
    var plan = compaction.plan("", pending);
    // then
    assertThat(plan.needed()).isFalse();
    assertThat(plan.keep()).hasSize(3);
  }

  @Test
  void givenConversationOverTrigger_whenPlanning_thenOldTurnsFoldAndRecentTurnsStayWithinKeepBudget() {
    // given
    var pending = items(6, 10); // 120 토큰, 한 문답 20 토큰
    // when
    var plan = compaction.plan("", pending);
    // then
    assertThat(plan.needed()).isTrue();
    assertThat(plan.keep()).extracting(CodiCompaction.Item::id).containsExactly(5L, 6L);
    assertThat(plan.fold()).extracting(CodiCompaction.Item::id).containsExactly(1L, 2L, 3L, 4L);
  }

  @Test
  void givenOneHugeLatestTurn_whenPlanning_thenTheLatestTurnIsStillKeptRaw() {
    // given
    var pending = List.of(item(1, 10), item(2, 200));
    // when
    var plan = compaction.plan("", pending);
    // then
    assertThat(plan.keep()).extracting(CodiCompaction.Item::id).containsExactly(2L);
    assertThat(plan.fold()).extracting(CodiCompaction.Item::id).containsExactly(1L);
  }

  @Test
  void givenMoreThanSixtyFourShortTurns_whenPlanning_thenTurnCountAloneTriggersCompaction() {
    // given
    var roomy = new CodiCompaction(1_000_000, 1_000_000, 16);
    var pending = items(CodiLimits.HISTORY + 1, 1);
    // when
    var plan = roomy.plan("", pending);
    // then
    assertThat(plan.keep()).hasSize(16);
    assertThat(plan.fold()).hasSize(CodiLimits.HISTORY + 1 - 16);
  }

  @Test
  void givenPreviousSummaryAndManyOldTurns_whenBuildingTranscript_thenNewestRawWithinBudgetAndOlderAsExtract() {
    // given
    var fold = items(8, 20); // 문답당 40 토큰, 예산 100 → 최근 2문답 원문
    // when
    String text = compaction.transcript("결정된 일\n- 기존", fold, List.of("원장 습관"));
    // then
    assertThat(text).startsWith("이전 요약:\n결정된 일\n- 기존");
    assertThat(text).contains("더 오래된 대화 발췌:", "기존 기억 대상: 원장 습관", "정리할 대화:\n사용자: ");
    assertThat(text.split("사용자: ", -1)).hasSize(3);
  }

  @Test
  void givenVeryLongReply_whenClipping_thenHeadAndTailRemainWithinLimit() {
    // given
    String longText = "가".repeat(CodiCompaction.ITEM_CHARS) + "끝";
    // when
    String clipped = CodiCompaction.clip(longText);
    // then
    assertThat(clipped).contains("…(중략)…").endsWith("끝");
    assertThat(clipped.length()).isLessThan(CodiCompaction.ITEM_CHARS + 20);
    assertThat(CodiCompaction.clip("짧은 글")).isEqualTo("짧은 글");
  }

  @Test
  void givenModelJsonWithMemories_whenParsing_thenSummaryAndOnlyOwnerOrStudentCandidatesUpToThree() {
    // given
    String raw = """
        결과입니다.
        {"summary":"결정된 일\\n- 금요일 보강","memories":[
          {"category":"OWNER","subject":"원장 말투","note":"짧게 존댓말"},
          {"category":"CONTACT","subject":"어머님","note":"01000000000"},
          {"category":"STUDENT","subject":"학생A","note":"영어 독해 보강"},
          {"category":"OWNER","subject":"운영","note":"토요일 휴원"},
          {"category":"OWNER","subject":"넷째","note":"넘침"}]}
        """;
    // when
    var parsed = CodiCompaction.parse(raw);
    // then
    assertThat(parsed.summary()).isEqualTo("결정된 일\n- 금요일 보강");
    assertThat(parsed.memories()).extracting(CodiMemories.Draft::subject).containsExactly("원장 말투", "학생A", "운영");
  }

  @Test
  void givenBrokenJson_whenParsing_thenWholeTextBecomesSummaryWithoutCandidates() {
    // given
    String raw = "결정된 일: 보강 확정 {깨진";
    // when
    var parsed = CodiCompaction.parse(raw);
    // then
    assertThat(parsed.summary()).isEqualTo("결정된 일: 보강 확정 {깨진");
    assertThat(parsed.memories()).isEmpty();
  }

  @Test
  void givenSummaryWithAccountNumber_whenParsing_thenAccountIsMasked() {
    // given
    String raw = "{\"summary\":\"수납 계좌 110-123-456789 로 안내\",\"memories\":[]}";
    // when
    var parsed = CodiCompaction.parse(raw);
    // then
    assertThat(parsed.summary()).doesNotContain("110-123-456789").contains("[계좌번호]");
  }

  @Test
  void givenConversationOverTrigger_whenBuildingContext_thenSummaryLeadsRecentTurnsAndIsStored() {
    // given
    var pending = items(6, 10);
    var saved = new AtomicReference<CodiCompaction.Stored>();
    var seenInstruction = new AtomicReference<String>();
    CodiCompaction.Summarizer model = (instruction, transcript) -> {
      seenInstruction.set(instruction);
      return "{\"summary\":\"결정된 일\\n- 보강\",\"memories\":[{\"category\":\"OWNER\",\"subject\":\"말투\",\"note\":\"짧게\"}]}";
    };
    // when
    var context = compaction.context(null, pending, model, List::of, saved::set);
    // then
    assertThat(context.compacted()).isTrue();
    assertThat(seenInstruction.get()).contains("결정된 일", "진행 중인 일", "사용자의 선호·말투", "미해결 질문");
    assertThat(context.exchanges().getFirst()).isEqualTo(new CodiMessages.Exchange(CodiCompaction.LABEL, "결정된 일\n- 보강"));
    assertThat(context.exchanges()).hasSize(3);
    assertThat(saved.get()).isEqualTo(new CodiCompaction.Stored(4, "결정된 일\n- 보강"));
    assertThat(context.memories()).extracting(CodiMemories.Draft::subject).containsExactly("말투");
  }

  @Test
  void givenStoredSummaryUnderTrigger_whenBuildingContext_thenNoModelCallAndSummaryStillLeads() {
    // given
    var stored = new CodiCompaction.Stored(10, "요약");
    CodiCompaction.Summarizer model = (instruction, transcript) -> { throw new AssertionError("호출 금지"); };
    // when
    var context = compaction.context(stored, items(2, 5), model, List::of, s -> { throw new AssertionError(); });
    // then
    assertThat(context.compacted()).isFalse();
    assertThat(context.exchanges()).hasSize(3);
    assertThat(context.exchanges().getFirst().answer()).isEqualTo("요약");
  }

  @Test
  void givenSummarizerFailure_whenBuildingContext_thenFallBackToExtractWithoutSaving() {
    // given
    CodiCompaction.Summarizer model = (instruction, transcript) -> {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    };
    // when
    var context = compaction.context(null, items(6, 10), model, List::of, s -> { throw new AssertionError(); });
    // then
    assertThat(context.compacted()).isFalse();
    assertThat(context.exchanges().getFirst().question()).isEqualTo(CodiCompaction.LABEL);
    assertThat(context.exchanges().getFirst().answer()).contains("→");
    assertThat(context.memories()).isEmpty();
  }

  @Test
  void givenLeaseLostWhileSaving_whenBuildingContext_thenConflictIsPropagated() {
    // given
    CodiCompaction.Summarizer model = (instruction, transcript) -> "{\"summary\":\"요약\"}";
    // when / then
    assertThatThrownBy(() -> compaction.context(null, items(6, 10), model, List::of,
        s -> { throw new ResponseStatusException(HttpStatus.CONFLICT); }))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(409));
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenStoredRow_whenLoading_thenThatConversationRowIsReturned() {
    // given
    var db = mock(JdbcTemplate.class);
    var withDb = new CodiCompaction(100, 40, 2, db, InstantSource.fixed(Instant.EPOCH));
    when(db.query(contains("WHERE room_id=? AND conversation_id=?"), any(RowMapper.class), eq("room"), eq("chat")))
        .thenReturn(List.of(new CodiCompaction.Stored(7, "요약")));
    // when
    var stored = withDb.load("room", "chat");
    // then
    assertThat(stored).isEqualTo(new CodiCompaction.Stored(7, "요약"));
  }

  @Test
  void givenNewSummary_whenStoring_thenUpsertsOneRowPerConversation() {
    // given
    var db = mock(JdbcTemplate.class);
    var withDb = new CodiCompaction(100, 40, 2, db, InstantSource.fixed(Instant.EPOCH));
    // when
    withDb.store("room", "chat", new CodiCompaction.Stored(9, "요약"), "Claude");
    // then
    verify(db).update(contains("ON DUPLICATE KEY UPDATE"), eq("room"), eq("chat"), eq(9L), eq("요약"), eq("Claude"),
        eq(Timestamp.from(Instant.EPOCH)));
  }

  @Test
  void givenTwoRooms_whenMakingRoomKeys_thenEachRoomHasItsOwnStableKeyUnlikeItsId() {
    // given
    String room = "11111111-1111-1111-1111-111111111111", other = "22222222-2222-2222-2222-222222222222";
    // when
    String key = CodiCompaction.roomKey(room);
    // then: 같은 방은 늘 같은 열쇠, 다른 방과 방 id 자신과는 다르다(36자 UUID)
    assertThat(key).isEqualTo(CodiCompaction.roomKey(room)).isNotEqualTo(CodiCompaction.roomKey(other)).isNotEqualTo(room)
        .hasSize(36);
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenRoomSummaryRow_whenLoadingRoom_thenItIsUsedWithoutLookingAtOlderRows() {
    // given
    var db = mock(JdbcTemplate.class);
    var withDb = new CodiCompaction(100, 40, 2, db, InstantSource.fixed(Instant.EPOCH));
    when(db.query(contains("WHERE room_id=? AND conversation_id=?"), any(RowMapper.class), eq("room"),
        eq(CodiCompaction.roomKey("room")))).thenReturn(List.of(new CodiCompaction.Stored(12, "방 요약")));
    // when
    var stored = withDb.loadRoom("room");
    // then
    assertThat(stored).isEqualTo(new CodiCompaction.Stored(12, "방 요약"));
    verify(db, never()).query(anyString(), any(RowMapper.class), eq("room"), eq("room"));
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenOnlyTheSummaryFromBeforeNewChat_whenLoadingRoom_thenItIsCarriedOverOnlyIfNoOtherConversationTurnIsInsideIt() {
    // given: 방 요약 행은 아직 없고, 「새 대화」 전 방 요약(대화 id = 방 id)만 있다
    var db = mock(JdbcTemplate.class);
    var withDb = new CodiCompaction(100, 40, 2, db, InstantSource.fixed(Instant.EPOCH));
    when(db.query(contains("WHERE room_id=? AND conversation_id=?"), any(RowMapper.class), eq("room"),
        eq(CodiCompaction.roomKey("room")))).thenReturn(List.of());
    when(db.query(contains("WHERE room_id=? AND conversation_id=?"), any(RowMapper.class), eq("room"), eq("room")))
        .thenReturn(List.of(new CodiCompaction.Stored(5, "옛 요약")));
    when(db.queryForObject(contains("conversation_id<>?"), eq(Integer.class), eq("room"), eq("room"), eq(5L)))
        .thenReturn(0, 1);
    // when
    var clean = withDb.loadRoom("room");
    var skipping = withDb.loadRoom("room");
    // then: 범위 안에 다른 대화의 턴이 없으면 이어받고, 있으면(그 턴이 빠진 요약) 쓰지 않는다
    assertThat(clean).isEqualTo(new CodiCompaction.Stored(5, "옛 요약"));
    assertThat(skipping).isNull();
  }

  @Test
  void givenNewSummary_whenStoringRoom_thenUpsertsTheRoomKeyRow() {
    // given
    var db = mock(JdbcTemplate.class);
    var withDb = new CodiCompaction(100, 40, 2, db, InstantSource.fixed(Instant.EPOCH));
    // when
    withDb.storeRoom("room", new CodiCompaction.Stored(9, "요약"), "Claude");
    // then
    verify(db).update(contains("ON DUPLICATE KEY UPDATE"), eq("room"), eq(CodiCompaction.roomKey("room")), eq(9L),
        eq("요약"), eq("Claude"), eq(Timestamp.from(Instant.EPOCH)));
  }

  @Test
  void givenDeletedConversation_whenForgetting_thenAllOrOverlappingSummaryIsPhysicallyDeleted() {
    // given
    var db = mock(JdbcTemplate.class);
    var withDb = new CodiCompaction(100, 40, 2, db, InstantSource.fixed(Instant.EPOCH));
    var from = Timestamp.from(Instant.EPOCH);
    var until = Timestamp.from(Instant.EPOCH.plusSeconds(86_400));
    // when
    withDb.forget("room");
    withDb.forget("room", from, until);
    // then
    verify(db).update("DELETE FROM codi_agent_compactions WHERE room_id=?", "room");
    verify(db).update(contains("through_turn_id>=(SELECT MIN(t.id) FROM codi_agent_turns t"),
        eq("room"), eq("room"), eq(from), eq(until));
  }

  @Test
  void givenRememberedCards_whenAttachingToAnswer_thenEachShowsSavedLineWithCancelChoiceForItsCategory() {
    // given
    var memory = new CodiMemories.Remembered(
        new CodiMemories.Card("card-1", CodiMemories.Category.OWNER, "목표 · 중등부 확장", "내년 봄 개설", Instant.EPOCH), null);
    // when
    var cards = CodiAgentConversation.withRememberedCards(List.of(), List.of(memory));
    // then
    assertThat(cards).hasSize(1);
    var card = cards.getFirst();
    assertThat(card.id()).isEqualTo("card-1");
    assertThat(card.type()).isEqualTo(CodiAgentConversation.MEMORY_SAVED);
    assertThat(card.summary()).isEqualTo("기억했어요: 목표 · 중등부 확장 · 내년 봄 개설");
    assertThat(card.choices()).containsExactly(new CodiWorkAgent.Choice("OWNER", "취소"));
    assertThat(card.previous()).isNull();
    assertThat(CodiAgentConversation.withRememberedCards(List.of(), List.of())).isEmpty();
  }

  @Test
  void givenUpdatedExistingMemory_whenAttachingToAnswer_thenPreviousValueIsCarriedForCancelToRestore() {
    // given
    var updated = new CodiMemories.Remembered(
        new CodiMemories.Card("card-2", CodiMemories.Category.OWNER, "말투", "짧게 존댓말", Instant.EPOCH),
        new CodiMemories.Draft(CodiMemories.Category.OWNER, "말투", "길게 설명"));
    // when
    var card = CodiAgentConversation.withRememberedCards(List.of(), List.of(updated)).getFirst();
    // then
    assertThat(card.id()).isEqualTo("card-2");
    assertThat(card.summary()).isEqualTo("기억했어요: 말투 · 짧게 존댓말");
    assertThat(card.previous()).isEqualTo(java.util.Map.of("category", "OWNER", "subject", "말투", "note", "길게 설명"));
  }
}
