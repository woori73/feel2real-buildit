package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsChatService;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsChatService.Retrieval;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.dto.NewstartKnowledgeItemResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service.NewstartKnowledgeRetrievalService;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service.NewstartKnowledgeService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("MCP 지피지기 자료 읽기 — newstart:read 동의 + 관리자, 개인정보 가림")
class McpNewstartToolsTest {
  final JsonMapper json = JsonMapper.builder().build();
  final AuthenticatedPrincipal admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");
  final AuthenticatedPrincipal tutor = new AuthenticatedPrincipal(2L, "tutor", "TUTOR");
  final NewstartKnowledgeRetrievalService retrieval = mock(NewstartKnowledgeRetrievalService.class);
  final NewstartKnowledgeService knowledge = mock(NewstartKnowledgeService.class);

  @SuppressWarnings("unchecked")
  McpGateway gateway(String allowed) {
    var oauth = new McpOAuth(null, null, null, null);
    ReflectionTestUtils.setField(oauth, "allowedScopes", allowed);
    var gateway = new McpGateway(null, oauth, null, null, json, null, mock(McpRateLimit.class));
    ObjectProvider<NewstartKnowledgeRetrievalService> r = mock(ObjectProvider.class);
    when(r.getIfAvailable()).thenReturn(retrieval);
    ObjectProvider<NewstartKnowledgeService> k = mock(ObjectProvider.class);
    when(k.getIfAvailable()).thenReturn(knowledge);
    ReflectionTestUtils.setField(gateway, "newstartRetrieval", r);
    ReflectionTestUtils.setField(gateway, "newstartKnowledge", k);
    return gateway;
  }

  static List<String> names(List<Map<String, Object>> tools) {
    return tools.stream().map(t -> (String) t.get("name")).toList();
  }

  static NewstartKnowledgeItemResponse item(String status) {
    return NewstartKnowledgeItemResponse.builder()
        .knowledgeId(42L).sourceType("OPERATOR_KNOWLEDGE").category("LH").status(status).confidence("CASE_EXPERIENCE")
        .title("배우자 명의 LH 계약 사례")
        .summary("성명: 김민수, 연락처 010-1234-5678")
        .content("서울시 강남구 역삼동 123-4 거주. 김민수 씨가 가변제 후 자산 변동을 신고함. 이메일 kim@example.com")
        .sourceUrl("https://cafe.example/123").createdBy("nick").sourceDate(LocalDate.of(2026, 3, 2))
        .build();
  }

  @Test
  @DisplayName("given newstart:read 동의 없는 관리자 연결 when 도구 목록·실행 then 숨겨지고 403")
  void missingConsentHidesAndRejects() {
    // given
    var gateway = gateway("studio:read newstart:read");
    var identity = new McpOAuth.Identity("g", admin, Set.of("studio:read"));
    var args = json.createObjectNode().put("query", "LH 배우자");

    // when
    var listed = names(gateway.tools(identity));

    // then
    assertThat(listed).doesNotContain(McpNewstartTools.SEARCH, McpNewstartTools.READ);
    assertThatThrownBy(() -> gateway.execute(identity, McpNewstartTools.SEARCH, args))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(403));
    verifyNoInteractions(retrieval);
  }

  @Test
  @DisplayName("given newstart:read 동의한 원장(TUTOR) when 도구 목록·실행 then 관리자 전용이라 숨겨지고 403")
  void tutorIsRejected() {
    // given
    var gateway = gateway("newstart:read");
    var identity = new McpOAuth.Identity("g", tutor, Set.of("newstart:read"));

    // when
    var listed = names(gateway.tools(identity));

    // then
    assertThat(listed).doesNotContain(McpNewstartTools.SEARCH, McpNewstartTools.READ);
    assertThatThrownBy(() -> gateway.execute(identity, McpNewstartTools.READ, json.createObjectNode().put("id", 42)))
        .isInstanceOf(ResponseStatusException.class);
  }

  @Test
  @DisplayName("given 운영 허용 목록에 newstart:read 없음 when 동의한 관리자 도구 목록 then 숨겨진다")
  void notAllowedByServerHides() {
    // given
    var gateway = gateway("studio:read");
    var identity = new McpOAuth.Identity("g", admin, Set.of("newstart:read"));

    // when
    var listed = names(gateway.tools(identity));

    // then
    assertThat(listed).doesNotContain(McpNewstartTools.SEARCH, McpNewstartTools.READ);
  }

  @Test
  @DisplayName("given 동의한 관리자 when 검색 then id·제목·근거 종류·날짜·가린 발췌만 돌려준다")
  @SuppressWarnings("unchecked")
  void searchReturnsMaskedSummaries() throws Exception {
    // given
    var gateway = gateway("newstart:read");
    var identity = new McpOAuth.Identity("g", admin, Set.of("newstart:read"));
    when(retrieval.retrieveForQuestion("LH 배우자 명의", 3)).thenReturn(List.of(item("ACTIVE")));

    // when
    var listed = names(gateway.tools(identity));
    var result = (Map<String, Object>) gateway.execute(identity, McpNewstartTools.SEARCH,
        json.createObjectNode().put("query", "LH 배우자 명의").put("limit", 3));

    // then
    assertThat(listed).contains(McpNewstartTools.SEARCH, McpNewstartTools.READ);
    verify(retrieval).retrieveForQuestion("LH 배우자 명의", 3);
    var row = ((List<Map<String, Object>>) result.get("items")).getFirst();
    assertThat(row).containsEntry("id", 42L).containsEntry("sourceType", "운영자 경험").containsEntry("date", "2026-03-02")
        .doesNotContainKeys("sourceUrl", "createdBy", "content");
    assertThat((String) row.get("excerpt")).contains("김○수", "010-****-5678").doesNotContain("김민수", "1234");
  }

  @Test
  @DisplayName("given limit 50 when 검색 then 10개로 줄여 부른다")
  void limitIsCapped() {
    // given
    when(retrieval.retrieveForQuestion("자산", 10)).thenReturn(List.of());

    // when
    var result = McpNewstartTools.search(retrieval, "자산", 50);

    // then
    verify(retrieval).retrieveForQuestion("자산", 10);
    assertThat(result).containsKey("message");
  }

  @Test
  @DisplayName("given ACTIVE 자료 when 본문 읽기 then 가린 본문과 근거 수준을 주고 원문 링크·작성자는 없다")
  @SuppressWarnings("unchecked")
  void readReturnsMaskedBody() throws Exception {
    // given
    var gateway = gateway("newstart:read");
    var identity = new McpOAuth.Identity("g", admin, Set.of("newstart:read"));
    when(knowledge.findById(42L)).thenReturn(Optional.of(item("ACTIVE")));

    // when
    var result = (Map<String, Object>) gateway.execute(identity, McpNewstartTools.READ, json.createObjectNode().put("id", 42));

    // then
    assertThat(result).containsEntry("sourceType", "운영자 경험").containsEntry("confidence", "실제 경험").containsEntry("truncated", false)
        .doesNotContainKeys("sourceUrl", "createdBy", "updatedBy");
    assertThat((String) result.get("content"))
        .contains("강남구 (이하 주소 가림)", "김○수 씨", "k***@example.com")
        .doesNotContain("역삼동", "김민수", "kim@");
  }

  @Test
  @DisplayName("given 검토 중(ACTIVE 아님) 자료 when 본문 읽기 then 404")
  void inactiveIsNotFound() {
    // given
    when(knowledge.findById(7L)).thenReturn(Optional.of(item("REVIEW")));

    // when / then
    assertThatThrownBy(() -> McpNewstartTools.read(knowledge, 7L))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(404));
  }

  @Test
  @DisplayName("given admissions:read만 동의한 외부 연결 when 도구 목록·실행 then 입시상담 검색이 보이고 실행된다")
  @SuppressWarnings("unchecked")
  void admissionsReadConnectorCanSearch() throws Exception {
    // given
    var gateway = gateway("admissions:read");
    var service = mock(AdmissionsChatService.class);
    ObjectProvider<AdmissionsChatService> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(service);
    ReflectionTestUtils.setField(gateway, "admissionsChat", provider);
    when(service.retrieve("서울대 2028 수시", null)).thenReturn(new Retrieval(true, null, 2028, "근거", "", List.of(), "규칙"));
    var identity = new McpOAuth.Identity("g", tutor, Set.of("admissions:read"));

    // when
    var listed = names(gateway.tools(identity));
    var result = (Map<String, Object>) gateway.execute(identity, McpGateway.ADMISSIONS_SEARCH,
        json.createObjectNode().put("question", "서울대 2028 수시"));

    // then
    assertThat(listed).contains(McpGateway.ADMISSIONS_SEARCH, "read_admissions");
    assertThat(result).containsEntry("ok", true);
  }

  final AuthenticatedPrincipal member = new AuthenticatedPrincipal(70L, "member", "STUDENT");
  final AuthenticatedPrincipal pupil = new AuthenticatedPrincipal(71L, "pupil", "STUDENT");

  @SuppressWarnings("unchecked")
  McpGateway memberGateway() {
    var gateway = gateway("newstart:read offline_access phone:member coord:draft");
    var hand = mock(f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberPhone.class);
    when(hand.open(member)).thenReturn(true);
    ObjectProvider<f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberPhone> hands = mock(ObjectProvider.class);
    when(hands.getIfAvailable()).thenReturn(hand);
    ReflectionTestUtils.setField(gateway, "memberPhone", hands);
    var gate = mock(f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberGate.class);
    when(gate.allows(member)).thenReturn(true);
    when(gate.thanks(member)).thenReturn(true);
    ObjectProvider<f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberGate> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(gate);
    ReflectionTestUtils.setField(gateway, "codiMembers", provider);
    return gateway;
  }

  static NewstartKnowledgeItemResponse consult() {
    return NewstartKnowledgeItemResponse.builder().knowledgeId(43L).sourceType("CASE").status("ACTIVE")
        .category("새출발 비대면 상담 사례").title("[비대면상담 사례] 상담 31번: 차량").relatedCaseIds("consult:31")
        .summary("요지").content("시세 2,700").build();
  }

  @Test
  @DisplayName("given 감사회원 연결 when 도구 목록 then 지피지기 찾기·읽기·결과 남기기만")
  void memberSeesOnlyReadTools() {
    // given
    var identity = new McpOAuth.Identity("g", member, Set.of("newstart:read", "offline_access"));
    // when
    var tools = names(memberGateway().tools(identity));
    // then
    assertThat(tools).containsExactlyInAnyOrder("newstart_case_search", "newstart_case_read", "newstart_result_save");
  }

  @Test
  @DisplayName("given 코디 손을 연 회원 when 연결에 코디 손 허용 then 회원용 설명의 코디 손 하나만 더 보이고 회원 길로 실행된다")
  @SuppressWarnings("unchecked")
  void memberPhoneUsesMemberRoute() throws Exception {
    // given
    var gateway = memberGateway();
    var bridge = mock(CodiAgentMcp.class);
    ObjectProvider<CodiAgentMcp> conductor = mock(ObjectProvider.class);
    when(conductor.getIfAvailable()).thenReturn(bridge);
    ReflectionTestUtils.setField(gateway, "conductor", conductor);
    var identity = new McpOAuth.Identity("g", member, Set.of("newstart:read", "phone:member"));
    var other = new McpOAuth.Identity("g", pupil, Set.of("newstart:read", "phone:member"));
    when(bridge.member(org.mockito.ArgumentMatchers.eq(identity), org.mockito.ArgumentMatchers.any())).thenReturn(Map.of("status", "OFF"));
    // when
    var tools = gateway.tools(identity);
    var result = gateway.execute(identity, "codi_phone_step", json.createObjectNode());
    // then
    assertThat(names(tools)).containsExactlyInAnyOrder("newstart_case_search", "newstart_case_read", "newstart_result_save", "codi_phone_step");
    assertThat(tools.stream().filter(t -> "codi_phone_step".equals(t.get("name"))).findFirst().orElseThrow().get("description").toString())
        .contains("사용자가 고른 앱만").doesNotContain("바로 한 번 전송");
    assertThat(result).isEqualTo(Map.of("status", "OFF"));
    org.mockito.Mockito.verify(bridge, org.mockito.Mockito.never()).external(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    assertThatThrownBy(() -> gateway.execute(identity, "codi_phone_screen", json.createObjectNode())).hasMessageContaining("tool_not_granted");
    assertThatThrownBy(() -> gateway.execute(other, "codi_phone_step", json.createObjectNode())).hasMessageContaining("tool_not_granted");
  }

  @Test
  @DisplayName("given 감사회원 when 찾기·읽기 then 다른 회원의 1:1 상담은 빠지고 읽을 수 없다")
  void memberNeverGetsPrivateConsult() throws Exception {
    // given
    var gateway = memberGateway();
    var identity = new McpOAuth.Identity("g", member, Set.of("newstart:read"));
    when(retrieval.retrieveForQuestion("차량", 105)).thenReturn(List.of(consult(), item("ACTIVE")));
    when(knowledge.findById(43L)).thenReturn(Optional.of(consult()));
    when(knowledge.findById(42L)).thenReturn(Optional.of(item("ACTIVE")));
    // when
    var found = json.valueToTree(gateway.execute(identity, "newstart_case_search", json.createObjectNode().put("query", "차량")));
    var read = json.valueToTree(gateway.execute(identity, "newstart_case_read", json.createObjectNode().put("id", 42)));
    // then
    assertThat(found.toString()).contains("LH").doesNotContain("상담 31번");
    assertThat(read.path("content").asText()).doesNotContain("김민수");
    assertThatThrownBy(() -> gateway.execute(identity, "newstart_case_read", json.createObjectNode().put("id", 43)))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("newstart_case_not_found");
  }

  @Test
  @DisplayName("given 넓은 범위를 가진 회원 계정 when 내부 목록·자료 도구 then 보이지 않고 실행하면 403")
  void memberNeverSeesInternalTools() {
    // given
    var gateway = memberGateway();
    var wide = Set.of("newstart:read", "catalog:read", "studio:read", "learning:read", "offline_access");
    var mine = new McpOAuth.Identity("g", member, wide);
    var other = new McpOAuth.Identity("g", pupil, wide);
    // when / then
    assertThat(names(gateway.tools(mine))).containsExactlyInAnyOrder("newstart_case_search", "newstart_case_read", "newstart_result_save");
    assertThat(gateway.tools(other)).isEmpty();
    for (String tool : List.of("list_catalog", "read_learning", "search", "activity_history"))
      assertThatThrownBy(() -> gateway.execute(mine, tool, json.createObjectNode())).hasMessageContaining("tool_not_granted");
  }

  @Test
  @DisplayName("given 감사회원 아닌 학생·회원의 상담 도구 when 실행 then 403")
  void othersAndConsultToolsStayClosed() {
    // given
    var gateway = memberGateway();
    var other = new McpOAuth.Identity("g", pupil, Set.of("newstart:read"));
    var mine = new McpOAuth.Identity("g", member, Set.of("newstart:read"));
    // when / then
    assertThatThrownBy(() -> gateway.execute(other, "newstart_case_search", json.createObjectNode().put("query", "차량")))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
    assertThatThrownBy(() -> gateway.execute(mine, "newstart_consult_list", json.createObjectNode()))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
  }

  @Test
  @DisplayName("given 관리자 when 상담 사례 찾기·읽기 then 지금처럼 보인다")
  void adminKeepsConsultCases() throws Exception {
    // given
    var gateway = memberGateway();
    var identity = new McpOAuth.Identity("g", admin, Set.of("newstart:read"));
    when(retrieval.retrieveForQuestion("차량", 5)).thenReturn(List.of(consult()));
    when(knowledge.findById(43L)).thenReturn(Optional.of(consult()));
    // when
    var found = json.valueToTree(gateway.execute(identity, "newstart_case_search", json.createObjectNode().put("query", "차량")));
    var read = json.valueToTree(gateway.execute(identity, "newstart_case_read", json.createObjectNode().put("id", 43)));
    // then
    assertThat(found.toString()).contains("상담 31번");
    assertThat(read.path("content").asText()).contains("2,700");
  }

  @Test
  @DisplayName("given 회원 허용 범위 when 연결 묶음 then 지피지기 읽기와 연결 유지만")
  void memberScopesAreReadOnly() {
    // given / when / then
    assertThat(McpOAuthController.memberScopes(List.of("catalog:read", "learning:read", "newstart:read", "offline_access")))
        .containsExactly("newstart:read", "offline_access");
    assertThat(McpOAuthController.memberScopes(List.of("newstart:read", "offline_access", "phone:member")))
        .containsExactly("newstart:read", "phone:member", "offline_access");
    assertThat(McpOAuthController.memberScopes(List.of("catalog:read", "offline_access"))).isEmpty();
  }

  @Test
  @DisplayName("given 상담 사례·점검 메모·일반 글 when 비공개 판정 then 앞의 둘만 비공개")
  void privateConsultMarks() {
    // given
    var memo = NewstartKnowledgeItemResponse.builder().category("새출발 비대면 상담 정리")
        .title("[비대면상담] 남은 확인").tags("CONSULT_SUMMARY,CONFLICT_REVIEW").build();
    var topic = NewstartKnowledgeItemResponse.builder().category("새출발 비대면 상담 정리")
        .title("[비대면상담 주제] 차량").tags("CONSULT_SUMMARY,INFERENCE").build();
    // when / then
    assertThat(McpNewstartTools.privateConsult(consult())).isTrue();
    assertThat(McpNewstartTools.privateConsult(memo)).isTrue();
    assertThat(McpNewstartTools.privateConsult(topic)).isFalse();
    assertThat(McpNewstartTools.privateConsult(item("ACTIVE"))).isFalse();
  }
}
