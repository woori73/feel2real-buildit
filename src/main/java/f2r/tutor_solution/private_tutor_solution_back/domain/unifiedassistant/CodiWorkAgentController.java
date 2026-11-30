package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.image.ImageSanitizer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/dashboard/codi-agent")
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
@RequiredArgsConstructor
public class CodiWorkAgentController {
  private final CodiWorkAgent agent;
  private final ImageSanitizer images;
  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins;

  @PostMapping(value = "/conversation", consumes = MediaType.APPLICATION_JSON_VALUE)
  public CodiWorkAgent.Answer send(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody CodiWorkAgent.Request body, HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    return agent.send(principal, body);
  }

  @PostMapping(value = "/conversation", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public CodiWorkAgent.Answer grade(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestPart("request") CodiWorkAgent.Request body,
      @RequestPart("answer") MultipartFile answer,
      @RequestPart(value = "question", required = false) MultipartFile question,
      @RequestPart(value = "key", required = false) MultipartFile key,
      @RequestParam(value = "redacted", defaultValue = "false") boolean redacted,
      HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    agent.requirePhotoOwner(principal);
    if (!redacted) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "사진의 이름과 개인정보를 먼저 가려 주세요.");
    return agent.send(principal, body, CodiGradingPhotos.read(images, answer, question, key));
  }

  private void requireOrigin(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    if (!origins.contains(request.getHeader("Origin") == null ? "" : request.getHeader("Origin"))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    }
  }
}
