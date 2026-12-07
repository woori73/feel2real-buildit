package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelPostRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.youtube.YouTubeApi;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.instagram.InstagramApi;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChannelPublisherTest {

  ChannelPostRepository posts = mock(ChannelPostRepository.class);
  ChannelAccountService accounts = mock(ChannelAccountService.class);
  ChannelLectureBridge lectures = mock(ChannelLectureBridge.class);
  YouTubeApi youtube = mock(YouTubeApi.class);
  InstagramApi instagram = mock(InstagramApi.class);
  ChannelProperties props = new ChannelProperties();
  Clock clock = Clock.fixed(ZonedDateTime.of(2026, 12, 7, 19, 0, 0, 0, ZoneId.of("Asia/Seoul")).toInstant(), ZoneId.of("Asia/Seoul"));
  ChannelPublisher publisher;
  ChannelAccount yt;
  ChannelAccount ig;

  @BeforeEach
  void setUp() throws Exception {
    props.setPublicBaseUrl("https://feel2real.co.kr/");
    publisher = new ChannelPublisher(posts, accounts, lectures, youtube, instagram, props, clock);
    when(posts.save(any())).thenAnswer(i -> i.getArgument(0));
    yt = ChannelAccount.of(7L, ChannelPlatform.YOUTUBE);
    ig = ChannelAccount.of(7L, ChannelPlatform.INSTAGRAM);
    ig.setExternalId("1789");
    when(accounts.requireConnected(7L, ChannelPlatform.YOUTUBE)).thenReturn(yt);
    when(accounts.requireConnected(7L, ChannelPlatform.INSTAGRAM)).thenReturn(ig);
    when(accounts.accessToken(any())).thenReturn("TOKEN");
    when(lectures.open(anyLong(), anyString()))
        .thenAnswer(i -> new ChannelLectureBridge.Video("lecture.mp4", 3, new ByteArrayInputStream(new byte[] {1, 2, 3})));
  }

  ChannelPost approved(ChannelPlatform platform) {
    ChannelPost p = ChannelTestData.post(1, platform, ChannelPost.Status.APPROVED);
    p.setVideoFileId("file-1");
    p.setMediaToken("tok_abcdefghijklmnopqrstu");
    p.setApprovedAt(LocalDateTime.of(2026, 12, 7, 18, 50));
    return p;
  }

  @Test
  @DisplayName("유튜브: 제목·설명+#태그·태그 목록·공개 설정으로 videos.insert → PUBLISHED, 주소 저장, 공개 영상 토큰 닫힘")
  void youtubeUpload() {
    // given
    ChannelPost p = approved(ChannelPlatform.YOUTUBE);
    when(youtube.uploadVideo(eq("TOKEN"), eq("관계대명사 what 한 번에 정리"), anyString(),
        eq(List.of("Shorts", "영어인강", "관계대명사")), eq("public"), any(), eq(3L))).thenReturn("vid123");

    // when
    publisher.advance(p);

    // then
    assertThat(p.getStatus()).isEqualTo(ChannelPost.Status.PUBLISHED);
    assertThat(p.getExternalUrl()).isEqualTo("https://www.youtube.com/watch?v=vid123");
    assertThat(p.getMediaToken()).isNull();
    assertThat(ChannelPublisher.withHashtags(p)).endsWith("\n\n#Shorts #영어인강 #관계대명사");
  }

  @Test
  @DisplayName("인스타: 1단계 릴스 컨테이너(공개 토큰 주소) → PUBLISHING, 2단계 처리 끝나면 게시 → PUBLISHED")
  void instagramReelsTwoSteps() {
    // given
    ChannelPost p = approved(ChannelPlatform.INSTAGRAM);
    when(instagram.createReelsContainer(eq("1789"), eq("TOKEN"),
        eq("https://feel2real.co.kr/api/codi/channel/media/tok_abcdefghijklmnopqrstu.mp4"), anyString())).thenReturn("c1");
    when(instagram.containerStatus("c1", "TOKEN")).thenReturn("IN_PROGRESS", "FINISHED");
    when(instagram.publish("1789", "TOKEN", "c1")).thenReturn("m1");
    when(instagram.mediaStats("m1", "TOKEN")).thenReturn(new InstagramApi.MediaStats(0, 0, 0, "https://instagram.com/reel/x"));

    // when
    publisher.advance(p);

    // then
    assertThat(p.getStatus()).isEqualTo(ChannelPost.Status.PUBLISHING);
    assertThat(p.getContainerId()).isEqualTo("c1");

    // when — 아직 처리 중
    publisher.advance(p);

    // then
    assertThat(p.getStatus()).isEqualTo(ChannelPost.Status.PUBLISHING);

    // when — 처리 끝
    publisher.advance(p);

    // then
    assertThat(p.getStatus()).isEqualTo(ChannelPost.Status.PUBLISHED);
    assertThat(p.getExternalId()).isEqualTo("m1");
    assertThat(p.getExternalUrl()).isEqualTo("https://instagram.com/reel/x");
  }

  @Test
  @DisplayName("실패하면 한 번만 다시 시도하고 두 번째 실패에 FAILED + 사유(무한 재시도 금지)")
  void retriesOnceThenFails() {
    // given
    ChannelPost p = approved(ChannelPlatform.YOUTUBE);
    when(youtube.uploadVideo(anyString(), anyString(), anyString(), any(), anyString(), any(), anyLong()))
        .thenThrow(new YouTubeApi.YouTubeApiException("영상 올리기 실패: quotaExceeded"));

    // when
    publisher.advance(p);

    // then
    assertThat(p.getStatus()).isEqualTo(ChannelPost.Status.APPROVED);
    assertThat(p.getPublishAttempts()).isEqualTo(1);

    // when
    publisher.advance(p);

    // then
    assertThat(p.getStatus()).isEqualTo(ChannelPost.Status.FAILED);
    assertThat(p.getFailReason()).contains("2회", "quotaExceeded");
  }

  @Test
  @DisplayName("인스타 처리가 30분을 넘기면 실패로 센다")
  void instagramProcessingTimeout() {
    // given
    ChannelPost p = approved(ChannelPlatform.INSTAGRAM);
    p.setStatus(ChannelPost.Status.PUBLISHING);
    p.setContainerId("c1");
    p.setApprovedAt(LocalDateTime.of(2026, 12, 7, 18, 0));
    when(instagram.containerStatus("c1", "TOKEN")).thenReturn("IN_PROGRESS");

    // when
    publisher.advance(p);

    // then
    assertThat(p.getPublishAttempts()).isEqualTo(1);
    assertThat(p.getFailReason()).contains("30분");
    assertThat(p.getContainerId()).isNull();
  }

  @Test
  @DisplayName("검토 대기(REVIEW) 게시물은 건드리지 않는다 — 원장 승인 없이 올리지 않음")
  void ignoresUnapproved() {
    // given
    ChannelPost p = ChannelTestData.post(1, ChannelPlatform.YOUTUBE, ChannelPost.Status.REVIEW);

    // when
    publisher.advance(p);

    // then
    assertThat(p.getStatus()).isEqualTo(ChannelPost.Status.REVIEW);
    org.mockito.Mockito.verifyNoInteractions(youtube, instagram);
  }
}
