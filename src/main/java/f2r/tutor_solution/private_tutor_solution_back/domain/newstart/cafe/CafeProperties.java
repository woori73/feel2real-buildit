package f2r.tutor_solution.private_tutor_solution_back.domain.newstart.cafe;

import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKey;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKeys;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import lombok.Getter;
import lombok.Setter;

/** 별도 네이버 앱. 기존 회원용 네이버 로그인의 권한·토큰 정책을 바꾸지 않는다. */
@Component
@ConfigurationProperties(prefix = "app.newstart.cafe")
@Getter
@Setter
public class CafeProperties {
  private boolean enabled = false;
  private String publicBaseUrl = "https://feel2real.co.kr";
  private String clientId = "";
  private String clientSecret = "";
  private String tokenKeyBase64 = "";

  /** 「열쇠 한곳」(금고) 값이 먼저, 없으면 설정값. */
  public String getClientId() {
    return ServiceKeys.lookup(ServiceKey.NEWSTART_CAFE_NAVER_CLIENT_ID, clientId);
  }

  public String getClientSecret() {
    return ServiceKeys.lookup(ServiceKey.NEWSTART_CAFE_NAVER_CLIENT_SECRET, clientSecret);
  }

  public String base() {
    return publicBaseUrl.replaceAll("/+$", "");
  }

  public String callback() {
    return base() + "/admin/newstart/cafe/callback";
  }
}
