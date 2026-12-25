package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtProperties;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.MemberStudents;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 회원용 학생 앱에 들어가기. 홈페이지 로그인으로만 부르고(비로그인 401), 들어간 뒤에는 학생 앱 로그인(STUDENT_APP)으로 쓴다. */
@RestController
@RequestMapping("/api/member-app")
@RequiredArgsConstructor
public class MemberAppController {
  private final MemberStudents members;
  private final JwtTokenProvider tokenProvider;
  private final JwtProperties jwtProperties;

  public record Start(String school, int grade) {}

  @GetMapping
  public ResponseEntity<Map<String, Object>> profile(@AuthenticationPrincipal AuthenticatedPrincipal me) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(members.profile(me.userId()));
  }

  @PostMapping("/start")
  public Map<String, Object> start(@AuthenticationPrincipal AuthenticatedPrincipal me, @RequestBody Start body, HttpServletResponse response) {
    StudentAppController.startSession(members.start(me.userId(), body.school(), body.grade()), tokenProvider, jwtProperties, response);
    return Map.of("ok", true);
  }
}
