package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 2026-12-13 원장 실사용 세 가지: 지난 턴 사진을 다음 질문에서 실제로 다시 보게 하기, 지난 턴 도구 결과를 시각과 함께 사실로 넘기기,
 * 오류 결과를 성공처럼 남기지 않기.
 */
class CodiAttachmentContextTest {
  private static final ObjectMapper JSON = new ObjectMapper();
  private final Clock clock = Clock.fixed(Instant.parse("2026-12-13T01:00:00Z"), ZoneOffset.UTC);

  static CodiGradingPhotos.Photo photo(int n) {
    return new CodiGradingPhotos.Photo("사진 " + n, new byte[] {(byte) n, 7});
  }

  // ---- 1. 지난 턴 사진 ----

  @Test
  void givenPreviousTurnWithRetainedPhoto_whenBuildingClaudeRequest_thenPhotoIsARealImageBlockInThatTurn() throws Exception {
    // given: 앞 턴에 스크린샷 1장을 보냈고, 그 사진을 다시 붙인다
    var item = new CodiCompaction.Item(1, "이 화면 봐 줘", "설정 화면입니다.", 1, List.of(photo(1)));
    var history = List.of(item.exchange());
    var messages = new CodiMessages(null, "quick", "deep", clock);

    // when
    JsonNode request = JSON.readTree(com.anthropic.core.ObjectMappers.jsonMapper()
        .writeValueAsString(messages.request(history, "방금 사진 다시 확인해 줘", null, null)._body()));

    // then: 첫 사용자 차례에 그림 블록 + 「다시 붙였습니다」 안내, 마지막 답에 캐시 지점(사진까지 앞부분 캐시)
    var first = request.path("messages").get(0).path("content");
    assertThat(first.get(0).path("type").asText()).isEqualTo("image");
    assertThat(first.get(1).path("text").asText()).contains("이 화면 봐 줘", "이 메시지에 그 사진을 다시 붙였습니다");
    assertThat(request.path("messages").get(1).path("content").get(0).path("cache_control").path("type").asText())
        .isEqualTo("ephemeral");
    assertThat(CodiContextOverflowTest.images(request)).isEqualTo(1);
  }

  @Test
  void givenPreviousTurnWithRetainedPhoto_whenBuildingChatGptInput_thenPhotoIsInputImageInThatTurn() {
    // given
    var item = new CodiCompaction.Item(1, "이 화면 봐 줘", "설정 화면입니다.", 1, List.of(photo(1)));

    // when
    var input = CodiChatGpt.input(List.of(item.exchange()), "사진 한 장이 보이니", null);

    // then: 지난 사용자 차례가 글 + input_image, 이번 차례는 글만
    @SuppressWarnings("unchecked")
    var earlier = (List<Map<String, Object>>) ((Map<String, Object>) input.get(0)).get("content");
    assertThat(earlier).extracting(part -> part.get("type")).containsExactly("input_text", "input_image");
    assertThat((String) earlier.get(1).get("image_url")).startsWith("data:image/jpeg;base64,");
    assertThat(((Map<?, ?>) input.get(1)).get("role")).isEqualTo("assistant");
    assertThat(input).hasSize(3);
  }

  @Test
  void givenPreviousTurnWithoutRetainedPhoto_whenBuildingExchange_thenNoteKeepsEarlierAnswerAndOffersReopenTool() {
    // given: 사진 4장을 보냈지만 다시 붙일 사진이 없다(오래된 턴)
    var item = new CodiCompaction.Item(1, "이 시험지 봐 줘", "네 장 모두 확인했습니다.", 4, List.of());

    // when
    var exchange = item.exchange();

    // then
    assertThat(exchange.images()).isEmpty();
    // 그 턴에 실제로 보고 쓴 답은 기록으로 유지되고(거두지 않음), 다시 볼 길(recent_attachment_view)이 적힌다
    assertThat(exchange.question()).contains("사진·첨부 4장", "이번 요청에는 그 사진이 들어 있지 않습니다",
        "그 첨부를 실제로 보고 쓴 것", "지어낸 것이라 고치지 않습니다", "recent_attachment_view");
  }

  @Test
  void givenPhotoTurnFoldedIntoSummary_whenCompacting_thenSummaryTextKeepsOnlyTheFactAndKeptTurnKeepsPhoto() {
    // given: 앞 턴(사진 2장)은 접히고 마지막 턴(사진 1장)은 남는다
    var compaction = new CodiCompaction(10, 40, 1);
    var folded = new CodiCompaction.Item(1, "시험지 봐 줘", "확인했습니다.".repeat(20), 2, List.of(photo(1), photo(2)));
    var kept = new CodiCompaction.Item(2, "이 화면은?", "설정 화면입니다.", 1, List.of(photo(3)));
    var transcripts = new ArrayList<String>();

    // when
    var context = compaction.context(null, List.of(folded, kept), (instruction, transcript) -> {
      transcripts.add(transcript);
      return "{\"summary\":\"사진 2장 시험지를 봤다\",\"memories\":[]}";
    }, List::of, ignored -> {});

    // then: 요약 모델에는 「그 턴의 답은 첨부를 보고 쓴 것」 사실만, 남은 턴에는 사진이 그대로 붙는다
    assertThat(transcripts.getFirst()).contains("사진·첨부 2장", "그 턴의 답은 첨부를 실제로 보고 쓴 것")
        .doesNotContain("다시 붙였습니다", "recent_attachment_view");
    var last = context.exchanges().getLast();
    assertThat(last.images()).hasSize(1);
    assertThat(last.question()).contains("이 메시지에 그 사진을 다시 붙였습니다");
  }

  @Test
  void givenStoredImagesOfSeveralTurns_whenPicking_thenOnlyTheNewestThreeInSendingOrder() {
    // given: 턴 10에 2장, 턴 12에 2장
    var rows = List.of(new CodiRecentImages.Stored(10, 0, photo(1)), new CodiRecentImages.Stored(10, 1, photo(2)),
        new CodiRecentImages.Stored(12, 0, photo(3)), new CodiRecentImages.Stored(12, 1, photo(4)));

    // when
    var picked = CodiRecentImages.pick(rows, CodiRecentImages.KEEP);

    // then: 최근 3장(턴 12의 2장 + 턴 10의 마지막 1장), 턴 안에서는 보낸 순서
    assertThat(picked.keySet()).containsExactly(10L, 12L);
    assertThat(picked.get(10L)).extracting(CodiGradingPhotos.Photo::role).containsExactly("사진 2");
    assertThat(picked.get(12L)).extracting(CodiGradingPhotos.Photo::role).containsExactly("사진 3", "사진 4");
  }

  @Test
  void givenLongConversation_whenChoosingTurnsForPhotos_thenOnlyAttachedTurnsInTheLastTenTurns() {
    // given: 12턴 중 1·5·12턴에 사진
    var turns = new ArrayList<long[]>();
    for (long id = 1; id <= 12; id++) turns.add(new long[] {id, id == 1 || id == 5 || id == 12 ? 1 : 0});

    // when
    var window = CodiRecentImages.window(turns);

    // then: 1턴은 10턴 밖이라 빠진다
    assertThat(window).containsExactly(5L, 12L);
  }

  // ---- 2. 지난 턴 도구 결과(사실·시각) ----

  @Test
  void givenTurnWithToolSteps_whenWritingRecord_thenTimeStatusAndCardsAreStatedAsPastFacts() {
    // given
    var steps = List.of(new CodiToolActivity.Step(1, "학생 찾기", "done", "결과 1건을 확인했습니다."),
        new CodiToolActivity.Step(2, "출결 초안 준비", "failed", "도구가 오류를 돌려주었습니다."));

    // when
    String record = CodiTurnRecord.of(Instant.parse("2026-12-13T05:05:00Z"), steps, 1, true);

    // then
    assertThat(record).contains("〔서버 기록 · 12-13 14:05 턴 — 그때의 결과이며 지금 상태는 다시 확인해야 함〕",
        "학생 찾기(완료: 결과 1건을 확인했습니다.)", "출결 초안 준비(실패: 도구가 오류를 돌려주었습니다.)",
        "승인 카드 1건 대기", "휴대폰 카드 준비(실행은 사용자가 카드에서 누름, 눌렀는지는 이 기록에 없음)");
  }

  @Test
  void givenTurnWithoutTools_whenWritingRecord_thenSaysNoToolWasCalled() {
    // given / when
    String record = CodiTurnRecord.of(Instant.parse("2026-12-13T05:05:00Z"), List.of(), 0, false);

    // then: 「방금 다시 시도했지만」 같은 말이 도구 호출 없이 나왔음을 다음 턴이 알 수 있다
    assertThat(record).contains("F2R·Wiki 도구: 부르지 않음").doesNotContain("승인 카드", "휴대폰 카드");
  }

  @Test
  void givenModelEchoesTheRecordLine_whenSaving_thenEchoIsRemoved() {
    // given
    String reply = "출결을 기록할까요?\n\n〔서버 기록 · 12-13 14:05 턴 — 그때의 결과〕 F2R·Wiki 도구: 출결 초안 준비(완료)";

    // when / then: 기록 줄은 서버만 쓴다
    assertThat(CodiTurnRecord.withoutEcho(reply)).isEqualTo("출결을 기록할까요?");
    assertThat(CodiTurnRecord.withoutEcho("그대로")).isEqualTo("그대로");
  }

  @Test
  void givenF2rToolReturnsErrorObject_whenSummarizing_thenStepIsFailedNotDone() {
    // given: F2R 도구는 막힌 요청을 정상 결과 {"error":...}로 돌려준다
    var steps = new ArrayList<CodiToolActivity.Step>();
    var activity = new CodiToolActivity(ignored -> {}, steps::add);
    activity.start("f2r", "call-1", "f2r_attendance_mark");

    // when
    activity.result("call-1", false, CodiToolActivity.summarize("{\"error\":\"학생을 찾을 수 없습니다.\"}"));

    // then
    assertThat(activity.steps().getFirst().status()).isEqualTo("failed");
    assertThat(activity.steps().getFirst().summary()).isEqualTo(CodiToolActivity.ERROR_RESULT);
  }

  @Test
  void givenToolResultTexts_whenCheckingForError_thenOnlyTopLevelErrorCounts() {
    // given / when / then
    assertThat(CodiToolActivity.reportsError("{\"error\":\"invalid_request\"}")).isTrue();
    assertThat(CodiToolActivity.reportsError("{\"error\":null,\"rows\":[]}")).isFalse();
    assertThat(CodiToolActivity.reportsError("{\"rows\":[{\"error\":\"x\"}]}")).isFalse();
    assertThat(CodiToolActivity.reportsError("오류 없음")).isFalse();
    assertThat(CodiToolActivity.summarize("{\"drafts\":[{},{}]}")).isEqualTo("결과 2건을 확인했습니다.");
    assertThat(CodiToolActivity.summarize((String) null)).isEqualTo(CodiToolActivity.RECEIVED);
  }

  @Test
  void givenAccessibilityRefusalWithTime_whenBuildingDeviceLine_thenRefusalIsTimestampedAsPastFact() {
    // given: 08:44(KST)에 접근성 꺼짐으로 거절
    var helper = new PhoneTaskRunner.Snapshot(true, true, null, null, 0, null, Instant.parse("2026-12-12T23:44:00Z"));

    // when
    String line = CodiPhoneAction.readinessNote(true, helper);

    // then
    assertThat(line).contains("08:44 시도에서 휴대폰이 「코디 도우미」 접근성 꺼짐으로 거절했습니다",
        "그 뒤 사용자가 다시 켰는지는 다음 시도에서 확인됩니다");
  }

  // ---- 3. 위임 대신 직접 ----

  @Test
  void givenPhoneToolDescription_whenRead_thenF2rRecordsAreLookedUpWithF2rTools() {
    // given / when
    String description = CodiPhoneAction.DESCRIPTION;

    // then: 외부 비서는 F2R 기록을 볼 수 없다는 사실(승인 대기 초안 포함)
    assertThat(description).contains("F2R·코디 안의 기록(승인 대기 초안", "외부 비서가 볼 수 없으므로 그 조회는 F2R 도구로 합니다",
        "codi_pending_approvals");
  }

  // ---- 4. 지난 사진을 맞게 설명한 답을 거두지 않기(2차 실사용) ----

  @Test
  void givenPartlyResentPhotos_whenBuildingExchange_thenEarlierAnswerStandsAndRestMustBeResent() {
    // given: 4장 중 마지막 1장만 서버에 남아 다시 붙는다
    var item = new CodiCompaction.Item(1, "이 화면들 봐 줘", "빅스비 설정 화면입니다.", 4, List.of(photo(4)));

    // when
    var exchange = item.exchange();

    // then
    assertThat(exchange.images()).hasSize(1);
    assertThat(exchange.question()).contains("그 첨부를 실제로 보고 쓴 것", "마지막 1장은 이 메시지에 다시 붙였고",
        "나머지 3장은 이번 요청에 들어 있지 않습니다");
  }

  @Test
  void givenAttachmentFactForSummary_whenWriting_thenOnlyTheFactWithoutToolHint() {
    // given / when / then
    assertThat(CodiAgentConversation.withAttachmentFact("봐 줘", 0)).isEqualTo("봐 줘");
    assertThat(CodiAgentConversation.withAttachmentFact("봐 줘", 2))
        .isEqualTo("봐 줘\n(사진·첨부 2장 — 지난 턴에 보낸 것. 그 턴의 답은 첨부를 실제로 보고 쓴 것)");
    assertThat(CodiAgentConversation.withAttachmentFact("", 1)).startsWith("(사진·첨부 1장");
  }

  @Test
  void givenStoredRow_whenMappingForTool_thenNumberInTurnAndConversationAreKept() {
    // given: 다섯 장 보낸 턴의 마지막 사진(순서 4)만 남아 있다
    var row = new CodiRecentImages.Row(4, "image/jpeg", new byte[] {9}, Instant.parse("2026-12-13T05:05:00Z"), 5, false);

    // when
    var attachment = row.attachment();

    // then
    assertThat(attachment.photoNumber()).isEqualTo(5);
    assertThat(attachment.photosInTurn()).isEqualTo(5);
    assertThat(attachment.thisConversation()).isFalse();
    assertThat(attachment.mediaType()).isEqualTo("image/jpeg");
  }

  // ---- 5. 카드 승인·취소 결과를 다음 턴에 사실로 ----

  @Test
  void givenApprovedCard_whenWritingDecisionRecord_thenTitleStatusAndJobAreStated() {
    // given / when
    String record = CodiTurnRecord.decision(Instant.parse("2026-12-13T05:05:00Z"), true, "대기열 작업 취소\n12월 학습지",
        "cancelled", "job-1", 0);

    // then
    assertThat(record).contains("〔서버 기록 · 12-13 14:05 카드 결정〕", "「대기열 작업 취소 / 12월 학습지」를 승인함",
        "결과 상태: cancelled", "jobId: job-1").doesNotContain("\n대기열");
  }

  @Test
  void givenDiscardedCard_whenWritingDecisionRecord_thenNothingWasExecuted() {
    // given / when
    String record = CodiTurnRecord.decision(Instant.parse("2026-12-13T05:05:00Z"), false, "비서방에 글 올리기", null, null, 0);

    // then
    assertThat(record).contains("「비서방에 글 올리기」를 취소함 → 실행·기록하지 않음").doesNotContain("승인함");
  }

  @Test
  void givenDecisionReplyWithRecord_whenShowingOrSendingToModel_thenScreenHidesItAndModelGetsIt() {
    // given: 저장된 카드 결정 턴 글
    String record = CodiTurnRecord.decision(Instant.parse("2026-12-13T05:05:00Z"), true, "출결 초안", "completed", "j1", 1);
    String stored = "승인한 내용을 기록했습니다." + record;

    // when
    String screen = CodiTurnRecord.withoutEcho(stored);
    String forModel = CodiTurnRecord.recorded(stored);

    // then
    assertThat(screen).isEqualTo("승인한 내용을 기록했습니다.");
    assertThat(forModel).isEqualTo(record).contains("새 확인 카드 1건 대기");
    assertThat(CodiTurnRecord.recorded("그냥 글")).isEmpty();
  }

  @Test
  void givenPendingApprovalAlert_whenSummarizingForPrompt_thenCountSourceAndListToolAreStated() {
    // given
    var alerts = List.of(new CodiProactiveAlerts.Alert("APPROVAL", 90, "제가 만든 초안 2건이 승인을 기다리고 있어요.", "",
        List.of(), "APPROVAL"));

    // when
    String summary = CodiProactiveAlerts.summary(alerts);

    // then: 건수만 보고 목록을 말하지 않게 건수의 출처와 목록을 읽는 도구를 적는다
    assertThat(summary).contains("건수는 이 요청을 받은 때의 서버 집계입니다", "도구로 읽은 결과로 말합니다", "codi_pending_approvals");
  }
}
