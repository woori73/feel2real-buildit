package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class CoordStatementFilesTest {

  static final class MovingClock extends Clock {
    Instant now = Instant.parse("2026-12-12T01:00:00Z");
    @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
    @Override public Clock withZone(java.time.ZoneId zone) { return this; }
    @Override public Instant instant() { return now; }
  }

  @Test
  void givenFileNames_whenExtension_thenOnlySpreadsheetsAndCsv() {
    // given & when & then
    assertThat(CoordStatementFiles.extension("statement-1.XLSX")).isEqualTo("xlsx");
    assertThat(CoordStatementFiles.extension("statement-2.xls")).isEqualTo("xls");
    assertThat(CoordStatementFiles.extension("statement-3.csv")).isEqualTo("csv");
    assertThat(CoordStatementFiles.extension("photo-1.jpg")).isNull();
    assertThat(CoordStatementFiles.extension("photo-2.pdf")).isNull();
    assertThat(CoordStatementFiles.extension(null)).isNull();
  }

  @Test
  void givenStagedFile_whenAnotherOwnerAsks_thenNotFound() {
    // given
    var files = new CoordStatementFiles(new MovingClock());
    var staged = files.stage(1L, "req-1", "csv", new byte[] {1, 2, 3});

    // when & then
    assertThat(files.find(1L, staged.fileId())).isSameAs(staged);
    assertThatThrownBy(() -> files.find(2L, staged.fileId())).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("다시 첨부");
  }

  @Test
  void givenStagedFile_whenTtlPasses_thenExpired() {
    // given
    var clock = new MovingClock();
    var files = new CoordStatementFiles(clock);
    var staged = files.stage(1L, "req-1", "csv", new byte[] {1});

    // when
    clock.now = clock.now.plus(Duration.ofMinutes(CoordStatementFiles.TTL_MINUTES));

    // then
    assertThatThrownBy(() -> files.find(1L, staged.fileId())).isInstanceOf(IllegalArgumentException.class);
    assertThat(files.forTurn(1L, "req-1")).isEmpty();
  }

  @Test
  void givenRetryOfSameTurn_whenStagingSameBytes_thenOneFileAndNoFileIdFindsLatest() {
    // given
    var files = new CoordStatementFiles(new MovingClock());
    var first = files.stage(1L, "req-1", "xlsx", new byte[] {9, 9});

    // when
    var again = files.stage(1L, "req-1", "xlsx", new byte[] {9, 9});
    var other = files.stage(1L, "req-2", "csv", new byte[] {7});

    // then
    assertThat(again).isSameAs(first);
    assertThat(files.forTurn(1L, "req-1")).containsExactly(first);
    assertThat(files.find(1L, null)).isSameAs(other);
  }

  @Test
  void givenOriginLabel_whenStaging_thenKeptAndShownInTurnNote() {
    // given
    var files = new CoordStatementFiles(new MovingClock());

    // when
    var owner = files.stage(1L, "req-1", "csv", new byte[] {1});
    var room = files.stage(1L, "req-1", "xlsx", new byte[] {2}, "비서방 #12 · 시험비서");
    String note = CoordStatementFiles.note(List.of(owner, room));

    // then
    assertThat(owner.origin()).isEqualTo(CoordStatementFiles.OWNER_ATTACHMENT);
    assertThat(room.origin()).isEqualTo("비서방 #12 · 시험비서");
    assertThat(note).contains(owner.fileId()).contains(room.fileId()).contains("비서방 #12 · 시험비서")
        .contains("f2r_ledger_file_prepare");
    assertThat(CoordStatementFiles.note(List.of())).isEmpty();
  }

  @Test
  void givenTooManyFiles_whenStaging_thenOldestDropped() {
    // given
    var files = new CoordStatementFiles(new MovingClock());
    var oldest = files.stage(1L, "req-0", "csv", new byte[] {0});

    // when
    for (int i = 1; i <= CoordStatementFiles.MAX_PER_OWNER; i++) files.stage(1L, "req-" + i, "csv", new byte[] {(byte) i});

    // then
    assertThatThrownBy(() -> files.find(1L, oldest.fileId())).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenOversizedOrEmptyFile_whenStaging_thenRejected() {
    // given
    var files = new CoordStatementFiles(new MovingClock());

    // when & then
    assertThatThrownBy(() -> files.stage(1L, "r", "csv", new byte[CoordStatementFiles.MAX_BYTES + 1]))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("10MB");
    assertThatThrownBy(() -> files.stage(1L, "r", "csv", new byte[0])).isInstanceOf(IllegalArgumentException.class);
  }
}
