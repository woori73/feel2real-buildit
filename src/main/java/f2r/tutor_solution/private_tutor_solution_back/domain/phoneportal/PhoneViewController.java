package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 아이폰 「화면 공유」: 본인이 켠 동안 본인 화면만 받는다. 파일·DB에 남기지 않는다. */
@RestController
class PhoneViewController {
  static final int MAX_PICTURE = 1024 * 1024;

  private final PhoneView view;

  PhoneViewController(PhoneView view) {
    this.view = view;
  }

  @PostMapping(value = "/api/codi/phone/view", consumes = "image/jpeg")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void add(@AuthenticationPrincipal AuthenticatedPrincipal principal, @RequestBody byte[] picture,
      @RequestParam(defaultValue = "false") boolean same) {
    if (picture.length < 3 || picture.length > MAX_PICTURE || (picture[0] & 0xff) != 0xff || (picture[1] & 0xff) != 0xd8)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    view.add(principal.userId(), picture, same);
  }

  @DeleteMapping("/api/codi/phone/view")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void stop(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    view.stop(principal.userId());
  }
}
