package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Script-free pages for in-app browsers, independent of ordinary room links. */
@Controller
@RequiredArgsConstructor
class AssistantRoomPhoneLinkPage {
  private final AssistantRoomPhoneLinks links;

  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins = List.of("https://feel2real.co.kr");

  @GetMapping("/r/phone/setup/{ticket}")
  String setup(@PathVariable String ticket, Model model, HttpServletResponse response) {
    headers(response);
    try {
      model.addAttribute("setup", links.setup(ticket));
      return "assistant_room_phone";
    } catch (ResponseStatusException failure) {
      return unavailable(model, response, failure);
    }
  }

  @PostMapping("/r/phone/setup/{ticket}")
  String bind(@PathVariable String ticket, @RequestParam String requestId, @RequestParam String nonce,
      HttpServletRequest request, Model model, HttpServletResponse response) {
    headers(response);
    try {
      requireOrigin(request);
      var bound = links.bind(ticket, requestId, nonce);
      cookie(response, bound.linkId(), bound.cookie());
      return "redirect:/r/phone/" + bound.linkId();
    } catch (ResponseStatusException failure) {
      return unavailable(model, response, failure);
    }
  }

  @GetMapping("/r/phone/{id}")
  String view(@PathVariable long id, HttpServletRequest request, HttpServletResponse response, Model model) {
    headers(response);
    try {
      String key = key(request, id);
      model.addAttribute("control", links.view(id, key));
      cookie(response, id, key);
      return "assistant_room_phone";
    } catch (ResponseStatusException failure) {
      return unavailable(model, response, failure);
    }
  }

  @PostMapping("/r/phone/{id}")
  String step(@PathVariable long id, @RequestParam String requestId, @RequestParam String nonce,
      @RequestParam String action, @RequestParam(required = false) String screenId,
      @RequestParam(required = false) Integer node, @RequestParam(required = false) String value,
      HttpServletRequest request, HttpServletResponse response, Model model) {
    headers(response);
    try {
      requireOrigin(request);
      String key = key(request, id);
      model.addAttribute("control", links.step(id, key, requestId, nonce, action, screenId, node, value));
      cookie(response, id, key);
      return "assistant_room_phone";
    } catch (ResponseStatusException failure) {
      return unavailable(model, response, failure);
    }
  }

  private void requireOrigin(HttpServletRequest request) {
    String origin = request.getHeader("Origin");
    if (origin == null || !origins.contains(origin))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
  }

  private static String key(HttpServletRequest request, long id) {
    if (request.getCookies() != null) {
      for (var cookie : request.getCookies()) {
        if (cookieName(id).equals(cookie.getName())) return cookie.getValue();
      }
    }
    return null;
  }

  private static String cookieName(long id) {
    return "F2R_WEBPHONE_" + id;
  }

  private static void cookie(HttpServletResponse response, long id, String key) {
    response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(cookieName(id), key)
        .httpOnly(true).secure(true).sameSite("Strict").path("/r/phone/" + id)
        .maxAge(Duration.ofDays(365)).build().toString());
  }

  private static void headers(HttpServletResponse response) {
    AssistantRoomLinkPage.headers(response);
    // Send origin only (never the secret setup path); same-origin form POST retains Origin.
    response.setHeader("Referrer-Policy", "origin");
    response.setHeader("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'");
    response.setHeader("X-Content-Type-Options", "nosniff");
  }

  private static String unavailable(Model model, HttpServletResponse response, ResponseStatusException failure) {
    response.setStatus(failure.getStatusCode().value());
    model.addAttribute("error", failure.getReason());
    return "assistant_room_phone";
  }
}
