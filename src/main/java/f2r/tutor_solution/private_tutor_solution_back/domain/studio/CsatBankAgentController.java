package f2r.tutor_solution.private_tutor_solution_back.domain.studio;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 브라우저 없는 AI 작업 세션이 수능영어 Wiki ⑥ 유형별 문제은행에 정리한 문항·듣기 mp3를 넣는 경로(원장 지시 2026-12-19
 * 「자네가 모두 자료를 넣어주기」).
 *
 * <p>제작소 작업 열쇠({@code STUDIO_AGENT_TOKEN}, 운영 계정 modu로 처리)로 두 가지만 연다 — 문항 넣기({@code POST
 * /api/csat/bank/items})와 key로 mp3 넣기({@code PUT /api/csat/bank/audio}). Wiki는 원장 작업 공간 계정만 받으므로
 * 다른 작업 공간·다른 Wiki 기능에는 닿지 않는다. 지우기·다른 경로는 열지 않는다.
 */
@RestController
public class CsatBankAgentController {
  private final StudioAgentController agent;
  private final CsatBankWiki wiki;

  public CsatBankAgentController(StudioAgentController agent, CsatBankWiki wiki) {
    this.agent = agent;
    this.wiki = wiki;
  }

  @PostMapping("/api/studio-agent/csat-bank/items")
  public ResponseEntity<byte[]> items(HttpServletRequest http) throws Exception {
    var p = agent.authenticate(http);
    return wiki.items(http.getInputStream().readAllBytes(), p);
  }

  @PutMapping("/api/studio-agent/csat-bank/audio")
  public ResponseEntity<byte[]> audio(HttpServletRequest http, @RequestParam("bank_key") String bankKey) throws Exception {
    var p = agent.authenticate(http);
    return wiki.audio(bankKey, http.getContentType(), http.getInputStream().readAllBytes(), p);
  }

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<Map<String, Object>> failed(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode())
        .body(Map.<String, Object>of("message", Objects.requireNonNullElse(e.getReason(), "요청을 처리할 수 없습니다.")));
  }
}
