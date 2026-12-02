package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.controller;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsChatService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 관리자 근거 검색 시험: 질문마다 코디와 같은 retrieve를 부르고 근거만 돌려준다. */
class AdmissionsRetrievalCheckControllerTest {

    @Test
    @DisplayName("given 질문 2개 when 시험하면 then 질문마다 retrieve 결과를 순서대로 돌려준다")
    void check_returnsRetrievalPerQuestion() {
        // given
        var service = mock(AdmissionsChatService.class);
        when(service.retrieve("인하대 수능최저", 2028)).thenReturn(new AdmissionsChatService.Retrieval(
                true, null, 2028, "근거A", "메모", List.of(), "규칙"));
        when(service.retrieve("합격할까요", 2028)).thenReturn(new AdmissionsChatService.Retrieval(
                true, "합격 가능성은 판단하지 않습니다", 2028, "", "", List.of(), "규칙"));
        var controller = new AdmissionsRetrievalCheckController(service);

        // when
        var r = controller.check(new AdmissionsRetrievalCheckController.CheckRequest(List.of("인하대 수능최저", "합격할까요"), 2028));

        // then
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        var results = (List<AdmissionsRetrievalCheckController.CheckResult>) ((Map<String, Object>) r.getBody()).get("results");
        assertThat(results).extracting(AdmissionsRetrievalCheckController.CheckResult::evidence).containsExactly("근거A", "");
        assertThat(results.get(1).message()).contains("판단하지 않습니다");
        verify(service).retrieve("합격할까요", 2028);
    }

    @Test
    @DisplayName("given 질문이 없거나 100개를 넘으면 when 시험하면 then 400이고 검색하지 않는다")
    void check_rejectsEmptyOrTooMany() {
        // given
        var service = mock(AdmissionsChatService.class);
        var controller = new AdmissionsRetrievalCheckController(service);
        var tooMany = Collections.nCopies(AdmissionsRetrievalCheckController.MAX_QUESTIONS + 1, "질문");

        // when
        var empty = controller.check(new AdmissionsRetrievalCheckController.CheckRequest(List.of(), null));
        var over = controller.check(new AdmissionsRetrievalCheckController.CheckRequest(tooMany, null));

        // then
        assertThat(empty.getStatusCode().value()).isEqualTo(400);
        assertThat(over.getStatusCode().value()).isEqualTo(400);
        verifyNoInteractions(service);
    }
}
