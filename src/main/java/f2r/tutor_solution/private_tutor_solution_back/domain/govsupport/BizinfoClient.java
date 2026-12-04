package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 기업마당 공고 API를 한 번 부른다. 인증키(crtfcKey)는 로그·예외 메시지에 남기지 않는다.
 * 해외 클라우드에서는 접속이 끊기므로 실제 호출은 서울 리전 운영 서버에서만 확인한다.
 */
@Component
@Slf4j
public class BizinfoClient {

  static final String API_URL = "https://www.bizinfo.go.kr/uss/rss/bizinfoApi.do";
  static final int SEARCH_COUNT = 100;

  private final String apiUrl;
  private final HttpClient http = HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(10))
      .followRedirects(HttpClient.Redirect.NORMAL)
      .build();

  public BizinfoClient() {
    this(API_URL);
  }

  BizinfoClient(String apiUrl) {
    this.apiUrl = apiUrl;
  }

  /** 최근 등록순 100건을 JSON 문자열로 받는다. 실패하면 키가 가려진 메시지의 FetchException. */
  public String fetchLatest(String apiKey) {
    String url = apiUrl + "?crtfcKey=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8)
        + "&dataType=json&searchCnt=" + SEARCH_COUNT;
    String safeUrl = mask(url);
    log.info("기업마당 공고 요청: {}", safeUrl);
    try {
      HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create(url))
              .timeout(Duration.ofSeconds(30))
              .header("Accept", "application/json")
              .GET().build(),
          HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (response.statusCode() >= 400) {
        throw new FetchException("HTTP " + response.statusCode() + " " + safeUrl);
      }
      return response.body();
    } catch (IOException e) {
      // 하위 예외 메시지에 주소가 들어갈 수 있어 클래스 이름만 남긴다.
      throw new FetchException("연결 실패(" + e.getClass().getSimpleName() + ") " + safeUrl);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new FetchException("중단됨 " + safeUrl);
    }
  }

  /** 요청 주소의 crtfcKey 값을 가린다. */
  static String mask(String url) {
    return url == null ? null : url.replaceAll("(?i)(crtfcKey=)[^&]*", "$1****");
  }

  public static class FetchException extends RuntimeException {
    public FetchException(String message) {
      super(message);
    }
  }
}
