package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.io.IOException;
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

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class AdReelsMySqlTest {
  @Autowired AdReels reels;
  @Autowired PointService points;
  @Autowired UserRepository users;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  @MockitoBean AdReelWriter writer;
  @MockitoBean AdReelVideo video;
  long owner;

  @BeforeEach
  void setUp() throws Exception {
    owner = user(Role.TUTOR);
    give(2_500);
    when(writer.available()).thenReturn(true);
    when(writer.write(anyString(), anyString(), anyString())).thenReturn(AdReelPainterTest.sample("BLUE"));
    when(video.make(any())).thenReturn("영상".getBytes());
  }

  long user(Role role) {
    String id = "ar" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return users.save(User.builder().loginId(id).password("x").name("견본").nickname(id).role(role).build()).getUserId();
  }

  void give(int amount) {
    points.unspend(owner, amount, "test:" + UUID.randomUUID(), "시험", owner);
  }

  AdReels.View wait(long id, Predicate<AdReels.View> until) throws Exception {
    for (int i = 0; i < 100; i++) {
      var v = reels.one(owner, id);
      if (until.test(v)) return v;
      Thread.sleep(100);
    }
    throw new AssertionError("기다려도 바뀌지 않음: " + reels.one(owner, id).status());
  }

  AdReels.View drafted() throws Exception {
    long id = reels.ask(owner, UUID.randomUUID().toString(), "견본학원", "", "중1 모집").id();
    return wait(id, v -> v.status().equals("DRAFT"));
  }

  @Test
  void givenDraft_whenMadeTwiceAndEdited_thenPaidOnceAndRemadeFree() throws Exception {
    // given
    var draft = drafted();
    int before = points.balance(owner);
    // when
    reels.make(owner, draft.id());
    reels.make(owner, draft.id());
    var made = wait(draft.id(), v -> v.status().equals("DONE"));
    // then
    assertThat(before - points.balance(owner)).isEqualTo(1_000);
    assertThat(made.video()).isTrue();
    assertThat(made.changed()).isFalse();
    assertThat(reels.video(owner, draft.id())).isEqualTo("영상".getBytes());
    // when 고쳐서 다시 만들면
    assertThat(reels.edit(owner, draft.id(), AdReelPainterTest.sample("GREEN")).changed()).isTrue();
    reels.make(owner, draft.id());
    var again = wait(draft.id(), v -> v.status().equals("DONE") && !v.changed());
    // then 더 빠지지 않는다
    assertThat(again.spec().theme()).isEqualTo("GREEN");
    assertThat(before - points.balance(owner)).isEqualTo(1_000);
  }

  @Test
  void givenVideoFails_whenMade_thenPointsComeBackAndCanTryAgain() throws Exception {
    // given
    var draft = drafted();
    int before = points.balance(owner);
    when(video.make(any())).thenThrow(new IOException("x"));
    // when
    reels.make(owner, draft.id());
    var failed = wait(draft.id(), v -> v.status().equals("FAILED"));
    // then
    assertThat(failed.paid()).isFalse();
    assertThat(points.balance(owner)).isEqualTo(before);
    // when 다시 만들면 정상으로 한 번 낸다
    org.mockito.Mockito.doReturn("영상".getBytes()).when(video).make(any());
    reels.make(owner, draft.id());
    wait(draft.id(), v -> v.status().equals("DONE"));
    assertThat(before - points.balance(owner)).isEqualTo(1_000);
  }

  @Test
  void givenFewPointsOrSameRequest_whenAsked_thenRefusedOrWrittenOnce() throws Exception {
    // given
    String request = UUID.randomUUID().toString();
    // when
    long first = reels.ask(owner, request, "견본학원", "", "중1 모집").id();
    long same = reels.ask(owner, request, "견본학원", "", "중1 모집").id();
    // then
    assertThat(same).isEqualTo(first);
    long poor = user(Role.TUTOR);
    assertThat(points.balance(poor)).isLessThan(1_000);
    assertThatThrownBy(() -> reels.ask(poor, UUID.randomUUID().toString(), "학원", "", "광고")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("모자랍니다");
  }

  @Test
  void givenWriterFails_whenAsked_thenNoPointsUsed() throws Exception {
    // given
    when(writer.write(anyString(), anyString(), anyString())).thenThrow(new IllegalArgumentException("ad_reel_not_json"));
    int before = points.balance(owner);
    // when
    long id = reels.ask(owner, UUID.randomUUID().toString(), "학원", "", "광고").id();
    wait(id, v -> v.status().equals("WRITE_FAILED"));
    // then
    assertThat(points.balance(owner)).isEqualTo(before);
    assertThatThrownBy(() -> reels.make(owner, id)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenStoppedServer_whenResumed_thenWaitingVideoIsMade() throws Exception {
    // given 만들다 꺼진 영상
    var draft = drafted();
    jdbc.update("UPDATE ad_reels SET status='MAKING', paid=TRUE, claimed_at=NOW(6) - INTERVAL 1 DAY WHERE reel_id=?", draft.id());
    // when
    reels.resume();
    // then
    assertThat(wait(draft.id(), v -> v.status().equals("DONE")).video()).isTrue();
  }

  @Test
  void givenOtherPeople_whenOpened_thenOnlyTheOwnerSees() throws Exception {
    // given
    var draft = drafted();
    reels.make(owner, draft.id());
    wait(draft.id(), v -> v.status().equals("DONE"));
    String url = "/api/tutor/easy/ad-reels/" + draft.id();
    // when / then
    mvc.perform(get(url).with(login(user(Role.TUTOR), "TUTOR"))).andExpect(status().isNotFound());
    mvc.perform(get(url).with(login(user(Role.STUDENT), "STUDENT"))).andExpect(status().isForbidden());
    mvc.perform(get(url + "/scenes/0.jpg").with(login(owner, "TUTOR"))).andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"));
    mvc.perform(get(url + "/video").header("Range", "bytes=0-1").with(login(owner, "TUTOR"))).andExpect(status().isPartialContent()).andExpect(header().string("Content-Length", "2"));
    mvc.perform(get("/teacher/ads").with(login(owner, "TUTOR"))).andExpect(status().isOk());
    mvc.perform(get("/teacher/ads").with(login(user(Role.STUDENT), "STUDENT"))).andExpect(redirectedUrlPattern("/teacher*"));
    // when 지우면
    reels.remove(owner, draft.id());
    // then
    assertThatThrownBy(() -> reels.one(owner, draft.id())).isInstanceOf(ResponseStatusException.class);
  }

  static org.springframework.test.web.servlet.request.RequestPostProcessor login(long id, String role) {
    return authentication(new UsernamePasswordAuthenticationToken(new AuthenticatedPrincipal(id, "x" + id, role), null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
  }
}
