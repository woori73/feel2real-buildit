package f2r.tutor_solution.private_tutor_solution_back.domain.codidevice;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.time.Instant;
import java.time.InstantSource;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CodiDevicesTest {
  final CodiAcademyDeviceRepository repo = mock(CodiAcademyDeviceRepository.class);
  final CodiAppAccess access = mock(CodiAppAccess.class);
  final AssistantRoomService rooms = mock(AssistantRoomService.class);
  final InboxService inbox = mock(InboxService.class);
  final JsonMapper json = JsonMapper.builder().build();
  Instant now = Instant.parse("2026-12-11T01:00:00Z");
  final InstantSource clock = () -> now;
  final CodiDevices devices = new CodiDevices(repo, access, rooms, inbox, json, clock);
  final AuthenticatedPrincipal ownerA = new AuthenticatedPrincipal(46L, "demo-a", "TUTOR");
  final AuthenticatedPrincipal ownerB = new AuthenticatedPrincipal(47L, "demo-b", "TUTOR");
  final Map<String, CodiAcademyDevice> store = new LinkedHashMap<>();

  @BeforeEach
  void fakeStore() {
    when(access.requireAcademy(ownerA)).thenReturn(12L);
    when(access.requireAcademy(ownerB)).thenReturn(13L);
    when(repo.save(any())).thenAnswer(i -> {
      CodiAcademyDevice d = i.getArgument(0);
      store.put(d.id, d);
      return d;
    });
    doAnswer(i -> store.remove(((CodiAcademyDevice) i.getArgument(0)).id)).when(repo).delete(any());
    when(repo.findById(anyString())).thenAnswer(i -> Optional.ofNullable(store.get(i.<String>getArgument(0))));
    when(repo.findByIdAndAcademyId(anyString(), anyLong())).thenAnswer(i -> Optional.ofNullable(store.get(i.<String>getArgument(0)))
        .filter(d -> d.academyId == i.<Long>getArgument(1)));
    when(repo.findByAcademyIdOrderByNameAscIdAsc(anyLong())).thenAnswer(i -> store.values().stream()
        .filter(d -> d.academyId == i.<Long>getArgument(0)).toList());
    when(repo.countByAcademyId(anyLong())).thenAnswer(i -> store.values().stream()
        .filter(d -> d.academyId == i.<Long>getArgument(0)).count());
  }

  private JsonNode args(String text) {
    return json.readTree(text);
  }

  private String saved(AuthenticatedPrincipal owner, String fields) {
    var draft = devices.prepare(owner, args("{\"action\":\"CREATE\",\"fields\":" + fields + "}"));
    devices.apply(owner, draft.args());
    return draft.args().get("deviceId").asText();
  }

  @Test
  void givenCreateRequest_whenOnlyPrepared_thenNothingIsSavedUntilOwnerApproves() {
    // given
    var request = args("{\"action\":\"CREATE\",\"fields\":{\"name\":\"1층 프린터\",\"kind\":\"프린터\","
        + "\"makerModel\":\"시연전자 P-100\",\"serviceContact\":\"1588-0000 · https://support.example.com\"}}");

    // when
    var draft = devices.prepare(ownerA, request);

    // then
    verify(repo, never()).save(any());
    assertThat(draft.summary()).contains("학원 기기 새로 저장 · 1층 프린터", "A/S 연락처 · 1588-0000");

    // when
    var receipt = devices.apply(ownerA, draft.args());

    // then
    assertThat(receipt.get("message")).isEqualTo("학원 기기에 저장했어요.");
    var row = store.get(draft.args().get("deviceId").asText());
    assertThat(row.academyId).isEqualTo(12L);
    assertThat(row.serviceContact).isEqualTo("1588-0000 · https://support.example.com");
    assertThat(row.troubleshootingNote).isEmpty();
  }

  @Test
  void givenDeviceOfAcademyA_whenAcademyBListsReadsOrEdits_thenItIsInvisible() {
    // given
    String id = saved(ownerA, "{\"name\":\"인터넷 공유기\",\"kind\":\"인터넷\"}");

    // when / then
    assertThat((List<?>) devices.list(ownerB).get("devices")).isEmpty();
    assertThat((List<?>) devices.list(ownerA).get("devices")).hasSize(1);
    assertThatThrownBy(() -> devices.read(ownerB, id)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> devices.prepare(ownerB, args("{\"action\":\"UPDATE\",\"deviceId\":\"" + id
        + "\",\"fields\":{\"usageNote\":\"남의 학원 메모\"}}"))).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> devices.delete(ownerB, id)).isInstanceOf(ResponseStatusException.class);
    assertThat(store).containsKey(id);
  }

  @Test
  void givenAdminPasswordAndPinInInput_whenSaved_thenRowHasNoSecretAndVaultIsSuggested() {
    // given
    var request = args("{\"action\":\"CREATE\",\"fields\":{\"name\":\"공유기\",\"kind\":\"인터넷\","
        + "\"contractNote\":\"관리자 비밀번호 Router!234, 단말기 PIN 4821\","
        + "\"troubleshootingNote\":\"재부팅 후 password: abc12345 로 접속\",\"vaultItemName\":\"공유기 관리자\"}}");

    // when
    var draft = devices.prepare(ownerA, request);
    devices.apply(ownerA, draft.args());

    // then
    assertThat(draft.vaultSuggested()).isTrue();
    assertThat(draft.summary()).contains("코디 금고에 넣을 수 있어요");
    var row = store.get(draft.args().get("deviceId").asText());
    assertThat(row.contractNote + row.troubleshootingNote + draft.args())
        .doesNotContain("Router!234", "4821", "abc12345")
        .contains(CodiDevices.VAULT_MARK);
    assertThat(row.vaultItemName).isEqualTo("공유기 관리자");
  }

  @Test
  void givenPersonalMobileAsServiceContact_whenPrepared_thenRejectedButBusinessNumberIsKept() {
    // given / when / then
    assertThatThrownBy(() -> devices.prepare(ownerA, args("{\"action\":\"CREATE\",\"fields\":{\"name\":\"복합기\","
        + "\"serviceContact\":\"기사님 010-1234-5678\"}}"))).isInstanceOf(IllegalArgumentException.class);
    var ok = devices.prepare(ownerA, args("{\"action\":\"CREATE\",\"fields\":{\"name\":\"복합기\","
        + "\"serviceContact\":\"1577-0000\",\"usageNote\":\"담당 010-1111-2222\"}}"));
    assertThat(ok.args().path("fields").path("serviceContact").asText()).isEqualTo("1577-0000");
    assertThat(ok.args().path("fields").path("usageNote").asText()).doesNotContain("010-1111-2222");
  }

  @Test
  void givenDeviceWithPrivateFields_whenAskingAssistants_thenPostHasOnlyKindModelSymptomAndNeeds() {
    // given
    String id = saved(ownerA, "{\"name\":\"시연원장 노트북\",\"kind\":\"프린터\",\"makerModel\":\"시연전자 P-100\","
        + "\"location\":\"시연동 2층 상담실\",\"contractNote\":\"고객번호 99-8877-66\",\"vaultItemName\":\"프린터 관리자\"}");

    // when
    var draft = devices.prepareAsk(ownerA, args("{\"deviceId\":\"" + id
        + "\",\"symptom\":\"용지 걸림 표시, 담당 010-2222-3333, 비번 qwer1234\",\"needs\":[\"FIX_STEPS\",\"SERVICE_CONTACT\"]}"));
    String body = draft.args().get("body").asText();

    // then
    assertThat(body).contains("프린터", "시연전자 P-100", "용지 걸림", "이 증상의 점검·해결 순서", "공식 A/S 연락처");
    assertThat(body).doesNotContain("시연원장", "시연동", "99-8877-66", "프린터 관리자", "010-2222-3333", "qwer1234");
    verify(rooms, never()).postAsCodi(any(), anyLong(), any(), any(), any());
  }

  @Test
  void givenApprovedAsk_whenApplied_thenCodiPostsToTheDeviceRoom() {
    // given
    String id = saved(ownerA, "{\"name\":\"로봇청소기\",\"kind\":\"로봇청소기\"}");
    var draft = devices.prepareAsk(ownerA, args("{\"deviceId\":\"" + id + "\"}"));
    when(rooms.create(eq(ownerA), eq(CodiDevices.ROOM_TITLE), anyString(), anyString()))
        .thenReturn(new AssistantRoomService.RoomView(7L, CodiDevices.ROOM_TITLE, "", "OPEN", "", ""));
    when(rooms.postAsCodi(ownerA, 7L, "req-1", draft.args().get("body").asText(), null))
        .thenReturn(new AssistantRoomService.PostView(30L, "코디", "CODI", null, "", null, ""));

    // when
    var receipt = devices.applyAsk(ownerA, "req-1", draft.args());

    // then
    assertThat(receipt).containsEntry("roomId", 7L).containsEntry("postId", 30L);
  }

  @Test
  void givenAssistantReply_whenMergedIntoDevice_thenSourceKeepsAssistantNameAndPost() {
    // given
    String id = saved(ownerA, "{\"name\":\"인터넷전화\",\"kind\":\"인터넷전화\"}");
    when(rooms.post(ownerA, 7L, 31L))
        .thenReturn(new AssistantRoomService.PostView(31L, "Claude", "AI_CONNECTOR", "Claude", "답", null, ""));
    now = now.plusSeconds(60);

    // when
    var draft = devices.prepare(ownerA, args("{\"action\":\"UPDATE\",\"deviceId\":\"" + id + "\","
        + "\"fields\":{\"troubleshootingNote\":\"전원 어댑터를 30초 뺐다 꽂기\"},"
        + "\"source\":{\"by\":\"ASSISTANT\",\"roomId\":7,\"postId\":31}}"));
    devices.apply(ownerA, draft.args());

    // then
    assertThat(draft.summary()).contains("출처 · Claude (비서방 글 31)");
    var read = devices.read(ownerA, id);
    var sources = json.valueToTree(read.get("sources"));
    assertThat(sources).anySatisfy(s -> {
      assertThat(s.path("field").asText()).isEqualTo("troubleshootingNote");
      assertThat(s.path("by").asText()).isEqualTo("ASSISTANT");
      assertThat(s.path("label").asText()).isEqualTo("Claude");
      assertThat(s.path("postId").asLong()).isEqualTo(31L);
      assertThat(s.path("at").asText()).isEqualTo("2026-12-11T01:01:00Z");
    });
    assertThat(sources).anySatisfy(s -> assertThat(s.path("label").asText()).isEqualTo("코디"));
  }

  @Test
  void givenDeviceChangedAfterDraft_whenOldDraftApproved_thenConflictAndNoOverwrite() {
    // given
    String id = saved(ownerA, "{\"name\":\"카드단말기\"}");
    var stale = devices.prepare(ownerA, args("{\"action\":\"UPDATE\",\"deviceId\":\"" + id + "\",\"fields\":{\"location\":\"카운터\"}}"));
    now = now.plusSeconds(5);
    devices.apply(ownerA, devices.prepare(ownerA, args("{\"action\":\"UPDATE\",\"deviceId\":\"" + id
        + "\",\"fields\":{\"location\":\"현관\"}}")).args());

    // when / then
    assertThatThrownBy(() -> devices.apply(ownerA, stale.args())).isInstanceOf(ResponseStatusException.class);
    assertThat(store.get(id).location).isEqualTo("현관");
  }

  @Test
  void givenDeleteDraft_whenApproved_thenRowIsRemovedPhysically() {
    // given
    String id = saved(ownerA, "{\"name\":\"데스크톱 1\"}");
    var draft = devices.prepare(ownerA, args("{\"action\":\"DELETE\",\"deviceId\":\"" + id + "\"}"));
    assertThat(store).containsKey(id);

    // when
    devices.apply(ownerA, draft.args());

    // then
    assertThat(store).doesNotContainKey(id);
  }

  @Test
  void givenAttachmentNotInOwnersInbox_whenPrepared_thenRejected() {
    // given
    String foreign = "11111111-2222-3333-4444-555555555555";
    when(inbox.requireOwnedFile(ownerA, foreign))
        .thenThrow(new org.springframework.security.access.AccessDeniedException("x"));

    // when / then
    assertThatThrownBy(() -> devices.prepare(ownerA, args("{\"action\":\"CREATE\",\"fields\":{\"name\":\"프린터\","
        + "\"attachmentIds\":[\"" + foreign + "\"]}}"))).isInstanceOf(
            org.springframework.security.access.AccessDeniedException.class);
  }

  @Test
  void givenPlainKoreanWordsNearPasswordKeyword_whenScrubbed_thenOnlyValuesLookingLikeSecretsAreRemoved() {
    // given / when
    var plain = CodiDevices.scrub("비밀번호 초기화는 뒷면 버튼 5초");
    var secret = CodiDevices.scrub("와이파이 비번: Guest2026");

    // then
    assertThat(plain.vault()).isFalse();
    assertThat(plain.text()).isEqualTo("비밀번호 초기화는 뒷면 버튼 5초");
    assertThat(secret.vault()).isTrue();
    assertThat(secret.text()).doesNotContain("Guest2026");
  }
}
