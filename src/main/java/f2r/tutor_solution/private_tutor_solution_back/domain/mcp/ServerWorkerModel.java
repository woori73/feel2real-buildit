package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.ServerTaskUsage;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAgentModel;
import java.util.List;
import java.util.Map;

/** 서버 작업자의 모델 한 단계. 시험에서는 가짜로 바꿔 끼운다. */
interface ServerWorkerModel {
  boolean available();

  /** tools: MCP 도구 정의(name·description·inputSchema). 돌려주는 parts는 글(text)과 도구 호출(tool_use). */
  Step step(String system, List<Map<String, Object>> tools, List<CodiAgentModel.Turn> turns);

  record Step(List<CodiAgentModel.Part> parts, ServerTaskUsage.Tokens tokens) {}
}
