package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChannelSchedulerTest {

  ChannelProperties props = new ChannelProperties();
  ChannelPipeline pipeline = mock(ChannelPipeline.class);
  ChannelInsightsService insights = mock(ChannelInsightsService.class);
  ChannelScheduler scheduler = new ChannelScheduler(props, pipeline, insights);

  @Test
  @DisplayName("기능 스위치나 스케줄러 스위치가 꺼져 있으면(기본) 아무것도 하지 않는다")
  void offByDefault() {
    // given
    props.setEnabled(true); // scheduler-enabled는 기본 false

    // when
    scheduler.everyMinute();
    scheduler.weekly();

    // then
    verifyNoInteractions(pipeline, insights);
  }

  @Test
  @DisplayName("켜져 있으면 예약 실행 → 인강 확인 → 발행을 전용 스레드에서 돌린다")
  void runsStepsWhenOn() {
    // given
    props.setEnabled(true);
    props.setSchedulerEnabled(true);

    // when
    scheduler.everyMinute();

    // then
    verify(pipeline, timeout(2000)).runDue(org.mockito.ArgumentMatchers.any());
    verify(pipeline, timeout(2000)).syncLectures();
    verify(pipeline, timeout(2000)).publishApproved();
  }

  @Test
  @DisplayName("앞 회차(긴 업로드)가 아직 돌고 있으면 이번 분은 건너뛴다")
  void skipsWhileBusy() throws Exception {
    // given
    CountDownLatch release = new CountDownLatch(1);
    CountDownLatch started = new CountDownLatch(1);
    scheduler.submit(() -> {
      started.countDown();
      try {
        release.await(5, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    });
    started.await(2, TimeUnit.SECONDS);

    // when
    boolean second = scheduler.submit(() -> {});
    release.countDown();

    // then
    assertThat(second).isFalse();
    scheduler.shutdown();
  }
}
