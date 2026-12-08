package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

class CodiCloudWorkPageTest {
  @Test
  void givenAnOwnedCardUsageResult_whenDownloadingCsv_thenItContainsOnlyTheRequestedMonthTotals() {
    // given
    var jobs = mock(CodiCloudJobs.class);
    var access = mock(CodiAppAccess.class);
    var owner = new AuthenticatedPrincipal(4L, "fixture-owner", "TUTOR");
    var id = UUID.randomUUID();
    var result = JsonMapper.builder().build().createObjectNode().put("from", "2026-12-01")
        .put("through", "2026-12-08").put("total", 12_000).put("count", 2);
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(jobs.status(owner, 12L, id.toString())).thenReturn(new CodiCloudJobs.OwnerStatus("completed", "집계", result));
    var page = new CodiCloudWorkPage(jobs, access);
    var response = new MockHttpServletResponse();

    // when
    var file = page.csv(owner, id, response);

    // then
    assertThat(file.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("codi-card-usage.csv");
    assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
    assertThat(file.getBody()).isEqualTo("\uFEFF시작일,종료일,합계(원),건수\n2026-12-01,2026-12-08,12000,2\n");
    result.remove("count");
    assertThatThrownBy(() -> page.csv(owner, id, response)).isInstanceOf(ResponseStatusException.class);
  }
}
