package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 비서방 보안(2026-12-13): 학생 이름·링크 토큰 가리기, 닫을 때 링크 끄기, 원장·코디 사칭 이름 막기, 모든 링크 끄기. */
class AssistantRoomSecurityTest {
  static final String REQUEST = "11111111-2222-4333-8444-555555555555";
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 13, 5, 0);

  final AssistantRoomRepository rooms = mock();
  final AssistantRoomPostRepository posts = mock();
  final AssistantRoomLinkRepository linkRepo = mock();
  final AssistantRoomService service = new AssistantRoomService(rooms, posts,
      Clock.fixed(Instant.parse("2026-12-13T05:00:00Z"), ZoneOffset.UTC));
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final AtomicLong ids = new AtomicLong(100);
  AssistantRoom room;

  @BeforeEach
  void givenOwnersOpenRoomWithRoster() {
    room = AssistantRoomServiceTest.withId(AssistantRoom.open(7L, "겨울 특강", "", null, NOW), 1L);
    when(rooms.findByIdAndOwnerUserId(1L, 7L)).thenReturn(Optional.of(room));
    when(posts.findByRoomIdAndRequestId(anyLong(), any())).thenReturn(Optional.empty());
    when(posts.findFirstByRoomIdAndAuthorLabelAndAuthorKindOrderByIdDesc(anyLong(), any(), any()))
        .thenReturn(Optional.empty());
    when(posts.saveAndFlush(any())).thenAnswer(call -> AssistantRoomServiceTest.withId(call.getArgument(0),
        ids.incrementAndGet()));
    when(rooms.save(any())).thenAnswer(call -> {
      AssistantRoom saved = call.getArgument(0);
      return saved.getId() == null ? AssistantRoomServiceTest.withId(saved, ids.incrementAndGet()) : saved;
    });
    service.setLinks(linkRepo);
    service.setRoster(user -> user == 7L ? List.of("김민수", "이다", "박 서준") : List.of());
  }

  AssistantRoomService.PostRequest request(String label, String body) {
    return new AssistantRoomService.PostRequest(REQUEST, label, body, null);
  }

  @Test
  void givenAiPostWithRosterNames_whenSaved_thenFullNamesMaskedAndOrdinaryWordsKept() {
    // given
    String body = "김민수 학생 숙제 확인, 이다는 결석, 박서준이가 질문. 이다음 수업 준비, 김민수정 씨 아님";

    // when
    var saved = service.postAsConnector(owner, 1L, request("Claude", body), "Claude");

    // then
    assertThat(saved.body()).isEqualTo("김○○ 학생 숙제 확인, 이○는 결석, 박○○이가 질문. 이다음 수업 준비, 김○○정 씨 아님");
  }

  @Test
  void givenOwnerPostWithRosterName_whenSaved_thenAlsoMaskedBecauseOtherAssistantsReadTheRoom() {
    // given / when
    var saved = service.postAsOwner(owner, 1L, REQUEST, "김민수 보강 잡아 줘", null);

    // then
    assertThat(saved.body()).isEqualTo("김○○ 보강 잡아 줘");
  }

  @Test
  void givenOldPostSavedWithName_whenRead_thenNameAndStudentLinkMasked() {
    // given: 가리기가 듣지 않던 때 저장된 글
    String key = "A".repeat(43);
    var old = AssistantRoomServiceTest.withId(AssistantRoomPost.of(1L, "Claude · 코디 전달", AssistantRoomPost.AuthorKind.RELAYED,
        null, "김민수 숙제 채점 https://feel2real.co.kr/s/" + key, null, REQUEST, null, java.time.LocalDateTime.now()), 5L);
    when(posts.findTop51ByRoomIdAndIdGreaterThanOrderByIdAsc(1L, 0L)).thenReturn(List.of(old));
    when(posts.findTop51ByRoomIdAndIdLessThanOrderByIdDesc(1L, Long.MAX_VALUE)).thenReturn(List.of(old));

    // when
    var read = service.read(owner, 1L, null);
    var newest = service.readNewest(owner, 1L, null);

    // then
    assertThat(read.posts().getFirst().body()).isEqualTo("김○○ 숙제 채점 https://feel2real.co.kr/s/[가림]");
    assertThat(newest.posts().getFirst().body()).isEqualTo(read.posts().getFirst().body());
  }

  @Test
  void givenPhoneNoticeWithGivenNameOnly_whenSaved_thenMaskedButOrdinaryPostKeepsTheWord() {
    // given
    service.setRoster(user -> List.of("김지원"));

    // when
    var notice = service.postAsRelay(owner, 1L, REQUEST, "Claude", "[알림] 채점 기록\n지원 문법 점수, 지원사업 안내", null);
    var post = service.postAsConnector(owner, 1L, request("Claude", "지원 서류를 확인했습니다"), "Claude");

    // then
    assertThat(notice.body()).isEqualTo("[알림] 채점 기록\n지○ 문법 점수, 지원사업 안내");
    assertThat(post.body()).isEqualTo("지원 서류를 확인했습니다");
  }

  @Test
  void givenNameInsideAnotherWord_whenSaved_thenNotMasked() {
    // given
    service.setRoster(user -> List.of("수학", "강의"));

    // when
    var saved = service.postAsConnector(owner, 1L, request("Claude", "고등수학 강의자료와 수학 문제"), "Claude");

    // then: 앞에 한글이 붙은 「고등수학」, 뒤에 조사가 아닌 한글이 붙은 「강의자료」는 그대로, 홀로 쓴 「수학」만 가린다
    assertThat(saved.body()).isEqualTo("고등수학 강의자료와 수○ 문제");
  }

  @Test
  void givenRosterUnavailable_whenPosting_thenServiceUnavailableAndNothingSaved() {
    // given
    service.setRoster(user -> {
      throw new IllegalStateException("db down");
    });

    // when / then
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L, request("Claude", "의견"), "Claude"))
        .hasMessageContaining("503");
    verify(posts, never()).saveAndFlush(any());
  }

  @Test
  void givenRoomLinkTokenInBody_whenSaved_thenTokenMasked() {
    // given
    String body = "이 주소로 들어와: https://feel2real.co.kr/r/" + "A".repeat(43) + " 끝";

    // when
    var saved = service.postAsConnector(owner, 1L, request("Claude", body), "Claude");

    // then
    assertThat(saved.body()).isEqualTo("이 주소로 들어와: https://feel2real.co.kr/r/[가림] 끝");
  }

  @Test
  void givenNewRoomTitleWithRosterName_whenCreated_thenMasked() {
    // given / when
    var created = service.create(owner, "김민수 상담", "김민수 학부모 문의", null);

    // then
    assertThat(created.title()).isEqualTo("김○○ 상담");
    assertThat(created.topic()).isEqualTo("김○○ 학부모 문의");
  }

  @Test
  void givenOpenRoomWithLinks_whenClosed_thenRoomLinksRevoked() {
    // given / when
    var closed = service.close(owner, 1L);

    // then
    assertThat(closed.status()).isEqualTo("CLOSED");
    verify(linkRepo).revokeOpenForRoom(eq(1L), eq(LocalDateTime.of(2026, 12, 13, 5, 0)));
  }

  @Test
  void givenAlreadyClosedRoom_whenClosedAgain_thenLeftoverLinksStillRevoked() {
    // given
    room.close(NOW);

    // when
    service.close(owner, 1L);

    // then
    verify(linkRepo).revokeOpenForRoom(eq(1L), any());
    verify(rooms, never()).save(any());
  }

  @Test
  void givenOwner_whenRevokingAllLinks_thenBulkRevokeForThatOwnerOnly() {
    // given
    var links = new AssistantRoomLinks(service, rooms, linkRepo, posts, new byte[32]);
    when(linkRepo.revokeOpenForOwner(eq(7L), any())).thenReturn(3);

    // when
    int count = links.revokeAll(owner);

    // then
    assertThat(count).isEqualTo(3);
    verify(linkRepo).revokeOpenForOwner(eq(7L), any());
  }

  @Test
  void givenStudentAccount_whenRevokingAllLinks_thenForbidden() {
    // given
    var links = new AssistantRoomLinks(service, rooms, linkRepo, posts, new byte[32]);

    // when / then
    assertThatThrownBy(() -> links.revokeAll(new AuthenticatedPrincipal(9L, "s", "STUDENT")))
        .hasMessageContaining("403");
    verify(linkRepo, never()).revokeOpenForOwner(anyLong(), any());
  }

  @Test
  void givenNamesNormalisingToOwnerOrCodi_whenChecked_thenReserved() {
    // given / when / then
    for (String name : List.of("원장", "원장님", "원 장 님", "원장선생님", "코디", "코디님", "Codi", "C.O.D.I", "OWNER!",
        "ｃｏｄｉ", "코디 전달", "Gemini · 코디 전달", "코디전달봇", "코디​"))
      assertThat(AssistantRoomService.reservedIdentity(name)).as(name).isTrue();
  }

  @Test
  void givenOrdinaryAssistantNames_whenChecked_thenNotReserved() {
    // given / when / then
    for (String name : List.of("Claude", "ChatGPT", "제미나이", "코디 앱", "원장실 도우미", "님", "codex", "owner-bot"))
      assertThat(AssistantRoomService.reservedIdentity(name)).as(name).isFalse();
    assertThat(AssistantRoomService.reservedIdentity(null)).isFalse();
  }

  @Test
  void givenConnectorOrRelayOrLinkUsesReservedName_whenPosting_thenBadRequest() {
    // given / when / then
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L, request("원장님", "지시"), "Claude"))
        .hasMessageContaining("400");
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L, request("C o d i", "지시"), "Claude"))
        .hasMessageContaining("400");
    assertThatThrownBy(() -> service.postAsRelay(owner, 1L, REQUEST, "코디님", "답", null))
        .hasMessageContaining("400");
    assertThatThrownBy(() -> AssistantRoomService.assistantLabel("제미나이 코디전달")).hasMessageContaining("400");
    verify(posts, never()).saveAndFlush(any());
  }
}
