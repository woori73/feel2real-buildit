package f2r.tutor_solution.private_tutor_solution_back.domain.user.applogin;

import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.google.GoogleEnrollment;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.kakao.KakaoMembers;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import jakarta.servlet.http.HttpServletResponse;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 휴대폰 기본 로그인(원장 2026-12-16: 「사용자가 코디 휴대폰에서 간편 로그인이 안 되면 근본이 무너진다」).
 * 코디 앱이 구글(휴대폰 계정 고르기)·카카오(카카오톡) 기본 로그인으로 받은 확인값을 앱 화면에서 그대로 보낸다 →
 * 서버가 그 회사에 확인하고, 홈페이지 간편 로그인과 같은 계정 찾기·가입으로 이 화면에 1년 로그인한다. 크롬을 거치지 않는다.
 */
@RestController
public class NativeLoginController {
  static final String EXISTING = "이 구글 이메일로 이미 가입한 계정이 있어요. 그 계정으로 로그인한 뒤 구글을 연결해 주세요.";
  static final String FAILED = "로그인 확인에 실패했어요. 다시 눌러 주세요.";

  private final NativeLoginChecks checks;
  private final org.springframework.beans.factory.ObjectProvider<GoogleEnrollment> googleProvider;
  private final KakaoMembers kakao;
  private final JwtTokenProvider tokens;
  private final CookieUtil cookies;
  private final AdminSessionValidator admins;
  private final String kakaoNativeKey;

  public NativeLoginController(NativeLoginChecks checks, org.springframework.beans.factory.ObjectProvider<GoogleEnrollment> google, KakaoMembers kakao,
      JwtTokenProvider tokens, CookieUtil cookies, AdminSessionValidator admins,
      @Value("${f2r.kakao.native-app-key:${KAKAO_NATIVE_APP_KEY:}}") String kakaoNativeKey) {
    this.checks = checks;
    this.googleProvider = google;
    this.kakao = kakao;
    this.tokens = tokens;
    this.cookies = cookies;
    this.admins = admins;
    this.kakaoNativeKey = kakaoNativeKey == null ? "" : kakaoNativeKey.strip();
  }

  /** 앱이 기본 로그인을 열 때 쓰는 공개 값(구글 웹 클라이언트 ID·카카오 네이티브 앱 키, 둘 다 비밀 아님). 없으면 빈 값 → 앱은 예전 방식. */
  @GetMapping("/auth/app-login/native/config")
  public ResponseEntity<Map<String, Object>> config() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("google", checks.googleClientId());
    body.put("kakao", kakaoNativeKey);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }

  public record Input(String provider, String token) {}

  @PostMapping("/auth/app-login/native")
  public ResponseEntity<Map<String, Object>> login(@RequestBody Input input, HttpServletResponse res) {
    String provider = input == null || input.provider() == null ? "" : input.provider().toLowerCase(Locale.ROOT);
    User user;
    try {
      user = switch (provider) {
        case "google" -> googleUser(input.token());
        case "kakao" -> kakaoUser(input.token());
        default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, FAILED);
      };
    } catch (ResponseStatusException e) {
      String message = e.getStatusCode() == HttpStatus.CONFLICT ? EXISTING : FAILED;
      return ResponseEntity.status(e.getStatusCode()).cacheControl(CacheControl.noStore()).body(Map.of("message", message));
    }
    issue(user, res);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("next", "/codi"));
  }

  private User googleUser(String token) {
    // 구글 가입은 google-accounts 설정이 켜진 서버에서만(홈페이지 구글 로그인과 같음).
    GoogleEnrollment google = googleProvider.getIfAvailable();
    if (google == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, FAILED);
    var found = checks.google(token).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, FAILED));
    var linked = google.linked(found.sub());
    if (linked.isPresent()) return linked.get();
    // 홈페이지 「구글 간편 로그인」과 같은 처음 가입(일반 회원). 같은 이메일의 기존 계정이 있으면 409(홈페이지와 같음).
    var id = new GoogleEnrollment.Identity(found.sub(), found.email().strip().toLowerCase(Locale.ROOT), null);
    var general = new GoogleEnrollment.Form("general", null, null, null, null, null, null, null);
    try {
      return google.finish(id, general, null);
    } catch (DataIntegrityViolationException concurrent) {
      return google.linked(found.sub()).orElseThrow(() -> concurrent);
    }
  }

  private User kakaoUser(String token) {
    String subject = checks.kakao(token).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, FAILED));
    try {
      return kakao.resolve(subject);
    } catch (DataIntegrityViolationException race) {
      return kakao.resolve(subject);
    }
  }

  private void issue(User user, HttpServletResponse res) {
    long ttl = user.isPasswordChangeRequired() ? tokens.expirationSeconds() : AppLoginController.REMEMBER_SECONDS;
    String stamp = user.getRole() == Role.ADMIN ? admins.stampFor(user.getUserId()) : null;
    cookies.writeAccessToken(res, tokens.issue(user.getUserId(), user.getLoginId(), user.getRole().name(), stamp,
        user.isPasswordChangeRequired(), ttl), ttl);
  }
}
