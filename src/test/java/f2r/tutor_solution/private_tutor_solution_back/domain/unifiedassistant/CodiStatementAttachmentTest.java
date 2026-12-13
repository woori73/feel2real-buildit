package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStatementFiles;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.image.ImageSanitizer;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** 대화 첨부 중 거래내역 파일(엑셀·CSV)은 그림으로 읽지 않고 올린 사람 앞으로 맡겨 둔다. */
class CodiStatementAttachmentTest {

  static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(1L, "owner", "TUTOR");

  CodiWorkAgentController controller;
  CoordStatementFiles files;
  CodiWorkAgent.Request body;

  @BeforeEach
  void setUp() {
    controller = new CodiWorkAgentController(mock(CodiAgentConversation.class), mock(ImageSanitizer.class),
        mock(CodiAppAccess.class));
    files = new CoordStatementFiles();
    ReflectionTestUtils.setField(controller, "statementFiles", files);
    body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "장부에 넣어줘", null, null, null,
        null, null, null, null, null);
  }

  @Test
  void givenOnlyStatementFiles_whenSplittingAttachments_thenNoPhotosAndFilesStagedForThisTurn() {
    // given
    var csv = new MockMultipartFile("photos", "statement-1.csv", "text/csv", "거래일자,출금,입금\n".getBytes());
    var xlsx = new MockMultipartFile("photos", "statement-2.xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[] {'P', 'K', 3, 4});

    // when
    var photos = controller.attachments(OWNER, body, List.of(csv, xlsx));

    // then
    assertThat(photos).isNull();
    var staged = files.forTurn(1L, body.requestId().toString());
    assertThat(staged).extracting(CoordStatementFiles.Staged::extension).containsExactly("csv", "xlsx");
    assertThat(staged).allMatch(s -> CoordStatementFiles.OWNER_ATTACHMENT.equals(s.origin()));
  }

  @Test
  void givenOversizedStatement_whenSplittingAttachments_thenPayloadTooLarge() {
    // given
    var big = new MockMultipartFile("photos", "statement-1.csv", "text/csv", new byte[CoordStatementFiles.MAX_BYTES + 1]);

    // when & then
    assertThatThrownBy(() -> controller.attachments(OWNER, body, List.of(big)))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("10MB");
  }

  @Test
  void givenNoUsableFile_whenSplittingAttachments_thenRejectedAsBefore() {
    // given
    var empty = new MockMultipartFile("photos", "photo-1.jpg", "image/jpeg", new byte[0]);

    // when & then
    assertThatThrownBy(() -> controller.attachments(OWNER, body, List.of(empty)))
        .isInstanceOf(ResponseStatusException.class);
    assertThat(files.forTurn(1L, body.requestId().toString())).isEmpty();
  }
}
