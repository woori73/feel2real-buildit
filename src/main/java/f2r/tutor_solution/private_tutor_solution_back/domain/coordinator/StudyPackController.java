package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 해설서, 워크북·기출예상문제지 완성본 화면. 로그인한 학원 원장이 자기 학원 것만 열어 인쇄한다. */
@RestController
@RequiredArgsConstructor
public class StudyPackController {
  // 학원이 보낸 글이 들어 있는 화면이라 사이트 쿠키·화면과 떼어 놓는다. 글자 맞춤과 인쇄만 된다.
  static final String CSP = "sandbox allow-scripts allow-modals; default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; font-src data:";
  private final StudyPackService packs;

  @GetMapping(StudyPackService.PATH + "{packId}")
  public ResponseEntity<byte[]> guide(@PathVariable String packId, @AuthenticationPrincipal AuthenticatedPrincipal p) {
    return page(packs.html(p, packId, false));
  }

  @GetMapping(StudyPackService.PATH + "{packId}/workbook")
  public ResponseEntity<byte[]> workbook(@PathVariable String packId, @AuthenticationPrincipal AuthenticatedPrincipal p) {
    return page(packs.html(p, packId, true));
  }

  @GetMapping(StudyPackService.PATH + "{packId}/exam.hwpx")
  public ResponseEntity<byte[]> examHwpx(@PathVariable String packId, @AuthenticationPrincipal AuthenticatedPrincipal p) {
    return file(p, packId, false);
  }

  @GetMapping(StudyPackService.PATH + "{packId}/answer.hwpx")
  public ResponseEntity<byte[]> answerHwpx(@PathVariable String packId, @AuthenticationPrincipal AuthenticatedPrincipal p) {
    return file(p, packId, true);
  }

  /** 조판 검사에 걸리면 어긋난 파일 대신 이유를 보여 준다. */
  private ResponseEntity<byte[]> file(AuthenticatedPrincipal p, String packId, boolean answer) {
    try {
      var made = packs.hwpx(p, packId, answer).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      return ResponseEntity.ok()
          .contentType(MediaType.parseMediaType("application/hwp+zip"))
          .cacheControl(CacheControl.noStore().cachePrivate())
          .header("Content-Disposition", ContentDisposition.attachment().filename(made.name(), StandardCharsets.UTF_8).build().toString())
          .header("X-Content-Type-Options", "nosniff")
          .body(made.bytes());
    } catch (IllegalArgumentException e) {
      return ResponseEntity.unprocessableEntity().contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
          .body(("한글 파일을 만들지 않았습니다.\n" + e.getMessage()).getBytes(StandardCharsets.UTF_8));
    }
  }

  /** 재원생 앱의 자료 보기(StudentPackController)도 같은 보안 머리로 보낸다. */
  public static ResponseEntity<byte[]> page(java.util.Optional<String> html) {
    return ResponseEntity.ok()
        .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
        .cacheControl(CacheControl.noStore().cachePrivate())
        .header("Content-Security-Policy", CSP)
        .header("X-Content-Type-Options", "nosniff")
        .body(html.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)).getBytes(StandardCharsets.UTF_8));
  }
}
