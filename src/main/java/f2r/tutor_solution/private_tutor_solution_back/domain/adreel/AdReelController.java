package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/** 원장 앱 「광고 영상 만들기」 화면(/teacher/ads)과 API. 로그인한 원장·강사가 자기 것만 본다. */
@Controller
@RequiredArgsConstructor
public class AdReelController {
  private static final String API = "/api/tutor/easy/ad-reels";
  private final AdReels reels;
  private final PointService points;

  public record Ask(String requestId, String academy, String legal, String ask) {}

  @GetMapping("/teacher/ads")
  public String page(@AuthenticationPrincipal AuthenticatedPrincipal p, HttpServletResponse response, Model model) {
    response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
    if (p == null || !("ADMIN".equals(p.role()) || "TUTOR".equals(p.role()))) return "redirect:/teacher";
    model.addAttribute("price", AdReels.PRICE);
    return "student/teacher_ads";
  }

  /** 고르기 전에 들어 보는 배경음악. */
  @GetMapping("/teacher/ads/music/{name:bright|calm|strong|warm}.mp3")
  @ResponseBody
  public ResponseEntity<Resource> music(@PathVariable("name") String name) {
    return ResponseEntity.ok().contentType(MediaType.parseMediaType("audio/mpeg")).header(HttpHeaders.CACHE_CONTROL, "private, max-age=86400")
        .body(new ClassPathResource("ad-reel/music/" + name + ".mp3"));
  }

  @GetMapping(API)
  @ResponseBody
  public ResponseEntity<Map<String, Object>> mine(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .body(Map.of("open", reels.open(), "voice", reels.speaks(), "points", points.balance(p.userId()), "price", AdReels.PRICE, "reels", reels.mine(p.userId())));
  }

  @PostMapping(API)
  @ResponseBody
  public AdReels.View ask(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Ask form) {
    return reels.ask(p.userId(), form.requestId(), form.academy(), form.legal(), form.ask());
  }

  @GetMapping(API + "/{id}")
  @ResponseBody
  public ResponseEntity<AdReels.View> one(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable("id") long id) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(reels.one(p.userId(), id));
  }

  @PutMapping(API + "/{id}")
  @ResponseBody
  public AdReels.View edit(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable("id") long id, @RequestBody AdReelSpec spec) {
    return reels.edit(p.userId(), id, spec);
  }

  @PostMapping(API + "/{id}/video")
  @ResponseBody
  public AdReels.View make(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable("id") long id) {
    return reels.make(p.userId(), id);
  }

  @DeleteMapping(API + "/{id}")
  @ResponseBody
  public ResponseEntity<Void> remove(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable("id") long id) {
    reels.remove(p.userId(), id);
    return ResponseEntity.noContent().build();
  }

  @GetMapping(API + "/{id}/scenes/{scene}.jpg")
  @ResponseBody
  public ResponseEntity<byte[]> still(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable("id") long id, @PathVariable("scene") int scene) {
    return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).header(HttpHeaders.CACHE_CONTROL, "private, max-age=600").body(reels.still(p.userId(), id, scene));
  }

  /** 아이폰은 영상을 조각으로 나눠 달라고 한다. Resource로 돌려주면 스프링이 그 요청에 맞춰 준다. */
  @GetMapping(API + "/{id}/video")
  @ResponseBody
  public ResponseEntity<Resource> video(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable("id") long id, @RequestParam(defaultValue = "false") boolean save) {
    var kind = save ? ContentDisposition.attachment() : ContentDisposition.inline();
    return ResponseEntity.ok().contentType(MediaType.parseMediaType("video/mp4")).header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .header("X-Content-Type-Options", "nosniff")
        .header(HttpHeaders.CONTENT_DISPOSITION, kind.filename("학원 광고.mp4", StandardCharsets.UTF_8).build().toString())
        .body(new ByteArrayResource(reels.video(p.userId(), id)));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Map<String, String>> wrong(IllegalArgumentException e) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
  }
}
