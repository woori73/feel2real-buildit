package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.ServerTaskService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.ServerTaskUsage;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAgentModel;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.json.JsonMapper;

class ServerWorkerTest {
  static final String JOB = "job-1";
  final ServerTaskService tasks = mock();
  final ServerTaskUsage usage = mock();
  final CodiAgentMcp mcp = mock();
  final McpGateway gateway = mock();
  @SuppressWarnings("unchecked")
  final ObjectProvider<CodiAgentMcp.OwnerDraftInbox> inboxes = mock();
  final CodiAgentMcp.OwnerDraftInbox inbox = mock();
  final CodiAgentMcp.Turn turn = mock();
  final FakeModel model = new FakeModel();
  final ServerTaskPlaybook playbook = new DefaultServerTaskPlaybook(new WorkerInstructions(key -> null));
  final JsonMapper json = JsonMapper.builder().build();
  ServerWorker worker;

  @BeforeEach
  void givenClaimedLedgerTask() throws Exception {
    worker = new ServerWorker(tasks, usage, mcp, gateway, inboxes, model, playbook, json, Runnable::run,
        Clock.fixed(Instant.parse("2026-12-12T01:00:00Z"), ZoneOffset.UTC), 3, Duration.ofMinutes(10),
        BigDecimal.valueOf(3000));
    when(tasks.claim(JOB)).thenReturn(Optional.of(new ServerTaskService.Claimed(JOB, 7L, "TUTOR", 3L, "grant-1",
        "LEDGER", "장부 정리", "11월 카드 내역 분개해 줘", "")));
    when(mcp.open(any(), eq(3L), eq("grant-1"))).thenReturn(turn);
    when(gateway.tools(any())).thenReturn(List.of(
        Map.of("name", "f2r_ledger_answer"), Map.of("name", "f2r_confirm"), Map.of("name", "f2r_student_change")));
    when(gateway.redact(any())).thenAnswer(call -> call.getArgument(0));
    when(usage.cost(any())).thenReturn(BigDecimal.ONE);
    when(inboxes.getIfAvailable()).thenReturn(inbox);
  }

  @Test
  void givenModelOff_whenRun_thenFailsWithoutCallingTools() {
    // given
    model.on = false;

    // when
    worker.run(JOB);

    // then
    verify(tasks).finish(eq(JOB), eq(false), anyString(), eq(0));
    verifyNoInteractions(mcp);
  }

  @Test
  void givenWriteToolCall_whenRun_thenOnlyProposalAndApprovalCardInCodi() throws Exception {
    // given
    var decision = new CodiAgentMcp.Decision("d1", "grant-1", "f2r_ledger_answer", json.readTree("{}"), "분개 1건");
    when(mcp.callForModel(eq(turn), eq("f2r_ledger_answer"), any()))
        .thenReturn(new CodiAgentMcp.ToolReply(Map.of("status", "AWAITING_OWNER_BUTTON"), false));
    when(turn.decisions()).thenReturn(List.of(decision));
    model.replies.add(List.of(CodiAgentModel.Part.call("c1", "f2r_ledger_answer", Map.of("questionId", 1))));
    model.replies.add(List.of(CodiAgentModel.Part.text("분개 1건 준비했어요.")));

    // when
    worker.run(JOB);

    // then
    verify(inbox).store(any(), eq(3L), eq(List.of(decision)), contains("세븐"), contains("승인"));
    verify(tasks).finish(JOB, true, "분개 1건 준비했어요.", 1);
    verify(usage, times(2)).add(eq(JOB), eq(7L), any());
  }

  @Test
  void givenFinalizeOrOutOfScopeTool_whenRun_thenNotExecutedAndHiddenFromModel() throws Exception {
    // given
    when(turn.decisions()).thenReturn(List.of());
    model.replies.add(List.of(CodiAgentModel.Part.call("c1", "f2r_confirm", Map.of("jobId", "x")),
        CodiAgentModel.Part.call("c2", "f2r_student_change", Map.of())));
    model.replies.add(List.of(CodiAgentModel.Part.text("끝")));

    // when
    worker.run(JOB);

    // then
    verify(mcp, never()).callForModel(any(), anyString(), any());
    assertThat(model.seenTools).containsExactly("f2r_ledger_answer");
    var results = model.lastTurns.get(2).parts();
    assertThat(results).allSatisfy(p -> assertThat(p.error()).isTrue());
  }

  @Test
  void givenModelKeepsCallingTools_whenStepCapReached_thenStopsAndFinishes() throws Exception {
    // given
    when(turn.decisions()).thenReturn(List.of());
    when(mcp.callForModel(eq(turn), anyString(), any())).thenReturn(new CodiAgentMcp.ToolReply(Map.of(), false));
    for (int i = 0; i < 5; i++)
      model.replies.add(List.of(CodiAgentModel.Part.call("c" + i, "f2r_ledger_answer", Map.of())));

    // when
    worker.run(JOB);

    // then
    assertThat(model.calls).isEqualTo(3);
    verify(tasks).finish(eq(JOB), eq(true), anyString(), anyInt());
  }

  @Test
  void givenToolThrows_whenRun_thenErrorReturnedToModelAndTaskStillFinishes() throws Exception {
    // given
    when(turn.decisions()).thenReturn(List.of());
    when(mcp.callForModel(eq(turn), anyString(), any())).thenThrow(new IllegalArgumentException("질문 번호를 확인해 주세요."));
    model.replies.add(List.of(CodiAgentModel.Part.call("c1", "f2r_ledger_answer", Map.of())));
    model.replies.add(List.of(CodiAgentModel.Part.text("확인 필요")));

    // when
    worker.run(JOB);

    // then
    assertThat(model.lastTurns.get(2).parts().getFirst().text()).contains("질문 번호");
    verify(tasks).finish(JOB, true, "확인 필요", 0);
    verify(tasks, never()).finish(eq(JOB), eq(false), anyString(), anyInt());
    verify(inbox, never()).store(any(), anyLong(), any(), anyString(), anyString());
  }

  static final class FakeModel implements ServerWorkerModel {
    boolean on = true;
    int calls;
    final Deque<List<CodiAgentModel.Part>> replies = new ArrayDeque<>();
    List<String> seenTools = List.of();
    List<CodiAgentModel.Turn> lastTurns = List.of();

    @Override
    public boolean available() {
      return on;
    }

    @Override
    public Step step(String system, List<Map<String, Object>> tools, List<CodiAgentModel.Turn> turns) {
      calls++;
      seenTools = tools.stream().map(t -> String.valueOf(t.get("name"))).toList();
      lastTurns = List.copyOf(turns);
      var parts = replies.isEmpty() ? List.of(CodiAgentModel.Part.text("끝")) : replies.poll();
      return new Step(parts, new ServerTaskUsage.Tokens(10, 5, 0, 0));
    }
  }
}
