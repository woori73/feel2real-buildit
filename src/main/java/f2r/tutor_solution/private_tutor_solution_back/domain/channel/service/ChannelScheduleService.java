package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelScheduleRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 발행 예약 CRUD. 만들기는 두 번 부른다: confirmToken 없이 부르면 초안 요약 + 토큰만 돌려주고(저장 안 함), 원장이 동의하면
 * 같은 값 + 토큰으로 다시 불러 저장한다. 자동 발행은 기본 꺼짐이고 예약마다 따로 켠다. 삭제는 예약만 지우고 지난 게시 기록은 남긴다.
 */
@Service
public class ChannelScheduleService {

  public record Spec(String topic, Set<DayOfWeek> days, LocalTime time, Set<ChannelPlatform> platforms,
      ChannelSchedule.Format format, Integer lengthSec) {}

  private final ChannelScheduleRepository schedules;
  private final ChannelProperties properties;

  public ChannelScheduleService(ChannelScheduleRepository schedules, ChannelProperties properties) {
    this.schedules = schedules;
    this.properties = properties;
  }

  /** 말 한마디 → 초안(저장 안 함). */
  public Map<String, Object> draftFromText(Long ownerId, String text) {
    ChannelCommandParser.Draft d = ChannelCommandParser.parse(text);
    Map<String, Object> out = draft(ownerId, new Spec(d.topic(), d.days(), d.time(), d.platforms(), d.format(), null));
    out.put("assumed", d.assumed());
    if (d.autoPublishAsked()) {
      out.put("autoPublishNote", "자동 발행은 예약을 만든 뒤 설정에서 따로 켭니다(기본: 미리보기 카드 → 원장 「올려」).");
    }
    return out;
  }

  /** 구조화된 값 → 초안 요약 + confirmToken(저장 안 함). */
  public Map<String, Object> draft(Long ownerId, Spec spec) {
    Spec s = normalize(spec);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("needsConfirm", true);
    out.put("schedule", specView(s));
    out.put("summary", summary(s));
    out.put("confirmToken", token(ownerId, s));
    out.put("note", "회차마다 인강 " + s.lengthSec() + "초를 만들고(인강 크레딧 사용), 미리보기 카드를 보여 드린 뒤 「올려」라고 하시면 올립니다.");
    return out;
  }

  @Transactional
  public ChannelSchedule create(Long ownerId, Spec spec, String confirmToken) {
    Spec s = normalize(spec);
    if (confirmToken == null || !confirmToken.equals(token(ownerId, s))) {
      throw new IllegalStateException("예약 내용이 확인한 것과 다릅니다. confirmToken 없이 다시 불러 요약을 확인해 주세요.");
    }
    ChannelSchedule schedule = ChannelSchedule.of(ownerId, title(s), s.topic(), s.platforms(), s.days(), s.time(),
        s.format(), s.lengthSec());
    return schedules.save(schedule);
  }

  public List<ChannelSchedule> list(Long ownerId) {
    return schedules.findByOwnerUserIdOrderByIdAsc(ownerId);
  }

  public ChannelSchedule requireOwn(Long ownerId, Long id) {
    ChannelSchedule s = schedules.findById(id).orElse(null);
    if (s == null || !s.getOwnerUserId().equals(ownerId)) throw new IllegalArgumentException("예약을 찾을 수 없습니다.");
    return s;
  }

  /** 켜기/끄기·자동 발행·요일·시각·주제·채널 바꾸기(null은 그대로). */
  @Transactional
  public ChannelSchedule update(Long ownerId, Long id, Boolean enabled, Boolean autoPublish, Spec patch) {
    ChannelSchedule s = requireOwn(ownerId, id);
    if (enabled != null) s.setEnabled(enabled);
    if (autoPublish != null) s.setAutoPublish(autoPublish);
    if (patch != null) {
      if (patch.topic() != null) s.setTopic(cleanTopic(patch.topic()));
      if (patch.days() != null) s.setDaySet(patch.days());
      if (patch.time() != null) s.setRunTime(patch.time().withSecond(0).withNano(0));
      if (patch.platforms() != null) s.setPlatformSet(patch.platforms());
      if (patch.format() != null) s.setFormat(patch.format());
      if (patch.lengthSec() != null) s.setLengthSec(length(patch.format() != null ? patch.format() : s.getFormat(), patch.lengthSec()));
      s.setTitle(title(new Spec(s.getTopic(), s.daySet(), s.getRunTime(), s.platformSet(), s.getFormat(), s.getLengthSec())));
    }
    return schedules.save(s);
  }

  /** 물리 삭제(예약만). 이미 만든 게시물·발행 기록은 남는다. */
  @Transactional
  public void delete(Long ownerId, Long id) {
    schedules.delete(requireOwn(ownerId, id));
  }

  public static Map<String, Object> view(ChannelSchedule s) {
    Map<String, Object> v = new LinkedHashMap<>();
    v.put("id", s.getId());
    v.put("title", s.getTitle());
    v.putAll(specView(new Spec(s.getTopic(), s.daySet(), s.getRunTime(), s.platformSet(), s.getFormat(), s.getLengthSec())));
    v.put("autoPublish", s.isAutoPublish());
    v.put("enabled", s.isEnabled());
    v.put("lastRunOn", s.getLastRunOn() == null ? null : s.getLastRunOn().toString());
    return v;
  }

  Spec normalize(Spec spec) {
    if (spec == null) throw new IllegalArgumentException("예약 내용을 주세요.");
    Set<DayOfWeek> days = spec.days() == null || spec.days().isEmpty() ? null : EnumSet.copyOf(spec.days());
    if (days == null) throw new IllegalArgumentException("올릴 요일을 하나 이상 정해 주세요.");
    Set<ChannelPlatform> platforms = spec.platforms() == null || spec.platforms().isEmpty()
        ? EnumSet.allOf(ChannelPlatform.class) : EnumSet.copyOf(spec.platforms());
    ChannelSchedule.Format format = spec.format() == null ? ChannelSchedule.Format.SHORTS : spec.format();
    LocalTime time = (spec.time() == null ? ChannelCommandParser.DEFAULT_TIME : spec.time()).withSecond(0).withNano(0);
    return new Spec(cleanTopic(spec.topic()), days, time, platforms, format, length(format, spec.lengthSec()));
  }

  int length(ChannelSchedule.Format format, Integer requested) {
    int def = format == ChannelSchedule.Format.SHORTS ? properties.getShortsSeconds() : properties.getLectureSeconds();
    int v = requested == null || requested <= 0 ? def : requested;
    int max = format == ChannelSchedule.Format.SHORTS ? 60 : 600;
    if (v < 20 || v > max) throw new IllegalArgumentException("길이는 20~" + max + "초 사이로 주세요.");
    return v;
  }

  static String cleanTopic(String topic) {
    String t = topic == null ? "" : topic.strip();
    if (t.isEmpty()) t = ChannelCommandParser.DEFAULT_TOPIC;
    ChannelCopyWriter.validate(t);
    return t.length() > 500 ? t.substring(0, 500) : t;
  }

  static String title(Spec s) {
    String days = s.days().stream().map(d -> d.getDisplayName(TextStyle.SHORT, Locale.KOREAN)).collect(Collectors.joining("·"));
    String kind = s.format() == ChannelSchedule.Format.SHORTS ? "인강 쇼츠" : "인강";
    String t = "매주 " + days + " " + kind + " · " + s.topic();
    return t.length() > 150 ? t.substring(0, 150) : t;
  }

  static String summary(Spec s) {
    String platforms = s.platforms().stream().map(ChannelPlatform::label).collect(Collectors.joining("·"));
    return title(s) + " · " + s.time() + " · " + platforms + " · " + s.lengthSec() + "초 · 검토 후 발행";
  }

  static Map<String, Object> specView(Spec s) {
    Map<String, Object> v = new LinkedHashMap<>();
    v.put("topic", s.topic());
    v.put("days", s.days().stream().map(Enum::name).toList());
    v.put("daysLabel", s.days().stream().map(d -> d.getDisplayName(TextStyle.SHORT, Locale.KOREAN)).collect(Collectors.joining("·")));
    v.put("time", s.time().toString());
    v.put("platforms", s.platforms().stream().map(Enum::name).toList());
    v.put("format", s.format().name());
    v.put("lengthSec", s.lengthSec());
    return v;
  }

  static String token(Long ownerId, Spec s) {
    List<String> parts = new ArrayList<>();
    parts.add(String.valueOf(ownerId));
    parts.add(s.topic());
    parts.add(s.days().stream().map(Enum::name).collect(Collectors.joining(",")));
    parts.add(s.time().toString());
    parts.add(s.platforms().stream().map(Enum::name).collect(Collectors.joining(",")));
    parts.add(s.format().name());
    parts.add(String.valueOf(s.lengthSec()));
    try {
      byte[] h = MessageDigest.getInstance("SHA-256").digest(String.join("|", parts).getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(h).substring(0, 24);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
