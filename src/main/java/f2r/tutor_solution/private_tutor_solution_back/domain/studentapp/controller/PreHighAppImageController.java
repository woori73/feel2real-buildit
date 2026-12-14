package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighAppExams;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

/**
 * 재원생 앱에 배정한 예비고1 모의고사 독해 문항 그림(2026-12-12).
 * 주소는 /testprep/img/prehigh/p{부}/r{회차}/{번호}-question|passage.webp이며, /testprep/img/** 규칙대로
 * 로그인 회원과 재원생 앱 코드 로그인(STUDENT_APP)만 연다. 배정용으로 만든 회차의 그림만 내려 준다.
 */
@Controller
public class PreHighAppImageController {
  static final String PREFIX = "/testprep/img/prehigh/";
  private static final MediaType WEBP = MediaType.parseMediaType("image/webp");

  private final PreHighAppExams exams;

  public PreHighAppImageController(PreHighAppExams exams) {
    this.exams = exams;
  }

  @GetMapping(PREFIX + "**")
  public ResponseEntity<byte[]> image(HttpServletRequest request) {
    String uri = request.getRequestURI();
    String path = uri.substring(uri.indexOf(PREFIX) + PREFIX.length());
    byte[] body = exams.image(path);
    if (body == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate()).contentType(WEBP).body(body);
  }
}
