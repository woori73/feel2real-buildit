package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttemptAnswer;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpQuestion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptAnswerRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TestPrepService {

  public static final String BAND_DISCLAIMER =
      "TestPrep internal band estimate — not an official ETS TOEFL iBT score.";
  public static final String SAT_DISCLAIMER =
      "F2R internal score estimate — not an official College Board SAT score.";
  public static final String KIND_SAT = "SAT";
  /** AP 실전(객관식 + 에세이, 2026-12-29). 에세이는 제출 뒤 AI가 채점하고 100점 환산만 낸다. */
  public static final String KIND_AP = "AP";
  public static final String AP_DISCLAIMER =
      "F2R internal score estimate — not an official College Board AP score.";
  public static final String KIND_NAESIN = "NAESIN";
  public static final String KIND_TOEIC = "TOEIC";
  /** 예비고1·고2 디지털 영어 모의고사(1~7부)를 재원생 앱 배정용으로 옮긴 회차(2026-12-12). 맞힌 문항 수로 채점한다. */
  public static final String KIND_PREHIGH = "PREHIGH";
  /** 학원이 만든 기출예상문제(study_packs)를 재원생 앱 배정용으로 옮긴 시험(2026-12-24). 목록에 없고 배정받은 학생만 푼다. */
  public static final String KIND_STUDYPACK = "STUDYPACK";
  /** iBT 읽기 첫 유형. 빠진 글자를 직접 쓰는 서답형이다(정답 키 「빠진 글자|완성 낱말」). */
  static final String TASK_COMPLETE_THE_WORDS = "COMPLETE_THE_WORDS";
  public static final String TOEIC_DISCLAIMER =
      "F2R internal score estimate — not an official ETS TOEIC score.";
  public static final String NAESIN_DISCLAIMER =
      "F2R 예상문제 연습 점수입니다. 실제 학교 시험 점수가 아닙니다.";
  public static final String PREHIGH_DISCLAIMER =
      "F2R 예비고1 디지털 모의고사 연습 점수(맞힌 문항 수)입니다. 실제 모의고사 등급이 아닙니다.";
  public static final String STUDYPACK_DISCLAIMER =
      "학원에서 만든 연습용 예상문제 점수입니다. 실제 학교 시험 점수가 아닙니다.";
  public static final String FIRST_SET_ONLY_MESSAGE =
      "첫 세트는 로그인한 회원 누구나 풀 수 있습니다. 다른 세트는 F2R영어 재원생과 관리자만 풀 수 있습니다.";
  /** 일반 회원에게 첫 세트만 여는 종류. 내신은 NaesinAccessService 규칙(1회·타과목)을 따른다. */
  public static final List<String> FIRST_SET_KINDS = List.of("PRACTICE", "VOCAB", KIND_SAT, KIND_AP, KIND_TOEIC);
  public static final String TASK_SAT_SPR = "SAT_MATH_SPR";
  /** 내신 "~을 모두 고르면?" 문항. answerKey는 정답 기호를 쉼표로 잇는다(예: "B,D"). */
  public static final String TASK_NAESIN_MULTI = "NAESIN_MC5_MULTI";
  public static final int ASSIGNED_SUBMISSION_GRACE_SEC = 30;

  private static final List<String> PRACTICE_SECTION_ORDER =
      List.of("READING", "LISTENING", "WRITING", "SPEAKING", "RW", "MATH", "EN", ApScores.MC, ApScores.ESSAY);
  private static final List<String> TOEIC_SECTION_ORDER = List.of("LISTENING", "READING");
  private static final int MAX_TEXT_ANSWER_LEN = 20_000;
  private static final int MAX_RECORDED_ANSWER_LEN = 4_000_000; // base64 data-URL 상한
  private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private final TpExamRepository examRepository;
  private final TpQuestionRepository questionRepository;
  private final TpAttemptRepository attemptRepository;
  private final TpAttemptAnswerRepository answerRepository;
  private final ObjectMapper objectMapper;
  private final NaesinAccessService naesinAccessService;

  private final ExamVersions versions;

  @Transactional(readOnly = true)
  public List<ExamListItem> listExams(String kind) {
    // 학원이 만든 예상문제는 다른 학원·회원에게 제목도 보이지 않는다.
    List<TpExam> exams = (kind == null || kind.isBlank() || KIND_STUDYPACK.equals(kind))
        ? List.of()
        : examRepository.findByKindAndStatusOrderByExamIdAsc(kind, "PUBLISHED");
    return exams.stream()
        .map(e -> new ExamListItem(e.getExamId(), e.getExamCode(), e.getKind(), e.getTitle(),
            e.getSubtitle(), e.getDescription(), e.getDifficulty(), e.getTimeLimitSec(),
            questionRepository.countByExamId(e.getExamId())))
        .toList();
  }

  @Transactional
  public AttemptView start(AuthenticatedPrincipal principal, StartAttemptRequest req) {
    TpExam exam = examRepository.findByExamCodeAndStatus(req.examCode(), "PUBLISHED")
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "exam not found"));
    // 배정을 확인하는 길(startStudyPack)로만 시작한다.
    if (KIND_STUDYPACK.equals(exam.getKind())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "exam not found");
    if (KIND_NAESIN.equals(exam.getKind())) naesinAccessService.requireCanTake(principal, exam.getExamCode(), exam.getTitle());
    else requireFirstSetOrFullAccess(principal, exam);
    return begin(principal, exam, req);
  }

  /**
   * 학원이 만든 예상문제 시작. 부르는 쪽(StudentExamAppService.start)이 그 학생의 살아 있는 배정을 확인한 뒤에만 부른다.
   * 다른 종류의 시험이면 빈 값이다.
   */
  @Transactional
  public Optional<AttemptView> startStudyPack(AuthenticatedPrincipal principal, String examCode) {
    return examRepository.findByExamCodeAndStatus(examCode, "PUBLISHED").filter(e -> KIND_STUDYPACK.equals(e.getKind()))
        .map(e -> begin(principal, e, new StartAttemptRequest(examCode, null)));
  }

  private AttemptView begin(AuthenticatedPrincipal principal, TpExam exam, StartAttemptRequest req) {
    List<TpQuestion> questions;
    String questionIdsJson = null;
    int timeLimitSec = exam.getTimeLimitSec();
    if (req.questionIds() != null && !req.questionIds().isEmpty()) {
      Set<Long> wrong = wrongQuestionIds(principal.userId());
      List<Long> ids = req.questionIds().stream().filter(wrong::contains).distinct().toList();
      questions = questionRepository.findByExamIdAndQuestionIdInOrderByOrderNoAsc(exam.getExamId(), ids);
      if (questions.isEmpty()) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "no retryable wrong questions in this exam");
      }
      try {
        questionIdsJson = objectMapper.writeValueAsString(questions.stream().map(TpQuestion::getQuestionId).toList());
      } catch (Exception ignored) {}
    } else if (req.hasFocus()) {
      // TOEIC 파트·유형만 골라 풀기. 부분 응시로 기록되어 추정 점수 없이 정답 수만 남는다.
      if (!KIND_TOEIC.equals(exam.getKind())) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "part selection is only for TOEIC sets");
      }
      List<TpQuestion> all = questionRepository.findByExamIdOrderByOrderNoAsc(exam.getExamId());
      questions = all.stream().filter(q -> matchesFocus(q, req.taskTypes(), req.focusTag())
          && ToeicFocus.inRange(q.getOrderNo(), req.fromNo(), req.toNo())).toList();
      if (questions.isEmpty()) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "no questions for this part in this exam");
      }
      timeLimitSec = toeicPartialTimeLimitSec(questions, exam.getTimeLimitSec(), all.size());
      try {
        questionIdsJson = objectMapper.writeValueAsString(questions.stream().map(TpQuestion::getQuestionId).toList());
      } catch (Exception ignored) {}
    } else {
      questions = questionRepository.findByExamIdOrderByOrderNoAsc(exam.getExamId());
      if (questions.isEmpty()) {
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "exam has no questions");
      }
    }

    LocalDateTime now = LocalDateTime.now();
    TpAttempt attempt = new TpAttempt();
    attempt.setUserId(principal.userId());
    attempt.setExamId(exam.getExamId());
    attempt.setStatus("IN_PROGRESS");
    attempt.setQuestionIdsJson(questionIdsJson);
    attempt.setStartedAt(now);
    attempt.setDeadlineAt(now.plusSeconds(timeLimitSec));
    attempt.setOvertime(false);
    attempt = attemptRepository.save(attempt);

    return new AttemptView(attempt.getAttemptId(), exam.getExamCode(), exam.getKind(), exam.getTitle(),
        attempt.getStatus(), shown(attempt, attempt.getDeadlineAt()),
        Duration.between(now, attempt.getDeadlineAt()).getSeconds(),
        questions.stream().map(q -> toRunQuestion(exam, q)).toList(), Map.of(), disclaimerFor(exam.getKind()), null, null,
        studyPackLimit(exam));
  }

  @Transactional(readOnly = true)
  public AttemptView resume(AuthenticatedPrincipal principal, Long attemptId) {
    TpAttempt attempt = ownedAttempt(principal, attemptId);
    var version = versionOf(attempt);
    TpExam exam = examOf(attempt, version);
    List<RunQuestion> questions = version == null
        ? loadAttemptQuestions(attempt, null).stream().map(q -> toRunQuestion(exam, q)).toList()
        : version.snapshot().questions().stream().map(q -> new RunQuestion(q.id(), q.section(), q.taskType(),
            q.prompt(), q.body(), q.audioMode(), q.choices(), q.order(), Boolean.TRUE.equals(q.autoScore()),
            null, q.choiceIds())).toList();
    Map<Long, String> saved = answerRepository.findByAttemptId(attemptId).stream()
        .filter(a -> a.getAnswerText() != null)
        .collect(Collectors.toMap(TpAttemptAnswer::getQuestionId, TpAttemptAnswer::getAnswerText, (x, y) -> y));
    Duration timeLeft = Duration.between(now(attempt), attempt.getDeadlineAt());
    long remaining = Math.max(0, timeLeft.toSeconds() + (version != null && timeLeft.getNano() != 0 ? 1 : 0));
    return new AttemptView(attempt.getAttemptId(), exam.getExamCode(), exam.getKind(), exam.getTitle(),
        attempt.getStatus(), shown(attempt, attempt.getDeadlineAt()), remaining,
        questions, saved, disclaimerFor(exam.getKind()), version == null ? null : version.hash(),
        version == null ? null : runImages(version),
        // Long과 long을 섞으면 null인 Long을 풀다가 멈춘다(2026-12-26 회원 응시 다시 열기 실패). 둘 다 Long으로 맞춘다.
        version == null ? studyPackLimit(exam) : Long.valueOf(Duration.between(attempt.getStartedAt(), attempt.getDeadlineAt()).getSeconds()));
  }

  /** 학원이 만든 예상문제는 자료마다 제한 시간이 달라 화면에 알려 준다. 다른 종류는 화면이 정한 시간을 그대로 쓴다. */
  private static Long studyPackLimit(TpExam exam) {
    return KIND_STUDYPACK.equals(exam.getKind()) ? Long.valueOf(exam.getTimeLimitSec()) : null;
  }

  @Transactional
  public void saveAnswer(AuthenticatedPrincipal principal, Long attemptId, SaveAnswerRequest req) {
    TpAttempt attempt = ownedAttempt(principal, attemptId, true);
    requireInProgress(attempt);
    if (assignedDeadlineReached(attempt, now(attempt))) {
      throw new ResponseStatusException(HttpStatus.GONE, "시험 시간이 끝나 답안을 저장할 수 없습니다.");
    }
    requireQuestionInAttempt(loadAttemptQuestions(attempt, versionOf(attempt)).stream()
        .map(TpQuestion::getQuestionId).collect(Collectors.toSet()), req.questionId());
    validateAnswerSize(req.answerText());
    upsertAnswer(attemptId, req.questionId(), req.answerText(), null);
  }

  @Transactional
  public Scorecard submit(AuthenticatedPrincipal principal, Long attemptId, SubmitRequest req) {
    TpAttempt attempt = ownedAttempt(principal, attemptId, true);
    LocalDateTime now = now(attempt);
    // Replays return the stored result, including an attempt already finalized by a reader.
    boolean submitted = "SUBMITTED".equals(attempt.getStatus());
    boolean deadlineReached = assignedDeadlineReached(attempt, now);
    if (!submitted) {
      requireInProgress(attempt);
      if (deadlineReached && !now.isBefore(attempt.getDeadlineAt().plusSeconds(ASSIGNED_SUBMISSION_GRACE_SEC))) {
        throw new ResponseStatusException(HttpStatus.GONE, "제출 유예 시간이 끝났습니다. 응시 결과에서 확인해 주세요.");
      }
    }
    var version = versionOf(attempt);
    TpExam exam = examOf(attempt, version);
    if (!submitted) {
      // The grace period lets a delayed submit finalize saved answers; it does not reopen editing.
      attempt = grade(attempt, exam, version, deadlineReached ? null : req, now);
    }
    return toScorecard(attempt, exam, version);
  }

  /** {@link #closeExpiredUnversioned} 결과: 저장된 답으로 마감 시각에 채점함. */
  public static final String CLOSED_GRADED = "GRADED";
  /** {@link #closeExpiredUnversioned} 결과: 답이 하나도 없어 응시를 끝냄(ABANDONED, 점수·기록 없음). */
  public static final String CLOSED_ABANDONED = "ABANDONED";

  /**
   * 재원생 앱의 개인 배정 응시(배정 버전 없음)가 마감 + 유예(30초)를 넘긴 채 다시 열리거나 제출될 때 정리한다(2026-12-11).
   * 예전에는 며칠 뒤 「이어 풀기」로 열면 남은 시간 0초에서 화면 타이머가 빈 답안을 자동 제출해 0점·「걸린 시간 7543분」 기록이 남았다.
   * <ul>
   *   <li>저장된 답이 있으면 버전 배정 시험과 같이 그 답으로 <b>마감 시각에</b> 채점한다(걸린 시간 = 제한 시간). 요청의 새 답은 받지 않는다.</li>
   *   <li>답이 하나도 없으면 ABANDONED로 끝낸다(채점·점수 없음). 학생은 새 응시를 시작한다.</li>
   * </ul>
   * 마감 전, 이미 끝난 응시, 버전 배정 응시는 건드리지 않고 null을 돌려준다.
   */
  @Transactional
  public String closeExpiredUnversioned(AuthenticatedPrincipal principal, Long attemptId) {
    TpAttempt attempt = ownedAttempt(principal, attemptId, true);
    if (attempt.getAssignmentId() != null || !"IN_PROGRESS".equals(attempt.getStatus()) || attempt.getDeadlineAt() == null
        || now(attempt).isBefore(attempt.getDeadlineAt().plusSeconds(ASSIGNED_SUBMISSION_GRACE_SEC))) {
      return null;
    }
    boolean answered = answerRepository.findByAttemptId(attemptId).stream()
        .anyMatch(a -> a.getAnswerText() != null && !a.getAnswerText().isBlank());
    if (!answered) {
      attempt.setStatus(CLOSED_ABANDONED);
      attemptRepository.save(attempt);
      return CLOSED_ABANDONED;
    }
    grade(attempt, examOf(attempt, null), null, null, attempt.getDeadlineAt());
    return CLOSED_GRADED;
  }

  void finalizeExpiredAssignment(Long attemptId, LocalDateTime cutoff) {
    var attempt = attemptRepository.findForUpdate(attemptId).orElse(null);
    if (attempt == null || attempt.getAssignmentId() == null || !"IN_PROGRESS".equals(attempt.getStatus())
        || attempt.getDeadlineAt().isAfter(cutoff)) return;
    var version = versionOf(attempt);
    grade(attempt, examOf(attempt, version), version, null, attempt.getDeadlineAt());
  }

  private TpAttempt grade(TpAttempt attempt, TpExam exam, ExamVersions.Version version, SubmitRequest req, LocalDateTime now) {
    Long attemptId = attempt.getAttemptId();
    List<TpQuestion> questions = loadAttemptQuestions(attempt, version);
    Set<Long> questionIds = questions.stream().map(TpQuestion::getQuestionId).collect(Collectors.toSet());
    Map<Long, ExamVersions.Question> frozen = version == null ? Map.of() : version.snapshot().questions().stream()
        .collect(Collectors.toMap(ExamVersions.Question::id, q -> q));

    if (req != null && req.answers() != null) {
      for (SaveAnswerRequest a : req.answers()) {
        if (a.questionId() == null) continue;
        requireQuestionInAttempt(questionIds, a.questionId());
        validateAnswerSize(a.answerText());
        upsertAnswer(attemptId, a.questionId(), a.answerText(), null);
      }
    }

    Map<Long, TpAttemptAnswer> answers = answerRepository.findByAttemptId(attemptId).stream()
        .collect(Collectors.toMap(TpAttemptAnswer::getQuestionId, x -> x, (a, b) -> b));

    int autoTotal = 0, autoCorrect = 0;
    Map<String, int[]> bySection = new LinkedHashMap<>(); // [autoTotal, autoCorrect, totalCount, earnedPoints, maxPoints]
    for (TpQuestion q : questions) {
      int[] agg = bySection.computeIfAbsent(q.getSection(), k -> new int[5]);
      agg[2]++;
      int pts = q.getPoints() == null ? 0 : q.getPoints();
      agg[4] += pts;
      TpAttemptAnswer ans = answers.get(q.getQuestionId());
      if (Boolean.TRUE.equals(q.getAutoScore())) {
        String answer = ans == null ? null : ans.getAnswerText();
        if (frozen.containsKey(q.getQuestionId())) answer = frozen.get(q.getQuestionId()).answerLetters(answer);
        boolean correct = isCorrect(q, answer);
        if (ans == null) {
          upsertAnswer(attemptId, q.getQuestionId(), null, false);
        } else {
          ans.setIsCorrect(correct);
          ans.setUpdatedAt(now);
          answerRepository.save(ans);
        }
        if (correct) {
          autoTotal++; agg[0]++; agg[1]++; autoCorrect++; agg[3] += pts;
        } else {
          autoTotal++; agg[0]++;
        }
      }
    }

    String kind = exam.getKind();
    boolean sat = KIND_SAT.equals(kind);
    // 예비고1 모의고사도 내신처럼 맞힌 문항의 배점 합(문항당 1점)으로 채점한다.
    boolean naesin = KIND_NAESIN.equals(kind) || KIND_PREHIGH.equals(kind) || KIND_STUDYPACK.equals(kind);
    boolean toeic = KIND_TOEIC.equals(kind);
    boolean ap = KIND_AP.equals(kind);
    List<SectionScore> sections = new ArrayList<>();
    for (TpQuestion q : questions) {
      if (!sections.stream().anyMatch(s -> s.section().equals(q.getSection()))) {
        int[] agg = bySection.get(q.getSection());
        Double accuracy = agg[0] > 0 ? round1(100.0 * agg[1] / agg[0]) : null;
        // SAT은 TOEFL 밴드(1~6)를 쓰지 않고 영역 추정 점수(200~800)만 기록한다.
        // 내신 실전 연습은 맞힌 문항의 배점 합(만점 = 배점 합계)으로 채점한다.
        // TOEIC도 밴드를 쓰지 않고 영역 추정 점수(5~495)만 기록한다.
        Double band = agg[0] > 0 && !sat && !naesin && !toeic && !ap ? bandFor(accuracy) : null;
        // 삼항식에 int와 null을 섞으면 언박싱 NPE가 나므로 Integer로 나눠 정한다.
        Integer scaled = null;
        Integer scaleMax = null;
        // 오답만 다시 풀기(부분 응시)와 토익 10문제 연습은 몇 문항만 푼 것이라 SAT·TOEIC 추정 점수를 내지 않고 정답 수만 남긴다.
        boolean partial = attempt.getQuestionIdsJson() != null || isToeicDrill(exam.getExamCode());
        if (sat) {
          scaled = satSectionScaled(partial, agg[1], agg[0]);
          scaleMax = partial ? null : 800;
        } else if (toeic) {
          scaled = toeicSectionScaled(partial, agg[1], agg[0]);
          scaleMax = partial ? null : 495;
        } else if (naesin) {
          scaled = agg[3];
          scaleMax = agg[4];
        }
        sections.add(new SectionScore(q.getSection(), agg[2], agg[0], agg[0], agg[1], accuracy, band, scaled, scaleMax));
      }
    }
    sections.sort(Comparator.comparingInt(s -> sectionRank(kind, s.section())));
    // AP는 에세이까지 채점돼야 환산 점수가 나온다. 쓴 에세이가 있으면 채점이 끝난 뒤 ToeflAiScores가 채우고, 하나도 안 썼으면 지금 낸다.
    if (ap && attempt.getQuestionIdsJson() == null) {
      List<TpQuestion> essays = questions.stream().filter(q -> ApScores.ESSAY.equals(q.getSection())).toList();
      boolean written = essays.stream().map(q -> answers.get(q.getQuestionId()))
          .anyMatch(a -> a != null && a.getAnswerText() != null && !a.getAnswerText().isBlank());
      if (!written) {
        sections = new ArrayList<>(ApScores.scaled(sections, 0,
            essays.stream().mapToInt(q -> ApFrq.max(q.getTaskType(), q.getExplanation())).sum(), ApScores.mcMax(essays.isEmpty() ? null : essays.getFirst().getTaskType())));
      }
    }

    Double accuracy = autoTotal > 0 ? round1(100.0 * autoCorrect / autoTotal) : null;
    Double overall = overallBand(sections);

    attempt.setStatus("SUBMITTED");
    attempt.setSubmittedAt(now);
    attempt.setOvertime(now.isAfter(attempt.getDeadlineAt()));
    attempt.setAutoAccuracy(accuracy == null ? null : BigDecimal.valueOf(accuracy).setScale(2, RoundingMode.HALF_UP));
    attempt.setOverallBand(overall == null ? null : BigDecimal.valueOf(overall).setScale(1, RoundingMode.HALF_UP));
    try {
      attempt.setSectionScoresJson(objectMapper.writeValueAsString(sections));
    } catch (Exception ignored) {}
    return attemptRepository.save(attempt);
  }

  @Transactional(readOnly = true)
  public ReviewView review(AuthenticatedPrincipal principal, Long attemptId) {
    return reviewOf(ownedAttempt(principal, attemptId));
  }

  /**
   * 원장·지정 강사가 학생과 함께 보는 해설(2026-12-11 틀린 문항 점검). 권한은 호출자(StudentExamReviewService)가
   * 응시 기록(student_exam_results)의 사업체로 확인한 뒤에만 부른다. 화면은 학생 해설과 같은 모양을 받는다.
   */
  @Transactional(readOnly = true)
  public ReviewView reviewForStaff(Long attemptId) {
    return reviewOf(attemptRepository.findById(attemptId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "attempt not found")));
  }

  private ReviewView reviewOf(TpAttempt attempt) {
    Long attemptId = attempt.getAttemptId();
    if (!"SUBMITTED".equals(attempt.getStatus())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "attempt is not submitted yet");
    }
    var version = versionOf(attempt);
    TpExam exam = examOf(attempt, version);
    List<TpQuestion> questions = loadAttemptQuestions(attempt, version);
    Map<Long, ExamVersions.Question> frozen = version == null ? Map.of() : version.snapshot().questions().stream()
        .collect(Collectors.toMap(ExamVersions.Question::id, q -> q));
    Map<Long, TpAttemptAnswer> answers = answerRepository.findByAttemptId(attemptId).stream()
        .collect(Collectors.toMap(TpAttemptAnswer::getQuestionId, x -> x, (a, b) -> b));
    Map<Long, Integer> marks = version == null ? Map.of() : versions.marks(attemptId);
    List<ReviewItem> items = questions.stream().map(q -> {
      TpAttemptAnswer ans = answers.get(q.getQuestionId());
      String your = ans == null ? null : displayableAnswer(q, ans.getAnswerText());
      if (frozen.containsKey(q.getQuestionId())) your = frozen.get(q.getQuestionId()).answerLetters(your);
      Integer awarded = marks.get(q.getQuestionId());
      Boolean correct = ans == null ? null : ans.getIsCorrect();
      if (awarded != null && Boolean.TRUE.equals(q.getAutoScore())) correct = awarded > 0;
      return new ReviewItem(q.getQuestionId(), q.getSection(), q.getTaskType(), q.getPrompt(), q.getBodyText(),
          q.getAudioMode(), parseChoices(q.getChoicesJson()), your,
          Boolean.TRUE.equals(q.getAutoScore()) ? q.getAnswerKey() : null,
          correct, Boolean.TRUE.equals(q.getAutoScore()),
          q.getExplanation(), q.getOrderNo(), q.getKoHelpJson(), q.getPoints(), awarded);
    }).toList();
    return new ReviewView(attempt.getAttemptId(), exam.getTitle(), exam.getKind(),
        shown(attempt, attempt.getSubmittedAt()),
        Boolean.TRUE.equals(attempt.getOvertime()),
        attempt.getOverallBand() == null ? null : attempt.getOverallBand().doubleValue(),
        attempt.getAutoAccuracy() == null ? null : attempt.getAutoAccuracy().doubleValue(),
        readSectionScores(attempt), items, disclaimerFor(exam.getKind()), effectiveScore(attempt),
        totalMax(readSectionScores(attempt)), version == null ? null : version.hash(),
        version == null ? null : version.snapshot().images());
  }

  @Transactional(readOnly = true)
  public List<AttemptSummary> history(AuthenticatedPrincipal principal) {
    return history(principal, a -> a.getAssignmentId() == null);
  }

  @Transactional(readOnly = true)
  public List<AttemptSummary> history(AuthenticatedPrincipal principal, java.util.function.Predicate<TpAttempt> filter) {
    return attemptRepository.findByUserIdOrderByStartedAtDesc(principal.userId()).stream().filter(filter).map(a -> {
      var version = versionOf(a);
      TpExam exam = version == null ? examRepository.findById(a.getExamId()).orElse(null) : examOf(a, version);
      int count = version != null ? version.snapshot().questions().size() : a.getQuestionIdsJson() == null && exam != null
          ? (int) questionRepository.countByExamId(a.getExamId())
          : loadAttemptQuestionIds(a).size();
      List<SectionScore> sections = readSectionScores(a);
      return new AttemptSummary(a.getAttemptId(),
          exam == null ? null : exam.getExamCode(),
          exam == null ? null : exam.getKind(),
          exam == null ? "(deleted exam)" : exam.getTitle(),
          a.getStatus(), shown(a, a.getStartedAt()),
          shown(a, a.getSubmittedAt()),
          a.getOverallBand() == null ? null : a.getOverallBand().doubleValue(),
          a.getAutoAccuracy() == null ? null : a.getAutoAccuracy().doubleValue(),
          count, effectiveScore(a), totalMax(sections), correctCount(sections), autoCount(sections));
    }).toList();
  }

  @Transactional(readOnly = true)
  public LearningView learning(AuthenticatedPrincipal principal) {
    List<TpAttempt> attempts = attemptRepository.findByUserIdOrderByStartedAtDesc(principal.userId());
    long submitted = attempts.stream().filter(a -> "SUBMITTED".equals(a.getStatus())).count();
    long practice = attempts.stream().filter(a -> isKind(a, "PRACTICE")).count();
    long vocab = attempts.stream().filter(a -> isKind(a, "VOCAB")).count();
    Double best = attempts.stream()
        .filter(a -> "SUBMITTED".equals(a.getStatus()) && a.getOverallBand() != null)
        .map(a -> a.getOverallBand().doubleValue())
        .max(Double::compare).orElse(null);

    List<SectionScore> latestSections = new ArrayList<>();
    Map<String, LocalDateTime> seenAt = new HashMap<>();
    for (TpAttempt a : attempts) {
      if (!"SUBMITTED".equals(a.getStatus()) || !isKind(a, "PRACTICE")) continue;
      for (SectionScore s : readSectionScores(a)) {
        if (s.band() == null) continue;
        LocalDateTime at = a.getSubmittedAt() == null ? a.getStartedAt() : a.getSubmittedAt();
        if (!seenAt.containsKey(s.section()) || seenAt.get(s.section()).isBefore(at)) {
          seenAt.put(s.section(), at);
          boolean replaced = false;
          for (int i = 0; i < latestSections.size(); i++) {
            if (latestSections.get(i).section().equals(s.section())) { latestSections.set(i, s); replaced = true; break; }
          }
          if (!replaced) latestSections.add(s);
        }
      }
    }
    latestSections.sort(Comparator.comparingInt(s -> sectionRank(s.section())));

    List<TpAttemptAnswer> wrongs = answerRepository.findWrongAnswers(principal.userId());
    Map<Long, TpAttemptAnswer> latestWrongByQuestion = new LinkedHashMap<>();
    for (TpAttemptAnswer w : wrongs) { // wrongs는 answeredAt 내림차순
      latestWrongByQuestion.putIfAbsent(w.getQuestionId(), w);
    }
    List<WrongItem> wrongItems = new ArrayList<>();
    for (TpAttemptAnswer w : latestWrongByQuestion.values()) {
      TpQuestion q = questionRepository.findById(w.getQuestionId()).orElse(null);
      if (q == null) continue;
      TpExam exam = examRepository.findById(q.getExamId()).orElse(null);
      if (exam == null) continue;
      String prompt = q.getPrompt() == null ? "" : q.getPrompt();
      wrongItems.add(new WrongItem(q.getQuestionId(), exam.getExamId(), exam.getExamCode(), exam.getTitle(),
          exam.getKind(), q.getSection(), q.getTaskType(),
          prompt.length() > 90 ? prompt.substring(0, 90) + "…" : prompt, shownServerTime(w.getAnsweredAt()),
          q.getOrderNo()));
    }
    wrongItems.sort(Comparator.comparing(WrongItem::lastWrongAt, Comparator.nullsLast(Comparator.reverseOrder())));

    return new LearningView(attempts.size(), submitted, practice, vocab, best, latestSections,
        wrongItems.size(), wrongItems, BAND_DISCLAIMER);
  }

  // ===== 내부 =====

  private boolean isKind(TpAttempt a, String kind) {
    return examRepository.findById(a.getExamId()).map(e -> kind.equals(e.getKind())).orElse(false);
  }

  private TpAttempt ownedAttempt(AuthenticatedPrincipal principal, Long attemptId) {
    return ownedAttempt(principal, attemptId, false);
  }

  private TpAttempt ownedAttempt(AuthenticatedPrincipal principal, Long attemptId, boolean write) {
    // Assigned attempts are written under a current-read lock. No read-before-lock may
    // populate Hibernate's first-level cache with a stale status.
    boolean app = "STUDENT_APP".equals(principal.role());
    TpAttempt attempt = (write && app ? attemptRepository.findForUpdate(attemptId) : attemptRepository.findById(attemptId))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "attempt not found"));
    boolean owner = attempt.getUserId().equals(principal.userId());
    boolean admin = "ADMIN".equals(principal.role());
    if ((!owner && !admin) || (attempt.getAssignmentId() != null && (!app || !owner))) {
      // 타인의 attempt는 존재 자체를 노출하지 않는다.
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "attempt not found");
    }
    return attempt;
  }

  private void requireInProgress(TpAttempt attempt) {
    if (!"IN_PROGRESS".equals(attempt.getStatus())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "attempt already finished");
    }
  }

  private static boolean assignedDeadlineReached(TpAttempt attempt, LocalDateTime now) {
    return attempt.getAssignmentId() != null && !now.isBefore(attempt.getDeadlineAt());
  }

  private ExamVersions.Version versionOf(TpAttempt attempt) {
    return attempt.getExamVersionId() == null ? null : versions.get(attempt.getExamVersionId());
  }

  private static Map<String, String> runImages(ExamVersions.Version version) {
    Map<String, String> images = new HashMap<>();
    for (ExamVersions.Question q : version.snapshot().questions()) {
      var fields = new ArrayList<>(q.choices());
      fields.add(q.prompt());
      fields.add(q.body());
      for (String field : fields) {
        if (field != null) ExamVersions.IMAGE.matcher(field).results()
            .forEach(m -> images.put(m.group(1), version.snapshot().images().get(m.group(1))));
      }
    }
    return images;
  }

  private static LocalDateTime now(TpAttempt attempt) {
    return attempt.getAssignmentId() == null ? LocalDateTime.now() : LocalDateTime.now(ExamVersions.KST);
  }

  /**
   * 응시 시각을 화면에 보낼 한국 시간 글자("yyyy-MM-dd HH:mm:ss")로 바꾼다(2026-12-13, 재원생 실증 리허설 「제출 시각이 9시간 늦게 보임」).
   * 저장 규칙은 그대로 둔다: 반·학생 묶음 배정(assignmentId 있음) 응시는 이미 한국 시간으로 기록하고({@link #now(TpAttempt)}),
   * 그 밖의 응시(회원 연습·재원생 앱 개인 배정)는 서버 기본 시간대(운영 EC2 = UTC)로 기록한다.
   */
  static String shown(TpAttempt attempt, LocalDateTime t) {
    return shown(attempt, t, ZoneId.systemDefault());
  }

  static String shown(TpAttempt attempt, LocalDateTime t, ZoneId serverZone) {
    if (t == null) return null;
    return ISO.format(attempt.getAssignmentId() != null ? t : t.atZone(serverZone).withZoneSameInstant(KstTime.ZONE).toLocalDateTime());
  }

  /** 늘 서버 기본 시간대로 기록하는 칸(답 저장 시각 등)을 한국 시간 글자로. */
  static String shownServerTime(LocalDateTime t) {
    return t == null ? null : ISO.format(KstTime.toKst(t));
  }

  private TpExam examOf(TpAttempt attempt, ExamVersions.Version version) {
    if (version != null) return version.snapshot().asExam(attempt.getExamId());
    return examRepository.findById(attempt.getExamId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "exam not found"));
  }

  private List<Long> loadAttemptQuestionIds(TpAttempt attempt) {
    if (attempt.getQuestionIdsJson() == null) {
      return questionRepository.findByExamIdOrderByOrderNoAsc(attempt.getExamId())
          .stream().map(TpQuestion::getQuestionId).toList();
    }
    try {
      return objectMapper.readValue(attempt.getQuestionIdsJson(), new TypeReference<List<Long>>() {});
    } catch (Exception e) {
      return List.of();
    }
  }

  private List<TpQuestion> loadAttemptQuestions(TpAttempt attempt, ExamVersions.Version version) {
    if (version != null) return versions.questions(version);
    List<TpQuestion> all = questionRepository.findByExamIdOrderByOrderNoAsc(attempt.getExamId());
    if (attempt.getQuestionIdsJson() == null) return all;
    Set<Long> ids = new HashSet<>(loadAttemptQuestionIds(attempt));
    return all.stream().filter(q -> ids.contains(q.getQuestionId())).toList();
  }

  private void requireQuestionInAttempt(Set<Long> ids, Long questionId) {
    if (questionId == null || !ids.contains(questionId)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "question is not part of this attempt");
    }
  }

  private void validateAnswerSize(String answer) {
    if (answer != null && answer.length() > MAX_RECORDED_ANSWER_LEN) {
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "answer too large");
    }
    if (answer != null && !answer.startsWith("data:audio/") && !answer.startsWith(ApFrq.ANSWER_PREFIX) && answer.length() > MAX_TEXT_ANSWER_LEN) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "text answer too long");
    }
  }

  private void upsertAnswer(Long attemptId, Long questionId, String answerText, Boolean isCorrect) {
    LocalDateTime now = LocalDateTime.now();
    TpAttemptAnswer ans = answerRepository.findByAttemptIdAndQuestionId(attemptId, questionId)
        .orElseGet(() -> {
          TpAttemptAnswer n = new TpAttemptAnswer();
          n.setAttemptId(attemptId);
          n.setQuestionId(questionId);
          n.setAnsweredAt(now);
          return n;
        });
    ans.setAnswerText(answerText);
    if (isCorrect != null || ans.getIsCorrect() == null) ans.setIsCorrect(isCorrect);
    ans.setUpdatedAt(now);
    answerRepository.save(ans);
  }

  private boolean isCorrect(TpQuestion q, String answer) {
    if (answer == null || answer.isBlank() || q.getAnswerKey() == null) return false;
    if ("BUILD_SENTENCE".equals(q.getTaskType())) {
      return normalizeWords(answer).equals(normalizeWords(q.getAnswerKey()));
    }
    if (TASK_SAT_SPR.equals(q.getTaskType())) {
      return isSatSprCorrect(answer, q.getAnswerKey());
    }
    if (TASK_NAESIN_MULTI.equals(q.getTaskType())) {
      return isMultiChoiceCorrect(answer, q.getAnswerKey());
    }
    if (TASK_COMPLETE_THE_WORDS.equals(q.getTaskType())) {
      return isTypedWordCorrect(answer, q.getAnswerKey());
    }
    return answer.trim().equalsIgnoreCase(q.getAnswerKey().trim());
  }

  /**
   * iBT 「Complete the Words」는 실전처럼 빠진 글자를 직접 쓴다(2026-12-27). 정답 키는 「빠진 글자|완성 낱말」(예: ve|university)이고,
   * 둘 중 하나와 같으면 맞다. 대소문자·띄어쓰기·밑줄은 보지 않는다. 예전 객관식 키(A~D)도 같은 비교로 그대로 맞는다.
   */
  static boolean isTypedWordCorrect(String answer, String key) {
    if (answer == null || key == null) return false;
    String typed = lettersOnly(answer);
    if (typed.isEmpty()) return false;
    return Arrays.stream(key.split("\\|")).map(TestPrepService::lettersOnly).anyMatch(typed::equals);
  }

  private static String lettersOnly(String s) {
    return s.replaceAll("[\\s_]+", "").toLowerCase(java.util.Locale.ROOT);
  }

  private String normalizeWords(String s) {
    return Arrays.stream(s.trim().toLowerCase().split("\\s+")).collect(Collectors.joining(" "));
  }

  private String displayableAnswer(TpQuestion q, String raw) {
    if (raw == null) return null;
    if (raw.startsWith("data:audio/")) return "[녹음 응답 저장됨 — 길이 " + (raw.length() / 1024) + "KB]";
    return raw;
  }

  private static final Pattern FULL_ROUND = Pattern.compile("TP-(?:SAT-FULL|AP-[A-Z0-9]+)-(\\d+)");

  /** SAT·AP 실전은 1~2회에만 풀면서 한국어 해설을 볼 수 있다. 3회부터는 실제 시험처럼 영어만 나온다(해설 화면에는 모든 회차가 나온다). */
  static boolean koreanHelpInRun(String examCode) {
    Matcher m = FULL_ROUND.matcher(examCode == null ? "" : examCode);
    return !m.matches() || Integer.parseInt(m.group(1)) <= 2;
  }

  private RunQuestion toRunQuestion(TpExam exam, TpQuestion q) {
    return new RunQuestion(q.getQuestionId(), q.getSection(), q.getTaskType(), q.getPrompt(), q.getBodyText(),
        q.getAudioMode(), parseChoices(q.getChoicesJson()), q.getOrderNo(), Boolean.TRUE.equals(q.getAutoScore()),
        koreanHelpInRun(exam.getExamCode()) ? q.getKoHelpJson() : null);
  }

  private List<String> parseChoices(String json) {
    if (json == null || json.isBlank()) return List.of();
    try {
      return objectMapper.readValue(json, new TypeReference<List<String>>() {});
    } catch (Exception e) {
      return List.of();
    }
  }

  private List<SectionScore> readSectionScores(TpAttempt attempt) {
    return readSectionScores(attempt.getSectionScoresJson());
  }

  Integer scoreFromSections(String json) {
    return totalScaled(readSectionScores(json));
  }

  private List<SectionScore> readSectionScores(String json) {
    if (json == null) return List.of();
    try {
      return objectMapper.readValue(json, new TypeReference<List<SectionScore>>() {});
    } catch (Exception e) {
      return List.of();
    }
  }

  Integer effectiveScore(TpAttempt attempt) {
    return attempt.getTeacherScore() == null ? totalScaled(readSectionScores(attempt)) : attempt.getTeacherScore();
  }

  private Scorecard toScorecard(TpAttempt attempt, TpExam exam, ExamVersions.Version version) {
    return new Scorecard(attempt.getAttemptId(), exam.getTitle(),
        shown(attempt, attempt.getSubmittedAt()),
        Boolean.TRUE.equals(attempt.getOvertime()),
        attempt.getOverallBand() == null ? null : attempt.getOverallBand().doubleValue(),
        attempt.getAutoAccuracy() == null ? null : attempt.getAutoAccuracy().doubleValue(),
        readSectionScores(attempt), disclaimerFor(exam.getKind()), exam.getKind(),
        effectiveScore(attempt), totalMax(readSectionScores(attempt)), version == null ? null : version.hash());
  }

  private Set<Long> wrongQuestionIds(Long userId) {
    return answerRepository.findWrongAnswers(userId).stream()
        .map(TpAttemptAnswer::getQuestionId).collect(Collectors.toSet());
  }

  /**
   * iBT·어휘·SAT·TOEIC 이용 범위(대표 결정 2026-11-22): 로그인한 일반 회원은 종류(kind)마다 첫 세트만 풀고,
   * 관리자와 재원생은 모든 세트를 푼다. 첫 세트 = 그 종류의 게시된 세트 가운데 exam_id가 가장 작은 것.
   * 이미 시작한 응시의 이어 풀기·결과 보기는 막지 않는다(시작만 막는다).
   */
  private void requireFirstSetOrFullAccess(AuthenticatedPrincipal principal, TpExam exam) {
    if (TpExam.isNumberedFirstSet(exam.getExamCode()) || exam.getExamCode().equals(firstSetCode(exam.getKind())) || naesinAccessService.hasFullAccess(principal)) return;
    throw new ResponseStatusException(HttpStatus.FORBIDDEN, FIRST_SET_ONLY_MESSAGE);
  }

  /** 그 종류에서 일반 회원에게 열린 첫 세트의 시험 코드. 게시된 세트가 없으면 null. */
  @Transactional(readOnly = true)
  public String firstSetCode(String kind) {
    return examRepository.findByKindAndStatusOrderByExamIdAsc(kind, "PUBLISHED").stream()
        .findFirst().map(TpExam::getExamCode).orElse(null);
  }

  /** 고른 파트(task_type)와 유형(해설 꼬리표)에 맞는 문항인지. 둘 다 주면 둘 다 맞아야 한다. */
  static boolean matchesFocus(TpQuestion q, List<String> taskTypes, String focusTag) {
    if (taskTypes != null && !taskTypes.isEmpty() && !taskTypes.contains(q.getTaskType())) return false;
    if (focusTag != null && !focusTag.isBlank() && !focusTag.trim().equals(ToeicFocus.label(q.getExplanation()))) return false;
    return true;
  }

  /**
   * TOEIC 파트·유형만 골라 풀 때의 시간. 문항마다 시간을 더해 분 단위로 올린다(최소 1분).
   * <ul>
   *   <li>읽기: 실제 시험의 Reading 75분 ÷ 100문항 = 문항당 45초({@link ToeicFocus#READING_SEC_PER_QUESTION}).</li>
   *   <li>듣기: 실제 시험은 45분 ÷ 100문항 = 27초지만, 이 화면은 대본을 문항마다 브라우저 음성으로 다시 읽어 주므로
   *       27초로는 모자란다. 듣기는 그 세트의 문항당 시간(세트 시간 ÷ 세트 문항 수)과 27초 가운데 긴 쪽을 쓴다.</li>
   * </ul>
   * 예) Part 5 30문항 → 22.5분 → 23분, Part 5·6 46문항 → 34.5분 → 35분, Part 7 끝 25문항 → 18.75분 → 19분.
   */
  static int toeicPartialTimeLimitSec(List<TpQuestion> selected, int examLimitSec, int examTotal) {
    double listeningEach = Math.max(ToeicFocus.LISTENING_SEC_PER_QUESTION, examTotal > 0 ? (double) examLimitSec / examTotal : 0);
    double sec = 0;
    for (TpQuestion q : selected) {
      sec += "LISTENING".equals(q.getSection()) ? listeningEach : ToeicFocus.READING_SEC_PER_QUESTION;
    }
    return (int) Math.max(60, (long) Math.ceil(sec / 60.0) * 60);
  }

  /** 토익 10문제 연습(TP-TOEIC-DRILL-nn): 문항이 적어 추정 점수를 내지 않고 맞힌 개수만 보여 준다. */
  public static boolean isToeicDrill(String examCode) {
    return examCode != null && examCode.startsWith("TP-TOEIC-DRILL-");
  }

  static String disclaimerFor(String kind) {
    if (KIND_NAESIN.equals(kind)) return NAESIN_DISCLAIMER;
    if (KIND_PREHIGH.equals(kind)) return PREHIGH_DISCLAIMER;
    if (KIND_STUDYPACK.equals(kind)) return STUDYPACK_DISCLAIMER;
    if (KIND_TOEIC.equals(kind)) return TOEIC_DISCLAIMER;
    if (KIND_AP.equals(kind)) return AP_DISCLAIMER;
    return KIND_SAT.equals(kind) ? SAT_DISCLAIMER : BAND_DISCLAIMER;
  }

  /** 점수 만점 합계(SAT 1600, TOEIC은 영역당 495, 내신은 배점 합계). 만점이 기록되지 않은 섹션이 있으면 null. */
  static Integer totalMax(List<SectionScore> sections) {
    if (sections.isEmpty() || sections.stream().anyMatch(s -> s.scaleMax() == null)) return null;
    return sections.stream().mapToInt(SectionScore::scaleMax).sum();
  }

  /** SAT 영역 추정 점수: 200 + round(정답 비율 × 60) × 10 → 200~800 (10점 단위). 공식 환산표가 아니다. */
  static Integer satScaledFor(int correct, int total) {
    if (total <= 0) return null;
    double ratio = Math.max(0, Math.min(1, (double) correct / total));
    return 200 + (int) Math.round(ratio * 60) * 10;
  }

  /** SAT 응시의 영역 추정 점수. 부분 응시(오답만 다시 풀기)는 점수를 내지 않는다(null). */
  static Integer satSectionScaled(boolean partial, int correct, int total) {
    return partial ? null : satScaledFor(correct, total);
  }

  /**
   * TOEIC 영역(듣기·읽기) 추정 점수: 5 + round(정답 비율 × 98) × 5 → 5~495 (5점 단위).
   * ETS 환산표가 아니라 정답 비율을 점수 범위에 그대로 편 F2R 내부 추정치다.
   */
  static Integer toeicScaledFor(int correct, int total) {
    if (total <= 0) return null;
    double ratio = Math.max(0, Math.min(1, (double) correct / total));
    return 5 + (int) Math.round(ratio * 98) * 5;
  }

  /** TOEIC 응시의 영역 추정 점수. 부분 응시(오답만 다시 풀기)는 점수를 내지 않는다(null). */
  static Integer toeicSectionScaled(boolean partial, int correct, int total) {
    return partial ? null : toeicScaledFor(correct, total);
  }

  /** 영역별 맞힌 문항 수 합계. 채점 기록이 없으면(제출 전) null. 내 점수 화면이 부분 응시의 "정답 수 / 문항 수"에 쓴다. */
  static Integer correctCount(List<SectionScore> sections) {
    return sections.isEmpty() ? null : Integer.valueOf(sections.stream().mapToInt(SectionScore::correct).sum());
  }

  /** 영역별 자동 채점 문항 수 합계. 채점 기록이 없으면(제출 전) null. */
  static Integer autoCount(List<SectionScore> sections) {
    return sections.isEmpty() ? null : Integer.valueOf(sections.stream().mapToInt(SectionScore::autoCount).sum());
  }

  /** SAT 합계(400~1600). 영역 점수가 하나도 없으면 null. */
  static Integer totalScaled(List<SectionScore> sections) {
    List<Integer> scaled = sections.stream().map(SectionScore::scaled).filter(Objects::nonNull).toList();
    if (scaled.isEmpty()) return null;
    return scaled.stream().mapToInt(Integer::intValue).sum();
  }

  /**
   * 내신 "모두 고르면" 채점. 고른 기호 묶음과 정답 기호 묶음이 순서와 상관없이 똑같아야 정답이다
   * (하나라도 빠지거나 더 고르면 오답, 실제 학교 시험과 같다).
   */
  static boolean isMultiChoiceCorrect(String answer, String answerKey) {
    if (answer == null || answerKey == null) return false;
    Set<String> given = letterSet(answer);
    return !given.isEmpty() && given.equals(letterSet(answerKey));
  }

  private static Set<String> letterSet(String s) {
    return Arrays.stream(s.split(",")).map(x -> x.trim().toUpperCase()).filter(x -> !x.isEmpty())
        .collect(Collectors.toCollection(TreeSet::new));
  }

  /**
   * SAT 주관식 채점. answerKey는 허용 답을 '|'로 나열한다(예: "21/2|10.5").
   * 공백을 뺀 문자열이 같거나, 분수·소수를 수로 바꿔 같은 값이면 정답이다.
   */
  static boolean isSatSprCorrect(String answer, String answerKey) {
    if (answer == null || answerKey == null) return false;
    String given = answer.replaceAll("\\s+", "");
    if (given.isEmpty() || given.length() > 6) return false;
    Double givenValue = parseSatNumber(given);
    for (String raw : answerKey.split("\\|")) {
      String accepted = raw.replaceAll("\\s+", "");
      if (accepted.isEmpty()) continue;
      if (accepted.equals(given)) return true;
      Double acceptedValue = parseSatNumber(accepted);
      if (givenValue != null && acceptedValue != null && Math.abs(givenValue - acceptedValue) < 1e-9) return true;
      if (givenValue != null && acceptedValue != null && fillsSprWithCutOrRoundedDecimal(given, givenValue, acceptedValue)) {
        return true;
      }
    }
    return false;
  }

  /**
   * 디지털 SAT 입력 규칙: 너무 긴 소수는 입력칸(양수 5자, 음수 6자)을 다 채워 자르거나 반올림해 넣는다.
   * 예) 2/3 → .6666, .6667, 0.666, 0.667 정답 / 0.66, .67 오답(칸을 다 채우지 않음).
   */
  static boolean fillsSprWithCutOrRoundedDecimal(String given, double givenValue, double acceptedValue) {
    int dot = given.indexOf('.');
    if (dot < 0 || given.indexOf('/') >= 0) return false;
    int maxLen = given.startsWith("-") ? 6 : 5;
    if (given.length() < maxLen) return false;
    int decimals = given.length() - dot - 1;
    if (decimals <= 0) return false;
    double scale = Math.pow(10, decimals);
    double cut = (acceptedValue < 0 ? Math.ceil(acceptedValue * scale) : Math.floor(acceptedValue * scale)) / scale;
    double rounded = Math.round(acceptedValue * scale) / scale;
    return Math.abs(givenValue - cut) < 1e-9 || Math.abs(givenValue - rounded) < 1e-9;
  }

  /** "-3", ".75", "7/2", "-1/4" 형태만 수로 바꾼다. 그 밖의 문자열은 null. */
  static Double parseSatNumber(String s) {
    if (s == null || !s.matches("-?(\\d+(\\.\\d*)?|\\.\\d+)(/\\d+(\\.\\d*)?)?")) return null;
    int slash = s.indexOf('/');
    try {
      if (slash < 0) return Double.parseDouble(s);
      double num = Double.parseDouble(s.substring(0, slash));
      double den = Double.parseDouble(s.substring(slash + 1));
      if (den == 0) return null;
      return num / den;
    } catch (NumberFormatException e) {
      return null;
    }
  }

  static Double bandFor(double accuracyPercent) {
    if (accuracyPercent >= 95) return 6.0;
    if (accuracyPercent >= 88) return 5.5;
    if (accuracyPercent >= 80) return 5.0;
    if (accuracyPercent >= 70) return 4.5;
    if (accuracyPercent >= 60) return 4.0;
    if (accuracyPercent >= 50) return 3.5;
    if (accuracyPercent >= 40) return 3.0;
    if (accuracyPercent >= 30) return 2.5;
    if (accuracyPercent >= 20) return 2.0;
    return 1.5;
  }

  static Double overallBand(List<SectionScore> sections) {
    List<Double> bands = sections.stream().map(SectionScore::band).filter(Objects::nonNull).toList();
    if (bands.isEmpty()) return null;
    double avg = bands.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    return Math.round(avg * 2.0) / 2.0; // ETS와 동일하게 0.5 단위 반올림
  }

  private static double round1(double v) {
    return Math.round(v * 10.0) / 10.0;
  }

  /** 점수표의 영역 순서. TOEIC은 실제 시험 순서대로 듣기 → 읽기, 그 밖은 기존 순서. */
  static int sectionRank(String kind, String section) {
    if (KIND_TOEIC.equals(kind)) {
      int i = TOEIC_SECTION_ORDER.indexOf(section);
      return i < 0 ? 99 : i;
    }
    return sectionRank(section);
  }

  private static int sectionRank(String section) {
    int i = PRACTICE_SECTION_ORDER.indexOf(section);
    return i < 0 ? 99 : i;
  }

  /** 풀던 응시에서 답을 적은 문항. */
  public java.util.Set<Long> answeredQuestions(Long attemptId) {
    return answerRepository.findByAttemptId(attemptId).stream()
        .filter(a -> a.getAnswerText() != null && !a.getAnswerText().isBlank())
        .map(TpAttemptAnswer::getQuestionId).collect(java.util.stream.Collectors.toSet());
  }
}
