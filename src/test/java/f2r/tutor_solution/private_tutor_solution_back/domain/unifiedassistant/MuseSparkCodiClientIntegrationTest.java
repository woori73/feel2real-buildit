package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.NewStartLlmProperties;
import java.net.http.HttpClient;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Explicitly opted-in provider check with a fictional notice and no school or student data. */
@EnabledIfEnvironmentVariable(named = "CODI_MUSE_LIVE_TEST", matches = "true")
class MuseSparkCodiClientIntegrationTest {
  @Test void givenAnonymousClosureDate_whenCallingContributor_thenReturnOneNoticeDraft() {
    var properties = new NewStartLlmProperties();
    var config = properties.getMeta();
    config.setApiKey(System.getenv("META_JIPJIGI_API_KEY"));
    config.setBaseUrl(System.getenv().getOrDefault("META_JIPJIGI_BASE_URL", config.getBaseUrl()));
    config.setModel(System.getenv().getOrDefault("META_JIPJIGI_MODEL", config.getModel()));
    try (var http = HttpClient.newHttpClient()) {
      var client = new MuseSparkCodiClient(http, new ObjectMapper(), properties);
      var draft = client.draftNotice(MuseSparkCodiClient.Topic.휴원, LocalDate.of(2030, 1, 7), null);
      assertThat(draft.name()).isEqualTo("save_parent_notice_draft");
      assertThat(draft.input().keySet()).containsExactlyInAnyOrder("title", "body");
    }
  }
}
