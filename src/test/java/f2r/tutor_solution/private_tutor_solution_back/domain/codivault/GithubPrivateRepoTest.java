package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goterl.lazysodium.interfaces.Box;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GithubPrivateRepoTest {
  private static final byte[] PK = new byte[Box.PUBLICKEYBYTES];
  private static final byte[] SK = new byte[Box.SECRETKEYBYTES];

  static {
    GithubPrivateRepo.Sodium.BOX.cryptoBoxKeypair(PK, SK);
  }

  static String publicKey() {
    return Base64.getEncoder().encodeToString(PK);
  }

  @Test
  @DisplayName("given 비공개 저장소 when syncToGithub then 저장소 공개키로 봉인한 값만 보내고 GitHub 쪽 열쇠로만 열린다")
  void syncSealsForPrivateRepo() throws Exception {
    // given
    FakeGitHub gh = new FakeGitHub();
    gh.privateRepos.put("owner/worker", true);
    gh.publicKey = publicKey();
    // when
    String reason = new GithubPrivateRepo(gh).syncToGithub("owner/worker", "SOME_SECRET", "fake-secret-value", "t");
    // then
    assertThat(reason).isNull();
    String body = gh.secretBodies.get("SOME_SECRET");
    assertThat(body).doesNotContain("fake-secret-value");
    byte[] sealed = Base64.getDecoder().decode(FakeGitHub.JSON.readTree(body).path("encrypted_value").asText());
    byte[] opened = new byte[sealed.length - Box.SEALBYTES];
    assertThat(GithubPrivateRepo.Sodium.BOX.cryptoBoxSealOpen(opened, sealed, sealed.length, PK, SK)).isTrue();
    assertThat(new String(opened, StandardCharsets.UTF_8)).isEqualTo("fake-secret-value");
  }

  @Test
  @DisplayName("given 공개 저장소 when secret 넣기·파일 올리기 then GitHub의 private 값을 확인하고 아무것도 보내지 않는다")
  void refusesPublicRepo() {
    // given
    FakeGitHub gh = new FakeGitHub();
    gh.privateRepos.put("owner/public-site", false);
    GithubPrivateRepo repo = new GithubPrivateRepo(gh);
    // when
    String reason = repo.syncToGithub("owner/public-site", "SOME_SECRET", "fake", "t");
    // then
    assertThat(reason).isEqualTo(GithubPrivateRepo.REASON_PUBLIC);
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
  @DisplayName("given GitHub 열쇠 없음 when 넣기 then 이유 한 줄을 돌려주고 호출하지 않는다")
  void noToken() {
    FakeGitHub gh = new FakeGitHub();
    assertThat(new GithubPrivateRepo(gh).syncToGithub("owner/worker", "S", "v", null)).isEqualTo(GithubPrivateRepo.REASON_NO_TOKEN);
    assertThat(gh.calls).isEmpty();
  }
}
