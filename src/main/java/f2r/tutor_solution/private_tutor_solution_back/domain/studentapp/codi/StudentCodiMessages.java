package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 학생 앱 「선생님과 이야기」. 학생 번호는 받지 않고 로그인한 학생 본인의 글만 다룬다. 학원 쪽은 {@link TeacherAppController}. */
@RestController
@RequestMapping("/api/naesintest/app/codi/messages")
public class StudentCodiMessages {
  static final int MAX = 1000;
  private final StudentCodiService codi;
  private final StudentCodiMessageRepository messages;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  @Autowired
  public StudentCodiMessages(StudentCodiService codi, StudentCodiMessageRepository messages, ApplicationEventPublisher events) {
    this(codi, messages, events, Clock.system(ZoneId.of("Asia/Seoul")));
  }

  StudentCodiMessages(StudentCodiService codi, StudentCodiMessageRepository messages, ApplicationEventPublisher events, Clock clock) {
    this.codi = codi;
    this.messages = messages;
    this.events = events;
    this.clock = clock;
  }

  public record Send(String body) {}

  /** 방에 사람이 글을 남겼다. 원장용 앱 알림({@link TeacherAppPush})과 코디({@link StudentCodiRoom})가 듣는다. */
  public record Written(Long messageId, Long businessId, Long studentId, boolean academy) {}

  /** mine = 보는 사람이 보낸 글. read = 받은 쪽이 읽었는가. task = 알린 일(HOMEWORK), result = 학원이 확인한 결과.
   * codi = 코디가 쓴 글(양쪽 모두 mine=false). */
  public record View(Long id, boolean mine, String body, String at, boolean read, String task, String result, boolean codi) {}

  @GetMapping
  @Transactional
  public ResponseEntity<List<View>> mine(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    var me = StudentCodiService.academyOnly(codi.consentedMe(p));
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .body(thread(me.businessId(), me.code().getStudentId(), false));
  }

  @PostMapping
  @Transactional
  public List<View> send(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Send send) {
    var me = StudentCodiService.academyOnly(codi.consentedMe(p));
    write(me.businessId(), me.code().getStudentId(), false, send == null ? null : send.body());
    return thread(me.businessId(), me.code().getStudentId(), false);
  }

  @DeleteMapping("/{id}")
  @Transactional
  public List<View> remove(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id) {
    var me = StudentCodiService.academyOnly(codi.consentedMe(p));
    delete(id, me.businessId(), me.code().getStudentId(), false);
    return thread(me.businessId(), me.code().getStudentId(), false);
  }

  /** 최근 100개를 오래된 글부터. 여는 것이 곧 읽음이다. */
  @Transactional
  List<View> thread(Long businessId, Long studentId, boolean academy) {
    var now = LocalDateTime.now(clock);
    messages.findByBusinessIdAndStudentIdAndFromAcademyAndReadAtIsNullOrderByMessageIdAsc(businessId, studentId, !academy)
        .forEach(m -> m.read(now));
    var recent = new ArrayList<>(messages.findTop100ByBusinessIdAndStudentIdOrderByMessageIdDesc(businessId, studentId));
    Collections.reverse(recent);
    return recent.stream().map(m -> new View(m.getMessageId(), !m.isByCodi() && m.isFromAcademy() == academy, m.getBody(),
        m.getCreatedAt().toString(), m.getReadAt() != null, m.getTaskKind(), m.getTaskResult(), m.isByCodi())).toList();
  }

  @Transactional
  StudentCodiMessage write(Long businessId, Long studentId, boolean academy, String body) {
    String text = body == null ? "" : body.strip();
    if (text.isEmpty()) throw new IllegalArgumentException("보낼 글을 써 주세요.");
    if (text.length() > MAX) throw new IllegalArgumentException("한 번에 " + MAX + "자까지 보낼 수 있어요.");
    var saved = messages.save(new StudentCodiMessage(businessId, studentId, academy, text, LocalDateTime.now(clock)));
    events.publishEvent(new Written(saved.getMessageId(), businessId, studentId, academy));
    return saved;
  }

  @Transactional
  void delete(Long id, Long businessId, Long studentId, boolean academy) {
    if (messages.deleteByMessageIdAndBusinessIdAndStudentIdAndFromAcademy(id, businessId, studentId, academy) == 0) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "보낸 글만 지울 수 있어요.");
    }
  }
}
