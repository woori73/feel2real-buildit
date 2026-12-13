package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GithubPrivateRepoTest {
  @Test
  @DisplayName("given 공개 저장소 when 파일 올리기 then GitHub의 private 값을 확인하고 아무것도 보내지 않는다")
  void refusesPublicRepo() {
    // given
    FakeGitHub gh = new FakeGitHub();
    gh.privateRepos.put("owner/public-site", false);
    GithubPrivateRepo repo = new GithubPrivateRepo(gh);
    // when / then
    assertThatThrownBy(() -> repo.putFile("owner/public-site", "vault/backup.enc", new byte[] {1}, "m", "t"))
        .isInstanceOf(GithubPrivateRepo.Failure.class).hasMessage(GithubPrivateRepo.REASON_PUBLIC);
    assertThat(gh.calls).containsOnly("GET /repos/owner/public-site");
  }

  @Test
  @DisplayName("given 같은 내용이 이미 있음 when putFile then 다시 커밋하지 않는다")
  void skipsSameContent() {
    // given
    FakeGitHub gh = new FakeGitHub();
    gh.privateRepos.put("owner/worker", true);
    GithubPrivateRepo repo = new GithubPrivateRepo(gh);
    byte[] content = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);
    // when
    boolean first = repo.putFile("owner/worker", "vault/backup.enc", content, "m", "t");
    boolean second = repo.putFile("owner/worker", "vault/backup.enc", content, "m", "t");
    // then
    assertThat(first).isTrue();
    assertThat(second).isFalse();
    assertThat(gh.puts()).isEqualTo(1);
  }

  @Test
  @DisplayName("given GitHub 열쇠 없음 when secret 확인·지우기 then 이유 한 줄로 실패하고 호출하지 않는다")
  void noToken() {
    // given
    FakeGitHub gh = new FakeGitHub();
    GithubPrivateRepo repo = new GithubPrivateRepo(gh);
    // when / then
    assertThatThrownBy(() -> repo.secretUpdatedAt("owner/worker", "S", null)).hasMessage(GithubPrivateRepo.REASON_NO_TOKEN);
    assertThatThrownBy(() -> repo.deleteSecret("owner/worker", "S", " ")).hasMessage(GithubPrivateRepo.REASON_NO_TOKEN);
    assertThat(gh.calls).isEmpty();
  }

  @Test
  @DisplayName("given secret이 있음 when 변경 시각 확인 후 지우기 then 시각을 읽고 DELETE 한 번, 다시 확인하면 없음(null)")
  void secretMetadataAndDelete() {
    // given
    FakeGitHub gh = new FakeGitHub();
    gh.secretUpdatedAt.put("SOME_SECRET", "2026-12-11T03:00:00Z");
    GithubPrivateRepo repo = new GithubPrivateRepo(gh);
    // when
    Instant at = repo.secretUpdatedAt("owner/worker", "SOME_SECRET", "t");
    repo.deleteSecret("owner/worker", "SOME_SECRET", "t");
    // then
    assertThat(at).isEqualTo(Instant.parse("2026-12-11T03:00:00Z"));
    assertThat(gh.calls).contains("DELETE /repos/owner/worker/actions/secrets/SOME_SECRET");
    assertThat(repo.secretUpdatedAt("owner/worker", "SOME_SECRET", "t")).isNull();
    assertThat(gh.puts()).isZero();
  }

  @Test
  @DisplayName("given Secrets 권한 없는 열쇠(403) when secret 확인 then 권한 부족 이유로 실패한다")
  void secretPermissionMissing() {
    // given
    FakeGitHub gh = new FakeGitHub();
    gh.secretStatus = 403;
    // when / then
    assertThatThrownBy(() -> new GithubPrivateRepo(gh).secretUpdatedAt("owner/worker", "SOME_SECRET", "t"))
        .isInstanceOf(GithubPrivateRepo.Failure.class).hasMessage(GithubPrivateRepo.REASON_PERMISSION);
  }
}
