package f2r.tutor_solution.private_tutor_solution_back.domain.codidevice;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

/** 「학원 기기」 화면(/codi/devices): 기기마다 카드 하나. 저장·수정은 코디에게 말하고, 지우기는 여기서도 한다. */
@Controller
@RequiredArgsConstructor
class CodiDevicePage {
  static final String API = "/api/dashboard/codi-agent/devices";
  private final CodiDevices devices;
  private final CodiAppAccess access;

  @GetMapping("/codi/devices")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal owner, HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
    try {
      access.requireAcademy(owner);
    } catch (AccessDeniedException e) {
      return "redirect:/codi";
    }
    return "codi_devices";
  }

  @GetMapping(API)
  @ResponseBody
  ResponseEntity<List<Map<String, Object>>> list(@AuthenticationPrincipal AuthenticatedPrincipal owner) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(devices.cards(owner));
  }

  @DeleteMapping(API + "/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable String id) {
    devices.delete(owner, id);
  }
}
