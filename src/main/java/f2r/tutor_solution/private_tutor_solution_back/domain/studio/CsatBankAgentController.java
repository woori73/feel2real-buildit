package f2r.tutor_solution.private_tutor_solution_back.domain.studio;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.problemgenerator.service.WikiIdentitySigner;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
  static final String WIKI = "http://127.0.0.1:8000";
  private static final Duration TIMEOUT = Duration.ofSeconds(120);

  private final StudioAgentController agent;
  private final WikiIdentitySigner signer;
  private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  public CsatBankAgentController(StudioAgentController agent, WikiIdentitySigner signer) {
    this.agent = agent;
    this.signer = signer;
  }

  @PostMapping("/api/studio-agent/csat-bank/items")
  public ResponseEntity<byte[]> items(HttpServletRequest http) throws Exception {
    var p = agent.authenticate(http);
    return send(build("POST", "/api/csat/bank/items", MediaType.APPLICATION_JSON_VALUE, http.getInputStream().readAllBytes(), p));
  }

  @PutMapping("/api/studio-agent/csat-bank/audio")
  public ResponseEntity<byte[]> audio(HttpServletRequest http, @RequestParam("bank_key") String bankKey) throws Exception {
    var p = agent.authenticate(http);
    String contentType = http.getContentType();
    if (contentType == null || !contentType.startsWith("multipart/form-data"))
      throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "multipart mp3가 필요합니다.");
    String path = "/api/csat/bank/audio?bank_key=" + URLEncoder.encode(bankKey, StandardCharsets.UTF_8);
    return send(build("PUT", path, contentType, http.getInputStream().readAllBytes(), p));
  }

  /** Wiki로 보낼 요청: 정해진 경로 + 운영 계정 신원 서명. */
  HttpRequest build(String method, String path, String contentType, byte[] body, AuthenticatedPrincipal p) {
    var builder =
        HttpRequest.newBuilder(URI.create(WIKI + path))
            .timeout(TIMEOUT)
            .header(HttpHeaders.CONTENT_TYPE, contentType)
            .method(method, HttpRequest.BodyPublishers.ofByteArray(body));
    signer.sign(builder, p);
    return builder.build();
  }

  private ResponseEntity<byte[]> send(HttpRequest request) throws Exception {
    HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
    var out = ResponseEntity.status(response.statusCode());
    response.headers().firstValue("content-type").ifPresent(v -> out.header(HttpHeaders.CONTENT_TYPE, v));
    return out.body(response.body());
  }

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<Map<String, Object>> failed(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode())
        .body(Map.<String, Object>of("message", Objects.requireNonNullElse(e.getReason(), "요청을 처리할 수 없습니다.")));
  }
}
