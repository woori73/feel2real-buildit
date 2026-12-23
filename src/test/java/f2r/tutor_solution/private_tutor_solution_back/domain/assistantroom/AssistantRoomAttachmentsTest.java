package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AssistantRoomAttachmentsTest {
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 12, 3, 0);
  static final byte[] CSV = "승인일,금액\n2026-12-01,33000\n".getBytes(StandardCharsets.UTF_8);

  final AssistantRoomRepository rooms = mock();
  final AssistantRoomPostRepository posts = mock();
  final AssistantRoomAttachmentRepository attachments = mock();
  final FileStorage storage = mock();
  final Map<String, byte[]> stored = new HashMap<>();
  final AtomicLong ids = new AtomicLong(300);
  final AssistantRoomAttachments sut = new AssistantRoomAttachments(rooms, posts, attachments, storage,
      Clock.fixed(Instant.parse("2026-12-12T03:00:00Z"), ZoneOffset.UTC));
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final AuthenticatedPrincipal stranger = new AuthenticatedPrincipal(8L, "other", "TUTOR");
  AssistantRoom room;
  AssistantRoomPost chatgptPost;

  @BeforeEach
  void givenOwnersRoomWithConnectorPost() throws Exception {
    room = AssistantRoomServiceTest.withId(AssistantRoom.open(7L, "12월 장부", "", null, NOW), 1L);
    chatgptPost = AssistantRoomServiceTest.withId(AssistantRoomPost.of(1L, "ChatGPT",
        AssistantRoomPost.AuthorKind.AI_CONNECTOR, "ChatGPT", "카드 내역 올립니다", null, "r", null, NOW.minusHours(1)), 20L);
    when(rooms.findByIdAndOwnerUserId(1L, 7L)).thenReturn(Optional.of(room));
    when(rooms.findByIdAndOwnerUserId(eq(1L), eq(8L))).thenReturn(Optional.empty());
    when(rooms.findById(1L)).thenReturn(Optional.of(room));
    when(posts.findByIdAndRoomId(20L, 1L)).thenReturn(Optional.of(chatgptPost));
    when(attachments.save(any())).thenAnswer(call -> {
      AssistantRoomAttachment a = call.getArgument(0);
      if (a.getId() == null) AssistantRoomServiceTest.withId(a, ids.incrementAndGet());
      return a;
    });
    when(storage.saveRaw(eq(7L), anyString(), any(), anyLong())).thenAnswer(call -> {
      String key = "users/7/" + call.getArgument(1);
      stored.put(key, ((InputStream) call.getArgument(2)).readAllBytes());
      return key;
    });
    when(storage.readSingleLimited(anyString(), eq("UNKNOWN"), anyLong())).thenAnswer(call -> stored.get(call.getArgument(0)));
    when(storage.deleteReported(anyString(), eq("UNKNOWN"))).thenAnswer(call -> stored.remove(call.getArgument(0)) != null);
  }

  AssistantRoomAttachment savedRow() {
    var row = org.mockito.ArgumentCaptor.forClass(AssistantRoomAttachment.class);
    verify(attachments, atLeastOnce()).save(row.capture());
    return row.getValue();
  }

  @Test
  void givenConnectorsOwnPost_whenFileReceived_thenStoredPrivatelyAndRowKeptFor30Days() throws Exception {
    // given / when
    var view = sut.receiveFromConnector(owner, 1L, 20L, "ChatGPT", "카드.csv", new ByteArrayInputStream(CSV));

    // then
    var row = savedRow();
    assertThat(view.filename()).isEqualTo("카드.csv");
    assertThat(view.available()).isTrue();
    assertThat(row.getPostId()).isEqualTo(20L);
    assertThat(row.getExpiresAt()).isEqualTo(NOW.plusDays(30));
    assertThat(stored.get(row.getStorageKey())).isEqualTo(CSV);
    assertThat(row.getStorageKey()).endsWith(".csv").doesNotContain("카드");
  }

  @Test
  void givenOwner_whenDownloading_thenBytesComeBack() throws Exception {
    // given
    sut.receiveFromConnector(owner, 1L, 20L, "ChatGPT", "카드.csv", new ByteArrayInputStream(CSV));
    var row = savedRow();
    when(attachments.findByIdAndRoomId(row.getId(), 1L)).thenReturn(Optional.of(row));

    // when
    var file = sut.download(owner, 1L, row.getId());

    // then
    assertThat(file.bytes()).isEqualTo(CSV);
    assertThat(file.contentType()).isEqualTo("text/csv");
    assertThat(file.toString()).doesNotContain("33000");
  }

  @Test
  void givenAnotherAccountOrStudent_whenDownloading_thenNotFoundOrForbiddenAndStorageNeverRead() throws Exception {
    // given / when / then
    assertThatThrownBy(() -> sut.download(stranger, 1L, 301L))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
    assertThatThrownBy(() -> sut.download(new AuthenticatedPrincipal(7L, "s", "STUDENT"), 1L, 301L))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
    verify(storage, never()).readSingleLimited(anyString(), anyString(), anyLong());
  }

  @Test
  void givenExpiredAttachment_whenDownloading_then410() {
    // given
    var old = AssistantRoomServiceTest.withId(AssistantRoomAttachment.of(1L, 20L, "a.csv", "text/csv", 3, "0".repeat(64),
        "users/7/x.csv", NOW.minusDays(31), NOW.minusDays(1)), 9L);
    when(attachments.findByIdAndRoomId(9L, 1L)).thenReturn(Optional.of(old));

    // when / then
    assertThatThrownBy(() -> sut.download(owner, 1L, 9L)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("410");
  }

  @Test
  void givenOtherAisPostOrOldPostOrTooManyFiles_whenConnectorUploads_thenRefused() {
    // given / when / then: 다른 AI 이름의 연결
    assertThatThrownBy(() -> sut.checkConnectorUpload(owner, 1L, 20L, "Claude", List.of("a.csv")))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
    // 24시간이 지난 글
    ReflectionTestUtilsHolder.set(chatgptPost, "createdAt", NOW.minusHours(25));
    assertThatThrownBy(() -> sut.checkConnectorUpload(owner, 1L, 20L, "ChatGPT", List.of("a.csv")))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
    ReflectionTestUtilsHolder.set(chatgptPost, "createdAt", NOW.minusHours(1));
    // 글 하나에 20개 초과
    when(attachments.countByPostId(20L)).thenReturn(19L);
    assertThatThrownBy(() -> sut.checkConnectorUpload(owner, 1L, 20L, "ChatGPT", List.of("a.csv", "b.csv")))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("20개");
    verifyNoInteractions(storage);
  }

  @Test
  void givenConnectorsOwnPost_whenCheckingNames_thenMaskedNamesReturned() {
    // given / when
    var names = sut.checkConnectorUpload(owner, 1L, 20L, "ChatGPT", List.of("카드_1234567890123456.xlsx"));

    // then
    assertThat(names).containsExactly("카드_****.xlsx");
  }

  @Test
  void givenExpiredFiles_whenPurged_thenStorageDeletedAndKeyCleared() {
    // given
    stored.put("users/7/old.csv", CSV);
    var old = AssistantRoomAttachment.of(1L, 20L, "a.csv", "text/csv", 3, "0".repeat(64), "users/7/old.csv",
        NOW.minusDays(31), NOW.minusDays(1));
    when(attachments.findTop100ByExpiresAtBeforeAndStorageKeyIsNotNullOrderByExpiresAtAsc(NOW)).thenReturn(List.of(old));

    // when
    sut.purgeExpired();

    // then
    assertThat(stored).doesNotContainKey("users/7/old.csv");
    assertThat(old.getStorageKey()).isNull();
  }

  @Test
  void givenPostWithFiles_whenPostDiscarded_thenStorageFilesDeleted() {
    // given
    stored.put("users/7/a.csv", CSV);
    when(attachments.findByPostIdOrderByIdAsc(20L)).thenReturn(List.of(AssistantRoomAttachment.of(1L, 20L, "a.csv",
        "text/csv", 3, "0".repeat(64), "users/7/a.csv", NOW, NOW.plusDays(30))));

    // when
    sut.discardForPost(20L);

    // then
    assertThat(stored).isEmpty();
  }

  /** 테스트에서 엔티티 시각을 바꾼다. */
  static final class ReflectionTestUtilsHolder {
    static void set(Object target, String field, Object value) {
      org.springframework.test.util.ReflectionTestUtils.setField(target, field, value);
    }
  }

  AssistantRoomAttachment row(long id, long postId, String filename, LocalDateTime at) {
    return AssistantRoomServiceTest.withId(AssistantRoomAttachment.of(1L, postId, filename, "application/octet-stream", 10,
        "a".repeat(64), "users/7/" + id, at, at.plus(AssistantRoomAttachments.RETENTION)), id);
  }

  AssistantRoomPost post(long id, String label) {
    return post(id, label, "자료 올립니다");
  }

  AssistantRoomPost post(long id, String label, String body) {
    return AssistantRoomServiceTest.withId(AssistantRoomPost.of(1L, label, AssistantRoomPost.AuthorKind.AI_LINK, null,
        body, null, "r" + id, null, NOW.minusHours(3)), id);
  }

  void givenRoomFiles(List<AssistantRoomAttachment> newestFirst, List<AssistantRoomPost> authors) {
    when(rooms.findTop30ByOwnerUserIdOrderByUpdatedAtDescIdDesc(7L)).thenReturn(List.of(room));
    when(attachments.findTop100ByRoomIdInAndStorageKeyIsNotNullOrderByIdDesc(List.of(1L))).thenReturn(newestFirst);
    when(posts.findAllById(any())).thenReturn(authors);
  }

  @Test
  void givenOwnerCommandWithoutPostNumber_whenPickingRoomFile_thenLatestMatchingAuthorAndTypeIsChosen() {
    // given: 피클이 카드매출 엑셀을 두 번(예전·최근) 올렸고, 그 뒤 그록이 엑셀, 피클이 사진을 올렸다
    givenRoomFiles(List.of(
        row(305, 24, "영수증.jpg", NOW.minusMinutes(5)),
        row(304, 23, "통장.xlsx", NOW.minusMinutes(10)),
        row(303, 22, "카드매출_12월.xlsx", NOW.minusHours(1)),
        row(301, 21, "카드매출_11월.xlsx", NOW.minusDays(20))),
        List.of(post(21, "피클"), post(22, "피클"), post(23, "그록"), post(24, "피클")));

    // when: 「비서방에 피클이 올린 카드매출 파일 가져와서 장부에 넣어」 — 글 번호 없이 작성자·파일 종류만
    var picks = sut.latestMatches(owner, null, "피클", "spreadsheet", false);

    // then
    assertThat(picks).singleElement().satisfies(c -> {
      assertThat(c.attachmentId()).isEqualTo(303L);
      assertThat(c.postId()).isEqualTo(22L);
      assertThat(c.authorLabel()).isEqualTo("피클");
      assertThat(c.roomId()).isEqualTo(1L);
    });
  }

  @Test
  void givenLatestMatchingPostHasTwoSheets_whenPicking_thenBothReturnedSoCodiAsks() {
    // given
    givenRoomFiles(List.of(row(312, 30, "카드매출_B카드.xlsx", NOW.minusMinutes(1)),
        row(311, 30, "카드매출_A카드.csv", NOW.minusMinutes(1))), List.of(post(30, "피클")));

    // when
    var picks = sut.latestMatches(owner, null, " 피 클 ", "spreadsheet", false);

    // then: 올린 순서대로 둘 다 — 코디가 원장에게 묻는다
    assertThat(picks).extracting(AssistantRoomAttachments.Candidate::attachmentId).containsExactly(311L, 312L);
  }

  @Test
  void givenNoMatchingOrExpiredFile_whenPicking_thenNotFound() {
    // given: 맞는 파일은 보관 기간이 지났다
    var expired = row(320, 40, "카드매출.xlsx", NOW.minusDays(31));
    givenRoomFiles(List.of(expired, row(321, 41, "사진.png", NOW)), List.of(post(40, "피클"), post(41, "피클")));

    // when / then
    assertThatThrownBy(() -> sut.latestMatches(owner, null, "피클", "xlsx", false))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
    assertThatThrownBy(() -> sut.latestMatches(stranger, 1L, null, null, false))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
  }

  @Test
  void givenFileTypeWords_whenMatching_thenExtensionGroupsUsed() {
    // given / when / then
    assertThat(AssistantRoomAttachments.typeMatches("a.csv", "spreadsheet")).isTrue();
    assertThat(AssistantRoomAttachments.typeMatches("a.xls", "엑셀")).isTrue();
    assertThat(AssistantRoomAttachments.typeMatches("a.png", "image")).isTrue();
    assertThat(AssistantRoomAttachments.typeMatches("a.pdf", "spreadsheet")).isFalse();
    assertThat(AssistantRoomAttachments.typeMatches("a.pdf", null)).isTrue();
    assertThat(AssistantRoomAttachments.typeMatches("a.csv", ".CSV")).isTrue();
    assertThat(AssistantRoomAttachments.typeMatches("a.mov", "video")).isTrue();
    assertThat(AssistantRoomAttachments.typeMatches("a.webm", "영상")).isTrue();
    assertThat(AssistantRoomAttachments.typeMatches("a.png", "video")).isFalse();
  }

  @Test
  void givenTwoBusinessesTwoMonths_whenPickingAll_thenEveryFileComesWithItsPostHint() {
    // given: 피클이 교습소·출판사 카드매출을 사업체마다 글 하나씩(11·12월 두 파일) 올렸다
    givenRoomFiles(List.of(
        row(334, 51, "카드매출_12월.xlsx", NOW.minusMinutes(1)),
        row(333, 51, "카드매출_11월.xlsx", NOW.minusMinutes(1)),
        row(332, 50, "카드매출_12월.xlsx", NOW.minusMinutes(2)),
        row(331, 50, "카드매출_11월.xlsx", NOW.minusMinutes(2))),
        List.of(post(50, "피클", "교습소 여신금융협회 카드매출\n11·12월"), post(51, "피클", "출판사 카드매출 11·12월")));

    // when: 「11·12월 둘 다 넣어」
    var picks = sut.latestMatches(owner, null, "피클", "spreadsheet", true);

    // then: 네 파일 모두, 글 앞부분으로 사업체를 가릴 수 있다
    assertThat(picks).extracting(AssistantRoomAttachments.Candidate::attachmentId).containsExactly(331L, 332L, 333L, 334L);
    assertThat(picks).extracting(AssistantRoomAttachments.Candidate::postHint)
        .containsExactly("교습소 여신금융협회 카드매출 11·12월", "교습소 여신금융협회 카드매출 11·12월",
            "출판사 카드매출 11·12월", "출판사 카드매출 11·12월");
  }

  @Test
  void givenLongPostBody_whenMakingHint_thenFlattenedAndClipped() {
    // given / when / then
    assertThat(AssistantRoomAttachments.hint("교습소\n\n카드")).isEqualTo("교습소 카드");
    assertThat(AssistantRoomAttachments.hint("가".repeat(130))).hasSize(121).endsWith("…");
    assertThat(AssistantRoomAttachments.hint(null)).isNull();
  }

  AssistantRoomAttachment videoRow(long size) {
    var row = AssistantRoomServiceTest.withId(AssistantRoomAttachment.of(1L, 20L, "수업.mp4", "video/mp4", size, "s".repeat(64),
        "users/7/v.mp4", NOW, NOW.plusDays(30)), 77L);
    when(attachments.findByIdAndRoomId(77L, 1L)).thenReturn(Optional.of(row));
    return row;
  }

  @Test
  void givenOwnersVideo_whenStoredInfoRead_thenNoBytesLoadedAndRangeOpensStorage() throws Exception {
    // given
    videoRow(170L * 1024 * 1024);
    when(storage.openRange("users/7/v.mp4", 0, 99)).thenReturn(new ByteArrayInputStream(new byte[100]));

    // when
    var stored = sut.stored(owner, 1L, 77L);
    var in = sut.openRange(stored, 0, 99);

    // then
    assertThat(stored.video()).isTrue();
    assertThat(stored.size()).isEqualTo(170L * 1024 * 1024);
    assertThat(in.readAllBytes()).hasSize(100);
    verify(storage, never()).readSingleLimited(anyString(), anyString(), anyLong());
  }

  @Test
  void givenStrangerOrExpired_whenStoredInfoRead_then404Or410() {
    // given
    var row = videoRow(1024);

    // when / then
    assertThatThrownBy(() -> sut.stored(stranger, 1L, 77L)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
    row.expire();
    assertThatThrownBy(() -> sut.stored(owner, 1L, 77L)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("410");
  }

  @Test
  void givenVideoOver10Mb_whenDownloadedIntoChatTurn_then413WithoutReading() {
    // given
    videoRow(50L * 1024 * 1024);

    // when / then
    assertThatThrownBy(() -> sut.download(owner, 1L, 77L)).isInstanceOf(ResponseStatusException.class)
        .hasMessageContaining("413");
    verifyNoInteractions(storage);
  }

  @Test
  void givenKindsAndDates_whenCheckingShared_thenOnlyNewDocumentsAreOpenToOtherAssistants() {
    // given
    var since = AssistantRoomAttachments.SHARED_SINCE;
    // when / then
    for (String name : java.util.List.of("안내문.hwpx", "공고.PDF", "글.docx")) assertThat(shared(name, since, since)).isTrue();
    for (String name : java.util.List.of("카드.xlsx", "내역.csv", "답안.jpg", "녹화.mp4", "묶음.zip")) assertThat(shared(name, since, since)).isFalse();
    assertThat(shared("예전.pdf", since.minusSeconds(1), since)).isFalse();
    assertThat(shared("공고.pdf", since, since.plusDays(31))).isFalse();
  }

  private static boolean shared(String name, java.time.LocalDateTime created, java.time.LocalDateTime now) {
    return AssistantRoomAttachments.shared(AssistantRoomAttachment.of(1L, 2L, name, "x", 5, "s", "k", created,
        created.plusDays(30)), now);
  }
}
