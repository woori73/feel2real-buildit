package f2r.tutor_solution.private_tutor_solution_back;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.ServerLead;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.scheduling.annotation.Scheduled;

class ScheduledJobsTest {
  static class Hourly {
    final AtomicInteger ran = new AtomicInteger();

    @Scheduled(fixedDelay = 3_600_000)
    void run() {
      ran.incrementAndGet();
    }
  }

  @Test
  void 기다리는_서버는_쉬다가_맡는_순간_밀린_작업을_한다() {
    // given 앞 서버가 맡고 있을 때 켜진 서버
    var lead = mock(ServerLead.class);
    try (var app = new AnnotationConfigApplicationContext()) {
      app.registerBean(ServerLead.class, () -> lead);
      app.registerBean(Hourly.class);
      app.register(PrivateTutorSolutionBackApplication.ScheduledJobs.class);
      app.refresh();
      verify(lead, timeout(3000).atLeastOnce()).isLeading();
      var job = app.getBean(Hourly.class);
      assertThat(job.ran).hasValue(0);
      // when
      when(lead.isLeading()).thenReturn(true);
      app.publishEvent(new ServerLead.Gained());
      // then
      assertThat(job.ran).hasValue(1);
    }
  }
}
