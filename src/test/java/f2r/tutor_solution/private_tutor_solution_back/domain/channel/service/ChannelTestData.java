package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;

/** 테스트 공용 데이터(가명 원장 7번, 가명 채널). */
final class ChannelTestData {
  static final long OWNER = 7L;

  private ChannelTestData() {}

  static ChannelSchedule schedule(long id) {
    ChannelSchedule s = ChannelSchedule.of(OWNER, "매주 월·목 인강 쇼츠 · 관계대명사", "관계대명사",
        EnumSet.allOf(ChannelPlatform.class), EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), LocalTime.of(18, 0),
        ChannelSchedule.Format.SHORTS, 50);
    s.setId(id);
    return s;
  }

  static ChannelPost post(long id, ChannelPlatform platform, ChannelPost.Status status) {
    ChannelPost p = ChannelPost.of(OWNER, 1L, platform, LocalDate.of(2026, 12, 7));
    p.setId(id);
    p.setStatus(status);
    p.setTitle("관계대명사 what 한 번에 정리");
    p.setDescription("what은 선행사를 품은 관계대명사입니다.\n예문: What I need is time.");
    p.setHashtags("Shorts 영어인강 관계대명사");
    p.setEpisodeTopic("관계대명사 what");
    return p;
  }
}
