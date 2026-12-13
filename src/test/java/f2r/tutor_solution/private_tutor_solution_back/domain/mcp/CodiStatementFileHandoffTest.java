package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStatementFiles;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class CodiStatementFileHandoffTest {
  @Test
  void givenRoomCsv_whenHandedOff_thenLedgerToolCanFindItByFileIdWithRoomOrigin() {
    // given
    var files = new CoordStatementFiles();
    var handoff = new CodiStatementFileHandoff(files);
    byte[] csv = "거래일자,적요,입금\n2026-12-01,수강료,330000\n".getBytes(StandardCharsets.UTF_8);

    // when
    String fileId = handoff.stage(7L, "room-3-301", "csv", csv, "비서방 #20 · 피클");

    // then
    var staged = files.find(7L, fileId);
    assertThat(staged.origin()).isEqualTo("비서방 #20 · 피클");
    assertThat(staged.bytes()).isEqualTo(csv);
    assertThat(staged.extension()).isEqualTo("csv");
  }
}
