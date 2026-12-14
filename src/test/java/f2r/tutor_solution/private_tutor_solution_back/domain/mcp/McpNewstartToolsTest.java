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
        .knowledgeId(42L).sourceType("CAFE_CASE").category("LH").status(status).confidence("CASE_EXPERIENCE")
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
    assertThat(row).containsEntry("id", 42L).containsEntry("sourceType", "CAFE_CASE").containsEntry("date", "2026-03-02")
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
    assertThat(result).containsEntry("confidence", "CASE_EXPERIENCE").containsEntry("truncated", false)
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
}
