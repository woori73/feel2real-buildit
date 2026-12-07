package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelTimes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매분: 예약 실행 → 인강 완성 확인 → 승인된 영상 발행 한 단계. 매주 월 08:43: 통계·답글 초안·주간 보고.
 * app.codi-channel.enabled와 scheduler-enabled가 둘 다 true일 때만 돈다(기본 둘 다 false).
 * 유튜브 업로드는 몇 분 걸릴 수 있어 앱 공용 스케줄러 스레드를 막지 않도록 전용 스레드 하나에서 돌리고,
 * 앞 회차가 아직 돌고 있으면 이번 분은 건너뛴다.
 */
@Component
public class ChannelScheduler {

  private static final Logger log = LoggerFactory.getLogger(ChannelScheduler.class);

  private final ChannelProperties properties;
  private final ChannelPipeline pipeline;
  private final ChannelInsightsService insights;
  private final java.util.concurrent.ExecutorService worker = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "codi-channel");
    t.setDaemon(true);
    return t;
  });
  private final java.util.concurrent.atomic.AtomicBoolean busy = new java.util.concurrent.atomic.AtomicBoolean();

  public ChannelScheduler(ChannelProperties properties, ChannelPipeline pipeline, ChannelInsightsService insights) {
    this.properties = properties;
    this.pipeline = pipeline;
    this.insights = insights;
  }

  boolean on() {
    return properties.isEnabled() && properties.isSchedulerEnabled();
  }

  @Scheduled(cron = "30 * * * * *", zone = "Asia/Seoul")
  public void everyMinute() {
    if (!on()) return;
    submit(() -> {
      step("예약 실행", () -> pipeline.runDue(ChannelTimes.now()));
      step("인강 확인", pipeline::syncLectures);
      step("발행", pipeline::publishApproved);
    });
  }

  @Scheduled(cron = "0 43 8 * * MON", zone = "Asia/Seoul")
  public void weekly() {
    if (!on()) return;
    worker.submit(() -> step("주간 보고", insights::weeklyAll));
  }

  /** 앞 회차가 돌고 있으면 false(건너뜀). */
  boolean submit(Runnable tick) {
    if (!busy.compareAndSet(false, true)) return false;
    worker.submit(() -> {
      try {
        tick.run();
      } finally {
        busy.set(false);
      }
    });
    return true;
  }

  @jakarta.annotation.PreDestroy
  void shutdown() {
    worker.shutdownNow();
  }

  private static void step(String name, java.util.function.IntSupplier work) {
    try {
      work.getAsInt();
    } catch (RuntimeException e) {
      log.warn("[channel] {} 처리 오류: {}", name, e.getClass().getSimpleName());
    }
  }
}
