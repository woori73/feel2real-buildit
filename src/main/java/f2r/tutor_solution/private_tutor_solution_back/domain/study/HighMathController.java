package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/**
 * 고3 수학 대단원 마무리(무료). 목록과 첫 단원 PDF는 로그인 없이, 나머지 단원 PDF는 로그인 회원이 받는다.
 *
 * <p>파일은 {@code resources/highmath/{단원}-{종류}.pdf}. 단원을 더할 때는 {@link #GROUPS}와 파일 셋을 함께 넣는다.
 */
@Controller
public class HighMathController {
  public record Unit(String code, String name) {
    /** {@code /wiki/**}는 SecurityConfig가 로그인 회원에게만 연다(비로그인은 로그인 뒤 이 주소로 돌아온다). */
    public String base() {
      return (FREE.equals(code) ? "/study/high/math/" : "/wiki/high-math/") + code + "/";
    }

    public boolean hasVideo() {
      return VIDEOS.contains(code);
    }
  }

  public record Group(String name, List<Unit> units) {}

  static final String FREE = "explog";
  /** 전략 영상이 있는 단원. 파일은 {@code resources/highmath/{단원}.mp4}, 첫 그림은 {@code images/high/math-v-{단원}.webp}. */
  static final Set<String> VIDEOS = Set.of(FREE, "trig", "seq", "limit1");
  static final Map<String, String> KINDS = Map.of("question", "문제지", "answer", "해설지", "again", "비슷한 문제");
  static final List<Group> GROUPS = List.of(
      new Group("대수", List.of(new Unit(FREE, "지수함수와 로그함수"), new Unit("trig", "삼각함수"), new Unit("seq", "수열"))),
      new Group("미적분Ⅰ", List.of(new Unit("limit1", "함수의 극한과 연속 1"), new Unit("limit2", "함수의 극한과 연속 2"),
          new Unit("diff", "미분"), new Unit("int", "적분"))),
      new Group("확률과 통계", List.of(new Unit("count", "경우의 수"), new Unit("prob", "확률"), new Unit("stat", "통계"))));

  @GetMapping("/study/high/math")
  public String list(Model model) {
    model.addAttribute("groups", GROUPS);
    model.addAttribute("free", FREE);
    return "public/study/high_math";
  }

  @GetMapping("/study/high/math/" + FREE + "/{kind}.pdf")
  public ResponseEntity<Resource> free(@PathVariable("kind") String kind) {
    return file(FREE, kind);
  }

  @GetMapping("/wiki/high-math/{unit}/{kind}.pdf")
  public ResponseEntity<Resource> member(@PathVariable("unit") String unit, @PathVariable("kind") String kind) {
    return file(unit, kind);
  }

  @GetMapping("/study/high/math/" + FREE + "/video")
  public String freeWatch(Model model) {
    return watch(FREE, model);
  }

  @GetMapping("/study/high/math/" + FREE + "/video.mp4")
  public ResponseEntity<Resource> freeVideo() {
    return video(FREE);
  }

  @GetMapping("/wiki/high-math/{unit}/video")
  public String watch(@PathVariable("unit") String code, Model model) {
    Unit unit = videoUnit(code);
    var files = List.of(new WatchPage.Link("문제지", unit.base() + "question.pdf"),
        new WatchPage.Link("해설지", unit.base() + "answer.pdf"), new WatchPage.Link("비슷한 문제", unit.base() + "again.pdf"));
    return WatchPage.show(model, unit.name() + " 전략 영상", unit.base() + "video.mp4", "/images/high/math-v-" + code + ".webp",
        files, new WatchPage.Link("← 모든 단원 보기", "/study/high/math"), null);
  }

  @GetMapping("/wiki/high-math/{unit}/video.mp4")
  public ResponseEntity<Resource> video(@PathVariable("unit") String code) {
    return WatchPage.video("highmath/" + videoUnit(code).code() + ".mp4");
  }

  private static Unit videoUnit(String code) {
    Unit unit = unit(code);
    if (!unit.hasVideo()) throw notFound();
    return unit;
  }

  private static Unit unit(String code) {
    return GROUPS.stream().flatMap(g -> g.units().stream()).filter(u -> u.code().equals(code)).findFirst()
        .orElseThrow(HighMathController::notFound);
  }

  private static ResponseEntity<Resource> file(String code, String kind) {
    Unit unit = unit(code);
    if (!KINDS.containsKey(kind)) throw notFound();
    String name = "고3 수학 " + unit.name() + " " + KINDS.get(kind) + ".pdf";
    return WatchPage.pdf("highmath/" + code + "-" + kind + ".pdf", name);
  }

  private static ResponseStatusException notFound() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "자료를 찾을 수 없습니다.");
  }
}
