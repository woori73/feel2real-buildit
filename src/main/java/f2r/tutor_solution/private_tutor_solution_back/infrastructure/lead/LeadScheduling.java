package f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead;

import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.scheduling.SchedulingAwareRunnable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;

/**
 * {@code @EnableScheduling}이 넣는 처리기를 대신해, {@link EachServer}가 없는 예약 작업을 맡은 서버에서만 돌린다.
 * 간격으로 도는 작업(fixedDelay)이 맡지 않은 동안 건너뛴 것은 맡자마자 한 번 돌린다. 시각이 정해진 작업(cron)은 그 시각에
 * 맡고 있던 서버가 이미 돌렸으므로 다시 돌리지 않는다.
 */
public class LeadScheduling extends ScheduledAnnotationBeanPostProcessor {
  private static final Logger log = LoggerFactory.getLogger(LeadScheduling.class);
  private final BooleanSupplier leading;
  private final List<Job> jobs = new CopyOnWriteArrayList<>();

  public LeadScheduling(ObjectProvider<ServerLead> lead) {
    this(() -> {
      ServerLead it = lead.getIfAvailable();
      return it == null || it.isLeading();
    });
  }

  LeadScheduling(BooleanSupplier leading) {
    this.leading = leading;
  }

  @Override
  protected Runnable createRunnable(Object target, Method method, String qualifier) {
    Runnable task = super.createRunnable(target, method, qualifier);
    if (AnnotatedElementUtils.hasAnnotation(method, EachServer.class)) return task;
    boolean interval = AnnotatedElementUtils.getMergedRepeatableAnnotations(method, Scheduled.class).stream()
        .anyMatch(s -> s.cron().isEmpty());
    var job = new Job(task, method.getDeclaringClass().getSimpleName() + "." + method.getName(), qualifier, interval);
    jobs.add(job);
    return job;
  }

  /** 맡자마자: 그동안 건너뛴 간격 작업을 하나씩 돌린다. */
  public void catchUp() {
    for (Job job : jobs) {
      if (!job.skipped.getAndSet(false)) continue;
      try {
        job.run();
      } catch (RuntimeException e) {
        log.warn("[server-lead] {} 이어받기 실패, 다음 차례에 다시 돕니다: {}", job.name, e.getClass().getSimpleName());
      }
    }
  }

  final class Job implements SchedulingAwareRunnable {
    private final Runnable task;
    private final String name;
    private final String qualifier;
    private final boolean interval;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean skipped = new AtomicBoolean();

    Job(Runnable task, String name, String qualifier, boolean interval) {
      this.task = task;
      this.name = name;
      this.qualifier = qualifier;
      this.interval = interval;
    }

    @Override
    public void run() {
      if (!leading.getAsBoolean()) {
        if (interval) skipped.set(true);
        return;
      }
      if (!running.compareAndSet(false, true)) return; // 이어받기와 제 차례가 겹쳤다
      try {
        task.run();
      } finally {
        running.set(false);
      }
    }

    @Override
    public String getQualifier() {
      return qualifier;
    }

    @Override
    public String toString() {
      return name;
    }
  }
}
