package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyGradingRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyGradingRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.ResultForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CoordGradingResultActionsTest {
  private final JsonMapper json = JsonMapper.builder().build();
  private final EasyGradingRecordRepository gradings = mock();
  private final EasyLessonRecordService records = mock();
  private final CoordStudentIdentity identities = mock();
  private final CoordGradingResultActions actions = new CoordGradingResultActions(gradings, records, identities);
  private final EasyGradingRecord row = mock();
  private final EasyStudent student = mock();
  private final Long bid = 3L, gid = 9L, sid = 11L;

  @BeforeEach void givenPendingRecord() {
    when(gradings.lockResult(bid, gid)).thenReturn(Optional.of(row));
    when(row.getGradingId()).thenReturn(gid);
    when(row.getStudent()).thenReturn(student);
    when(row.getGradedOn()).thenReturn(LocalDate.of(2026, 11, 20));
    when(row.getStatus()).thenReturn("PENDING");
    when(row.getSubjectArea()).thenReturn("문법");
    when(student.getStudentId()).thenReturn(sid);
    when(student.getName()).thenReturn("김가명");
    when(student.getGrade()).thenReturn((byte) 2);
    when(identities.describe(bid, student)).thenReturn(new CoordStudentIdentity.Candidate(sid, "김○명", 2, List.of("월요"), "ref"));
  }

  private JsonNode proposal() {
    var args = json.createObjectNode().put("totalCount", 10).put("feedback", " 복습 ");
    args.putArray("wrongItems").add(json.createObjectNode().put("no", "3"));
    return args;
  }

  @Test void givenPending_whenReviewed_thenNoMutationAndMaskedIdentityBeforeConfirm() {
    var review = actions.review(bid, gid, proposal());
    assertThat(review.existing()).isNull();
    assertThat(review.draft().aiTitle()).contains("김○명", "2학년", "월요", "문법", "2026-11-20", "9/10");
    assertThat(review.draft().toString()).doesNotContain("김가명");
    verifyNoInteractions(records);
    var done = actions.execute(CoordGradingResultActions.KIND, json.valueToTree(review.draft().plan()));
    assertThat(done).containsEntry("unchanged", false).containsEntry("gradingId", gid);
    verify(records).saveResult(bid, gid, new ResultForm(10, 9, List.of(new WrongItem("3", null, null)), "복습", "문법"));
  }

  @Test void givenOnlyFeedback_whenConfirmed_thenKeepsOptionalCountsEmpty() {
    var args = json.createObjectNode().put("feedback", "개념 확인");
    var draft = actions.review(bid, gid, args).draft();
    var done = actions.execute(CoordGradingResultActions.KIND, json.valueToTree(draft.plan()));
    assertThat(done).containsEntry("score", null).containsEntry("wrongCount", 0);
    verify(records).saveResult(bid, gid, new ResultForm(null, null, List.of(), "개념 확인", "문법"));
  }

  @Test void givenSameEffectiveResult_whenReviewedOrConfirmedInParallel_thenNoMutation() {
    var draft = actions.review(bid, gid, proposal()).draft();
    when(row.getStatus()).thenReturn("GRADED");
    when(row.getTotalCount()).thenReturn(10);
    when(row.getCorrectCount()).thenReturn(9);
    when(row.getFeedback()).thenReturn("복습");
    when(row.getWrongItems()).thenReturn("[{\"no\":\"3\"}]");
    assertThat(actions.review(bid, gid, proposal()).existing()).containsEntry("saved", true).containsEntry("unchanged", true);
    assertThat(actions.execute(CoordGradingResultActions.KIND, json.valueToTree(draft.plan()))).containsEntry("unchanged", true);
    verifyNoInteractions(records);
  }

  @Test void givenAnotherBusinessOrChangedRecord_whenReviewedOrConfirmed_thenCannotOverwrite() {
    assertThatThrownBy(() -> actions.review(12L, gid, proposal())).isInstanceOf(IllegalArgumentException.class);
    var plan = json.valueToTree(actions.review(bid, gid, proposal()).draft().plan());
    when(row.getFeedback()).thenReturn("원장 정정");
    assertThatThrownBy(() -> actions.execute(CoordGradingResultActions.KIND, plan)).hasMessageContaining("변경");
    when(row.getGradedOn()).thenReturn(LocalDate.of(2026, 11, 22));
    assertThatThrownBy(() -> actions.execute(CoordGradingResultActions.KIND, plan)).hasMessageContaining("대상");
    verifyNoInteractions(records);
  }
}
