package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExamVersion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpQuestion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamVersionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ExamVersionsTest {
  @Mock TpExamRepository exams;
  @Mock TpQuestionRepository questions;
  @Mock TpExamVersionRepository versions;
  @Mock JdbcTemplate jdbc;

  @Test
  void givenPublishedQuestions_whenCapturedRepeatedlyAndEdited_thenOnlyChangedContentCreatesANewVersion() {
    // given
    var service = new ExamVersions(exams, questions, versions, jdbc, new ObjectMapper());
    var exam = TpExam.create("NAESIN-FIXTURE", "NAESIN", "버전 검증", null, null, 900, "PUBLISHED");
    var first = question(11L, 1, "기존 발문", "A");
    var second = question(12L, 2, "두 번째 발문", "B");
    when(jdbc.queryForList(any(String.class), eq(Long.class), eq("NAESIN-FIXTURE"))).thenReturn(List.of(3L));
    when(exams.findById(3L)).thenReturn(Optional.of(exam));
    when(questions.findByExamIdOrderByOrderNoAsc(3L)).thenReturn(List.of(second, first));
    var latest = new AtomicReference<TpExamVersion>();
    when(versions.findFirstByExamIdOrderByVersionNoDesc(3L)).thenAnswer(call -> Optional.ofNullable(latest.get()));
    when(versions.saveAndFlush(any(TpExamVersion.class))).thenAnswer(call -> {
      TpExamVersion row = call.getArgument(0);
      ReflectionTestUtils.setField(row, "versionId", 100L + row.getVersionNo());
      latest.set(row);
      return row;
    });

    // when
    var original = service.captureLatest("NAESIN-FIXTURE");
    var repeat = service.captureLatest("NAESIN-FIXTURE");
    first.setPrompt("수정한 발문");
    first.setAnswerKey("B");
    var updated = service.captureLatest("NAESIN-FIXTURE");
    when(versions.findById(original.id())).thenReturn(Optional.of(original.row()));

    // then
    assertThat(original.number()).isEqualTo(1);
    assertThat(repeat.id()).isEqualTo(original.id());
    assertThat(updated.number()).isEqualTo(2);
    assertThat(updated.hash()).hasSize(64).isNotEqualTo(original.hash());
    assertThat(original.snapshot().questions()).extracting(ExamVersions.Question::id).containsExactly(11L, 12L);
    assertThat(updated.snapshot().questions().getFirst().answerKey()).isEqualTo("B");
    assertThat(service.get(original.id()).snapshot().questions().getFirst().answerKey()).isEqualTo("A");
    assertThat(original.snapshot().questions().getFirst().choiceIds()).containsExactly("11-A", "11-B");
    verify(versions, times(2)).saveAndFlush(any(TpExamVersion.class));
    verify(jdbc, times(2)).batchUpdate(any(String.class), anyList());
  }

  private TpQuestion question(long id, int order, String prompt, String answer) {
    var question = TpQuestion.create(3L, "EN", "NAESIN_MC5", prompt, null, "[\"보기 1\",\"보기 2\"]",
        answer, "해설", order, 4);
    question.setQuestionId(id);
    return question;
  }
}
