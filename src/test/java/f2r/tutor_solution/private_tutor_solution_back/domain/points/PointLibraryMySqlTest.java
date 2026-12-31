package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/** 자료실: 학생용·원장·강사용 구분, 값, 미리보기, 정답지. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class PointLibraryMySqlTest {
  @Autowired PointService points;
  @Autowired SchoolOrders orders;
  @Autowired UserRepository users;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  long student;
  long tutor;
  long admin;

  @BeforeEach
  void setUp() {
    student = user(Role.STUDENT);
    tutor = user(Role.TUTOR);
    admin = user(Role.ADMIN);
  }

  long user(Role role) {
    String id = "lb" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return users.save(User.builder().loginId(id).password("x").name("견본").nickname(id).role(role).build()).getUserId();
  }

  static byte[] pdf() throws Exception {
    try (var doc = new PDDocument(); var out = new ByteArrayOutputStream()) {
      doc.addPage(new PDPage());
      doc.save(out);
      return out.toByteArray();
    }
  }

  long item(String audience, Integer price, byte[] answer) throws Exception {
    return points.addProduct(admin, new PointService.Item("견본 학습지", 24, price, audience, "학습지", 8, "영어", "견본 교과서", "1과"), pdf(), answer);
  }

  void charge(long user, int amount) {
    points.requestCharge(user, amount, "견본", true);
    points.decideCharge(admin, jdbc.queryForObject("SELECT MAX(charge_id) FROM point_charges WHERE user_id=?", Long.class, user), true);
  }

  @SuppressWarnings("unchecked")
  List<Map<String, Object>> shelf(long user, long id) {
    return ((List<Map<String, Object>>) points.library(user).get("items")).stream().filter(i -> ((Number) i.get("id")).longValue() == id).toList();
  }

  RequestPostProcessor as(long userId, String role) {
    var me = new AuthenticatedPrincipal(userId, "u" + userId, role, null);
    return authentication(new UsernamePasswordAuthenticationToken(me, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
  }

  @Test
  void 숨긴_자료는_보이지_않고_보인_뒤에는_맞는_사람에게만_보인다() throws Exception {
    // given
    long forStudent = item("STUDENT", null, null);
    long forTeacher = item("TEACHER", 9_000, null);
    assertThat(shelf(student, forStudent)).isEmpty();
    // when
    points.showProduct(forStudent, true);
    points.showProduct(forTeacher, true);
    // then
    assertThat(shelf(student, forStudent)).singleElement().satisfies(i -> {
      assertThat(((Number) i.get("price")).intValue()).isEqualTo(3_600); // 24문항 × 150
      assertThat(i).containsEntry("book", "견본 교과서").containsEntry("unit", "1과");
    });
    assertThat(shelf(student, forTeacher)).isEmpty();
    assertThat(shelf(tutor, forTeacher)).hasSize(1);
    assertThat(shelf(tutor, forStudent)).isEmpty();
    assertThat(points.libraryOpen()).isTrue();
  }

  @Test
  void 강사용은_학생이_사거나_미리_볼_수_없고_강사는_정답지까지_받는다() throws Exception {
    // given
    long id = item("TEACHER", 2_000, pdf());
    points.showProduct(id, true);
    charge(student, 5_000);
    charge(tutor, 5_000);
    // when / then
    assertThatThrownBy(() -> points.buy(student, id)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.preview(student, id, false)).isInstanceOf(ResponseStatusException.class);
    assertThat(points.balance(student)).isEqualTo(5_000);
    assertThatThrownBy(() -> points.answer(tutor, id, false)).isInstanceOf(ResponseStatusException.class);
    points.buy(tutor, id);
    points.buy(tutor, id);
    assertThat(points.balance(tutor)).isEqualTo(3_000);
    assertThat(points.answer(tutor, id, false).name()).isEqualTo("견본 학습지 정답.pdf");
    assertThat(points.preview(tutor, id, false)).startsWith((byte) 0xFF, (byte) 0xD8); // JPEG
  }

  static byte[] hwpx() throws Exception {
    try (var out = new ByteArrayOutputStream(); var zip = new ZipOutputStream(out)) {
      byte[] type = PointService.HWPX.getBytes();
      var first = new ZipEntry("mimetype");
      var crc = new CRC32();
      crc.update(type);
      first.setMethod(ZipEntry.STORED);
      first.setSize(type.length);
      first.setCrc(crc.getValue());
      zip.putNextEntry(first);
      zip.write(type);
      zip.finish();
      return out.toByteArray();
    }
  }

  @Test
  void 한글_파일은_원장_강사용에만_붙고_받은_사람만_내려받는다() throws Exception {
    // given
    long id = item("TEACHER", 0, null);
    long forStudent = item("STUDENT", 0, null);
    points.showProduct(id, true);
    byte[] file = hwpx();
    // when
    points.attachHwpx(id, "견본 학습지", file);
    points.attachHwpx(id, "견본 학습지", file); // 같은 파일을 다시 보내도 된다
    // then
    assertThat(shelf(tutor, id)).singleElement().satisfies(i -> assertThat(((Number) i.get("hwpx")).intValue()).isOne());
    assertThatThrownBy(() -> points.attachHwpx(id, "다른 제목", file)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.attachHwpx(forStudent, "견본 학습지", file)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.attachHwpx(id, "견본 학습지", pdf())).isInstanceOf(ResponseStatusException.class);
    String url = "/points/products/" + id + "/file.hwpx";
    mvc.perform(get(url).with(as(tutor, "TUTOR"))).andExpect(status().isNotFound());
    points.buy(tutor, id);
    mvc.perform(get(url).with(as(tutor, "TUTOR"))).andExpect(status().isOk())
        .andExpect(content().contentType(PointService.HWPX)).andExpect(content().bytes(file));
    mvc.perform(get(url).with(as(student, "STUDENT"))).andExpect(status().isNotFound());
    mvc.perform(get("/points/products/" + forStudent + "/file.hwpx").with(as(admin, "ADMIN"))).andExpect(status().isNotFound());
    mvc.perform(post("/mcp/csat-bank/library/" + id + "/hwpx").param("title", "견본 학습지").content(file)).andExpect(status().isUnauthorized());
  }

  @Test
  void 값을_바꿔도_이미_산_사람은_그대로이고_무료_자료는_포인트가_없어도_받는다() throws Exception {
    // given
    long id = item("STUDENT", 0, null);
    points.showProduct(id, true);
    // when
    points.buy(student, id);
    points.priceProduct(id, 500);
    points.showProduct(id, false);
    // then
    assertThat(points.balance(student)).isZero();
    assertThat(shelf(student, id)).singleElement().satisfies(i -> assertThat(((Number) i.get("owned")).intValue()).isOne());
    assertThat(points.product(student, id, false).content()).isNotEmpty();
    assertThatThrownBy(() -> points.priceProduct(id, -1)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void 숨겨져_있고_받은_회원이_없고_제목이_같은_자료만_지운다() throws Exception {
    // given
    long old = item("STUDENT", 0, null);
    long shown = item("STUDENT", 0, null);
    long owned = item("STUDENT", 0, null);
    points.showProduct(shown, true);
    points.showProduct(owned, true);
    points.buy(student, owned);
    points.showProduct(owned, false);
    // when / then
    assertThatThrownBy(() -> points.removeProduct(old, "다른 제목")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.removeProduct(shown, "견본 학습지")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.removeProduct(owned, "견본 학습지")).isInstanceOf(ResponseStatusException.class);
    points.removeProduct(old, "견본 학습지");
    assertThat(points.products()).extracting(p -> ((Number) p.get("id")).longValue()).contains(shown, owned).doesNotContain(old);
    mvc.perform(get("/mcp/csat-bank/library")).andExpect(status().isUnauthorized());
    mvc.perform(post("/mcp/csat-bank/library/" + shown + "/remove").param("title", "견본 학습지")).andExpect(status().isUnauthorized());
  }

  @Test
  void 문항_수도_값도_없거나_PDF가_아니면_넣지_않는다() {
    // given
    var empty = new PointService.Item("견본", 0, null, "STUDENT", null, null, null, null, null);
    var good = new PointService.Item("견본", 10, null, "STUDENT", null, null, null, null, null);
    // when / then
    assertThatThrownBy(() -> points.addProduct(admin, empty, pdf(), null)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.addProduct(admin, good, "글".getBytes(), null)).isInstanceOf(ResponseStatusException.class);
    assertThat(ProductPreview.firstPage("%PDF-1.4 깨짐".getBytes())).isNull();
  }

  @Test
  void 원장과_강사는_자료실에서_제작을_의뢰하고_완성본은_본인만_받는다() throws Exception {
    // given
    var file = new MockMultipartFile("exams", "a.pdf", "application/pdf", pdf());
    var form = multipart("/api/library/orders").file(file).param("school", "견본중학교").param("grade", "8").param("subject", "영어")
        .param("term", PointService.TERMS.getFirst()).param("count", "40").param("range", "1과").param("examDate", "").param("tips", "").param("rights", "true");
    // when / then
    mvc.perform(form.with(as(student, "STUDENT"))).andExpect(status().isForbidden());
    mvc.perform(form.with(as(tutor, "TUTOR"))).andExpect(status().isPaymentRequired()).andExpect(content().string(Matchers.containsString("모자랍니다")));
    charge(tutor, 6_000);
    mvc.perform(form.with(as(tutor, "TUTOR"))).andExpect(status().isOk());
    assertThat(points.balance(tutor)).isZero();
    long id = PointService.number(orders.mine(tutor).getFirst(), "id");
    orders.addResult(id, SchoolOrders.QUESTION, pdf());
    orders.addResult(id, SchoolOrders.ANSWER, pdf());
    orders.send(admin, id);
    String url = "/api/library/orders/files/" + jdbc.queryForObject("SELECT MAX(file_id) FROM school_order_files WHERE order_id=?", Long.class, id);
    mvc.perform(get(url).with(as(tutor, "TUTOR"))).andExpect(status().isOk());
    mvc.perform(get(url).with(as(user(Role.TUTOR), "TUTOR"))).andExpect(status().isNotFound());
  }

  @Test
  void 원장과_강사에게는_존댓말로_알린다() {
    // given / when / then
    assertThat(SchoolOrders.polite("학년을 골라 줘.")).isEqualTo("학년을 골라 주세요.");
    assertThat(SchoolOrders.polite("PDF만 넣을 수 있습니다.")).isEqualTo("PDF만 넣을 수 있습니다.");
  }

  @Test
  void 자료실은_로그인해야_열리고_올리기와_값은_관리자만_한다() throws Exception {
    // given
    var file = new MockMultipartFile("file", "a.pdf", "application/pdf", pdf());
    long id = item("STUDENT", 100, null);
    // when / then
    mvc.perform(get("/library").accept("text/html")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("/?login=required&returnUrl=*"));
    mvc.perform(get("/api/library")).andExpect(status().isUnauthorized());
    mvc.perform(get("/library").with(as(student, "STUDENT"))).andExpect(status().isOk()).andExpect(content().string(Matchers.containsString("학생 앱")));
    mvc.perform(get("/api/library").with(as(tutor, "TUTOR"))).andExpect(status().isOk());
    mvc.perform(get("/points/products/" + id + "/preview.jpg").with(as(student, "STUDENT"))).andExpect(status().isNotFound());
    mvc.perform(post("/api/admin/points/products/" + id + "/price").with(as(tutor, "TUTOR")).contentType("application/json").content("{\"price\":1}"))
        .andExpect(status().isForbidden());
    mvc.perform(multipart("/api/admin/points/products").file(file).param("title", "견본").param("questionCount", "0").param("price", "")
        .param("grade", "").with(as(admin, "ADMIN"))).andExpect(status().isBadRequest());
    mvc.perform(multipart("/api/admin/points/products").file(file).param("title", "견본").param("questionCount", "10").param("price", "")
        .param("grade", "").param("subject", "").with(as(admin, "ADMIN"))).andExpect(status().isOk());
    mvc.perform(multipart("/mcp/csat-bank/library").file(file).param("title", "견본").param("questionCount", "10")).andExpect(status().isUnauthorized());
  }
}
