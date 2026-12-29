package f2r.tutor_solution.private_tutor_solution_back.domain.pilotrecord;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 굳혀 둔 실증 기록 읽기(운영자만). */
@RestController
class PilotRecordController {
  private final PilotRecord record;

  PilotRecordController(PilotRecord record) {
    this.record = record;
  }

  /** 날짜를 비우면 처음부터 어제까지. */
  @GetMapping("/api/admin/easy/pilot-record")
  @PreAuthorize("hasRole('ADMIN')")
  Map<String, Object> read(@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
    List<Map<String, Object>> days = record.saved(from == null ? PilotRecord.START : from, to == null ? LocalDate.now(KstTime.ZONE) : to);
    return Map.of("days", days, "note", "하루가 끝난 뒤 굳힌 숫자라 나중에 줄지 않습니다. 오늘 숫자는 앱별 실증 숫자에서 봅니다."
        + " 지원사업 신청서에는 동의한 회원의 숫자(member-numbers의 agreed)만 씁니다.");
  }
}
