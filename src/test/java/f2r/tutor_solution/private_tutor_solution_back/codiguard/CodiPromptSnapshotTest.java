package f2r.tutor_solution.private_tutor_solution_back.codiguard;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * codi-guard 스냅샷을 만든다: 모델이 읽는 코디 글 전체를 build/codi-guard/snapshot.txt(또는 CODI_GUARD_OUT)에 쓴다.
 * 워크플로는 이 테스트를 PR head와 merge-base 양쪽에서 돌린 뒤 {@link CodiGuard}로 비교한다.
 * base 쪽은 아직 없는 클래스가 있을 수 있어 CODI_GUARD_LENIENT=true로 돌린다.
 */
class CodiPromptSnapshotTest {

  @Test
  void givenCodiPromptSources_whenBuildingSnapshot_thenEverySourceIsReadAndWritten() throws Exception {
    // given
    String target = System.getenv().getOrDefault("CODI_GUARD_OUT", "build/codi-guard/snapshot.txt");
    boolean lenient = "true".equals(System.getenv("CODI_GUARD_LENIENT"));

    // when
    var snapshot = CodiPromptSnapshot.build();
    Path out = Path.of(target);
    if (out.getParent() != null) Files.createDirectories(out.getParent());
    Files.writeString(out, snapshot.text(), StandardCharsets.UTF_8);

    // then
    var sections = CodiGuard.sections(snapshot.text());
    assertThat(sections).isNotEmpty();
    if (!lenient) {
      assertThat(snapshot.missing()).as("codi-guard가 읽지 못한 지시문 출처 — 이름이 바뀌었다면 CodiPromptSnapshot도 함께 고친다").isEmpty();
      assertThat(sections.keySet()).anyMatch(k -> k.contains("CodiMessages.system"))
          .anyMatch(k -> k.startsWith("owner | tool "))
          .anyMatch(k -> k.contains("StudentCodiPrompt.PERSONA"));
    }
  }
}
