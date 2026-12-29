package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * 부팅 때 「열쇠 한곳」 값을 한 번 읽어 환경변수보다 앞에 둔다(JWT_SECRET·토큰 잠금 열쇠·Google 로그인·결제 알림 확인값처럼
 * 부팅 때 묶이는 값). 금고에 없는 열쇠는 넣지 않으므로 그 열쇠는 지금처럼 환경변수를 쓴다.
 *
 * <ul>
 *   <li>DB 접속 정보와 금고 마스터 키(CODI_VAULT_KEY)는 환경에서 읽는다 — 금고를 열려면 먼저 있어야 한다.
 *   <li>표가 아직 없거나(첫 부팅, Flyway 전) DB·키가 없으면 조용히 건너뛴다. 값은 로그에 남기지 않는다.
 *   <li>로그인 서명 열쇠(JWT_SECRET)를 금고에서 쓰더라도 Wiki 연결 서명(app.wiki.identity-secret)은 서버 환경의 JWT_SECRET을
 *       그대로 쓴다. Wiki 서버가 같은 값을 /etc/f2r/env에서 따로 읽기 때문이다.
 *   <li>Google 로그인 ID·비밀이 둘 다 있으면 google-accounts 프로필을 켜고 두 등록(google, google-student)을 채운다.
 *   <li>카드 결제 단말기 번호·사업자번호가 둘 다 있으면 학원비 청구 링크와 카드 결제를 운영 주소로 켠다(원장 확정 2026-12-29).
 * </ul>
 */
public class VaultBootKeys implements EnvironmentPostProcessor, Ordered {
  public static final String SOURCE = "f2rServiceKeys";
  static final String GOOGLE_MARK = "f2r.vault.google-client";
  private static final Logger LOG = LoggerFactory.getLogger(VaultBootKeys.class);
  private static final Set<String> LOADED = ConcurrentHashMap.newKeySet();
  private static final String CALLBACK = "https://feel2real.co.kr/login/oauth2/code/";

  @Override
  public int getOrder() {
    return Ordered.LOWEST_PRECEDENCE;
  }

  /** 이번 부팅에서 금고 값을 실제로 쓰고 있는 열쇠인지(화면의 「적용 중」/「다음 재시작 때 적용」). */
  static boolean loaded(String keyName) {
    return LOADED.contains(keyName);
  }

  @Override
  public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
    if (!environment.getProperty("f2r.vault.boot-keys.enabled", Boolean.class, true)) return;
    String master = environment.getProperty("codi.vault.key-base64", environment.getProperty("CODI_VAULT_KEY", ""));
    String url = environment.getProperty("spring.datasource.url", "");
    if (master.isBlank() || url.isBlank() || !url.startsWith("jdbc:mysql")) return;
    Map<String, String> values;
    try {
      values = read(url, environment.getProperty("spring.datasource.username", ""),
          environment.getProperty("spring.datasource.password", ""), new CodiVaultCipher(master));
    } catch (Exception e) {
      LOG.warn("vault boot keys skipped reason={}", e.getClass().getSimpleName());
      return;
    }
    Map<String, Object> props = properties(values, environment.getProperty("JWT_SECRET"),
        environment.getProperty("app.wiki.identity-secret"));
    if (props.isEmpty()) return;
    environment.getPropertySources().addFirst(new MapPropertySource(SOURCE, props));
    if (props.containsKey(GOOGLE_MARK)) environment.addActiveProfile("google-accounts");
    LOADED.addAll(values.keySet());
    LOG.info("vault boot keys loaded count={}", values.size());
  }

  /** 봉인된 줄을 연다. 열리지 않는 줄은 건너뛴다(그 열쇠는 환경변수). */
  static Map<String, String> read(String url, String user, String password, CodiVaultCipher cipher) throws Exception {
    Properties info = new Properties();
    info.setProperty("user", user);
    info.setProperty("password", password);
    info.setProperty("connectTimeout", "5000");
    info.setProperty("socketTimeout", "5000");
    Map<String, String> values = new LinkedHashMap<>();
    try (Connection c = DriverManager.getConnection(url, info);
         PreparedStatement s = c.prepareStatement("SELECT key_name, cipher_text FROM service_keys WHERE cipher_text IS NOT NULL");
         ResultSet r = s.executeQuery()) {
      while (r.next()) {
        String name = r.getString(1);
        try {
          ServiceKey key = ServiceKey.valueOf(name);
          values.put(key.name(), new String(cipher.open(r.getString(2), ServiceKeySecret.aad(name)), StandardCharsets.UTF_8));
        } catch (RuntimeException ignored) {
          // 모르는 이름이거나 열리지 않음 — 그 열쇠는 환경변수로.
        }
      }
    }
    return values;
  }

  /** 금고 값 → 환경변수 이름의 속성. 파일 경로형(ChatGPT) 열쇠는 넣지 않는다. */
  static Map<String, Object> properties(Map<String, String> values, String envJwt, String wikiSecret) {
    Map<String, Object> props = new HashMap<>();
    values.forEach((name, value) -> {
      ServiceKey key = ServiceKey.valueOf(name);
      for (String env : key.envNames()) props.put(env, value);
    });
    if (values.containsKey("JWT_SECRET") && (wikiSecret == null || wikiSecret.isBlank())
        && envJwt != null && !envJwt.isBlank()) {
      props.put("app.wiki.identity-secret", envJwt);
    }
    if (values.containsKey("KICC_VAN_TID") && values.containsKey("KICC_BUSS_NO")) {
      props.put("kicc.enabled", "true");
      props.put("kicc.base-url", "https://api.kicc.co.kr");
      props.put("app.payment.enabled", "true"); // 카드 단추가 있는 청구 링크 화면
    }
    String id = values.get("GOOGLE_CLIENT_ID");
    String secret = values.get("GOOGLE_CLIENT_SECRET");
    if (id != null && secret != null) {
      String prefix = "spring.security.oauth2.client.registration.";
      for (String reg : Set.of("google", "google-student")) {
        props.put(prefix + reg + ".provider", "google");
        props.put(prefix + reg + ".client-id", id);
        props.put(prefix + reg + ".client-secret", secret);
        props.put(prefix + reg + ".scope", reg.equals("google") ? "openid,email,profile" : "openid,email");
        props.put(prefix + reg + ".redirect-uri", CALLBACK + reg);
      }
      props.put(GOOGLE_MARK, "true");
    }
    return props;
  }
}
