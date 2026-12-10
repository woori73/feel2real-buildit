package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 날짜가 된 예정 지출을 매일 분개한다(한국 시간 0시 7분). 예정은 그 전까지 손익에 들어가지 않는다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class EasyScheduledLedgerJob {

  private final EasyLedgerAutopilot autopilot;

  @Scheduled(cron = "0 7 0 * * *", zone = "Asia/Seoul")
  public void releaseDue() {
    try {
      int released = autopilot.releaseDue();
      if (released > 0) log.info("[easy-ledger] 예정 지출 {}건을 분개 대상으로 넘겼습니다.", released);
    } catch (RuntimeException e) {
      log.warn("[easy-ledger] 예정 지출 분개 실패 — 다음 실행에서 다시 시도합니다: {}", e.getMessage());
    }
  }
}
