package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelCommentReply;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelReport;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelCommentReplyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelPostRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelReportRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.youtube.YouTubeApi;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.instagram.InstagramApi;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChannelInsightsServiceTest {

  ChannelPostRepository posts = mock(ChannelPostRepository.class);
  ChannelCommentReplyRepository replies = mock(ChannelCommentReplyRepository.class);
  ChannelReportRepository reports = mock(ChannelReportRepository.class);
  ChannelAccountService accounts = mock(ChannelAccountService.class);
  ChannelCopyWriter copy = mock(ChannelCopyWriter.class);
  YouTubeApi youtube = mock(YouTubeApi.class);
  InstagramApi instagram = mock(InstagramApi.class);
  // 2026-12-14 월요일 08:43 KST
  Clock clock = Clock.fixed(ZonedDateTime.of(2026, 12, 14, 8, 43, 0, 0, ZoneId.of("Asia/Seoul")).toInstant(), ZoneId.of("Asia/Seoul"));
  ChannelInsightsService service;
  ChannelPost yt;
  ChannelPost ig;

  @BeforeEach
  void setUp() {
    service = new ChannelInsightsService(posts, replies, reports, accounts, copy, youtube, instagram, clock);
    when(posts.save(any())).thenAnswer(i -> i.getArgument(0));
    when(replies.save(any())).thenAnswer(i -> i.getArgument(0));
    when(reports.save(any())).thenAnswer(i -> i.getArgument(0));
    when(reports.findByOwnerUserIdAndWeekStart(any(), any())).thenReturn(Optional.empty());
    yt = ChannelTestData.post(1, ChannelPlatform.YOUTUBE, ChannelPost.Status.PUBLISHED);
    yt.setExternalId("vid1");
    yt.setPublishedAt(LocalDateTime.of(2026, 12, 10, 18, 3));
    ig = ChannelTestData.post(2, ChannelPlatform.INSTAGRAM, ChannelPost.Status.PUBLISHED);
    ig.setExternalId("m1");
    ig.setPublishedAt(LocalDateTime.of(2026, 12, 1, 18, 3));
    when(posts.findByStatusAndPublishedAtAfter(eq(ChannelPost.Status.PUBLISHED), any())).thenReturn(List.of(yt, ig));
    when(accounts.requireConnected(eq(7L), any())).thenAnswer(i -> ChannelAccount.of(7L, i.getArgument(1)));
    when(accounts.accessToken(any())).thenReturn("T");
  }

  @Test
  @DisplayName("주간 보고: 채널별 통계를 모으고 새 댓글에 답글 초안을 만든다(이미 만든 댓글은 건너뜀). 지난주 새 영상 수·최다 조회 영상 포함")
  void weeklyReport() {
    // given
    when(youtube.videoStats("T", "vid1")).thenReturn(new YouTubeApi.Stats(1234, 56, 2));
    when(instagram.mediaStats("m1", "T")).thenReturn(new InstagramApi.MediaStats(300, 20, 1, "https://instagram.com/reel/m1"));
    when(youtube.recentComments("T", "vid1", 20)).thenReturn(List.of(new YouTubeApi.Comment("c1", "what 앞에 명사 쓰면 안 되나요?"),
        new YouTubeApi.Comment("c2", "감사합니다")));
    when(instagram.comments("m1", "T", 20)).thenReturn(List.of());
    when(replies.existsByPostIdAndCommentId(1L, "c2")).thenReturn(true);
    when(copy.draftReply(any(), any())).thenReturn(new ChannelCopyWriter.Reply("좋은 질문이에요.", ChannelPost.CopySource.CLAUDE));
    when(replies.findTop50ByOwnerUserIdAndStatusOrderByIdDesc(7L, ChannelCommentReply.Status.DRAFT))
        .thenReturn(List.of(ChannelCommentReply.draft(yt, "c1", "q", "a", ChannelPost.CopySource.CLAUDE)));

    // when
    ChannelReport r = service.refresh(7L);

    // then
    verify(replies, times(1)).save(any());
    assertThat(yt.getViews()).isEqualTo(1234);
    assertThat(ig.getExternalUrl()).isEqualTo("https://instagram.com/reel/m1");
    assertThat(r.getWeekStart()).isEqualTo(LocalDate.of(2026, 12, 14));
    assertThat(r.getSummaryText())
        .contains("2026-12-07 ~ 2026-12-13")
        .contains("유튜브: 새 영상 1편", "조회 1,234", "좋아요 56")
        .contains("인스타그램: 새 영상 0편", "조회 300")
        .contains("가장 많이 본 영상: 관계대명사 what 한 번에 정리 (유튜브, 조회 1,234)")
        .contains("답글 초안 1개");
    Map<String, Object> view = ChannelInsightsService.view(r);
    assertThat(view.get("summary").toString()).contains("pendingReplies=1");
  }

  @Test
  @DisplayName("한 영상의 통계 수집이 실패해도 나머지로 보고를 만든다")
  void partialFailureStillReports() {
    // given
    when(youtube.videoStats(any(), any())).thenThrow(new YouTubeApi.YouTubeApiException("통계 조회 실패"));
    when(instagram.mediaStats("m1", "T")).thenReturn(new InstagramApi.MediaStats(10, 1, 0, null));
    when(instagram.comments(any(), any(), anyInt())).thenReturn(List.of());

    // when
    ChannelReport r = service.refresh(7L);

    // then
    assertThat(r.getSummaryText()).contains("인스타그램", "조회 10");
  }

  @Test
  @DisplayName("답글: 토큰 없이 → 카드, 원장 동의(토큰) → 원장 계정으로 게시. 문구를 고치면 옛 토큰 거절")
  void approveReply() {
    // given
    ChannelCommentReply r = ChannelCommentReply.draft(yt, "c1", "질문", "답", ChannelPost.CopySource.CLAUDE);
    r.setId(11L);
    when(replies.findById(11L)).thenReturn(Optional.of(r));
    when(posts.findById(1L)).thenReturn(Optional.of(yt));
    when(youtube.reply("T", "c1", "고친 답")).thenReturn("r1");

    // when
    Map<String, Object> card = service.approveReply(7L, 11L, null);
    String oldToken = (String) card.get("confirmToken");
    service.editReply(7L, 11L, "고친 답");

    // then
    assertThat(card.get("needsConfirm")).isEqualTo(true);
    assertThatThrownBy(() -> service.approveReply(7L, 11L, oldToken)).hasMessageContaining("바뀌었습니다");
    verify(youtube, never()).reply(any(), any(), any());

    // when
    Map<String, Object> done = service.approveReply(7L, 11L, ChannelInsightsService.replyToken(r));

    // then
    assertThat(done.get("status")).isEqualTo("POSTED");
    assertThat(r.getExternalReplyId()).isEqualTo("r1");
    assertThatThrownBy(() -> service.discardReply(7L, 11L)).hasMessageContaining("이미 게시");
    assertThatThrownBy(() -> service.approveReply(8L, 11L, null)).hasMessageContaining("찾을 수 없습니다");
  }
}
