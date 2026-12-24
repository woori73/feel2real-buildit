package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 「선생님과 이야기」 방의 코디(원장 지시 2026-12-24 「수행평가에서 코디와 함께 셋이」).
 * 수행평가 이야기나 「코디」를 부르는 글에만 들어오고, 그 밖에는 AI를 부르지 않는다.
 */
@Component
class StudentCodiRoom {
  private static final Logger log = LoggerFactory.getLogger(StudentCodiRoom.class);
  private static final Pattern CALL = Pattern.compile("수행|코디");
  /** 코디 답 바로 뒤에 학생이 이어 쓴 글로 볼 시간(분). */
  static final int FOLLOW_MINUTES = 30;
  static final int TALK = 12;

  private final StudentCodiMessageRepository messages;
  private final StudentCodiService codi;
  private final Clock clock;

  @Autowired
  StudentCodiRoom(StudentCodiMessageRepository messages, StudentCodiService codi) {
    this(messages, codi, Clock.system(ZoneId.of("Asia/Seoul")));
  }

  StudentCodiRoom(StudentCodiMessageRepository messages, StudentCodiService codi, Clock clock) {
    this.messages = messages;
    this.codi = codi;
    this.clock = clock;
  }

  /** 글이 저장된 뒤 따로 답한다. 늦거나 실패해도 사람끼리의 대화는 그대로 간다. */
  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void listen(StudentCodiMessages.Written written) {
    try {
      var recent = messages.findTop100ByBusinessIdAndStudentIdOrderByMessageIdDesc(written.businessId(), written.studentId()).stream()
          .filter(m -> m.getMessageId() <= written.messageId()).limit(TALK).toList();
      if (!called(recent, written.messageId())) return;
      codi.roomReply(written.businessId(), written.studentId(), talk(recent)).ifPresent(text ->
          messages.save(StudentCodiMessage.fromCodi(written.businessId(), written.studentId(),
              text.length() <= StudentCodiMessages.MAX ? text : text.substring(0, StudentCodiMessages.MAX - 1) + "…",
              LocalDateTime.now(clock))));
    } catch (RuntimeException e) {
      log.warn("room codi failed. message={} type={}", written.messageId(), e.getClass().getSimpleName());
    }
  }

  /** recent = 새 글부터. 숙제 알림 같은 정해진 글에는 답하지 않는다. */
  static boolean called(List<StudentCodiMessage> recent, Long messageId) {
    if (recent.isEmpty() || !recent.getFirst().getMessageId().equals(messageId)) return false; // 그새 지운 글
    var last = recent.getFirst();
    if (last.getTaskKind() != null) return false;
    if (CALL.matcher(last.getBody()).find()) return true;
    if (last.isFromAcademy() || recent.size() < 2) return false;
    var before = recent.get(1);
    return before.isByCodi() && before.getCreatedAt().plusMinutes(FOLLOW_MINUTES).isAfter(last.getCreatedAt());
  }

  static String talk(List<StudentCodiMessage> recent) {
    return recent.reversed().stream()
        .map(m -> (m.isByCodi() ? "코디: " : m.isFromAcademy() ? "선생님: " : "학생: ") + m.getBody())
        .collect(Collectors.joining("\n"));
  }
}
