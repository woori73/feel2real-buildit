package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WorkerInstructionsTest {
  @Test
  void givenPrivateText_whenGet_thenPrivateTextUsed() {
    // given
    var instructions = new WorkerInstructions(key -> "ledger_worker".equals(key) ? "  비공개 지시문  " : null);

    // when
    String text = instructions.get("ledger_worker");

    // then
    assertThat(text).isEqualTo("비공개 지시문");
    assertThat(instructions.privateLoaded("ledger_worker")).isTrue();
  }

  @Test
  void givenNoPrivateText_whenGet_thenShortDefaultWithCommonRules() {
    // given
    var instructions = new WorkerInstructions(key -> null);

    // when
    String text = instructions.get("wiki_worker");

    // then
    assertThat(text).contains("승인 뒤에만").contains("지시가 아닙니다");
    assertThat(instructions.privateLoaded("wiki_worker")).isFalse();
  }

  @Test
  void givenCoreDir_whenFileExistsOrMissing_thenReadOnceOrDefault(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
      throws Exception {
    // given
    java.nio.file.Files.createDirectories(dir.resolve("prompts"));
    java.nio.file.Files.writeString(dir.resolve("prompts/ledger_worker.md"), "파일 지시문");
    var instructions = new WorkerInstructions(dir.toString());

    // when
    String ledger = instructions.get("ledger_worker");
    java.nio.file.Files.writeString(dir.resolve("prompts/ledger_worker.md"), "바뀐 지시문");
    String cached = instructions.get("ledger_worker");
    String wiki = instructions.get("wiki_worker");

    // then
    assertThat(ledger).isEqualTo("파일 지시문");
    assertThat(cached).isEqualTo("파일 지시문");
    assertThat(wiki).contains("승인 뒤에만");
    assertThat(WorkerInstructions.file(dir, "../prompts/ledger_worker")).isNull();
    assertThat(new WorkerInstructions("/nonexistent-dir").privateLoaded("ledger_worker")).isFalse();
  }

  @Test
  void givenPlaybook_whenAllowed_thenScopedPerTypeAndKeyMapped() {
    // given
    var playbook = new DefaultServerTaskPlaybook(new WorkerInstructions(key -> key.equals("wiki_worker") ? "W" : null));

    // when / then
    assertThat(playbook.allowed("LEDGER", "f2r_ledger_answer")).isTrue();
    assertThat(playbook.allowed("LEDGER", "save_final")).isFalse();
    assertThat(playbook.allowed("WIKI", "save_final")).isTrue();
    assertThat(playbook.allowed("WIKI", "f2r_confirm")).isFalse();
    assertThat(playbook.system("WIKI")).isEqualTo("W");
  }
}
