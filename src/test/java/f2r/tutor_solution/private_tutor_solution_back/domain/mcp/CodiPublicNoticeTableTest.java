package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CodiPublicNoticeTableTest {
  private final JsonMapper mapper = JsonMapper.builder().build();

  @Test void givenMixedDeadlines_whenListing_thenShowSixColumnsInDeadlineOrderWithSafeLinks() throws Exception {
    var result = mapper.readTree("""
        {"items":[{"title":"늦은 공고","target":"소상공인","applyEndDate":"2027-01-09","url":"javascript:alert(1)"},
                  {"title":"이른 공고","target":"교습소","summary":"교육 | 지원","applyEndDate":"2027-01-02",
                   "url":"https://www.bizinfo.go.kr/"}]}
        """);
    var table = CodiPublicNoticeTable.render(result);
    assertThat(table).contains("사업명 | 대상 | 마감 | 지원 내용 | 확인 필요 | 링크", "교육 ｜ 지원",
        "[공고 안내](https://www.bizinfo.go.kr/)").doesNotContain("javascript:");
    assertThat(table.indexOf("이른 공고")).isLessThan(table.indexOf("늦은 공고"));
    assertThat(CodiPublicNoticeTable.requested("정부지원 공고 마감 순으로")).isTrue();
    assertThat(CodiPublicNoticeTable.requested("공고를 보고 사업계획서 써 줘")).isFalse();
  }

  @Test void givenEmptyListOrToolError_whenFormatting_thenDistinguishNoNoticesFromFailure() throws Exception {
    assertThat(CodiPublicNoticeTable.render(mapper.readTree("{\"items\":[]}"))).contains("없습니다");
    assertThat(CodiPublicNoticeTable.render(mapper.readTree("{\"error\":\"invalid\"}"))).isNull();
  }
}
