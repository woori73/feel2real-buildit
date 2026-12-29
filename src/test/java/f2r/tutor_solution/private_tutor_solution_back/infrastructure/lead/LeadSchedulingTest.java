package f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.SchedulingAwareRunnable;
import org.springframework.scheduling.annotation.Scheduled;

class LeadSchedulingTest {
  static class Jobs {
    final List<String> ran = new ArrayList<>();

    @Scheduled(fixedDelay = 3_600_000)
    public void hourly() {
      ran.add("hourly");
    }

    @Scheduled(cron = "0 0 3 * * *")
    public void nightly() {
      ran.add("nightly");
    }

    @EachServer
    @Scheduled(fixedDelay = 60_000)
    public void ownMemory() {
      ran.add("ownMemory");
    }
  }

  private final AtomicBoolean leading = new AtomicBoolean();
  private final LeadScheduling scheduling = new LeadScheduling(leading::get);
  private final Jobs jobs = new Jobs();

  private Runnable job(String name) throws Exception {
    return scheduling.createRunnable(jobs, Jobs.class.getMethod(name), "pool");
  }

  @Test
  void 맡지_않은_서버는_자기_메모리_정리만_한다() throws Exception {
    // given 기다리는 서버
    var all = List.of(job("hourly"), job("nightly"), job("ownMemory"));
    // when
    all.forEach(Runnable::run);
    // then
    assertThat(jobs.ran).containsExactly("ownMemory");
  }

  @Test
  void 맡으면_모두_돌고_고른_실행기를_그대로_쓴다() throws Exception {
    // given
    leading.set(true);
    var hourly = job("hourly");
    // when
    hourly.run();
    job("nightly").run();
    // then
    assertThat(jobs.ran).containsExactly("hourly", "nightly");
    assertThat(((SchedulingAwareRunnable) hourly).getQualifier()).isEqualTo("pool");
  }

  @Test
  void 이어받으면_건너뛴_간격_작업만_한_번_돌린다() throws Exception {
    // given 기다리는 동안 두 번 건너뛰었다
    var hourly = job("hourly");
    hourly.run();
    hourly.run();
    job("nightly").run();
    leading.set(true);
    // when
    scheduling.catchUp();
    scheduling.catchUp();
    // then 시각이 정해진 작업은 앞 서버가 이미 했다
    assertThat(jobs.ran).containsExactly("hourly");
  }
}
