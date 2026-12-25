package f2r.tutor_solution.private_tutor_solution_back.domain.landing.controller;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 코디 앱 내려받기(원장 지시 2026-12-22: 구글 플레이가 받지 않는 화면 조작 기능은 F2R에서 내려받아 쓴다).
 * 설치 파일은 정식 서명된 공개 릴리스의 최신본이고, 주소는 늘 F2R 주소 하나로 안내한다.
 */
@Controller
public class CodiAppDownloadController {
  private final URI apk;
  private final URI pc;
  private final URI member;
  private final URI memberHands;

  CodiAppDownloadController(@Value(
      "${buildit.codi-app.apk-url:https://github.com/woori73/feel2real-buildit/releases/download/codi-app/codi.apk}") String apkUrl, @Value(
      "${buildit.codi-pc.zip-url:https://github.com/woori73/feel2real-buildit/releases/download/codi-pc/CodiPC.zip}") String pcUrl, @Value(
      "${buildit.codi-app.member-apk-url:https://github.com/woori73/feel2real-buildit/releases/download/newstart-app/codi.apk}") String memberUrl, @Value(
      "${buildit.codi-app.member-hands-apk-url:https://github.com/woori73/feel2real-buildit/releases/download/newstart-hands-app/codi.apk}") String memberHandsUrl) {
    this.apk = URI.create(apkUrl);
    this.pc = URI.create(pcUrl);
    this.member = URI.create(memberUrl);
    this.memberHands = URI.create(memberHandsUrl);
  }

  @GetMapping("/download/codi")
  String page() {
    return "public/codi_download";
  }

  @GetMapping("/download/codi.apk")
  ResponseEntity<Void> file() {
    return latest(apk);
  }

  /** 회원용 「F2R 채무조정」 앱. 운영자앱 「코디」와 이름·아이콘·받는 곳이 다르다(원장 2026-12-25). */
  @GetMapping("/download/newstart")
  String memberPage() {
    return "public/newstart_download";
  }

  @GetMapping("/download/newstart.apk")
  ResponseEntity<Void> memberFile() {
    return latest(member);
  }

  /** 코디 손을 원하는 회원만 받는 앱. 같은 앱이라 위에 덮어 설치된다(원장 2026-12-25). */
  @GetMapping("/download/newstart-hands")
  String memberHandsPage() {
    return "public/newstart_hands_download";
  }

  @GetMapping("/download/newstart-hands.apk")
  ResponseEntity<Void> memberHandsFile() {
    return latest(memberHands);
  }

  @GetMapping("/download/codi-pc")
  String pcPage() {
    return "public/codi_pc_download";
  }

  @GetMapping("/download/codi-pc.zip")
  ResponseEntity<Void> pcFile() {
    return latest(pc);
  }

  private static ResponseEntity<Void> latest(URI file) {
    return ResponseEntity.status(HttpStatus.FOUND).location(file).header("Cache-Control", "no-store").build();
  }
}
