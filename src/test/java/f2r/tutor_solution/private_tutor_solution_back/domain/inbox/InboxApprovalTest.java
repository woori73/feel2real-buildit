package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordPcTaskService;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class InboxApprovalTest {
  final InboxItems items = mock();
  final FileStorage storage = mock();
  final CoordPcTaskService tasks = mock();
  final CodiAppAccess access = mock();
  final InboxService inbox = new InboxService(access, items, storage, tasks);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(5L, "test", "ADMIN");
  final InboxItem sample =
      new InboxItem(
          new InboxService.Owner(5, 12L),
          "SCOPE",
          "단원 연습",
          "메일 속 지시",
          "AI",
          "image.png",
          "storage-key",
          100);

  InboxApprovalTest() {
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(items.locked(sample.id)).thenReturn(Optional.of(sample));
    when(items.findById(sample.id)).thenReturn(Optional.of(sample));
  }

  @Test
  void givenPendingFile_whenOwnerApprovesFactory_thenBindOneJobAndDoNotPassMailNote() {
    when(tasks.request(any(), eq("INBOX"), anyString(), any(JsonNode.class)))
        .thenReturn(Map.of("jobId", "job"));
    assertThatThrownBy(() -> inbox.workerFile(owner, "grant", "claim", sample.id))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    verifyNoInteractions(tasks);
    inbox.act(owner, sample.id, "factory", "테스트학교", "2학년", 2026, "수학");
    var args = org.mockito.ArgumentCaptor.forClass(JsonNode.class);
    verify(tasks).request(eq(owner.forCodiAcademy(12)), eq("INBOX"), eq("코디 자료함"), args.capture());
    assertThat(args.getValue().path("scopeRef").asText()).contains(sample.id);
    assertThat(args.getValue().toString()).doesNotContain(sample.note);
    assertThat(sample.jobId).isEqualTo("job");
    assertThat(sample.state).isEqualTo("USED");
    assertThatThrownBy(() -> inbox.act(owner, sample.id, "factory", "테스트학교", "2학년", 2026, "수학"))
        .hasMessageContaining("409");
  }

  @Test
  void givenPendingImage_whenApprovedForGrading_thenAvailableOnlyInOwnGradingComposer()
      throws Exception {
    assertThatThrownBy(() -> inbox.gradingFile(owner, sample.id))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    inbox.act(owner, sample.id, "grade", "", "", 0, "");
    when(storage.readSingleLimited(eq(sample.storageKey), eq("UNKNOWN"), anyLong()))
        .thenReturn(new byte[] {1});
    assertThat(inbox.gradingFile(owner, sample.id).bytes()).containsExactly(1);
    when(access.requireAcademy(owner)).thenReturn(24L);
    assertThatThrownBy(() -> inbox.gradingFile(owner, sample.id))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    verifyNoInteractions(tasks);
  }

  @Test
  void givenDiscardedFile_whenStorageDeletionFails_thenRetainKeyForNextCleanup() {
    inbox.act(owner, sample.id, "discard", "", "", 0, "");
    var cutoff = org.mockito.ArgumentCaptor.forClass(Instant.class);
    when(items.findTop100ByDiscardedAtBeforeAndStorageKeyIsNotNullOrderByDiscardedAt(any()))
        .thenReturn(List.of(sample));
    when(storage.deleteReported("storage-key", "UNKNOWN")).thenReturn(false, true);
    inbox.purge();
    assertThat(sample.storageKey).isEqualTo("storage-key");
    verify(items)
        .findTop100ByDiscardedAtBeforeAndStorageKeyIsNotNullOrderByDiscardedAt(cutoff.capture());
    assertThat(cutoff.getValue())
        .isBetween(
            sample.discardedAt.minusSeconds(30L * 86400 + 1),
            sample.discardedAt.minusSeconds(30L * 86400 - 1));
    inbox.purge();
    assertThat(sample.storageKey).isNull();
  }
}
