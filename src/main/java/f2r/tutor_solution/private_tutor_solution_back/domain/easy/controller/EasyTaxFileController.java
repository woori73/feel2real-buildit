package f2r.tutor_solution.private_tutor_solution_back.domain.easy.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTaxFiles;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class EasyTaxFileController {

  private final EasyTaxFiles files;
  private final EasyTutorAccessService access;

  @GetMapping(value = EasyTaxFiles.PATH + "{fileId}")
  public ResponseEntity<InputStreamResource> download(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable String fileId) throws IOException {
    if (principal == null || !("ADMIN".equals(principal.role()) || "TUTOR".equals(principal.role())))
      return ResponseEntity.notFound().build();
    var file = files.find(fileId);
    if (file == null) return ResponseEntity.notFound().build();
    try {
      access.requireAllowedBusiness(principal, file.getBusinessId());
    } catch (AccessDeniedException e) {
      return ResponseEntity.notFound().build();
    }
    var content = new InputStreamResource(files.open(file));
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
        .contentLength(file.getSizeBytes())
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.getFilename()).build().toString())
        .header("X-Content-Type-Options", "nosniff").cacheControl(CacheControl.noStore()).body(content);
  }
}
