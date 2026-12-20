package f2r.tutor_solution.private_tutor_solution_back.domain.easy.attendancenotice;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAttendanceEvent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAttendanceEventRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 등·하원 학부모 알림(반자동, 원장 확정 2026-12-20): 출결 기록 뒤 원장이 카톡 공유 화면을 열어 학부모를 고르고
 * 「전송」을 직접 누른다. 서버는 문구만 만들고 아무것도 보내지 않으며 학부모 연락처도 쓰지 않는다.
 */
@Service
public class AttendanceNotice {
  public static final String PATH = "/easy/attendance/notice/";
  static final Set<EasyAttendanceEvent.Type> TYPES = Set.of(EasyAttendanceEvent.Type.CHECK_IN, EasyAttendanceEvent.Type.CHECK_OUT);
  private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("M월 d일 H시 mm분");

  private final EasyAttendanceEventRepository events;
  private final EasyTutorAccessService access;

  public AttendanceNotice(EasyAttendanceEventRepository events, EasyTutorAccessService access) {
    this.events = events;
    this.access = access;
  }

  public record View(String studentLabel, String typeLabel, String text) {}

  /** 학부모 알림을 보낼 수 있는 출결인가(등원·하원만). */
  public static boolean supports(String eventType) {
    return TYPES.stream().anyMatch(t -> t.name().equals(eventType));
  }

  /** 카톡에 채울 문구. 학원 이름·학생 이름·시각만 쓰고 연락처는 넣지 않는다. */
  static String text(String academy, String studentName, EasyAttendanceEvent.Type type, LocalDateTime at) {
    String who = (studentName == null || studentName.isBlank()) ? "자녀가" : studentName.strip() + " 학생이";
    String what = type == EasyAttendanceEvent.Type.CHECK_IN ? "학원에 도착했어요(등원)." : "수업을 마치고 학원을 나섰어요(하원).";
    String head = (academy == null || academy.isBlank()) ? "" : "[" + academy.strip() + "] ";
    return head + who + " " + at.format(WHEN) + "에 " + what;
  }

  @Transactional(readOnly = true)
  public View view(AuthenticatedPrincipal principal, long eventId) {
    EasyAttendanceEvent e = events.findById(eventId).orElseThrow(() -> new AccessDeniedException("출결 기록을 찾을 수 없습니다."));
    var business = access.requireAllowedBusiness(principal, e.getBusiness().getBusinessId());
    if (!TYPES.contains(e.getEventType()) || e.isSuperseded()) {
      throw new IllegalArgumentException("등원·하원 기록만 학부모에게 알릴 수 있습니다.");
    }
    String name = e.getStudent().getName();
    return new View(name, e.getEventType().label(), text(business.getName(), name, e.getEventType(), e.getOccurredAt()));
  }
}
