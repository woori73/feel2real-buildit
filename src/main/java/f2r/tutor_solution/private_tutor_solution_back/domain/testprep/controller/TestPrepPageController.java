package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * TESTPREP 3단계 — 화면 진입 SSR 컨트롤러. `/testprep` 하위만 노출하며feel2real `/home`·BuildIt 페이지는 건드리지 않는다.
 * 인증은 기존 feel2real SSO(ACCESS_TOKEN 쿠키)를 그대로 사용하므로 별도 로그인·dev-login 로직이 없다.
 */
@Controller
public class TestPrepPageController {

  private static final String SSO_LOGIN = "/login";

  @GetMapping("/testprep")
  public String home(Model model) {
    model.addAttribute("tpCanonical", "https://feel2real.co.kr/testprep");
    model.addAttribute("pageActive", "home");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/home";
  }

  @GetMapping("/testprep/practice")
  public String practice(Model model) {
    model.addAttribute("kind", "PRACTICE");
    model.addAttribute("pageActive", "practice");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/catalog";
  }

  @GetMapping("/testprep/vocab")
  public String vocab(Model model) {
    model.addAttribute("kind", "VOCAB");
    model.addAttribute("pageActive", "vocab");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/catalog";
  }

  @GetMapping("/testprep/guide")
  public String guide(Model model) {
    model.addAttribute("pageActive", "guide");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/guide";
  }

  /** 2026 개편 iBT 정보 — 시험 구성·점수·성적 발표·접수·일정·올해 출제 경향(공개 안내 요약, 정적 화면). */
  @GetMapping("/testprep/ibt-info")
  public String ibtInfo(Model model) {
    model.addAttribute("pageActive", "info");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/ibt_info";
  }

  @GetMapping("/testprep/run")
  public String run(Model model) {
    model.addAttribute("pageActive", "practice");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/run";
  }

  /** Digital SAT 연습 — 소개·세트 목록. 시험 데이터는 기존 /api/testprep (kind=SAT)를 그대로 쓴다. */
  @GetMapping("/testprep/sat")
  public String sat(Model model) {
    model.addAttribute("kind", "SAT");
    model.addAttribute("pageActive", "sat");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/sat";
  }

  /** SAT·AP 「처음부터」 — 단계 찾기 15문항, 1단계 24차시, 중1 수학 용어 70개. 자료는 정적 파일이다. */
  @GetMapping("/testprep/sat/start")
  public String satStart(Model model) {
    model.addAttribute("pageActive", "sat");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/start";
  }

  /** Digital SAT 시험 화면(전체 화면형). TESTPREP 상단 메뉴 없이 시험 도구만 보인다. */
  @GetMapping("/testprep/sat/run")
  public String satRun(Model model) {
    model.addAttribute("pageActive", "sat");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/sat_run";
  }

  /**
   * TOEIC 연습 — 소개·세트 목록. 시험 데이터는 기존 /api/testprep (kind=TOEIC)를 그대로 쓰고,
   * 시험 화면은 기존 /testprep/run(iBT 응시 화면)을 함께 쓴다.
   */
  @GetMapping("/testprep/toeic")
  public String toeic(Model model) {
    model.addAttribute("kind", "TOEIC");
    model.addAttribute("pageActive", "toeic");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/toeic";
  }

  @GetMapping("/testprep/review")
  public String review(Model model) {
    model.addAttribute("pageActive", "scores");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/review";
  }

  @GetMapping("/testprep/scores")
  public String scores(Model model) {
    model.addAttribute("pageActive", "scores");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/scores";
  }

  @GetMapping("/testprep/learning")
  public String learning(Model model) {
    model.addAttribute("pageActive", "learning");
    model.addAttribute("ssoLoginUrl", SSO_LOGIN);
    return "testprep/learning";
  }
}
