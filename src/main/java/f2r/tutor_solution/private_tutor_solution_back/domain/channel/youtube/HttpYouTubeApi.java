package f2r.tutor_solution.private_tutor_solution_back.domain.channel.youtube;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Google OAuth 2.0 + YouTube Data API v3 실제 호출. 토큰은 헤더로만 보내고 주소·응답 원문을 로그에 남기지 않는다.
 * 권한: youtube.upload(올리기) · youtube.readonly(채널·통계) · youtube.force-ssl(댓글 읽기·답글).
 */
@Component
public class HttpYouTubeApi implements YouTubeApi {

  private static final Logger log = LoggerFactory.getLogger(HttpYouTubeApi.class);
  static final String SCOPES = "https://www.googleapis.com/auth/youtube.upload "
      + "https://www.googleapis.com/auth/youtube.readonly https://www.googleapis.com/auth/youtube.force-ssl";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final ChannelProperties.YouTube cfg;
  private final HttpClient http;

  public HttpYouTubeApi(ChannelProperties properties) {
    this.cfg = properties.getYoutube();
    this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NEVER).build();
  }

  @Override
  public String authorizeUrl(String state, String redirectUri) {
    return cfg.getAuthorizeUrl() + "?" + form(ordered(
        "client_id", cfg.getClientId(),
        "redirect_uri", redirectUri,
        "response_type", "code",
        "scope", SCOPES,
        "access_type", "offline",
        "prompt", "consent",
        "include_granted_scopes", "true",
        "state", state));
  }

  @Override
  public Tokens exchangeCode(String code, String redirectUri) {
    JsonNode n = postForm(cfg.getTokenUrl(), ordered(
        "client_id", cfg.getClientId(),
        "client_secret", cfg.getClientSecret(),
        "grant_type", "authorization_code",
        "redirect_uri", redirectUri,
        "code", code), "인증 코드 교환");
    return tokens(n);
  }

  @Override
  public Tokens refresh(String refreshToken) {
    JsonNode n = postForm(cfg.getTokenUrl(), ordered(
        "client_id", cfg.getClientId(),
        "client_secret", cfg.getClientSecret(),
        "grant_type", "refresh_token",
        "refresh_token", refreshToken), "토큰 갱신");
    return tokens(n);
  }

  @Override
  public Channel myChannel(String accessToken) {
    JsonNode n = get(cfg.getApiBaseUrl() + "/channels?part=snippet&mine=true", accessToken, "채널 조회");
    JsonNode item = n.path("items").path(0);
    if (item.isMissingNode()) throw new YouTubeApiException("이 계정에 유튜브 채널이 없습니다. 유튜브에서 채널을 먼저 만들어 주세요.");
    return new Channel(item.path("id").asText(), item.path("snippet").path("title").asText(""));
  }

  @Override
  public String uploadVideo(String accessToken, String title, String description, List<String> tags,
      String privacyStatus, InputStream video, long sizeBytes) {
    Map<String, Object> snippet = new LinkedHashMap<>();
    snippet.put("title", title);
    snippet.put("description", description);
    snippet.put("tags", tags);
    snippet.put("categoryId", "27"); // Education
    Map<String, Object> status = new LinkedHashMap<>();
    status.put("privacyStatus", privacyStatus);
    status.put("selfDeclaredMadeForKids", false);
    String meta = JSON.writeValueAsString(Map.of("snippet", snippet, "status", status));
    HttpRequest start = HttpRequest.newBuilder(URI.create(cfg.getUploadUrl() + "?uploadType=resumable&part=snippet,status"))
        .timeout(Duration.ofSeconds(cfg.getTimeoutSeconds()))
        .header("Authorization", "Bearer " + accessToken)
        .header("Content-Type", "application/json; charset=UTF-8")
        .header("X-Upload-Content-Type", "video/mp4")
        .header("X-Upload-Content-Length", String.valueOf(sizeBytes))
        .POST(HttpRequest.BodyPublishers.ofString(meta, StandardCharsets.UTF_8))
        .build();
    HttpResponse<String> res = sendRaw(start, "업로드 준비");
    String location = res.headers().firstValue("Location").orElse(null);
    if (res.statusCode() >= 400 || location == null) throw fail("업로드 준비", res);
    HttpRequest put = HttpRequest.newBuilder(URI.create(location))
        .timeout(Duration.ofMinutes(10))
        .header("Authorization", "Bearer " + accessToken)
        .header("Content-Type", "video/mp4")
        .PUT(HttpRequest.BodyPublishers.fromPublisher(HttpRequest.BodyPublishers.ofInputStream(() -> video), sizeBytes))
        .build();
    HttpResponse<String> done = sendRaw(put, "영상 올리기");
    if (done.statusCode() >= 400) throw fail("영상 올리기", done);
    String id = read(done.body()).path("id").asText("");
    if (id.isBlank()) throw new YouTubeApiException("영상 올리기 응답에 id가 없습니다.");
    return id;
  }

  @Override
  public Stats videoStats(String accessToken, String videoId) {
    JsonNode s = get(cfg.getApiBaseUrl() + "/videos?part=statistics&id=" + enc(videoId), accessToken, "통계 조회")
        .path("items").path(0).path("statistics");
    return new Stats(s.path("viewCount").asLong(0), s.path("likeCount").asLong(0), s.path("commentCount").asLong(0));
  }

  @Override
  public List<Comment> recentComments(String accessToken, String videoId, int max) {
    JsonNode n = get(cfg.getApiBaseUrl() + "/commentThreads?part=snippet&order=time&textFormat=plainText&maxResults="
        + Math.max(1, Math.min(max, 100)) + "&videoId=" + enc(videoId), accessToken, "댓글 조회");
    List<Comment> out = new ArrayList<>();
    for (JsonNode item : n.path("items")) {
      if (item.path("snippet").path("totalReplyCount").asInt(0) > 0) continue; // 이미 답한 대화는 건너뜀
      JsonNode top = item.path("snippet").path("topLevelComment");
      out.add(new Comment(top.path("id").asText(), top.path("snippet").path("textDisplay").asText("")));
    }
    return out;
  }

  @Override
  public String reply(String accessToken, String parentCommentId, String text) {
    String body = JSON.writeValueAsString(Map.of("snippet", Map.of("parentId", parentCommentId, "textOriginal", text)));
    HttpRequest r = HttpRequest.newBuilder(URI.create(cfg.getApiBaseUrl() + "/comments?part=snippet"))
        .timeout(Duration.ofSeconds(cfg.getTimeoutSeconds()))
        .header("Authorization", "Bearer " + accessToken)
        .header("Content-Type", "application/json; charset=UTF-8")
        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
        .build();
    HttpResponse<String> res = sendRaw(r, "답글 게시");
    if (res.statusCode() >= 400) throw fail("답글 게시", res);
    return read(res.body()).path("id").asText("");
  }

  private Tokens tokens(JsonNode n) {
    String access = n.path("access_token").asText("");
    if (access.isBlank()) throw new YouTubeApiException("토큰 응답에 access_token이 없습니다.");
    String refresh = n.hasNonNull("refresh_token") ? n.get("refresh_token").asText() : null;
    return new Tokens(access, refresh, n.path("expires_in").asLong(3600));
  }

  private JsonNode get(String url, String token, String action) {
    HttpRequest r = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(cfg.getTimeoutSeconds()))
        .header("Authorization", "Bearer " + token).GET().build();
    HttpResponse<String> res = sendRaw(r, action);
    if (res.statusCode() >= 400) throw fail(action, res);
    return read(res.body());
  }

  private JsonNode postForm(String url, Map<String, String> params, String action) {
    HttpRequest r = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(cfg.getTimeoutSeconds()))
        .header("Content-Type", "application/x-www-form-urlencoded")
        .POST(HttpRequest.BodyPublishers.ofString(form(params), StandardCharsets.UTF_8)).build();
    HttpResponse<String> res = sendRaw(r, action);
    if (res.statusCode() >= 400) throw fail(action, res);
    return read(res.body());
  }

  private HttpResponse<String> sendRaw(HttpRequest request, String action) {
    try {
      return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    } catch (IOException e) {
      log.warn("[channel] youtube {} 통신 오류: {}", action, e.getClass().getSimpleName());
      throw new YouTubeApiException(action + " 실패: 통신 오류");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new YouTubeApiException(action + " 중단");
    }
  }

  private static YouTubeApiException fail(String action, HttpResponse<String> res) {
    JsonNode body = read(res.body());
    String msg = body.path("error").isObject()
        ? body.path("error").path("message").asText("HTTP " + res.statusCode())
        : body.path("error_description").asText(body.path("error").asText("HTTP " + res.statusCode()));
    log.warn("[channel] youtube {} 실패 status={}", action, res.statusCode());
    return new YouTubeApiException(action + " 실패: " + scrub(msg));
  }

  static String scrub(String msg) {
    if (msg == null) return "";
    String s = msg.replaceAll("[A-Za-z0-9_\\-./]{40,}", "***");
    return s.length() > 300 ? s.substring(0, 300) : s;
  }

  private static JsonNode read(String body) {
    if (body == null || body.isBlank()) return JSON.createObjectNode();
    try {
      return JSON.readTree(body);
    } catch (RuntimeException e) {
      return JSON.createObjectNode();
    }
  }

  private static String enc(String s) {
    return URLEncoder.encode(s, StandardCharsets.UTF_8);
  }

  private static Map<String, String> ordered(String... kv) {
    Map<String, String> m = new LinkedHashMap<>();
    for (int i = 0; i + 1 < kv.length; i += 2) m.put(kv[i], kv[i + 1] == null ? "" : kv[i + 1]);
    return m;
  }

  static String form(Map<String, String> params) {
    return params.entrySet().stream()
        .map(e -> enc(e.getKey()) + "=" + enc(e.getValue()))
        .collect(Collectors.joining("&"));
  }
}
