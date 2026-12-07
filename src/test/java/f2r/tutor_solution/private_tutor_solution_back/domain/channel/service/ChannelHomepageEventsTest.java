package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelPostRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChannelHomepageEventsTest {

  ChannelPostRepository posts = mock(ChannelPostRepository.class);
  ChannelAccountRepository accounts = mock(ChannelAccountRepository.class);
  ChannelLectureBridge lectures = mock(ChannelLectureBridge.class);
  ChannelPipeline pipeline = mock(ChannelPipeline.class);
  ChannelHomepageEvents events = new ChannelHomepageEvents(posts, accounts, lectures, pipeline,
      Clock.fixed(Instant.parse("2026-12-07T09:00:00Z"), ZoneId.of("Asia/Seoul")));
  List<ChannelPost> saved = new ArrayList<>();

  @BeforeEach
  void setUp() {
    when(posts.save(any())).thenAnswer(i -> {
      saved.add(i.getArgument(0));
      return i.getArgument(0);
    });
    when(pipeline.card(any())).thenAnswer(i -> Map.of("status", ((ChannelPost) i.getArgument(0)).getStatus().name()));
    when(posts.findBySourceEventIdAndOwnerUserId(any(), any())).thenReturn(List.of());
    ChannelAccount yt = ChannelAccount.of(7L, ChannelPlatform.YOUTUBE);
    yt.setStatus(ChannelAccount.Status.CONNECTED);
    yt.setAccessTokenEnc("v1:x");
    when(accounts.findByOwnerUserIdAndPlatform(7L, ChannelPlatform.YOUTUBE)).thenReturn(Optional.of(yt));
    when(accounts.findByOwnerUserIdAndPlatform(7L, ChannelPlatform.INSTAGRAM)).thenReturn(Optional.empty());
    when(accounts.findByOwnerUserId(7L)).thenReturn(List.of(yt));
    when(lectures.state(7L, "job-1")).thenReturn(new ChannelLectureBridge.LectureState("completed", "file-1", null));
  }

  ChannelHomepageEvents.Published event(String title, String url) {
    return new ChannelHomepageEvents.Published("home-42", ChannelHomepageEvents.Kind.LECTURE, title, "what 정리",
        url, "job-1", true, null);
  }

  @Test
  @DisplayName("홈페이지 게시(함께 올리기 켬) = 원장 승인 → 연결된 유튜브는 APPROVED, 연결 안 된 인스타는 건너뜀+이유, 설명에 홈페이지 링크")
  void crossPostsToConnectedChannels() {
    // given
    var e = event("관계대명사 what 인강", "https://feel2real.co.kr/lms/abc/lessons/1");

    // when
    Map<String, Object> out = events.onPublished(7L, e);

    // then
    assertThat(saved).hasSize(1);
    ChannelPost p = saved.getFirst();
    assertThat(p.getPlatform()).isEqualTo(ChannelPlatform.YOUTUBE);
    assertThat(p.getStatus()).isEqualTo(ChannelPost.Status.APPROVED);
    assertThat(p.getSourceEventId()).isEqualTo("home-42");
    assertThat(p.getVideoFileId()).isEqualTo("file-1");
    assertThat(p.getDescription()).contains("자세히 보기: https://feel2real.co.kr/lms/abc/lessons/1");
    assertThat(out.get("skipped").toString()).contains("INSTAGRAM");
  }

  @Test
  @DisplayName("같은 eventId는 다시 만들지 않는다. 외부 주소 링크는 붙이지 않는다")
  void idempotentAndOnlyOwnLinks() {
    // given
    when(posts.findBySourceEventIdAndOwnerUserId("home-42", 7L))
        .thenReturn(List.of(ChannelTestData.post(1, ChannelPlatform.YOUTUBE, ChannelPost.Status.PUBLISHED)));

    // when
    Map<String, Object> out = events.onPublished(7L, event("인강", "https://evil.example.com"));

    // then
    assertThat(out.get("duplicate")).isEqualTo(true);
    verify(posts, never()).save(any());
    assertThat(ChannelHomepageEvents.description(event("t", "https://evil.example.com"))).doesNotContain("evil");
  }

  @Test
  @DisplayName("과장 문구면 바로 올리지 않고 REVIEW 카드로 멈춘다. 영상 없는 상품·공지는 건너뛴다")
  void reviewOnHypeAndSkipNonVideo() {
    // given
    var hype = event("역대급 인강", null);
    var notice = new ChannelHomepageEvents.Published("home-43", ChannelHomepageEvents.Kind.NOTICE, "휴원 안내", null, null,
        null, true, null);

    // when
    events.onPublished(7L, hype);
    Map<String, Object> skipped = events.onPublished(7L, notice);

    // then
    assertThat(saved.getFirst().getStatus()).isEqualTo(ChannelPost.Status.REVIEW);
    assertThat(saved.getFirst().getNote()).contains("역대급");
    assertThat(skipped.get("skipped").toString()).contains("영상이 없는");
  }

  @Test
  @DisplayName("체크 기본값은 연결된 채널이 있으면 켜짐. 미완성 인강·빈 eventId는 거절")
  void defaultsAndGuards() {
    // given
    when(lectures.state(7L, "job-2")).thenReturn(new ChannelLectureBridge.LectureState("running", null, null));
    var unfinished = new ChannelHomepageEvents.Published("home-44", ChannelHomepageEvents.Kind.LECTURE, "t", null, null,
        "job-2", true, null);

    // when
    Map<String, Object> def = events.crossPostDefault(7L);

    // then
    assertThat(def.get("defaultOn")).isEqualTo(true);
    assertThatThrownBy(() -> events.onPublished(7L, unfinished)).hasMessageContaining("완성된");
    assertThatThrownBy(() -> events.onPublished(7L, new ChannelHomepageEvents.Published(" ", null, "t", null, null, null, true, null)))
        .hasMessageContaining("eventId");
  }
}
