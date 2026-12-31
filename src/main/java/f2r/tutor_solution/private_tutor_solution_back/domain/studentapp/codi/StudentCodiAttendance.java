package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyClassMember;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyClassMemberRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.EventView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTaxCalendar;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 학생이 앱에서 직접 누르는 등원·하원(원장 지시 2026-12-23). 출결부에 지금 시각으로 바로 적힌다. 학생 번호·시각은 받지 않고,
 * 하루에 구분마다 한 번만 적는다. 잘못 누른 기록은 원장이 출결부에서 정정한다. 위치는 확인하지 않는다.
 */
@RestController
@RequestMapping("/api/naesintest/app/codi/attendance")
public class StudentCodiAttendance {
  static final String NOTE = "학생이 앱에서 표시";
  private static final List<String> TYPES = List.of("CHECK_IN", "CHECK_OUT");
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

  private final StudentCodiService codi;
  private final StudentCodiUsage usage;
  private final EasyAttendanceService attendance;
  private final EasyClassMemberRepository members;
  private final EasyTaxCalendar calendar;

  public StudentCodiAttendance(StudentCodiService codi, StudentCodiUsage usage, EasyAttendanceService attendance,
      EasyClassMemberRepository members, EasyTaxCalendar calendar) {
    this.codi = codi;
    this.usage = usage;
    this.attendance = attendance;
    this.members = members;
    this.calendar = calendar;
  }

  public record Mark(String eventType) {}

  @GetMapping
  @Transactional
  public ResponseEntity<Map<String, Object>> today(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return view(me(p));
  }

  @PostMapping
  @Transactional
  public ResponseEntity<Map<String, Object>> mark(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Mark mark) {
    if (mark == null || mark.eventType() == null || !TYPES.contains(mark.eventType())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "등원이나 하원을 골라 줘.");
    }
    var me = me(p);
    Long business = me.businessId();
    Long student = me.code().getStudentId();
    if (!attendance.alreadyRecordedForApproval(business, student, mark.eventType(), usage.todayKst())) {
      attendance.record(business, new EasyAttendanceService.RecordForm(onlyClass(business, student), student,
          mark.eventType(), null, NOTE));
    }
    return view(me);
  }

  private StudentCodiService.Me me(AuthenticatedPrincipal p) {
    var me = StudentCodiService.academyOnly(codi.me(p));
    if (!me.profile().consented()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "먼저 「시작하기」를 눌러 줘.");
    return me;
  }

  /** 이 학원에서 다니는 반이 하나일 때만 그 반에 적는다. 없거나 여럿이면 반 없이 적는다. */
  private Long onlyClass(Long business, Long student) {
    LocalDate today = usage.todayKst();
    var classes = members.findAllByStudent_StudentIdAndReleasedOnIsNull(student).stream().filter(m -> m.activeOn(today))
        .map(EasyClassMember::getEasyClass).filter(c -> c.isActive() && business.equals(c.getBusiness().getBusinessId())).toList();
    return classes.size() == 1 ? classes.getFirst().getClassId() : null;
  }

  private ResponseEntity<Map<String, Object>> view(StudentCodiService.Me me) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("checkIn", time(me, "CHECK_IN"));
    out.put("checkOut", time(me, "CHECK_OUT"));
    out.put("classDay", classDay(me));
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(out);
  }

  /** 오늘이 이 학생의 수업 요일인가. 원장 현황판과 같은 규칙이며, 요일을 모르면 null. 공휴일은 쉬는 날로 본다(원장 지시 2026-12-24). */
  private Boolean classDay(StudentCodiService.Me me) {
    LocalDate today = usage.todayKst();
    if (calendar.isHoliday(today)) return false;
    return attendance.studentOverview(me.businessId(), today).stream()
        .filter(r -> r.studentId().equals(me.code().getStudentId())).findFirst()
        .filter(r -> r.weekdays() != null && !r.weekdays().isEmpty())
        .map(r -> r.weekdays().contains(today.getDayOfWeek().name().substring(0, 3))).orElse(null);
  }

  private String time(StudentCodiService.Me me, String type) {
    return attendance.activeEventOn(me.businessId(), me.code().getStudentId(), type, usage.todayKst())
        .map(EventView::occurredAt).map(TIME::format).orElse(null);
  }
}
