package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.dto.AdminConsultationSummaryView;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.dto.AdminConsultationThreadView;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.dto.ConsultationMessageView;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.service.NewStartConsultationService;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.service.NewStartAtozCaseService.AtozCase;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("MCP 비대면 질문 — 읽기·근거 조사·답변(초안 → 원장 확인 → 등록), newstart:read + 관리자, 가림")
class McpNewstartConsultToolsTest {
  final JsonMapper json = JsonMapper.builder().build();
  final AuthenticatedPrincipal admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");
  final AuthenticatedPrincipal tutor = new AuthenticatedPrincipal(2L, "tutor", "TUTOR");
  final NewStartConsultationService service = mock(NewStartConsultationService.class);
  final McpOAuth.Identity adminGrant = new McpOAuth.Identity("g", admin, Set.of("newstart:read"));

  @SuppressWarnings("unchecked")
  McpGateway gateway() {
    var oauth = new McpOAuth(null, null, null, null);
    ReflectionTestUtils.setField(oauth, "allowedScopes", "newstart:read");
    var gateway = new McpGateway(null, oauth, null, null, json, null, mock(McpRateLimit.class));
    ObjectProvider<NewStartConsultationService> p = mock(ObjectProvider.class);
    when(p.getIfAvailable()).thenReturn(service);
    ReflectionTestUtils.setField(gateway, "newstartConsultation", p);
    return gateway;
  }

  static List<String> names(List<Map<String, Object>> tools) {
    return tools.stream().map(t -> (String) t.get("name")).toList();
  }

  static AdminConsultationSummaryView row(long id, long unread, int hour) {
    return new AdminConsultationSummaryView(id, "닉" + id, "NEW", "새 질문", "질문 " + id,
        LocalDateTime.of(2026, 12, 16, hour, 0), unread, false);
  }

  @Test
  @DisplayName("given 원장(TUTOR) 또는 동의 없는 관리자 when 목록·실행 then 도구가 숨겨지고 403")
  void hiddenWithoutAdminAndConsent() {
    // given
    var gateway = gateway();
    var tutorGrant = new McpOAuth.Identity("g", tutor, Set.of("newstart:read"));
    var noConsent = new McpOAuth.Identity("g", admin, Set.of("studio:read"));

    // when
    var tutorTools = names(gateway.tools(tutorGrant));
    var noConsentTools = names(gateway.tools(noConsent));

    // then
    assertThat(tutorTools).doesNotContainAnyElementsOf(McpNewstartConsultTools.TOOLS);
    assertThat(noConsentTools).doesNotContainAnyElementsOf(McpNewstartConsultTools.TOOLS);
    assertThatThrownBy(() -> gateway.execute(tutorGrant, McpNewstartConsultTools.LIST, json.createObjectNode()))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(403));
    verifyNoInteractions(service);
  }

  @Test
  @DisplayName("given 동의한 관리자 when 도구 목록 then 네 도구가 보이고 조사·답변은 쓰기 도구, 금지 낱말 없음")
  void listedForAdmin() {
    // given
    var gateway = gateway();

    // when
    var tools = gateway.tools(adminGrant);

    // then
    assertThat(names(tools)).containsAll(McpNewstartConsultTools.TOOLS);
    for (String name : List.of(McpNewstartConsultTools.RESEARCH, McpNewstartConsultTools.ANSWER, McpNewstartConsultTools.REMOVE)) {
      var tool = tools.stream().filter(t -> name.equals(t.get("name"))).findFirst().orElseThrow();
      assertThat(((Map<?, ?>) tool.get("annotations")).get("readOnlyHint")).isEqualTo(false);
    }
    assertThat(McpNewstartConsultTools.TOOLS)
        .noneMatch(n -> n.matches(".*(approve|delete|send|execute|restore|publish|deploy).*"));
  }

  @Test
  @DisplayName("given 답을 기다리는 상담과 지난 상담 when newstart_consult_list then 기다리는 것이 먼저, 그다음 최근 순")
  void listPutsWaitingFirst() throws Exception {
    // given
    when(service.adminList(admin)).thenReturn(List.of(row(1, 0, 12), row(2, 1, 9), row(3, 0, 15), row(4, 2, 10)));

    // when
    @SuppressWarnings("unchecked")
    var out = (Map<String, Object>) gateway().execute(adminGrant, McpNewstartConsultTools.LIST, json.createObjectNode());

    // then
    @SuppressWarnings("unchecked")
    var items = (List<Map<String, Object>>) out.get("items");
    assertThat(items).extracting(i -> i.get("consultationId")).containsExactly(4L, 2L, 3L, 1L);
    assertThat(out.get("waiting")).isEqualTo(2L);
    assertThat(items.get(0).get("member")).isEqualTo("(회원) 닉4");
  }

  @Test
  @DisplayName("given 전화번호·이름이 든 상담 when newstart_consult_read then 본문이 가려지고 사례 제목·단계가 함께 온다")
  void readMasksThread() throws Exception {
    // given
    var thread = new AdminConsultationThreadView(7L, "별명", "ANSWERED", "답변함", 3, "채무 확인", "/atoz/3", null,
        List.of(new AtozCase(5L, "개인회생 사례", "요약", "사례", "case", "https://x")),
        List.of(new ConsultationMessageView(1L, "MEMBER", "제 번호는 010-1234-5678 입니다. 성명: 김민수", null)));
    when(service.adminThread(admin, 7L)).thenReturn(thread);

    // when
    @SuppressWarnings("unchecked")
    var out = (Map<String, Object>) gateway().execute(adminGrant, McpNewstartConsultTools.READ,
        json.createObjectNode().put("consultationId", 7));

    // then
    String text = json.writeValueAsString(out);
    assertThat(text).doesNotContain("010-1234-5678", "김민수", "https://x");
    assertThat(text).contains("개인회생 사례", "채무 확인");
    assertThat(out.get("hasDebtProfile")).isEqualTo(false);
  }

  @Test
  @DisplayName("given 근거 조사 요청 when newstart_consult_research then 운영자 전용 메모로 돌아온다")
  void researchIsOperatorOnly() throws Exception {
    // given
    when(service.adminResearch(admin, 7L)).thenReturn(new ConsultationMessageView(9L, "AI_RESEARCH", "조사 메모", null));

    // when
    @SuppressWarnings("unchecked")
    var out = (Map<String, Object>) gateway().execute(adminGrant, McpNewstartConsultTools.RESEARCH,
        json.createObjectNode().put("consultationId", 7));

    // then
    assertThat(out.get("operatorOnly")).isEqualTo(true);
    assertThat(out.get("content")).isEqualTo("조사 메모");
  }

  @Test
  @DisplayName("given 열쇠 없는 답변 when 처음 부름 then 저장 없이 요약·열쇠, 같은 내용+열쇠로 다시 부르면 한 번만 등록")
  void answerNeedsConfirmationThenPostsOnce() throws Exception {
    // given
    var gateway = gateway();
    var args = json.createObjectNode().put("consultationId", 7).put("content", "서류부터 준비하세요.");
    when(service.adminAnswer(admin, 7L, "서류부터 준비하세요."))
        .thenReturn(new ConsultationMessageView(11L, "OPERATOR", "서류부터 준비하세요.", null));

    // when
    @SuppressWarnings("unchecked")
    var draft = (Map<String, Object>) gateway.execute(adminGrant, McpNewstartConsultTools.ANSWER, args);

    // then
    assertThat(draft.get("status")).isEqualTo("needs_confirmation");
    assertThat((String) draft.get("summary")).contains("7번", "서류부터 준비하세요.");
    verify(service, never()).adminAnswer(any(), anyLong(), anyString());

    // when
    var confirmed = args.deepCopy().put("confirmToken", (String) draft.get("confirmToken"));
    @SuppressWarnings("unchecked")
    var done = (Map<String, Object>) gateway.execute(adminGrant, McpNewstartConsultTools.ANSWER, confirmed);

    // then
    assertThat(done.get("status")).isEqualTo("ANSWERED");
    verify(service).adminAnswer(admin, 7L, "서류부터 준비하세요.");
    assertThatThrownBy(() -> gateway.execute(adminGrant, McpNewstartConsultTools.ANSWER, confirmed))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(409));
  }

  @Test
  @DisplayName("given 확인받은 뒤 내용을 바꾼 답변 when 그 열쇠로 부름 then 409로 막고 등록하지 않는다")
  void changedContentIsRejected() throws Exception {
    // given
    var gateway = gateway();
    @SuppressWarnings("unchecked")
    var draft = (Map<String, Object>) gateway.execute(adminGrant, McpNewstartConsultTools.ANSWER,
        json.createObjectNode().put("consultationId", 7).put("content", "원래 답"));
    var changed = json.createObjectNode().put("consultationId", 7).put("content", "바꾼 답")
        .put("confirmToken", (String) draft.get("confirmToken"));

    // when / then
    assertThatThrownBy(() -> gateway.execute(adminGrant, McpNewstartConsultTools.ANSWER, changed))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(409));
    verify(service, never()).adminAnswer(any(), anyLong(), anyString());
  }

  @Test
  @DisplayName("given 30분이 지난 열쇠·다른 연결 when consume then 거절한다")
  void tokenExpiresAndIsBoundToGrant() {
    // given
    var clock = new java.util.concurrent.atomic.AtomicReference<>(Instant.parse("2026-12-16T00:00:00Z"));
    var tokens = new McpNewstartConsultTools.Tokens(new Clock() {
      @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
      @Override public Clock withZone(java.time.ZoneId zone) { return this; }
      @Override public Instant instant() { return clock.get(); }
    });
    String other = tokens.issue("g", 7, "답");
    String expired = tokens.issue("g", 7, "답");

    // when
    boolean otherGrant = tokens.consume(other, "h", 7, "답");
    clock.set(clock.get().plusSeconds(31 * 60));
    boolean late = tokens.consume(expired, "g", 7, "답");

    // then
    assertThat(otherGrant).isFalse();
    assertThat(late).isFalse();
  }

  @Test
  @DisplayName("given 빈 답·너무 긴 답 when normalizeAnswer then 400")
  void normalizeRejectsBlankAndLong() {
    // given
    String longText = "가".repeat(McpNewstartConsultTools.MAX_ANSWER + 1);

    // when / then
    assertThatThrownBy(() -> McpNewstartConsultTools.normalizeAnswer("  ")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> McpNewstartConsultTools.normalizeAnswer(longText)).isInstanceOf(ResponseStatusException.class);
    assertThat(McpNewstartConsultTools.normalizeAnswer("  답  ")).isEqualTo("답");
  }

  @Test
  @DisplayName("given 지우기 when 열쇠 없이 부름 then 지우지 않고 번호·첫 질문·열쇠, 원장 승인 뒤 같은 번호+열쇠면 한 번만 지운다")
  void removeNeedsOwnerApprovalThenDeletesOnce() throws Exception {
    // given
    var gateway = gateway();
    var args = json.createObjectNode().put("consultationId", 3);
    when(service.adminThread(admin, 3L)).thenReturn(new AdminConsultationThreadView(3L, "닉", "AWAITING_ANSWER", "답변 대기",
        null, null, null, null, List.of(), List.of(new ConsultationMessageView(1L, "MEMBER", "[테스트] 연동 확인 글", null))));
    when(service.adminDelete(admin, 3L)).thenReturn("[테스트] 연동 확인 글");

    // when
    @SuppressWarnings("unchecked")
    var draft = (Map<String, Object>) gateway.execute(adminGrant, McpNewstartConsultTools.REMOVE, args);

    // then
    assertThat(draft.get("status")).isEqualTo("needs_confirmation");
    assertThat((String) draft.get("summary")).contains("3번", "되돌릴 수 없습니다", "[테스트] 연동 확인 글");
    verify(service, never()).adminDelete(any(), anyLong());

    // when
    var approved = args.deepCopy().put("confirmToken", (String) draft.get("confirmToken"));
    @SuppressWarnings("unchecked")
    var done = (Map<String, Object>) gateway.execute(adminGrant, McpNewstartConsultTools.REMOVE, approved);

    // then
    assertThat(done.get("status")).isEqualTo("DELETED");
    verify(service).adminDelete(admin, 3L);
    assertThatThrownBy(() -> gateway.execute(adminGrant, McpNewstartConsultTools.REMOVE, approved))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(409));
  }

  @Test
  @DisplayName("given 2번 지우기 열쇠 when 다른 번호나 답변 등록에 씀 then 409로 막는다(동작까지 묶임)")
  void removeTokenIsBoundToConsultationAndAction() throws Exception {
    // given
    var gateway = gateway();
    when(service.adminThread(admin, 2L)).thenReturn(new AdminConsultationThreadView(2L, "닉", "AWAITING_ANSWER", "답변 대기",
        null, null, null, null, List.of(), List.of()));
    @SuppressWarnings("unchecked")
    var draft = (Map<String, Object>) gateway.execute(adminGrant, McpNewstartConsultTools.REMOVE,
        json.createObjectNode().put("consultationId", 2));
    String token = (String) draft.get("confirmToken");

    // when / then
    assertThatThrownBy(() -> gateway.execute(adminGrant, McpNewstartConsultTools.REMOVE,
        json.createObjectNode().put("consultationId", 1).put("confirmToken", token)))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> gateway.execute(adminGrant, McpNewstartConsultTools.ANSWER,
        json.createObjectNode().put("consultationId", 2).put("content", "2").put("confirmToken", token)))
        .isInstanceOf(ResponseStatusException.class);
    verify(service, never()).adminDelete(any(), anyLong());
    verify(service, never()).adminAnswer(any(), anyLong(), anyString());
  }
}
