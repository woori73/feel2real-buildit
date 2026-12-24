package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentPracticeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppPrincipals;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 재원생 앱 「코디와 연습」. 로그인한 학생 본인의 기록만 읽고 쓴다. */
@RestController
@RequestMapping("/api/naesintest/app/practice")
@RequiredArgsConstructor
public class StudentPracticeController {
  private final StudentAppCodeService codes;
  private final StudentPracticeService practice;

  public record Request(boolean again, Integer answer, String concept, Integer step) {}

  @GetMapping
  public Map<String, Object> contents(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    var me = me(p);
    return practice.contents(me.getBusinessId(), me.getStudentId());
  }

  @GetMapping("/{topicId}")
  public Map<String, Object> open(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String topicId) {
    var me = me(p);
    return practice.open(me.getBusinessId(), me.getStudentId(), topicId);
  }

  @PostMapping("/{itemId}/answer")
  public Map<String, Object> answer(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String itemId, @RequestBody Request r) {
    var me = me(p);
    return practice.answer(me.getBusinessId(), me.getStudentId(), itemId, r.again(), given(r.answer(), "답을 숫자로 써 줘."));
  }

  @PostMapping("/{itemId}/concept")
  public Map<String, Object> concept(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String itemId, @RequestBody Request r) {
    var me = me(p);
    return practice.concept(me.getBusinessId(), me.getStudentId(), itemId, r.again(), given(r.concept(), "개념을 골라 줘."));
  }

  @PostMapping("/{itemId}/help")
  public Map<String, Object> help(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String itemId, @RequestBody Request r) {
    var me = me(p);
    return practice.help(me.getBusinessId(), me.getStudentId(), itemId, r.again(), given(r.step(), "볼 도움을 골라 줘."));
  }

  private static <T> T given(T value, String message) {
    if (value == null) throw new IllegalArgumentException(message);
    return value;
  }

  private StudentAppCode me(AuthenticatedPrincipal p) {
    if (!StudentAppPrincipals.is(p)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "초대 링크로 들어와 주세요.");
    var me = codes.activeSession(StudentAppPrincipals.codeId(p), StudentAppPrincipals.studentId(p))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "초대 링크로 다시 들어와 주세요."));
    practice.requireOpen(me.getBusinessId(), me.getStudentId());
    return me;
  }
}
