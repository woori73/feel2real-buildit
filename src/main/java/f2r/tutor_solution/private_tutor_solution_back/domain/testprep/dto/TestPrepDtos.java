package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;

public class TestPrepDtos {

  public record ExamListItem(
      Long examId, String examCode, String kind, String title, String subtitle,
      String description, String difficulty, Integer timeLimitSec, long questionCount) {
    public boolean isNumberedFirstSet() {
      return f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam.isNumberedFirstSet(examCode);
    }
  }

  /** koHelpJson: 해설란 한글 도움 자료(JSON 문자열, 없으면 null). 화면이 해설 버튼을 누를 때만 보여 준다. */
  public record RunQuestion(
      Long questionId, String section, String taskType, String prompt, String bodyText,
      String audioMode, List<String> choices, Integer orderNo, boolean autoScore, String koHelpJson,
      @JsonInclude(JsonInclude.Include.NON_NULL) List<String> choiceIds) {
    public RunQuestion(Long questionId, String section, String taskType, String prompt, String bodyText,
        String audioMode, List<String> choices, Integer orderNo, boolean autoScore, String koHelpJson) {
      this(questionId, section, taskType, prompt, bodyText, audioMode, choices, orderNo, autoScore, koHelpJson, null);
    }
  }

  public record AttemptView(
      Long attemptId, String examCode, String kind, String title, String status,
      String deadlineAt, long remainingSec, List<RunQuestion> questions,
      Map<Long, String> savedAnswers, String bandDisclaimer,
      @JsonInclude(JsonInclude.Include.NON_NULL) String versionHash,
      @JsonInclude(JsonInclude.Include.NON_NULL) Map<String, String> images,
      @JsonInclude(JsonInclude.Include.NON_NULL) Long timeLimitSec) {
    public AttemptView(Long attemptId, String examCode, String kind, String title, String status,
        String deadlineAt, long remainingSec, List<RunQuestion> questions, Map<Long, String> savedAnswers,
        String bandDisclaimer) {
      this(attemptId, examCode, kind, title, status, deadlineAt, remainingSec, questions, savedAnswers, bandDisclaimer, null, null, null);
    }
  }

  /**
   * scaled: SAT 영역 추정 점수(200~800) 또는 내신 실전 연습의 맞힌 배점 합. TOEFL은 null.
   * scaleMax: scaled의 만점(SAT 800, 내신은 배점 합계). TOEFL·이전 기록은 null.
   */
  public record SectionScore(
      String section, int totalCount, int autoCount, int answered, int correct,
      Double accuracy, Double band, Integer scaled, Integer scaleMax) {}

  public record Scorecard(
      Long attemptId, String examTitle, String submittedAt, boolean overtime,
      Double overallBand, Double accuracy, List<SectionScore> sections,
      String bandDisclaimer, String kind, Integer totalScaled, Integer totalMax,
      @JsonInclude(JsonInclude.Include.NON_NULL) String versionHash) {
    public Scorecard(Long attemptId, String examTitle, String submittedAt, boolean overtime,
        Double overallBand, Double accuracy, List<SectionScore> sections, String bandDisclaimer, String kind,
        Integer totalScaled, Integer totalMax) {
      this(attemptId, examTitle, submittedAt, overtime, overallBand, accuracy, sections, bandDisclaimer, kind, totalScaled, totalMax, null);
    }
  }

  /** 토플 말하기·쓰기 AI 채점. status: PENDING(채점 중)·DONE·FAILED. score는 0~5 예상 점수, heard는 말하기를 받아쓴 글. */
  /** points: 항목마다 1점인 서술형(AP 경제 등)의 항목별 채점. 그 밖은 null. */
  public record AiScore(String status, Integer score, String heard, String why, List<String> good, List<AiFix> fix, String next,
      @JsonInclude(JsonInclude.Include.NON_NULL) List<AiPoint> points) {
    public AiScore(String status, Integer score, String heard, String why, List<String> good, List<AiFix> fix, String next) {
      this(status, score, heard, why, good, fix, next, null);
    }
  }

  public record AiPoint(String part, int got, String why) {}

  public record AiFix(String from, String to, String why) {}

  public record RewriteRequest(String text, Integer price) {}

  public record ReviewItem(
      Long questionId, String section, String taskType, String prompt, String bodyText,
      String audioMode, List<String> choices, String yourAnswer, String correctAnswer,
      Boolean isCorrect, boolean autoScore, String explanation, Integer orderNo, String koHelpJson,
      Integer points, @JsonInclude(JsonInclude.Include.NON_NULL) Integer awardedPoints,
      @JsonInclude(JsonInclude.Include.NON_NULL) AiScore ai) {
    public ReviewItem(Long questionId, String section, String taskType, String prompt, String bodyText,
        String audioMode, List<String> choices, String yourAnswer, String correctAnswer, Boolean isCorrect,
        boolean autoScore, String explanation, Integer orderNo, String koHelpJson, Integer points, Integer awardedPoints) {
      this(questionId, section, taskType, prompt, bodyText, audioMode, choices, yourAnswer, correctAnswer, isCorrect,
          autoScore, explanation, orderNo, koHelpJson, points, awardedPoints, null);
    }

    public ReviewItem withAi(AiScore score) {
      return new ReviewItem(questionId, section, taskType, prompt, bodyText, audioMode, choices, yourAnswer, correctAnswer,
          isCorrect, autoScore, explanation, orderNo, koHelpJson, points, awardedPoints, score);
    }

    public ReviewItem(Long questionId, String section, String taskType, String prompt, String bodyText,
        String audioMode, List<String> choices, String yourAnswer, String correctAnswer, Boolean isCorrect,
        boolean autoScore, String explanation, Integer orderNo, String koHelpJson, Integer points) {
      this(questionId, section, taskType, prompt, bodyText, audioMode, choices, yourAnswer, correctAnswer, isCorrect,
          autoScore, explanation, orderNo, koHelpJson, points, null);
    }
  }

  public record ReviewView(
      Long attemptId, String examTitle, String kind, String submittedAt, boolean overtime,
      Double overallBand, Double accuracy, List<SectionScore> sections,
      List<ReviewItem> items, String bandDisclaimer, Integer totalScaled, Integer totalMax,
      @JsonInclude(JsonInclude.Include.NON_NULL) String versionHash,
      @JsonInclude(JsonInclude.Include.NON_NULL) Map<String, String> images) {
    public ReviewView withItems(List<ReviewItem> changed) {
      return new ReviewView(attemptId, examTitle, kind, submittedAt, overtime, overallBand, accuracy, sections, changed,
          bandDisclaimer, totalScaled, totalMax, versionHash, images);
    }

    public ReviewView(Long attemptId, String examTitle, String kind, String submittedAt, boolean overtime,
        Double overallBand, Double accuracy, List<SectionScore> sections, List<ReviewItem> items,
        String bandDisclaimer, Integer totalScaled, Integer totalMax) {
      this(attemptId, examTitle, kind, submittedAt, overtime, overallBand, accuracy, sections, items, bandDisclaimer,
          totalScaled, totalMax, null, null);
    }
  }

  public record AttemptSummary(
      Long attemptId, String examCode, String kind, String examTitle, String status,
      String startedAt, String submittedAt, Double overallBand, Double accuracy,
      int questionCount, Integer totalScaled, Integer totalMax, Integer correctCount, Integer autoCount) {}

  public record WrongItem(
      Long questionId, Long examId, String examCode, String examTitle, String kind,
      String section, String taskType, String promptShort, String lastWrongAt, Integer orderNo) {}

  public record LearningView(
      long totalAttempts, long submittedAttempts, long practiceAttempts, long vocabAttempts,
      Double bestBand, List<SectionScore> latestSectionScores, long wrongCount,
      List<WrongItem> wrongItems, String bandDisclaimer) {}

  /**
   * questionIds: 오답만 다시 풀기(내 오답 문항만 허용).
   * taskTypes·focusTag: TOEIC 파트·유형만 골라 풀기(예: ["TOEIC_P5","TOEIC_P6"], "문법-품사"). TOEIC 세트에서만 쓴다.
   * fromNo·toNo: TOEIC 실제 문항 번호(order_no) 구간만 풀기(예: 176~200 = Part 7 끝의 이중·삼중 지문). 한쪽만 줘도 된다.
   */
  public record StartAttemptRequest(String examCode, List<Long> questionIds, List<String> taskTypes, String focusTag,
      Integer fromNo, Integer toNo) {
    public StartAttemptRequest(String examCode, List<Long> questionIds) {
      this(examCode, questionIds, null, null, null, null);
    }

    public StartAttemptRequest(String examCode, List<Long> questionIds, List<String> taskTypes, String focusTag) {
      this(examCode, questionIds, taskTypes, focusTag, null, null);
    }

    public boolean hasFocus() {
      return (taskTypes != null && !taskTypes.isEmpty()) || (focusTag != null && !focusTag.isBlank())
          || fromNo != null || toNo != null;
    }
  }

  public record SaveAnswerRequest(Long questionId, String answerText) {}

  public record SubmitRequest(List<SaveAnswerRequest> answers) {}

  private TestPrepDtos() {}
}
