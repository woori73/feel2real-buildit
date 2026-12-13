package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStatementFiles;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 코디 턴에 받은 비서방 거래내역 파일을 장부 파일 도구(f2r_ledger_file_prepare)의 보관함에 맡긴다. 출처는 「비서방 #글 · 비서」. */
@Component
@RequiredArgsConstructor
class CodiStatementFileHandoff implements CodiAgentMcp.StatementFileHandoff {
  private final CoordStatementFiles files;

  @Override
  public String stage(long owner, String requestId, String extension, byte[] bytes, String origin) {
    return files.stage(owner, requestId, extension, bytes, origin).fileId();
  }
}
