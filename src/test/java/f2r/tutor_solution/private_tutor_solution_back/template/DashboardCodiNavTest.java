package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

class DashboardCodiNavTest {
  @Test
  void givenDashboardNav_whenFindingCodiLink_thenItOpensTheCodiStartPage() throws Exception {
    // given
    var html = Files.readString(Path.of("src/main/resources/templates/dashboard.html"));
    // when
    var link = Jsoup.parse(html).select("nav.ah-nav a").stream()
        .filter(a -> a.text().equals("F2R 코디")).findFirst().orElseThrow();
    // then
    assertThat(link.attr("href")).isEqualTo("/codi");
  }
}
