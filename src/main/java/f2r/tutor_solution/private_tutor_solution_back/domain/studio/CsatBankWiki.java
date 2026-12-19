package f2r.tutor_solution.private_tutor_solution_back.domain.studio;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.problemgenerator.service.WikiIdentitySigner;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * 수능영어 Wiki ⑥ 유형별 문제은행의 두 쓰기 경로(문항 넣기·key로 mp3 넣기)만 부르는 전달기.
 *
 * <p>제작소 작업 열쇠 경로({@link CsatBankAgentController})와 MCP 업로드 표 경로가 함께 쓴다. 부른 사람의 신원을
 * 서명해 넘기고, 쓰기 권한(원장 작업 공간)은 Wiki가 판단한다. 다른 Wiki 경로·지우기는 열지 않는다.
 */
@Component
public class CsatBankWiki {
  static final String WIKI = "http://127.0.0.1:8000";
  private static final Duration TIMEOUT = Duration.ofSeconds(120);

  private final WikiIdentitySigner signer;
  private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  public CsatBankWiki(WikiIdentitySigner signer) {
    this.signer = signer;
  }

  /** 문항 JSON({"items":[...]})을 넣는다. */
  public ResponseEntity<byte[]> items(byte[] json, AuthenticatedPrincipal p) throws Exception {
    return send(build("POST", "/api/csat/bank/items", MediaType.APPLICATION_JSON_VALUE, json, p));
  }

  /** multipart mp3 한 개를 문항 key에 넣는다. */
  public ResponseEntity<byte[]> audio(String bankKey, String contentType, byte[] body, AuthenticatedPrincipal p)
      throws Exception {
    if (contentType == null || !contentType.startsWith("multipart/form-data"))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "multipart mp3가 필요합니다.");
    if (bankKey == null || bankKey.isBlank())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "bank_key가 필요합니다.");
    String path = "/api/csat/bank/audio?bank_key=" + URLEncoder.encode(bankKey, StandardCharsets.UTF_8);
    return send(build("PUT", path, contentType, body, p));
  }

  /** Wiki로 보낼 요청: 정해진 경로 + 부른 사람 신원 서명. */
  HttpRequest build(String method, String path, String contentType, byte[] body, AuthenticatedPrincipal p) {
    var builder =
        HttpRequest.newBuilder(URI.create(WIKI + path))
            .timeout(TIMEOUT)
            .header(HttpHeaders.CONTENT_TYPE, contentType)
            .method(method, HttpRequest.BodyPublishers.ofByteArray(body));
    signer.sign(builder, p);
    return builder.build();
  }

  ResponseEntity<byte[]> send(HttpRequest request) throws Exception {
    HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
    var out = ResponseEntity.status(response.statusCode());
    response.headers().firstValue("content-type").ifPresent(v -> out.header(HttpHeaders.CONTENT_TYPE, v));
    return out.body(response.body());
  }
}
