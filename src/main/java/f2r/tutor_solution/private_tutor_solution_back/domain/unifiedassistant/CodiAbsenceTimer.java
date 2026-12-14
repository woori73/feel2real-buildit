package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class CodiAbsenceTimer {
  private final CodiScheduledAbsences schedules;

  @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
  void tick() {
    for (long id : schedules.due()) {
      try {
        schedules.deliver(id);
      } catch (RuntimeException e) {
        log.warn("코디 결석 알림을 다음 분에 재시도합니다. 원인={}", e.getClass().getSimpleName());
      }
    }
  }
}
