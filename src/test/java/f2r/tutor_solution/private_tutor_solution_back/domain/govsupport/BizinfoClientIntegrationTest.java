package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * 실제 기업마당 API 호출. BIZINFO_API_KEY가 없으면 건너뛴다.
 * 해외 클라우드에서는 기업마당이 접속을 끊으므로 국내 환경(운영 서버 등)에서만 의미가 있다.
 */
@EnabledIfEnvironmentVariable(named = "BIZINFO_API_KEY", matches = ".+")
@DisplayName("기업마당 실 API 호출(키가 있을 때만)")
class BizinfoClientIntegrationTest {

  @Test
  @DisplayName("given 실제 키 when 최근 공고 요청 then 파서가 jsonArray를 읽는다")
  void givenRealKey_whenFetchLatest_thenParsable() {
    // given
    var client = new BizinfoClient();
    String key = System.getenv("BIZINFO_API_KEY");

    // when
    var parsed = BizinfoParser.parse(client.fetchLatest(key));

    // then
    assertThat(parsed.success()).as(parsed.error()).isTrue();
    assertThat(parsed.notices()).isNotEmpty();
  }
}
