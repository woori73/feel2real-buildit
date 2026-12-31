package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyPackController;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppPrincipals;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudyPackAppExams;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 재원생 앱 자료 보기(원장 지시 2026-12-24): 배정받은 학원 예상문제의 해설서와 문제지. 로그인한 학생 본인에게 배정된 것만 연다. */
@RestController
@RequestMapping("/api/naesintest/app/packs")
@RequiredArgsConstructor
public class StudentPackController {
  private final StudentAppCodeService codes;
  private final StudyPackAppExams packs;

  @GetMapping
  public List<StudyPackAppExams.Sheet> list(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    StudentAppCode me = me(p);
    return packs.sheets(me.getBusinessId(), me.getStudentId());
  }

  @GetMapping("/{packId}")
  public ResponseEntity<byte[]> guide(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String packId) {
    StudentAppCode me = me(p);
    return StudyPackController.page(packs.sheet(me.getBusinessId(), me.getStudentId(), packId, false));
  }

  @GetMapping("/{packId}/workbook")
  public ResponseEntity<byte[]> workbook(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String packId) {
    StudentAppCode me = me(p);
    return StudyPackController.page(packs.sheet(me.getBusinessId(), me.getStudentId(), packId, true));
  }

  private StudentAppCode me(AuthenticatedPrincipal p) {
    if (!StudentAppPrincipals.is(p)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "초대 링크로 들어와 주세요.");
    return codes.activeSession(StudentAppPrincipals.codeId(p), StudentAppPrincipals.studentId(p))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "초대 링크로 다시 들어와 주세요."));
  }
}
