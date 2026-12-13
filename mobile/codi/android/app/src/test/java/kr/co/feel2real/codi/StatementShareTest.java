package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import org.junit.Test;

public class StatementShareTest {
  @Test
  public void givenSharedDocument_whenReadingMime_thenPickTheStatementExtension() {
    // given & when & then
    assertEquals("xlsx", StatementShare.extension("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    assertEquals("xls", StatementShare.extension("application/vnd.ms-excel"));
    assertEquals("csv", StatementShare.extension("text/csv"));
    assertEquals("csv", StatementShare.extension("text/comma-separated-values"));
    assertEquals("pdf", StatementShare.extension("application/pdf"));
  }

  @Test
  public void givenOtherMedia_whenReadingMime_thenNotAStatement() {
    // given & when & then
    assertNull(StatementShare.extension("image/png"));
    assertNull(StatementShare.extension("text/plain"));
    assertNull(StatementShare.extension("application/octet-stream"));
    assertNull(StatementShare.extension(null));
  }
}
