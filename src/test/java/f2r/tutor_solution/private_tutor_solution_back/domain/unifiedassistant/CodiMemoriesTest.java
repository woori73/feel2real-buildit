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
    when(access.requireAcademy(owner)).thenReturn(12L);
  }

  @Test
  void givenConsentedStyle_whenOwnerBuildsHomepage_thenOnlyEnabledOwnerStyleIsAvailable() {
    var note = new CodiPersonMemory();
    note.category = OWNER; note.subject = "학원 소개"; note.ownerId = 46L; note.noteEnc = new byte[]{1};
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L,12L)).thenReturn(List.of(note));
    when(cipher.decrypt(note.noteEnc,note.cipherContext(),46L)).thenReturn("차분한 남색을 선호해요");
    String question = "우리 학원 홈페이지 만들어 줘";
    assertThat(memories.context(owner,question,true).prompt()).contains("차분한 남색");
    var disabled = new CodiMemoryChoice(); disabled.id = 2L; disabled.enabled = false;
    when(choices.findFirstByOwnerIdAndAcademyIdAndCategoryOrderByIdDesc(46L,12L,OWNER))
        .thenReturn(Optional.of(disabled));
    assertThat(memories.context(owner,question,true).prompt()).isEqualTo(question);
  }

  @Test
  void givenLearningMemo_whenStartingAcademyHomepage_thenPersonalStudentContextIsNotRead() {
    var student = new CodiPersonMemory();
    student.category = STUDENT;
    student.subject = "가명 학생";
    when(repo.findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(46L,12L))
        .thenReturn(List.of(student));
    var request = "우리 학원 홈페이지 만들어 줘";
    assertThat(memories.context(owner,request,true).prompt()).isEqualTo(request);
    verifyNoInteractions(cipher);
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
}
