package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkProgress;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.ServerTaskQueued;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.ServerTaskService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.ServerTaskUsage;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAgentModel;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.ObjectMapper;

/**
 * 서버 작업자: SERVER_TASK 하나를 모델·도구 반복으로 처리한다.
 *
 * <ul>
 *   <li>도구는 작업을 맡긴 연결(grant)의 권한으로, 코디 대화 턴과 같은 길({@link CodiAgentMcp#callForModel})로 부른다.
 *       그래서 쓰기·초안 도구는 실행되지 않고 승인 결정으로만 남는다. 확정 도구는 범위에서 빠진다({@link #FINALIZE}).</li>
 *   <li>끝나면 남은 승인 결정을 사용자의 코디 대화에 승인 카드로 하나씩 넣는다. 기록은 사용자가 승인한 뒤 서버가 한다.</li>
 *   <li>단계 수·시간·금액 상한이 있다. 넘으면 여기까지의 결과로 끝내거나 실패로 끝낸다. 단계마다 사용량을 쌓는다.</li>
 * </ul>
 */
@Service
public class ServerWorker {
  private static final Logger LOG = LoggerFactory.getLogger(ServerWorker.class);
  static final int RESULT_LIMIT = 20_000;
  /** 확정·되돌리기는 작업 설정과 관계없이 작업자가 부를 수 없다(승인은 사용자만). */
  static final Set<String> FINALIZE = Set.of("f2r_confirm", "f2r_undo");
  private static final String NAME = CodiWorkProgress.WORKER;

  private final ServerTaskService tasks;
  private final ServerTaskUsage usage;
  private final CodiAgentMcp mcp;
  private final McpGateway gateway;
  private final ObjectProvider<CodiAgentMcp.OwnerDraftInbox> inbox;
  private final ServerWorkerModel model;
  private final ServerTaskPlaybook playbook;
  private final ObjectMapper json;
  private final Executor executor;
  private final Clock clock;
  private final int maxSteps;
  private final Duration maxTime;
  private final BigDecimal maxCost;

  @Autowired
  public ServerWorker(ServerTaskService tasks, ServerTaskUsage usage, CodiAgentMcp mcp, McpGateway gateway,
      ObjectProvider<CodiAgentMcp.OwnerDraftInbox> inbox, ServerWorkerModel model, ServerTaskPlaybook playbook,
      ObjectMapper json, @Value("${server-worker.max-steps:12}") int maxSteps,
      @Value("${server-worker.max-minutes:10}") int maxMinutes,
      @Value("${server-worker.max-cost-krw:3000}") BigDecimal maxCost) {
    this(tasks, usage, mcp, gateway, inbox, model, playbook, json, Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "f2r-server-worker");
      t.setDaemon(true);
      return t;
    }), Clock.system(KstTime.ZONE), maxSteps, Duration.ofMinutes(maxMinutes), maxCost);
  }

  ServerWorker(ServerTaskService tasks, ServerTaskUsage usage, CodiAgentMcp mcp, McpGateway gateway,
      ObjectProvider<CodiAgentMcp.OwnerDraftInbox> inbox, ServerWorkerModel model, ServerTaskPlaybook playbook,
      ObjectMapper json, Executor executor,
      Clock clock, int maxSteps, Duration maxTime, BigDecimal maxCost) {
    this.tasks = tasks;
    this.usage = usage;
    this.mcp = mcp;
    this.gateway = gateway;
    this.inbox = inbox;
    this.model = model;
    this.playbook = playbook;
    this.json = json;
    this.executor = executor;
    this.clock = clock;
    this.maxSteps = maxSteps;
    this.maxTime = maxTime;
    this.maxCost = maxCost;
  }

  /** 맡긴 요청이 커밋되면 바로 시작한다(요청한 사람을 기다리게 하지 않는다). */
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void onQueued(ServerTaskQueued event) {
    executor.execute(() -> run(event.jobId()));
  }

  /** 서버 재시작 등으로 남은 대기 작업은 다시 시작하고, 시간 상한을 넘겨 멈춘 처리 중 작업은 실패로 끝낸다. */
  @Scheduled(fixedDelayString = "PT2M", initialDelayString = "PT1M")
  public void sweep() {
    LocalDateTime now = LocalDateTime.now(clock);
    for (String jobId : tasks.waiting(now.minusMinutes(2))) executor.execute(() -> run(jobId));
    for (String jobId : tasks.stalled(now.minus(maxTime).minusMinutes(5)))
      tasks.finish(jobId, false, "시간이 너무 걸려 멈췄어요. 다시 맡겨 주시면 처음부터 할게요.", 0);
  }

  /** 작업 하나를 처리한다. 다른 곳이 이미 가져갔으면 아무것도 하지 않는다. */
  void run(String jobId) {
    var claimed = tasks.claim(jobId);
    if (claimed.isEmpty()) return;
    var job = claimed.get();
    if (!model.available()) {
      tasks.finish(jobId, false, "지금은 이 일을 처리할 수 없어요. 잠시 뒤 다시 맡겨 주세요.", 0);
      return;
    }
    var owner = new AuthenticatedPrincipal(job.userId(), null, job.role(), null);
    try (var turn = mcp.open(owner, job.academyId(), job.grant())) {
      var identity = mcp.identity(turn);
      Set<String> wiki = new HashSet<>();
      var tools = tools(identity, job.type(), wiki);
      var turns = new ArrayList<CodiAgentModel.Turn>();
      turns.add(CodiAgentModel.Turn.text("user", playbook.brief(job)));
      Instant start = clock.instant();
      BigDecimal spent = BigDecimal.ZERO;
      String answer = "";
      for (int step = 1; step <= maxSteps; step++) {
        if (Duration.between(start, clock.instant()).compareTo(maxTime) > 0) {
          answer = "시간 한도에 닿아 여기까지 준비했어요.";
          break;
        }
        var reply = model.step(playbook.system(job.type()), tools, turns);
        usage.add(jobId, job.userId(), reply.tokens());
        spent = spent.add(usage.cost(reply.tokens()));
        turns.add(new CodiAgentModel.Turn("assistant", reply.parts()));
        var calls = reply.parts().stream().filter(p -> "tool_use".equals(p.type())).toList();
        String text = String.join("\n", reply.parts().stream().filter(p -> "text".equals(p.type()))
            .map(CodiAgentModel.Part::text).toList()).strip();
        if (calls.isEmpty()) {
          answer = text;
          break;
        }
        var results = new ArrayList<CodiAgentModel.Part>();
        for (var call : calls) results.add(execute(turn, identity, job.type(), wiki, call));
        turns.add(new CodiAgentModel.Turn("user", results));
        tasks.progress(jobId, "단계 " + step);
        if (spent.compareTo(maxCost) >= 0) {
          answer = "사용 한도에 닿아 여기까지 준비했어요.";
          break;
        }
      }
      var decisions = turn.decisions();
      deliver(owner, job.academyId(), decisions);
      tasks.finish(jobId, true, answer.isBlank() ? NAME + "이 준비를 마쳤어요." : answer, decisions.size());
      LOG.info("codi-metric server_task_done type={} approvals={}", job.type(), decisions.size());
    } catch (Exception e) {
      LOG.warn("server task failed type={} error={}", job.type(), e.getClass().getSimpleName());
      tasks.finish(jobId, false, "끝내지 못했어요. 다시 맡겨 주시면 처음부터 할게요.", 0);
    }
  }

  /** 이 작업 종류에 허용된 도구 정의(연결이 가진 도구 ∩ 범위). wiki에는 내신 Wiki 쪽 도구 이름을 담는다. */
  List<Map<String, Object>> tools(McpOAuth.Identity identity, String type, Set<String> wiki) {
    var out = new ArrayList<Map<String, Object>>();
    for (var definition : gateway.tools(identity)) {
      if (allowed(type, String.valueOf(definition.get("name")))) out.add(definition);
    }
    if ("WIKI".equals(type)) {
      try {
        for (var node : mcp.wikiTools(identity)) {
          String name = node.path("name").asText();
          if (!allowed(type, name)) continue;
          @SuppressWarnings("unchecked")
          Map<String, Object> definition = json.convertValue(node, Map.class);
          out.add(definition);
          wiki.add(name);
        }
      } catch (Exception e) {
        LOG.info("server task wiki tools unavailable: {}", e.getClass().getSimpleName());
      }
    }
    return out;
  }

  CodiAgentModel.Part execute(CodiAgentMcp.Turn turn, McpOAuth.Identity identity, String type, Set<String> wiki,
      CodiAgentModel.Part call) {
    if (!allowed(type, call.name()))
      return CodiAgentModel.Part.result(call.id(), "이 작업에서 쓸 수 없는 도구입니다.", true);
    try {
      var args = json.valueToTree(call.input());
      Object value = wiki.contains(call.name()) ? mcp.wikiCall(turn, identity, call.name(), args)
          : mcp.callForModel(turn, call.name(), args).value();
      String text = json.writeValueAsString(gateway.redact(json.valueToTree(value)));
      return CodiAgentModel.Part.result(call.id(), text.length() <= RESULT_LIMIT ? text : text.substring(0, RESULT_LIMIT), false);
    } catch (Exception e) {
      return CodiAgentModel.Part.result(call.id(), McpToolErrors.message(e), true);
    }
  }

  private void deliver(AuthenticatedPrincipal owner, long academy, List<CodiAgentMcp.Decision> decisions) {
    var target = inbox.getIfAvailable();
    if (target == null) return;
    for (var decision : decisions)
      target.store(owner, academy, List.of(decision), NAME + "에게 맡긴 일", NAME + "이 준비했어요. 확인하고 승인해 주세요. 승인 전에는 기록하지 않아요.");
  }

  boolean allowed(String type, String tool) {
    return tool != null && !FINALIZE.contains(tool) && playbook.allowed(type, tool);
  }
}
