package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.SchoolOrders;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 원장용 앱 휴대폰 알림(원장 지시 2026-12-24 「학생이 적거나 말하면 선생님께 바로」). 신호만 보내고 내용은 휴대폰이 선생님 로그인으로 가져간다.
 */
@RestController
@RequestMapping("/api/tutor/easy/teacher-app/push")
public class TeacherAppPush {
  private static final Logger log = LoggerFactory.getLogger(TeacherAppPush.class);
  private final EasyTutorAccessService access;
  private final TeacherAppPushTargetRepository targets;
  private final StudentCodiPushSender sender;
  private final StudentCodiMessageRepository messages;
  private final EasyStudentRepository students;
  private final TeacherAppNews news;
  private SchoolOrders orders;

  @Autowired(required = false)
  void setOrders(SchoolOrders orders) {
    this.orders = orders;
  }

  public TeacherAppPush(EasyTutorAccessService access, TeacherAppPushTargetRepository targets, StudentCodiPushSender sender,
      StudentCodiMessageRepository messages, EasyStudentRepository students, TeacherAppNews news) {
    this.access = access;
    this.targets = targets;
    this.sender = sender;
    this.messages = messages;
    this.students = students;
    this.news = news;
  }

  /** test = 방금 켰으니 한 번 울려 본다. 앱을 열 때마다 조용히 다시 부르면 학원이 늘거나 바뀐 것을 맞춘다. */
  public record Phone(String endpoint, boolean test) {}

  @GetMapping("/key")
  public Map<String, Object> key() { return Map.of("key", sender.publicKey()); }

  @PostMapping
  public Map<String, Object> on(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Phone phone) {
    var mine = businesses(p);
    if (mine.isEmpty()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "학원 계정만 켤 수 있습니다.");
    if (phone.endpoint() == null || phone.endpoint().length() > 1000 || !StudentCodiPushSender.allowed(phone.endpoint())) {
      throw new IllegalArgumentException("이 브라우저의 알림은 아직 지원하지 않습니다.");
    }
    if (phone.test() && sender.send(phone.endpoint()) / 100 != 2) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "알림을 켜지 못했어요. 잠시 뒤 다시 눌러 주세요.");
    }
    String hash = StudentCodiPush.hash(phone.endpoint());
    var had = targets.findByEndpointHash(hash);
    targets.deleteAll(had.stream().filter(t -> !p.userId().equals(t.getUserId()) || !mine.contains(t.getBusinessId())).toList());
    var kept = had.stream().filter(t -> p.userId().equals(t.getUserId())).map(TeacherAppPushTarget::getBusinessId).toList();
    var now = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
    targets.saveAll(mine.stream().filter(id -> !kept.contains(id))
        .map(id -> new TeacherAppPushTarget(p.userId(), id, phone.endpoint(), hash, now)).toList());
    return Map.of("on", true);
  }

  /** 알림에 보일 글: 방금 울린 새 기능 소식이 있으면 그것, 아니면 아직 안 읽은 학생 글 가운데 가장 새것. */
  @PostMapping("/message")
  public ResponseEntity<Map<String, Object>> message(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody(required = false) Phone phone) {
    var told = news.pending(p.userId(), phone == null ? null : phone.endpoint());
    if (told.isPresent()) return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(told.get());
    // 의뢰 알림은 울린 직후(10분)에만 보인다. 그 뒤에는 원장용 앱 첫 화면과 포인트 관리에 남아 있다.
    var order = orders != null && "ADMIN".equals(p.role()) ? orders.newest(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(10)) : null;
    if (order != null) {
      return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(Map.of("title", "새 예상문제 의뢰",
          "body", order.get("school") + " " + StudentCodiAdmissions.gradeLabel(null, ((Number) order.get("grade")).intValue()) + " "
              + order.get("subject") + " " + order.get("count") + "문항"));
    }
    var letter = messages.findFirstByBusinessIdInAndFromAcademyAndReadAtIsNullOrderByMessageIdDesc(businesses(p), false);
    String title = letter.flatMap(m -> students.findById(m.getStudentId())).map(EasyStudent::getName).orElse("코디 원장용");
    String body = letter.map(StudentCodiMessage::getBody).orElse("학생이 글을 보내면 여기로 알려 드려요.");
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .body(Map.of("title", title, "body", body.length() <= 300 ? body : body.substring(0, 299) + "…"));
  }

  /** 학생 글이 저장된 뒤 따로 보낸다. 알림이 늦거나 실패해도 학생 화면은 기다리지 않고 글은 남는다. */
  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void tell(StudentCodiMessages.Written written) {
    if (written.academy()) return;
    ring(targets.findByBusinessId(written.businessId()));
  }

  /** 새 예상문제 의뢰는 관리자에게만. 학원이 여럿이어도 휴대폰 하나에 한 번만 울린다. */
  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void ordered(SchoolOrders.Ordered order) {
    ring(targets.findAdmins().stream().collect(Collectors.toMap(TeacherAppPushTarget::getEndpointHash, t -> t, (a, b) -> a)).values());
  }

  private void ring(Collection<TeacherAppPushTarget> phones) {
    for (var target : phones) {
      try {
        int status = sender.send(target.getEndpoint());
        if (status == 404 || status == 410) targets.delete(target); // 앱을 지웠거나 알림을 끈 휴대폰
      } catch (RuntimeException e) {
        log.warn("teacher app push failed. id={} type={}", target.getPushId(), e.getClass().getSimpleName());
      }
    }
  }

  private List<Long> businesses(AuthenticatedPrincipal p) {
    return access.allowedBusinesses(p).stream().map(EasyBusinessResponse::businessId).toList();
  }
}
