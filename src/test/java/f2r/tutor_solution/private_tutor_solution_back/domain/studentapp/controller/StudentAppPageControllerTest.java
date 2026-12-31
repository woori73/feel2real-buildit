package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.mock.web.MockHttpServletRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.AcademyStaff;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.TeacherAppNews;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;

class StudentAppPageControllerTest {
  private static final TeacherAppNews NEWS = new TeacherAppNews(null, null);

  @Test
  @DisplayName("given 새 기능 소식 when 원장용 앱을 열면 then 화면에 소식을 넘긴다")
  void givenNews_whenTeacherOpens_thenPassesNewsToScreen() {
    // given
    var model = new ExtendedModelMap();
    // when
    String view = new StudentAppPageController(null, NEWS).teacher(null, false, new MockHttpServletResponse(), model);
    // then
    assertThat(view).isEqualTo("student/teacher");
    assertThat(model.containsAttribute("news")).isTrue();
  }


  @Test
  @DisplayName("given 카카오 공유 키 when 학생 코디 화면을 열면 then 친구 초대용 키(앞뒤 공백 없이)를 넘긴다")
  void studentCodiPageCarriesKakaoKey() {
    // given
    var controller = new StudentAppPageController(" js-key ", NEWS);
    var model = new ExtendedModelMap();
    // when
    String view = controller.student(model);
    // then
    assertThat(view).isEqualTo("student/app");
    assertThat(model.get("kakaoKey")).isEqualTo("js-key");
  }

  @Test
  @DisplayName("given 키 없음 when 학생 코디 화면을 열면 then 빈 키(카카오 SDK를 싣지 않고 공유·복사로 대신)")
  void studentCodiPageWithoutKey() {
    // given
    var controller = new StudentAppPageController(null, NEWS);
    var model = new ExtendedModelMap();
    // when
    controller.student(model);
    // then
    assertThat(model.get("kakaoKey")).isEqualTo("");
  }

  @Test
  @DisplayName("given 학생 코디 화면 템플릿 when 바로 시작 버튼을 보면 then 「수능 해설·자료」가 수능 영어 해설 화면으로 연결된다")
  void studentCodiPageLinksCsatExplanation() throws Exception {
    // given
    String html;
    try (InputStream in = getClass().getClassLoader().getResourceAsStream("templates/student/app.html")) {
      html = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    // when
    var link = Jsoup.parse(html).getElementById("scCsat");
    // then
    assertThat(link).isNotNull();
    assertThat(link.attr("href")).isEqualTo("/csat/2027-english");
    assertThat(link.text()).contains("수능 해설·자료");
  }

  @Test
  @DisplayName("given 학생 코디 화면 템플릿 when 머리글과 홈을 보면 then 코디 심볼과 비서실장 칸(맡기기·답 비교·일정)이 있고 탭은 선 아이콘이다")
  void studentCodiPageShowsSymbolAndChiefOfStaff() throws Exception {
    // given
    String html;
    try (InputStream in = getClass().getClassLoader().getResourceAsStream("templates/student/app.html")) {
      html = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    // when
    var doc = Jsoup.parse(html);
    // then
    assertThat(doc.selectFirst("header img.sc-avatar").attr("src")).isEqualTo("/img/agents/codi/idle.webp");
    assertThat(doc.selectFirst("header img.sc-logo")).isNotNull();
    assertThat(doc.getElementById("scChiefHandoff")).isNotNull();
    assertThat(doc.getElementById("scChiefCompare")).isNotNull();
    assertThat(doc.getElementById("scChiefCalendar")).isNotNull();
    assertThat(doc.select(".sc-tab")).allSatisfy(tab -> assertThat(tab.selectFirst("svg.sc-ic")).isNotNull());
  }

  @Test
  @DisplayName("given 예전 학생 주소 when 열면 then 「시험만 보기」 말고는 모두 학생 앱으로 간다")
  void oldAddressesOpenStudentApp() {
    // given
    var controller = new StudentAppPageController(null, NEWS);
    var request = new org.springframework.mock.web.MockHttpServletRequest();
    request.setQueryString("attempt=5&q=2");
    // when / then
    assertThat(controller.exams(null)).isEqualTo("redirect:/student");
    assertThat(controller.exams("1")).isEqualTo("naesintest/app");
    assertThat(controller.oldStudent(request)).isEqualTo("redirect:/student?attempt=5&q=2");
  }

  @Test
  @DisplayName("given 원장 화면과 섞어 친 주소 /easy/student when 열면 then 404 대신 학생 앱으로 간다")
  void mistypedAddressOpensStudentApp() {
    // given
    var controller = new StudentAppPageController(null, NEWS);
    // when / then
    assertThat(controller.mistypedStudent()).isEqualTo("redirect:/student");
  }

  @Test
  @DisplayName("given 출결만 받은 선생님 when 출결·수납 화면을 열면 then 출결만 열리고 수납은 첫 화면으로 간다")
  void teacherDayFollowsRights() {
    // given
    var teacher = new AuthenticatedPrincipal(7L, "t", "TUTOR", null);
    var staff = org.mockito.Mockito.mock(AcademyStaff.class);
    org.mockito.Mockito.when(staff.menu(teacher)).thenReturn(new AcademyStaff.Menu(false, true, false));
    var controller = new StudentAppPageController(null, NEWS);
    controller.setStaff(staff);
    // when / then
    assertThat(controller.teacherDay(teacher, new MockHttpServletRequest("GET", "/teacher/attendance"), new MockHttpServletResponse(), new ExtendedModelMap())).isEqualTo("student/teacher_day");
    assertThat(controller.teacherDay(teacher, new MockHttpServletRequest("GET", "/teacher/tuition"), new MockHttpServletResponse(), new ExtendedModelMap())).isEqualTo("redirect:/teacher");
    assertThat(controller.teacherDay(null, new MockHttpServletRequest("GET", "/teacher/attendance"), new MockHttpServletResponse(), new ExtendedModelMap())).isEqualTo("redirect:/teacher");
  }
}
