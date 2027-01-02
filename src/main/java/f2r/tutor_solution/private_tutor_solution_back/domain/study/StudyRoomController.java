package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 홈 「별빛포구」에서 들어가는 쪽. 홈에 길게 이어지던 강의·토플·SAT 칸을 옮긴 것이라 글은 {@code public/study/room.html} 한 파일에 있고,
 * {@link Room#id()}와 같은 칸 하나만 그린다.
 */
@Controller
public class StudyRoomController {
  public static final Room HIGH = new Room("high", "/study/high/ebs", "고3 EBS 수능특강 자료",
      "고3 EBS 수능특강 해설지, 워크북, 변형문제와 내신 영상. 1~3강 해설지는 무료입니다.");
  public static final Room LECTURE = new Room("lecture", "/study/middle/math", "중등 수학 강의",
      "막힌 단원을 누르면 먼저 볼 단원과 이어지는 단원, 무료 강의가 나옵니다.");
  public static final Room TOEFL = new Room("middle-ibt", "/study/middle/toefl", "중학생 토플 준비",
      "중학교 단원과 이어지는 토플 소재, 영역별 점수 전략, 학년별 학습 플랜과 1분 영상 22편.");
  public static final Room SAT_AP = new Room("high-sat-ap", "/study/high/sat-ap", "고등학생 SAT·AP 준비",
      "고등학교 단원과 이어지는 SAT·AP, 배운 과목에 맞춘 공부 순서.");
  public static final List<Room> ROOMS = List.of(HIGH, LECTURE, TOEFL, SAT_AP);

  /** @param id 옮겨 온 칸의 아이디(예전 홈 주소의 # 뒤와 같다) */
  public record Room(String id, String path, String title, String about) {}

  @GetMapping("/study/high/ebs")
  public String high(Model model) {
    return show(HIGH, model);
  }

  @GetMapping("/study/middle/math")
  public String lecture(Model model) {
    return show(LECTURE, model);
  }

  @GetMapping("/study/middle/toefl")
  public String toefl(Model model) {
    return show(TOEFL, model);
  }

  @GetMapping("/study/high/sat-ap")
  public String satAp(Model model) {
    return show(SAT_AP, model);
  }

  private static String show(Room room, Model model) {
    model.addAttribute("room", room);
    return "public/study/room";
  }
}
