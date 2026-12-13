package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** 강사 함께 점검용 해설(reviewForStaff): 권한은 호출자가 확인하고, 여기서는 없는 응시·제출 전 응시를 막는다. */
@ExtendWith(MockitoExtension.class)
class TestPrepStaffReviewTest {

  @Mock TpAttemptRepository attempts;
  @Spy ObjectMapper json = new ObjectMapper();
  @InjectMocks TestPrepService service;

  @Test
  @DisplayName("given 없는 응시 when 강사 해설을 부르면 then 404")
  void reviewForStaff_missingAttempt() {
    // given
    when(attempts.findById(3L)).thenReturn(Optional.empty());
    // when / then
    assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.reviewForStaff(3L))
        .satisfies(e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
  }

  @Test
  @DisplayName("given 아직 푸는 중인 응시 when 강사 해설을 부르면 then 400(정답을 미리 보이지 않는다)")
  void reviewForStaff_inProgressAttempt() {
    // given
    TpAttempt a = new TpAttempt();
    a.setAttemptId(4L);
    a.setStatus("IN_PROGRESS");
    when(attempts.findById(4L)).thenReturn(Optional.of(a));
    // when / then
    assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.reviewForStaff(4L))
        .satisfies(e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
  }
}
