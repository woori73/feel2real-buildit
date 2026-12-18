package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * 「휴대폰 알아보기」 바꾸기·읽기·지우기. 언제나 로그인한 사용자 본인 것만 다룬다(코디를 쓸 수 없는 계정은 403).
 * 저장은 사용자가 동의 카드의 「알아보기」를 눌렀을 때만 코디 앱이 부른다.
 */
@RestController
class CodiPhoneSurveyApi {
  static final String API = "/api/codi/phone-survey";
  private final CodiPhoneSurveys surveys;
  private final CodiAppAccess access;

  CodiPhoneSurveyApi(CodiPhoneSurveys surveys, CodiAppAccess access) {
    this.surveys = surveys;
    this.access = access;
  }

  @GetMapping(API)
  ResponseEntity<CodiPhoneSurveys.View> read(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    access.requireWorkspace(p);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(surveys.read(p.userId()));
  }

  @PutMapping(API)
  ResponseEntity<CodiPhoneSurveys.View> save(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody CodiPhoneSurveySummary.Upload body) {
    access.requireWorkspace(p);
    try {
      return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(surveys.save(p.userId(), body));
    } catch (IllegalArgumentException invalid) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, invalid.getMessage());
    }
  }

  @DeleteMapping(API)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    access.requireWorkspace(p);
    surveys.delete(p.userId());
  }
}
