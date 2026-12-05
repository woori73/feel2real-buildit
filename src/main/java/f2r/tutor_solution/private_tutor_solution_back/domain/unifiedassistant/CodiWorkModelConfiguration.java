package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.NewStartLlmProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Configuration(proxyBeanMethods = false)
class CodiWorkModelConfiguration {
  @Bean
  @Primary
  CodiAgentModel codiWorkModel(@Value("${buildit.codi-app.engine:muse}") String engine, NewStartLlmProperties properties) {
    var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    return new MuseSparkCodiAgentModel(engine, new MuseSparkCodiClient(http, new ObjectMapper(), properties));
  }

  // The text engine becoming available must not enable the previous vision provider.
  @Bean
  @Primary
  CodiGradingVision.Model pendingCodiGradingModel() {
    return (photos, key) -> {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "사진 채점은 준비 중입니다.");
    };
  }
}
