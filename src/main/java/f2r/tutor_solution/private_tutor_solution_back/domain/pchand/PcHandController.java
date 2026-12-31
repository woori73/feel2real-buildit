package f2r.tutor_solution.private_tutor_solution_back.domain.pchand;

import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicServiceException;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiDictation;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiPcMemory;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * PC 코디 연결과 두뇌 통로. 첫 판은 관리자(ADMIN)만 쓴다.
 *
 * <p>PC 프로그램이 /codi/pc를 열면 사람은 로그인하고 단추 한 번을 누른다. 화면은 일회용 코드를 그 PC(127.0.0.1)로 돌려주고,
 * 프로그램은 코드를 PC 코디 열쇠로 바꾼다. 이 열쇠는 로그인 쿠키로 쓸 수 없고 비밀번호를 바꾸면 무효가 된다.
 */
@Slf4j
@Controller
class PcHandController {
  /** 열쇠 앞머리. PC 프로그램은 이것으로 F2R 열쇠임을 안다. */
  static final String KEY_PREFIX = "f2rpc_";
  static final Duration KEY_LIFETIME = Duration.ofDays(365);
  static final int MAX_BODY = 32 * 1024 * 1024;

  private final PcHandCodes codes;
  private final PcHandBrain brain;
  private final JwtTokenProvider tokens;
  private final AdminSessionValidator validator;
  private final CodiDictation dictation;
  private final CodiPcMemory memory;
  private final List<String> origins;

  PcHandController(PcHandCodes codes, PcHandBrain brain, JwtTokenProvider tokens, AdminSessionValidator validator,
      CodiDictation dictation, CodiPcMemory memory,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins) {
    this.codes = codes;
    this.brain = brain;
    this.tokens = tokens;
    this.validator = validator;
    this.dictation = dictation;
    this.memory = memory;
    this.origins = origins;
  }

  @GetMapping("/codi/pc")
  String page(@RequestParam(required = false) Integer port, @RequestParam(required = false) String state,
      @RequestParam(required = false) String challenge, HttpServletResponse response, Model model) {
    response.setHeader("Cache-Control", "no-store");
    model.addAttribute("ready", valid(new Link(port, state, challenge)));
    return "codi_pc";
  }

  record Link(Integer port, String state, String challenge) {}

  static boolean valid(Link link) {
    return link != null && link.port() != null && link.port() >= 1024 && link.port() <= 65535
        && link.state() != null && link.state().matches("[A-Za-z0-9_-]{20,100}")
        && link.challenge() != null && link.challenge().matches("[A-Za-z0-9_-]{43}");
  }

  /** 단추를 누르면 일회용 코드를 담은 이 PC 주소를 준다. */
  @PostMapping("/api/codi/pc/link")
  ResponseEntity<Map<String, String>> link(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody(required = false) Link link, HttpServletRequest request) {
    if (!origins.contains(Objects.toString(request.getHeader("Origin"), "")))
      throw new AccessDeniedException("코디 화면에서 다시 시도해 주세요.");
    if (!valid(link)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PC에서 코디를 다시 열어 주세요.");
    String code = codes.issue(principal, link.challenge());
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .body(Map.of("url", "http://127.0.0.1:" + link.port() + "/codi?code=" + code + "&state=" + link.state()));
  }

  record Exchange(String code, String verifier) {}

  /** PC 프로그램이 일회용 코드를 열쇠로 바꾼다. */
  @PostMapping("/api/pc-hand/token")
  ResponseEntity<Map<String, String>> token(@RequestBody(required = false) Exchange input) {
    var owner = input == null ? java.util.Optional.<AuthenticatedPrincipal>empty() : codes.redeem(input.code(), input.verifier());
    if (owner.isEmpty()) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore())
        .body(Map.of("message", "연결 시간이 지났어요. 코디에서 다시 로그인해 주세요."));
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .body(Map.of("key", KEY_PREFIX + tokens.issuePcHand(owner.get(), KEY_LIFETIME.toSeconds())));
  }

  /** Bearer 열쇠의 주인. 열쇠가 아니거나 비밀번호가 바뀌었거나 관리자가 아니면 null. */
  AuthenticatedPrincipal owner(HttpServletRequest request) {
    String header = Objects.toString(request.getHeader("Authorization"), "");
    String start = "Bearer " + KEY_PREFIX;
    if (!header.startsWith(start)) return null;
    try {
      var principal = tokens.parsePcHand(header.substring(start.length()));
      return "ADMIN".equals(principal.role()) && validator.isValid(principal) ? principal : null;
    } catch (JwtException | IllegalArgumentException e) {
      return null;
    }
  }

  private AuthenticatedPrincipal requireOwner(HttpServletRequest request) {
    var owner = owner(request);
    if (owner == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "코디에 다시 로그인해 주세요.");
    return owner;
  }

  record Command(String command) {}

  record Turn(UUID id, String question, String reply) {}

  record Note(String note) {}

  /** 일을 시작할 때: 휴대폰 코디와 함께 쓰는 기억과 최근 문답. */
  @PostMapping("/api/pc-hand/memory/recall")
  ResponseEntity<Map<String, String>> recall(HttpServletRequest request, @RequestBody Command input) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .body(Map.of("memory", memory.recall(requireOwner(request), Objects.toString(input.command(), ""))));
  }

  /** 일이 끝났을 때: 묻고 답한 것 하나. 휴대폰 코디가 이어서 안다. */
  @PostMapping("/api/pc-hand/memory/turns")
  ResponseEntity<Void> remember(HttpServletRequest request, @RequestBody Turn input) {
    var owner = requireOwner(request);
    if (input.id() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    memory.save(owner, input.id(), input.question(), input.reply());
    return ResponseEntity.noContent().build();
  }

  /** 「지난 답」: PC에서 받은 최근 답. */
  @GetMapping("/api/pc-hand/memory/turns")
  ResponseEntity<List<CodiPcMemory.Answer>> answers(HttpServletRequest request) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(memory.answers(requireOwner(request)));
  }

  /** 「…기억해 줘」. 남기지 못하는 내용(연락처·계좌·비밀번호)이면 saved=false. */
  @PostMapping("/api/pc-hand/memory/notes")
  ResponseEntity<Map<String, Boolean>> note(HttpServletRequest request, @RequestBody Note input) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .body(Map.of("saved", memory.remember(requireOwner(request), Objects.toString(input.note(), ""))));
  }

  /** 말 한 번의 녹음(WAV)을 받아써 글만 돌려준다. 녹음은 메모리에서만 쓰고 글도 기록하지 않는다. */
  @PostMapping("/api/pc-hand/dictation")
  ResponseEntity<Map<String, String>> dictation(HttpServletRequest request) throws IOException {
    if (owner(request) == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "코디에 다시 로그인해 주세요.");
    byte[] audio = request.getInputStream().readNBytes(CodiDictation.MAX_BYTES + 1);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .body(Map.of("text", dictation.transcribe(audio, request.getContentType())));
  }

  /** 두뇌 통로: 모델은 서버가 정하고 답은 오는 대로 흘려보낸다. 로그에는 토큰 수만 남긴다. */
  @PostMapping("/api/pc-hand/v1/messages")
  void messages(HttpServletRequest request, HttpServletResponse response) throws IOException {
    response.setHeader("Cache-Control", "no-store");
    var owner = owner(request);
    if (owner == null) {
      error(response, 401, PcHandBrain.errorBody("authentication_error", "코디에 다시 로그인해 주세요."));
      return;
    }
    if (!brain.available()) {
      error(response, 503, PcHandBrain.errorBody("api_error", "서버의 AI가 꺼져 있어요."));
      return;
    }
    byte[] body = request.getInputStream().readNBytes(MAX_BODY + 1);
    if (body.length > MAX_BODY) {
      error(response, 413, PcHandBrain.errorBody("request_too_large", "요청이 너무 커요."));
      return;
    }
    PcHandBrain.Call call;
    try {
      call = brain.prepare(body, request.getHeader("anthropic-beta"));
    } catch (IllegalArgumentException e) {
      error(response, 400, PcHandBrain.errorBody("invalid_request_error", "요청 형식이 맞지 않아요."));
      return;
    }
    var usage = new PcHandUsage();
    try (var upstream = brain.send(call)) {
      response.setStatus(upstream.statusCode());
      response.setContentType(call.stream() ? "text/event-stream;charset=UTF-8" : "application/json;charset=UTF-8");
      response.setHeader("X-Accel-Buffering", "no");
      var out = response.getOutputStream();
      var in = upstream.body();
      byte[] buffer = new byte[8192];
      for (int n; (n = in.read(buffer)) >= 0; ) {
        out.write(buffer, 0, n);
        if (call.stream()) out.flush();
        usage.accept(buffer, n);
      }
      usage.finish();
      log.info("PC 코디 두뇌 user={} model={} input={} output={} cacheRead={} cacheWrite={}", owner.userId(), brain.model(),
          usage.input, usage.output, usage.cacheRead, usage.cacheWrite);
    } catch (AnthropicServiceException e) {
      log.warn("PC 코디 두뇌 오류 status={}", e.statusCode());
      // 모델 쪽 401·403은 서버 열쇠 문제다. 사용자에게 다시 로그인하라고 하면 안 된다.
      boolean ours = e.statusCode() == 401 || e.statusCode() == 403;
      error(response, ours ? 503 : e.statusCode(),
          ours ? PcHandBrain.errorBody("api_error", "서버의 AI 연결을 확인해야 해요.") : PcHandBrain.errorBody(e.body(), e.statusCode()));
    } catch (AnthropicException e) {
      log.warn("PC 코디 두뇌 연결 오류 {}", e.getClass().getSimpleName());
      error(response, 502, PcHandBrain.errorBody("api_error", "AI에 연결하지 못했어요."));
    }
  }

  private static void error(HttpServletResponse response, int status, byte[] body) throws IOException {
    if (response.isCommitted()) return;
    response.setStatus(status);
    response.setContentType("application/json;charset=UTF-8");
    response.getOutputStream().write(body);
  }
}
