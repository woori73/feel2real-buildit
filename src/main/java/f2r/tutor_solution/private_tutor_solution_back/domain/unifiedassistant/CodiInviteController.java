package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 나만의 초대 링크 /i/{code} 와 초대 화면 API. */
@RestController
class CodiInviteController {
  static final String COOKIE = "f2r_codi_invite";
  static final String LANDING = "/?from=codi-invite";
  static final String API = "/api/dashboard/codi-agent/invite";
  private final CodiInviteService invites;
  private final CodiAppAccess access;
  private final Clock clock;

  @Autowired
  CodiInviteController(CodiInviteService invites, CodiAppAccess access) {
    this(invites, access, Clock.system(ZoneId.of("Asia/Seoul")));
  }

  CodiInviteController(CodiInviteService invites, CodiAppAccess access, Clock clock) {
    this.invites = invites;
    this.access = access;
    this.clock = clock;
  }

  /** 초대 링크: 코디 소개 첫 화면으로 보내고, 가입이 끝날 때까지 코드를 쿠키(30일)에 둔다. 없는 코드는 쿠키 없이 보낸다. */
  @GetMapping("/i/{code}")
  ResponseEntity<Void> open(@PathVariable String code, HttpServletRequest request) {
    ResponseEntity.BodyBuilder redirect = ResponseEntity.status(HttpStatus.FOUND)
        .header(HttpHeaders.LOCATION, LANDING).cacheControl(CacheControl.noStore());
    if (!invites.exists(code)) return redirect.build();
    ResponseCookie cookie = ResponseCookie.from(COOKIE, code + "." + clock.instant().getEpochSecond())
        .path("/").httpOnly(true).secure(request.isSecure()).sameSite("Lax")
        .maxAge(Duration.ofDays(CodiInviteService.WINDOW.toDays())).build();
    return redirect.header(HttpHeaders.SET_COOKIE, cookie.toString()).build();
  }

  /** path는 /i/{code}. 주소 앞부분(https://…)은 화면이 location.origin으로 붙인다(프록시 뒤에서도 맞게). */
  record InviteView(String path, long joined) {}

  /** 초대 화면: 내 링크와 실제 가입 수만. 가입한 사람 이름·연락처는 없다. */
  @GetMapping(API)
  ResponseEntity<InviteView> mine(@AuthenticationPrincipal AuthenticatedPrincipal owner) {
    access.requireAcademy(owner);
    CodiInviteService.MyInvite mine = invites.mine(owner.userId());
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new InviteView(mine.path(), mine.joined()));
  }

  static void clear(HttpServletRequest request, HttpServletResponse response) {
    response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, "").path("/").httpOnly(true)
        .secure(request.isSecure()).sameSite("Lax").maxAge(0).build().toString());
  }
}
