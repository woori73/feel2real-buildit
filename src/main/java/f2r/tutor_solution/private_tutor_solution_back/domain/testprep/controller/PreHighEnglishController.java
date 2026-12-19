package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighAttemptRecorder;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighSheet;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishAttempt.State;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighWordGloss;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighWordGlossSource;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore.Round;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighPart2Store;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighTimeLimits;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighPart6Store;
import java.nio.charset.StandardCharsets;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarBank;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarQuestionPdf;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyBank;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
public class PreHighEnglishController {
  private static final String PAGE = "/naesintest/pre-high";
  private static final String API = "/api/naesintest/pre-high";
  /** 2부(고1 실전 독해 모의고사 18~45번) 화면·API 주소. */
  private static final String PAGE2 = PAGE + "/part2";
  private static final String API2 = API + "/part2";
  /** 6부(고2 실전 독해 모의고사 18~45번) 화면·API 주소. 흐름은 2부와 같다. */
  private static final String PAGE6 = PAGE + "/part6";
  private static final String API6 = API + "/part6";
  private static final String ADMIN = "/api/admin/pre-high-english";
  private static final MediaType WEBP = MediaType.parseMediaType("image/webp");

  /** untimed: 「타이머 없이 풀기」로 시작할 때 true(start에서만 쓴다). */
  public record Action(String action, UUID attempt, int number, int choice, Boolean untimed) {
    public Action(String action, UUID attempt, int number, int choice) {
      this(action, attempt, number, choice, false);
    }

    boolean timerOff() { return Boolean.TRUE.equals(untimed); }
  }
  public record ReadingImages(String question, String passage) {}
  public record Grade2State(@JsonUnwrapped State state,
      @JsonInclude(JsonInclude.Include.NON_NULL) List<ReadingImages> images) {}
  public record GrammarAction(String action, UUID attempt, Integer number, Integer choice, Boolean untimed) {
    public GrammarAction(String action, UUID attempt, Integer number, Integer choice) {
      this(action, attempt, number, choice, false);
    }
  }
  public record PdfGroup(String label, String path, int first, int last) {}

  private final PreHighEnglishStore store;
  private final PreHighPart2Store part2;
  private final PreHighPart6Store part6;
  private final PreHighGrammarBank grammar;
  private final List<String> origins;
  private final PreHighAttemptRecorder recorder;
  private PreHighWordGlossSource glossSource;

  public PreHighEnglishController(PreHighEnglishStore store, PreHighPart2Store part2, PreHighPart6Store part6,
      PreHighGrammarBank grammar, List<String> origins) {
    this(store, part2, part6, grammar, origins, PreHighAttemptRecorder.NONE);
  }

  /** recorder: 채점이 끝난 응시를 학원 학생의 새 응시 기록에 남긴다(학원에 연결되지 않은 회원은 그대로 세션 응시). */
  @Autowired
  public PreHighEnglishController(PreHighEnglishStore store, PreHighPart2Store part2, PreHighPart6Store part6,
      PreHighGrammarBank grammar,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins,
      PreHighAttemptRecorder recorder) {
    this.store = store;
    this.part2 = part2;
    this.part6 = part6;
    this.grammar = grammar;
    this.origins = origins;
    this.recorder = recorder;
  }

  @GetMapping(PAGE)
  public String list(Model model, @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    model.addAttribute("rounds", store.list());
    model.addAttribute("grade2Rounds", store.listGrade2());
    model.addAttribute("part2Rounds", part2.list());
    model.addAttribute("part6Rounds", part6.list());
    model.addAttribute("loggedIn", principal != null);
    model.addAttribute("grammarChapters", grammar.list());
    model.addAttribute("grammarFinalRounds", grammar.finalRounds());
    model.addAttribute("gradeTwoVocabularyRoundCount", PreHighVocabularyBank.GRADE_TWO_ROUND_COUNT);
    model.addAttribute("vocabularyRoundCount", PreHighVocabularyBank.ROUND_COUNT);
    model.addAttribute("canInstall", principal != null && "ADMIN".equals(principal.role()));
    return "prehigh/list";
  }

  @GetMapping(PAGE + "/grammar/{exam}")
  public String grammarTest(@PathVariable String exam, Model model,
      @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    var content = grammar.get(exam);
    if (content == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    String firstPart = grammar.firstPartForPreviousChapter(exam);
    if (firstPart != null) return "redirect:" + PAGE + "/grammar/" + firstPart;
    model.addAttribute("examTitle", content.title());
    model.addAttribute("examApi", API + "/grammar/" + exam);
    model.addAttribute("count", content.questions().size());
    model.addAttribute("seconds", PreHighTimeLimits.GRAMMAR_SECONDS);
    if (principal != null && "ADMIN".equals(principal.role())) {
      model.addAttribute("pdfPath", ADMIN + "/grammar/" + exam + "/questions");
    }
    return "prehigh/grammar";
  }

  @GetMapping(ADMIN + "/grammar/{exam}/questions/{number}/pdf")
  public ResponseEntity<byte[]> grammarQuestionPdf(@PathVariable String exam, @PathVariable int number,
      @AuthenticationPrincipal AuthenticatedPrincipal principal) throws IOException {
    if (principal == null || !"ADMIN".equals(principal.role())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    var content = grammar.get(exam);
    if (content == null || number < 1 || number > content.questions().size()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    byte[] pdf = PreHighGrammarQuestionPdf.render(content.title(), number, content.questions().get(number - 1));
    String filename = "F2R-grammar-" + exam + "-Q" + number + ".pdf";
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
        .body(pdf);
  }

  @PostMapping(API + "/grammar/{exam}")
  public ResponseEntity<PreHighGrammarAttempt.State> grammarAct(@PathVariable String exam, @RequestBody GrammarAction command,
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      @RequestHeader(value = "Origin", required = false) String origin) {
    checkOrigin(origin);
    var content = grammar.get(exam);
    if (content == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    if (command.action() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    HttpSession session = request.getSession();
    String key = "pre-high-grammar:" + principal.userId() + ":" + exam;
    synchronized (session) {
      var attempt = (PreHighGrammarAttempt) session.getAttribute(key);
      Instant now = Instant.now();
      boolean untimed = Boolean.TRUE.equals(command.untimed());
      if ("start".equals(command.action())) {
        // 다른 방식(제한 시간/타이머 없이)으로 시작하면 새로 푼다.
        if (attempt == null || attempt.untimed() != untimed) {
          attempt = new PreHighGrammarAttempt(content, now, untimed);
          session.setAttribute(key, attempt);
        }
        return noStore(recordGrammar(principal, exam, attempt, attempt.act("state", 0, 0, now), now));
      }
      if (attempt == null || !attempt.id().equals(command.attempt())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT);
      }
      if ("restart".equals(command.action())) {
        if (attempt.finished()) {
          attempt = new PreHighGrammarAttempt(content, now, attempt.untimed());
          session.setAttribute(key, attempt);
        }
        return noStore(recordGrammar(principal, exam, attempt, attempt.act("state", 0, 0, now), now));
      }
      try {
        return noStore(recordGrammar(principal, exam, attempt, attempt.act(command.action(),
            Objects.requireNonNullElse(command.number(), 0), Objects.requireNonNullElse(command.choice(), 0), now), now));
      } catch (IllegalArgumentException error) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage());
      }
    }
  }

  @GetMapping(PAGE + "/{round}")
  public String test(@PathVariable int round, Model model,
      @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return testPage(store.get(round), 1, model, principal);
  }

  /** 2부 응시 화면: 18~45번 28문항, 이어서 어휘 50문항(제한 시간은 PreHighTimeLimits). */
  @GetMapping(PAGE2 + "/{round}")
  public String testPart2(@PathVariable int round, Model model,
      @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return testPage(part2.get(round), 2, model, principal);
  }

  /** 6부 응시 화면: 2부와 같은 18~45번 28문항 + 어휘 50문항(독해 50분). */
  @GetMapping(PAGE6 + "/{round}")
  public String testPart6(@PathVariable int round, Model model,
      @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return testPage(part6.get(round), 6, model, principal);
  }

  @GetMapping(PAGE + "/part5/{round}")
  public String testPart5(@PathVariable int round, Model model,
      @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return testPage(store.getGrade2(round), 5, model, principal);
  }

  private String testPage(Round content, int part, Model model, AuthenticatedPrincipal principal) {
    if (content == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    int round = content.number();
    model.addAttribute("round", round);
    boolean practice = part == 2 || part == 6;
    model.addAttribute("part", part);
    model.addAttribute("readingLimit", PreHighTimeLimits.label(PreHighTimeLimits.readingSeconds(part)));
    model.addAttribute("readingClock", PreHighTimeLimits.clock(PreHighTimeLimits.readingSeconds(part)));
    model.addAttribute("wordSeconds", PreHighTimeLimits.wordSeconds(part));
    model.addAttribute("api", (part == 1 ? API : API + "/part" + part) + "/" + round);
    model.addAttribute("numbers", practice ? PreHighPart2Store.numbers() : List.of());
    model.addAttribute("shared", content.reading().stream().map(item -> item.passage() != null).toList());
    if (principal != null && "ADMIN".equals(principal.role())) {
      String base = ADMIN + (part == 1 ? "/rounds/" : "/part" + part + "/") + round;
      int first = practice ? PreHighPart2Store.FIRST_NUMBER : 1;
      model.addAttribute("pdfGroups", List.of(
          new PdfGroup("독해", base + "/reading", first, first + content.reading().size() - 1),
          new PdfGroup("어휘", base + "/vocabulary", 1, content.words().size())));
    }
    return "prehigh/test";
  }

  /** 2부 전체 문제지 PDF 내려받기. 관리자 전용(/api/admin/**은 보안 설정에서도 ADMIN만 연다). */
  @GetMapping(ADMIN + "/part2/{round}/paper.pdf")
  public ResponseEntity<byte[]> paperPart2(@PathVariable int round,
      @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    if (principal == null || !"ADMIN".equals(principal.role())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    return paper(part2.paper(round), "F2R_고1_실전독해_모의고사_" + round + "회_문제지.pdf");
  }

  /** 6부 전체 문제지 PDF 내려받기. 2부와 같이 관리자 전용. */
  @GetMapping(ADMIN + "/part6/{round}/paper.pdf")
  public ResponseEntity<byte[]> paperPart6(@PathVariable int round,
      @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    if (principal == null || !"ADMIN".equals(principal.role())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    return paper(part6.paper(round), "F2R_고2_실전독해_모의고사_" + round + "회_문제지.pdf");
  }

  private static ResponseEntity<byte[]> paper(byte[] pdf, String name) {
    if (pdf == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
        .header("Content-Disposition", ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString())
        .body(pdf);
  }

  @PostMapping(API + "/{round}")
  public ResponseEntity<State> act(@PathVariable int round, @RequestBody Action command,
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      @RequestHeader(value = "Origin", required = false) String origin) {
    checkOrigin(origin);
    var content = store.get(round);
    if (content == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return noStore(run(content, 1, attemptKey(principal, round), command, request, principal));
  }

  @PostMapping(API2 + "/{round}")
  public ResponseEntity<State> actPart2(@PathVariable int round, @RequestBody Action command,
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      @RequestHeader(value = "Origin", required = false) String origin) {
    checkOrigin(origin);
    var content = part2.get(round);
    if (content == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return noStore(run(content, 2, part2Key(principal, round), command, request, principal));
  }

  @PostMapping(API6 + "/{round}")
  public ResponseEntity<State> actPart6(@PathVariable int round, @RequestBody Action command,
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      @RequestHeader(value = "Origin", required = false) String origin) {
    checkOrigin(origin);
    var content = part6.get(round);
    if (content == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return noStore(run(content, 6, part6Key(principal, round), command, request, principal));
  }

  @PostMapping(API + "/part5/{round}")
  public ResponseEntity<Grade2State> actPart5(@PathVariable int round, @RequestBody Action command,
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      @RequestHeader(value = "Origin", required = false) String origin) {
    checkOrigin(origin);
    var content = store.getGrade2(round);
    if (content == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    State state = run(content, 5, grade2Key(principal, round), command, request, principal);
    // Send the reading images with start/resume, so navigating questions needs no session-backed image requests.
    List<ReadingImages> images = "start".equals(command.action()) || "restart".equals(command.action())
        ? content.reading().stream().map(item -> new ReadingImages(item.image(), item.passage())).toList()
        : null;
    return noStore(new Grade2State(state, images));
  }

  private State run(Round content, int part, String key, Action command, HttpServletRequest request,
      AuthenticatedPrincipal principal) {
    HttpSession session = request.getSession();
    if (command.action() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    synchronized (session) {
      PreHighEnglishAttempt attempt = (PreHighEnglishAttempt) session.getAttribute(key);
      Instant now = Instant.now();
      if (attempt != null && attempt.round() != content && !"start".equals(command.action())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT);
      }
      if ("start".equals(command.action()) || "restart".equals(command.action())) {
        boolean restart = "restart".equals(command.action());
        // start: 다른 방식(제한 시간/타이머 없이)으로 시작하면 새로 푼다. restart: 하던 방식 그대로 다시 푼다.
        boolean untimed = restart && attempt != null ? attempt.untimed() : command.timerOff();
        if (attempt == null || attempt.round() != content
            || !restart && attempt.untimed() != untimed
            || restart && attempt.id().equals(command.attempt())
            && attempt.act("state", 0, 0, now).phase() == PreHighEnglishAttempt.Phase.REVIEW) {
          attempt = new PreHighEnglishAttempt(content, now, PreHighTimeLimits.readingSeconds(part),
              PreHighTimeLimits.wordSeconds(part), untimed);
          session.setAttribute(key, attempt);
        }
        return record(principal, part, attempt, attempt.act("state", 0, 0, now), now);
      }
      if (attempt == null || !attempt.id().equals(command.attempt())) throw new ResponseStatusException(HttpStatus.CONFLICT);
      try {
        return record(principal, part, attempt, attempt.act(command.action(), command.number(), command.choice(), now), now);
      } catch (IllegalArgumentException error) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage());
      }
    }
  }

  /** 채점 결과가 나왔으면 응시 기록에 알린다(같은 응시는 한 번만 남는다). */
  private State record(AuthenticatedPrincipal principal, int part, PreHighEnglishAttempt attempt, State state, Instant now) {
    var sheet = PreHighSheet.of(part, attempt.round().number(), attempt, state, now);
    if (sheet != null) recorder.finished(principal, sheet);
    return withGloss(state);
  }

  /** 어휘 채점 결과마다 보기별 오답 이유 해설을 붙인다(사전이 없거나 이미 해설이 있으면 그대로). */
  State withGloss(State state) {
    if (glossSource == null || state == null || state.wordResults() == null) return state;
    PreHighWordGloss gloss = glossSource.get();
    var words = state.wordResults().stream().map(r -> r.explanation() != null || r.choices() == null ? r
        : new PreHighEnglishAttempt.Result(r.number(), r.chosen(), r.answer(),
            gloss.meaningExplanation(r.word(), r.meaning(), r.choices(), r.answer()), r.word(), r.meaning(), r.marks(),
            r.choices())).toList();
    return new State(state.id(), state.phase(), state.remainingMillis(), state.elapsedMillis(), state.readingAnswers(),
        state.wordCount(), state.word(), state.readingResults(), words, state.untimed(), state.wordSeconds());
  }

  @Autowired(required = false)
  void setGlossSource(PreHighWordGlossSource glossSource) {
    this.glossSource = glossSource;
  }

  private PreHighGrammarAttempt.State recordGrammar(AuthenticatedPrincipal principal, String exam,
      PreHighGrammarAttempt attempt, PreHighGrammarAttempt.State state, Instant now) {
    var sheet = PreHighSheet.of(exam, attempt, state, now);
    if (sheet != null) recorder.finished(principal, sheet);
    return state;
  }

  @GetMapping(API + "/{round}/image/{number}/{part}")
  public ResponseEntity<byte[]> image(@PathVariable int round, @PathVariable int number, @PathVariable String part,
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request) {
    return picture(attemptKey(principal, round), number, part, null, request);
  }

  @GetMapping(API2 + "/{round}/image/{number}/{part}")
  public ResponseEntity<byte[]> imagePart2(@PathVariable int round, @PathVariable int number, @PathVariable String part,
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request) {
    return picture(part2Key(principal, round), number, part, null, request);
  }

  @GetMapping(API6 + "/{round}/image/{number}/{part}")
  public ResponseEntity<byte[]> imagePart6(@PathVariable int round, @PathVariable int number, @PathVariable String part,
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request) {
    return picture(part6Key(principal, round), number, part, null, request);
  }

  @GetMapping(API + "/part5/{round}/image/{number}/{part}")
  public ResponseEntity<byte[]> imagePart5(@PathVariable int round, @PathVariable int number, @PathVariable String part,
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request) {
    Round content = store.getGrade2(round);
    if (content == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return picture(grade2Key(principal, round), number, part, content, request);
  }

  private static String grade2Key(AuthenticatedPrincipal principal, int round) {
    return "pre-high-5:" + principal.userId() + ":" + round;
  }

  private ResponseEntity<byte[]> picture(String key, int number, String part, Round currentContent, HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    var attempt = session == null ? null : (PreHighEnglishAttempt) session.getAttribute(key);
    if (attempt == null || currentContent != null && attempt.round() != currentContent
        || number < 1 || number > attempt.round().reading().size()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    var reading = attempt.round().reading().get(number - 1);
    String encoded = switch (part) {
      case "question" -> reading.image();
      case "passage" -> reading.passage();
      default -> null;
    };
    if (encoded == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(WEBP)
        .body(Base64.getDecoder().decode(encoded));
  }

  /** 관리자 점검: 1부 독해 해설 원문(explanation)과 학생에게 보이는 해설(served, [어휘] 줄 포함). 그림은 주지 않는다. */
  @GetMapping(ADMIN + "/rounds/explanations")
  public List<PreHighEnglishStore.ExplanationRow> roundExplanations() {
    return store.explanations(1);
  }

  /** 관리자 점검: 5부 독해 해설 원문과 학생에게 보이는 해설. */
  @GetMapping(ADMIN + "/part5/explanations")
  public List<PreHighEnglishStore.ExplanationRow> part5Explanations() {
    return store.explanations(5);
  }

  @PostMapping(value = ADMIN + "/{series:rounds|part5}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<List<PreHighEnglishStore.RoundInfo>> install(@PathVariable String series, HttpServletRequest request,
      @RequestHeader(value = "Origin", required = false) String origin) throws IOException {
    checkOrigin(origin);
    byte[] contents = request.getInputStream().readNBytes(PreHighEnglishStore.MAX_PACKAGE_BYTES + 1);
    if (contents.length == 0 || contents.length > PreHighEnglishStore.MAX_PACKAGE_BYTES) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "32MB 이하의 회차 자료를 올려 주세요.");
    }
    try {
      if ("part5".equals(series)) {
        store.installGrade2(contents);
        return noStore(store.listGrade2());
      }
      store.install(contents);
    } catch (IllegalArgumentException | com.fasterxml.jackson.core.JsonProcessingException error) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "회차 자료의 형식을 확인해 주세요.");
    }
    return noStore(store.list());
  }

  private void checkOrigin(String origin) {
    if (origin == null || !origins.contains(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
  }

  private static String attemptKey(AuthenticatedPrincipal principal, int round) {
    return "pre-high:" + principal.userId() + ":" + round;
  }

  private static String part2Key(AuthenticatedPrincipal principal, int round) {
    return "pre-high-2:" + principal.userId() + ":" + round;
  }

  private static String part6Key(AuthenticatedPrincipal principal, int round) {
    return "pre-high-6:" + principal.userId() + ":" + round;
  }

  private static <T> ResponseEntity<T> noStore(T body) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }
}
