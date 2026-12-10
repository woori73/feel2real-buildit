package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academycrafthelp.HelpRateLimiter;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiSettingsService;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 코디 연락처 화면과 「코디 사용 중」 맞추기 API. 이름과 번호 원본은 받지 않고, 받은 해시는 저장하지 않는다. */
@Controller
class CodiContactsApi {
  static final String API = "/api/dashboard/codi-agent/contacts/match";
  static final String DISCOVERABLE_API = "/api/dashboard/codi-agent/contacts/discoverable";
  private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
  private final CodiContactMatch matcher;
  private final CodiAppAccess access;
  private final CodiSettingsService settings;
  private final CodiContactAge ages;
  private final LocalDate matchFrom;
  private final Clock clock;
  // 번호 해시를 대량으로 넣어 가입 여부를 캐는 것을 막는다: 한 사람당 1시간에 5번.
  private final HelpRateLimiter limiter = new HelpRateLimiter(5, 60 * 60 * 1000L);

  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins = List.of();

  @Value("${app.kakao.share.javascript-key:}")
  private String kakaoKey = "";

  @Autowired
  CodiContactsApi(CodiContactMatch matcher, CodiAppAccess access, CodiSettingsService settings, CodiContactAge ages,
      @Value("${codi.contacts.match-from:2026-12-15}") String matchFrom) {
    this(matcher, access, settings, ages, LocalDate.parse(matchFrom.strip()), Clock.system(KOREA));
  }

  CodiContactsApi(CodiContactMatch matcher, CodiAppAccess access, CodiSettingsService settings, CodiContactAge ages,
      LocalDate matchFrom, Clock clock) {
    this.matcher = matcher; this.access = access; this.settings = settings; this.ages = ages; this.matchFrom = matchFrom; this.clock = clock;
  }

  static final String ADULT_PAGE = "/codi/contacts/adult";
  static final String ADULT_ONLY = "연락처 맞추기는 만 19세 이상만 쓸 수 있어요.";

  /** 만 19세 미만이거나 나이를 모르면(확인 전) 맞추기·찾기 켜기를 막는다. */
  private void requireAdult(AuthenticatedPrincipal owner) {
    if (!ages.matchable(owner.userId()))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, ADULT_ONLY);
  }

  record MatchRequest(List<String> hashes) {}
  record MatchResponse(Set<String> matched) {}
  record DiscoverableRequest(Boolean enabled) {}

  /** 처리방침 시행일(한국 날짜) 전에는 맞추기를 열지 않는다. */
  boolean matchOpen() { return !LocalDate.now(clock.withZone(KOREA)).isBefore(matchFrom); }

  @GetMapping("/codi/contacts")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal owner, HttpServletResponse response, Model model) {
    access.requireWorkspace(owner);
    model.addAttribute("ageStatus", ages.of(owner.userId()).name());
    response.setHeader("Cache-Control", "private, no-store");
    model.addAttribute("kakaoKey", kakaoKey.strip());
    model.addAttribute("discoverable", settings.contactDiscoverable(owner.userId()));
    model.addAttribute("matchOpen", matchOpen());
    model.addAttribute("matchFromText", matchFrom.getYear() + "년 " + matchFrom.getMonthValue() + "월 " + matchFrom.getDayOfMonth() + "일");
    return "codi_contacts";
  }

  @PostMapping(value = API, consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  ResponseEntity<MatchResponse> match(@AuthenticationPrincipal AuthenticatedPrincipal owner, @RequestBody MatchRequest request) {
    access.requireWorkspace(owner);
    requireAdult(owner);
    if (!matchOpen())
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "연락처 맞추기는 " + matchFrom + "부터 쓸 수 있어요.");
    if (!limiter.tryAcquire(String.valueOf(owner.userId()), System.currentTimeMillis()))
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "잠시 뒤에 다시 맞춰 볼 수 있어요.");
    try {
      return ResponseEntity.ok().cacheControl(CacheControl.noStore())
          .body(new MatchResponse(matcher.match(owner.userId(), request == null ? null : request.hashes())));
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
    }
  }

  /** 나이를 모르는 계정의 「만 19세 이상입니다」 확인(연락처 화면 폼). 같은 출처에서 누른 것만 받는다. */
  @PostMapping(ADULT_PAGE)
  String confirmAdult(@AuthenticationPrincipal AuthenticatedPrincipal owner, @RequestParam(defaultValue = "false") boolean adult,
      @RequestHeader(value = "Sec-Fetch-Site", required = false) String site,
      @RequestHeader(value = "Origin", required = false) String origin) {
    access.requireWorkspace(owner);
    if (!("same-origin".equals(site) || site == null && origin != null && origins.contains(origin)))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    if (!adult) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "만 19세 이상 확인이 필요합니다.");
    ages.confirmAdult(owner.userId());
    return "redirect:/codi/contacts";
  }

  /** 「연락처로 나를 찾을 수 있게 하기」 켜기·끄기. 켠 만 19세 이상 계정만 다른 코디 사용자의 맞추기 결과에 나온다. */
  @PostMapping(value = DISCOVERABLE_API, consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  ResponseEntity<Map<String, Boolean>> discoverable(@AuthenticationPrincipal AuthenticatedPrincipal owner,
      @RequestBody DiscoverableRequest request) {
    access.requireWorkspace(owner);
    if (request == null || request.enabled() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "enabled 값이 필요합니다.");
    if (request.enabled()) requireAdult(owner); // 끄기는 언제나 된다.
    boolean saved = settings.updateContactDiscoverable(owner.userId(), request.enabled());
    matcher.forget(); // 끈 계정이 10분 캐시에 남아 계속 보이지 않도록 바로 비운다.
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("discoverable", saved));
  }
}
