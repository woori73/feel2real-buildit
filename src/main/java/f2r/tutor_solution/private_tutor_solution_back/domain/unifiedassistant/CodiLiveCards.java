package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantTask;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantTaskBoard;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkProgress;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * 맡긴 일 카드: 작업 상태(CodiWorkProgress)와 비서방 맡긴 일(AssistantTaskBoard)을 화면 알림 카드로 바꾼다.
 * 카드는 결과와 단추만 보이고, 금액·작업 번호는 펼침 줄(more)에 둔다.
 */
@Service
class CodiLiveCards {
  static final int MAX = 3;
  static final String WORK = "WORK";
  static final String TASK = "ATASK";

  private final ObjectProvider<CodiWorkProgress> progress;
  private final ObjectProvider<AssistantTaskBoard> board;

  CodiLiveCards(ObjectProvider<CodiWorkProgress> progress, ObjectProvider<AssistantTaskBoard> board) {
    this.progress = progress;
    this.board = board;
  }

  List<CodiProactiveAlerts.Alert> read(AuthenticatedPrincipal p) {
    var out = new ArrayList<CodiProactiveAlerts.Alert>();
    var work = progress.getIfAvailable();
    if (work != null) safe(() -> work.cards(p).forEach(c -> out.add(work(c))));
    var tasks = board.getIfAvailable();
    if (tasks != null && p.role() != null && List.of("TUTOR", "ADMIN").contains(p.role()))
      safe(() -> tasks.cards(p).forEach(c -> out.add(task(c))));
    return out.stream().limit(MAX).toList();
  }

  static CodiProactiveAlerts.Alert work(CodiWorkProgress.Card c) {
    var actions = new ArrayList<CodiProactiveAlerts.Action>();
    boolean done = "DONE".equals(c.phase());
    if (done) {
      for (var d : c.downloads()) actions.add(new CodiProactiveAlerts.Action("OPEN", d.get("label"), d.get("url")));
      if (c.approvals() > 0) actions.add(CodiProactiveAlerts.Action.ask("승인할 것 보기", "승인 기다리는 초안 보여 줘"));
    }
    if (c.needsConnection()) actions.add(new CodiProactiveAlerts.Action("OPEN", "연결", "/mcp/connections"));
    if (done || "FAILED".equals(c.phase())) actions.add(CodiProactiveAlerts.Action.hide("확인했어요", "ITEM"));
    String key = (done || "FAILED".equals(c.phase()) ? WORK + "_DONE:" : WORK + ":") + c.jobId();
    int priority = done || c.needsConnection() ? 95 : 85;
    return new CodiProactiveAlerts.Alert(WORK, priority, c.title(), c.detail(), List.copyOf(actions), key, c.more());
  }

  static CodiProactiveAlerts.Alert task(AssistantTaskBoard.Card c) {
    var t = c.task();
    var actions = new ArrayList<CodiProactiveAlerts.Action>();
    String title;
    String detail;
    if ("DONE".equals(c.kind())) {
      title = "맡긴 일 끝났어요 · 자료 수집 완료";
      detail = t.resultPreview() == null ? "" : t.resultPreview();
      String mark = AssistantTaskBoard.MARK + t.code();
      if (AssistantTask.Output.LEDGER_FILE.name().equals(t.expectedOutput()))
        actions.add(CodiProactiveAlerts.Action.ask("장부에 넣기", mark + " 결과로 받은 장부 파일을 장부에 넣을 준비해 줘"));
      actions.add(CodiProactiveAlerts.Action.ask("결과 정리해 줘", mark + " 결과를 정리해 줘"));
    } else {
      title = "맡긴 일 답이 아직 없어요.";
      detail = "다시 부탁하거나 조금 더 기다릴 수 있어요.";
      actions.add(CodiProactiveAlerts.Action.ask("다시 부탁하기", AssistantTaskBoard.MARK + t.code() + " 다시 부탁해 줘"));
    }
    actions.add(CodiProactiveAlerts.Action.hide("확인했어요", "ITEM"));
    String key = ("DONE".equals(c.kind()) ? TASK + ":" : TASK + "_LATE:") + t.taskId();
    return new CodiProactiveAlerts.Alert(TASK, "DONE".equals(c.kind()) ? 90 : 70, title, detail, List.copyOf(actions),
        key, List.of("작업 " + AssistantTaskBoard.MARK + t.code()));
  }

  private static void safe(Runnable r) {
    try {
      r.run();
    } catch (RuntimeException ignored) {
      // 상태 카드를 못 읽어도 다른 알림은 보인다.
    }
  }
}
