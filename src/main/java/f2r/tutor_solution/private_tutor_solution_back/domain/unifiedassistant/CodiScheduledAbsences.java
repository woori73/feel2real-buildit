package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAttendanceEventRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.*;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class CodiScheduledAbsences {
  public static final String TOOL = "f2r_demo_absence_schedule";
  @Value("${buildit.codi-demo.academy-id:0}") private long demoAcademy;
  private final CodiAppAccess access;
  private final UserRepository users;
  private final EasyTutorAccessService businesses;
  private final EasyAttendanceEventRepository events;
  private final CodiAbsenceScheduleRepository schedules;
  private final InstantSource clock;

  public boolean available(long academy) {
    return academy > 0 && academy == demoAcademy;
  }

  public static Map<String, Object> definition() {
    return Map.of("name", TOOL, "description", "매일 결석 현황을 코디에서 알려 주는 예약을 제안합니다. 서울 시각 HH:mm, 해제는 STOP.",
        "inputSchema", Map.of("type", "object", "additionalProperties", false,
            "properties", Map.of("action", Map.of("type","string","enum",List.of("SET","STOP")),
                "time", Map.of("type","string","pattern","^([01][0-9]|2[0-3]):[0-5][0-9]$")),
            "required", List.of("action")), "annotations", Map.of("readOnlyHint", false));
  }

  public static String preview(JsonNode args) {
    if (args.isObject() && args.size() == 1 && "STOP".equals(args.path("action").asText()))
      return "매일 결석 알림 끄기";
    if (!args.isObject() || args.size() != 2 || !"SET".equals(args.path("action").asText())
        || !args.path("time").asText().matches("([01][0-9]|2[0-3]):[0-5][0-9]"))
      throw new IllegalArgumentException("예약할 시각을 확인해 주세요.");
    return "매일 " + args.get("time").asText() + " 결석 알림";
  }

  @Transactional
  public String apply(AuthenticatedPrincipal owner, long academy, JsonNode args) {
    if (!available(academy) || access.requireAcademy(owner) != academy) throw new AccessDeniedException("학원 권한을 확인해 주세요.");
    var summary = preview(args);
    if ("STOP".equals(args.get("action").asText())) {
      schedules.deleteByOwnerIdAndAcademyId(owner.userId(), academy);
      return "결석 알림 예약을 껐어요.";
    }
    var time = LocalTime.parse(args.get("time").asText());
    schedules.schedule(owner.userId(), academy, time.getHour()*60 + time.getMinute(), CodiAbsenceSchedule.next(time, now()));
    return summary + "을 예약했어요.";
  }

  record View(String time, LocalDateTime nextRun, LocalDateTime reportedAt, Integer absentCount) {}

  @Transactional(readOnly = true)
  public List<View> status(AuthenticatedPrincipal owner) {
    long academy = access.requireAcademy(owner);
    if (!available(academy)) return List.of();
    return schedules.findByOwnerIdAndAcademyId(owner.userId(), academy).stream()
        .map(s -> new View(s.time().toString(), s.getNextRun(), s.getReportedAt(), s.getAbsentCount())).toList();
  }

  List<Long> due() {
    return demoAcademy > 0 ? schedules.due(demoAcademy, now()) : List.of();
  }

  private LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(), KstTime.ZONE); }

  @Transactional
  public void deliver(long id) {
    var s = schedules.lock(id).orElse(null);
    var now = now();
    if (s == null || !available(s.getAcademyId()) || s.getNextRun().isAfter(now)) return;
    var owner = users.findById(s.getOwnerId())
        .map(u -> new AuthenticatedPrincipal(u.getUserId(), u.getLoginId(), u.getRole().name())).orElse(null);
    if (!Long.valueOf(s.getAcademyId()).equals(access.enabledAcademy(owner))) {
      schedules.delete(s);
      return;
    }
    if (now.toLocalTime().isBefore(s.time())) {
      s.advance(now);
      return;
    }
    var ids = businesses.allowedBusinesses(owner.forCodiAcademy(s.getAcademyId())).stream().map(b -> b.businessId()).toList();
    if (ids.isEmpty()) {
      s.advance(now);
      return;
    }
    s.report(now, events.countAbsentStudents(ids, now.toLocalDate(), now));
  }
}
