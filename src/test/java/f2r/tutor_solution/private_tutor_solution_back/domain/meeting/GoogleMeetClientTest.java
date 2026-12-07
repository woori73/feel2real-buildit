package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("GoogleMeetClient — 환경변수 자격증명으로 Meet 공간 만들기")
class GoogleMeetClientTest {

  @SuppressWarnings("unchecked")
  static HttpResponse<String> response(int status, String body) {
    HttpResponse<String> r = mock(HttpResponse.class);
    when(r.statusCode()).thenReturn(status);
    when(r.body()).thenReturn(body);
    return r;
  }

  @Test
  @DisplayName("자격증명 세 개 중 하나라도 없으면 configured=false, 호출하면 실패")
  void notConfigured() {
    // given
    var client = new GoogleMeetClient(mock(HttpClient.class), "id", "", "refresh");
    // when / then
    assertThat(client.configured()).isFalse();
    assertThatThrownBy(client::createSpace).isInstanceOf(IOException.class);
  }

  @Test
  @DisplayName("refresh token으로 access token을 받고 spaces.create 결과의 링크를 돌려준다")
  @SuppressWarnings("unchecked")
  void createSpace() throws Exception {
    // given
    HttpClient http = mock(HttpClient.class);
    List<HttpRequest> sent = new ArrayList<>();
    var token = response(200, "{\"access_token\":\"at\"}");
    var space = response(200, "{\"name\":\"spaces/abc\",\"meetingUri\":\"https://meet.google.com/abc-defg-hij\"}");
    when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenAnswer(i -> {
      sent.add(i.getArgument(0));
      return sent.size() == 1 ? token : space;
    });
    var client = new GoogleMeetClient(http, "id", "secret", "refresh");
    // when
    var created = client.createSpace();
    // then
    assertThat(created.name()).isEqualTo("spaces/abc");
    assertThat(created.meetingUri()).isEqualTo("https://meet.google.com/abc-defg-hij");
    assertThat(sent.get(0).uri().toString()).isEqualTo("https://oauth2.googleapis.com/token");
    assertThat(sent.get(1).uri().toString()).isEqualTo("https://meet.googleapis.com/v2/spaces");
    assertThat(sent.get(1).headers().firstValue("Authorization")).hasValue("Bearer at");
  }

  @Test
  @DisplayName("Meet API가 실패하면 예외(호출한 쪽이 받아쓰기·링크 안내로 넘어감)")
  @SuppressWarnings("unchecked")
  void apiFailure() throws Exception {
    // given
    HttpClient http = mock(HttpClient.class);
    var token = response(200, "{\"access_token\":\"at\"}");
    var denied = response(403, "{}");
    int[] n = {0};
    when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
        .thenAnswer(i -> n[0]++ == 0 ? token : denied);
    var client = new GoogleMeetClient(http, "id", "secret", "refresh");
    // when / then
    assertThatThrownBy(client::createSpace).isInstanceOf(IOException.class).hasMessageContaining("403");
  }
}
