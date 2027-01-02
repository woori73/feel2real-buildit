package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/** 수능특강 국어·수학 내신 영상과 요약본 견본. 로그인한 회원이 본다({@code /wiki/**}). 파일은 {@link StudyClips}에 있다. */
@Controller
@RequiredArgsConstructor
public class HighSummaryController {
  static final String BASE = "/wiki/high-summary/";

  /** 견본 하나. {@code poster}는 영상 첫 그림. */
  record Sample(String title, String poster) {}

  /** 파일 이름(확장자 없이) → 견본. 영상은 {@code 이름.mp4}, 요약본은 {@code 이름.pdf}. */
  static final Map<String, Sample> FILES = Map.of(
      "high-korean-wonga", new Sample("수능특강 문학 원가·진중음", "/images/high/korean-wonga.webp"),
      "high-math-arithmetic", new Sample("수능특강 수학Ⅰ 등차수열", "/images/high/math-arithmetic.webp"));

  private final StudyClips clips;

  @GetMapping(BASE + "{name}")
  public String watch(@PathVariable String name, Model model) {
    var sample = find(name);
    return WatchPage.show(model, sample.title() + " 내신 영상", BASE + name + "/video.mp4", sample.poster(),
        List.of(new WatchPage.Link("요약본 1쪽 보기", BASE + name + ".pdf")), new WatchPage.Link("← 고등 강의", StudyRoomController.HIGH.path()), null);
  }

  @GetMapping(BASE + "{name}/video.mp4")
  public ResponseEntity<Resource> video(@PathVariable String name) {
    find(name);
    return WatchPage.video(clips.get(name + ".mp4"));
  }

  @GetMapping(BASE + "{name}.pdf")
  public ResponseEntity<Resource> summary(@PathVariable String name) {
    return WatchPage.pdf(clips.get(name + ".pdf"), find(name).title() + " 요약본.pdf");
  }

  private static Sample find(String name) {
    var sample = FILES.get(name);
    if (sample == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return sample;
  }
}
