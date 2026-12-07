package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.youtube.YouTubeApi;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.config.SnsProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.instagram.InstagramApi;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.service.SnsTokenCipher;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChannelAccountServiceTest {

  ChannelAccountRepository repo = mock(ChannelAccountRepository.class);
  YouTubeApi youtube = mock(YouTubeApi.class);
  InstagramApi instagram = mock(InstagramApi.class);
  ChannelProperties props = new ChannelProperties();
  SnsProperties sns = new SnsProperties();
  ZoneId kst = ZoneId.of("Asia/Seoul");
  Clock clock = Clock.fixed(Instant.parse("2026-12-07T09:00:00Z"), kst);
  SnsTokenCipher cipher;
  ChannelAccountService service;

  @BeforeEach
  void setUp() {
    sns.setTokenKeyBase64(Base64.getEncoder().encodeToString(new byte[32]));
    sns.getMeta().setAppId("app");
    sns.getMeta().setAppSecret("secret");
    props.setPublicBaseUrl("https://feel2real.co.kr");
    props.getYoutube().setClientId("cid");
    props.getYoutube().setClientSecret("csecret");
    cipher = new SnsTokenCipher(sns);
    service = new ChannelAccountService(repo, props, sns, youtube, instagram, cipher, clock, new byte[32]);
    when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
    when(repo.findByOwnerUserIdAndPlatform(any(), any())).thenReturn(Optional.empty());
  }

  @Test
  @DisplayName("state는 주인·채널로 서명되고 15분 안에만 통한다. 다른 원장·다른 채널·위조는 거절")
  void stateSignedAndScoped() {
    // given
    String state = service.signState(7L, ChannelPlatform.YOUTUBE);

    // when / then
    service.verifyState(state, 7L, ChannelPlatform.YOUTUBE);
    assertThatThrownBy(() -> service.verifyState(state, 8L, ChannelPlatform.YOUTUBE)).hasMessageContaining("이 계정");
    assertThatThrownBy(() -> service.verifyState(state, 7L, ChannelPlatform.INSTAGRAM)).hasMessageContaining("이 계정");
    assertThatThrownBy(() -> service.verifyState(state.replace("YOUTUBE", "INSTAGRAM"), 7L, ChannelPlatform.INSTAGRAM))
        .isInstanceOf(IllegalArgumentException.class);
    ChannelAccountService later = new ChannelAccountService(repo, props, sns, youtube, instagram, cipher,
        Clock.offset(clock, java.time.Duration.ofMinutes(16)), new byte[32]);
    assertThatThrownBy(() -> later.verifyState(state, 7L, ChannelPlatform.YOUTUBE)).hasMessageContaining("15분");
  }

  @Test
  @DisplayName("유튜브 연결: code → 토큰(갱신 토큰 포함) → 채널 이름, 토큰은 암호문만 저장")
  void connectYouTube() {
    // given
    String state = service.signState(7L, ChannelPlatform.YOUTUBE);
    when(youtube.exchangeCode("CODE", "https://feel2real.co.kr/api/codi/channel/oauth/youtube/callback"))
        .thenReturn(new YouTubeApi.Tokens("ACCESS", "REFRESH", 3600));
    when(youtube.myChannel("ACCESS")).thenReturn(new YouTubeApi.Channel("UC1", "가명 영어 채널"));

    // when
    ChannelAccount a = service.connect(ChannelPlatform.YOUTUBE, state, "CODE", 7L);

    // then
    assertThat(a.getStatus()).isEqualTo(ChannelAccount.Status.CONNECTED);
    assertThat(a.getDisplayName()).isEqualTo("가명 영어 채널");
    assertThat(a.getAccessTokenEnc()).startsWith("v1:").doesNotContain("ACCESS");
    assertThat(cipher.decrypt(a.getRefreshTokenEnc())).isEqualTo("REFRESH");
    assertThat(a.getTokenExpiresAt()).isEqualTo(LocalDateTime.of(2026, 12, 7, 19, 0));
  }

  @Test
  @DisplayName("Google이 갱신 토큰을 주지 않으면(이전 동의 남음) 연결하지 않고 방법을 알려 준다")
  void youtubeWithoutRefreshTokenFails() {
    // given
    String state = service.signState(7L, ChannelPlatform.YOUTUBE);
    when(youtube.exchangeCode(anyString(), anyString())).thenReturn(new YouTubeApi.Tokens("ACCESS", null, 3600));
    when(youtube.myChannel("ACCESS")).thenReturn(new YouTubeApi.Channel("UC1", "채널"));

    // when / then
    assertThatThrownBy(() -> service.connect(ChannelPlatform.YOUTUBE, state, "CODE", 7L)).hasMessageContaining("권한을 지운 뒤");
    verify(repo, never()).save(any());
  }

  @Test
  @DisplayName("인스타 연결: 기존 인스타 API(짧은 토큰 → 60일 토큰 → 계정)를 채널 관리용 돌아올 주소로 쓴다")
  void connectInstagram() {
    // given
    String state = service.signState(7L, ChannelPlatform.INSTAGRAM);
    when(instagram.exchangeCode("C", "https://feel2real.co.kr/api/codi/channel/oauth/instagram/callback"))
        .thenReturn(new InstagramApi.TokenResult("SHORT", "1789", 3600));
    when(instagram.exchangeLongLived("SHORT")).thenReturn(new InstagramApi.TokenResult("LONG", null, 5_184_000));
    when(instagram.me("LONG")).thenReturn(new InstagramApi.Profile("1789", "test_channel"));

    // when
    ChannelAccount a = service.connect(ChannelPlatform.INSTAGRAM, state, "C#_", 7L);

    // then
    assertThat(a.getExternalId()).isEqualTo("1789");
    assertThat(cipher.decrypt(a.getAccessTokenEnc())).isEqualTo("LONG");
    assertThat(a.getTokenExpiresAt()).isEqualTo(LocalDateTime.of(2026, 12, 7, 18, 0).plusDays(60));
  }

  @Test
  @DisplayName("로그인 주소: 설정이 빠졌으면 무엇이 빠졌는지 알려 주고, 인스타는 댓글·통계 권한까지 요청한다")
  void authorizeUrl() {
    // given
    when(instagram.authorizeUrl(anyString(), eq("https://feel2real.co.kr/api/codi/channel/oauth/instagram/callback"),
        eq(ChannelAccountService.IG_SCOPES))).thenReturn("https://www.instagram.com/oauth/authorize?x");
    ChannelProperties empty = new ChannelProperties();
    ChannelAccountService noYouTube = new ChannelAccountService(repo, empty, sns, youtube, instagram, cipher, clock, new byte[32]);

    // when
    String url = service.authorizeUrl(7L, ChannelPlatform.INSTAGRAM);

    // then
    assertThat(url).startsWith("https://www.instagram.com/oauth/authorize");
    assertThat(ChannelAccountService.IG_SCOPES).contains("manage_comments", "manage_insights");
    assertThatThrownBy(() -> noYouTube.authorizeUrl(7L, ChannelPlatform.YOUTUBE)).hasMessageContaining("CODI_CHANNEL_YOUTUBE_CLIENT_ID");
  }

  @Test
  @DisplayName("유튜브 토큰이 곧 만료되면 갱신 토큰으로 새로 받고, 갱신이 실패하면 EXPIRED로 바꿔 다시 연결을 안내")
  void accessTokenRefresh() {
    // given
    ChannelAccount a = ChannelAccount.of(7L, ChannelPlatform.YOUTUBE);
    a.setStatus(ChannelAccount.Status.CONNECTED);
    a.setAccessTokenEnc(cipher.encrypt("OLD"));
    a.setRefreshTokenEnc(cipher.encrypt("REFRESH"));
    a.setTokenExpiresAt(LocalDateTime.of(2026, 12, 7, 18, 1));
    when(youtube.refresh("REFRESH")).thenReturn(new YouTubeApi.Tokens("NEW", null, 3600))
        .thenThrow(new YouTubeApi.YouTubeApiException("토큰 갱신 실패: invalid_grant"));

    // when
    String token = service.accessToken(a);

    // then
    assertThat(token).isEqualTo("NEW");
    assertThat(cipher.decrypt(a.getRefreshTokenEnc())).isEqualTo("REFRESH");

    // given
    a.setTokenExpiresAt(LocalDateTime.of(2026, 12, 7, 18, 0));

    // when / then
    assertThatThrownBy(() -> service.accessToken(a)).hasMessageContaining("다시 연결");
    assertThat(a.getStatus()).isEqualTo(ChannelAccount.Status.EXPIRED);
  }

  @Test
  @DisplayName("상태 보기에는 토큰 값이 들어가지 않는다")
  void viewsHideTokens() {
    // given
    ChannelAccount a = ChannelAccount.of(7L, ChannelPlatform.YOUTUBE);
    a.setStatus(ChannelAccount.Status.CONNECTED);
    a.setAccessTokenEnc(cipher.encrypt("SECRET_ACCESS"));
    when(repo.findByOwnerUserIdAndPlatform(7L, ChannelPlatform.YOUTUBE)).thenReturn(Optional.of(a));

    // when
    List<Map<String, Object>> views = service.views(7L);

    // then
    assertThat(views).hasSize(2);
    assertThat(views.toString()).doesNotContain("SECRET_ACCESS").doesNotContain("v1:");
    assertThat(views.getFirst().get("status")).isEqualTo("CONNECTED");
  }
}
