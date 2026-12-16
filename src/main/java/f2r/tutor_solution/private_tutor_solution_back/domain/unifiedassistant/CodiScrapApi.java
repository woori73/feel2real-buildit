package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 코디 스크랩 보기·사진·지우기. */
@RestController
@RequiredArgsConstructor
class CodiScrapApi {
  static final String API = "/api/codi/scraps";
  private final CodiScraps scraps;
  private final CodiAppAccess access;

  @GetMapping(API)
  ResponseEntity<List<CodiScraps.Item>> list(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    long academy = access.requireWorkspace(p);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(scraps.list(p.userId(), academy));
  }

  @GetMapping(API + "/{id}/image")
  ResponseEntity<byte[]> image(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String id) {
    long academy = access.requireWorkspace(p);
    byte[] jpeg = scraps.image(p.userId(), academy, id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG).body(jpeg);
  }

  @DeleteMapping(API + "/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String id) {
    long academy = access.requireWorkspace(p);
    if (!scraps.delete(p.userId(), academy, id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  }
}
