package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.controller.WemadeRecentNoteController;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.entity.WemadeRecentNote;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.repository.WemadeRecentNoteRepository;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class WemadeRecentNoteServiceTest {
  final WemadeRecentNoteRepository repo = mock(WemadeRecentNoteRepository.class);
  final WemadeRecentNoteService service = new WemadeRecentNoteService(repo);

  @Test
  void givenAssistantNote_whenDraft_thenSavedAsDraftNotPublished() {
    // given
    when(repo.findByContentHash(any())).thenReturn(Optional.empty());
    when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
    // when
    var note = service.draft(7, " 뮤즈 ", "제목", "내용", "https://example.com/a");
    // then
    assertThat(note.getStatus()).isEqualTo(WemadeRecentNote.DRAFT);
    assertThat(note.getAuthorLabel()).isEqualTo("뮤즈");
    assertThat(note.getPublishedAt()).isNull();
  }

  @Test
  void givenSameNoteAgain_whenDraft_thenReturnsExistingWithoutSaving() {
    // given
    var old = WemadeRecentNote.builder().id(3L).status(WemadeRecentNote.PUBLISHED).build();
    when(repo.findByContentHash(any())).thenReturn(Optional.of(old));
    // when
    var note = service.draft(7, "뮤즈", "제목", "내용", null);
    // then
    assertThat(note).isSameAs(old);
    verify(repo, never()).save(any());
  }

  @Test
  void givenBadInput_whenDraft_thenRejected() {
    // given
    String tooLong = "가".repeat(3001);
    // when / then
    assertThatThrownBy(() -> service.draft(7, "뮤즈", "", "내용", null)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> service.draft(7, "뮤즈", "제목", tooLong, null)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> service.draft(7, "뮤즈", "제목", "내용", "javascript:alert(1)")).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenDraft_whenView_thenOnlyAdminSeesIt() {
    // given
    var draft = WemadeRecentNote.builder().id(1L).title("초안").status(WemadeRecentNote.DRAFT).build();
    when(repo.findTop20ByStatusOrderByIdDesc(WemadeRecentNote.DRAFT)).thenReturn(List.of(draft));
    // when / then
    assertThat((List<?>) service.view(false).get("drafts")).isEmpty();
    assertThat((List<?>) service.view(true).get("drafts")).hasSize(1);
  }

  @Test
  void givenMember_whenPublishOrDelete_thenForbiddenAndAdminSucceeds() {
    // given
    var draft = WemadeRecentNote.builder().id(1L).title("초안").status(WemadeRecentNote.DRAFT).build();
    when(repo.findById(1L)).thenReturn(Optional.of(draft));
    var controller = new WemadeRecentNoteController(service);
    var member = new AuthenticatedPrincipal(8L, "m", "STUDENT", null);
    // when / then
    assertThatThrownBy(() -> controller.publish(member, 1)).hasMessageContaining("admin_only");
    assertThatThrownBy(() -> controller.delete(member, 1)).hasMessageContaining("admin_only");
    assertThatThrownBy(() -> controller.list(null)).hasMessageContaining("login_required");
    assertThat(draft.getStatus()).isEqualTo(WemadeRecentNote.DRAFT);
    controller.publish(new AuthenticatedPrincipal(7L, "o", "ADMIN", null), 1);
    assertThat(draft.getStatus()).isEqualTo(WemadeRecentNote.PUBLISHED);
    assertThat(draft.getPublishedAt()).isNotNull();
  }
}
