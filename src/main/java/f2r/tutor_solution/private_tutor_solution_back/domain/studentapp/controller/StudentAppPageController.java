package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 재원생 앱 화면(빈 틀 — 데이터는 API가 권한을 확인해 준다).
 * <ul>
 *   <li>/naesintest/app/codi: F2R 학원 전용 코디(초대 링크로 들어온 학생의 첫 화면, 2026-12-26 파일럿).</li>
 *   <li>/easy/student-codi: 원장 — 학원 전용 코디 주간 리포트·제안 반영·보호자 서면 동의.</li>
 *   <li>/naesintest/app: 학생 앱 첫 화면(코드 로그인 → 배정된 시험·내 기록). 설치용 manifest는 원장 앱과 따로.</li>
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

  public StudentAppPageController(@Value("${app.kakao.share.javascript-key:}") String kakaoKey) {
    this.kakaoKey = kakaoKey == null ? "" : kakaoKey.strip();
  }

  @GetMapping("/naesintest/app")
  public String app() {
    return "naesintest/app";
  }

  @GetMapping("/naesintest/app/codi")
  public String codi(Model model) {
    model.addAttribute("kakaoKey", kakaoKey);
    return "naesintest/codi";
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
