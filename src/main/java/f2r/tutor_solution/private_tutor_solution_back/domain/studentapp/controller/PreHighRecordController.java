package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighExamRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighExamRecordService.MyRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService.StudentNote;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * 예비고1 모의고사 내 응시 기록(2026-12-12). 학원에 연결된 학생 회원이 자기 기록만 본다.
 * 해설 화면은 내신 해설(naesintest/review)을 그대로 쓰고, 선생님 점검(오답 이유·메모·점검 완료)은 읽기만 한다.
 * 남의 기록·없는 기록은 404다. 경로는 로그인 회원(STUDENT·TUTOR·ADMIN)만 연다(SecurityConfig /naesintest/**).
 */
@Controller
public class PreHighRecordController {

  static final String API = "/api/naesintest/pre-high/records";

  private final PreHighExamRecordService records;
  private final StudentExamReviewService reviews;

  public PreHighRecordController(PreHighExamRecordService records, StudentExamReviewService reviews) {
    this.records = records;
    this.reviews = reviews;
  }

  /** 내 예비고1 기록(최근 순). 학원에 연결되지 않은 회원은 빈 목록. */
  @GetMapping(API)
  @ResponseBody
  public ResponseEntity<List<MyRecord>> list(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(records.myRecords(p));
  }

  /** 내 기록의 해설(내 답 ✘·정답 ✔·해설, 그림 포함). */
  @GetMapping(API + "/{resultId}/review")
  @ResponseBody
  public ResponseEntity<ReviewView> review(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long resultId) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(records.review(records.myResult(p, resultId), true));
  }

  /** 선생님이 남긴 점검(읽기 전용). */
  @GetMapping(API + "/{resultId}/checks")
  @ResponseBody
  public ResponseEntity<List<StudentNote>> checks(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable Long resultId) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(reviews.preHighNotes(p, resultId));
  }

  /** 해설 화면: /naesintest/pre-high/records/{resultId}?q=문항번호. */
  @GetMapping("/naesintest/pre-high/records/{resultId}")
  public String page(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long resultId, Model model) {
    records.myResult(p, resultId);
    model.addAttribute("reviewApi", API + "/" + resultId + "/review");
    model.addAttribute("notesApi", API + "/" + resultId + "/checks");
    model.addAttribute("backUrl", "/naesintest/pre-high");
    return "naesintest/review";
  }
}
