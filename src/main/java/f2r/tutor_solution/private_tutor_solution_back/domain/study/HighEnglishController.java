package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** 고3 영어 수능특강 요약영상과 요약본 견본(한 강). 로그인 없이 본다. 지문은 싣지 않고 짧은 핵심 표현만 쓴다. */
@Controller
public class HighEnglishController {
  static final String BASE = "/study/high/english/";

  @GetMapping(BASE + "video")
  public String watch(Model model) {
    return WatchPage.show(model, "수능특강 영어 13강 요약영상", BASE + "video.mp4", "/images/high/english-v13.webp",
        List.of(new WatchPage.Link("요약본 2쪽 받기", BASE + "summary.pdf"), new WatchPage.Link("변형문제 견본", "/study/high#questions")),
        new WatchPage.Link("← 고등 강의", "/#high"), null);
  }

  @GetMapping(BASE + "video.mp4")
  public ResponseEntity<Resource> video() {
    return WatchPage.video("highenglish/13.mp4");
  }

  @GetMapping(BASE + "summary.pdf")
  public ResponseEntity<Resource> summary() {
    return WatchPage.pdf("highenglish/13.pdf", "수능특강 영어 13강 요약본.pdf");
  }
}
