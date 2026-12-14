package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
class MeetingRecords {
  record Owner(long user, long academy, long business) {}

  record Form(
      String id,
      String series,
      int revision,
      boolean confirmed,
      List<PlanHwpx.Cell> cells,
      List<PlanHwpx.Block> structure,
      AnnouncementProfile profile) {}

  record JobView(
      String id,
      String phase,
      Instant created,
      MeetingNotes.Report report,
      String mentorCard,
      String formId,
      Integer version,
      List<String> warnings) {}

  record Begin(boolean consent, boolean studentLesson, String format, long bytes, String formId) {}

  private final EntityManager db;
  private final CodiAppAccess access;
  private final EasyTutorAccessService businesses;
  private final ObjectMapper json;

  MeetingRecords(
      EntityManager db,
      CodiAppAccess access,
      EasyTutorAccessService businesses,
      ObjectMapper json) {
    this.db = db;
    this.access = access;
    this.businesses = businesses;
    this.json = json;
  }

  List<f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse>
      businesses(AuthenticatedPrincipal p) {
    return businesses.allowedBusinesses(p.forCodiAcademy(access.requireAcademy(p)));
  }

  Owner owner(AuthenticatedPrincipal p, long business) {
    long academy = access.requireAcademy(p);
    if (businesses(p).stream().noneMatch(b -> b.businessId() == business)) throw forbidden();
    return new Owner(p.userId(), academy, business);
  }

  private static ResponseStatusException forbidden() {
    return new ResponseStatusException(HttpStatus.FORBIDDEN);
  }

  private static ResponseStatusException conflict() {
    return new ResponseStatusException(HttpStatus.CONFLICT, "최신 기록을 다시 확인해 주세요.");
  }

  Form addForm(Owner owner, byte[] bytes, String series, AnnouncementProfile draft) {
    var template = new PlanHwpx(bytes);
    draft.validate(template);
    var form = new PlanForm();
    form.id = UUID.randomUUID().toString();
    form.ownerId = owner.user();
    form.academyId = owner.academy();
    form.businessId = owner.business();
    form.template = bytes;
    if (series == null || series.isBlank() || series.strip().length() > 100)
      throw PlanHwpx.invalid();
    form.seriesKey = series.strip();
    form.uploaded = Instant.now();
    var previous =
        db.createQuery(
                "from PlanForm where ownerId=:u and academyId=:a and businessId=:b and"
                    + " seriesKey=:key and confirmed=true order by uploaded desc,id desc",
                PlanForm.class)
            .setParameter("u", owner.user())
            .setParameter("a", owner.academy())
            .setParameter("b", owner.business())
            .setParameter("key", form.seriesKey)
            .setMaxResults(1)
            .getResultList();
    var profile =
        draft.defaultsFrom(
            previous.isEmpty() ? null : profile(previous.getFirst()), template.hasStyles());
    form.profileJson = json.writeValueAsString(profile);
    db.persist(form);
    return describe(form);
  }

  AnnouncementProfile profile(PlanForm form) {
    return json.readValue(form.profileJson, AnnouncementProfile.class);
  }

  Form describe(PlanForm form) {
    var template = new PlanHwpx(form.template);
    return new Form(
        form.id,
        form.seriesKey,
        form.revision,
        form.confirmed,
        template.cells(),
        template.structure(),
        profile(form));
  }

  List<Map<String, Object>> forms(Owner owner) {
    return db
        .createQuery(
            "from PlanForm where ownerId=:u and academyId=:a and businessId=:b order by uploaded"
                + " desc,id desc",
            PlanForm.class)
        .setParameter("u", owner.user())
        .setParameter("a", owner.academy())
        .setParameter("b", owner.business())
        .setMaxResults(100)
        .getResultList()
        .stream()
        .map(
            f ->
                Map.<String, Object>of(
                    "id",
                    f.id,
                    "series",
                    f.seriesKey,
                    "confirmed",
                    f.confirmed,
                    "revision",
                    f.revision,
                    "uploaded",
                    f.uploaded))
        .toList();
  }

  Form confirm(Owner owner, String id, AnnouncementProfile profile) {
    var f = form(owner, id);
    db.refresh(f, LockModeType.PESSIMISTIC_WRITE);
    if (f.confirmed) throw conflict();
    profile.validate(new PlanHwpx(f.template));
    profile.output();
    f.profileJson = json.writeValueAsString(profile);
    f.confirmed = true;
    return describe(f);
  }

  void requireConfirmed(PlanForm form) {
    if (!form.confirmed)
      throw new ResponseStatusException(HttpStatus.CONFLICT, "공고 프로필을 먼저 확인해 주세요.");
  }

  PlanForm form(Owner owner, String id) {
    var form = db.find(PlanForm.class, id);
    if (form == null
        || form.ownerId != owner.user()
        || form.businessId != owner.business()
        || form.academyId != owner.academy()) throw forbidden();
    return form;
  }

  RecordJob begin(Owner owner, Begin request) {
    if (!request.consent() || request.studentLesson())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "참석자 동의를 받은 멘토링·강의 파일만 처리합니다.");
    if (request.format() == null
        || !Set.of("mp3", "m4a", "mp4", "webm").contains(request.format())
        || request.bytes() < 8
        || request.bytes() > 2L * 1024 * 1024 * 1024)
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "2GB 이하의 m4a·mp3·mp4·webm 파일을 골라 주세요.");
    var job = new RecordJob();
    job.id = UUID.randomUUID().toString();
    job.ownerId = owner.user();
    job.academyId = owner.academy();
    job.businessId = owner.business();
    if (request.formId() != null) {
      var form = form(owner, request.formId());
      requireConfirmed(form);
      job.formId = form.id;
      job.formRevision = form.revision;
    }
    job.format = request.format();
    job.mediaBytes = request.bytes();
    job.phase = "UPLOADING";
    job.consentAt = Instant.now();
    job.nextPoll = job.consentAt.plusSeconds(3600);
    db.persist(job);
    return job;
  }

  RecordJob owned(Owner owner, String id) {
    var job = db.find(RecordJob.class, id);
    if (job == null
        || job.ownerId != owner.user()
        || job.academyId != owner.academy()
        || job.businessId != owner.business()
        || job.phase.equals("DELETING")) throw forbidden();
    return job;
  }

  void setUpload(Owner owner, String id, String uploadId) {
    var job = owned(owner, id);
    if (!job.phase.equals("UPLOADING")) throw conflict();
    job.uploadId = uploadId;
  }

  void submitted(Owner owner, String id) {
    var job = locked(owner, id);
    if (job.phase.equals("UPLOADING")) {
      job.phase = "SUBMITTED";
      job.nextPoll = Instant.now();
    }
  }

  record Notice(String id, long business, String phase) {}

  List<Notice> notifications(AuthenticatedPrincipal principal) {
    var ids = businesses(principal).stream().map(b -> b.businessId()).toList();
    if (ids.isEmpty()) return List.of();
    return db
        .createQuery(
            "select j.id,j.businessId,j.phase from RecordJob j where j.ownerId=:u and"
                + " j.academyId=:a and j.businessId in :ids and j.seenAt is null and j.phase not in"
                + " ('DELETING','FAILED') order by j.consentAt desc",
            Object[].class)
        .setParameter("u", principal.userId())
        .setParameter("a", access.requireAcademy(principal))
        .setParameter("ids", ids)
        .setMaxResults(50)
        .getResultList()
        .stream()
        .map(r -> new Notice((String) r[0], (Long) r[1], (String) r[2]))
        .toList();
  }

  void seen(Owner owner, String id) {
    var j = owned(owner, id);
    if (j.phase.equals("DONE") && j.seenAt == null) j.seenAt = Instant.now();
  }

  List<JobView> list(Owner owner) {
    return db
        .createQuery(
            "from RecordJob where ownerId=:u and academyId=:a and businessId=:b and"
                + " phase<>'DELETING' order by consentAt desc",
            RecordJob.class)
        .setParameter("u", owner.user())
        .setParameter("a", owner.academy())
        .setParameter("b", owner.business())
        .setMaxResults(50)
        .getResultList()
        .stream()
        .map(this::view)
        .toList();
  }

  JobView view(RecordJob job) {
    var report =
        job.reportJson != null && job.phase.equals("DONE")
            ? json.readValue(job.reportJson, MeetingNotes.Report.class)
            : null;
    return new JobView(
        job.id,
        job.phase,
        job.consentAt,
        report,
        report == null ? null : report.mentorCard(),
        job.formId,
        job.appliedRevision,
        job.appliedRevision == null ? List.of() : warnings(job));
  }

  private List<String> warnings(RecordJob job) {
    var form = db.find(PlanForm.class, job.formId);
    var changes = changes(job.formId, job.appliedRevision);
    var result = new ArrayList<String>();
    var limits = profile(form).characterLimits();
    for (var cell : new PlanHwpx(form.template).cells()) {
      var limit = limits.get(cell.id());
      String value = changes.getOrDefault(cell.id(), "");
      if (limit != null && value.codePointCount(0, value.length()) >= limit * 0.9)
        result.add(cell.title() + " 칸 글자 수가 한도의 90% 이상입니다.");
    }
    return result;
  }

  private RecordJob locked(Owner owner, String id) {
    var job = owned(owner, id);
    db.refresh(job, LockModeType.PESSIMISTIC_WRITE);
    if (job.phase.equals("DELETING")) throw forbidden();
    return job;
  }

  void remove(Owner owner, String id) {
    var job = locked(owner, id);
    if (Set.of("DONE", "FAILED").contains(job.phase)) {
      db.remove(job);
      return;
    }
    job.reportJson = null;
    job.phase = "DELETING";
    // An active worker will discard its result before the cleanup pass.
    if (job.leaseId == null) job.nextPoll = Instant.now();
  }

  private Map<String, String> changes(String formId, int revision) {
    if (revision == 0) return new LinkedHashMap<>();
    String data =
        db.createQuery(
                "select changesJson from PlanVersion where formId=:f and revision=:v", String.class)
            .setParameter("f", formId)
            .setParameter("v", revision)
            .getSingleResult();
    return json.readValue(
        data, new tools.jackson.core.type.TypeReference<LinkedHashMap<String, String>>() {});
  }

  record Export(byte[] template, AnnouncementProfile rules, Map<String, String> changes) {}

  Export export(Owner owner, String id, int revision) {
    var form = form(owner, id);
    if (revision < 0 || revision > form.revision) throw conflict();
    requireConfirmed(form);
    var rules = profile(form);
    var values = changes(id, revision);
    return new Export(
        new PlanHwpx(form.template).fill(values, rules.omitBlocks(), rules), rules, values);
  }

  List<PlanHwpx.Cell> cells(RecordJob job) {
    return job.formId == null
        ? List.of()
        : new PlanHwpx(
                form(new Owner(job.ownerId, job.academyId, job.businessId), job.formId).template)
            .cells();
  }

  JobView attach(Owner owner, String id, String formId, int revision, MeetingNotes.Report report) {
    var job = locked(owner, id);
    if (!job.phase.equals("DONE") || job.formId != null || form(owner, formId).revision != revision)
      throw conflict();
    job.formId = formId;
    job.formRevision = revision;
    job.reportJson = json.writeValueAsString(report);
    return view(job);
  }

  JobView apply(Owner owner, String id, List<Integer> selected) {
    var job = locked(owner, id);
    if (!job.phase.equals("DONE") || job.formId == null) throw conflict();
    if (job.appliedRevision != null) return view(job);
    var form = form(owner, job.formId);
    db.refresh(form, LockModeType.PESSIMISTIC_WRITE);
    requireConfirmed(form);
    if (form.revision != job.formRevision) throw conflict();
    var report = json.readValue(job.reportJson, MeetingNotes.Report.class);
    var changes = changes(form.id, form.revision);
    var evidence = new ArrayList<Map<String, Object>>();
    if (selected == null || selected.isEmpty()) throw PlanHwpx.invalid();
    var used = new HashSet<String>();
    for (var i : selected) {
      if (i == null || i < 0 || i >= report.proposals().size()) throw PlanHwpx.invalid();
      var p = report.proposals().get(i);
      if (!used.add(p.cellId())) throw PlanHwpx.invalid();
      changes.put(p.cellId(), p.text());
      var advice = report.advice().get(p.adviceIndex());
      evidence.add(
          Map.of(
              "cell",
              p.cellId(),
              "record",
              id,
              "second",
              advice.second(),
              "quote",
              advice.quote(),
              "date",
              job.consentAt.toString()));
    }
    new PlanHwpx(form.template).fill(changes);
    var version = new PlanVersion();
    version.id = UUID.randomUUID().toString();
    version.formId = form.id;
    version.revision = ++form.revision;
    version.changesJson = json.writeValueAsString(changes);
    version.evidenceJson = json.writeValueAsString(evidence);
    db.persist(version);
    job.appliedRevision = version.revision;
    return view(job);
  }

  List<String> due() {
    return db.createQuery(
            "select id from RecordJob where phase not in ('DONE','FAILED') and nextPoll<=:now order"
                + " by nextPoll",
            String.class)
        .setParameter("now", Instant.now())
        .setMaxResults(8)
        .getResultList();
  }

  RecordJob claim(String id) {
    var job = db.find(RecordJob.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (job == null
        || Set.of("DONE", "FAILED").contains(job.phase)
        || job.nextPoll.isAfter(Instant.now())) return null;
    job.leaseId = UUID.randomUUID().toString();
    job.nextPoll = Instant.now().plusSeconds(600);
    return job;
  }

  void advance(RecordJob claimed, String phase, int wait, MeetingNotes.Report report) {
    var job = db.find(RecordJob.class, claimed.id, LockModeType.PESSIMISTIC_WRITE);
    if (job == null || !Objects.equals(job.leaseId, claimed.leaseId)) return;
    if (job.phase.equals("DELETING")
        && claimed.phase.equals("DELETING")
        && phase.equals("DELETED")) {
      db.remove(job);
      return;
    }
    if (!job.phase.equals("DELETING")) {
      job.phase = phase;
      if (report != null) job.reportJson = json.writeValueAsString(report);
    }
    job.leaseId = null;
    job.nextPoll = Instant.now().plusSeconds(wait);
  }
}
