package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.DocumentUploadValidator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/dashboard/codi-agent/meeting-records")
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
@RequiredArgsConstructor
class MeetingRecordController {
  private final MeetingRecords records;
  private final DocumentUploadValidator validator;
  private final MeetingCloud cloud;
  private final MeetingNotes notes;
  private final PlanExport output;
  private final ObjectMapper json;

  @Value(
      "${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins;

  private MeetingRecords.Owner write(AuthenticatedPrincipal p, long business, String origin) {
    if (!origins.contains(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    return records.owner(p, business);
  }

  @GetMapping("/notifications")
  Object notifications(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return records.notifications(p);
  }

  @PostMapping("/{business}/{id}/seen")
  void seen(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable long business,
      @PathVariable String id,
      @RequestHeader("Origin") String origin) {
    records.seen(write(p, business, origin), id);
  }

  @GetMapping("/businesses")
  Object businesses(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return records.businesses(p);
  }

  @PostMapping("/{business}/forms")
  MeetingRecords.Form form(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable long business,
      @RequestHeader("Origin") String origin,
      @RequestParam MultipartFile file,
      @RequestParam String series,
      @RequestParam(defaultValue = "") String notice)
      throws IOException {
    var owner = write(p, business, origin);
    if (String.valueOf(file.getOriginalFilename()).toLowerCase(Locale.ROOT).endsWith(".hwp"))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "HWPX로 저장해 올려 주세요.");
    validator.validate(file, Set.of("hwpx"), PlanHwpx.MAX_UPLOAD);
    if (notice.length() > 64000 || series.isBlank() || series.length() > 100)
      throw PlanHwpx.invalid();
    var bytes = file.getBytes();
    var draft = notes.profile(new PlanHwpx(bytes), notice);
    return records.addForm(owner, bytes, series, draft);
  }

  @GetMapping("/{business}/forms")
  Object forms(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable long business) {
    return records.forms(records.owner(p, business));
  }

  @PostMapping("/{business}/forms/{formId}/confirm")
  Object confirm(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable long business,
      @PathVariable String formId,
      @RequestHeader("Origin") String origin,
      @RequestBody AnnouncementProfile profile) {
    return records.confirm(write(p, business, origin), formId, profile);
  }

  @GetMapping("/{business}/forms/{formId}")
  MeetingRecords.Form read(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable long business,
      @PathVariable String formId) {
    var f = records.form(records.owner(p, business), formId);
    return records.describe(f);
  }

  @GetMapping("/{business}/forms/{formId}/versions/{version}")
  ResponseEntity<byte[]> export(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable long business,
      @PathVariable String formId,
      @PathVariable int version) {
    var file = output.render(records.export(records.owner(p, business), formId, version));
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.parseMediaType(file.mime()))
        .header("X-Document-Pages", Integer.toString(file.pages()))
        .header(
            "X-Document-Warnings",
            Base64.getUrlEncoder().encodeToString(json.writeValueAsBytes(file.warnings())))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename("제출문서_v" + version + "." + file.extension(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(file.bytes());
  }

  @PostMapping("/{business}")
  Object begin(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable long business,
      @RequestHeader("Origin") String origin,
      @RequestBody MeetingRecords.Begin body) {
    var owner = write(p, business, origin);
    if (!cloud.configured())
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "회의 기록 저장소에 연결하지 못했어요.");
    var job = records.begin(owner, body);
    try {
      var ticket = cloud.ticket(job);
      records.setUpload(owner, job.id, ticket.uploadId());
      return Map.of("id", job.id, "uploadUrl", ticket.url());
    } catch (RuntimeException ex) {
      records.remove(owner, job.id);
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "회의 기록 저장소에 연결하지 못했어요.");
    }
  }

  @PostMapping("/{business}/{id}/uploaded")
  void uploaded(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable long business,
      @PathVariable String id,
      @RequestHeader("Origin") String origin) {
    records.submitted(write(p, business, origin), id);
  }

  @GetMapping("/{business}")
  Object list(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable long business) {
    return records.list(records.owner(p, business));
  }

  @PostMapping("/{business}/{id}/apply")
  Object apply(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable long business,
      @PathVariable String id,
      @RequestHeader("Origin") String origin,
      @RequestBody List<Integer> selected) {
    return records.apply(write(p, business, origin), id, selected);
  }

  @PostMapping("/{business}/{id}/forms/{formId}")
  Object attach(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable long business,
      @PathVariable String id,
      @PathVariable String formId,
      @RequestHeader("Origin") String origin) {
    var owner = write(p, business, origin);
    var job = records.owned(owner, id);
    if (!job.phase.equals("DONE") || job.formId != null)
      throw new ResponseStatusException(HttpStatus.CONFLICT);
    var form = records.form(owner, formId);
    records.requireConfirmed(form);
    var report = json.readValue(job.reportJson, MeetingNotes.Report.class);
    var next = notes.propose(report.advice(), new PlanHwpx(form.template).cells());
    return records.attach(
        owner,
        id,
        form.id,
        form.revision,
        new MeetingNotes.Report(report.transcript(), report.advice(), next));
  }

  @DeleteMapping("/{business}/{id}")
  void delete(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable long business,
      @PathVariable String id,
      @RequestHeader("Origin") String origin) {
    records.remove(write(p, business, origin), id);
  }
}
