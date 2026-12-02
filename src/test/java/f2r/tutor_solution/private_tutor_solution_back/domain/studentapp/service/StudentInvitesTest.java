package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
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
    var cipher = new StudentInviteCipher("test-key");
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
    var cipher = new StudentInviteCipher("test-key");
    var service = new StudentInvites(batches, links, cipher, mock(StudentAppCodeService.class), access,
        mock(EasyStudentRepository.class), mock(CoordIdentityRepository.class), mock(JdbcTemplate.class), clock);
    when(batches.findById("batch")).thenReturn(Optional.of(new StudentInviteBatch("batch", 3L, null, null, null, now)));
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
  }
}
