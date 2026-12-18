package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/** 받아쓰기 엔진의 HTTP 한 번. 단위 테스트에서 바꿔 끼운다. */
interface SttHttp {
  record Reply(int status, String body) {}

  Reply post(URI uri, Map<String, String> headers, byte[] body) throws IOException, InterruptedException;

  /** 실제 호출. 녹음 60초 시험이라 한 번에 90초까지 기다린다. */
  static SttHttp java() {
    HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    return (uri, headers, body) -> {
      HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(90))
          .POST(HttpRequest.BodyPublishers.ofByteArray(body));
      headers.forEach(request::header);
      HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      return new Reply(response.statusCode(), response.body());
    };
  }
}
