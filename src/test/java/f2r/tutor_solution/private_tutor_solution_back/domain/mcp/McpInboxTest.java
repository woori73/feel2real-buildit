package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService;
import java.io.*;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class McpInboxTest {
  final InboxService store = mock();
  final McpOAuth oauth = mock();
  final McpFileFetcher fetch = mock();
  final McpInbox tools = new McpInbox(store, oauth, fetch, mock());
  final AuthenticatedPrincipal actor = new AuthenticatedPrincipal(46L, "test", "STUDENT");
  final McpOAuth.Identity grant = new McpOAuth.Identity("grant", actor, Set.of("inbox:write"));
  final tools.jackson.databind.node.ObjectNode args =
      JsonMapper.builder().build().createObjectNode().put("kind", "SCOPE").put("title", "시험 범위");

  @Test
  void givenNoConsent_whenListingOrSending_thenDeniedBeforeStorage() {
    var denied = new McpOAuth.Identity("grant", actor, Set.of());
    for (var name : Set.of(McpInbox.BEGIN, McpInbox.LIST))
      assertThatThrownBy(() -> tools.call(name, denied, args)).hasMessageContaining("403");
    verifyNoInteractions(store, fetch);
  }

  @Test
  void givenOwnStudentScope_whenIssuingAndRedeeming_thenSingleUseAndRecheckGrant()
      throws Exception {
    when(store.owner(actor)).thenReturn(new InboxService.Owner(46, null));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(grant);
    when(oauth.clientName("grant")).thenReturn("연습 AI");
    args.putArray("files").addObject().put("filename", "sample.pdf");
    var json = JsonMapper.builder().build().valueToTree(tools.call(McpInbox.BEGIN, grant, args));
    String ticket = json.path("uploads").get(0).path("ticket").asText();
    verify(store, never())
        .receive(any(), anyString(), anyString(), anyString(), anyString(), anyString(), any());
    tools.redeem(ticket, InputStream.nullInputStream());
    verify(oauth).refreshTicketIdentity("grant");
    verify(store)
        .receive(
            eq(new InboxService.Owner(46, null)),
            eq("SCOPE"),
            eq("시험 범위"),
            eq(""),
            eq("연습 AI"),
            eq("sample.pdf"),
            any());
    assertThatThrownBy(() -> tools.redeem(ticket, InputStream.nullInputStream()))
        .hasMessageContaining("401");
  }

  @Test
  void givenChatGptFile_whenSending_thenReuseFileFetcher() throws Exception {
    when(store.owner(actor)).thenReturn(new InboxService.Owner(46, null));
    when(fetch.fetch("https://example.test/file"))
        .thenReturn(new McpFileFetcher.Fetched(InputStream.nullInputStream(), "application/pdf"));
    args.putObject("file")
        .put("mime_type", "application/pdf")
        .put("download_url", "https://example.test/file");
    tools.call(McpInbox.BEGIN, grant, args);
    verify(fetch).fetch("https://example.test/file");
  }
}
