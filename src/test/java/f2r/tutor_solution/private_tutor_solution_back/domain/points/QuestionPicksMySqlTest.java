package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/** 변형문제 골라 받기: 고른 문항만 값을 내고, 받은 문항은 다시 무료이며, 한 파일로 내려받는다. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class QuestionPicksMySqlTest {
  private static final List<String> KEYS = List.of("1-ORDER", "1-BLANK", "2-WRITE");

  @Autowired QuestionPicks picks;
  @Autowired PointService points;
  @Autowired UserRepository users;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  long student;
  long admin;
  String book;

  @BeforeEach
  void setUp() {
    student = user(Role.STUDENT);
    admin = user(Role.ADMIN);
    book = "견본 교재 " + UUID.randomUUID().toString().substring(0, 8);
  }

  long user(Role role) {
    String id = "qp" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return users.save(User.builder().loginId(id).password("x").name("견본").nickname(id).role(role).build()).getUserId();
  }

  static byte[] strips(int pages, float height) throws Exception {
    try (var doc = new PDDocument(); var out = new ByteArrayOutputStream()) {
      for (int i = 0; i < pages; i++) doc.addPage(new PDPage(new PDRectangle(249, height)));
      doc.save(out);
      return out.toByteArray();
    }
  }

  long unit(boolean visible) throws Exception {
    long id = ((Number) picks.save(admin, 12, book, 1, 100, KEYS, strips(6, 200)).get("unitId")).longValue();
    if (visible) picks.show(id, true);
    return id;
  }

  List<Long> items(long unitId) {
    return jdbc.queryForList("SELECT item_id FROM question_items WHERE unit_id=? ORDER BY page_no", Long.class, unitId);
  }

  void charge(int amount) {
    points.requestCharge(student, amount, "견본", true);
    points.decideCharge(admin, jdbc.queryForObject("SELECT MAX(charge_id) FROM point_charges WHERE user_id=?", Long.class, student), true);
  }

  RequestPostProcessor me() {
    var principal = new AuthenticatedPrincipal(student, "u" + student, "STUDENT", null);
    return authentication(new UsernamePasswordAuthenticationToken(principal, null, List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))));
  }

  @Test
  void 고른_문항만_값을_내고_받은_문항은_다시_내지_않는다() throws Exception {
    // given
    var ids = items(unit(true));
    charge(10_000);
    int before = points.balance(student);
    // when
    picks.buy(student, ids.subList(0, 2), 200, false);
    picks.buy(student, ids, 100, false);
    picks.buy(student, ids, 0, false);
    // then
    assertThat(before - points.balance(student)).isEqualTo(300);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM question_owned WHERE user_id=?", Integer.class, student)).isEqualTo(3);
  }

  @Test
  void 화면에서_본_값과_다르거나_포인트가_모자라면_아무것도_주지_않는다() throws Exception {
    // given
    var ids = items(unit(true));
    // when / then
    assertThatThrownBy(() -> picks.buy(student, ids, 100, false)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("값이 바뀌었습니다");
    assertThatThrownBy(() -> picks.buy(student, ids, 300, false)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("모자랍니다");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM question_owned WHERE user_id=?", Integer.class, student)).isZero();
  }

  @Test
  void 받은_문항만_문제와_해설_한_파일로_나온다() throws Exception {
    // given
    var ids = items(unit(true));
    charge(10_000);
    picks.buy(student, ids.subList(0, 2), 200, false);
    // when
    var file = picks.paper(student, ids.subList(0, 2), false);
    // then
    try (var doc = Loader.loadPDF(file.content())) {
      assertThat(doc.getNumberOfPages()).isEqualTo(2); // 문제 한 쪽, 정답과 해설 한 쪽
      String text = new org.apache.pdfbox.text.PDFTextStripper().getText(doc);
      assertThat(text).contains("변형문제", "1강 1번 순서", "1강 1번 빈칸", "정답과 해설").doesNotContain("배열 영작");
    }
    assertThatThrownBy(() -> picks.paper(student, ids, false)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void 문항이_많으면_단과_쪽을_넘기고_빠짐없이_담는다() throws Exception {
    // given: 한 단에 두 개씩 들어가는 높이
    var keys = java.util.stream.IntStream.rangeClosed(1, 9).mapToObj(i -> i + "-ORDER").toList();
    long id = ((Number) picks.save(admin, 12, book, 1, 0, keys, strips(18, 330)).get("unitId")).longValue();
    // when
    var file = picks.paper(admin, items(id), true);
    // then
    try (var doc = Loader.loadPDF(file.content())) {
      assertThat(doc.getNumberOfPages()).isEqualTo(6);
      String text = new org.apache.pdfbox.text.PDFTextStripper().getText(doc);
      for (int i = 1; i <= 9; i++) assertThat(text.split("1강 " + i + "번 순서", -1)).hasSize(3);
    }
  }

  @Test
  @SuppressWarnings("unchecked")
  void 숨긴_강은_회원에게_보이지_않고_살_수도_없다() throws Exception {
    // given
    long id = unit(false);
    // when
    var mine = (java.util.Collection<Map<String, Object>>) picks.shelf(student, false).get("units");
    var admins = (java.util.Collection<Map<String, Object>>) picks.shelf(admin, true).get("units");
    // then
    assertThat(mine).noneMatch(u -> u.get("id").equals(id));
    assertThat(admins).anyMatch(u -> u.get("id").equals(id));
    assertThatThrownBy(() -> picks.buy(student, items(id), 300, false)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void 같은_강을_다시_넣으면_문항_번호가_그대로이고_있던_문항은_빠질_수_없다() throws Exception {
    // given
    long id = unit(true);
    var before = items(id);
    // when
    picks.save(admin, 12, book, 1, 100, List.of("1-ORDER", "1-BLANK", "2-WRITE", "2-FIX"), strips(8, 200));
    // then
    assertThat(items(id)).startsWith(before.toArray(Long[]::new)).hasSize(4);
    assertThat(jdbc.queryForObject("SELECT visible FROM question_units WHERE unit_id=?", Boolean.class, id)).isTrue();
    assertThatThrownBy(() -> picks.save(admin, 12, book, 1, 100, KEYS, strips(6, 200))).hasMessageContaining("missing_items: 2-FIX");
    assertThatThrownBy(() -> picks.save(admin, 12, book, 1, 100, KEYS, strips(5, 200))).hasMessageContaining("pages_must_be_6");
    assertThatThrownBy(() -> picks.save(admin, 12, book, 1, 100, List.of("1-HAIKU"), strips(2, 200))).hasMessageContaining("bad_item");
  }

  @Test
  void 화면은_로그인_뒤에_열리고_고르기부터_내려받기까지_이어진다() throws Exception {
    // given
    var ids = items(unit(true));
    charge(10_000);
    // when / then
    mvc.perform(get("/library/pick").accept(MediaType.TEXT_HTML)).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("/?login=required&returnUrl=*"));
    mvc.perform(get("/library/pick").with(me())).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("변형문제 골라 받기")));
    mvc.perform(get("/library").with(me())).andExpect(content().string(org.hamcrest.Matchers.containsString("/library/pick")));
    mvc.perform(get("/api/library/pick").with(me())).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString(book)));
    mvc.perform(post("/api/library/pick").with(me()).contentType(MediaType.APPLICATION_JSON)
        .content("{\"items\":[" + ids.getFirst() + "],\"points\":100}")).andExpect(status().isOk());
    mvc.perform(get("/library/pick.pdf").param("items", "" + ids.getFirst()).with(me())).andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.APPLICATION_PDF));
    mvc.perform(get("/library/pick.pdf").param("items", "" + ids.getLast()).with(me())).andExpect(status().isNotFound());
  }
}
