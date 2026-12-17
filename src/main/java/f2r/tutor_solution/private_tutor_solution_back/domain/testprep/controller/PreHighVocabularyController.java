package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighAttemptRecorder;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighSheet;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighTimeLimits;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyAttempt.State;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighWordGloss;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighWordGlossSource;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyBank;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyBank.Question;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.server.ResponseStatusException;

@Controller
public final class PreHighVocabularyController {
  private static final String PAGE = "/naesintest/pre-high/part{part:[47]}/{round}";
  private static final String API = "/api/naesintest/pre-high/part";

  /** untimed: 「타이머 없이 풀기」로 시작할 때 true(start에서만 쓴다). */
  public record Action(String action, UUID attempt, int number, int choice, Boolean untimed) {
    public Action(String action, UUID attempt, int number, int choice) {
      this(action, attempt, number, choice, false);
    }

    boolean timerOff() { return Boolean.TRUE.equals(untimed); }
  }

  private final PreHighVocabularyBank bank;
  private final List<String> origins;
  private final PreHighAttemptRecorder recorder;
  private PreHighWordGlossSource glossSource;

  public PreHighVocabularyController(PreHighVocabularyBank bank, List<String> origins) {
    this(bank, origins, PreHighAttemptRecorder.NONE);
  }

  /** recorder: 다 푼 응시를 학원 학생의 새 응시 기록에 남긴다(학원에 연결되지 않은 회원은 그대로 세션 응시). */
  @Autowired
  public PreHighVocabularyController(PreHighVocabularyBank bank,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins,
      PreHighAttemptRecorder recorder) {
    this.bank = bank;
    this.origins = origins;
    this.recorder = recorder;
  }

  @GetMapping(PAGE)
  public String test(@PathVariable int part, @PathVariable int round, Model model) {
    questions(part, round);
    model.addAttribute("round", round);
    model.addAttribute("part", part);
    model.addAttribute("examTitle", part == 7 ? "고2 어휘 모의고사" : "고1 수능 대비 어휘 모의고사");
    model.addAttribute("examApi", API + part + "/" + round);
    model.addAttribute("meaningSeconds", PreHighTimeLimits.vocabularySeconds(part == 7, false));
    model.addAttribute("clozeSeconds", PreHighTimeLimits.vocabularySeconds(part == 7, true));
    return "prehigh/vocabulary";
  }

  @PostMapping(API + "{part:[47]}/{round}")
  public ResponseEntity<State> act(@PathVariable int part, @PathVariable int round, @RequestBody Action command,
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      @RequestHeader(value = "Origin", required = false) String origin) {
    if (origin == null || !origins.contains(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    if (command.action() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    var questions = questions(part, round);
    var session = request.getSession();
    String prefix = part == 4 ? "pre-high-vocabulary:" : "pre-high-vocabulary-part7:";
    String key = prefix + principal.userId() + ":" + round;
    synchronized (session) {
      var attempt = (PreHighVocabularyAttempt) session.getAttribute(key);
      Instant now = Instant.now();
      if ("start".equals(command.action())) {
        // 다른 방식(제한 시간/타이머 없이)으로 시작하면 새로 푼다.
        if (attempt == null || attempt.untimed() != command.timerOff()) {
          attempt = new PreHighVocabularyAttempt(questions, now, part == 7, command.timerOff());
          session.setAttribute(key, attempt);
        }
        return noStore(record(principal, part, round, attempt, attempt.state(now), now));
      }
      if (attempt == null || !attempt.id().equals(command.attempt())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT);
      }
      try {
        return switch (command.action()) {
          case "state", "next" -> noStore(record(principal, part, round, attempt, attempt.state(now), now));
          case "answer" -> noStore(record(principal, part, round, attempt,
              attempt.answer(command.number(), command.choice(), now), now));
          case "restart" -> {
            if (attempt.finished()) {
              attempt = new PreHighVocabularyAttempt(questions, now, part == 7, attempt.untimed());
              session.setAttribute(key, attempt);
            }
            yield noStore(attempt.state(now));
          }
          default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        };
      } catch (IllegalArgumentException error) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage());
      }
    }
  }

  /** 다 풀었으면 응시 기록에 알린다(같은 응시는 한 번만 남는다). */
  private State record(AuthenticatedPrincipal principal, int part, int round, PreHighVocabularyAttempt attempt, State state,
      Instant now) {
    var sheet = PreHighSheet.of(part, round, attempt, state, now);
    if (sheet != null) recorder.finished(principal, sheet);
    return withGloss(state);
  }

  /** 채점 결과의 문항마다 보기별 오답 이유 해설을 붙인다(사전이 없으면 그대로). */
  State withGloss(State state) {
    if (glossSource == null || state == null || state.results() == null) return state;
    PreHighWordGloss gloss = glossSource.get();
    var results = state.results().stream().map(r -> {
      Question q = r.question();
      String explanation = q.sentence() == null
          ? gloss.meaningExplanation(q.term(), q.meaning(), q.choices(), q.answer())
          : gloss.clozeExplanation(q.completed(), q.translation(), q.meaning(), q.choices(), q.answer());
      return new PreHighVocabularyAttempt.Result(r.number(), r.chosen(), q, r.completed(), explanation);
    }).toList();
    return new State(state.id(), state.remainingMillis(), state.count(), state.item(), state.score(), results,
        state.untimed());
  }

  @Autowired(required = false)
  void setGlossSource(PreHighWordGlossSource glossSource) {
    this.glossSource = glossSource;
  }

  private List<Question> questions(int part, int round) {
    var questions = bank.get(part, round);
    if (questions == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return questions;
  }

  private static ResponseEntity<State> noStore(State state) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(state);
  }
}
