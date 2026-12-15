package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.EasyTuitionBillLinkRepository;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CoordMonthlyBillingTest {
  private final CoordIdentityRepository roster = mock(CoordIdentityRepository.class);
  private final EasyTuitionBillLinkRepository links = mock(EasyTuitionBillLinkRepository.class);
  private final CoordMonthlyBilling billing =
      new CoordMonthlyBilling(null, roster, null, null, links, null, null, null, null, null, null);
  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  void givenOverThreeHundredEnrolledStudents_whenDrafting_thenRejectBeforeLookingUpAnyAccount() {
    when(roster.monthlyRoster(eq(8L), eq("2026-12"), any()))
        .thenReturn(Collections.nCopies(301, null));
    var request = json.createObjectNode().put("month", "2026-12");
    assertThatThrownBy(() -> billing.draft(8, request))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("300");
    verifyNoInteractions(links);
  }

  @Test
  void givenSingleStudentAndAmount_whenDrafting_thenOnlyThatStudentGetsTheAmount() {
    // given
    var student = mock(CoordIdentityRepository.MonthlyRow.class);
    when(student.getStudentId()).thenReturn(11L);
    when(student.getName()).thenReturn("가명");
    when(student.getFee()).thenReturn(5000L);
    when(student.getPaymentId()).thenReturn(null);
    when(roster.monthlyRoster(eq(8L), eq("2026-12"), any(), eq(11L))).thenReturn(List.of(student));
    var args = json.createObjectNode().put("month", "2026-12").put("studentId", 11)
        .put("billedAmount", 1000).put("withLinks", false);

    // when
    var draft = json.valueToTree(billing.draft(8, args).plan());

    // then
    assertThat(draft.path("preview").size()).isOne();
    assertThat(draft.at("/preview/0/studentId").asLong()).isEqualTo(11L);
    assertThat(draft.at("/preview/0/amount").asLong()).isEqualTo(1000L);
    verify(roster, never()).monthlyRoster(anyLong(), anyString(), any());
  }

  @Test
  void givenStudentOutsideAcademyOrExistingDifferentBill_whenDrafting_thenRejectWithoutChangingScope() {
    // given
    var student = mock(CoordIdentityRepository.MonthlyRow.class);
    when(student.getPaymentId()).thenReturn(12L);
    when(student.getBilledAmount()).thenReturn(5000L);
    when(roster.monthlyRoster(eq(8L), eq("2026-12"), any(), eq(11L)))
        .thenReturn(List.of(), List.of(student));
    var args = json.createObjectNode().put("month", "2026-12").put("studentId", 11)
        .put("billedAmount", 1000).put("withLinks", false);

    // when / then
    assertThatThrownBy(() -> billing.draft(8, args)).hasMessageContaining("재원생");
    assertThatThrownBy(() -> billing.draft(8, args)).hasMessageContaining("다른 금액");
    var amountWithoutStudent = args.deepCopy();
    amountWithoutStudent.remove("studentId");
    assertThatThrownBy(() -> billing.draft(8, amountWithoutStudent)).hasMessageContaining("학생을 골라");
    verify(roster, never()).monthlyRoster(anyLong(), anyString(), any());
    verifyNoInteractions(links);
  }

  @Test
  void givenInvalidMonthOrDueDays_whenDrafting_thenRejectBeforeReadingTheRoster() {
    assertThatThrownBy(() -> billing.draft(8, json.createObjectNode().put("month", "2026-13")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("YYYY-MM");
    for (int days : new int[] {0, 61}) {
      assertThatThrownBy(
              () ->
                  billing.draft(
                      8, json.createObjectNode().put("month", "2026-12").put("dueDays", days)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("60");
    }
    verifyNoInteractions(roster, links);
  }
}
