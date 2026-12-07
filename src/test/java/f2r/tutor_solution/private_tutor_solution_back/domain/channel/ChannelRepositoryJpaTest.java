package f2r.tutor_solution.private_tutor_solution_back.domain.channel;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.JpaConfig;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelCommentReply;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelReport;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelCommentReplyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelPostRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelReportRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelScheduleRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 코디 채널 관리 엔티티 매핑과 하루 한 번 실행(claimRun) 쿼리(임베디드 H2, MySQL 모드). */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import(JpaConfig.class)
@TestPropertySource(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.datasource.url=jdbc:h2:mem:channelverify;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
class ChannelRepositoryJpaTest {

  @Autowired ChannelScheduleRepository schedules;
  @Autowired ChannelPostRepository posts;
  @Autowired ChannelAccountRepository accounts;
  @Autowired ChannelCommentReplyRepository replies;
  @Autowired ChannelReportRepository reports;

  ChannelSchedule schedule() {
    return schedules.save(ChannelSchedule.of(7L, "매주 월·목 인강 쇼츠", "관계대명사", EnumSet.allOf(ChannelPlatform.class),
        EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), LocalTime.of(18, 0), ChannelSchedule.Format.SHORTS, 50));
  }

  @Test
  @DisplayName("예약은 하루에 한 번만 차지된다(두 번째 claimRun은 0)")
  void claimRunOncePerDay() {
    // given
    ChannelSchedule s = schedule();
    LocalDate today = LocalDate.of(2026, 12, 7);

    // when
    int first = schedules.claimRun(s.getId(), today);
    int second = schedules.claimRun(s.getId(), today);
    int nextDay = schedules.claimRun(s.getId(), today.plusDays(3));

    // then
    assertThat(first).isEqualTo(1);
    assertThat(second).isZero();
    assertThat(nextDay).isEqualTo(1);
  }

  @Test
  @DisplayName("요일·채널 집합은 쉼표 문자열로 저장되고 그대로 되읽힌다. 자동 발행 기본 꺼짐")
  void scheduleSetsRoundTrip() {
    // given
    ChannelSchedule s = schedule();

    // when
    ChannelSchedule read = schedules.findById(s.getId()).orElseThrow();

    // then
    assertThat(read.getDaysOfWeek()).isEqualTo("MONDAY,THURSDAY");
    assertThat(read.daySet()).containsExactly(DayOfWeek.MONDAY, DayOfWeek.THURSDAY);
    assertThat(read.platformSet()).containsExactly(ChannelPlatform.YOUTUBE, ChannelPlatform.INSTAGRAM);
    assertThat(read.isAutoPublish()).isFalse();
    assertThat(schedules.findByEnabledTrue()).extracting(ChannelSchedule::getId).contains(s.getId());
  }

  @Test
  @DisplayName("게시물·계정·답글·보고 저장과 조회 쿼리(상태별·공개 토큰·게시 후 기간·답글 중복 확인)")
  void postsAndRelated() {
    // given
    ChannelSchedule s = schedule();
    ChannelPost p = ChannelPost.of(7L, s.getId(), ChannelPlatform.YOUTUBE, LocalDate.of(2026, 12, 7));
    p.setStatus(ChannelPost.Status.PUBLISHED);
    p.setPublishedAt(LocalDateTime.of(2026, 12, 7, 18, 3));
    p.setMediaToken("tok_abcdefghijklmnopqrstuvwx");
    p = posts.save(p);
    ChannelAccount a = ChannelAccount.of(7L, ChannelPlatform.YOUTUBE);
    a.setAccessTokenEnc("v1:xxx");
    a.setStatus(ChannelAccount.Status.CONNECTED);
    accounts.save(a);
    replies.save(ChannelCommentReply.draft(p, "c1", "질문", "답", ChannelPost.CopySource.TEMPLATE));
    reports.save(ChannelReport.of(7L, LocalDate.of(2026, 12, 14), "보고", "{}"));

    // when / then
    assertThat(posts.findByStatusIn(List.of(ChannelPost.Status.PUBLISHED))).hasSize(1);
    assertThat(posts.findByMediaToken("tok_abcdefghijklmnopqrstuvwx")).isPresent();
    assertThat(posts.findByStatusAndPublishedAtAfter(ChannelPost.Status.PUBLISHED, LocalDateTime.of(2026, 12, 1, 0, 0))).hasSize(1);
    assertThat(posts.findTop20ByScheduleIdOrderByIdDesc(s.getId())).hasSize(1);
    assertThat(accounts.findByOwnerUserIdAndPlatform(7L, ChannelPlatform.YOUTUBE).orElseThrow().connected()).isTrue();
    assertThat(replies.existsByPostIdAndCommentId(p.getId(), "c1")).isTrue();
    assertThat(replies.findTop50ByOwnerUserIdAndStatusOrderByIdDesc(7L, ChannelCommentReply.Status.DRAFT)).hasSize(1);
    assertThat(reports.findFirstByOwnerUserIdOrderByWeekStartDesc(7L).orElseThrow().getSummaryText()).isEqualTo("보고");
  }
}
