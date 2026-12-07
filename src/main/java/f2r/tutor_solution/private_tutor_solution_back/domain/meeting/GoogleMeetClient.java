package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Google Meet REST API v2. 자격증명은 환경변수로만 받는다(코드·yaml 금지):
 * GOOGLE_MEET_CLIENT_ID · GOOGLE_MEET_CLIENT_SECRET · GOOGLE_MEET_REFRESH_TOKEN
 * (Meet을 여는 Google 계정의 OAuth refresh token, 범위 meetings.space.created).
 * 세 값이 없으면 {@link #configured()}가 false이고, 코디는 사용자가 준 Meet 링크만 쓴다.
 */
@Component
public class GoogleMeetClient {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
  private static final String MEET = "https://meet.googleapis.com/v2/";

  public record Space(String name, String meetingUri) {}

  /** 받아쓰기 한 줄. speaker는 Meet 참여자 이름(없으면 빈 문자열). */
  public record Entry(String speaker, String text) {}

  private final HttpClient http;
  private final String clientId;
  private final String clientSecret;
  private final String refreshToken;

  public GoogleMeetClient() {
    this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
        System.getenv("GOOGLE_MEET_CLIENT_ID"), System.getenv("GOOGLE_MEET_CLIENT_SECRET"),
        System.getenv("GOOGLE_MEET_REFRESH_TOKEN"));
  }

  GoogleMeetClient(HttpClient http, String clientId, String clientSecret, String refreshToken) {
    this.http = http;
    this.clientId = clientId;
    this.clientSecret = clientSecret;
    this.refreshToken = refreshToken;
  }

  public boolean configured() {
    return notBlank(clientId) && notBlank(clientSecret) && notBlank(refreshToken);
  }

  /** spaces.create — 누구나 링크로 들어올 수 있는(OPEN) 만남 공간을 만든다. */
  public Space createSpace() throws IOException, InterruptedException {
    JsonNode body = call(HttpRequest.newBuilder(URI.create(MEET + "spaces"))
        .POST(HttpRequest.BodyPublishers.ofString("{\"config\":{\"accessType\":\"OPEN\"}}"))
        .header("Content-Type", "application/json"));
    String name = body.path("name").asText("");
    String uri = body.path("meetingUri").asText("");
    if (name.isEmpty() || !uri.startsWith("https://meet.google.com/"))
      throw new IOException("Meet 공간 응답에 링크가 없습니다.");
    return new Space(name, uri);
  }

  /**
   * Meet 자체 받아쓰기(conferenceRecords.transcripts.entries). Workspace 유료 버전에서 주최자가 받아쓰기를 켠 경우에만 있다.
   * 없으면 빈 목록 — 호출한 쪽이 AWS Transcribe 기록으로 넘어간다.
   */
  public List<Entry> transcript(String spaceName) throws IOException, InterruptedException {
    List<Entry> out = new ArrayList<>();
    String filter = URLEncoder.encode("space.name=\"" + spaceName + "\"", StandardCharsets.UTF_8);
    JsonNode records = call(get(MEET + "conferenceRecords?filter=" + filter)).path("conferenceRecords");
    for (JsonNode record : records) {
      JsonNode transcripts = call(get(MEET + record.path("name").asText() + "/transcripts")).path("transcripts");
      for (JsonNode transcript : transcripts) {
        String page = "";
        do {
          JsonNode entries = call(get(MEET + transcript.path("name").asText() + "/entries?pageSize=100"
              + (page.isEmpty() ? "" : "&pageToken=" + URLEncoder.encode(page, StandardCharsets.UTF_8))));
          for (JsonNode e : entries.path("transcriptEntries"))
            if (!e.path("text").asText("").isBlank())
              out.add(new Entry(e.path("participant").asText(""), e.path("text").asText()));
          page = entries.path("nextPageToken").asText("");
        } while (!page.isEmpty());
      }
    }
    return out;
  }

  private HttpRequest.Builder get(String url) {
    return HttpRequest.newBuilder(URI.create(url)).GET();
  }

  private JsonNode call(HttpRequest.Builder request) throws IOException, InterruptedException {
    var response = http.send(request.header("Authorization", "Bearer " + accessToken())
        .timeout(Duration.ofSeconds(20)).build(), HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() / 100 != 2) throw new IOException("Google Meet API " + response.statusCode());
    return JSON.readTree(response.body());
  }

  private String accessToken() throws IOException, InterruptedException {
    if (!configured()) throw new IOException("Google Meet 자격증명이 서버 환경변수에 없습니다.");
    String form = "grant_type=refresh_token&client_id=" + enc(clientId) + "&client_secret=" + enc(clientSecret)
        + "&refresh_token=" + enc(refreshToken);
    var response = http.send(HttpRequest.newBuilder(URI.create(TOKEN_URL))
        .header("Content-Type", "application/x-www-form-urlencoded").timeout(Duration.ofSeconds(20))
        .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() != 200) throw new IOException("Google 토큰 발급 실패 " + response.statusCode());
    String token = JSON.readTree(response.body()).path("access_token").asText("");
    if (token.isEmpty()) throw new IOException("Google 토큰 응답에 access_token이 없습니다.");
    return token;
  }

  private static String enc(String v) {
    return URLEncoder.encode(v, StandardCharsets.UTF_8);
  }

  private static boolean notBlank(String v) {
    return v != null && !v.isBlank();
  }
}
