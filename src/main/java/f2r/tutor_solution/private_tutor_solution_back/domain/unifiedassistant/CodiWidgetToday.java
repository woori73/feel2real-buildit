package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAttendanceEventRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.ClassView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 홈 화면 위젯의 「오늘 할 일」 2~3줄. 읽기 전용이며 학생 이름은 넣지 않는다. */
@Service
@RequiredArgsConstructor
class CodiWidgetToday {
  static final int MAX_LINES = 3;
  static final String EMPTY = "오늘 챙길 일이 없어요. 눌러서 말해 보세요.";

  private final EasyTutorAccessService access;
  private final EasyAttendanceService attendance;
  private final EasyLessonRecordService records;
  private final EasyAttendanceEventRepository events;

  record Today(LocalDate date, List<String> lines) {}

  @Transactional(readOnly = true)
  Today read(AuthenticatedPrincipal owner) {
    LocalDate today = LocalDate.now(KstTime.ZONE);
    Long business = access.allowedBusinesses(owner).stream().findFirst().map(b -> b.businessId()).orElse(null);
    return forBusiness(business, today);
  }

  /** 학원 업무 공간이 없는 개인 비서: 학원 항목(수업·출결·채점) 없이 빈 안내만. */
  Today personal() {
    return forBusiness(null, LocalDate.now(KstTime.ZONE));
  }

  Today forBusiness(Long business, LocalDate today) {
    if (business == null) return new Today(today, List.of(EMPTY));
    int checkedIn = events.findByBusiness_BusinessIdAndOccurredOnAndSupersededFalseOrderByOccurredAtDesc(business, today).size();
    return new Today(today, lines(today, attendance.listClasses(business, false), records.pending(business).size(), checkedIn));
  }

  static List<String> lines(LocalDate today, List<ClassView> classes, int pendingGradings, int attendanceEvents) {
    String day = today.getDayOfWeek().name().substring(0, 3);
    List<ClassView> todays = classes.stream()
        .filter(c -> c.weekdays() != null && c.weekdays().contains(day))
        .sorted(Comparator.comparing(c -> c.startTime() == null ? "99:99" : c.startTime()))
        .toList();
    List<String> lines = new ArrayList<>();
    if (!todays.isEmpty()) {
      ClassView first = todays.getFirst();
      String at = first.startTime() == null ? "" : first.startTime() + " ";
      lines.add("오늘 수업 " + todays.size() + "개 · 첫 수업 " + at + first.name());
      lines.add(attendanceEvents == 0 ? "출결 기록 아직 없음" : "출결 기록 " + attendanceEvents + "건");
    }
    if (pendingGradings > 0) lines.add("채점 기다리는 답지 " + pendingGradings + "건");
    if (lines.isEmpty()) lines.add(EMPTY);
    return List.copyOf(lines.subList(0, Math.min(MAX_LINES, lines.size())));
  }
}
