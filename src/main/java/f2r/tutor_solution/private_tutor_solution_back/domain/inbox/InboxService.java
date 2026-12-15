package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import static f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryFiles.MAX_BYTES;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordPcTaskService;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class InboxService {
  public record Owner(long userId, Long academyId) {}

  public record Status(String id, String state) {}

  public record Card(
      String id,
      String title,
      String note,
      String kind,
      String filename,
      String clientName,
      Instant receivedAt,
      String state,
      boolean photo,
      boolean grading) {}

  public record Download(String name, byte[] bytes) {}

  private final CodiAppAccess access;
  private final InboxItems items;
  private final FileStorage storage;
  private final CoordPcTaskService tasks;

  public Owner owner(AuthenticatedPrincipal p) {
    if (p == null) throw denied();
    if ("STUDENT".equals(p.role())) return new Owner(p.userId(), null);
    return new Owner(p.userId(), access.requireAcademy(p));
  }

  static AccessDeniedException denied() {
    return new AccessDeniedException("내 자료함에서만 사용할 수 있습니다.");
  }

  public static void validate(
      Owner owner, String kind, String title, String note, String filename) {
    if (!Set.of("SCOPE", "OTHER", "PAST_EXAM", "GRADING_PHOTO").contains(kind))
      throw InboxFiles.invalid();
    if (owner.academyId() == null && !(kind.equals("SCOPE") || kind.equals("OTHER")))
      throw denied();
    if (title.isBlank() || title.length() > 180 || note.length() > 2000) throw InboxFiles.invalid();
    InboxFiles.ext(filename);
    if (kind.equals("GRADING_PHOTO") && !InboxFiles.photo(filename)) throw InboxFiles.invalid();
  }

  @Transactional(rollbackFor = Exception.class)
  public Status receive(
      Owner owner,
      String kind,
      String title,
      String note,
      String client,
      String filename,
      InputStream body)
      throws IOException {
    validate(owner, kind, title, note, filename);
    Path temp = Files.createTempFile("codi-inbox-", ".tmp");
    try {
      long size = InboxFiles.copy(body, temp);
      InboxFiles.validate(filename, temp);
      String key;
      try (var in = Files.newInputStream(temp)) {
        key =
            storage.saveRaw(
                owner.userId(), UUID.randomUUID() + "." + InboxFiles.ext(filename), in, size);
      }
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            public void afterCompletion(int status) {
              if (status == STATUS_ROLLED_BACK) storage.deleteReported(key, "UNKNOWN");
            }
          });
      var item =
          items.save(
              new InboxItem(
                  owner,
                  kind,
                  title,
                  note,
                  client.substring(0, Math.min(client.length(), 160)),
                  filename,
                  key,
                  size));
      return new Status(item.id, item.state);
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  List<InboxItem> list(Owner o, int page) {
    if (page < 0 || page > 100000) throw InboxFiles.invalid();
    return items.findByOwnerIdAndAcademyIdOrderByReceivedAtDescIdDesc(
        o.userId(), o.academyId(), org.springframework.data.domain.PageRequest.of(page, 100));
  }

  public List<Status> statuses(Owner o, int page) {
    return list(o, page).stream().map(i -> new Status(i.id, i.state)).toList();
  }

  public List<Card> cards(AuthenticatedPrincipal p, int page) {
    return list(owner(p), page).stream()
        .map(
            i ->
                new Card(
                    i.id,
                    i.title,
                    i.note,
                    i.kind,
                    i.filename,
                    i.clientName,
                    i.receivedAt,
                    i.state,
                    InboxFiles.photo(i.filename),
                    "GRADING".equals(i.purpose)))
        .toList();
  }

  InboxItem owned(Owner o, String id, boolean lock) {
    InboxItem i = (lock ? items.locked(id) : items.findById(id)).orElseThrow(InboxService::denied);
    if (o.userId() != i.ownerId || !Objects.equals(o.academyId(), i.academyId)) throw denied();
    return i;
  }

  Download read(InboxItem i) throws IOException {
    if (i.storageKey == null || "DISCARDED".equals(i.state)) throw denied();
    return new Download(i.filename, storage.readSingleLimited(i.storageKey, "UNKNOWN", MAX_BYTES));
  }

  public Download file(AuthenticatedPrincipal p, String id) throws IOException {
    return read(owned(owner(p), id, false));
  }

  private InboxItem gradingItem(AuthenticatedPrincipal p, String id) {
    var item = owned(owner(p), id, false);
    if (!"GRADING".equals(item.purpose) || item.storageKey == null || "DISCARDED".equals(item.state)) throw denied();
    return item;
  }

  public void requireGradingReference(AuthenticatedPrincipal p, String id) {
    gradingItem(p, id);
  }

  public Download gradingFile(AuthenticatedPrincipal p, String id) throws IOException {
    return read(gradingItem(p, id));
  }

  public Download workerFile(AuthenticatedPrincipal p, String grant, String claim, String id)
      throws IOException {
    var i = items.findById(id).orElseThrow(InboxService::denied);
    if (!"FACTORY".equals(i.purpose) || i.jobId == null) throw denied();
    tasks.authorizeFactoryUpload(p, i.jobId, grant, claim);
    return read(i);
  }

  /**
   * 코디에 낸 기출 시험지(쪽을 한 PDF로 묶은 것)를 자료함에 두고 적중률 리포트 작업(HIT_REPORT)을 맡긴다(원장 지시 2026-12-15).
   * 원장이 코디 승인 카드를 누른 뒤에만 부른다. 작업자는 제작 작업과 같은 방식(claim의 X-Factory-Session)으로 이 파일을 받는다.
   */
  @Transactional(rollbackFor = Exception.class)
  public Map<String, Object> hitReport(AuthenticatedPrincipal p, byte[] pdf, String title, Map<String, Object> exam)
      throws IOException {
    Owner o = owner(p);
    if (o.academyId() == null) throw denied();
    var saved = receive(o, "PAST_EXAM", title, "", "코디", "기출시험지.pdf", new ByteArrayInputStream(pdf));
    var i = owned(o, saved.id(), true);
    var args = JsonMapper.builder().build().createObjectNode()
        .put("requestId", "hitreport-" + i.id)
        .put("type", "HIT_REPORT")
        .put("inboxId", i.id)
        .put("pastExamRef", "/mcp/inbox/files/" + i.id + " (연결의 Authorization과 claim의 X-Factory-Session 헤더로 받으세요)");
    for (String field : List.of("school", "grade", "semester", "exam")) args.put(field, String.valueOf(exam.getOrDefault(field, "")));
    if (exam.get("year") instanceof Number year) args.put("year", year.intValue());
    String subject = String.valueOf(exam.getOrDefault("subject", "")).strip();
    if (!subject.isEmpty()) args.put("instructions", "과목: " + subject);
    var job = tasks.request(p.forCodiAcademy(o.academyId()), "INBOX", "코디", args);
    i.jobId = (String) job.get("jobId");
    i.purpose = "FACTORY";
    i.state = "USED";
    return job;
  }

  @Transactional
  public void act(
      AuthenticatedPrincipal p,
      String id,
      String action,
      String school,
      String grade,
      int year,
      String subject) {
    Owner o = owner(p);
    if (o.academyId() == null) throw denied();
    var i = owned(o, id, true);
    if (!"PENDING".equals(i.state))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 처리한 자료입니다.");
    if ("discard".equals(action)) {
      i.state = "DISCARDED";
      i.discardedAt = Instant.now();
      return;
    }
    if ("grade".equals(action) && InboxFiles.photo(i.filename)) {
      if (i.byteSize > 12L * 1024 * 1024)
        throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "채점 사진은 12MB까지입니다.");
      i.purpose = "GRADING";
    } else if ("factory".equals(action)) {
      var args =
          JsonMapper.builder()
              .build()
              .createObjectNode()
              .put("requestId", "inbox-" + i.id)
              .put("type", "EXPECTED")
              .put("track", "OTHER")
              .put("subject", subject)
              .put("school", school)
              .put("grade", grade)
              .put("year", year)
              .put(
                  i.kind.equals("PAST_EXAM") ? "pastExamRef" : "scopeRef",
                  "/mcp/inbox/files/"
                      + i.id
                      + " (연결의 Authorization과 claim의 X-Factory-Session 헤더로 받으세요)");
      var job = tasks.request(p.forCodiAcademy(o.academyId()), "INBOX", "코디 자료함", args);
      i.jobId = (String) job.get("jobId");
      i.purpose = "FACTORY";
    } else throw InboxFiles.invalid();
    i.state = "USED";
  }

  @Scheduled(fixedDelayString = "PT1H")
  @Transactional
  public void purge() {
    for (var i :
        items.findTop100ByDiscardedAtBeforeAndStorageKeyIsNotNullOrderByDiscardedAt(
            Instant.now().minus(Duration.ofDays(30))))
      if (storage.deleteReported(i.storageKey, "UNKNOWN")) i.storageKey = null;
  }
}
