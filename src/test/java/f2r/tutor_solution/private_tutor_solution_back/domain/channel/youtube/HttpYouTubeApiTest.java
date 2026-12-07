package f2r.tutor_solution.private_tutor_solution_back.domain.channel.youtube;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HttpYouTubeApiTest {

  @Test
  @DisplayName("로그인 주소는 오프라인(갱신 토큰)·동의 화면·업로드/읽기/댓글 권한·state를 담는다")
  void authorizeUrlHasOfflineConsentAndScopes() {
    // given
    ChannelProperties props = new ChannelProperties();
    props.getYoutube().setClientId("cid");
    HttpYouTubeApi api = new HttpYouTubeApi(props);

    // when
    String url = api.authorizeUrl("st.ate", "https://feel2real.co.kr/api/codi/channel/oauth/youtube/callback");

    // then
    assertThat(url).startsWith("https://accounts.google.com/o/oauth2/v2/auth?client_id=cid");
    assertThat(url).contains("access_type=offline", "prompt=consent", "state=st.ate", "youtube.upload", "youtube.force-ssl");
    assertThat(url).contains("redirect_uri=https%3A%2F%2Ffeel2real.co.kr%2Fapi%2Fcodi%2Fchannel%2Foauth%2Fyoutube%2Fcallback");
  }

  @Test
  @DisplayName("오류 메시지 속 긴 토큰 비슷한 문자열은 가린다")
  void scrubsTokenLikeStrings() {
    // given
    String msg = "invalid token ya29.a0AfH6SMBxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx expired";

    // when
    String out = HttpYouTubeApi.scrub(msg);

    // then
    assertThat(out).doesNotContain("ya29").contains("***");
  }
}
