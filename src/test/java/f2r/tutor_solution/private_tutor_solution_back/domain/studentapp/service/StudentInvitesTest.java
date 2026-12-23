package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentInviteLink.Status;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentInviteBatch;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentInviteLink;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentInviteBatchRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentInviteLinkRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class StudentInvitesTest {
  @Test
  void givenEncryptedToken_whenOpenedForDifferentStudentOrBatch_thenAuthenticationFails() {
    var cipher = new StudentInviteCipher("test-key", "unused-fallback");
    String token = "synthetic-student-invite-token";

    byte[] encrypted = cipher.encrypt(token, "batch-1", 1L);

    assertThat(new String(encrypted, StandardCharsets.UTF_8)).doesNotContain(token);
    assertThat(cipher.decrypt(encrypted, "batch-1", 1L)).isEqualTo(token);
    assertThatThrownBy(() -> cipher.decrypt(encrypted, "batch-1", 2L)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> cipher.decrypt(encrypted, "batch-2", 1L)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void givenExactCardExpiry_whenReadAndPurged_thenNoPlaintextRemainsAvailable() {
    Clock clock = Clock.fixed(Instant.parse("2026-12-02T06:00:00Z"), ZoneOffset.UTC);
    LocalDateTime now = LocalDateTime.now(clock);
    var owner = new AuthenticatedPrincipal(1L, "school", "TUTOR");
    var batches = mock(StudentInviteBatchRepository.class);
    var links = mock(StudentInviteLinkRepository.class);
    var access = mock(EasyTutorAccessService.class);
    var cipher = new StudentInviteCipher("test-key", "unused-fallback");
    var service = new StudentInvites(batches, links, cipher, mock(StudentAppCodeService.class), access,
        mock(EasyStudentRepository.class), mock(CoordIdentityRepository.class), mock(JdbcTemplate.class), clock);
    when(batches.findById("batch")).thenReturn(Optional.of(new StudentInviteBatch("batch", 3L, null, null, null, now, now.plusDays(6))));
    when(access.requireAllowedBusiness(owner, 3L)).thenReturn(EasyBusiness.builder().name("학원").build());
    when(links.findByBatchIdOrderByMaskedNameAscStudentIdAsc("batch")).thenReturn(List.of(
        new StudentInviteLink("batch", 4L, "학○생", StudentInviteLink.Status.NEW, 8L, "hash",
            cipher.encrypt("synthetic", "batch", 4L))));

    var card = service.card(owner, "batch", false);
    service.purgeExpired();

    assertThat(card.expired()).isTrue();
    assertThat(card.students()).containsExactly(new StudentInvites.CardRow("학○생", "EXPIRED", null));
    verify(links).clearBatch("batch");
    verify(links).clearExpired(now);
    verify(links).expireLinks(Status.EXPIRED, now);
  }

  private final Clock clock = Clock.fixed(Instant.parse("2026-12-02T06:00:00Z"), ZoneOffset.UTC);
  private final LocalDateTime now = LocalDateTime.now(clock);
  private final StudentInviteBatchRepository batches = mock(StudentInviteBatchRepository.class);
  private final StudentInviteLinkRepository links = mock(StudentInviteLinkRepository.class);
  private final StudentAppCodeService codes = mock(StudentAppCodeService.class);
  private final EasyStudentRepository students = mock(EasyStudentRepository.class);
  private final CoordIdentityRepository identity = mock(CoordIdentityRepository.class);
  private final StudentInvites invites = new StudentInvites(batches, links, new StudentInviteCipher("key", "fallback"),
      codes, mock(EasyTutorAccessService.class), students, identity, mock(JdbcTemplate.class), clock);

  @Test
  void givenUsedAndMissingCodes_whenEstimating_thenOnlyAnExplicitRenewalIncludesTheUsedCode() {
    // given
    var used = mock(StudentAppCode.class);
    when(used.getLastUsedAt()).thenReturn(now);
    when(codes.activeCode(3L, 4L)).thenReturn(Optional.of(used));
    // when / then
    assertThat(invites.estimate(3L, List.of(4L, 5L), StudentInvites.Mode.MISSING_ONLY))
        .isEqualTo(new StudentInvites.Counts(2, 1, 1));
    assertThat(invites.estimate(3L, List.of(4L, 5L), StudentInvites.Mode.REISSUE))
        .isEqualTo(new StudentInvites.Counts(2, 2, 0));
  }

  @Test
  void givenAnExistingAppCode_whenConfirmingRenewal_thenOnlyThePreviousInviteIsReplaced() {
    // given
    var owner = new AuthenticatedPrincipal(1L, "school", "TUTOR");
    var student = EasyStudent.builder().name("학생").build();
    var row = mock(CoordIdentityRepository.Row.class);
    when(row.getStudentId()).thenReturn(4L);
    when(identity.rows(3L, List.of(4L), false)).thenReturn(List.of(row));
    when(students.findAllById(List.of(4L))).thenReturn(List.of(student));
    when(codes.lockEnrolled(4L)).thenReturn(student);
    var code = mock(StudentAppCode.class);
    when(code.getCodeId()).thenReturn(8L);
    when(codes.activeCode(3L, 4L)).thenReturn(Optional.of(code));
    var draft = new StudentInvites.Draft(3L, null, List.of(4L), StudentInvites.Mode.REISSUE,
        new StudentInvites.Counts(1, 1, 0));
    // when
    var result = invites.confirm(owner, draft);
    // then
    assertThat(result.created()).isOne();
    verify(links).expirePrevious(3L, 4L, Status.EXPIRED);
    verify(codes, never()).issue(any(), any(), any());
    var batch = org.mockito.ArgumentCaptor.forClass(StudentInviteBatch.class);
    verify(batches).saveAndFlush(batch.capture());
    assertThat(batch.getValue().getExpiresAt()).isEqualTo(now.plusDays(30));
    assertThat(batch.getValue().getLinkExpiresAt()).isEqualTo(now.plusDays(30));
  }

  @Test
  void givenAValidLink_whenReopenedWithinAMonth_thenEveryEntryWorksUntilItExpiresOrIsReplaced() {
    // given
    String token = "A".repeat(43);
    String hash = StudentAppCodeService.hash(token);
    var code = mock(StudentAppCode.class);
    when(links.findByTokenHash(hash)).thenReturn(Optional.of(new StudentInviteLink("batch", 4L, "학○생", Status.NEW,
        8L, hash, null)));
    when(students.findLockedByStudentId(4L)).thenReturn(Optional.of(EasyStudent.builder().name("학생").build()));
    when(codes.activeSession(8L, 4L)).thenReturn(Optional.of(code));
    when(links.markEntered(eq(hash), eq(Status.USED), eq(now))).thenReturn(1, 1, 0);
    // when / then
    assertThat(invites.redeem(token)).contains(code);
    assertThat(invites.redeem(token)).contains(code);
    assertThat(invites.redeem(token)).isEmpty();
    verify(codes, org.mockito.Mockito.times(2)).markFirstUse(8L, 4L);
  }

  @Test
  void givenStudentSession_whenChecked_thenOnlyAnActiveStudentLoginCounts() {
    // given
    when(codes.activeSession(8L, 4L)).thenReturn(Optional.of(mock(StudentAppCode.class)));
    // when / then
    assertThat(invites.signedIn(new AuthenticatedPrincipal(-4L, "app:8", "STUDENT_APP", null))).isTrue();
    assertThat(invites.signedIn(new AuthenticatedPrincipal(-4L, "app:9", "STUDENT_APP", null))).isFalse();
    assertThat(invites.signedIn(new AuthenticatedPrincipal(1L, "school", "TUTOR"))).isFalse();
    assertThat(invites.signedIn(null)).isFalse();
  }
}
