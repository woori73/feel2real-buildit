package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CodiScrapsTest {
  CodiScrapRepository repo;
  CodiScrapImageRepository images;
  CodiScraps scraps;
  final Instant now = Instant.parse("2026-12-16T03:00:00Z");

  @BeforeEach
  void setUp() {
    repo = mock(CodiScrapRepository.class);
    images = mock(CodiScrapImageRepository.class);
    scraps = new CodiScraps(repo, images, InstantSource.fixed(now), new ObjectMapper());
  }

  static CodiScrap scrap(String id, long owner, long academy, String app, String title, String summary) {
    var s = new CodiScrap();
    s.id = id;
    s.ownerId = owner;
    s.academyId = academy;
    s.sourceApp = app;
    s.title = title;
    s.summary = summary;
    s.createdAt = Instant.parse("2026-12-15T01:00:00Z");
    return s;
  }

  @Test
  void givenSummaryAndPhoto_whenKeep_thenScrapAndPhotoSaved() {
    // given
    byte[] jpeg = {1, 2, 3};
    // when
    boolean saved = scraps.keep(7, 3, "Instagram", "수업 아이디어", "1. 질문으로 시작\n2. 3분 정리", jpeg);
    // then
    var row = ArgumentCaptor.forClass(CodiScrap.class);
    verify(repo).save(row.capture());
    assertThat(saved).isTrue();
    assertThat(row.getValue().title).isEqualTo("수업 아이디어");
    assertThat(row.getValue().hasImage).isTrue();
    assertThat(row.getValue().createdAt).isEqualTo(now);
    verify(images).save(any(CodiScrapImage.class));
  }

  @Test
  void givenBlankSummary_whenKeep_thenNothingSaved() {
    // given / when
    boolean saved = scraps.keep(7, 3, "Threads", "제목", "  ", null);
    // then
    assertThat(saved).isFalse();
    verifyNoInteractions(repo, images);
  }

  @Test
  void givenNoTitleAndHugePhoto_whenKeep_thenTitleFromFirstLineAndNoPhoto() {
    // given
    byte[] big = new byte[CodiScraps.IMAGE_LIMIT + 1];
    // when
    scraps.keep(7, 3, "YouTube", "", "영상 핵심: 오답 노트는 이유를 쓴다\n둘째 줄", big);
    // then
    var row = ArgumentCaptor.forClass(CodiScrap.class);
    verify(repo).save(row.capture());
    assertThat(row.getValue().title).isEqualTo("영상 핵심: 오답 노트는 이유를 쓴다");
    assertThat(row.getValue().hasImage).isFalse();
    verifyNoInteractions(images);
  }

  @Test
  void givenQuestions_whenAsks_thenOnlySavedPostQuestions() {
    // given / when / then
    assertThat(CodiScraps.asks("지난번에 저장해 둔 인스타 글 보여 줘")).isTrue();
    assertThat(CodiScraps.asks("스크랩한 거 정리해 줘")).isTrue();
    assertThat(CodiScraps.asks("기억해 둔 유튜브 요약 알려 줘")).isTrue();
    assertThat(CodiScraps.asks("오늘 수업 몇 시야")).isFalse();
    assertThat(CodiScraps.asks(null)).isFalse();
  }

  @Test
  void givenScraps_whenPickWithWords_thenMatchingFirstElseRecent() {
    // given
    var a = new CodiScraps.Item("a", "Instagram", "수업 아이디어", "질문으로 시작", false, Instant.EPOCH);
    var b = new CodiScraps.Item("b", "YouTube", "오답 노트", "이유를 쓴다", false, Instant.EPOCH);
    // when
    var hit = CodiScraps.pick(List.of(a, b), "저장해 둔 오답 노트 보여 줘");
    var none = CodiScraps.pick(List.of(a, b), "스크랩 보여 줘");
    // then
    assertThat(hit).extracting(CodiScraps.Item::id).containsExactly("b");
    assertThat(none).extracting(CodiScraps.Item::id).containsExactly("a", "b");
  }

  @Test
  void givenSavedPost_whenRecallAsksForIt_thenJsonWithDateAppTitleSummary() {
    // given
    when(repo.findTop200ByOwnerIdAndAcademyIdOrderByCreatedAtDesc(7, 3))
        .thenReturn(List.of(scrap("a", 7, 3, "Threads", "학원 홍보 글", "짧은 후기 3줄이 좋다")));
    // when
    String text = scraps.recall(7, 3, "스레드에서 저장해 둔 홍보 글 알려 줘");
    String other = scraps.recall(7, 3, "출석 확인해 줘");
    // then
    assertThat(text).startsWith(CodiScraps.RECALL_HEADER).contains("학원 홍보 글").contains("2026-12-15").contains("Threads");
    assertThat(other).isEmpty();
  }

  @Test
  void givenOtherOwnersScrap_whenDeleteOrImage_thenRefused() {
    // given
    when(repo.findById("a")).thenReturn(Optional.of(scrap("a", 8, 3, "Instagram", "t", "s")));
    // when / then
    assertThat(scraps.delete(7, 3, "a")).isFalse();
    assertThat(scraps.image(7, 3, "a")).isEmpty();
    verify(repo, never()).delete(any());
  }

  @Test
  void givenOwnScrap_whenDelete_thenPhotoAndScrapRemoved() {
    // given
    var mine = scrap("a", 7, 3, "Instagram", "t", "s");
    when(repo.findById("a")).thenReturn(Optional.of(mine));
    // when
    boolean deleted = scraps.delete(7, 3, "a");
    // then
    assertThat(deleted).isTrue();
    verify(images).deleteById("a");
    verify(repo).delete(mine);
  }

  @Test
  void givenLongDocument_whenDocument_thenSavedAsCodiDocumentBeyondScrapLimit() {
    // given
    String body = "가".repeat(CodiScraps.SUMMARY_LIMIT + 500);
    // when
    var id = scraps.document(7, 3, "회의 정리", body);
    // then
    var row = ArgumentCaptor.forClass(CodiScrap.class);
    verify(repo).save(row.capture());
    assertThat(id).contains(row.getValue().id);
    assertThat(row.getValue().sourceApp).isEqualTo(CodiScraps.DOCUMENT_APP);
    assertThat(row.getValue().summary).hasSize(CodiScraps.SUMMARY_LIMIT + 500);
  }

  @Test
  void givenOwnScrapAndOthers_whenHwpx_thenOnlyOwnerGetsFile() {
    // given
    when(repo.findById("a")).thenReturn(Optional.of(scrap("a", 7, 3, "코디 문서", "회의/정리:1", "본문")));
    // when
    var mine = scraps.hwpx(7, 3, "a");
    var other = scraps.hwpx(8, 3, "a");
    // then
    assertThat(mine).isPresent();
    assertThat(mine.get().fileName()).isEqualTo("회의 정리 1.hwpx");
    assertThat(mine.get().bytes()).isNotEmpty();
    assertThat(other).isEmpty();
  }

  @Test
  void givenBlankOrLongTitle_whenFileName_thenDefaultOrClipped() {
    // given / when / then
    assertThat(CodiScraps.fileName("  ")).isEqualTo("코디 문서.hwpx");
    assertThat(CodiScraps.fileName("가".repeat(80))).isEqualTo("가".repeat(60) + ".hwpx");
  }
}
