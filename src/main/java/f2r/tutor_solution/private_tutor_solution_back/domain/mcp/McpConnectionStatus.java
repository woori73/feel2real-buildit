package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

public record McpConnectionStatus(String id, String name, boolean revoked, Instant created_at, Instant expires_at) {
  private static final DateTimeFormatter MONTH_DAY =
      DateTimeFormatter.ofPattern("M월 d일").withZone(KstTime.ZONE);

  public record Display(String label, String detail, boolean reconnect) {}

  public boolean activeAt(Instant now) {
    return !revoked && expires_at.isAfter(now) && created_at.plus(180, ChronoUnit.DAYS).isAfter(now);
  }

  public Display displayAt(Instant now) {
    var maximum = created_at.plus(180, ChronoUnit.DAYS);
    if (!activeAt(now))
      return new Display("끊김", "", true);
    if (!maximum.isAfter(now.plus(7, ChronoUnit.DAYS))) {
      var days = Duration.between(now, maximum);
      long remaining = days.toDays() + (days.minusDays(days.toDays()).isZero() ? 0 : 1);
      return new Display("곧 다시 연결", remaining + "일 뒤 다시 연결 필요", true);
    }
    return new Display("연결됨", MONTH_DAY.format(expires_at) + "까지 유지(쓰면 자동 연장)", false);
  }
}
