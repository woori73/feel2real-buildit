package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemories.Category.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInviteCipher;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

class CodiMemoriesTest {
  final CodiMemoryRepository repo = mock(CodiMemoryRepository.class);
  final CodiMemoryChoiceRepository choices = mock(CodiMemoryChoiceRepository.class);
  final CodiAppAccess access = mock(CodiAppAccess.class);
  final StudentInviteCipher cipher = mock(StudentInviteCipher.class);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(46L, "demo", "TUTOR");
  final CodiMemories memories =
      new CodiMemories(
          access, repo, choices, cipher, Clock.systemUTC(), JsonMapper.builder().build());

  @BeforeEach
  void owner() {
    when(access.requireWorkspace(owner)).thenReturn(12L);
  }

  @Test
  void givenOverlappingContactNames_whenAskingForOneNumber_thenNoAmbiguousValueIsDecrypted() {
    var permission = new CodiMemoryChoice();
    permission.id = 1L;
    permission.enabled = true;
    when(choices.findFirstByOwnerIdAndAcademyIdAndCategoryOrderByIdDesc(46L, 12L, CONTACT))
        .thenReturn(Optional.of(permission));
    var a = new CodiPersonMemory();
    a.category = CONTACT;
    a.subject = "시연별 어머님";
    var b = new CodiPersonMemory();
    b.category = CONTACT;
    b.subject = "별 어머님";
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L, 12L))
        .thenReturn(List.of(a, b));
    assertThat(memories.context(owner, "시연별 어머님 연락처 알려 줘", true).prompt()).contains("번호 후보가 여럿");
    verifyNoInteractions(cipher);
  }

  @Test
  void givenNewOwner_whenOpeningSettings_thenPersonalAndLearningDefaultOnButNumbersDefaultOff() {
    var states = memories.settings(owner).choices();
    assertThat(states.get(OWNER).enabled()).isTrue();
    assertThat(states.get(STUDENT).enabled()).isTrue();
    assertThat(states.get(CONTACT).enabled()).isFalse();
    assertThat(states.get(ACCOUNT).enabled()).isFalse();
  }

  @Test
  void givenSensitiveValue_whenCategoryIsOffOrConsentMissing_thenNothingIsSaved() {
    var d = new CodiMemories.Draft(CONTACT, "시연별 어머님", "010-0000-0046");
    assertThatThrownBy(() -> memories.save(owner, UUID.randomUUID(), d, null, false))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> memories.configure(owner, CONTACT, true, false, null))
        .isInstanceOf(ResponseStatusException.class);
    verify(repo, never()).save(any());
    verify(choices, never()).save(any());
  }

  @Test
  void
      givenResidentNumbersIncludingSeparatedAndFullwidthDigits_whenWritingAnyCategory_thenReject() {
    for (var type : CodiMemories.Category.values())
      for (String input : List.of("９９０１０１－１００００００", "990101 1 000000", "9901011000000"))
        assertThatThrownBy(() -> CodiMemories.validate(new CodiMemories.Draft(type, "시연", input)))
            .isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void
      givenMislabelledNumbersOrVaultValues_whenWritingOrdinaryMemory_thenRejectButDatesAreAllowed() {
    for (String note : List.of("010.0000.0046", "123-45-123456", "비밀번호 demo-secret"))
      assertThatThrownBy(() -> CodiMemories.validate(new CodiMemories.Draft(STUDENT, "시연", note)))
          .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(
            () ->
                CodiMemories.validate(new CodiMemories.Draft(ACCOUNT, "시연", "4111 1111 1111 1111")))
        .isInstanceOf(ResponseStatusException.class);
    assertThat(
            CodiMemories.validate(new CodiMemories.Draft(OWNER, "원장", "2026-12-07 09:00에 상담"))
                .note())
        .contains("09:00");
  }

  @Test
  void givenReenabledCategory_whenApprovingOldDraft_thenItCannotReviveDeletedMemories() {
    var c = new CodiMemoryChoice();
    c.enabled = true;
    c.id = 2L;
    when(choices.findFirstByOwnerIdAndAcademyIdAndCategoryOrderByIdDesc(46L, 12L, STUDENT))
        .thenReturn(Optional.of(c));
    assertThatThrownBy(
            () ->
                memories.save(
                    owner,
                    UUID.randomUUID(),
                    new CodiMemories.Draft(STUDENT, "시연", "전화 상담 선호"),
                    0L,
                    false))
        .isInstanceOf(ResponseStatusException.class);
    verify(repo, never()).save(any());
  }

  @Test
  void
      givenSensitiveRecall_whenModelEchoesDifferentSeparators_thenHistoryContainsOnlyMaskedDigits() {
    var recall = new CodiMemories.Recall("", List.of("01000000046", "1234-5678"));
    assertThat(recall.forTranscript("010-0000-0046 또는 1234 5678"))
        .contains("0046", "5678")
        .doesNotContain("010-0000", "1234");
  }

  @Test
  void givenMemorySettingsNotice_whenShown_thenItSaysNoTrainingWithoutServerWording() {
    // given: 원장 결정 12-09 — 「Claude API(해외 서버)로 전송」 표현 삭제
    String notice = CodiMemories.NOTICE;

    // when / then
    assertThat(notice).isEqualTo("입력한 내용은 AI 학습에 쓰이지 않습니다.").doesNotContain("API", "해외", "서버");
    assertThat(CodiMemories.VERSION).isEqualTo("2026-12-09");
  }

  private CodiPersonMemory card(String id, CodiMemories.Category type, String subject) {
    var c = new CodiPersonMemory();
    c.id = id;
    c.ownerId = 46L;
    c.academyId = 12L;
    c.category = type;
    c.subject = subject;
    c.noteEnc = new byte[] {1};
    return c;
  }

  @Test
  void givenCompactionDrafts_whenMakingCandidates_thenPrivateScoresDuplicatesAndInvalidAreDropped() {
    // given
    var existing = card("11111111-1111-1111-1111-111111111111", OWNER, "원장 말투");
    var same = card("22222222-2222-2222-2222-222222222222", OWNER, "휴원 규칙");
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L, 12L)).thenReturn(List.of(existing, same));
    when(cipher.decrypt(any(), eq(existing.cipherContext()), eq(46L))).thenReturn("길게 설명");
    when(cipher.decrypt(any(), eq(same.cipherContext()), eq(46L))).thenReturn("토요일 휴원");
    var drafts = List.of(
        new CodiMemories.Draft(OWNER, "원장 말투", "짧게 존댓말"),
        new CodiMemories.Draft(OWNER, "휴원 규칙", "토요일 휴원"),
        new CodiMemories.Draft(STUDENT, "학생A", "중간고사 85점"),
        new CodiMemories.Draft(CONTACT, "어머님", "01000000000"),
        new CodiMemories.Draft(OWNER, "원장  말투", "중복"),
        new CodiMemories.Draft(STUDENT, "학생B", "영어 독해를 먼저 봐 달라고 함"));
    // when
    var out = memories.candidates(owner, drafts);
    // then
    assertThat(out).hasSize(2);
    assertThat(out.get(0).path("subject").asText()).isEqualTo("원장 말투");
    assertThat(out.get(0).path("replaces").asText()).isEqualTo(existing.id);
    assertThat(out.get(1).path("subject").asText()).isEqualTo("학생B");
    assertThat(out.get(1).has("replaces")).isFalse();
    assertThat(out.get(1).path("revision").asLong()).isZero();
    verify(repo, never()).save(any());
  }

  @Test
  void givenStudentMemoryTurnedOff_whenMakingCandidates_thenThatCategoryIsSkipped() {
    // given
    var off = new CodiMemoryChoice();
    off.id = 5L;
    off.enabled = false;
    when(choices.findFirstByOwnerIdAndAcademyIdAndCategoryOrderByIdDesc(46L, 12L, STUDENT)).thenReturn(Optional.of(off));
    // when
    var out = memories.candidates(owner, List.of(new CodiMemories.Draft(STUDENT, "학생B", "독해 먼저")));
    // then
    assertThat(out).isEmpty();
  }

  @Test
  void givenExistingCards_whenListingSubjects_thenOnlyEnabledNonPrivateNamesAreReturned() {
    // given
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L, 12L)).thenReturn(List.of(
        card("a", OWNER, "원장 말투"), card("b", CONTACT, "어머님"), card("c", OWNER, "원장 말투")));
    // when
    var names = memories.subjects(owner);
    // then
    assertThat(names).containsExactly("원장 말투");
    verifyNoInteractions(cipher);
  }

  @Test
  void givenCompactionDrafts_whenRemembering_thenNewCardIsSavedAndSameSubjectCardIsUpdatedWithoutApproval() {
    // given
    String existingId = "11111111-1111-1111-1111-111111111111";
    var existing = card(existingId, OWNER, "말투");
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L, 12L)).thenReturn(List.of(existing));
    when(repo.findById(existingId)).thenReturn(Optional.of(existing));
    when(cipher.decrypt(any(), eq(existing.cipherContext()), eq(46L))).thenReturn("길게 설명");
    when(cipher.encrypt(any(), any(), anyLong())).thenReturn(new byte[] {2});
    var drafts = List.of(
        new CodiMemories.Draft(OWNER, "말투", "짧게 존댓말"),
        new CodiMemories.Draft(OWNER, "목표 · 중등부 확장", "내년 봄 중등부 반 개설"),
        new CodiMemories.Draft(STUDENT, "학생A", "기말 92점"));
    // when
    var saved = memories.remember(owner, drafts);
    // then
    assertThat(saved).extracting(r -> r.card().subject()).containsExactly("말투", "목표 · 중등부 확장");
    assertThat(saved.getFirst().card().id()).isEqualTo(existingId);
    assertThat(saved.getFirst().previous()).isEqualTo(new CodiMemories.Draft(OWNER, "말투", "길게 설명"));
    assertThat(saved.get(1).card().id()).isNotEqualTo(existingId);
    assertThat(saved.get(1).previous()).isNull();
    assertThat(existing.noteEnc).containsExactly(2);
    verify(repo, times(2)).save(any());
  }

  @Test
  void givenMemoryCategoryTurnedOff_whenRemembering_thenNothingIsSaved() {
    // given
    var off = new CodiMemoryChoice();
    off.id = 7L;
    off.enabled = false;
    when(choices.findFirstByOwnerIdAndAcademyIdAndCategoryOrderByIdDesc(46L, 12L, OWNER)).thenReturn(Optional.of(off));
    // when
    var saved = memories.remember(owner, List.of(new CodiMemories.Draft(OWNER, "말투", "짧게")));
    // then
    assertThat(saved).isEmpty();
    verify(repo, never()).save(any());
  }

  @Test
  void givenOwnerAddressCard_whenReadingAddress_thenReturnsTheStoredHonorificOnly() {
    // given
    var card = card("33333333-3333-3333-3333-333333333333", OWNER, "호칭");
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L, 12L)).thenReturn(List.of(card));
    when(cipher.decrypt(any(), eq(card.cipherContext()), eq(46L))).thenReturn("선생님이라고 불러 줘");

    // when
    String address = memories.address(owner);

    // then
    assertThat(address).isEqualTo("선생님");
  }

  @Test
  void givenNoAddressCardOrOwnerMemoryOff_whenReadingAddress_thenEmptySoNoHonorificIsUsed() {
    // given
    var other = card("44444444-4444-4444-4444-444444444444", OWNER, "말투");
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L, 12L)).thenReturn(List.of(other));

    // when
    String withoutCard = memories.address(owner);
    var off = new CodiMemoryChoice();
    off.id = 3L;
    off.enabled = false;
    when(choices.findFirstByOwnerIdAndAcademyIdAndCategoryOrderByIdDesc(46L, 12L, OWNER))
        .thenReturn(Optional.of(off));
    String whenOff = memories.address(owner);

    // then
    assertThat(withoutCard).isEmpty();
    assertThat(whenOff).isEmpty();
    verifyNoInteractions(cipher);
  }

  @Test
  void givenVariousAddressNotes_whenCleaning_thenKeepsShortHonorificOrNothing() {
    // given / when / then
    assertThat(CodiMemories.addressOf("민수 쌤")).isEqualTo("민수 쌤");
    assertThat(CodiMemories.addressOf("대표님이라고")).isEqualTo("대표님");
    assertThat(CodiMemories.addressOf("")).isEmpty();
    assertThat(CodiMemories.addressOf("저를 부를 때는 항상 이름 뒤에 님을 붙여서 불러 주세요")).isEmpty();
  }

  @Test
  void givenExistingKnowHowCard_whenLearningSameSkillAgain_thenSameCardIsRefreshedNotDuplicated() {
    // given
    var existing = new CodiPersonMemory();
    existing.id = UUID.randomUUID().toString();
    existing.ownerId = 46L;
    existing.academyId = 12L;
    existing.category = OWNER;
    existing.subject = "할 줄 아는 것 · 휴대폰 조작";
    existing.updatedAt = Instant.parse("2026-12-01T00:00:00Z");
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L, 12L)).thenReturn(List.of(existing));
    when(cipher.encrypt(any(), any(), anyLong())).thenReturn(new byte[] {7});

    // when
    boolean learned = memories.learn(owner, "할 줄 아는 것 · 휴대폰 조작", "휴대폰 도우미로 앱을 열고 화면을 보고 눌러 일을 끝낼 수 있음");

    // then
    assertThat(learned).isTrue();
    var saved = org.mockito.ArgumentCaptor.forClass(CodiPersonMemory.class);
    verify(repo).save(saved.capture());
    assertThat(saved.getValue()).isSameAs(existing);
    assertThat(saved.getValue().updatedAt).isAfter(Instant.parse("2026-12-01T00:00:00Z"));
    assertThat(saved.getValue().noteEnc).containsExactly(7);
  }

  @Test
  void givenOwnerMemoryOffOrPrivateText_whenLearning_thenNothingIsSaved() {
    // given
    var off = new CodiMemoryChoice();
    off.id = 3L;
    off.enabled = false;

    // when / then: 숫자가 든 글은 검사에서 걸린다
    assertThat(memories.learn(owner, "할 줄 아는 것 · 전화", "010-1234-5678로 걸 수 있음")).isFalse();
    when(choices.findFirstByOwnerIdAndAcademyIdAndCategoryOrderByIdDesc(46L, 12L, OWNER)).thenReturn(Optional.of(off));
    assertThat(memories.learn(owner, "할 줄 아는 것 · 휴대폰 조작", "휴대폰 도우미로 앱을 열 수 있음")).isFalse();
    verify(repo, never()).save(any());
  }

  @Test
  void givenManyKnowHowCards_whenBuildingContext_thenOnlyMostRecentTenAreSentWithOtherOwnerCards() {
    // given: 최근 것부터 할 줄 아는 것 12장 + 호칭 1장
    var all = new ArrayList<CodiPersonMemory>();
    for (int i = 0; i < 12; i++) {
      var card = new CodiPersonMemory();
      card.id = "k" + i;
      card.category = OWNER;
      card.subject = "할 줄 아는 것 · 일" + (char) ('가' + i);
      card.ownerId = 46L;
      card.academyId = 12L;
      all.add(card);
    }
    var address = new CodiPersonMemory();
    address.id = "a";
    address.category = OWNER;
    address.subject = "호칭";
    address.ownerId = 46L;
    address.academyId = 12L;
    all.add(address);
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L, 12L)).thenReturn(all);
    when(cipher.decrypt(any(), any(), eq(46L))).thenReturn("할 수 있음");

    // when
    String prompt = memories.context(owner, "새 대화", true).prompt();

    // then
    assertThat(prompt).contains("할 줄 아는 것 · 일가", "할 줄 아는 것 · 일" + (char) ('가' + 9), "호칭")
        .doesNotContain("할 줄 아는 것 · 일" + (char) ('가' + 10), "할 줄 아는 것 · 일" + (char) ('가' + 11));
  }

  @Test
  void givenRememberedCardIds_whenReadingCurrentMemories_thenOnlyThoseStillStoredAreReturnedDecrypted() {
    // given: 다시 그린 대화의 기억 카드 두 개 중 하나는 지워졌다
    var kept = card("44444444-4444-4444-4444-444444444444", OWNER, "목표 · 비서실장");
    var other = card("55555555-5555-5555-5555-555555555555", OWNER, "말투");
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L, 12L)).thenReturn(List.of(kept, other));
    when(cipher.decrypt(any(), eq(kept.cipherContext()), eq(46L))).thenReturn("코디를 비서실장으로");

    // when
    var now = memories.current(owner, Set.of(kept.id, "66666666-6666-6666-6666-666666666666"));

    // then: 남은 카드만, 내용은 풀어서 돌려준다(묻지 않은 카드는 풀지 않는다)
    assertThat(now).containsOnlyKeys(kept.id);
    assertThat(now.get(kept.id).note()).isEqualTo("코디를 비서실장으로");
    verify(cipher, never()).decrypt(any(), eq(other.cipherContext()), anyLong());
    assertThat(memories.current(owner, Set.of())).isEmpty();
  }
}
