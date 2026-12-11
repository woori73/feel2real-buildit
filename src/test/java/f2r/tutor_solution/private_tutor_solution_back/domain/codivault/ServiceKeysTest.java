package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.NewStartLlmProperties;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

class ServiceKeysTest {
  static final String FAKE_VALUE = "fake-openrouter-value-123456";
  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "owner", "ADMIN", null);
  static final AuthenticatedPrincipal TUTOR = new AuthenticatedPrincipal(2L, "tutor", "TUTOR", null);

  final Map<String, ServiceKeySecret> table = new HashMap<>();
  final Map<String, String> env = new HashMap<>();
  final FakeGitHub fakeGitHub = new FakeGitHub();
  ServiceKeySecretRepository repository;
  ServiceKeys keys;

  @BeforeEach
  void setUp() {
    repository = mock(ServiceKeySecretRepository.class);
    when(repository.findById(anyString())).thenAnswer(a -> Optional.ofNullable(table.get((String) a.getArgument(0))));
    when(repository.save(any(ServiceKeySecret.class))).thenAnswer(a -> {
      ServiceKeySecret s = a.getArgument(0);
      table.put(s.getKeyName(), s);
      return s;
    });
    keys = new ServiceKeys(repository, new CodiVaultCipher(CodiVaultCipherTest.TEST_KEY), new GithubPrivateRepo(fakeGitHub),
        "owner/private-worker", env::get, Clock.fixed(Instant.parse("2026-12-11T01:00:00Z"), ZoneId.of("Asia/Seoul")));
    keys.register();
  }

  @AfterEach
  void tearDown() {
    keys.unregister();
  }

  @Test
  @DisplayName("given 금고에 값이 있음 when lookup then 금고 값이 환경변수 값을 이긴다")
  void vaultWinsOverEnv() {
    // given
    keys.save(ADMIN, "OPENROUTER_API_KEY", FAKE_VALUE);
    // when
    String value = ServiceKeys.lookup(ServiceKey.OPENROUTER_API_KEY, "env-value");
    // then
    assertThat(value).isEqualTo(FAKE_VALUE);
  }

  @Test
  @DisplayName("given 금고가 비어 있음 when lookup then 환경변수 값을 그대로 쓴다")
  void emptyVaultFallsBackToEnv() {
    // given: 아무것도 넣지 않음
    // when
    String value = ServiceKeys.lookup(ServiceKey.OPENROUTER_API_KEY, "env-value");
    // then
    assertThat(value).isEqualTo("env-value");
  }

  @Test
  @DisplayName("given 넣었다가 지움 when lookup then 다시 환경변수로 돌아가고 바꾼 날은 남는다")
  void clearedFallsBackToEnv() {
    // given
    keys.save(ADMIN, "OPENROUTER_API_KEY", FAKE_VALUE);
    // when
    ServiceKeys.Row row = keys.clear(ADMIN, "OPENROUTER_API_KEY");
    // then
    assertThat(ServiceKeys.lookup(ServiceKey.OPENROUTER_API_KEY, "env-value")).isEqualTo("env-value");
    assertThat(row.status()).isEqualTo("EMPTY");
    assertThat(row.updatedAt()).isNotNull();
  }

  @Test
  @DisplayName("given 값을 넣음 when DB 줄을 보면 then 평문은 없고 AES-GCM 암호문만 있다")
  void storedOnlyAsCiphertext() {
    // when
    keys.save(ADMIN, "OPENROUTER_API_KEY", FAKE_VALUE);
    // then
    String stored = table.get("OPENROUTER_API_KEY").getCipherText();
    assertThat(stored).isNotBlank().doesNotContain(FAKE_VALUE);
    assertThat(new String(java.util.Base64.getDecoder().decode(stored), java.nio.charset.StandardCharsets.ISO_8859_1))
        .doesNotContain(FAKE_VALUE);
  }

  @Test
  @DisplayName("given 관리자가 아님 when 목록·넣기·지우기 then 모두 거절된다")
  void nonAdminDenied() {
    // when / then
    assertThatThrownBy(() -> keys.rows(TUTOR)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> keys.save(TUTOR, "OPENROUTER_API_KEY", FAKE_VALUE)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> keys.clear(TUTOR, "OPENROUTER_API_KEY")).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> keys.rows(null)).isInstanceOf(AccessDeniedException.class);
    assertThat(table).isEmpty();
  }

  @Test
  @DisplayName("given 값을 넣음 when 목록·저장 응답을 JSON으로 만들면 then 값은 어디에도 없고 「넣음」만 보인다")
  void apiNeverReturnsValue() {
    // given
    env.put("NVIDIA_API_KEY", "env-nvidia-value");
    // when
    ServiceKeys.Row saved = keys.save(ADMIN, "OPENROUTER_API_KEY", FAKE_VALUE);
    String json = JsonMapper.builder().build().writeValueAsString(Map.of("saved", saved, "rows", keys.rows(ADMIN)));
    // then
    assertThat(json).doesNotContain(FAKE_VALUE).doesNotContain("env-nvidia-value");
    assertThat(saved.statusLabel()).isEqualTo("넣음");
    assertThat(keys.rows(ADMIN)).filteredOn(r -> r.name().equals("NVIDIA_API_KEY")).first()
        .extracting(ServiceKeys.Row::statusLabel).isEqualTo("비어 있음 — 서버 설정 사용 중");
    assertThat(keys.rows(ADMIN)).filteredOn(r -> r.name().equals("META_VISION_API_KEY")).first()
        .extracting(ServiceKeys.Row::statusLabel).isEqualTo("비어 있음");
  }

  @Test
  @DisplayName("given OpenRouter 클라이언트 설정 when 금고 값을 넣고 바꾸면 then 재시작 없이 다음 호출부터 새 값을 쓴다")
  void keyChangeTakesEffectWithoutRestart() {
    // given
    NewStartLlmProperties.OpenRouter config = new NewStartLlmProperties.OpenRouter();
    config.setApiKey("env-value");
    assertThat(config.getApiKey()).isEqualTo("env-value");
    // when
    keys.save(ADMIN, "OPENROUTER_API_KEY", "fake-first");
    String first = config.getApiKey();
    keys.save(ADMIN, "OPENROUTER_API_KEY", "fake-second");
    String second = config.getApiKey();
    // then
    assertThat(first).isEqualTo("fake-first");
    assertThat(second).isEqualTo("fake-second");
  }

  @Test
  @DisplayName("given 줄바꿈이 든 값·빈 값·모르는 이름 when 넣기 then 저장하지 않는다")
  void rejectsBadInput() {
    assertThatThrownBy(() -> keys.save(ADMIN, "OPENROUTER_API_KEY", " ")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> keys.save(ADMIN, "OPENROUTER_API_KEY", "a\nb")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> keys.save(ADMIN, "DB_PASSWORD", "x")).isInstanceOf(IllegalArgumentException.class);
    assertThat(table).isEmpty();
  }

  @Test
  @DisplayName("given GitHub 전용 열쇠 when 넣기 then 비공개 작업자 저장소 secret으로 보내고 상태를 남긴다")
  void githubSecretSyncedToPrivateRepo() {
    // given
    fakeGitHub.privateRepos.put("owner/private-worker", true);
    fakeGitHub.publicKey = GithubPrivateRepoTest.publicKey();
    keys.save(ADMIN, "F2R_WORKER_GITHUB_TOKEN", "fake-github-token-123456");
    // when
    ServiceKeys.Row row = keys.save(ADMIN, "CLAUDE_CODE_OAUTH_TOKEN", "fake-claude-token-123456");
    // then
    assertThat(row.note()).isEqualTo("GitHub에 넣음");
    assertThat(fakeGitHub.calls).contains("PUT /repos/owner/private-worker/actions/secrets/CLAUDE_CODE_OAUTH_TOKEN");
    assertThat(fakeGitHub.secretBodies.get("CLAUDE_CODE_OAUTH_TOKEN")).doesNotContain("fake-claude-token");
  }

  @Test
  @DisplayName("given 작업자 저장소가 공개 when GitHub 전용 열쇠 넣기 then secret을 보내지 않고 이유를 남긴다")
  void githubSecretRefusedForPublicRepo() {
    // given
    fakeGitHub.privateRepos.put("owner/private-worker", false);
    env.put("F2R_WORKER_DISPATCH_TOKEN", "fake-env-token");
    // when
    ServiceKeys.Row row = keys.save(ADMIN, "CLAUDE_CODE_OAUTH_TOKEN", "fake-claude-token-123456");
    // then
    assertThat(row.note()).isEqualTo(GithubPrivateRepo.REASON_PUBLIC);
    assertThat(fakeGitHub.puts()).isZero();
  }
}
