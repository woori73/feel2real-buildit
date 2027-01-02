package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 고3 영어 수능특강 내신 영상과 요약본 견본(13강 4번 지문 하나). 지문 전체가 나오므로 로그인한 회원만 본다
 * ({@code /wiki/**}는 SecurityConfig가 회원에게만 연다). 파일은 저장소가 아니라 {@link StudyClips}에 있다.
 */
@Controller
@RequiredArgsConstructor
public class HighEnglishController {
  static final String BASE = "/wiki/high-english/13-4";
  static final String VIDEO = "high-english-13-4.mp4";
  static final String SUMMARY = "high-english-13-4.pdf";

  private final StudyClips clips;

  /** 앞서 알린 주소. */
  @GetMapping({"/study/high/english/video", "/study/high/english/summary.pdf"})
  public String moved() {
    return "redirect:" + BASE;
  }

  @GetMapping(BASE)
  public String watch(Model model) {
    return WatchPage.show(model, "수능특강 영어 13강 4번 내신 영상", BASE + "/video.mp4", "/images/high/english-car.webp",
        List.of(new WatchPage.Link("요약본 1쪽 보기", BASE + "/summary.pdf"), new WatchPage.Link("변형문제 견본", "/study/high#questions")),
        new WatchPage.Link("← 고등 강의", StudyRoomController.HIGH.path()), null);
  }

  @GetMapping(BASE + "/video.mp4")
  public ResponseEntity<Resource> video() {
    return WatchPage.video(clips.get(VIDEO));
  }

  @GetMapping(BASE + "/summary.pdf")
  public ResponseEntity<Resource> summary() {
    return WatchPage.pdf(clips.get(SUMMARY), "수능특강 영어 13강 4번 요약본.pdf");
  }
}
