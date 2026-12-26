package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.landing.dto.HomeBankTransfer;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiInviteService;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** 회원 포인트 화면({@code /points}, 로그인 회원)과 관리자 확인 화면({@code /admin/points}, ADMIN — SecurityConfig의 /admin/**·/api/admin/** 규칙). */
@Controller
@RequiredArgsConstructor
public class PointController {
  private final PointService points;
  private final CodiInviteService invites;

  @Value("${app.home.bank-transfer-public:false}")
  private boolean bankPublic;

  public record Charge(int amount, String depositor, boolean guardianOk) {}

  public record Refund(long userId, int amount, String requestId) {}

  public record Reply(String reply) {}

  public record Visible(boolean visible) {}

  public record Price(int price) {}

  @GetMapping("/points")
  public String page(@AuthenticationPrincipal AuthenticatedPrincipal me,
      @RequestParam(name = "from", defaultValue = "") String from, Model model) {
    model.addAttribute("debt", "debt".equals(from)); // 채무조정 회원 앱에서 열면 충전과 내역만 보인다
    model.addAttribute("teacher", !"STUDENT".equals(me.role()));
    model.addAttribute("bank", bankPublic ? HomeBankTransfer.CURRENT : null);
    model.addAttribute("invitePath", invites.mine(me.userId()).path());
    model.addAttribute("subjects", PointService.SUBJECTS);
    model.addAttribute("terms", PointService.TERMS);
    model.addAttribute("examYear", PointService.EXAM_YEAR);
    model.addAttribute("examReward", PointService.EXAM_REWARD);
    model.addAttribute("inviteReward", PointService.INVITE_REWARD);
    model.addAttribute("perQuestion", PointService.PER_QUESTION);
    return "public/points";
  }

  @GetMapping("/api/points")
  @ResponseBody
  public ResponseEntity<Map<String, Object>> mine(@AuthenticationPrincipal AuthenticatedPrincipal me) {
    return fresh(points.overview(me.userId()));
  }

  @PostMapping("/api/points/charges")
  @ResponseBody
  public Map<String, Object> charge(@AuthenticationPrincipal AuthenticatedPrincipal me, @RequestBody Charge body) {
    points.requestCharge(me.userId(), body.amount(), body.depositor(), body.guardianOk());
    return Map.of("ok", true);
  }

  @PostMapping("/api/points/charges/{id}/cancel")
  @ResponseBody
  public Map<String, Object> cancelCharge(@AuthenticationPrincipal AuthenticatedPrincipal me, @PathVariable("id") long id) {
    points.cancelCharge(me.userId(), id);
    return Map.of("ok", true);
  }

  @PostMapping("/api/points/exams")
  @ResponseBody
  public Map<String, Object> exam(@AuthenticationPrincipal AuthenticatedPrincipal me, @RequestParam("school") String school,
      @RequestParam("grade") int grade, @RequestParam("subject") String subject, @RequestParam("term") String term,
      @RequestParam("files") List<MultipartFile> files) {
    points.submitExam(me.userId(), school, grade, subject, term, files);
    return Map.of("ok", true);
  }

  @PostMapping("/api/points/products/{id}/buy")
  @ResponseBody
  public Map<String, Object> buy(@AuthenticationPrincipal AuthenticatedPrincipal me, @PathVariable("id") long id) {
    points.buy(me.userId(), id);
    return Map.of("ok", true);
  }

  @GetMapping("/points/products/{id}.pdf")
  public ResponseEntity<byte[]> product(@AuthenticationPrincipal AuthenticatedPrincipal me, @PathVariable("id") long id) {
    return file(points.product(me.userId(), id, "ADMIN".equals(me.role())));
  }

  @GetMapping("/points/products/{id}/answer.pdf")
  public ResponseEntity<byte[]> answer(@AuthenticationPrincipal AuthenticatedPrincipal me, @PathVariable("id") long id) {
    return file(points.answer(me.userId(), id, "ADMIN".equals(me.role())));
  }

  @GetMapping("/points/products/{id}/preview.jpg")
  public ResponseEntity<byte[]> preview(@AuthenticationPrincipal AuthenticatedPrincipal me, @PathVariable("id") long id) {
    return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600")
        .body(points.preview(me.userId(), id, "ADMIN".equals(me.role())));
  }

  @GetMapping("/library")
  public String libraryPage(@AuthenticationPrincipal AuthenticatedPrincipal me, Model model) {
    model.addAttribute("teacher", !"STUDENT".equals(me.role()));
    model.addAttribute("subjects", SchoolOrders.SUBJECTS);
    model.addAttribute("terms", PointService.TERMS);
    model.addAttribute("orderPrices", new TreeMap<>(SchoolOrders.PRICES));
    return "public/library";
  }

  @GetMapping("/api/library")
  @ResponseBody
  public ResponseEntity<Map<String, Object>> library(@AuthenticationPrincipal AuthenticatedPrincipal me) {
    return fresh(points.library(me.userId()));
  }

  @GetMapping("/admin/points")
  public String adminPage() {
    return "admin/points";
  }

  @GetMapping("/api/admin/points")
  @ResponseBody
  public ResponseEntity<Map<String, Object>> all() {
    return fresh(points.adminOverview());
  }

  @PostMapping("/api/admin/points/charges/{id}/{answer:received|canceled}")
  @ResponseBody
  public Map<String, Object> decideCharge(@AuthenticationPrincipal AuthenticatedPrincipal me, @PathVariable("id") long id,
      @PathVariable("answer") String answer) {
    points.decideCharge(me.userId(), id, "received".equals(answer));
    return Map.of("ok", true);
  }

  @PostMapping("/api/admin/points/exams/{id}/accept")
  @ResponseBody
  public Map<String, Object> acceptExam(@AuthenticationPrincipal AuthenticatedPrincipal me, @PathVariable("id") long id) {
    points.acceptExam(me.userId(), id);
    return Map.of("ok", true);
  }

  @PostMapping("/api/admin/points/exams/{id}/reject")
  @ResponseBody
  public Map<String, Object> rejectExam(@AuthenticationPrincipal AuthenticatedPrincipal me, @PathVariable("id") long id, @RequestBody Reply body) {
    points.rejectExam(me.userId(), id, body.reply());
    return Map.of("ok", true);
  }

  @GetMapping("/api/admin/points/files/{id}")
  public ResponseEntity<byte[]> examFile(@PathVariable("id") long id) {
    return file(points.examFile(id));
  }

  @PostMapping("/api/admin/points/refunds")
  @ResponseBody
  public Map<String, Object> refund(@AuthenticationPrincipal AuthenticatedPrincipal me, @RequestBody Refund body) {
    points.refund(me.userId(), body.userId(), body.amount(), body.requestId());
    return Map.of("ok", true);
  }

  @PostMapping("/api/admin/points/products")
  @ResponseBody
  public Map<String, Object> addProduct(@AuthenticationPrincipal AuthenticatedPrincipal me, @ModelAttribute PointService.Item item,
      @RequestParam("file") MultipartFile file, @RequestParam(value = "answerFile", required = false) MultipartFile answer) {
    long id = points.addProduct(me.userId(), item, PointService.check(file).content(),
        answer == null || answer.isEmpty() ? null : PointService.check(answer).content());
    return Map.of("ok", true, "id", id);
  }

  @PostMapping("/api/admin/points/products/{id}/price")
  @ResponseBody
  public Map<String, Object> price(@PathVariable("id") long id, @RequestBody Price body) {
    points.priceProduct(id, body.price());
    return Map.of("ok", true);
  }

  @PostMapping("/api/admin/points/products/{id}/visible")
  @ResponseBody
  public Map<String, Object> visible(@PathVariable("id") long id, @RequestBody Visible body) {
    points.showProduct(id, body.visible());
    return Map.of("ok", true);
  }

  /** 화면이 그대로 보여 줄 한 줄 안내. */
  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Map<String, Object>> refused(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode())
        .body(Map.of("message", e.getReason() == null ? "찾지 못했습니다. 화면을 새로 고쳐 주세요." : e.getReason()));
  }

  private static ResponseEntity<Map<String, Object>> fresh(Map<String, Object> body) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(body);
  }

  static ResponseEntity<byte[]> file(PointService.Download file) {
    return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.mediaType()))
        .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .header("X-Content-Type-Options", "nosniff")
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.name(), StandardCharsets.UTF_8).build().toString())
        .body(file.content());
  }
}
