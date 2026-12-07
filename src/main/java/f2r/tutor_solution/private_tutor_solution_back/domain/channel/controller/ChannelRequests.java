package f2r.tutor_solution.private_tutor_solution_back.domain.channel.controller;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.service.ChannelScheduleService;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** REST·MCP 요청 본문(Map) → 예약 값. 요일은 MON·월, 채널은 YOUTUBE·유튜브 둘 다 받는다. */
public final class ChannelRequests {
  private ChannelRequests() {}

  private static final List<String> KO_DAYS = List.of("월", "화", "수", "목", "금", "토", "일");

  public static ChannelScheduleService.Spec spec(Map<String, Object> body) {
    return new ChannelScheduleService.Spec(str(body, "topic"), days(body.get("days")), time(str(body, "time")),
        platforms(body.get("platforms")), format(str(body, "format")), integer(body, "lengthSec"));
  }

  /** 수정용: 들어온 값만 채운다. */
  public static ChannelScheduleService.Spec patch(Map<String, Object> body) {
    boolean any = List.of("topic", "days", "time", "platforms", "format", "lengthSec").stream().anyMatch(body::containsKey);
    return any ? spec(body) : null;
  }

  public static String str(Map<String, Object> body, String key) {
    Object v = body.get(key);
    return v == null ? null : String.valueOf(v);
  }

  public static Boolean bool(Map<String, Object> body, String key) {
    Object v = body.get(key);
    return v == null ? null : v instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(v));
  }

  static Integer integer(Map<String, Object> body, String key) {
    Object v = body.get(key);
    if (v == null) return null;
    try {
      return v instanceof Number n ? n.intValue() : Integer.parseInt(String.valueOf(v).trim());
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException(key + "는 숫자여야 합니다.");
    }
  }

  static Set<DayOfWeek> days(Object raw) {
    if (raw == null) return null;
    Set<DayOfWeek> out = EnumSet.noneOf(DayOfWeek.class);
    for (Object o : raw instanceof Collection<?> c ? c : List.of(String.valueOf(raw).split("[,·\\s]+"))) {
      String d = String.valueOf(o).trim().toUpperCase();
      if (d.isEmpty()) continue;
      int ko = KO_DAYS.indexOf(d.substring(0, 1));
      if (ko >= 0) {
        out.add(DayOfWeek.of(ko + 1));
        continue;
      }
      DayOfWeek match = null;
      for (DayOfWeek w : DayOfWeek.values()) if (w.name().startsWith(d.length() >= 3 ? d.substring(0, 3) : d)) match = w;
      if (match == null) throw new IllegalArgumentException("요일을 알 수 없습니다: " + o);
      out.add(match);
    }
    return out;
  }

  static Set<ChannelPlatform> platforms(Object raw) {
    if (raw == null) return null;
    Set<ChannelPlatform> out = EnumSet.noneOf(ChannelPlatform.class);
    for (Object o : raw instanceof Collection<?> c ? c : List.of(String.valueOf(raw).split("[,·\\s]+"))) {
      if (!String.valueOf(o).isBlank()) out.add(ChannelPlatform.parse(String.valueOf(o)));
    }
    return out;
  }

  static LocalTime time(String raw) {
    if (raw == null || raw.isBlank()) return null;
    try {
      return LocalTime.parse(raw.trim().length() == 4 ? "0" + raw.trim() : raw.trim());
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("시각은 HH:mm(예: 18:00)으로 주세요.");
    }
  }

  static ChannelSchedule.Format format(String raw) {
    if (raw == null || raw.isBlank()) return null;
    String v = raw.trim().toUpperCase();
    if (v.contains("쇼츠") || v.contains("릴스")) return ChannelSchedule.Format.SHORTS;
    if (v.contains("인강")) return ChannelSchedule.Format.LECTURE;
    try {
      return ChannelSchedule.Format.valueOf(v);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("형식은 SHORTS 또는 LECTURE입니다.");
    }
  }
}
