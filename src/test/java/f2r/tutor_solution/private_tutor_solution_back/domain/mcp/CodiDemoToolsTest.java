package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryExamPublisher;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.CodiDemoTuition;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CodiDemoToolsTest {
  final FactoryExamPublisher exams = mock(FactoryExamPublisher.class);
  final CodiDemoTuition tuition = mock(CodiDemoTuition.class);
  final CodiDemoTools tools = new CodiDemoTools(exams, tuition);
  final McpOAuth.Identity owner = new McpOAuth.Identity("grant", null, Set.of("coord:draft"));
  final JsonMapper json = JsonMapper.builder().build();

  @Test void givenDemoOwner_whenPreparingFive_thenPublishExactlyTheReviewedPayloadOnlyOnApproval() {
    var args = json.createObjectNode().put("title","시연 영어");
    when(exams.previewDemoFive(args)).thenReturn("다섯 문항");
    assertThat(tools.preview(CodiDemoTools.EXAM,args)).isEqualTo("다섯 문항");
    verify(exams,never()).publishDemoFive(any());
    assertThat(tools.approve(CodiDemoTools.EXAM,12,args)).isEqualTo("/naesintest/school/codi-demo");
    verify(exams).publishDemoFive(args);
  }

  @Test void givenDemoOwner_whenRequestingHometax_thenOnlyAnApprovalCardWithoutPersonalInputs() {
    when(tuition.available(12)).thenReturn(true);
    assertThat(tools.allowed(CodiDemoTools.HOMETAX,12,owner)).isTrue();
    assertThat(tools.allowed(CodiDemoTools.HOMETAX,13,owner)).isFalse();
    assertThat(tools.allowed(CodiDemoTools.HOMETAX,12,new McpOAuth.Identity("g",null,Set.of()))).isFalse();
    assertThat(tools.preview(CodiDemoTools.HOMETAX,json.createObjectNode())).contains("학원 PC");
    assertThatThrownBy(() -> tools.preview(CodiDemoTools.HOMETAX,json.createObjectNode().put("value","fixture")))
        .isInstanceOf(IllegalArgumentException.class);
    verify(tuition,never()).prepare(anyLong());
  }

  @Test void givenTestBill_whenOwnerApproves_thenOnlyPrepareOwnerSharePage() {
    when(tuition.available(12)).thenReturn(true);
    assertThat(tools.allowed(CodiDemoTools.PAYMENT,12,owner)).isFalse();
    when(tuition.fakeCheckout()).thenReturn(true);
    assertThat(tools.allowed(CodiDemoTools.PAYMENT,12,owner)).isTrue();
    assertThat(tools.allowed(CodiDemoTools.PAYMENT,13,owner)).isFalse();
    assertThat(tools.allowed(CodiDemoTools.EXAM,12,new McpOAuth.Identity("g",null,Set.of()))).isFalse();
    assertThatThrownBy(() -> tools.preview(CodiDemoTools.PAYMENT,json.createObjectNode().put("amount",99)))
        .isInstanceOf(IllegalArgumentException.class);
    when(tuition.prepare(12)).thenReturn(7L);
    assertThat(tools.approve(CodiDemoTools.PAYMENT,12,json.createObjectNode())).isEqualTo("/easy/billing/demo/7");
  }
}
