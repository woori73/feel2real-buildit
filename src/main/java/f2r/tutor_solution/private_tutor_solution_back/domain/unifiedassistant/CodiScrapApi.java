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

  /** 한글 파일로 받기(코디 앱이 「다운로드」에 받고, 알림을 누르면 한글 앱이 연다). */
  @GetMapping(API + "/{id}/hwpx")
  ResponseEntity<byte[]> hwpx(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String id) {
    long academy = access.requireWorkspace(p);
    var doc = scraps.hwpx(p.userId(), academy, id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .contentType(MediaType.parseMediaType(CodiHwpx.MIME))
        .header(HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename(doc.fileName(), java.nio.charset.StandardCharsets.UTF_8).build().toString())
        .body(doc.bytes());
  }

  @DeleteMapping(API + "/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String id) {
    long academy = access.requireWorkspace(p);
    if (!scraps.delete(p.userId(), academy, id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  }
}
