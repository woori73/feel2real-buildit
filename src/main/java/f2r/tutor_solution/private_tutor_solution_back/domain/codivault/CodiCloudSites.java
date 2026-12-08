package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiCloudTask;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** The configured canonical host must match the vault site of the approved operation. */
@Component
@RequiredArgsConstructor
public class CodiCloudSites {
  private final Environment environment;

  public String host(CodiCloudTask task) {
    String key = task.name().toLowerCase(Locale.ROOT).replace('_', '-');
    String host = environment.getProperty("codi.cloud-browser." + key + "-host", "").strip().toLowerCase(Locale.ROOT);
    if (!task.siteCode().equals(CodiVaultSiteCode.fromHost(host)) || !host.matches("[a-z0-9.-]{1,100}")) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "이 사이트의 클라우드 설정을 확인해 주세요.");
    }
    return host;
  }
}
