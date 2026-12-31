package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.instagram.InstagramApi;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.jwt.secret=12345678901234567890123456789012", "app.ad-reel.instagram-poll-millis=5",
    "app.sns.token-key-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=", "app.sns.meta.app-id=app", "app.sns.meta.app-secret=secret"})
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class AdReelInstagramMySqlTest {
  @Autowired AdReelInstagram instagram;
  @Autowired AdReels reels;
  @Autowired PointService points;
  @Autowired UserRepository users;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  @MockitoBean AdReelWriter writer;
  @MockitoBean AdReelVideo video;
  @MockitoBean InstagramApi api;
  long owner, reel;

  @BeforeEach
  void setUp() throws Exception {
    owner = user();
    points.unspend(owner, 2_500, "test:" + UUID.randomUUID(), "시험", owner);
    when(writer.available()).thenReturn(true);
    when(writer.write(anyString(), anyString(), anyString())).thenReturn(AdReelPainterTest.sample("BLUE"));
    when(video.make(any())).thenReturn("영상".getBytes());
    reel = reels.ask(owner, UUID.randomUUID().toString(), "견본학원", "", "중1 모집").id();
    until(() -> reels.one(owner, reel).status().equals("DRAFT"));
    reels.make(owner, reel);
    until(() -> reels.one(owner, reel).status().equals("DONE"));
    when(api.exchangeCode(anyString(), anyString())).thenReturn(new InstagramApi.TokenResult("SHORT", "77", 3600));
    when(api.exchangeLongLived("SHORT")).thenReturn(new InstagramApi.TokenResult("LONG", null, 5_184_000));
    when(api.me("LONG")).thenReturn(new InstagramApi.Profile("77", "sample"));
    when(api.createReelContainer(anyString(), anyString(), anyString(), anyString(), anyBoolean())).thenReturn("C1");
    when(api.containerStatus("C1", "LONG")).thenReturn("IN_PROGRESS", "FINISHED");
    when(api.publish("77", "LONG", "C1")).thenReturn("M1");
    when(api.permalink("M1", "LONG")).thenReturn("https://www.instagram.com/reel/x/");
  }

  long user() {
    String id = "ig" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return users.save(User.builder().loginId(id).password("x").name("견본").nickname(id).role(Role.TUTOR).build()).getUserId();
  }

  interface Check { boolean ok() throws Exception; }

  static void until(Check c) throws Exception {
    for (int i = 0; i < 100; i++) { if (c.ok()) return; Thread.sleep(50); }
    throw new AssertionError("기다려도 바뀌지 않음");
  }

  String sent() { return instagram.state(owner, reel).status(); }

  @Test
  void givenLinkedAccount_whenPosted_thenReelGoesUpOnceAndTokenIsLocked() throws Exception {
    // given
    instagram.connect(owner, "code#_");
    assertThat(jdbc.queryForObject("SELECT token_enc FROM instagram_links WHERE user_id=?", String.class, owner)).startsWith("v1:").doesNotContain("LONG");
    // when
    instagram.post(owner, reel, "모집 글");
    until(() -> !sent().equals("SENDING"));
    // then
    var s = instagram.state(owner, reel);
    assertThat(s.status()).isEqualTo("DONE");
    assertThat(s.username()).isEqualTo("sample");
    assertThat(s.link()).isEqualTo("https://www.instagram.com/reel/x/");
    verify(api).createReelContainer(eq("77"), eq("LONG"), contains("/api/sns/media/reels/"), eq("모집 글"), anyBoolean());
    verify(api, times(1)).publish("77", "LONG", "C1");
  }

  @Test
  void givenVideoAddress_whenSendingOrAfter_thenOpenOnlyWhileSending() throws Exception {
    // given 인스타그램이 아직 준비 중
    instagram.connect(owner, "code");
    org.mockito.Mockito.doReturn("IN_PROGRESS").when(api).containerStatus("C1", "LONG");
    instagram.post(owner, reel, "");
    String token = jdbc.queryForObject("SELECT token FROM ad_reel_posts WHERE reel_id=?", String.class, reel);
    // when / then 로그인 없이 받을 수 있다
    mvc.perform(get("/api/sns/media/reels/" + token + ".mp4")).andExpect(status().isOk());
    // when 끝나면
    jdbc.update("UPDATE ad_reel_posts SET status='DONE' WHERE token=?", token);
    // then 닫힌다
    mvc.perform(get("/api/sns/media/reels/" + token + ".mp4")).andExpect(status().isNotFound());
  }

  @Test
  void givenNoLinkOrOtherPerson_whenPosted_thenRefused() {
    // given 연결하지 않은 원장과 다른 사람
    long other = user();
    // when / then
    assertThatThrownBy(() -> instagram.post(owner, reel, "글")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("연결");
    assertThatThrownBy(() -> instagram.post(other, reel, "글")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> instagram.state(other, reel)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenLostPermission_whenPosted_thenAsksToConnectAgain() throws Exception {
    // given
    instagram.connect(owner, "code");
    org.mockito.Mockito.doThrow(new InstagramApi.InstagramApiException("릴스 준비 실패: Error validating access token")).when(api)
        .createReelContainer(anyString(), anyString(), anyString(), anyString(), anyBoolean());
    // when
    instagram.post(owner, reel, "글");
    until(() -> sent().equals("FAILED"));
    // then
    assertThat(instagram.state(owner, reel).username()).isNull();
    assertThat(instagram.state(owner, reel).reason()).isEqualTo(AdReelInstagram.LOST);
  }

  @Test
  void givenAnswerLostButPublished_whenPosted_thenNotCalledFailed() throws Exception {
    // given 올라갔는데 답이 끊긴 경우
    instagram.connect(owner, "code");
    org.mockito.Mockito.doReturn("FINISHED", "PUBLISHED").when(api).containerStatus("C1", "LONG");
    org.mockito.Mockito.doThrow(new InstagramApi.InstagramApiException("게시 실패: 통신 오류")).when(api).publish("77", "LONG", "C1");
    // when
    instagram.post(owner, reel, "글");
    until(() -> !sent().equals("SENDING"));
    // then
    assertThat(sent()).isEqualTo("DONE");
  }

  @Test
  void givenServerRestarted_whenResumed_thenAlreadyPublishedIsNotPostedAgain() throws Exception {
    // given 올린 뒤 기록하기 전에 꺼진 서버
    instagram.connect(owner, "code");
    org.mockito.Mockito.doReturn("PUBLISHED").when(api).containerStatus("C1", "LONG");
    LocalDateTime old = LocalDateTime.now().minusMinutes(20);
    jdbc.update("INSERT INTO ad_reel_posts (reel_id, token, caption, status, container_id, claimed_at, created_at) VALUES (?,?,'글','SENDING','C1',?,?)", reel, UUID.randomUUID().toString(), old, old);
    // when
    instagram.resume();
    until(() -> !sent().equals("SENDING"));
    // then
    assertThat(sent()).isEqualTo("DONE");
    verify(api, never()).publish(anyString(), anyString(), anyString());
  }

  @Test
  void givenLinkNearEnd_whenRefreshed_thenLastsLonger() {
    // given
    instagram.connect(owner, "code");
    jdbc.update("UPDATE instagram_links SET expires_at=? WHERE user_id=?", LocalDateTime.now().plusDays(3), owner);
    when(api.refresh("LONG")).thenReturn(new InstagramApi.TokenResult("NEW", null, 5_184_000));
    // when
    instagram.refresh();
    // then
    assertThat(jdbc.queryForObject("SELECT expires_at FROM instagram_links WHERE user_id=?", LocalDateTime.class, owner)).isAfter(LocalDateTime.now().plusDays(50));
  }
}
