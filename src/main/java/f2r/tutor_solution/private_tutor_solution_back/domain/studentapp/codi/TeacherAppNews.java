package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 원장용 앱 새 기능 소식(원장 지시 2026-12-24). 알림을 켠 휴대폰에 오전 10시에 한 번만 울리고, 앱 첫 화면에도 한 줄로 보인다.
 * 다음 소식은 {@link #NOW}만 바꾼다.
 */
@Component
public class TeacherAppNews {
  /** ringFrom = 이날부터 휴대폰이 울린다(쉬는 날을 피한다). until = 이날까지만 알리고 보인다. */
  public record News(String id, String title, String body, String url, LocalDate ringFrom, LocalDate until) {}

  static final News NOW = new News("practice-send", "새 기능 · 연습 문제 보내기", "문제를 먼저 보고, 고른 학생의 앱에 보낼 수 있어요.",
      "/dashboard/practice?from=teacher", LocalDate.of(2026, 12, 26), LocalDate.of(2027, 1, 14));

  private static final Logger log = LoggerFactory.getLogger(TeacherAppNews.class);
  private final TeacherAppPushTargetRepository targets;
  private final StudentCodiPushSender sender;
  private final Clock clock;

  @Autowired
  public TeacherAppNews(TeacherAppPushTargetRepository targets, StudentCodiPushSender sender) {
    this(targets, sender, Clock.system(ZoneId.of("Asia/Seoul")));
  }

  TeacherAppNews(TeacherAppPushTargetRepository targets, StudentCodiPushSender sender, Clock clock) {
    this.targets = targets;
    this.sender = sender;
    this.clock = clock;
  }

  /** 앱 첫 화면에 보일 소식. 기간이 지났으면 없다. */
  public Optional<News> current() {
    return LocalDate.now(clock).isAfter(NOW.until()) ? Optional.empty() : Optional.of(NOW);
  }

  /** 아직 안 알린 휴대폰만 울린다. 학원이 여럿인 휴대폰도 한 번이다. 보내기 전에 적어 두어 두 번 울리지 않게 한다. */
  @Scheduled(cron = "0 0 10 * * *", zone = "Asia/Seoul")
  public void tell() {
    if (current().isEmpty() || LocalDate.now(clock).isBefore(NOW.ringFrom())) return;
    var phones = targets.findAll();
    var rung = new HashSet<String>();
    phones.stream().filter(t -> NOW.id().equals(t.getNewsId())).forEach(t -> rung.add(t.getEndpointHash())); // 학원이 새로 붙은 휴대폰
    for (var target : phones) {
      if (NOW.id().equals(target.getNewsId())) continue;
      target.newsTold(NOW.id());
      targets.save(target);
      if (!rung.add(target.getEndpointHash())) continue;
      try {
        int status = sender.send(target.getEndpoint());
        if (status == 404 || status == 410) targets.deleteAll(targets.findByEndpointHash(target.getEndpointHash()));
      } catch (RuntimeException e) {
        log.warn("teacher app news push failed. id={} type={}", target.getPushId(), e.getClass().getSimpleName());
      }
    }
  }

  /** 휴대폰이 알림에 띄울 글을 물을 때: 방금 울린 소식을 아직 안 보여 줬으면 한 번만 준다. */
  Optional<Map<String, Object>> pending(Long userId, String endpoint) {
    if (endpoint == null || current().isEmpty()) return Optional.empty();
    var waiting = targets.findByEndpointHash(StudentCodiPush.hash(endpoint)).stream()
        .filter(t -> userId.equals(t.getUserId()) && NOW.id().equals(t.getNewsId()) && t.getNewsShownAt() == null).toList();
    if (waiting.isEmpty()) return Optional.empty();
    waiting.forEach(t -> t.newsShown(LocalDateTime.now(clock)));
    targets.saveAll(waiting);
    return Optional.of(Map.of("title", NOW.title(), "body", NOW.body()));
  }
}
