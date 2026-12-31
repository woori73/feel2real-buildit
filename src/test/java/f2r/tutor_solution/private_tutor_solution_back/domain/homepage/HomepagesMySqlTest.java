package f2r.tutor_solution.private_tutor_solution_back.domain.homepage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class HomepagesMySqlTest {
  @Autowired Homepages pages;
  @Autowired AcademyService academies;
  @Autowired PointService points;
  @Autowired UserRepository users;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  @MockitoBean HomepageWriter writer;
  AuthenticatedPrincipal owner;

  @BeforeEach
  void setUp() {
    owner = person(Role.TUTOR);
    SecurityContextHolder.setContext(new SecurityContextImpl(login(owner)));
    academies.nameOwn(owner.userId(), "견본 수학");
    points.unspend(owner.userId(), 2_000, "test:" + UUID.randomUUID(), "시험", owner.userId());
    when(writer.available()).thenReturn(true);
    doAnswer(i -> {
      List<String> tokens = i.getArgument(3);
      var s = HomepageSpecTest.sample().photos(t -> t.equals(HomepageSpecTest.T1) && !tokens.isEmpty() ? tokens.get(0) : "", List.of());
      return new HomepageWriter.Written(i.getArgument(2) == null ? s : new HomepageSpec(s.look(), s.color(), "고친 제목", "", s.lead(), s.heroPhoto(), s.order(), "", null, "", null, "", "", "", null, null, null, null, "", "", ""), "만들었어요.");
    }).when(writer).write(anyString(), anyString(), any(), any(), any());
  }

  @AfterEach
  void tearDown() {
    SecurityContextHolder.clearContext();
  }

  AuthenticatedPrincipal person(Role role) {
    String id = "hp" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return new AuthenticatedPrincipal(users.save(User.builder().loginId(id).password("x").name("견본").nickname(id).role(role).build()).getUserId(), id, role.name());
  }

  static UsernamePasswordAuthenticationToken login(AuthenticatedPrincipal p) {
    return new UsernamePasswordAuthenticationToken(p, null, List.of(new SimpleGrantedAuthority("ROLE_" + p.role())));
  }

  static MultipartFile picture() throws Exception {
    var out = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(1200, 900, BufferedImage.TYPE_INT_RGB), "jpg", out);
    return new MockMultipartFile("photos", "a.jpg", "image/jpeg", out.toByteArray());
  }

  Homepages.View done() throws Exception {
    for (int i = 0; i < 100; i++) {
      var v = pages.view(owner);
      if (!v.job().status().equals("WRITING")) return v;
      Thread.sleep(100);
    }
    throw new AssertionError("끝나지 않음");
  }

  Homepages.View make() throws Exception {
    pages.ask(owner, UUID.randomUUID().toString(), true, "한 반 4명");
    return done();
  }

  @Test
  void givenPhotoAndWords_whenMadeEditedUndone_thenPaidOnceEachAndPublicStaysHidden() throws Exception {
    // given
    var token = pages.addPhotos(owner, List.of(picture())).photos().get(0);
    String request = UUID.randomUUID().toString();
    // when 같은 요청이 두 번 와도
    pages.ask(owner, request, true, "한 반 4명");
    done();
    pages.ask(owner, request, true, "한 반 4명");
    var made = done();
    // then 한 번만 쓴다
    assertThat(made.points()).isEqualTo(1_000);
    assertThat(made.page().heroPhoto()).isEqualTo(token);
    assertThat(made.published()).isFalse();
    assertThat(made.undo()).isFalse();
    // when 고치고 되돌리면
    pages.ask(owner, UUID.randomUUID().toString(), false, "제목 바꿔 줘");
    assertThat(done().page().title()).isEqualTo("고친 제목");
    var back = pages.undo(owner);
    // then
    assertThat(back.page()).isEqualTo(made.page());
    assertThat(back.points()).isEqualTo(950);
    assertThat(back.undo()).isFalse();
  }

  @Test
  void givenWriterFails_whenMade_thenPointsComeBack() throws Exception {
    // given
    doThrow(new IllegalArgumentException("x")).when(writer).write(anyString(), anyString(), any(), any(), any());
    // when
    var v = make();
    // then
    assertThat(v.job().status()).isEqualTo("FAILED");
    assertThat(v.points()).isEqualTo(2_000);
    assertThat(v.page()).isNull();
  }

  @Test
  void givenServerStoppedWhileWriting_whenOpened_thenPointsComeBack() {
    // given
    points.spend(owner.userId(), 1_000, "homepage:test" + owner.userId(), "시험");
    jdbc.update("INSERT INTO homepage_jobs (user_id, request_id, kind, ask, price, status, created_at) VALUES (?,?,'MAKE','x',1000,'WRITING',NOW() - INTERVAL 1 DAY)", owner.userId(), UUID.randomUUID().toString());
    // when
    var v = pages.view(owner);
    // then
    assertThat(v.job().status()).isEqualTo("FAILED");
    assertThat(v.points()).isEqualTo(2_000);
  }

  @Test
  void givenFewPoints_whenAsked_thenNothingStarts() {
    // given
    points.spend(owner.userId(), 1_500, "test:" + UUID.randomUUID(), "시험");
    // when / then
    assertThatThrownBy(() -> pages.ask(owner, UUID.randomUUID().toString(), true, "한 반 4명")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("모자랍니다");
    assertThat(pages.view(owner).job()).isNull();
  }

  @Test
  void givenMade_whenPublishedWithAddress_thenPublicPageAndPhotoOpen() throws Exception {
    // given
    String address = "hp" + UUID.randomUUID().toString().substring(0, 8), token = pages.addPhotos(owner, List.of(picture())).photos().get(0);
    var made = make();
    assertThat(made.ownAddress()).isFalse();
    assertThatThrownBy(() -> pages.publish(owner, made.revision(), "한글", false)).isInstanceOf(IllegalArgumentException.class);
    // when
    var v = pages.publish(owner, made.revision(), address, false);
    // then
    assertThat(v.published()).isTrue();
    assertThat(v.changed()).isFalse();
    assertThat(v.address()).isEqualTo(address);
    String slug = jdbc.queryForObject("SELECT slug FROM academies WHERE handle=?", String.class, address);
    mvc.perform(get("/api/academies/{slug}", slug)).andExpect(status().isOk()).andExpect(jsonPath("$.pageSettings.builderDraft.pageJson").exists());
    mvc.perform(get("/api/academies/page-photos/{t}", token)).andExpect(status().isOk());
    SecurityContextHolder.setContext(new SecurityContextImpl(login(owner))); // 위 요청이 끝나며 비워졌다.
    // when 모양을 바꾸면 발행 전까지 공개 화면은 그대로다
    assertThat(pages.dress(owner, "POSTER", null).changed()).isTrue();
    String live = jdbc.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(page_settings, '$.builderDraft.pageJson')) FROM academies WHERE handle=?", String.class, address);
    assertThat(HomepageSpec.read(live).look()).isEqualTo("NOTE");
  }

  @Test
  void givenAddressTaken_whenPublished_thenNothingIsPublished() throws Exception {
    // given
    String address = "hp" + UUID.randomUUID().toString().substring(0, 8);
    pages.publish(owner, make().revision(), address, false);
    var first = owner;
    setUp();
    var mine = make();
    // when / then
    assertThatThrownBy(() -> pages.publish(owner, mine.revision(), address, false)).hasMessageContaining("이미 쓰고 있는");
    assertThat(pages.view(owner).published()).isFalse();
    assertThat(jdbc.queryForObject("SELECT status FROM academies WHERE tutor_user_id=?", String.class, first.userId())).isEqualTo("PUBLISHED");
  }

  @Test
  void givenPhotoRemoved_whenViewed_thenItLeavesThePage() throws Exception {
    // given
    pages.addPhotos(owner, List.of(picture(), picture()));
    var made = make();
    assertThat(made.page().gallery()).containsExactly(made.photos().get(1));
    // when
    var v = pages.removePhoto(owner, made.photos().get(0));
    // then
    assertThat(v.page().heroPhoto()).isEmpty();
    assertThat(v.photos()).hasSize(1);
    var other = person(Role.TUTOR);
    assertThatThrownBy(() -> pages.removePhoto(other, v.photos().get(0))).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenAcademyWithTenantSettings_whenSavedAndPublished_thenTheyStay() throws Exception {
    // given 예전에 학원 전용 설정을 넣어 둔 학원
    String popup = "{\"enabled\":false,\"body\":\"" + "가".repeat(600) + "\"}";
    jdbc.update("UPDATE academies SET page_settings=JSON_OBJECT('builderDraft', JSON_OBJECT('tenant.campaignPopup', ?)) WHERE tutor_user_id=?", popup, owner.userId());
    // when
    var v = pages.publish(owner, make().revision(), "hp" + UUID.randomUUID().toString().substring(0, 8), false);
    // then
    assertThat(v.published()).isTrue();
    assertThat(academies.getMine(owner).orElseThrow().pageSettings().builderDraft()).containsEntry("tenant.campaignPopup", popup).containsKey(Homepages.KEY);
  }

  @Test
  void givenStudentOrGuest_whenCalled_thenRefused() throws Exception {
    // given
    var student = login(person(Role.STUDENT));
    // when / then
    mvc.perform(get("/api/tutor/easy/homepage").with(authentication(student))).andExpect(status().isForbidden());
    mvc.perform(get("/teacher/homepage").with(authentication(student))).andExpect(status().is3xxRedirection());
    mvc.perform(get("/teacher/homepage").with(authentication(login(owner)))).andExpect(status().isOk());
    mvc.perform(post("/api/tutor/easy/homepage").with(authentication(login(owner))).contentType(MediaType.APPLICATION_JSON).content("{\"requestId\":\"abcdefgh\",\"fresh\":true,\"ask\":\"\"}")).andExpect(status().isBadRequest());
  }
}
