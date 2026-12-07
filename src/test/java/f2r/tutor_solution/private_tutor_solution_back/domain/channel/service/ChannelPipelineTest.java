package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelPostRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelScheduleRepository;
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
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

class ChannelPipelineTest {

  ChannelScheduleRepository schedules = mock(ChannelScheduleRepository.class);
  ChannelPostRepository posts = mock(ChannelPostRepository.class);
  ChannelCopyWriter copy = mock(ChannelCopyWriter.class);
  ChannelLectureBridge lectures = mock(ChannelLectureBridge.class);
  ChannelPublisher publisher = mock(ChannelPublisher.class);
  ChannelAccountService accounts = mock(ChannelAccountService.class);
  TransactionTemplate tx = mock(TransactionTemplate.class);
  // 2026-12-07 월요일 18:05 KST
  Clock clock = Clock.fixed(ZonedDateTime.of(2026, 12, 7, 18, 5, 0, 0, ZoneId.of("Asia/Seoul")).toInstant(), ZoneId.of("Asia/Seoul"));
  ChannelPipeline pipeline;

  @BeforeEach
  void setUp() {
    pipeline = new ChannelPipeline(schedules, posts, copy, lectures, publisher, accounts, tx, clock);
    when(posts.save(any())).thenAnswer(i -> i.getArgument(0));
    when(tx.execute(any())).thenAnswer(i -> ((TransactionCallback<?>) i.getArgument(0)).doInTransaction(null));
  }

  ChannelCopyWriter.Copy claudeCopy() {
    return new ChannelCopyWriter.Copy("관계대명사 what", "관계대명사 what 정리", "설명", List.of("Shorts", "영어인강"),
        List.of(new ChannelCopyWriter.Scene(50, "what", "내레이션")), ChannelPost.CopySource.CLAUDE, null);
  }

  @Test
  @DisplayName("월요일 18:05면 월·목 18:00 예약이 돌고, 목요일 예약·이미 돈 예약·3시간 지난 예약은 돌지 않는다")
  void isDue() {
    // given
    LocalDateTime mon1805 = LocalDateTime.of(2026, 12, 7, 18, 5);
    ChannelSchedule due = ChannelTestData.schedule(1);
    ChannelSchedule ran = ChannelTestData.schedule(2);
    ran.setLastRunOn(LocalDate.of(2026, 12, 7));
    ChannelSchedule off = ChannelTestData.schedule(3);
    off.setEnabled(false);

    // when / then
    assertThat(ChannelPipeline.isDue(due, mon1805)).isTrue();
    assertThat(ChannelPipeline.isDue(ran, mon1805)).isFalse();
    assertThat(ChannelPipeline.isDue(off, mon1805)).isFalse();
    assertThat(ChannelPipeline.isDue(due, LocalDateTime.of(2026, 12, 8, 18, 5))).isFalse(); // 화요일
    assertThat(ChannelPipeline.isDue(due, LocalDateTime.of(2026, 12, 7, 21, 1))).isFalse(); // 3시간 지남
    assertThat(ChannelPipeline.isDue(due, LocalDateTime.of(2026, 12, 7, 17, 59))).isFalse();
  }

  @Test
  @DisplayName("회차 실행: 문구·콘티 초안 → 인강 요청(같은 날 같은 requestId) → 채널마다 PREPARING 게시물")
  void startRunCreatesPostsPerPlatform() {
    // given
    ChannelSchedule s = ChannelTestData.schedule(1);
    when(posts.findTop20ByScheduleIdOrderByIdDesc(1L)).thenReturn(List.of());
    when(copy.draft(eq(s), anyList())).thenReturn(claudeCopy());
    when(lectures.start(eq(7L), eq("channel-1-2026-12-07"), anyString(), eq(50), eq("CHALK"), anyList()))
        .thenReturn(Map.of("jobId", "job-1", "approved", true));

    // when
    List<ChannelPost> out = pipeline.startRun(s, LocalDate.of(2026, 12, 7));

    // then
    assertThat(out).hasSize(2).allSatisfy(p -> {
      assertThat(p.getStatus()).isEqualTo(ChannelPost.Status.PREPARING);
      assertThat(p.getLectureJobId()).isEqualTo("job-1");
      assertThat(p.getTitle()).isEqualTo("관계대명사 what 정리");
      assertThat(p.getHashtags()).isEqualTo("Shorts 영어인강");
    });
    assertThat(out).extracting(ChannelPost::getPlatform).containsExactlyInAnyOrder(ChannelPlatform.YOUTUBE, ChannelPlatform.INSTAGRAM);
  }

  @Test
  @DisplayName("콘티가 없어 인강이 승인되지 않으면 게시물에 「콘티 채워 줘」 안내를 남기고, 인강 요청이 실패하면 FAILED")
  void startRunNotes() {
    // given
    ChannelSchedule s = ChannelTestData.schedule(1);
    s.setPlatformSet(java.util.EnumSet.of(ChannelPlatform.YOUTUBE));
    when(posts.findTop20ByScheduleIdOrderByIdDesc(1L)).thenReturn(List.of());
    when(copy.draft(eq(s), anyList())).thenReturn(claudeCopy());
    when(lectures.start(anyLong(), anyString(), anyString(), anyInt(), anyString(), anyList()))
        .thenReturn(Map.of("jobId", "job-2", "approved", false))
        .thenThrow(new IllegalStateException("이번 달 인강 한도를 넘었습니다."));

    // when
    ChannelPost waiting = pipeline.startRun(s, LocalDate.of(2026, 12, 7)).getFirst();
    ChannelPost failed = pipeline.startRun(s, LocalDate.of(2026, 12, 10)).getFirst();

    // then
    assertThat(waiting.getNote()).contains("콘티");
    assertThat(waiting.getStatus()).isEqualTo(ChannelPost.Status.PREPARING);
    assertThat(failed.getStatus()).isEqualTo(ChannelPost.Status.FAILED);
    assertThat(failed.getFailReason()).contains("한도");
  }

  @Test
  @DisplayName("같은 날 두 번 실행하면 새로 만들지 않고 있는 게시물을 돌려준다")
  void startRunIdempotentPerDay() {
    // given
    ChannelSchedule s = ChannelTestData.schedule(1);
    ChannelPost existing = ChannelTestData.post(5, ChannelPlatform.YOUTUBE, ChannelPost.Status.PREPARING);
    when(posts.findTop20ByScheduleIdOrderByIdDesc(1L)).thenReturn(List.of(existing));

    // when
    List<ChannelPost> out = pipeline.startRun(s, LocalDate.of(2026, 12, 7));

    // then
    assertThat(out).containsExactly(existing);
    verify(copy, never()).draft(any(), anyList());
  }

  @Test
  @DisplayName("인강 완성 → REVIEW(미리보기). 예약이 자동 발행이면 바로 APPROVED. 인강 실패면 FAILED")
  void syncLectures() {
    // given
    ChannelPost review = ChannelTestData.post(1, ChannelPlatform.YOUTUBE, ChannelPost.Status.PREPARING);
    review.setLectureJobId("j1");
    ChannelPost dead = ChannelTestData.post(2, ChannelPlatform.YOUTUBE, ChannelPost.Status.PREPARING);
    dead.setLectureJobId("j2");
    dead.setScheduleId(null);
    when(posts.findByStatusIn(List.of(ChannelPost.Status.PREPARING))).thenReturn(List.of(review, dead));
    when(lectures.state(7L, "j1")).thenReturn(new ChannelLectureBridge.LectureState("completed", "file-1", null));
    when(lectures.state(7L, "j2")).thenReturn(new ChannelLectureBridge.LectureState("failed", null, "렌더 오류"));
    ChannelSchedule auto = ChannelTestData.schedule(1);
    when(schedules.findById(1L)).thenReturn(Optional.of(auto));

    // when
    int changed = pipeline.syncLectures();

    // then
    assertThat(changed).isEqualTo(2);
    assertThat(review.getStatus()).isEqualTo(ChannelPost.Status.REVIEW);
    assertThat(review.getVideoFileId()).isEqualTo("file-1");
    assertThat(review.getMediaToken()).hasSizeGreaterThanOrEqualTo(32);
    assertThat(dead.getStatus()).isEqualTo(ChannelPost.Status.FAILED);

    // given — 자동 발행
    ChannelPost autoPost = ChannelTestData.post(3, ChannelPlatform.INSTAGRAM, ChannelPost.Status.PREPARING);
    auto.setAutoPublish(true);

    // when
    pipeline.applyLecture(autoPost, new ChannelLectureBridge.LectureState("completed", "file-3", null));

    // then
    assertThat(autoPost.getStatus()).isEqualTo(ChannelPost.Status.APPROVED);
    assertThat(autoPost.getApprovedAt()).isNotNull();
  }

  @Test
  @DisplayName("「올려」: 토큰 없이 → 카드만, 카드 토큰으로 → APPROVED. 문구가 바뀌면 옛 토큰 거절")
  void approveTwoStep() {
    // given
    ChannelPost p = ChannelTestData.post(9, ChannelPlatform.YOUTUBE, ChannelPost.Status.REVIEW);
    p.setVideoFileId("file-9");
    when(posts.findById(9L)).thenReturn(Optional.of(p));

    // when
    Map<String, Object> card = pipeline.approve(7L, 9L, null);
    String token = (String) card.get("confirmToken");

    // then
    assertThat(card.get("needsConfirm")).isEqualTo(true);
    assertThat(p.getStatus()).isEqualTo(ChannelPost.Status.REVIEW);
    assertThat(card.get("videoUrl")).isEqualTo("/factory/files/file-9");

    // given — 문구 수정 후 옛 토큰
    p.setTitle("바뀐 제목");

    // when / then
    assertThatThrownBy(() -> pipeline.approve(7L, 9L, token)).hasMessageContaining("바뀌었습니다");

    // when — 새 토큰
    Map<String, Object> ok = pipeline.approve(7L, 9L, ChannelPipeline.confirmToken(p));

    // then
    assertThat(p.getStatus()).isEqualTo(ChannelPost.Status.APPROVED);
    assertThat(ok.get("message").toString()).contains("올리는 중");
    verify(accounts).requireConnected(7L, ChannelPlatform.YOUTUBE);
  }

  @Test
  @DisplayName("영상이 없거나 다른 원장 게시물이면 승인하지 않는다")
  void approveGuards() {
    // given
    ChannelPost noVideo = ChannelTestData.post(1, ChannelPlatform.YOUTUBE, ChannelPost.Status.REVIEW);
    when(posts.findById(1L)).thenReturn(Optional.of(noVideo));

    // when / then
    assertThatThrownBy(() -> pipeline.approve(7L, 1L, null)).hasMessageContaining("영상");
    assertThatThrownBy(() -> pipeline.approve(8L, 1L, null)).hasMessageContaining("찾을 수 없습니다");
  }

  @Test
  @DisplayName("문구 고치기: 과장 표현은 거절, 고치면 EDITED·해시태그 정리. 올린 뒤에는 못 고침")
  void editCopy() {
    // given
    ChannelPost p = ChannelTestData.post(4, ChannelPlatform.INSTAGRAM, ChannelPost.Status.REVIEW);
    when(posts.findById(4L)).thenReturn(Optional.of(p));

    // when
    pipeline.edit(7L, 4L, "what 정리", null, "#문법, 관계대명사");

    // then
    assertThat(p.getCopySource()).isEqualTo(ChannelPost.CopySource.EDITED);
    assertThat(p.getHashtags()).isEqualTo("영어인강 문법 관계대명사");
    assertThatThrownBy(() -> pipeline.edit(7L, 4L, "역대급 정리", null, null)).isInstanceOf(IllegalStateException.class);
    p.setStatus(ChannelPost.Status.PUBLISHED);
    assertThatThrownBy(() -> pipeline.edit(7L, 4L, "제목", null, null)).hasMessageContaining("올리기 전");
  }
}
