package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/** 원장 앱: 인스타그램 연결과 광고 영상 올리기. */
@Controller
@RequiredArgsConstructor
public class AdReelInstagramController {
  private static final String API = "/api/tutor/easy/ad-reels", COOKIE = "f2r_ig_state", HOME = "/teacher/instagram";
  private static final Logger LOG = LoggerFactory.getLogger(AdReelInstagramController.class);
  private final AdReelInstagram instagram;

  public record Post(String caption) {}

  private static boolean teacher(AuthenticatedPrincipal p) {
    return p != null && ("ADMIN".equals(p.role()) || "TUTOR".equals(p.role()));
  }

  /** 인스타그램 로그인 화면으로 보낸다. 로그인과 허용은 원장이 인스타그램에서 직접 한다. */
  @GetMapping(HOME + "/connect")
  public String connect(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam("reel") long reel, HttpServletResponse response) {
    if (!teacher(p)) return "redirect:/teacher";
    String state = reel + "." + UUID.randomUUID();
    response.addHeader(HttpHeaders.SET_COOKIE, cookie(state, Duration.ofMinutes(15)));
    return "redirect:" + instagram.loginUrl(state);
  }

  @GetMapping(HOME + "/callback")
  public String callback(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam(required = false) String code, @RequestParam(required = false) String state,
      @CookieValue(name = COOKIE, required = false) String expected, HttpServletResponse response) {
    if (!teacher(p)) return "redirect:/teacher";
    response.addHeader(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO));
    if (state == null || expected == null || !MessageDigest.isEqual(state.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8)))
      return "redirect:/teacher/ads?instagram=fail";
    String back = "redirect:/teacher/ads?reel=" + Long.parseLong(state.substring(0, state.indexOf('.'))) + "&instagram=";
    try {
      instagram.connect(p.userId(), code);
      return back + "ok";
    } catch (RuntimeException e) {
      LOG.warn("Instagram connect failed reason={}", e.getMessage());
      return back + "fail";
    }
  }

  private static String cookie(String value, Duration age) {
    return ResponseCookie.from(COOKIE, value).path(HOME).httpOnly(true).secure(true).sameSite("Lax").maxAge(age).build().toString();
  }

  @GetMapping(API + "/{id}/instagram")
  @ResponseBody
  public ResponseEntity<AdReelInstagram.State> state(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable("id") long id) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(instagram.state(p.userId(), id));
  }

  @PostMapping(API + "/{id}/instagram")
  @ResponseBody
  public AdReelInstagram.State post(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable("id") long id, @RequestBody Post form) {
    return instagram.post(p.userId(), id, form.caption());
  }

  @DeleteMapping("/api/tutor/easy/instagram")
  @ResponseBody
  public ResponseEntity<Void> disconnect(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    instagram.disconnect(p.userId());
    return ResponseEntity.noContent().build();
  }

  /** 인스타그램 서버가 로그인 없이 가져간다. 올리는 동안에만 열리고 주소는 짐작할 수 없다. */
  @GetMapping("/api/sns/media/reels/{token}.mp4")
  @ResponseBody
  public ResponseEntity<Resource> media(@PathVariable("token") String token) {
    return instagram.media(token)
        .map(b -> ResponseEntity.ok().contentType(MediaType.parseMediaType("video/mp4")).header(HttpHeaders.CACHE_CONTROL, "private, no-store")
            .header("X-Robots-Tag", "noindex, nofollow").<Resource>body(new ByteArrayResource(b)))
        .orElse(ResponseEntity.notFound().build());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Map<String, String>> wrong(IllegalArgumentException e) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", String.valueOf(e.getMessage())));
  }
}
