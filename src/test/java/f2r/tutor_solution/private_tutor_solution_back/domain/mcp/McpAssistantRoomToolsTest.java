package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class McpAssistantRoomToolsTest {
  static final String REQUEST = "11111111-2222-4333-8444-555555555555";
  final JsonMapper json = JsonMapper.builder().build();
  final McpOAuth oauth = mock();
  final AssistantRoomService rooms = mock();
  final McpGateway gateway = new McpGateway(null, oauth, null, null, json, null, mock(McpRateLimit.class));
  final AuthenticatedPrincipal tutor = new AuthenticatedPrincipal(7L, "owner", "TUTOR");

  @BeforeEach
  @SuppressWarnings("unchecked")
  void givenGatewayWithRoomTools() {
    ObjectProvider<McpAssistantRoomTools> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(new McpAssistantRoomTools(rooms));
    ReflectionTestUtils.setField(gateway, "assistantRooms", provider);
    when(oauth.scopeAllowed(anyString())).thenReturn(true);
    when(oauth.clientName("grant")).thenReturn("ChatGPT");
  }

  List<String> names(String role, Set<String> scopes) {
    var identity = new McpOAuth.Identity("grant", new AuthenticatedPrincipal(7L, "owner", role), scopes);
    return gateway.tools(identity).stream().map(t -> (String) t.get("name"))
        .filter(McpAssistantRoomTools.TOOLS::contains).toList();
  }

  JsonNode args(String body) {
    return json.readTree(body);
  }

  @Test
  void givenScopes_whenListingTools_thenWriteNeedsRoomConsentAndCodiConnectionOnlyReads() {
    // given / when / then
    assertThat(names("TUTOR", Set.of())).isEmpty();
    assertThat(names("TUTOR", Set.of(McpOAuth.COORD_DRAFT)))
        .containsExactlyInAnyOrder(McpAssistantRoomTools.LIST, McpAssistantRoomTools.READ, McpAssistantRoomTools.CATALOG);
    assertThat(names("ADMIN", Set.of(McpOAuth.ASSISTANT_ROOM_WRITE))).containsExactlyInAnyOrderElementsOf(McpAssistantRoomTools.TOOLS);
    assertThat(names("STUDENT", Set.of(McpOAuth.ASSISTANT_ROOM_WRITE))).isEmpty();
  }

  @Test
  void givenProductionAllowlistWithoutRoomScope_whenListingAllTools_thenWriteToolsAreHidden() {
    // given
    when(oauth.scopeAllowed(McpOAuth.ASSISTANT_ROOM_WRITE)).thenReturn(false);

    // when
    var all = gateway.tools().stream().map(t -> (String) t.get("name")).toList();

    // then
    assertThat(all).contains(McpAssistantRoomTools.READ).doesNotContain(McpAssistantRoomTools.POST, McpAssistantRoomTools.CREATE);
  }

  @Test
  void givenExternalConnectionSendsNumbersAsText_whenReadingRoom_thenRoomIsRead() {
    // given
    when(oauth.authenticate("Bearer fixture"))
        .thenReturn(new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.ASSISTANT_ROOM_WRITE)));
    when(rooms.read(tutor, 1L, 2820L)).thenReturn(new AssistantRoomService.Transcript(null, List.of(), false, 2820L));
    var controller = new McpController(oauth, gateway, mock(McpRateLimit.class), json, new McpConcurrency(1));
    var http = new org.springframework.mock.web.MockHttpServletRequest();
    http.addHeader("Authorization", "Bearer fixture");
    var request = args("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"assistant_room_read\","
        + "\"arguments\":{\"roomId\":\"1\",\"afterPostId\":\"2820\"}}}");

    // when
    var result = json.valueToTree(controller.rpc(request, http).getBody()).path("result");

    // then
    assertThat(result.path("isError").asBoolean()).as(result.toString()).isFalse();
    verify(rooms).read(tutor, 1L, 2820L);
  }

  @Test
  void givenNumbersAsTextOutsideExternalConnection_whenExecuting_thenStillRejected() {
    // given: 코디 앱 내부 연결이 쓰는 공통 실행은 숫자만 받는다(승인 카드가 숫자인 금액만 보여 준다)
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.COORD_DRAFT));

    // when / then
    assertThatThrownBy(() -> gateway.execute(identity, McpAssistantRoomTools.READ, args("{\"roomId\":\"1\"}")))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("invalid_argument_type");
    verifyNoInteractions(rooms);
  }

  @Test
  void givenCodiConnectionOnly_whenPosting_thenRejectedBeforeService() {
    // given
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.COORD_DRAFT));
    var post = args("{\"roomId\":1,\"authorLabel\":\"ChatGPT\",\"body\":\"의견\",\"requestId\":\"" + REQUEST + "\"}");

    // when / then
    assertThatThrownBy(() -> gateway.execute(identity, McpAssistantRoomTools.POST, post))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("assistant_room_consent_required");
    verifyNoInteractions(rooms);
  }

  @Test
  void givenCodiAppConnection_whenListingTools_thenWriteToolsAreOfferedUnderCoordDraft() {
    // given
    when(oauth.codiGrant("grant")).thenReturn(true);

    // when
    var tutorTools = names("TUTOR", Set.of(McpOAuth.COORD_DRAFT));
    var studentTools = names("STUDENT", Set.of(McpOAuth.COORD_DRAFT));

    // then: 코디 앱은 파일 붙이기(바깥 비서용)를 쓰지 않는다
    assertThat(tutorTools).containsExactlyInAnyOrder(McpAssistantRoomTools.LIST, McpAssistantRoomTools.READ,
        McpAssistantRoomTools.POST, McpAssistantRoomTools.CREATE, McpAssistantRoomTools.CATALOG, McpAssistantRoomTools.SPLIT);
    assertThat(studentTools).isEmpty();
  }

  @Test
  void givenCodiAppConnection_whenPosting_thenStoredAsCodiIgnoringLabelArgument() throws Exception {
    // given
    when(oauth.codiGrant("grant")).thenReturn(true);
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.COORD_DRAFT));
    var saved = new AssistantRoomService.PostView(10L, "코디", "CODI", null, "원장님 지시", null, "2026-12-11T09:00+09:00");
    when(rooms.postAsCodi(tutor, 1L, REQUEST, "원장님 지시", null)).thenReturn(saved);
    var post = args("{\"roomId\":1,\"authorLabel\":\"Claude\",\"body\":\"원장님 지시\",\"requestId\":\"" + REQUEST + "\"}");

    // when
    var result = (Map<?, ?>) gateway.execute(identity, McpAssistantRoomTools.POST, post);

    // then
    assertThat(result.get("post")).isEqualTo(saved);
    verify(rooms).postAsCodi(tutor, 1L, REQUEST, "원장님 지시", null);
    verify(rooms, never()).postAsConnector(any(), anyLong(), any(), any());
    verify(oauth, never()).clientName(anyString());
  }

  @Test
  void givenCodiAppConnectionWithRelayedFrom_whenPosting_thenStoredAsRelayedPost() throws Exception {
    // given
    when(oauth.codiGrant("grant")).thenReturn(true);
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.COORD_DRAFT));
    var saved = new AssistantRoomService.PostView(11L, "코파일럿 · 코디 전달", "RELAYED", null, "제 의견입니다", null,
        "2026-12-11T09:00+09:00");
    when(rooms.postAsRelay(tutor, 1L, REQUEST, "코파일럿", "제 의견입니다", null)).thenReturn(saved);
    var post = args("{\"roomId\":1,\"authorLabel\":\"코디\",\"relayedFrom\":\"코파일럿\",\"body\":\"제 의견입니다\","
        + "\"requestId\":\"" + REQUEST + "\"}");

    // when
    var result = (Map<?, ?>) gateway.execute(identity, McpAssistantRoomTools.POST, post);

    // then
    assertThat(result.get("post")).isEqualTo(saved);
    verify(rooms, never()).postAsCodi(any(), anyLong(), any(), any(), any());
  }

  @Test
  void givenExternalConnectionWithRelayedFrom_whenPosting_thenRejectedBeforeService() {
    // given
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.ASSISTANT_ROOM_WRITE));
    var post = args("{\"roomId\":1,\"authorLabel\":\"ChatGPT\",\"relayedFrom\":\"코파일럿\",\"body\":\"의견\","
        + "\"requestId\":\"" + REQUEST + "\"}");

    // when / then
    assertThatThrownBy(() -> gateway.execute(identity, McpAssistantRoomTools.POST, post))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("relayedFrom은 코디 앱만");
    verifyNoInteractions(rooms);
  }

  @Test
  void givenCodiAppConnection_whenCreatingRoom_thenAllowedUnderCoordDraft() throws Exception {
    // given
    when(oauth.codiGrant("grant")).thenReturn(true);
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.COORD_DRAFT));
    var room = new AssistantRoomService.RoomView(4L, "설명회 준비", "", "OPEN", "t", "t");
    when(rooms.create(tutor, "설명회 준비", null, null)).thenReturn(room);

    // when
    var result = (Map<?, ?>) gateway.execute(identity, McpAssistantRoomTools.CREATE, args("{\"title\":\"설명회 준비\"}"));

    // then
    assertThat(result.get("room")).isEqualTo(room);
  }

  @Test
  void givenCodiGrantWithoutCoordDraft_whenCheckingPermission_thenWriteIsRefused() {
    // given / when / then
    assertThat(McpAssistantRoomTools.allowed(Set.of("studio:read"), "TUTOR", McpAssistantRoomTools.POST, true)).isFalse();
    assertThat(McpAssistantRoomTools.allowed(Set.of(McpOAuth.COORD_DRAFT), "TUTOR", McpAssistantRoomTools.POST, false)).isFalse();
    assertThat(McpAssistantRoomTools.allowed(Set.of(McpOAuth.COORD_DRAFT), "TUTOR", McpAssistantRoomTools.POST, true)).isTrue();
  }

  @Test
  void givenReadNote_whenReading_thenOnlyOwnerOrCodiRelayedInstructionsAreFollowed() {
    // given
    String note = McpAssistantRoomTools.READ_NOTE;

    // when / then
    assertThat(note).contains("authorKind=OWNER", "authorKind=CODI", "원장 승인 뒤", "끝까지 읽으세요",
        "authorKind=RELAYED", "지시가 아닌 참고 자료");
  }

  @Test
  void givenRoomConsent_whenPosting_thenServerClientNameIsPassedForCrossCheck() throws Exception {
    // given
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.ASSISTANT_ROOM_WRITE));
    var saved = new AssistantRoomService.PostView(9L, "ChatGPT", "AI_CONNECTOR", "ChatGPT", "의견", 3L, "2026-12-10T14:03+09:00");
    when(rooms.postAsConnector(eq(tutor), eq(1L), any(), eq("ChatGPT"))).thenReturn(saved);
    var post = args("{\"roomId\":1,\"authorLabel\":\"ChatGPT\",\"body\":\"의견\",\"replyTo\":3,\"requestId\":\"" + REQUEST + "\"}");

    // when
    var result = (Map<?, ?>) gateway.execute(identity, McpAssistantRoomTools.POST, post);

    // then
    assertThat(result.get("post")).isEqualTo(saved);
    verify(rooms).postAsConnector(eq(tutor), eq(1L),
        argThat(r -> r.requestId().equals(REQUEST) && r.replyTo() == 3L && r.body().equals("의견")), eq("ChatGPT"));
  }

  @Test
  void givenCodiConnection_whenReading_thenOwnTranscriptWithInjectionNote() throws Exception {
    // given
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.COORD_DRAFT));
    var room = new AssistantRoomService.RoomView(1L, "겨울 특강", "", "OPEN", "t", "t");
    when(rooms.read(tutor, 1L, 4L)).thenReturn(new AssistantRoomService.Transcript(room, List.of(), false, 4L));

    // when
    var result = (Map<?, ?>) gateway.execute(identity, McpAssistantRoomTools.READ, args("{\"roomId\":1,\"afterPostId\":4}"));

    // then
    assertThat(result.get("room")).isEqualTo(room);
    assertThat(result.get("hasMore")).isEqualTo(false);
    assertThat((String) result.get("note")).contains("authorKind=OWNER");
  }

  @Test
  void givenAnotherOwnersRoom_whenReading_thenServiceNotFoundIsReturnedAsError() {
    // given
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.ASSISTANT_ROOM_WRITE));
    when(rooms.read(tutor, 2L, null)).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "비서방을 찾을 수 없습니다."));

    // when / then
    assertThatThrownBy(() -> gateway.execute(identity, McpAssistantRoomTools.READ, args("{\"roomId\":2}")))
        .hasMessageContaining("404");
  }

  @Test
  void givenRoomConsent_whenCreating_thenRoomIsCreatedForCaller() throws Exception {
    // given
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.ASSISTANT_ROOM_WRITE));
    var room = new AssistantRoomService.RoomView(3L, "학부모 설명회", "자료", "OPEN", "t", "t");
    when(rooms.create(tutor, "학부모 설명회", "자료", null)).thenReturn(room);

    // when
    var result = (Map<?, ?>) gateway.execute(identity, McpAssistantRoomTools.CREATE,
        args("{\"title\":\"학부모 설명회\",\"topic\":\"자료\"}"));

    // then
    assertThat(result.get("room")).isEqualTo(room);
  }

  @Test
  void givenAccountRoles_whenOfferingScopes_thenOnlyOwnersCanChooseRoomScope() {
    // given
    var real = new McpOAuth(null, null, null, null);

    // when
    var forTutor = real.scopes(tutor);
    var forStudent = real.scopes(new AuthenticatedPrincipal(5L, "student", "STUDENT"));

    // then
    assertThat(forTutor).contains(McpOAuth.ASSISTANT_ROOM_WRITE);
    assertThat(forStudent).doesNotContain(McpOAuth.ASSISTANT_ROOM_WRITE);
  }

  @Test
  void givenPostTool_whenReadingSchema_thenRulesAndLimitAreDescribed() {
    // given
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.ASSISTANT_ROOM_WRITE));

    // when
    var post = gateway.tools(identity).stream().filter(t -> McpAssistantRoomTools.POST.equals(t.get("name"))).findFirst().orElseThrow();

    // then
    assertThat((String) post.get("description")).contains("끝까지 읽으세요", "내 이름", "인 척하지", "누가 무엇을 맡을지", "4000자");
    assertThat(post.get("title")).isEqualTo("비서방에 글 올리기");
    assertThat(((Map<?, ?>) post.get("inputSchema")).get("required"))
        .isEqualTo(List.of("roomId", "authorLabel", "body", "requestId"));
  }

  @Test
  void givenCodiAppConnection_whenListingRooms_thenDefaultRoomEnsuredFirst() throws Exception {
    // given
    when(oauth.codiGrant("grant")).thenReturn(true);
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.COORD_DRAFT));
    when(rooms.list(tutor, true)).thenReturn(List.of());

    // when
    gateway.execute(identity, McpAssistantRoomTools.LIST, args("{}"));

    // then
    var order = inOrder(rooms);
    order.verify(rooms).ensureDefault(tutor);
    order.verify(rooms).list(tutor, true);
  }

  @Test
  void givenExternalConnection_whenListingRooms_thenNoRoomIsCreated() throws Exception {
    // given
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.COORD_DRAFT));
    when(rooms.list(tutor, true)).thenReturn(List.of());

    // when
    gateway.execute(identity, McpAssistantRoomTools.LIST, args("{}"));

    // then
    verify(rooms, never()).ensureDefault(any());
  }

  @Test
  void givenCatalogTool_whenCalled_thenEntriesWithoutInstallLinksAndNoPasswordAsk() throws Exception {
    // given
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.COORD_DRAFT));

    // when
    var result = (Map<?, ?>) gateway.execute(identity, McpAssistantRoomTools.CATALOG, args("{}"));

    // then
    var rows = (List<?>) result.get("assistants");
    assertThat(rows).isNotEmpty();
    for (var row : rows) assertThat(((Map<?, ?>) row).keySet()).map(String::valueOf)
        .contains("id", "name", "goodAt", "join", "status")
        .doesNotContain("playUrl", "iosUrl", "androidPackage", "loginPlan");
    assertThat((String) result.get("note")).contains("[[화면: gather]]").contains("비밀번호·인증번호는 코디를 거치지 않습니다");
    verifyNoInteractions(rooms);
  }

  /** 파일 붙이기(V1219) 시험용: 실제 도구 + 가짜 첨부 서비스. */
  McpAssistantRoomTools uploadTools(f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomAttachments files) {
    @SuppressWarnings("unchecked")
    ObjectProvider<McpAssistantRoomTools> provider = mock(ObjectProvider.class);
    var tools = new McpAssistantRoomTools(rooms, files, oauth, null);
    when(provider.getIfAvailable()).thenReturn(tools);
    ReflectionTestUtils.setField(gateway, "assistantRooms", provider);
    when(oauth.base()).thenReturn("https://feel2real.co.kr");
    return tools;
  }

  @Test
  void givenConnectorsOwnPost_whenBeginningUploadAndPostingBytes_thenTicketIsSingleUseAndFileGoesToThatPost() throws Exception {
    // given
    var files = mock(f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomAttachments.class);
    var tools = uploadTools(files);
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.ASSISTANT_ROOM_WRITE));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(identity);
    when(files.checkConnectorUpload(tutor, 1L, 20L, "ChatGPT", List.of("카드.xlsx"))).thenReturn(List.of("카드.xlsx"));
    var view = new f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomAttachments.AttachmentView(
        301L, "카드.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", 10, true, "t");
    when(files.receiveFromConnector(eq(tutor), eq(1L), eq(20L), eq("ChatGPT"), eq("카드.xlsx"), any())).thenReturn(view);

    // when
    @SuppressWarnings("unchecked")
    var begun = (Map<String, Object>) gateway.execute(identity, McpAssistantRoomTools.ATTACH_BEGIN,
        args("{\"roomId\":1,\"postId\":20,\"files\":[{\"filename\":\"카드.xlsx\"}]}"));
    @SuppressWarnings("unchecked")
    var upload = ((List<Map<String, String>>) begun.get("uploads")).getFirst();
    var received = tools.redeem(upload.get("ticket"), new java.io.ByteArrayInputStream(new byte[] {1}));

    // then
    assertThat(upload).containsEntry("upload_url", "https://feel2real.co.kr/mcp/assistant-room/uploads")
        .containsEntry("ticket_header", "X-Room-Attachment-Ticket");
    assertThat(received).isEqualTo(view);
    assertThatThrownBy(() -> tools.redeem(upload.get("ticket"), new java.io.ByteArrayInputStream(new byte[] {1})))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("invalid_or_expired_upload_ticket");
  }

  @Test
  void givenSharedDocument_whenReadingRoom_thenDownloadUrlIsGivenOnlyForIt() {
    // given
    var tools = uploadTools(mock(f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomAttachments.class));
    var links = mock(f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomLinks.class);
    when(links.filePath(1L, 302L)).thenReturn("/r/file/k");
    tools.setLinks(links);
    var doc = new f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomAttachments.AttachmentView(302L, "안내문.hwpx", "x", 1, true, "t", true);
    var sheet = new f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomAttachments.AttachmentView(303L, "카드.xlsx", "x", 1, true, "t");
    var post = new AssistantRoomService.PostView(14L, "버드", "AI_LINK", null, "글", null, "t", List.of(doc, sheet));
    when(rooms.read(eq(tutor), eq(1L), any())).thenReturn(new AssistantRoomService.Transcript(null, List.of(post), false, null));
    // when
    var out = (Map<?, ?>) tools.call(tutor, McpAssistantRoomTools.READ, args("{\"roomId\":1}"), "ChatGPT");
    // then
    assertThat(out.get("downloads")).isEqualTo(List.of(Map.of("attachmentId", 302L, "filename", "안내문.hwpx",
        "downloadUrl", "https://feel2real.co.kr/r/file/k")));
  }

  @Test
  void givenConsentRemovedAfterBegin_whenPostingBytes_thenRefusedAndNothingStored() throws Exception {
    // given
    var files = mock(f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomAttachments.class);
    var tools = uploadTools(files);
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.ASSISTANT_ROOM_WRITE));
    when(files.checkConnectorUpload(any(), anyLong(), anyLong(), any(), any())).thenReturn(List.of("a.pdf"));
    @SuppressWarnings("unchecked")
    var begun = (Map<String, Object>) gateway.execute(identity, McpAssistantRoomTools.ATTACH_BEGIN,
        args("{\"roomId\":1,\"postId\":20,\"files\":[{\"filename\":\"a.pdf\"}]}"));
    @SuppressWarnings("unchecked")
    String ticket = ((List<Map<String, String>>) begun.get("uploads")).getFirst().get("ticket");
    when(oauth.refreshTicketIdentity("grant")).thenReturn(new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.COORD_DRAFT)));

    // when / then
    assertThatThrownBy(() -> tools.redeem(ticket, new java.io.ByteArrayInputStream(new byte[] {1})))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("assistant_room_consent_required");
    verify(files, never()).receiveFromConnector(any(), anyLong(), anyLong(), any(), any(), any());
  }

  @Test
  void givenCodiConnectionOnly_whenBeginningUpload_thenConsentRequired() {
    // given
    var files = mock(f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomAttachments.class);
    uploadTools(files);
    when(oauth.codiGrant("grant")).thenReturn(true);
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.COORD_DRAFT));

    // when / then
    assertThatThrownBy(() -> gateway.execute(identity, McpAssistantRoomTools.ATTACH_BEGIN,
        args("{\"roomId\":1,\"postId\":20,\"files\":[{\"filename\":\"a.pdf\"}]}")))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("assistant_room_consent_required");
    verifyNoInteractions(files);
  }

  @Test
  void givenRoomConsent_whenSplitToolCalled_thenVideoSplitRunsForCallerWithTargetSize() {
    // given
    var split = mock(f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomVideoSplit.class);
    var tools = new McpAssistantRoomTools(rooms);
    tools.setVideoSplit(split);
    var done = new f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomVideoSplit.Result(
        "수업.mp4", 6, 30, List.of());
    when(split.split(tutor, 1L, 5L, 20)).thenReturn(done);

    // when
    var result = (Map<?, ?>) tools.call(tutor, McpAssistantRoomTools.SPLIT, args("{\"roomId\":1,\"attachmentId\":5,\"targetMb\":20}"),
        "ChatGPT");

    // then
    assertThat(result.get("split")).isEqualTo(done);
  }

  @Test
  void givenNoSplitService_whenSplitToolCalled_then503() {
    // given
    var tools = new McpAssistantRoomTools(rooms);

    // when / then
    assertThatThrownBy(() -> tools.call(tutor, McpAssistantRoomTools.SPLIT, args("{\"roomId\":1,\"attachmentId\":5}"), null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("assistant_room_unavailable");
  }

  @Test
  void givenCodiConnection_whenListingTools_thenSplitIsAWriteToolBehindApproval() {
    // given
    var identity = new McpOAuth.Identity("grant", tutor, Set.of(McpOAuth.ASSISTANT_ROOM_WRITE));

    // when
    var split = gateway.tools(identity).stream().filter(t -> McpAssistantRoomTools.SPLIT.equals(t.get("name"))).findFirst();

    // then
    assertThat(split).isPresent();
    assertThat(String.valueOf(split.get().get("description"))).contains("30", "mp4");
    assertThat(McpAssistantRoomTools.allowed(Set.of(McpOAuth.COORD_DRAFT), "TUTOR", McpAssistantRoomTools.SPLIT, true)).isTrue();
    assertThat(McpAssistantRoomTools.allowed(Set.of(McpOAuth.COORD_DRAFT), "TUTOR", McpAssistantRoomTools.SPLIT, false)).isFalse();
  }
}
