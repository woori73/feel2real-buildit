package f2r.tutor_solution.private_tutor_solution_back.domain.pilotrecord;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentCodiReport;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberNumbers;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 실증 기록: 하루가 끝나면 소상공인 앱과 재원생 앱의 그날 합계를 굳혀 둔다(원장 지시 2026-12-29).
 * 원본은 회원이 지우거나 보관 기간이 지나면 사라지지만, 굳힌 숫자는 고치거나 지우지 않는다. 이름·글 내용은 담지 않는다.
 */
@Component
public class PilotRecord {
  private static final Logger log = LoggerFactory.getLogger(PilotRecord.class);
  static final LocalDate START = LocalDate.of(2026, 12, 23);
  static final String MEMBER = "MEMBER", STUDENT = "STUDENT:";

  private final JdbcTemplate db;
  private final CodiMemberNumbers members;
  private final StudentCodiReport students;
  private final ObjectMapper json;

  PilotRecord(JdbcTemplate db, CodiMemberNumbers members, StudentCodiReport students, ObjectMapper json) {
    this.db = db;
    this.members = members;
    this.students = students;
    this.json = json;
  }

  /** 매시 5분에 어제까지 빠진 날을 채운다. 배포나 재시작으로 자정을 놓쳐도 다음 시간에 채워진다. */
  @Scheduled(cron = "0 5 * * * *", zone = "Asia/Seoul")
  public void saveFinishedDays() {
    save(LocalDate.now(KstTime.ZONE).minusDays(1));
  }

  void save(LocalDate last) {
    var saved = new HashSet<String>();
    db.query("SELECT day, scope FROM pilot_daily_numbers", rs -> { saved.add(rs.getString(1) + " " + rs.getString(2)); });
    var academies = db.queryForList("SELECT DISTINCT business_id FROM student_codi_profiles", Long.class);
    for (var day = START; !day.isAfter(last); day = day.plusDays(1)) {
      LocalDate one = day;
      if (!saved.contains(one + " " + MEMBER)) keep(one, MEMBER, () -> members.daily(one));
      for (Long academy : academies)
        if (!saved.contains(one + " " + STUDENT + academy)) keep(one, STUDENT + academy, () -> students.daily(academy, one));
    }
  }

  /** 한 앱의 숫자를 세지 못해도 다른 앱과 다른 날은 남긴다. 이미 굳힌 날은 그대로 둔다. */
  private void keep(LocalDate day, String scope, Supplier<Map<String, Object>> numbers) {
    try {
      db.update("INSERT IGNORE INTO pilot_daily_numbers (day, scope, numbers, saved_at) VALUES (?,?,?,?)",
          day, scope, json.writeValueAsString(numbers.get()), LocalDateTime.now(KstTime.ZONE));
    } catch (RuntimeException | JsonProcessingException failure) {
      log.warn("실증 기록을 남기지 못했습니다: {} {} {}", day, scope, failure.getClass().getSimpleName());
    }
  }

  /** from~to(한국 날짜, 둘 다 포함)의 굳힌 숫자. 오늘은 하루가 끝난 뒤 들어온다. */
  List<Map<String, Object>> saved(LocalDate from, LocalDate to) {
    var out = new ArrayList<Map<String, Object>>();
    db.query("SELECT day, scope, numbers, saved_at FROM pilot_daily_numbers WHERE day>=? AND day<=? ORDER BY day, scope", rs -> {
      var row = new LinkedHashMap<String, Object>();
      row.put("date", rs.getString(1));
      row.put("app", rs.getString(2));
      try {
        row.put("numbers", json.readValue(rs.getString(3), Map.class));
      } catch (JsonProcessingException broken) {
        throw new IllegalStateException(broken);
      }
      row.put("savedAt", rs.getTimestamp(4).toLocalDateTime().toString());
      out.add(row);
    }, from, to);
    return out;
  }
}
