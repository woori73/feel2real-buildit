package f2r.tutor_solution.private_tutor_solution_back.domain.easy.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStudentIdentity;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequiredArgsConstructor
class EasyRecordsPageController {
  private final EasyTutorAccessService access;
  private final CoordStudentIdentity identities;
  private final EasyLessonRecordService records;

  @GetMapping("/easy/records")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam(required = false) Long businessId, @RequestParam(required = false) Long studentId,
      Model model, HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
    if ("TUTOR".equals(principal.role())) {
      requireLinkedStudent(principal, businessId, studentId);
      model.addAttribute("tutorBook", true);
    }
    return "easy/records";
  }

  @GetMapping("/api/tutor/easy/records/students/{studentId}")
  @ResponseBody
  ResponseEntity<Map<String, Object>> book(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam Long businessId, @PathVariable Long studentId) {
    requireLinkedStudent(principal, businessId, studentId);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(records.studentBook(businessId, studentId));
  }

  @GetMapping("/api/tutor/easy/records/photos/{photoId}")
  ResponseEntity<byte[]> photo(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam Long businessId, @PathVariable Long photoId) throws IOException {
    access.requireAllowedBusiness(principal, businessId);
    Long studentId;
    try {
      studentId = records.photoStudentId(businessId, photoId);
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    requireMembership(businessId, studentId);
    var file = records.readPhoto(businessId, photoId);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .contentType(MediaType.parseMediaType(file.contentType()))
        .header("X-Content-Type-Options", "nosniff").body(file.bytes());
  }

  @PostMapping(value = "/api/tutor/easy/records/gradings/{gradingId}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseBody
  EasyLessonRecordService.PhotoView upload(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam Long businessId, @PathVariable Long gradingId, @RequestParam(defaultValue = "STUDENT") String kind,
      @RequestPart("file") MultipartFile file) throws IOException {
    access.requireAllowedBusiness(principal, businessId);
    Long studentId;
    try {
      studentId = records.grading(businessId, gradingId).studentId();
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    requireMembership(businessId, studentId);
    if (file.getSize() > EasyLessonRecordService.MAX_PHOTO_BYTES) {
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
    }
    return records.addPhoto(businessId, gradingId, file.getBytes(), kind, principal.userId());
  }

  private void requireLinkedStudent(AuthenticatedPrincipal principal, Long businessId, Long studentId) {
    if (businessId == null || studentId == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    access.requireAllowedBusiness(principal, businessId);
    requireMembership(businessId, studentId);
  }

  private void requireMembership(Long businessId, Long studentId) {
    try {
      identities.requireLinkedStudent(businessId, studentId);
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
  }
}
