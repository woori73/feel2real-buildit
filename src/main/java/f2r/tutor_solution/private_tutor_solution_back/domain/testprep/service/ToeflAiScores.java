package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AiScore;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SectionScore;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptAnswerRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * 토플 세트의 말하기·쓰기와 AP 에세이 AI 채점(원장 지시 2026-12-27, AP는 2026-12-29). 제출하거나 해설을 열면 아직 채점하지 않은 답안을 뒤에서 채점해
 * tp_ai_scores에 한 번만 남기고, 한 영역이 모두 끝나면 그 영역과 종합 밴드를 다시 계산한다. 답안 원본은 바꾸지 않는다.
 */
@Service
public class ToeflAiScores {
  static final int MAX_TRIES = 3;
  static final int MAX_REWRITE = 6000;
  private static final Logger LOG = LoggerFactory.getLogger(ToeflAiScores.class);
  private static final ObjectMapper JSON = new ObjectMapper();

  record Row(String status, Integer score, String heard, String feedback) {}

  private final ToeflGrader grader;
  private final JdbcTemplate jdbc;
  private final TpAttemptRepository attempts;
  private final TpAttemptAnswerRepository answers;
  private final TransactionTemplate tx;
  private final Executor pool;

  @Autowired
  ToeflAiScores(ToeflGrader grader, JdbcTemplate jdbc, TpAttemptRepository attempts, TpAttemptAnswerRepository answers,
      PlatformTransactionManager transactions) {
    this(grader, jdbc, attempts, answers, new TransactionTemplate(transactions), Executors.newFixedThreadPool(6, Thread.ofVirtual().factory()));
  }

  ToeflAiScores(ToeflGrader grader, JdbcTemplate jdbc, TpAttemptRepository attempts, TpAttemptAnswerRepository answers,
      TransactionTemplate tx, Executor pool) {
    this.grader = grader;
    this.jdbc = jdbc;
    this.attempts = attempts;
    this.answers = answers;
    this.tx = tx;
    this.pool = pool;
  }

  /** AI가 채점하는 답안이 있는 종류: 토플(쓰기·말하기)과 AP(에세이). */
  public static boolean handles(String kind) {
    return "PRACTICE".equals(kind) || TestPrepService.KIND_AP.equals(kind);
  }

  /** 해설에 AI 채점을 붙인다. 아직 채점하지 않은 답안이 있으면 채점을 시작하고 「채점 중」으로 준다. 토플·AP 세트가 아니면 그대로 돌려준다. */
  public ReviewView attach(ReviewView view) {
    if (view == null || !handles(view.kind()) || view.items().stream().noneMatch(ToeflAiScores::toScore)) return view;
    if (grader.available()) for (ReviewItem i : view.items()) if (toScore(i)) start(view, i);
    Map<Long, Row> rows = rows(view.attemptId());
    if (rows.isEmpty()) return view;
    List<ReviewItem> items = view.items().stream().map(i -> toScore(i) ? i.withAi(show(rows.get(i.questionId()))) : i).toList();
    return view.withItems(items);
  }

  private static boolean toScore(ReviewItem i) {
    return !i.autoScore() && ToeflRubric.scored(i.taskType()) && i.yourAnswer() != null && !i.yourAnswer().isBlank();
  }

  private void start(ReviewView view, ReviewItem item) {
    long attemptId = view.attemptId(), questionId = item.questionId();
    LocalDateTime now = LocalDateTime.now();
    jdbc.update("INSERT IGNORE INTO tp_ai_scores(attempt_id,question_id,status,created_at,updated_at) VALUES (?,?,'PENDING',?,?)",
        attemptId, questionId, now, now);
    // 먼저 잡은 쪽만 채점한다. 서버가 다시 켜져 멈춘 것과 실패한 것은 잠시 뒤 다시 잡는다.
    int mine = jdbc.update("""
        UPDATE tp_ai_scores SET status='PENDING', tries=tries+1, updated_at=? WHERE attempt_id=? AND question_id=? AND tries<?
        AND (tries=0 OR (status='FAILED' AND updated_at<?) OR (status='PENDING' AND updated_at<?))""",
        now, attemptId, questionId, MAX_TRIES, now.minusMinutes(1), now.minusMinutes(20));
    if (mine == 1) pool.execute(() -> run(view, item));
  }

  private void run(ReviewView view, ReviewItem item) {
    long attemptId = view.attemptId(), questionId = item.questionId();
    try {
      String answer = answers.findByAttemptIdAndQuestionId(attemptId, questionId).orElseThrow().getAnswerText();
      var g = ApFrq.is(item.taskType()) ? grader.gradeFrq(item.taskType(), item.prompt(), item.bodyText(), item.explanation(), answer)
          : grader.grade(item.taskType(), item.prompt(), item.bodyText(), answer);
      jdbc.update("UPDATE tp_ai_scores SET status='DONE',score=?,heard_text=?,feedback_json=?,updated_at=? WHERE attempt_id=? AND question_id=?",
          g.score(), g.heard(), JSON.writeValueAsString(g.feedback()), LocalDateTime.now(), attemptId, questionId);
      tx.executeWithoutResult(s -> updateBands(view));
    } catch (Exception e) {
      LOG.warn("Toefl score failed type={} reason={}", item.taskType(),
          e instanceof IllegalStateException ? e.getMessage() : e.getClass().getSimpleName());
      jdbc.update("UPDATE tp_ai_scores SET status='FAILED',updated_at=? WHERE attempt_id=? AND question_id=? AND status='PENDING'",
          LocalDateTime.now(), attemptId, questionId);
    }
  }

  /** 답한 문항이 모두 채점된 영역의 밴드를 (자동 채점 정답 수 + AI 점수) ÷ 만점으로 다시 낸다. 골라 푼 응시는 밴드를 바꾸지 않는다. */
  private void updateBands(ReviewView view) {
    var attempt = attempts.findForUpdate(view.attemptId()).orElse(null);
    if (attempt == null || attempt.getQuestionIdsJson() != null || attempt.getSectionScoresJson() == null) return;
    Map<Long, Row> rows = rows(view.attemptId());
    try {
      List<SectionScore> before = JSON.readValue(attempt.getSectionScoresJson(), new TypeReference<List<SectionScore>>() {});
      var after = new ArrayList<SectionScore>();
      if (TestPrepService.KIND_AP.equals(view.kind())) after.addAll(apScored(before, view.items(), rows));
      else for (SectionScore s : before) after.add(rescored(s, view.items(), rows));
      if (after.equals(before)) return;
      attempt.setSectionScoresJson(JSON.writeValueAsString(after));
      Double overall = TestPrepService.overallBand(after);
      attempt.setOverallBand(overall == null ? null : BigDecimal.valueOf(overall));
      attempts.save(attempt);
    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
      throw new IllegalStateException("bands_not_readable");
    }
  }

  /** AP: 쓴 에세이가 모두 채점되면 객관식·에세이 환산 점수를 함께 낸다. 안 쓴 에세이는 0점. */
  static List<SectionScore> apScored(List<SectionScore> before, List<ReviewItem> items, Map<Long, Row> rows) {
    int raw = 0, max = 0, mcMax = ApScores.mcMax(null);
    for (ReviewItem i : items) {
      if (i.autoScore() || !ToeflRubric.scored(i.taskType())) continue;
      max += ApFrq.max(i.taskType(), i.explanation());
      mcMax = ApScores.mcMax(i.taskType());
      if (!toScore(i)) continue;
      Row row = rows.get(i.questionId());
      if (row == null || row.score() == null) return before;
      raw += row.score();
    }
    return ApScores.scaled(before, raw, max, mcMax);
  }

  private static SectionScore rescored(SectionScore s, List<ReviewItem> items, Map<Long, Row> rows) {
    List<ReviewItem> open = items.stream().filter(i -> s.section().equals(i.section()) && !i.autoScore() && ToeflRubric.scored(i.taskType())).toList();
    if (open.stream().noneMatch(ToeflAiScores::toScore)) return s;
    int raw = s.correct();
    for (ReviewItem i : open) {
      if (!toScore(i)) continue; // 답하지 않은 문항은 0점
      Row row = rows.get(i.questionId());
      if (row == null || row.score() == null) return s;
      raw += row.score();
    }
    double band = TestPrepService.bandFor(100.0 * raw / (s.autoCount() + 5 * open.size()));
    return new SectionScore(s.section(), s.totalCount(), s.autoCount(), s.answered(), s.correct(), s.accuracy(), band, s.scaled(), s.scaleMax());
  }

  /** 쓰기 답안을 고쳐 다시 냈을 때의 점수와 첨삭. 저장된 점수와 밴드는 바꾸지 않는다. view는 본인 응시인지 확인하고 읽은 해설이다. */
  public AiScore rewrite(ReviewView view, Long questionId, String text) {
    ReviewItem item = view.items().stream().filter(i -> i.questionId().equals(questionId) && handles(view.kind())
        && ToeflRubric.scored(i.taskType()) && !ToeflRubric.spoken(i.taskType()) && !ApFrq.is(i.taskType())).findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "고쳐 쓸 수 있는 문항이 아닙니다."));
    if (text == null || text.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "고친 글을 적어 주세요.");
    if (text.length() > MAX_REWRITE) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "글이 너무 깁니다. 조금 줄여 주세요.");
    if (!grader.available()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "지금은 채점할 수 없습니다.");
    try {
      var g = grader.grade(item.taskType(), item.prompt(), item.bodyText(), text.strip());
      return new AiScore("DONE", g.score(), null, g.feedback().why(), g.feedback().good(), g.feedback().fix(), g.feedback().next());
    } catch (Exception e) {
      LOG.warn("Toefl rewrite failed type={} reason={}", item.taskType(), e.getClass().getSimpleName());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "채점하지 못했습니다. 잠시 뒤 다시 눌러 주세요.");
    }
  }

  private Map<Long, Row> rows(long attemptId) {
    var out = new HashMap<Long, Row>();
    jdbc.query("SELECT question_id,status,score,heard_text,feedback_json FROM tp_ai_scores WHERE attempt_id=?",
        (org.springframework.jdbc.core.RowCallbackHandler) rs -> out.put(rs.getLong(1),
            new Row(rs.getString(2), rs.getObject(3, Integer.class), rs.getString(4), rs.getString(5))), attemptId);
    return out;
  }

  private static AiScore show(Row row) {
    if (row == null) return null;
    if (!"DONE".equals(row.status())) return new AiScore(row.status(), null, null, null, List.of(), List.of(), null);
    try {
      var f = JSON.readValue(row.feedback(), ToeflGrader.Feedback.class);
      return new AiScore("DONE", row.score(), row.heard(), f.why(), f.good(), f.fix(), f.next(), f.points());
    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
      return new AiScore("DONE", row.score(), row.heard(), null, List.of(), List.of(), null);
    }
  }
}
