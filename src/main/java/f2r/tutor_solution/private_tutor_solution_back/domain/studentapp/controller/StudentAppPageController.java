package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.SchoolOrders;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.AcademyStaff;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.AcademyStudents;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.TeacherAppNews;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 재원생 앱 화면(빈 틀 — 데이터는 API가 권한을 확인해 준다).
 * <ul>
 *   <li>/student: 학생 앱(초대 링크로 들어온 학생의 첫 화면). 로그인·설치·출결·숙제·시험이 모두 여기서 시작한다.</li>
 *   <li>/teacher: 원장용 앱(아이폰·안드로이드 홈 화면에 설치). 학생 화면 보기와 학생과 이야기.</li>
 *   <li>/easy/student-codi: 원장 — 학원 전용 코디 주간 리포트·제안 반영·보호자 서면 동의.</li>
 *   <li>/naesintest/app?exams=1: 디지털 모의고사 시험 목록만. 그 밖에는 학생 앱으로 보낸다.</li>
 *   <li>/naesintest/app/run·review: 기존 시험·해설 화면을 앱 모드(ntApp)로 연다.</li>
 *   <li>/naesintest/app/tp-run·sat-run·tp-review: TOEIC·iBT·어휘·SAT 시험·해설 화면을 앱 모드(tpApp)로 연다(2026-11-24).</li>
 *   <li>/easy/student-app: 원장 — 코드 발급·시험 배정·볼 사람 지정(ADMIN, /easy/**).</li>
 *   <li>/dashboard/exam-results: 원장·지정한 강사 — 새 응시 기록.</li>
 * </ul>
 */
@Controller
public class StudentAppPageController {
  /** 학생 「친구 초대하기」의 카카오톡 공유 창(원장 코디와 같은 공개 JavaScript 키). 비우면 휴대폰 공유·복사로 대신한다. */
  private final String kakaoKey;
  private final TeacherAppNews news;
  private SchoolOrders orders;
  private AcademyStaff staff;
  private AcademyStudents students;

  @Autowired(required = false)
  void setStaff(AcademyStaff staff) {
    this.staff = staff;
  }

  @Autowired(required = false)
  void setStudents(AcademyStudents students) {
    this.students = students;
  }

  @Autowired(required = false)
  void setOrders(SchoolOrders orders) {
    this.orders = orders;
  }

  public StudentAppPageController(@Value("${app.kakao.share.javascript-key:}") String kakaoKey, TeacherAppNews news) {
    this.kakaoKey = kakaoKey == null ? "" : kakaoKey.strip();
    this.news = news;
  }

  /** 학생 앱. 디지털 모의고사와 주소·설치·로그인이 따로다(원장 지시 2026-12-23). */
  @GetMapping("/student")
  public String student(Model model) {
    model.addAttribute("kakaoKey", kakaoKey);
    return "student/app";
  }

  /**
   * 원장용 앱(학생 화면 보기·학생과 이야기). 로그인 전이면 설치 안내를, 설치한 앱(app=1)이면 로그인 창을 보인다
   * (아이폰은 홈 화면 앱의 로그인이 사파리와 따로다).
   */
  @GetMapping("/teacher")
  public String teacher(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam(defaultValue = "false") boolean app,
      HttpServletResponse response, Model model) {
    response.setHeader("Cache-Control", "private, no-store");
    boolean teacher = p != null && ("ADMIN".equals(p.role()) || "TUTOR".equals(p.role()));
    if (p == null && app) return "redirect:/?login=required&returnUrl=%2Fteacher%3Fapp%3D1";
    model.addAttribute("teacher", teacher);
    model.addAttribute("signedIn", p != null);
    model.addAttribute("menu", menu(teacher ? p : null));
    model.addAttribute("news", news.current().orElse(null));
    model.addAttribute("orders", orders != null && p != null && "ADMIN".equals(p.role()) ? orders.waitingCount() : 0);
    model.addAttribute("joining", students != null && teacher && menu(p).owner() ? students.waiting(p) : 0);
    return "student/teacher";
  }

  /** 원장·강사 앱의 출결·수납 화면. 로그인이 풀렸거나 학생 계정이면 앱 첫 화면으로 보낸다. */
  @GetMapping({"/teacher/attendance", "/teacher/tuition"})
  public String teacherDay(@AuthenticationPrincipal AuthenticatedPrincipal p, HttpServletRequest request, HttpServletResponse response, Model model) {
    response.setHeader("Cache-Control", "private, no-store");
    if (p == null || !("ADMIN".equals(p.role()) || "TUTOR".equals(p.role()))) return "redirect:/teacher";
    boolean tuition = request.getRequestURI().endsWith("/tuition");
    if (tuition ? !menu(p).tuition() : !menu(p).attendance()) return "redirect:/teacher";
    model.addAttribute("tuition", tuition);
    return "student/teacher_day";
  }

  /** 초대받은 선생님에게는 원장이 켠 단추만 보인다. 장부는 원장만. */
  private AcademyStaff.Menu menu(AuthenticatedPrincipal p) {
    return staff == null || p == null ? new AcademyStaff.Menu(true, true, true) : staff.menu(p);
  }

  /** 원장 화면 주소와 섞어 친 때(2026-12-23 실제로 404가 났다)도 학생 앱으로 보낸다. */
  @GetMapping("/easy/student")
  public String mistypedStudent() {
    return "redirect:/student";
  }

  /** 디지털 모의고사 시험 목록. 「시험만 보기」로 온 때만 열고, 예전 주소·아이콘은 학생 앱으로 보낸다. */
  @GetMapping("/naesintest/app")
  public String exams(@RequestParam(required = false) String exams) {
    return "1".equals(exams) ? "naesintest/app" : "redirect:/student";
  }

  /** 예전 학생 코디 주소. */
  @GetMapping("/naesintest/app/codi")
  public String oldStudent(HttpServletRequest request) {
    return "redirect:/student" + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
  }

  @GetMapping("/easy/student-codi")
  public String codiReport() {
    return "easy/student_codi";
  }

  @GetMapping("/naesintest/app/run")
  public String run(Model model) {
    model.addAttribute("ntApp", true);
    return "naesintest/run";
  }

  /** 단원을 골라 코디와 한 문제씩 푸는 화면. */
  @GetMapping("/naesintest/app/practice")
  public String practice() {
    return "naesintest/practice";
  }

  /** 토플·SAT 세트를 골라 푸는 화면. */
  @GetMapping("/naesintest/app/global")
  public String globalTests() {
    return "naesintest/global";
  }

  @GetMapping("/naesintest/app/review")
  public String review(Model model) {
    model.addAttribute("ntApp", true);
    return "naesintest/review";
  }

  /** TOEIC·iBT·어휘 시험 화면(testprep/run)을 앱 모드로. */
  @GetMapping("/naesintest/app/tp-run")
  public String tpRun(Model model) {
    model.addAttribute("tpApp", true);
    return "testprep/run";
  }

  /** Digital SAT 시험 화면을 앱 모드로. */
  @GetMapping("/naesintest/app/sat-run")
  public String satRun(Model model) {
    model.addAttribute("tpApp", true);
    return "testprep/sat_run";
  }

  /** TOEIC·iBT·어휘·SAT 해설 화면을 앱 모드로. */
  @GetMapping("/naesintest/app/tp-review")
  public String tpReview(Model model) {
    model.addAttribute("tpApp", true);
    return "testprep/review";
  }

  @GetMapping("/easy/student-app")
  public String manage() {
    return "easy/student_app";
  }

  @GetMapping("/dashboard/exam-results")
  public String results() {
    return "dashboard_exam_results";
  }
}
