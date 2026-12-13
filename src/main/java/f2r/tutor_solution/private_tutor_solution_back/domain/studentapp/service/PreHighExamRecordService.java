package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighAttemptRecorder;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighReviewBuilder;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighSheet;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighSheet.Answer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * 예비고1 디지털 영어 모의고사(1~7부) 응시를 새 응시 기록(student_exam_results)에 남긴다(2026-12-12 원장 승인).
 * <ul>
 *   <li>누구: 학원 원장이 가입을 승인한 학생 회원(enrolled_signup_approvals.used_by = 회원 번호, 재원 중, 사업체 사용 중)만.
 *       공개 이용자·학원에 연결되지 않은 회원은 지금처럼 세션 응시로만 남는다.</li>
 *   <li>언제: 채점 결과가 처음 나올 때 한 번. 같은 응시(UUID)는 몇 번 알려도 한 줄이다(attempt_key 유일).</li>
 *   <li>무엇: 문항별 고른 답·정답(답안지), 점수, 틀린 문항(무응답은 「내 답 없음」으로 구분). 해설은 답안지로 다시 만든다.</li>
 *   <li>학생은 자기 기록만 읽는다. 원장·지정 강사 점검은 {@link StudentExamReviewService}가 같은 방식으로 한다.</li>
 * </ul>
 */
@Service
public class PreHighExamRecordService implements PreHighAttemptRecorder {

  private static final Logger log = LoggerFactory.getLogger(PreHighExamRecordService.class);
  private static final TypeReference<List<Answer>> ANSWERS = new TypeReference<>() {};
  static final String LINK_SQL = """
      SELECT a.business_id, a.student_id FROM enrolled_signup_approvals a
        JOIN easy_students s ON s.student_id = a.student_id
        JOIN easy_businesses b ON b.business_id = a.business_id
       WHERE a.used_by = ? AND a.used_at IS NOT NULL AND s.status = 'ENROLLED' AND b.active = 1
       ORDER BY a.used_at DESC LIMIT 1
      """;

  private final StudentExamResultRepository results;
  private final PreHighReviewBuilder builder;
  private final JdbcTemplate jdbc;
  private final ObjectMapper objectMapper;
  private final TransactionTemplate tx;

  public PreHighExamRecordService(StudentExamResultRepository results, PreHighReviewBuilder builder, JdbcTemplate jdbc,
      ObjectMapper objectMapper, PlatformTransactionManager transactions) {
    this.results = results;
    this.builder = builder;
    this.jdbc = jdbc;
    this.objectMapper = objectMapper;
    this.tx = new TransactionTemplate(transactions);
    this.tx.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
  }

  /** 학원에 연결된 학생(사업체·학생부 학생). */
  public record Link(Long businessId, Long studentId) {}

  /** 학생 자기 예비고1 기록 한 줄(목록용). */
  public record MyRecord(Long resultId, String examCode, String examTitle, int attemptNo, String submittedAt,
      int durationSec, Integer score, Integer maxScore, int totalCount, int correctCount, int wrongCount) {}

  /** 채점이 끝난 응시를 기록한다. 실패해도 학생 화면은 그대로 둔다(로그만 남긴다). */
  @Override
  public void finished(AuthenticatedPrincipal principal, PreHighSheet sheet) {
    if (principal == null || principal.userId() == null || sheet == null) return;
    try {
      tx.executeWithoutResult(status -> record(principal, sheet));
    } catch (DataIntegrityViolationException duplicate) {
      // 같은 응시가 동시에 두 번 알려졌다: 먼저 들어간 한 줄이 남는다.
    } catch (RuntimeException e) {
      log.warn("예비고1 응시 기록 실패 part={} round={}: {}", sheet.part(), sheet.round(), e.toString());
    }
  }

  /** 연결된 학생이면 기록(이미 있으면 그 줄)을, 아니면 빈 값을 돌려준다. */
  Optional<StudentExamResult> record(AuthenticatedPrincipal p, PreHighSheet sheet) {
    Optional<Link> link = link(p);
    if (link.isEmpty() || sheet.answers().isEmpty()) return Optional.empty();
    String key = sheet.attemptId().toString();
    Optional<StudentExamResult> existing = results.findByAttemptKey(key);
    if (existing.isPresent()) return existing;
    Link l = link.get();
    String code = PreHighReviewBuilder.examCode(sheet.part(), sheet.round());
    List<Answer> answers = sheet.answers();
    int total = answers.size();
    int correct = (int) answers.stream().filter(Answer::correct).count();
    List<WrongItem> wrong = new ArrayList<>();
    for (int i = 0; i < answers.size(); i++) {
      Answer a = answers.get(i);
      if (!a.correct()) wrong.add(wrongItem(i + 1, builder.topic(sheet.part(), sheet.round(), a), a));
    }
    boolean vocabulary = sheet.part() == 4 || sheet.part() == 7; // 4·7부 화면은 100점 만점(문항당 2점)
    LocalDateTime started = local(sheet.startedAt());
    LocalDateTime submitted = local(sheet.finishedAt());
    int duration = (int) Math.max(0, sheet.elapsedMillis() != null ? sheet.elapsedMillis() / 1000
        : Duration.between(sheet.startedAt(), sheet.finishedAt()).getSeconds());
    int attemptNo = (int) results.countByBusinessIdAndStudentIdAndExamCode(l.businessId(), l.studentId(), code) + 1;
    return Optional.of(results.saveAndFlush(StudentExamResult.builder().businessId(l.businessId()).studentId(l.studentId())
        .attemptKey(key).examCode(code).examTitle(clip(builder.title(sheet.part(), sheet.round()), 200))
        .attemptNo(attemptNo).startedAt(started).submittedAt(submitted).durationSec(duration)
        .score(vocabulary ? correct * 2 : correct).maxScore(vocabulary ? total * 2 : total)
        .totalCount(total).correctCount(correct).wrongItems(json(wrong)).answerSheet(json(answers))
        .createdAt(LocalDateTime.now()).build()));
  }

  /** 틀린 문항 한 줄: 「내 답 ③ · 정답 ②」, 무응답은 「내 답 없음 · 정답 ②」(새 응시 기록의 무응답 칩). */
  static WrongItem wrongItem(int order, String topic, Answer a) {
    return new WrongItem(String.valueOf(order), clip(topic, 100),
        "내 답 " + StudentExamAppService.circ(PreHighReviewBuilder.letter(a.chosen())) + " · 정답 "
            + StudentExamAppService.circ(PreHighReviewBuilder.letter(a.answer())));
  }

  /** 회원 → 학원 학생. 원장이 가입을 승인한(사용된) 재원생만. */
  public Optional<Link> link(AuthenticatedPrincipal p) {
    if (p == null || p.userId() == null || p.userId() <= 0) return Optional.empty();
    List<Link> rows = jdbc.query(LINK_SQL, (rs, i) -> new Link(rs.getLong(1), rs.getLong(2)), p.userId());
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
  }

  /* ---------------- 해설 ---------------- */

  /** 기록의 답안지로 해설을 만든다(원장·지정 강사 점검, 학생 자기 기록). withImages=false면 그림 없이. */
  public ReviewView review(StudentExamResult r, boolean withImages) {
    int part = PreHighReviewBuilder.partOf(r.getExamCode());
    return builder.review(part, PreHighReviewBuilder.roundOf(r.getExamCode()), r.getExamTitle(), str(r.getSubmittedAt()),
        answers(r), r.getScore(), r.getMaxScore(), withImages);
  }

  List<Answer> answers(StudentExamResult r) {
    try {
      return r.getAnswerSheet() == null ? List.of() : objectMapper.readValue(r.getAnswerSheet(), ANSWERS);
    } catch (Exception e) {
      return List.of();
    }
  }

  /* ---------------- 학생 자기 기록 ---------------- */

  /** 내 예비고1 기록(최근 순). 학원에 연결되지 않은 회원은 빈 목록. */
  public List<MyRecord> myRecords(AuthenticatedPrincipal p) {
    return link(p).map(l -> results.findByBusinessIdAndStudentIdAndAttemptKeyIsNotNullOrderBySubmittedAtDesc(
        l.businessId(), l.studentId()).stream().map(PreHighExamRecordService::myRecord).toList()).orElse(List.of());
  }

  /** 내 기록 한 줄. 남의 기록·TestPrep 기록·없는 기록은 모두 404(있는지도 알리지 않는다). */
  public StudentExamResult myResult(AuthenticatedPrincipal p, Long resultId) {
    Link l = link(p).orElseThrow(PreHighExamRecordService::notFound);
    return results.findById(resultId)
        .filter(r -> r.isPreHigh() && r.getBusinessId().equals(l.businessId()) && r.getStudentId().equals(l.studentId()))
        .orElseThrow(PreHighExamRecordService::notFound);
  }

  static MyRecord myRecord(StudentExamResult r) {
    return new MyRecord(r.getResultId(), r.getExamCode(), r.getExamTitle(), r.getAttemptNo(), str(r.getSubmittedAt()),
        r.getDurationSec(), r.getScore(), r.getMaxScore(), r.getTotalCount(), r.getCorrectCount(),
        r.getTotalCount() - r.getCorrectCount());
  }

  private static ResponseStatusException notFound() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "응시 기록을 찾을 수 없습니다.");
  }

  private String json(Object value) {
    try {
      return objectMapper.writeValueAsString(value);
    } catch (Exception e) {
      throw new IllegalStateException("예비고1 답안지를 저장하지 못했습니다.", e);
    }
  }

  private static LocalDateTime local(Instant t) {
    return LocalDateTime.ofInstant(t, ZoneId.systemDefault()).withNano(0);
  }

  private static String clip(String v, int max) {
    if (v == null) return "";
    return v.length() <= max ? v : v.substring(0, max);
  }

  /** 서버 기본 시간대(운영 UTC)로 기록한 시각 → 화면용 한국 시간 글자(2026-12-13, 「9시간 늦게 보임」). */
  private static String str(LocalDateTime t) {
    return t == null ? null : KstTime.toKst(t).withNano(0).toString();
  }
}
