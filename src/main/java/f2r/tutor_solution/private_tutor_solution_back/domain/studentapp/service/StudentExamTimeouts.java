package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 학생부의 디지털 모의고사 기록 중 「시간 초과」를 가린다: 응시 마감(시작 + 제한 시간)에 제출 유예(30초)를 더한 뒤에 제출된 응시.
 * 오래 열어 두고 떠났다가 나중에 제출된 응시(예: 걸린 시간 수천 분)를 채점 완료로 세지 않기 위해서다. DB는 바꾸지 않고 읽을 때만 판정한다.
 */
@Component
public class StudentExamTimeouts implements EasyLessonRecordService.AppTimeouts {

  private final StudentExamResultRepository results;
  private final TpAttemptRepository attempts;

  public StudentExamTimeouts(StudentExamResultRepository results, TpAttemptRepository attempts) {
    this.results = results;
    this.attempts = attempts;
  }

  @Override
  public Set<Long> timedOut(List<Long> gradingIds) {
    Map<Long, Long> gradingByAttempt = new HashMap<>();
    for (StudentExamResult r : results.findByGradingIdIn(gradingIds)) {
      if (r.getGradingId() != null) gradingByAttempt.put(r.getAttemptId(), r.getGradingId());
    }
    Set<Long> late = new HashSet<>();
    if (gradingByAttempt.isEmpty()) return late;
    for (TpAttempt a : attempts.findAllById(gradingByAttempt.keySet())) {
      if (late(a.getDeadlineAt(), a.getSubmittedAt())) late.add(gradingByAttempt.get(a.getAttemptId()));
    }
    return late;
  }

  /** 마감 + 유예 뒤에 제출됐으면 시간 초과. 마감·제출 시각이 없으면 판정하지 않는다. */
  public static boolean late(LocalDateTime deadline, LocalDateTime submittedAt) {
    return deadline != null && submittedAt != null
        && submittedAt.isAfter(deadline.plusSeconds(TestPrepService.ASSIGNED_SUBMISSION_GRACE_SEC));
  }
}
