package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/**
 * 자동 수집 첫 단계: F2R 서버에서 기관 공식 첫 화면이 열리는지 한 번 확인한다(로그인·입력·내려받기 없음).
 * 주소는 {@link EasySiteCollectionCatalog}에 적힌 공식 주소만 쓰고, 요청자가 주소를 줄 수 없다.
 * 화면 글은 돌려주지 않고 제목과 로그인 칸 구조(칸 이름·종류)만 돌려준다. 막혀 있으면 우회하지 않고 그대로 알린다.
 */
final class EasySiteReachability {

  private static final int MAX_BYTES = 1024 * 1024;
  private static final int MAX_ITEMS = 40;
  static final int SOURCE_CHUNK = 20_000;

  record Page(int status, String finalUrl, String html) {}

  interface Fetcher {
    Page get(String url) throws IOException, InterruptedException;
  }

  private final Fetcher fetcher;

  EasySiteReachability() {
    this(EasySiteReachability::httpGet);
  }

  EasySiteReachability(Fetcher fetcher) {
    this.fetcher = fetcher;
  }

  Map<String, Object> check(String siteCode) {
    var site = EasySiteCollectionCatalog.sites().stream().filter(s -> s.code().equals(siteCode)).findFirst()
        .orElseThrow(() -> new IllegalArgumentException("목록에 없는 사이트입니다."));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("code", site.code());
    out.put("url", site.url());
    try {
      Page page = fetcher.get(site.url());
      out.put("reachable", page.status() >= 200 && page.status() < 300);
      out.put("status", page.status());
      out.put("finalUrl", page.finalUrl().replaceAll("[?#;].*", ""));
      Document doc = Jsoup.parse(page.html());
      out.put("title", doc.title());
      out.put("forms", doc.select("form").stream().limit(MAX_ITEMS).map(f -> Map.of(
          "action", f.attr("action").replaceAll("[?#;].*", ""),
          "method", f.attr("method"),
          "fields", f.select("input[name],select[name]").stream().limit(MAX_ITEMS)
              .map(i -> i.attr("name") + ":" + (i.attr("type").isEmpty() ? i.tagName() : i.attr("type"))).toList())).toList());
      out.put("scripts", doc.select("script[src]").stream().limit(MAX_ITEMS)
          .map(s -> s.attr("src").replaceAll("[?#;].*", "")).toList());
    } catch (IOException e) {
      out.put("reachable", false);
      out.put("error", e.getClass().getSimpleName());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      out.put("reachable", false);
      out.put("error", "InterruptedException");
    }
    return out;
  }


  /**
   * 여신금융협회의 로그인 전 공개 화면·스크립트 원문 한 토막(자동 로그인 방식을 확인하는 데만 쓴다).
   * 쿠키를 보내지 않고, 같은 호스트의 단순 경로만 받는다.
   */
  Map<String, Object> source(String siteCode, String path, int offset) {
    if (!"CREFIA_CARDSALES".equals(siteCode)) throw new IllegalArgumentException("여신금융협회 공개 화면만 읽습니다.");
    if (path == null || !path.matches("/[A-Za-z0-9/_.-]{0,150}") || path.contains("..") || path.startsWith("//")) {
      throw new IllegalArgumentException("경로는 /signin 처럼 적어 주세요.");
    }
    if (offset < 0) throw new IllegalArgumentException("offset은 0 이상입니다.");
    var site = EasySiteCollectionCatalog.find(siteCode).orElseThrow();
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("path", path);
    try {
      Page page = fetcher.get(URI.create(site.url()).resolve(path).toString());
      String text = page.html();
      int from = Math.min(offset, text.length()), to = Math.min(from + SOURCE_CHUNK, text.length());
      out.put("status", page.status());
      out.put("finalUrl", page.finalUrl().replaceAll("[?#;].*", ""));
      out.put("length", text.length());
      out.put("text", text.substring(from, to));
      if (to < text.length()) out.put("nextOffset", to);
    } catch (IOException e) {
      out.put("error", e.getClass().getSimpleName());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      out.put("error", "InterruptedException");
    }
    return out;
  }

  private static Page httpGet(String url) throws IOException, InterruptedException {
    try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
        .followRedirects(HttpClient.Redirect.NORMAL).build()) {
      HttpResponse<InputStream> res = http.send(HttpRequest.newBuilder(URI.create(url))
          .timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
      try (InputStream body = res.body()) {
        return new Page(res.statusCode(), res.uri().toString(),
            new String(body.readNBytes(MAX_BYTES), StandardCharsets.UTF_8));
      }
    }
  }
}
