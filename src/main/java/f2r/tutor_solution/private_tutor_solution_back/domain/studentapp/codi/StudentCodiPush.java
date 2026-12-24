package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonView;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudyPackAppExams;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 숙제·복습 휴대폰 알림(원장 지시 2026-12-23). 학생이 「알림 켜기」를 누른 휴대폰에만 보낸다.
 * ① 학원에서 숙제를 적으면 10분 안에(밤 9시~아침 9시는 아침에) ② 수업 전날 저녁 7시에 지난 공부와 숙제를 알린다.
 * ④ 원장용 앱에서 보낸 글은 바로(밤에는 아침에) 알린다(2026-12-24).
 * ③ 학원이 만든 예상문제를 새로 보내면 숙제와 같은 시간대에 한 번 알린다(2026-12-24).
 */
@RestController
@RequestMapping("/api/naesintest/app/codi/push")
public class StudentCodiPush {
  static final int DAY_START = 9;
  static final int DAY_END = 21;
  static final int REMIND_HOUR = 19;
  static final int FRESH_DAYS = 14;
  private static final ZoneId KST = ZoneId.of("Asia/Seoul");
  private static final Logger log = LoggerFactory.getLogger(StudentCodiPush.class);

  private final StudentCodiService codi;
  private final StudentCodiPushTargetRepository targets;
  private final StudentCodiPushSender sender;
  private final EasyLessonRecordService lessons;
  private final EasyAttendanceService attendance;
  private final StudyPackAppExams packs;
  private final StudentCodiMessageRepository messages;
  private final Clock clock;

  @Autowired
  public StudentCodiPush(StudentCodiService codi, StudentCodiPushTargetRepository targets, StudentCodiPushSender sender,
      EasyLessonRecordService lessons, EasyAttendanceService attendance, StudyPackAppExams packs, StudentCodiMessageRepository messages) {
    this(codi, targets, sender, lessons, attendance, packs, messages, Clock.system(KST));
  }

  StudentCodiPush(StudentCodiService codi, StudentCodiPushTargetRepository targets, StudentCodiPushSender sender,
      EasyLessonRecordService lessons, EasyAttendanceService attendance, StudyPackAppExams packs,
      StudentCodiMessageRepository messages, Clock clock) {
    this.codi = codi;
    this.targets = targets;
    this.sender = sender;
    this.lessons = lessons;
    this.attendance = attendance;
    this.packs = packs;
    this.messages = messages;
    this.clock = clock;
  }

  public record Phone(String endpoint) {}

  @GetMapping("/key")
  public Map<String, Object> key() { return Map.of("key", sender.publicKey()); }

  /** 이 휴대폰에 알림을 켠다. 바로 한 번 보내 울리는지 보여 준다. */
  @PostMapping
  public Map<String, Object> on(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Phone phone) {
    var me = codi.consentedMe(p);
    if (phone.endpoint() == null || phone.endpoint().length() > 1000 || !StudentCodiPushSender.allowed(phone.endpoint())) {
      throw new IllegalArgumentException("이 브라우저의 알림은 아직 지원하지 않아.");
    }
    String hash = hash(phone.endpoint());
    var target = targets.findByEndpointHash(hash)
        .orElseGet(() -> new StudentCodiPushTarget(phone.endpoint(), hash, LocalDateTime.now(clock)));
    boolean already = target.ownedBy(me.businessId(), me.code().getStudentId());
    if (!already) {
      target.owner(me.businessId(), me.code().getStudentId(), academyHash(homework(me.businessId(), me.code().getStudentId())),
          newest(packs.waiting(me.businessId(), me.code().getStudentId())));
      targets.save(target);
    }
    int status = sender.send(phone.endpoint());
    if (status / 100 != 2) {
      if (!already) targets.delete(target);
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "알림을 켜지 못했어. 잠시 뒤 다시 눌러 줘.");
    }
    return Map.of("on", true);
  }

  @DeleteMapping
  public Map<String, Object> off(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Phone phone) {
    var me = codi.me(p);
    if (phone.endpoint() != null) {
      targets.findByEndpointHash(hash(phone.endpoint())).filter(t -> t.ownedBy(me.businessId(), me.code().getStudentId()))
         .ifPresent(targets::delete);
    }
    return Map.of("on", false);
  }

  /**
   * 알림에 보일 글. 휴대폰이 학생 로그인으로 가져간다. 알림을 켠 학생과 지금 로그인한 학생이 다르면(형제가 같이 쓰는 휴대폰 등)
   * mine=false와 내용 없는 글만 준다.
   */
  @PostMapping("/message")
  public ResponseEntity<Map<String, Object>> message(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Phone phone) {
    var me = codi.consentedMe(p);
    boolean mine = phone.endpoint() != null && targets.findByEndpointHash(hash(phone.endpoint()))
        .filter(t -> t.ownedBy(me.businessId(), me.code().getStudentId())).isPresent();
    var letters = mine ? unread(me.businessId(), me.code().getStudentId()) : List.<StudentCodiMessage>of();
    if (!letters.isEmpty()) {
      String letter = letters.getLast().getBody();
      return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store")
          .body(Map.of("mine", true, "title", "선생님이 보낸 글", "body", letter.length() <= 300 ? letter : letter.substring(0, 299) + "…"));
    }
    var items = mine ? homework(me.businessId(), me.code().getStudentId()) : List.<LessonView>of();
    String learned = items.stream().map(LessonView::lessonRange).filter(s -> !StudentCodiBriefing.blank(s)).distinct()
        .collect(Collectors.joining(", "));
    var exams = mine ? packs.waiting(me.businessId(), me.code().getStudentId()) : List.<StudyPackAppExams.Waiting>of();
    String fresh = exams.isEmpty() ? "" : "풀 문제: " + exams.stream().map(StudyPackAppExams.Waiting::title).collect(Collectors.joining(", "));
    String body = !mine ? "코디 앱을 열어 숙제를 확인해 줘." : items.isEmpty() ? (fresh.isEmpty() ? "숙제가 적히면 여기로 알려 줄게." : fresh)
        : (fresh.isEmpty() ? "" : fresh + "\n") + (learned.isEmpty() ? "" : "지난 공부: " + learned + "\n") + "숙제: "
            + items.stream().map(LessonView::nextHomework).distinct().collect(Collectors.joining(" / "));
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .body(Map.of("mine", mine, "title", "코디 · 숙제 알림", "body", body.length() <= 300 ? body : body.substring(0, 299) + "…"));
  }

  @Scheduled(cron = "0 */10 * * * *", zone = "Asia/Seoul")
  public void tick() {
    LocalDateTime now = LocalDateTime.now(clock);
    if (now.getHour() < DAY_START || now.getHour() >= DAY_END) return;
    Map<Long, Map<Long, List<String>>> weekdays = new HashMap<>();
    for (var target : targets.findAll()) {
      try {
        if (unread(target.getBusinessId(), target.getStudentId()).stream().anyMatch(m -> m.getNotifiedAt() == null)) {
          tellMessage(target.getBusinessId(), target.getStudentId()); // 숙제는 다음 10분에
          continue;
        }
        tell(target, now, weekdays);
      } catch (RuntimeException e) {
        log.warn("student codi push failed. id={} type={}", target.getPushId(), e.getClass().getSimpleName());
      }
    }
  }

  /** 학원이 보낸 글을 학생이 알림을 켠 휴대폰 모두에 알린다. 밤이거나 하나도 못 보냈으면 다음 tick이 다시 한다. */
  void tellMessage(Long businessId, Long studentId) {
    LocalDateTime now = LocalDateTime.now(clock);
    if (now.getHour() < DAY_START || now.getHour() >= DAY_END) return;
    boolean told = false;
    for (var target : targets.findByBusinessIdAndStudentId(businessId, studentId)) {
      try {
        int status = sender.send(target.getEndpoint());
        if (status == 404 || status == 410) targets.delete(target);
        told |= status / 100 == 2;
      } catch (RuntimeException e) {
        log.warn("student codi message push failed. id={} type={}", target.getPushId(), e.getClass().getSimpleName());
      }
    }
    if (!told) return;
    var letters = unread(businessId, studentId);
    letters.forEach(m -> m.notified(now));
    messages.saveAll(letters);
  }

  private List<StudentCodiMessage> unread(Long businessId, Long studentId) {
    return messages.findByBusinessIdAndStudentIdAndFromAcademyAndReadAtIsNullOrderByMessageIdAsc(businessId, studentId, true);
  }

  private void tell(StudentCodiPushTarget target, LocalDateTime now, Map<Long, Map<Long, List<String>>> weekdays) {
    LocalDate today = now.toLocalDate();
    var items = homework(target.getBusinessId(), target.getStudentId());
    LocalDateTime assigned = newest(packs.waiting(target.getBusinessId(), target.getStudentId()));
    boolean newExam = assigned != null && (target.getExamToldAt() == null || assigned.isAfter(target.getExamToldAt()));
    if (items.isEmpty() && !newExam) return;
    // 학생이 스스로 적은 숙제는 방금 본 것이라 바로 울리지 않고 수업 전날에만 알린다.
    String hash = academyHash(items);
    boolean byAcademy = hash != null && !hash.equals(target.getHomeworkHash());
    String tomorrow = today.plusDays(1).getDayOfWeek().name().substring(0, 3);
    boolean eve = !items.isEmpty() && now.getHour() >= REMIND_HOUR && !today.equals(target.getRemindedOn())
        && weekdays.computeIfAbsent(target.getBusinessId(), this::weekdays)
            .getOrDefault(target.getStudentId(), List.of()).contains(tomorrow);
    if (!byAcademy && !eve && !newExam) return;
    int status = sender.send(target.getEndpoint());
    if (status == 404 || status == 410) { targets.delete(target); return; } // 앱을 지웠거나 알림을 끈 휴대폰
    if (status / 100 != 2) return; // 다음 10분에 다시
    if (hash != null) target.told(hash);
    if (eve) target.reminded(today);
    if (newExam) target.examTold(assigned);
    targets.save(target);
  }

  /** 아직 내지 않은 학원 예상문제 가운데 가장 늦은 배정 시각. 없으면 null. */
  private static LocalDateTime newest(List<StudyPackAppExams.Waiting> waiting) {
    return waiting.isEmpty() ? null : waiting.getFirst().assignedAt();
  }

  private Map<Long, List<String>> weekdays(Long businessId) {
    return attendance.studentOverview(businessId).stream().filter(r -> r.weekdays() != null)
        .collect(Collectors.toMap(EasyAttendanceService.StudentOverviewRow::studentId,
            EasyAttendanceService.StudentOverviewRow::weekdays, (a, b) -> a));
  }

  /** 최근 2주 안에서 숙제가 적힌 가장 새 날의 숙제 모두. */
  @SuppressWarnings("unchecked")
  private List<LessonView> homework(Long businessId, Long studentId) {
    String from = LocalDate.now(clock).minusDays(FRESH_DAYS).toString();
    var recent = ((List<LessonView>) lessons.studentBook(businessId, studentId).getOrDefault("lessons", List.of())).stream()
        .filter(l -> !StudentCodiBriefing.blank(l.nextHomework()) && l.lessonDate().compareTo(from) >= 0).toList();
    return recent.stream().filter(l -> l.lessonDate().equals(recent.getFirst().lessonDate())).toList();
  }

  /** 학원에서 적은 숙제의 표시. 없으면 null. */
  private static String academyHash(List<LessonView> items) {
    String all = items.stream().filter(l -> !StudentCodiStudyLog.SOURCE.equals(l.source()))
        .map(l -> l.lessonRecordId() + ":" + l.nextHomework()).collect(Collectors.joining("\n"));
    return all.isEmpty() ? null : hash(all);
  }

  private static String hash(String s) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
