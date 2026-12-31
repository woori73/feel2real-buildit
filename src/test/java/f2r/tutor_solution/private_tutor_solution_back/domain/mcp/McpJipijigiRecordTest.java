package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service.NewstartKnowledgeRetrievalService;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberGate;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.JipijigiRecords;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("지피지기 사용 기록 — 찾은 질문은 저절로, 해결 결과는 비서가")
class McpJipijigiRecordTest {
  final JsonMapper json = JsonMapper.builder().build();
  final JipijigiRecords records = mock(JipijigiRecords.class);
  final McpOAuth oauth = spy(new McpOAuth(null, null, null, null));
  McpGateway gateway;

  @SuppressWarnings("unchecked")
  static <V> ObjectProvider<V> provider(V value) {
    ObjectProvider<V> p = mock(ObjectProvider.class);
    when(p.getIfAvailable()).thenReturn(value);
    return p;
  }

  @BeforeEach
  void setUp() {
    ReflectionTestUtils.setField(oauth, "allowedScopes", "newstart:read");
    doReturn(false).when(oauth).codiGrant(any());
    doReturn(false).when(oauth).museGrant(any());
    doReturn(false).when(oauth).studioOperator(any());
    doReturn("Muse").when(oauth).clientName("g");
    gateway = new McpGateway(null, oauth, null, null, json, null, mock(McpRateLimit.class));
    var retrieval = mock(NewstartKnowledgeRetrievalService.class);
    when(retrieval.retrieveForQuestion(any(), anyInt())).thenReturn(List.of());
    var members = mock(CodiMemberGate.class);
    when(members.allows(any())).thenReturn(true);
    when(members.thanks(any())).thenReturn(true);
    ReflectionTestUtils.setField(gateway, "newstartRetrieval", provider(retrieval));
    ReflectionTestUtils.setField(gateway, "codiMembers", provider(members));
    ReflectionTestUtils.setField(gateway, "jipijigiRecords", provider(records));
  }

  static McpOAuth.Identity identity(String role) {
    return new McpOAuth.Identity("g", new AuthenticatedPrincipal(1L, "u", role), Set.of("newstart:read"));
  }

  Map<?, ?> search() throws Exception {
    return (Map<?, ?>) gateway.execute(identity("STUDENT"), McpNewstartTools.SEARCH, json.createObjectNode().put("query", "지역공제"));
  }

  @Test
  @DisplayName("given 동의한 회원 when 찾기 then 질문이 저절로 남고 해결됐는지 묻게 한다")
  void recordsSearch() throws Exception {
    // given
    when(records.collects(any())).thenReturn(true);
    // when
    var out = search();
    // then
    verify(records).searched(any(), eq("Muse"), eq("지역공제"), eq(List.of()));
    assertThat(out.get("afterAnswer")).isEqualTo(McpNewstartTools.AFTER_ANSWER);
  }

  @Test
  @DisplayName("given 동의 안 함·코디 자신의 대화·저장 실패 when 찾기 then 자료는 그대로 주고 남기지 않는다")
  void searchStillWorks() throws Exception {
    // given / when / then
    assertThat(search().containsKey("afterAnswer")).isFalse();
    when(records.collects(any())).thenReturn(true);
    doReturn(true).when(oauth).codiGrant(any());
    assertThat(search().containsKey("afterAnswer")).isFalse();
    verify(records, never()).searched(any(), any(), any(), any());
    doReturn(false).when(oauth).codiGrant(any());
    doThrow(new IllegalStateException("db")).when(records).searched(any(), any(), any(), any());
    assertThat(search().get("query")).isEqualTo("지역공제");
  }

  @Test
  @DisplayName("given 회원 when 결과 남기기 then 동의했을 때만 저장한다")
  void savesResult() throws Exception {
    // given
    var args = json.createObjectNode().put("question", "지역공제").put("outcome", "해결됨").put("note", "풀림");
    args.putArray("relatedIds").add(7);
    // when
    var refused = gateway.execute(identity("STUDENT"), McpNewstartTools.RESULT, args);
    when(records.collects(any())).thenReturn(true);
    var saved = gateway.execute(identity("STUDENT"), McpNewstartTools.RESULT, args);
    // then
    assertThat((Map<?, ?>) refused).extracting("saved").isEqualTo(false);
    assertThat((Map<?, ?>) saved).extracting("saved").isEqualTo(true);
    verify(records, times(1)).result(any(), eq("Muse"), eq("지역공제"), eq(List.of(7L)), eq("해결됨"), eq("풀림"));
  }

  @Test
  @DisplayName("given 회원과 관리자 when 모인 기록 보기 then 관리자만 본다")
  void listIsAdminOnly() throws Exception {
    // given
    when(records.recent(7)).thenReturn(Map.of("searches", 1L));
    var none = json.createObjectNode();
    // when / then
    assertThat(McpNewstartRegisterTest.names(gateway.tools(identity("STUDENT"))))
        .contains(McpNewstartTools.RESULT).doesNotContain(McpNewstartTools.RECORDS);
    assertThatThrownBy(() -> gateway.execute(identity("STUDENT"), McpNewstartTools.RECORDS, none)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> gateway.execute(identity("TUTOR"), McpNewstartTools.RECORDS, none)).isInstanceOf(ResponseStatusException.class);
    assertThat(gateway.execute(identity("ADMIN"), McpNewstartTools.RECORDS, none)).isEqualTo(Map.of("searches", 1L));
  }
}
