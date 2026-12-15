package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * 2026-12-15 운영 실사용 회귀: 「셋에게 물어봐」 승인 카드를 누를 때마다 409.
 * 코드의 길(RELAY)을 DB 검사 조건(V1231: HELPER·HANDOFF)이 받지 않아 codi_ask_answers 저장이 막혔다.
 * 마지막으로 정의된 ck_codi_ask_answer_route가 코드의 모든 길을 받는지 본다.
 */
class CodiAskRouteMigrationTest {
  private static final Pattern VERSION = Pattern.compile("^V(\\d+)__.*\\.sql$");
  private static final Pattern CHECK =
      Pattern.compile("ck_codi_ask_answer_route\\s+CHECK\\s*\\(\\s*route\\s+IN\\s*\\(([^)]*)\\)", Pattern.CASE_INSENSITIVE);

  @Test
  void givenMigrations_whenReadingLatestRouteCheck_thenEveryCodeRouteIsAllowed() throws Exception {
    // given
    Path dir = Path.of("src/main/resources/db/migration");
    var files = Files.list(dir)
        .filter(f -> VERSION.matcher(f.getFileName().toString()).matches())
        .sorted(Comparator.comparingInt(f -> version(f.getFileName().toString())))
        .toList();
    // when
    String allowed = null;
    for (var file : files) {
      Matcher m = CHECK.matcher(Files.readString(file, StandardCharsets.UTF_8));
      while (m.find()) allowed = m.group(1);
    }
    // then
    assertThat(allowed).as("ck_codi_ask_answer_route 정의").isNotNull();
    for (var route : CodiAskAnswer.Route.values())
      assertThat(allowed).as("검사 조건이 받는 길").contains("'" + route.name() + "'");
    assertThat(Arrays.stream(CodiAskAnswer.Route.values()).mapToInt(r -> r.name().length()).max().orElse(0))
        .as("route VARCHAR(8)").isLessThanOrEqualTo(8);
  }

  private static int version(String name) {
    var m = VERSION.matcher(name);
    return m.matches() ? Integer.parseInt(m.group(1)) : -1;
  }
}
