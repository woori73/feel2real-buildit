package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import org.junit.jupiter.api.Test;

class McpCodiScopesTest {

  @Test
  void givenAllowedScopes_whenPickingCodiScopes_thenKeepOnlyPresetInPresetOrder() {
    // given
    var allowed = List.of("offline_access", "originals:read", "coord:draft", "studio:propose", "catalog:read", "cafe:write");
    // when
    var picked = McpOAuthController.codiScopes(allowed);
    // then
    assertThat(picked).containsExactly("catalog:read", "coord:draft", "offline_access");
  }

  @Test
  void givenRoomWriteAllowed_whenPickingCodiScopes_thenAssistantsCanReadAndWriteRoom() {
    // given (원장 2026-12-15: 비서들이 비서방을 읽고 쓰게)
    var allowed = List.of("offline_access", "coord:draft", McpOAuth.ASSISTANT_ROOM_WRITE);
    // when
    var picked = McpOAuthController.codiScopes(allowed);
    // then
    assertThat(picked).containsExactly("coord:draft", McpOAuth.ASSISTANT_ROOM_WRITE, "offline_access");
    assertThat(McpAssistantRoomTools.allowed(Set.copyOf(picked), "TUTOR", McpAssistantRoomTools.POST)).isTrue();
  }

  @Test
  void givenSensitiveExtras_whenReadingPreset_thenPresetLeavesThemOut() {
    // given
    var excluded = List.of("originals:read", "studio:propose", "cafe:write", "academy-move:write", "student-roster:read", "easy:read", "members:read", "academy:read");
    // when
    var preset = McpOAuthController.CODI_PRESET;
    // then
    assertThat(preset).doesNotContainAnyElementsOf(excluded).contains("offline_access");
  }
  @Test
  void givenOwnerConsent_whenPostedTwice_thenUseSameOwnerGrantWithoutSecondAuthorization() {
    var access=mock(CodiAppAccess.class);
    var oauth=mock(McpOAuth.class);
    var db=mock(org.springframework.jdbc.core.JdbcTemplate.class);
    var controller=new CodiAgentConsent(access,oauth,db);
    var owner=new AuthenticatedPrincipal(7L,"pilot","TUTOR");
    when(access.requireAcademy(owner)).thenReturn(11L);
    when(oauth.base()).thenReturn("https://example.invalid");
    when(oauth.resource()).thenReturn("https://example.invalid/mcp");
    when(oauth.scopes(owner)).thenReturn(List.of("coord:draft","originals:read"));
    when(db.queryForObject(anyString(),eq(String.class),eq(7L),eq(11L))).thenReturn(null,"grant");
    when(oauth.pending(eq(owner),anyMap())).thenReturn("nonce");
    when(oauth.authorize(owner,"nonce",Set.of("coord:draft"),true)).thenReturn("https://example.invalid/codi/agent/authorized?code=short");
    when(oauth.token(anyMap())).thenReturn(Map.of("access_token","synthetic"));
    var identity=new McpOAuth.Identity("grant",owner,Set.of("coord:draft"));
    when(oauth.authenticate("Bearer synthetic")).thenReturn(identity);
    when(oauth.refreshTicketIdentity("grant")).thenReturn(identity);
    for (int i=0;i<2;i++) assertThat(controller.consent(owner,new CodiAgentConsent.Consent(true),oauth.base()))
        .containsEntry("connected",true);
    verify(oauth).authorize(owner,"nonce",Set.of("coord:draft"),true);
  }

  @Test
  void givenNoPriorGrant_whenOwnerSelectsDeviceControl_thenOnlyDeviceScopeIsIssued() {
    var access=mock(CodiAppAccess.class);
    var oauth=mock(McpOAuth.class);
    var controller=new CodiAgentConsent(access,oauth,mock(org.springframework.jdbc.core.JdbcTemplate.class));
    var owner=new AuthenticatedPrincipal(7L,"pilot","TUTOR");
    when(access.requireAcademy(owner)).thenReturn(11L,12L,12L);
    when(oauth.base()).thenReturn("https://example.invalid");
    when(oauth.resource()).thenReturn("https://example.invalid/mcp");
    when(oauth.scopes(owner)).thenReturn(List.of("coord:draft","academy:manage",McpOAuth.DEVICE_CONTROL));
    when(oauth.pending(eq(owner),anyMap())).thenReturn("nonce");
    var onlyDevice=Set.of(McpOAuth.DEVICE_CONTROL);
    when(oauth.authorize(owner,"nonce",onlyDevice,true)).thenReturn("https://example.invalid/codi/agent/authorized?code=demo");
    when(oauth.token(anyMap())).thenReturn(Map.of("access_token","synthetic"));
    when(oauth.authenticate("Bearer synthetic")).thenReturn(new McpOAuth.Identity("demo",owner,onlyDevice));
    assertThatThrownBy(() -> controller.consent(owner,new CodiAgentConsent.Consent(true,true),oauth.base()))
        .hasMessageContaining("403");
    verify(oauth,never()).authorize(any(),anyString(),anySet(),anyBoolean());
    assertThat(controller.consent(owner,new CodiAgentConsent.Consent(true,true),oauth.base())).containsEntry("connected",true);
    verify(oauth).authorize(owner,"nonce",onlyDevice,true);
  }

  @Test
  void givenCrossOriginOrDeclinedConsent_whenPosted_thenNoGrantIsIssued() {
    var access=mock(CodiAppAccess.class);
    var oauth=mock(McpOAuth.class);
    var db=mock(org.springframework.jdbc.core.JdbcTemplate.class);
    var controller=new CodiAgentConsent(access,oauth,db);
    when(oauth.base()).thenReturn("https://example.invalid");
    var owner=new AuthenticatedPrincipal(7L,"pilot","TUTOR");
    assertThatThrownBy(()->controller.consent(owner,new CodiAgentConsent.Consent(true),"https://other.invalid"))
        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    assertThatThrownBy(()->controller.consent(owner,new CodiAgentConsent.Consent(false),oauth.base()))
        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    verifyNoInteractions(db);
  }

  @Test
  void givenMemberConversation_whenGrantAskedTwice_thenJipijigiReadIsIssuedOnceAndExpiredOneIsRenewed() {
    // given
    var oauth=mock(McpOAuth.class);
    var db=mock(org.springframework.jdbc.core.JdbcTemplate.class);
    var consent=new CodiAgentConsent(mock(CodiAppAccess.class),oauth,db);
    var member=new AuthenticatedPrincipal(9L,"member","STUDENT");
    var only=Set.of("newstart:read");
    when(oauth.base()).thenReturn("https://example.invalid");
    when(oauth.resource()).thenReturn("https://example.invalid/mcp");
    when(db.queryForObject(anyString(),eq(String.class),eq(9L),eq(CodiAppAccess.PERSONAL))).thenReturn(null,"grant","grant");
    when(oauth.pending(eq(member),anyMap())).thenReturn("nonce");
    when(oauth.authorize(member,"nonce",only,true)).thenReturn("https://example.invalid/codi/agent/authorized?code=short");
    when(oauth.token(anyMap())).thenReturn(Map.of("access_token","synthetic"));
    var identity=new McpOAuth.Identity("grant",member,only);
    when(oauth.authenticate("Bearer synthetic")).thenReturn(identity);
    when(oauth.refreshTicketIdentity("grant")).thenReturn(identity).thenThrow(McpOAuth.error(401,"invalid_token"));
    // when
    var first=consent.memberGrant(member);
    var again=consent.memberGrant(member);
    // then
    assertThat(first).isEqualTo("grant");
    assertThat(again).isEqualTo("grant");
    verify(oauth).authorize(member,"nonce",only,true);
    // when: 연결 기간이 끝났으면 새로 잇는다
    consent.memberGrant(member);
    // then
    verify(oauth,times(2)).authorize(member,"nonce",only,true);
  }
}
