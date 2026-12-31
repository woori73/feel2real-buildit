package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AssistantRoomPhoneLinksTest {
  static final String CALC = "com.sec.android.app.popupcalculator";
  final AssistantRoomService rooms = mock();
  final AssistantRoomRepository roomRepo = mock();
  final AssistantRoomLinkRepository linksRepo = mock();
  final PhoneTaskRunner phone = mock();
  final AssistantRoomLinks forms = new AssistantRoomLinks(rooms, roomRepo, linksRepo, mock(), new byte[32]);
  final AssistantRoomPhoneLinks links = new AssistantRoomPhoneLinks(rooms, roomRepo, linksRepo, forms, phone);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final AtomicReference<AssistantRoomLink> stored = new AtomicReference<>();
  LocalDateTime now = LocalDateTime.of(2026, 12, 21, 12, 0);
  AssistantRoom room;

  @BeforeEach
  void givenOwnerRoomAndTokenStorage() {
    room = AssistantRoomServiceTest.withId(AssistantRoom.open(7L, "비서방", "", null, now), 1L);
    when(rooms.room(owner, 1L)).thenReturn(room);
    when(rooms.now()).thenAnswer(inv -> now);
    when(roomRepo.findById(1L)).thenReturn(Optional.of(room));
    when(linksRepo.save(any())).thenAnswer(inv -> {
      AssistantRoomLink row = inv.getArgument(0);
      if (row.getId() == null) AssistantRoomServiceTest.withId(row, 42L);
      stored.set(row);
      return row;
    });
    when(linksRepo.findByTokenHash(any())).thenAnswer(inv -> byHash(inv.getArgument(0)));
    when(linksRepo.lockByTokenHash(any())).thenAnswer(inv -> byHash(inv.getArgument(0)));
    when(linksRepo.findById(42L)).thenAnswer(inv -> Optional.ofNullable(stored.get()));
    when(linksRepo.lockById(42L)).thenAnswer(inv -> Optional.ofNullable(stored.get()));
  }

  Optional<AssistantRoomLink> byHash(String hash) {
    return Optional.ofNullable(stored.get()).filter(row -> row.getTokenHash().equals(hash));
  }

  String ticket() {
    return links.issue(owner, 1L, "bird", List.of(CALC)).path().substring("/r/phone/setup/".length());
  }

  @Test
  void givenOwnerApproval_whenBound_thenTicketCannotBeReusedAndBrowserWorksAfterDays() {
    String ticket = ticket();
    var setup = links.setup(ticket);
    var bound = links.bind(ticket, setup.form().requestId(), setup.form().nonce());
    assertThat(stored.get().getTokenHash()).isNotEqualTo(AssistantRoomLinks.hash(ticket))
        .isEqualTo(AssistantRoomLinks.hash(bound.cookie()));
    assertThatThrownBy(() -> links.bind(ticket, setup.form().requestId(), setup.form().nonce()))
        .isInstanceOf(ResponseStatusException.class);
    now = now.plusDays(60);
    assertThat(links.view(bound.linkId(), bound.cookie()).apps()).containsOnlyKeys(CALC);
    assertThatThrownBy(() -> links.view(bound.linkId(), ticket)).isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(phone);
  }

  @Test
  void givenGrantedBrowser_whenExpiredRevokedOrRoomClosed_thenCannotControl() {
    String ticket = ticket();
    var setup = links.setup(ticket);
    now = now.plusMinutes(11);
    assertThatThrownBy(() -> links.bind(ticket, setup.form().requestId(), setup.form().nonce()))
        .isInstanceOf(ResponseStatusException.class);
    String fresh = ticket();
    var form = links.setup(fresh).form();
    var bound = links.bind(fresh, form.requestId(), form.nonce());
    var page = links.view(bound.linkId(), bound.cookie());
    room.close(now);
    assertThatThrownBy(() -> links.step(bound.linkId(), bound.cookie(), page.form().requestId(),
        page.form().nonce(), "screen", null, null, "")).isInstanceOf(ResponseStatusException.class);
    // A separately revoked row is also denied.
    stored.get().revoke(now);
    assertThatThrownBy(() -> links.view(bound.linkId(), bound.cookie())).isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(phone);
  }

  @Test
  void givenBrowserScope_whenInvalidAppOrForm_thenRejectAndWhenValidRead_thenForwardOnlyScopedStep() {
    assertThatThrownBy(() -> links.issue(owner, 1L, "pickle", List.of("com.kakao.talk")))
        .isInstanceOf(ResponseStatusException.class);
    String ticket = ticket();
    var form = links.setup(ticket).form();
    var bound = links.bind(ticket, form.requestId(), form.nonce());
    var page = links.view(bound.linkId(), bound.cookie());
    var id = page.form().requestId();
    var nonce = page.form().nonce();
    assertThatThrownBy(() -> links.step(bound.linkId(), bound.cookie(), id, "forged", "screen", null, null, ""))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> links.step(bound.linkId(), bound.cookie(), id, nonce, "open_app",
        "11111111-1111-4111-8111-111111111111", null, "com.kakao.talk"))
        .isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(phone);
    var result = new PhoneTaskRunner.DirectStep(new PhoneTaskRunner.ScreenRead(PhoneTaskRunner.Status.DONE,
        "", false, "계산기", CALC, "", List.of("2"), null), "READY", id, List.of());
    when(phone.scopedDirectStep(7L, "web-phone:42", null, null, "screen", "", Set.of(CALC))).thenReturn(result);
    assertThat(links.step(bound.linkId(), bound.cookie(), id, nonce, "screen", null, null, "").step()
        .screen().lines()).containsExactly("2");
    verify(phone).scopedDirectStep(7L, "web-phone:42", null, null, "screen", "", Set.of(CALC));
    verifyNoMoreInteractions(phone);
  }
}
