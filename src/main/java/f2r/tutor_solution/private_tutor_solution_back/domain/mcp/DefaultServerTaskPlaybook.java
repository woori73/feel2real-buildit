package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.ServerTaskService;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 기본 서버 작업 설정. */
@Component
class DefaultServerTaskPlaybook implements ServerTaskPlaybook {
  static final Map<String, String> KEYS = Map.of("LEDGER", "ledger_worker", "WIKI", "wiki_worker");
  private static final Set<String> READ = Set.of(McpInbox.LIST, McpAssistantRoomTools.LIST, McpAssistantRoomTools.READ,
      McpAssistantTaskTools.STATUS);
  static final Map<String, Set<String>> TOOLS = Map.of(
      "LEDGER", union(READ, Set.of("f2r_ledger_summary", "f2r_ledger_questions", "f2r_ledger_answer",
          "f2r_ledger_rule_change", "f2r_ledger_file_prepare")),
      "WIKI", union(READ, Set.of("list_exam_contexts", "get_final_context", "get_jikbo_context", "get_material_pages",
          "save_final", "save_jikbo", "save_hit_report", "save_generated_test", "save_generated_questions", "register_weekly_exam_draft")));

  private final WorkerInstructions instructions;

  DefaultServerTaskPlaybook(WorkerInstructions instructions) {
    this.instructions = instructions;
  }

  @Override
  public String system(String type) {
    return instructions.get(KEYS.getOrDefault(type, "production_worker"));
  }

  @Override
  public String brief(ServerTaskService.Claimed job) {
    return "할 일: " + job.title() + "\n지시: " + job.instructions()
        + (job.source() == null || job.source().isBlank() ? "" : "\n자료 위치: " + job.source());
  }

  @Override
  public boolean allowed(String type, String tool) {
    return tool != null && TOOLS.getOrDefault(type, Set.of()).contains(tool);
  }

  private static Set<String> union(Set<String> a, Set<String> b) {
    var out = new HashSet<>(a);
    out.addAll(b);
    return Set.copyOf(out);
  }
}
