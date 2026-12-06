package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * TESTPREP 현황(원장 지시 2026-12-01: 코디에서 「테스트프렙에 어떤 유형 문제가 얼마나 올라갔는지」).
 *
 * <p>시험 종류(kind)별 게시·미게시 시험 수, 문항 수, 유형(taskType)별 문항 수와 최근 N일에 새로 올라간 시험을 센다.
 * 지문·선지·정답은 읽지 않는다.
 */
@Service
public class TestPrepOverviewService {
  static final int MAX_RECENT = 30;
  private final TpExamRepository exams;
  private final TpQuestionRepository questions;
  private final Clock clock;

  @Autowired
  public TestPrepOverviewService(TpExamRepository exams, TpQuestionRepository questions) {
    this(exams, questions, Clock.system(KstTime.ZONE));
  }

  TestPrepOverviewService(TpExamRepository exams, TpQuestionRepository questions, Clock clock) {
    this.exams = exams;
    this.questions = questions;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> overview(Integer days) {
    int window = days == null ? 14 : Math.max(1, Math.min(days, 365));
    Map<Long, Map<String, Long>> typesByExam = new HashMap<>();
    for (Object[] row : questions.countByExamAndTaskType()) {
      typesByExam.computeIfAbsent((Long) row[0], k -> new TreeMap<>()).merge((String) row[1], (Long) row[2], Long::sum);
    }
    Map<String, Map<String, Object>> kinds = new TreeMap<>();
    LocalDateTime since = LocalDateTime.now(clock).minusDays(window);
    List<TpExam> recent = new ArrayList<>();
    long totalQuestions = 0;
    for (TpExam e : exams.findAll()) {
      Map<String, Long> types = typesByExam.getOrDefault(e.getExamId(), Map.of());
      long count = types.values().stream().mapToLong(Long::longValue).sum();
      totalQuestions += count;
      var k = kinds.computeIfAbsent(e.getKind(), x -> {
        var m = new LinkedHashMap<String, Object>();
        m.put("kind", x);
        m.put("publishedExams", 0L);
        m.put("otherExams", 0L);
        m.put("questions", 0L);
        m.put("taskTypes", new TreeMap<String, Long>());
        return m;
      });
      k.merge("PUBLISHED".equals(e.getStatus()) ? "publishedExams" : "otherExams", 1L, (a, b) -> (Long) a + (Long) b);
      k.merge("questions", count, (a, b) -> (Long) a + (Long) b);
      @SuppressWarnings("unchecked")
      var kt = (Map<String, Long>) k.get("taskTypes");
      types.forEach((t, c) -> kt.merge(t, c, Long::sum));
      if (e.getCreatedAt() != null && e.getCreatedAt().isAfter(since)) recent.add(e);
    }
    recent.sort(Comparator.comparing(TpExam::getCreatedAt).reversed());
    List<Map<String, Object>> recentOut = new ArrayList<>();
    for (TpExam e : recent.subList(0, Math.min(MAX_RECENT, recent.size()))) {
      Map<String, Long> types = typesByExam.getOrDefault(e.getExamId(), Map.of());
      var m = new LinkedHashMap<String, Object>();
      m.put("examCode", e.getExamCode());
      m.put("title", e.getTitle());
      m.put("kind", e.getKind());
      m.put("status", e.getStatus());
      m.put("questions", types.values().stream().mapToLong(Long::longValue).sum());
      m.put("taskTypes", types);
      m.put("createdOn", e.getCreatedAt().toLocalDate().toString());
      recentOut.add(m);
    }
    var out = new LinkedHashMap<String, Object>();
    out.put("totalExams", kinds.values().stream().mapToLong(m -> (Long) m.get("publishedExams") + (Long) m.get("otherExams")).sum());
    out.put("totalQuestions", totalQuestions);
    out.put("kinds", new ArrayList<>(kinds.values()));
    out.put("recentDays", window);
    out.put("recentCount", recent.size());
    out.put("recent", recentOut);
    out.put("note", "kind: NAESIN 내신·CSAT 수능·TOEIC·SAT·IBT 등. taskType은 문항 유형 코드. 게시(PUBLISHED)된 시험만 학생에게 보입니다.");
    return out;
  }
}
