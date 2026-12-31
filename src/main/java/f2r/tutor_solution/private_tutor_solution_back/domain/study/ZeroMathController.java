package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import f2r.tutor_solution.private_tutor_solution_back.domain.study.WatchPage.Link;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/**
 * 「처음부터 수학」 1단계(무료). 시작 확인·커리큘럼과 1회는 로그인 없이, 2회부터는 로그인 회원이 본다.
 *
 * <p>파일은 {@code resources/highzero/{회}.mp4}(영상)와 {@code {회}.pdf}(학습지 2쪽과 정답). 회를 더할 때는
 * {@link #LESSONS}, 파일 둘, 첫 그림({@code images/high/zero-v{회}.webp}), {@code high_zero.html}을 함께 고친다.
 */
@Controller
public class ZeroMathController {
  static final List<String> LESSONS = List.of("음수 더하기와 빼기", "음수 곱하기와 제곱", "분수 계산", "문자가 있는 식",
      "일차방정식", "일차부등식", "연립방정식", "지수법칙과 제곱근", "전개와 인수분해", "이차방정식");

  @GetMapping("/study/high/zero")
  public String list() {
    return "public/study/high_zero";
  }

  @GetMapping("/study/high/zero/start.pdf")
  public ResponseEntity<Resource> start() {
    return WatchPage.pdf("highzero/start.pdf", "처음부터 수학 시작 확인과 커리큘럼.pdf");
  }

  @GetMapping("/study/high/zero/1")
  public String firstWatch(Model model) {
    return watch(1, model);
  }

  @GetMapping("/study/high/zero/1/video.mp4")
  public ResponseEntity<Resource> firstVideo() {
    return video(1);
  }

  @GetMapping("/study/high/zero/1/sheet.pdf")
  public ResponseEntity<Resource> firstSheet() {
    return sheet(1);
  }

  /** {@code /wiki/**}는 SecurityConfig가 로그인 회원에게만 연다(비로그인은 로그인 뒤 이 주소로 돌아온다). */
  @GetMapping("/wiki/high-zero/{no:\\d{1,2}}")
  public String watch(@PathVariable("no") int no, Model model) {
    String base = base(check(no));
    Link next = no < LESSONS.size() ? new Link(no + 1 + "회 보기 →", base(no + 1)) : null;
    return WatchPage.show(model, "처음부터 수학 " + no + "회 " + LESSONS.get(no - 1), base + "/video.mp4",
        "/images/high/zero-v" + no + ".webp", List.of(new Link("학습지 보기", base + "/sheet.pdf")),
        new Link("← 모든 회 보기", "/study/high/zero#lessons"), next);
  }

  @GetMapping("/wiki/high-zero/{no:\\d{1,2}}/video.mp4")
  public ResponseEntity<Resource> video(@PathVariable("no") int no) {
    return WatchPage.video("highzero/" + check(no) + ".mp4");
  }

  @GetMapping("/wiki/high-zero/{no:\\d{1,2}}/sheet.pdf")
  public ResponseEntity<Resource> sheet(@PathVariable("no") int no) {
    return WatchPage.pdf("highzero/" + check(no) + ".pdf", "처음부터 수학 " + no + "회 " + LESSONS.get(no - 1) + ".pdf");
  }

  private static String base(int no) {
    return (no == 1 ? "/study/high/zero/" : "/wiki/high-zero/") + no;
  }

  private static int check(int no) {
    if (no < 1 || no > LESSONS.size()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "자료를 찾을 수 없습니다.");
    return no;
  }
}
