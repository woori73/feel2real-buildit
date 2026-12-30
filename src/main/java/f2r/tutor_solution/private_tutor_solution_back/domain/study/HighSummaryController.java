package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/** 수능특강 국어·수학 내신 요약본 견본. 로그인한 회원이 받는다({@code /wiki/**}). 파일은 {@link StudyClips}에 있다. */
@Controller
@RequiredArgsConstructor
public class HighSummaryController {
  /** 파일 이름(확장자 없이) → 받는 이름. */
  static final Map<String, String> FILES = Map.of(
      "high-korean-wonga", "수능특강 문학 원가·진중음 요약본",
      "high-math-arithmetic", "수능특강 수학Ⅰ 등차수열 요약본");

  private final StudyClips clips;

  @GetMapping("/wiki/high-summary/{name}.pdf")
  public ResponseEntity<Resource> summary(@PathVariable String name) {
    var title = FILES.get(name);
    if (title == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return WatchPage.pdf(clips.get(name + ".pdf"), title + ".pdf");
  }
}
