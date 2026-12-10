package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyGradingRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyGradingRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.util.List;
import org.junit.jupiter.api.Test;

class CodiGreetingTest {
  @Test void givenRecentWrongAnswers_whenGreeting_thenUseTopicsAndActualPendingCount() {
    var record = EasyGradingRecord.builder().wrongItems("[{\"topic\":\"문법\"},{\"topic\":\"문법\"}]").build();
    var greeting = CodiGreeting.compose(List.of("오늘 수업 2개", "채점 기다리는 답지 1건"), List.of(record));
    assertThat(greeting.lines()).hasSize(3).anyMatch(s -> s.contains("문법") && s.contains("2문항"));
    assertThat(greeting.suggestions()).containsExactly("채점 대기 목록 보여 줘", "오늘 출결 보여 줘");
  }

  @Test void givenNoData_whenGreeting_thenNoInventedClassOrWeakness() {
    var greeting = CodiGreeting.compose(List.of(CodiWidgetToday.EMPTY), List.of());
    assertThat(greeting.lines()).containsExactly("오늘 예정된 수업이 없어요.", "채점을 기다리는 답지는 없어요.");
  }

  @Test void givenDeniedOwner_whenOpened_thenNoBusinessOrStudentReads() {
    var owner = new AuthenticatedPrincipal(4L, "pilot", "TUTOR");
    var access = mock(CodiAppAccess.class);
    var businesses = mock(EasyTutorAccessService.class);
    var tasks = mock(CodiWidgetToday.class);
    var grades = mock(EasyGradingRecordRepository.class);
    when(access.requireWorkspace(owner)).thenThrow(new CodiAppAccess.NotReady());
    assertThatThrownBy(() -> new CodiGreeting(access, businesses, tasks, grades).read(owner))
        .isInstanceOf(CodiAppAccess.NotReady.class);
    verifyNoInteractions(businesses, tasks, grades);
  }

  @Test void givenPersonalUser_whenOpened_thenPlainGreetingAndNoAcademyReads() {
    // given
    var member = new AuthenticatedPrincipal(70L, "member", "STUDENT");
    var access = mock(CodiAppAccess.class);
    var businesses = mock(EasyTutorAccessService.class);
    var tasks = mock(CodiWidgetToday.class);
    var grades = mock(EasyGradingRecordRepository.class);
    when(access.requireWorkspace(member)).thenReturn(CodiAppAccess.PERSONAL);
    // when
    var greeting = new CodiGreeting(access, businesses, tasks, grades).read(member);
    // then
    assertThat(greeting).isEqualTo(CodiGreeting.PERSONAL);
    assertThat(String.join(" ", greeting.lines()) + greeting.suggestions()).doesNotContain("학원", "학생", "채점", "출결");
    verifyNoInteractions(businesses, tasks, grades);
  }
}
