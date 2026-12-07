package f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 「매주 월·목 19시에 인강 쇼츠 올려 줘」 같은 발행 예약. 자동 발행은 기본 꺼짐(검토 후 발행). */
@Entity
@Table(name = "codi_channel_schedules")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChannelSchedule {

  /** SHORTS: 세로 9:16·60초 이하 쇼츠/릴스. LECTURE: 일반 인강(유튜브 일반 영상). */
  public enum Format { SHORTS, LECTURE }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "owner_user_id", nullable = false)
  private Long ownerUserId;

  @Column(name = "title", nullable = false, length = 150)
  private String title;

  @Column(name = "topic", nullable = false, length = 500)
  private String topic;

  /** 쉼표 구분 ChannelPlatform 이름. */
  @Column(name = "platforms", nullable = false, length = 40)
  private String platforms;

  /** 쉼표 구분 MON..SUN. */
  @Column(name = "days_of_week", nullable = false, length = 40)
  private String daysOfWeek;

  @Column(name = "run_time", nullable = false)
  private LocalTime runTime;

  @Enumerated(EnumType.STRING)
  @Column(name = "format", nullable = false, length = 20)
  private Format format;

  @Column(name = "length_sec", nullable = false)
  private int lengthSec;

  @Column(name = "auto_publish", nullable = false)
  private boolean autoPublish;

  @Column(name = "enabled", nullable = false)
  private boolean enabled;

  @Column(name = "last_run_on")
  private LocalDate lastRunOn;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  public static ChannelSchedule of(Long ownerUserId, String title, String topic, Set<ChannelPlatform> platforms,
      Set<DayOfWeek> days, LocalTime runTime, Format format, int lengthSec) {
    ChannelSchedule s = new ChannelSchedule();
    s.ownerUserId = ownerUserId;
    s.title = title;
    s.topic = topic;
    s.setPlatformSet(platforms);
    s.setDaySet(days);
    s.runTime = runTime;
    s.format = format;
    s.lengthSec = lengthSec;
    s.enabled = true;
    s.autoPublish = false;
    return s;
  }

  public Set<ChannelPlatform> platformSet() {
    Set<ChannelPlatform> out = EnumSet.noneOf(ChannelPlatform.class);
    for (String p : split(platforms)) out.add(ChannelPlatform.valueOf(p));
    return out;
  }

  public void setPlatformSet(Set<ChannelPlatform> set) {
    if (set == null || set.isEmpty()) throw new IllegalArgumentException("올릴 채널을 하나 이상 골라 주세요.");
    this.platforms = EnumSet.copyOf(set).stream().map(Enum::name).collect(Collectors.joining(","));
  }

  public Set<DayOfWeek> daySet() {
    Set<DayOfWeek> out = EnumSet.noneOf(DayOfWeek.class);
    for (String d : split(daysOfWeek)) out.add(DayOfWeek.valueOf(d));
    return out;
  }

  public void setDaySet(Set<DayOfWeek> set) {
    if (set == null || set.isEmpty()) throw new IllegalArgumentException("올릴 요일을 하나 이상 정해 주세요.");
    this.daysOfWeek = EnumSet.copyOf(set).stream().map(Enum::name).collect(Collectors.joining(","));
  }

  public boolean isScheduledOn(LocalDate date) {
    return daySet().contains(date.getDayOfWeek());
  }

  private static List<String> split(String csv) {
    if (csv == null || csv.isBlank()) return List.of();
    return Arrays.stream(csv.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
  }

  @PrePersist
  void onCreate() {
    createdAt = ChannelTimes.now();
    updatedAt = createdAt;
  }

  @PreUpdate
  void onUpdate() {
    updatedAt = ChannelTimes.now();
  }
}
