package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import java.util.List;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/**
 * 예비 고1 학교별 출제 경향과 별책 부록(무료, 로그인 없이). 파일은 {@link StudyClips}의 {@code grade1-{code}.pdf|.mp4}이고,
 * 서버에 올라온 것만 화면에 나온다. 그래서 다음 호는 배포 없이 파일만 올리면 된다.
 */
@Controller
@RequiredArgsConstructor
public class Grade1SchoolController {
  static final String BASE = "/study/high/grade1";

  public record Item(String code, String name, String about) {}

  static final Item TREND = new Item("trend", "강남권 22개 고등학교 출제 경향", "2026년 고1 시험 · 4쪽");
  static final Item FIRST = new Item("first-exam", "고1 첫 시험 1회", "공부법 5쪽과 국어·영어·수학 30문항, 해설");
  static final List<Item> SUPPLEMENTS = List.of(
      supplement(1, "압구정고·현대고"), supplement(2, "숙명여고·경기여고"), supplement(3, "은광여고·진선여고"),
      supplement(4, "단대부고·중대부고"), supplement(5, "개포고·중동고"), supplement(6, "경기고·영동고"),
      supplement(7, "휘문고·중산고"), supplement(8, "강남구 공통"));
  static final List<Item> VIDEOS = List.of(new Item("apgujeong-english", "압구정고 영어", ""),
      new Item("hyundai-math", "현대고 수학", ""), new Item("hyundai-korean", "현대고 국어", ""));

  private final StudyClips clips;

  @GetMapping(BASE)
  public String list(Model model) {
    model.addAttribute("trend", ready(List.of(TREND), ".pdf"));
    model.addAttribute("books", ready(Stream.concat(Stream.of(FIRST), SUPPLEMENTS.stream()).toList(), ".pdf"));
    model.addAttribute("videos", ready(VIDEOS, ".mp4"));
    return "public/study/high_grade1";
  }

  @GetMapping(BASE + "/{code}.pdf")
  public ResponseEntity<Resource> pdf(@PathVariable("code") String code) {
    var item = find(Stream.concat(Stream.of(TREND, FIRST), SUPPLEMENTS.stream()), code);
    return WatchPage.pdf(clips.get(file(item, ".pdf")), "예비 고1 " + item.name() + ".pdf");
  }

  @GetMapping(BASE + "/{code}/video")
  public String watch(@PathVariable("code") String code, Model model) {
    var item = find(VIDEOS.stream(), code);
    clips.get(file(item, ".mp4"));
    return WatchPage.show(model, item.name() + " 시험 유형", BASE + "/" + code + "/video.mp4", null, List.of(),
        new WatchPage.Link("← 학교별 자료", BASE), null);
  }

  @GetMapping(BASE + "/{code}/video.mp4")
  public ResponseEntity<Resource> video(@PathVariable("code") String code) {
    return WatchPage.video(clips.get(file(find(VIDEOS.stream(), code), ".mp4")));
  }

  private List<Item> ready(List<Item> items, String type) {
    return items.stream().filter(item -> clips.has(file(item, type))).toList();
  }

  private static String file(Item item, String type) {
    return "grade1-" + item.code() + type;
  }

  private static Item supplement(int no, String schools) {
    return new Item("supplement-" + no, "별책 부록 " + no + "호 " + schools, "국어·영어·수학·탐구 40문항과 해설");
  }

  private static Item find(Stream<Item> items, String code) {
    return items.filter(item -> item.code().equals(code)).findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }
}
