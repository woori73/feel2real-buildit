package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CodiWorkLogTest {
  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  void givenFolderTurnsWithWorkAndChat_whenBuildingBlock_thenOnlyWorkTurnsNewestFirstWithPathAndUnfinishedMark() {
    // given: 오래된 것부터 — 잡담, 실패 뒤 다시 해서 된 휴대폰 작업, 누르지 않은 출결 카드
    var entries = List.of(
        new CodiWorkLog.Entry(Instant.parse("2026-12-14T00:00:00Z"), "안녕", List.of(), 0, false, null),
        new CodiWorkLog.Entry(Instant.parse("2026-12-14T01:00:00Z"), "휴대폰에서 어제 받은 파일 찾아 줘",
            List.of(new CodiToolActivity.Step(1, "휴대폰 도우미 조작", "failed", "결과를 받지 못했습니다."),
                new CodiToolActivity.Step(2, "휴대폰 도우미 조작", "done", "")), 0, false, null),
        new CodiWorkLog.Entry(Instant.parse("2026-12-14T02:00:00Z"), "김*수 왔어",
            List.of(new CodiToolActivity.Step(1, "학생 찾기", "done", "1건"), new CodiToolActivity.Step(2, "출결 초안 준비", "done", "")),
            1, false, null));

    // when
    String block = CodiWorkLog.block(entries);

    // then
    assertThat(block).startsWith(CodiWorkLog.HEADER).doesNotContain("안녕");
    var lines = block.substring(CodiWorkLog.HEADER.length()).strip().split("\n");
    assertThat(lines).hasSize(2);
    assertThat(lines[0]).contains("12-14 11:00", "「김*수 왔어」", "→ 학생 찾기(완료) → 출결 초안 준비(완료)", "승인 카드 1건 누르지 않음", "끝나지 않음");
    assertThat(lines[1]).contains("12-14 10:00", "휴대폰 도우미 조작(실패) → 휴대폰 도우미 조작(완료)").doesNotContain("끝나지 않음");
  }

  @Test
  void givenManyWorkTurnsAndLongRequest_whenBuildingBlock_thenCappedAndClipped() {
    // given
    var entries = new ArrayList<CodiWorkLog.Entry>();
    for (int i = 0; i < 20; i++)
      entries.add(new CodiWorkLog.Entry(Instant.parse("2026-12-14T00:00:00Z").plusSeconds(60L * i), "가".repeat(100),
          List.of(new CodiToolActivity.Step(1, "반과 수업 확인", "done", "")), 0, false, null));

    // when
    String block = CodiWorkLog.block(entries);

    // then
    assertThat(block.strip().split("\n")).hasSize(1 + CodiWorkLog.RECENT);
    assertThat(block).contains("가".repeat(CodiWorkLog.REQUEST_CHARS) + "…").doesNotContain("가".repeat(CodiWorkLog.REQUEST_CHARS + 1));
    assertThat(CodiWorkLog.block(List.of())).isEmpty();
  }

  @Test
  void givenDecisionRecord_whenReadingFact_thenTextAfterMarkOnly() {
    // given
    String recorded = CodiTurnRecord.decision(Instant.parse("2026-12-14T02:00:00Z"), true, "김*수 · 등원", "completed", "j1", 0);

    // when
    String fact = CodiWorkLog.decisionFact(recorded);

    // then
    assertThat(fact).startsWith("사용자가 승인 카드").contains("서버가 실행함", "completed").doesNotContain(CodiTurnRecord.MARK);
    assertThat(CodiWorkLog.decisionFact("")).isNull();
  }

  @Test
  void givenCompletedConfirmReceipts_whenLearning_thenKindBecomesPlainProcedureWithoutCardContents() {
    // given
    var attendance = json.createObjectNode().put("status", "completed").put("kind", "ATTENDANCE").put("jobId", "j1");
    var tuition = json.createObjectNode().put("status", "completed").put("kind", "TUITION_BILL_MONTH");
    var pending = json.createObjectNode().put("status", "review_required").put("kind", "ATTENDANCE");
    var unknown = json.createObjectNode().put("status", "completed").put("kind", "SOMETHING_NEW");

    // when
    var learned = CodiWorkLog.approved("f2r_confirm", attendance);

    // then
    assertThat(learned.subject()).isEqualTo("할 줄 아는 것 · 출결 기록");
    assertThat(learned.note()).contains("승인 카드").doesNotContain("j1", "f2r_");
    assertThat(CodiWorkLog.approved("f2r_confirm", tuition).subject()).endsWith("수강료 청구·납부 기록");
    assertThat(CodiWorkLog.approved("f2r_confirm", pending)).isNull();
    assertThat(CodiWorkLog.approved("f2r_confirm", unknown)).isNull();
  }

  @Test
  void givenOtherApprovedCards_whenLearning_thenRoomPostAndPhoneAreKeptAndFailuresAreNot() {
    // given
    var ok = json.createObjectNode().put("message", "올렸어요");
    var phoneDone = json.createObjectNode().put("status", "DONE");
    var phoneFailed = json.createObjectNode().put("status", "FAILED");

    // when / then
    assertThat(CodiWorkLog.approved("assistant_room_post", ok).subject()).isEqualTo("할 줄 아는 것 · 비서방 글 올리기");
    assertThat(CodiWorkLog.approved(CodiAgentMcp.PHONE_APPROVE, phoneDone).subject()).isEqualTo("할 줄 아는 것 · 휴대폰 조작");
    assertThat(CodiWorkLog.approved(CodiAgentMcp.PHONE_APPROVE, phoneFailed)).isNull();
    assertThat(CodiWorkLog.approved("assistant_room_post", json.createObjectNode().put("error", "x"))).isNull();
    assertThat(CodiWorkLog.approved(CodiMemories.TOOL, ok)).isNull();
  }

  @Test
  void givenPhoneScreen_whenLearning_thenOnlyAppNameIsKeptAndScreenTextIsDropped() {
    // given: 작업이 마지막으로 본 화면(화면 위쪽 글에는 사람 이름이 있을 수 있다)
    String screen = "앱 「내 파일」(com.sec.android.app.myfiles), 화면 위쪽 글 「김민수 성적표.pdf」";

    // when
    var learned = CodiWorkLog.phone(screen);

    // then
    assertThat(learned.subject()).isEqualTo("할 줄 아는 것 · 휴대폰 「내 파일」 앱");
    assertThat(learned.subject() + learned.note()).doesNotContain("김민수", "성적표", "com.sec");
    assertThat(CodiWorkLog.phone(null).subject()).isEqualTo("할 줄 아는 것 · 휴대폰 조작");
    assertThat(CodiWorkLog.phone("앱 「코디」(f2r.codi)").subject()).isEqualTo("할 줄 아는 것 · 휴대폰 조작");
    assertThat(CodiWorkLog.knowHow(learned.subject())).isTrue();
    assertThat(CodiWorkLog.knowHow("호칭")).isFalse();
  }

  @Test
  void givenLearnedNotes_whenValidatedAsMemory_thenTheyPassPrivacyChecks() {
    // given
    var notes = List.of(CodiWorkLog.phone("앱 「내 파일」(x)"), CodiWorkLog.recorded("ATTENDANCE"),
        CodiWorkLog.approved("assistant_task_assign", json.createObjectNode()));

    // when / then: 기억 카드 검사(번호·민감 낱말)에 걸리지 않는다
    for (var skill : notes)
      assertThat(CodiMemories.validate(new CodiMemories.Draft(CodiMemories.Category.OWNER, skill.subject(), skill.note())).subject())
          .isEqualTo(skill.subject());
  }
}
