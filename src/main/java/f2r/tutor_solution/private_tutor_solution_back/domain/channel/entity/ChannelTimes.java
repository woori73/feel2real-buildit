package f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.time.LocalDateTime;

/** 채널 관리 시각은 모두 한국 시간 벽시계(초 단위)로 저장한다. */
public final class ChannelTimes {
  private ChannelTimes() {}

  public static LocalDateTime now() {
    return LocalDateTime.now(KstTime.ZONE).withNano(0);
  }
}
