package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("기업마당 응답 파서 — fixture로만 검증(클라우드에서 실 API 접속 불가)")
class BizinfoParserTest {

  private static String fixture() throws Exception {
    try (InputStream in = BizinfoParserTest.class.getResourceAsStream("/govsupport/bizinfo-sample.json")) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  @DisplayName("given 정상 JSON fixture when 파싱 then 필드 매핑·HTML 제거·상대 URL을 절대 URL로")
  void givenFixture_whenParse_thenMapsFields() throws Exception {
    // given
    String body = fixture();

    // when
    var parsed = BizinfoParser.parse(body);

    // then
    assertThat(parsed.success()).isTrue();
    assertThat(parsed.notices()).hasSize(2);
    var first = parsed.notices().get(0);
    assertThat(first.externalId()).isEqualTo("PBLN_000000000110001");
    assertThat(first.title()).isEqualTo("2027년 소상공인 경영안정 바우처 지원사업 공고");
    assertThat(first.url()).isEqualTo(
        "https://www.bizinfo.go.kr/web/lay1/bbs/S1T122C128/AS/74/view.do?pblancId=PBLN_000000000110001");
    assertThat(first.ministry()).isEqualTo("중소벤처기업부");
    assertThat(first.agency()).isEqualTo("소상공인시장진흥공단");
    assertThat(first.applyPeriodText()).isEqualTo("2026-12-01 ~ 2026-12-18");
    assertThat(first.applyEndDate()).isEqualTo(LocalDate.of(2026, 12, 18));
    assertThat(first.targetText()).isEqualTo("소상공인(교습소·학원 포함)");
    assertThat(first.summaryText()).isEqualTo("경영안정 바우처를 지원합니다. 공과금·보험료 사용").doesNotContain("<");
    assertThat(first.field()).isEqualTo("경영");
    assertThat(first.hashtags()).isEqualTo("소상공인,경영안정,전국");
    assertThat(first.postedAt()).isEqualTo(LocalDateTime.of(2026, 11, 28, 10, 22, 33));
    var second = parsed.notices().get(1);
    assertThat(second.url()).startsWith("https://www.bizinfo.go.kr/web/");
    assertThat(second.applyEndDate()).isNull();
    assertThat(second.postedAt()).isEqualTo(LocalDateTime.of(2026, 11, 27, 0, 0));
  }

  @Test
  @DisplayName("given 모르는 필드가 섞인 항목 when 파싱 then 무시하고 성공")
  void givenUnknownFields_whenParse_thenIgnored() {
    // given
    String body = "{\"jsonArray\":[{\"pblancId\":\"P1\",\"pblancNm\":\"제목\",\"newField\":{\"x\":1},\"etc\":[1,2]}],\"extra\":true}";

    // when
    var parsed = BizinfoParser.parse(body);

    // then
    assertThat(parsed.success()).isTrue();
    assertThat(parsed.notices()).singleElement().satisfies(n -> {
      assertThat(n.externalId()).isEqualTo("P1");
      assertThat(n.url()).isNull();
      assertThat(n.summaryText()).isNull();
    });
  }

  @Test
  @DisplayName("given 깨진 JSON when 파싱 then 실패 결과")
  void givenBrokenJson_whenParse_thenFailed() {
    // given
    String body = "{\"jsonArray\": [ {\"pblancId\": ";

    // when
    var parsed = BizinfoParser.parse(body);

    // then
    assertThat(parsed.success()).isFalse();
    assertThat(parsed.notices()).isEmpty();
  }

  @Test
  @DisplayName("given jsonArray가 배열이 아닌 응답(오류 응답 등) when 파싱 then 실패 결과")
  void givenUnexpectedShape_whenParse_thenFailed() {
    // given
    String body = "{\"reqErr\":\"인증키 오류\"}";

    // when
    var parsed = BizinfoParser.parse(body);

    // then
    assertThat(parsed.success()).isFalse();
    assertThat(parsed.error()).contains("jsonArray");
  }

  @Test
  @DisplayName("given 날짜 범위 when 마감일 파싱 then 끝 날짜")
  void givenRange_whenApplyEndDate_thenLastDate() {
    // given
    String dashed = "2026-12-01 ~ 2026-12-18";
    String compact = "20261201 ~ 20261218";

    // when
    LocalDate a = BizinfoParser.applyEndDate(dashed);
    LocalDate b = BizinfoParser.applyEndDate(compact);

    // then
    assertThat(a).isEqualTo(LocalDate.of(2026, 12, 18));
    assertThat(b).isEqualTo(LocalDate.of(2026, 12, 18));
  }

  @Test
  @DisplayName("given 상시·예산 소진 시·null when 마감일 파싱 then null")
  void givenNoDate_whenApplyEndDate_thenNull() {
    // given
    String always = "상시";
    String budget = "예산 소진 시";

    // when
    LocalDate a = BizinfoParser.applyEndDate(always);
    LocalDate b = BizinfoParser.applyEndDate(budget);
    LocalDate c = BizinfoParser.applyEndDate(null);

    // then
    assertThat(a).isNull();
    assertThat(b).isNull();
    assertThat(c).isNull();
  }

  @Test
  @DisplayName("given 2,000자를 넘는 HTML 요약 when 요약 정리 then 태그 없이 2,000자")
  void givenLongHtml_whenSummary_thenCut() {
    // given
    String html = "<div>" + "가".repeat(2500) + "</div>";

    // when
    String summary = BizinfoParser.summary(html);

    // then
    assertThat(summary).hasSize(BizinfoParser.SUMMARY_MAX).doesNotContain("<");
  }

  @Test
  @DisplayName("given 슬래시 없는 상대 주소·절대 주소·null when 절대 URL then 사이트 주소를 붙이거나 그대로")
  void givenUrls_whenAbsoluteUrl_thenNormalized() {
    // given
    String relative = "web/view.do?id=1";
    String absolute = "https://example.org/a";

    // when / then
    assertThat(BizinfoParser.absoluteUrl(relative)).isEqualTo("https://www.bizinfo.go.kr/web/view.do?id=1");
    assertThat(BizinfoParser.absoluteUrl(absolute)).isEqualTo(absolute);
    assertThat(BizinfoParser.absoluteUrl(null)).isNull();
  }

  @Test
  @DisplayName("given 등록 시각 문자열 when 파싱 then 초 단위·날짜만·모름 처리")
  void givenPostedAt_whenParse_thenLenient() {
    // given / when / then
    assertThat(BizinfoParser.postedAt("2026-11-28 10:22:33.0")).isEqualTo(LocalDateTime.of(2026, 11, 28, 10, 22, 33));
    assertThat(BizinfoParser.postedAt("2026-11-28")).isEqualTo(LocalDateTime.of(2026, 11, 28, 0, 0));
    assertThat(BizinfoParser.postedAt("어제")).isNull();
  }
}
