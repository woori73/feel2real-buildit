package f2r.tutor_solution.private_tutor_solution_back.domain.homepage;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyWorkingCopyService.WorkingCopyConflictException;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;

/** 원장 앱 「홈페이지 만들기」 화면(/teacher/homepage)과 API. 로그인한 원장이 자기 학원 것만 다룬다. */
@Controller
@RequiredArgsConstructor
public class HomepageController {
  private static final String API = "/api/tutor/easy/homepage";
  private final Homepages pages;

  public record Ask(String requestId, boolean fresh, String ask) {}

  public record Dress(String look, String color) {}

  public record Publish(long revision, String address, boolean force) {}

  @GetMapping("/teacher/homepage")
  public String page(@AuthenticationPrincipal AuthenticatedPrincipal p, HttpServletResponse response) {
    response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
    return p == null || !("ADMIN".equals(p.role()) || "TUTOR".equals(p.role())) ? "redirect:/teacher" : "student/teacher_homepage";
  }

  @GetMapping(API)
  @ResponseBody
  public ResponseEntity<Homepages.View> view(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(pages.view(p));
  }

  @PostMapping(API)
  @ResponseBody
  public Homepages.View ask(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Ask form) {
    return pages.ask(p, form.requestId(), form.fresh(), form.ask());
  }

  @PostMapping(API + "/dress")
  @ResponseBody
  public Homepages.View dress(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Dress form) {
    return pages.dress(p, form.look(), form.color());
  }

  @PostMapping(API + "/undo")
  @ResponseBody
  public Homepages.View undo(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return pages.undo(p);
  }

  @PostMapping(value = API + "/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseBody
  public Homepages.View add(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam("photos") List<MultipartFile> photos) throws IOException {
    return pages.addPhotos(p, photos);
  }

  @DeleteMapping(API + "/photos/{token}")
  @ResponseBody
  public Homepages.View remove(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable("token") String token) {
    return pages.removePhoto(p, token);
  }

  @PostMapping(API + "/publish")
  @ResponseBody
  public Homepages.View publish(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Publish form) {
    return pages.publish(p, form.revision(), form.address(), form.force());
  }

  /** 홈페이지에 보이는 사진. token은 추측할 수 없는 값이고 원장이 홈페이지에 쓰려고 올린 사진뿐이다. */
  @GetMapping("/api/academies/page-photos/{token}")
  @ResponseBody
  public ResponseEntity<byte[]> photo(@PathVariable("token") String token) throws IOException {
    return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).header("X-Content-Type-Options", "nosniff")
        .header(HttpHeaders.CACHE_CONTROL, "public, max-age=604800, immutable").body(pages.photo(token));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Map<String, String>> wrong(IllegalArgumentException e) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
  }

  @ExceptionHandler(WorkingCopyConflictException.class)
  public ResponseEntity<Map<String, String>> changed(WorkingCopyConflictException e) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("code", e.getCode(), "message", e.getMessage()));
  }
}
