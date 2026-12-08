package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CodiNoticeCompositionTest {
  @Test void givenInvalidModelDraft_whenStaging_thenNoApprovalCardOrSave() {
    // given
    var notices = mock(ParentNoticeService.class); var attendance = mock(DashboardAttendanceService.class);
    var model = mock(CodiAgentModel.class); var budget = mock(AssistantModelBudget.class);
    when(budget.tryAcquireCodi(any())).thenReturn(true);
    var owner = new AuthenticatedPrincipal(7L,"owner","TUTOR");
    var agent = new CodiWorkAgent(notices,attendance,model,budget, null, null, null, null, null);
    var invalid = List.of(Map.of("title","", "body","안내"),Map.of("title","제목", "body","가".repeat(1001)),
        Map.of("title","가".repeat(81),"body","안내"),Map.of("title","제목","body","(광고) 홍보"),
        Map.of("title","제목","body","010-1234-5678 연락"),Map.of("title","제목","body","800101-1234567"));
    // when / then
    for (var input : invalid) {
      when(model.workReply(anyList(),anyInt(),any())).thenReturn(List.of(CodiAgentModel.Part.call("call","save_parent_notice_draft",Map.copyOf(input))));
      var answer = agent.send(owner,new CodiWorkAgent.Request(UUID.randomUUID(),null,"휴원 안내",null));
      assertThat(answer.cards()).isEmpty();
    }
    verify(notices,never()).saveForAcademy(any(),any(),any(),any());
  }
}
