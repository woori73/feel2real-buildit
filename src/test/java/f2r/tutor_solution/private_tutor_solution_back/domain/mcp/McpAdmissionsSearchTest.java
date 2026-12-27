package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsChatService;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsChatService.AnswerSource;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsChatService.Retrieval;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("MCP 입시상담 검색·문제제작 화면 이름 — 근거만 주고 서버는 LLM을 부르지 않는다")
class McpAdmissionsSearchTest {

  McpOAuth oauth(String allowed) {
    var oauth = new McpOAuth(null, null, null, null);
    ReflectionTestUtils.setField(oauth, "allowedScopes", allowed);
    return oauth;
  }

  @Test
  @DisplayName("given 아무 동의 없는 연결 when 도구 목록 then 입시상담 검색이 보이고 화면 이름이 붙는다")
  void admissionsSearchIsListedWithTitle() {
    // given
    var gateway = new McpGateway(null, oauth("studio:read"), null, null, null, null, null);
    var tutor = new AuthenticatedPrincipal(2L, "t", "TUTOR");

    // when
    var tools = gateway.tools(new McpOAuth.Identity("g", tutor, Set.of("studio:read")));

    // then
    var search = tools.stream().filter(t -> "admissions_search".equals(t.get("name"))).findFirst().orElseThrow();
    assertThat(search.get("title")).isEqualTo("입시상담 자료 검색");
    assertThat(search.get("description").toString()).startsWith("대입·입시 질문은 아는 내용으로 바로 답하지 말고")
        .contains("EBS·유튜브 입시 영상");
    assertThat((Map<String, Object>) search.get("annotations")).containsEntry("readOnlyHint", true);
  }

  @Test
  @DisplayName("given 코디네이터 동의한 관리자 when 도구 목록 then 문제제작 도구가 「문제제작」 이름으로 보인다")
  void factoryToolsCarryFactoryTitles() {
    // given
    var gateway = new McpGateway(null, oauth("studio:read coord:draft"), null, null, null, null, null);
    var admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");

    // when
    var tools = gateway.tools(new McpOAuth.Identity("g", admin, Set.of(McpOAuth.COORD_DRAFT)));

    // then
    assertThat(tools).filteredOn(t -> ((String) t.get("name")).startsWith("f2r_pc_task_"))
        .isNotEmpty()
        .allSatisfy(t -> assertThat((String) t.get("title")).startsWith("문제제작"));
  }

  @Test
  @DisplayName("given 근거가 있는 질문 when admissions_search 실행 then 근거·출처·답변 규칙을 돌려준다")
  void executeReturnsEvidence() throws Exception {
    // given
    var gateway = new McpGateway(null, oauth("studio:read"), null, null, null, null, mock(McpRateLimit.class));
    var service = mock(AdmissionsChatService.class);
    ObjectProvider<AdmissionsChatService> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(service);
    ReflectionTestUtils.setField(gateway, "admissionsChat", provider);
    when(service.retrieve("서울대 2028 수시 변화", 2028)).thenReturn(new Retrieval(true, null, 2028,
        "── 근거 1 ──\n제목: 서울대 2028 시행계획", "", List.of(new AnswerSource("OFFICIAL", "서울대 2028 시행계획", "https://x", "k1")),
        "규칙"));
    var args = JsonMapper.builder().build().createObjectNode().put("question", "서울대 2028 수시 변화").put("academicYear", 2028);

    // when
    var result = (Map<String, Object>) gateway.execute(
        new McpOAuth.Identity("g", new AuthenticatedPrincipal(1L, "o", "ADMIN"), Set.of()), "admissions_search", args);

    // then
    verify(service).retrieve("서울대 2028 수시 변화", 2028);
    assertThat(result).containsEntry("ok", true).containsEntry("academicYear", 2028).containsKey("evidence")
        .containsEntry("answerRules", "규칙").doesNotContainKeys("message", "notes");
    assertThat((List<Map<String, Object>>) result.get("sources")).singleElement()
        .satisfies(s -> assertThat(s).containsEntry("title", "서울대 2028 시행계획").doesNotContainKey("id"));
  }

  @Test
  @DisplayName("given 근거 없음 검색 결과 when 결과 변환 then noEvidence=true와 안내만 있다")
  void noEvidenceFlagIsExposed() {
    // given
    var retrieval = new Retrieval(true, "F2R 자료에 아직 없습니다.", 2028, "", "", List.of(), "규칙", true);

    // when
    var result = McpGateway.admissionsResult(retrieval);

    // then
    assertThat(result).containsEntry("noEvidence", true).containsEntry("message", "F2R 자료에 아직 없습니다.")
        .doesNotContainKey("evidence");
  }

  @Test
  @DisplayName("given 합격 판단 요청처럼 안내로 답할 질문 when 결과 변환 then message만 있고 근거는 없다")
  void refusalBecomesMessage() {
    // given
    var retrieval = new Retrieval(true, "합격 가능성은 판단해 드릴 수 없습니다.", 2027, "", "", List.of(), "규칙");

    // when
    var result = McpGateway.admissionsResult(retrieval);

    // then
    assertThat(result).containsEntry("message", "합격 가능성은 판단해 드릴 수 없습니다.").doesNotContainKey("evidence");
    assertThat((List<?>) result.get("sources")).isEmpty();
  }

  @Test
  @DisplayName("given 강사·관리자 when 도구 목록 then TESTPREP 현황은 관리자에게만 보인다")
  void testprepOverviewAdminOnly() {
    // given
    var gateway = new McpGateway(null, oauth("studio:read"), null, null, null, null, null);

    // when
    var tutor = gateway.tools(new McpOAuth.Identity("g1", new AuthenticatedPrincipal(2L, "t", "TUTOR"), Set.of()));
    var admin = gateway.tools(new McpOAuth.Identity("g2", new AuthenticatedPrincipal(1L, "o", "ADMIN"), Set.of()));

    // then
    assertThat(tutor).extracting(t -> t.get("name")).doesNotContain("testprep_overview");
    assertThat(admin).extracting(t -> t.get("name")).contains("testprep_overview");
  }

  @Test
  @DisplayName("given 장부 요약 when 수집 상태 붙이기 then 갱신 안내가 항상 들어간다")
  void ledgerSummaryCarriesUpdateNote() {
    // given
    var gateway = new McpGateway(null, oauth("studio:read"), null, null, null, null, null);

    // when
    var out = gateway.withLedgerCollection(Map.of("businessId", 1L, "revenue", 100L));

    // then
    assertThat(out).containsEntry("revenue", 100L);
    assertThat((String) out.get("updateNote")).contains("직접 로그인").contains("수집");
  }
}
