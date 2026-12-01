package f2r.tutor_solution.private_tutor_solution_back.domain.academy;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("V1151 — eduholic 홈페이지 연락처만 옛 번호일 때 새 번호로")
class EduholicContactPhoneMigrationTest {

  static final Path SQL = Path.of("src/main/resources/db/migration/V1151__update_eduholic_contact_phone.sql");

  @Test
  @DisplayName("given V1151 when 읽으면 then 공개본·작업본의 businessInfo.phone만, eduholic·옛 번호 조건으로 바꾼다")
  void updatesOnlyEduholicPhoneGuardedByOldValue() throws Exception {
    // given
    String sql = Files.readString(SQL);
    String body = sql.lines().filter(l -> !l.strip().startsWith("--")).reduce("", (a, b) -> a + "\n" + b);

    // when
    long updates = body.split("(?i)\\bUPDATE\\b", -1).length - 1;

    // then
    assertThat(updates).isEqualTo(2);
    assertThat(body).contains("UPDATE academies", "UPDATE academy_working_copy");
    assertThat(body.split("'\\$\\.businessInfo\\.phone', '010-8507-1453'", -1)).hasSize(3);
    assertThat(body.split("= '02-6324-1453'", -1)).hasSize(3);
    assertThat(body.split("handle = 'eduholic'", -1)).hasSize(3);
    assertThat(body).doesNotContainIgnoringCase("DELETE").doesNotContainIgnoringCase("DROP")
        .doesNotContain("base_fingerprint =");
  }
}
