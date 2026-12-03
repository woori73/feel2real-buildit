package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 공개 화면의 「코디로 상담하기」 안내(2026-12-03 원장 지적).
 * 방문자를 원장 전용 설정 화면(/mcp/connections)으로 보내지 않고, 커넥터 주소를 안내문에 직접 보여 준다.
 */
class CodiConsultCalloutTemplateContractTest {

  private static String read(String path) throws IOException {
    try (InputStream in = CodiConsultCalloutTemplateContractTest.class.getClassLoader().getResourceAsStream(path)) {
      assertThat(in).as(path).isNotNull();
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  @DisplayName("given 공개 상담 안내 조각 when 링크를 보면 then 내부 연결 관리 화면 링크가 없고 커넥터 주소를 직접 보여 준다")
  void givenConsultCallout_whenLinksRead_thenNoInternalConnectionsLink() throws IOException {
    // given
    String html = read("templates/fragments/_codi_consult.html");
    // when
    boolean linksInternalPage = html.contains("/mcp/connections");
    // then
    assertThat(linksInternalPage).isFalse();
    assertThat(html).contains("<code>https://feel2real.co.kr/mcp</code>", "href=\"/codi/consult\"");
  }
}
