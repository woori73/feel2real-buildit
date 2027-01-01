package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudySheets;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/**
 * 종이 주간지의 QR이 여는 화면(비로그인 공개)과 PDF 내려받기(로그인 회원). 문항마다 인강과 해설이 열린다.
 *
 * <p>주소는 인쇄되므로 바꾸지 않는다: {@code /study/w/{시즌}-{호}}(목록), {@code /study/w/{시즌}-{호}-{과목}{요일}[-{문항}]}(한 쪽, 문항을 붙이면 그 문항부터).
 * 내용은 {@code resources/weekly/{시즌}-{호}.json} — 형식은 docs/codi/WEEKLY_QR.md.
 */
@Controller
public class WeeklyQrController {
  private static final Pattern CODE = Pattern.compile("(\\d{1,2}-\\d{1,2})(?:-([a-z]{2}\\d)(?:-(\\d))?)?");
  private static final Map<String, String> FILES = Map.of("question", "문제지", "answer", "정답과 해설");
  private final StudySheets sheets;
  private final ObjectMapper json = new ObjectMapper();
  private final Map<String, JsonNode> issues = new ConcurrentHashMap<>();

  public WeeklyQrController(StudySheets sheets) { this.sheets = sheets; }

  @GetMapping("/study/w/{code}")
  public String page(@PathVariable("code") String code, Model model) throws IOException {
    Matcher m = CODE.matcher(code);
    if (!m.matches()) throw notFound();
    JsonNode issue = issue(m.group(1));
    model.addAttribute("issueCode", m.group(1));
    model.addAttribute("issue", issue);
    if (m.group(2) == null) return "public/study/weekly_index";
    JsonNode page = issue.path("pages").path(m.group(2));
    if (page.isMissingNode()) throw notFound();
    model.addAttribute("pageCode", m.group(2));
    // 채점표가 있는 쪽만 「채점하기」가 보인다.
    String sheet = m.group(1) + "-" + m.group(2);
    model.addAttribute("sheet", sheets.has(sheet) ? sheet : null);
    int first = 0;
    if (m.group(3) != null) {
      while (first < page.path("items").size() && !m.group(3).equals(page.path("items").get(first).path("no").asText())) first++;
      if (first == page.path("items").size()) throw notFound();
    }
    model.addAttribute("page", page);
    model.addAttribute("first", first);
    return "public/study/weekly_page";
  }

  /** 문제지·해설지 PDF. {@code /wiki/**}는 SecurityConfig가 로그인 회원에게만 연다(비로그인은 로그인 뒤 이 주소로 돌아온다). */
  @GetMapping("/wiki/weekly/{code}/{kind}.pdf")
  public ResponseEntity<Resource> download(@PathVariable("code") String code, @PathVariable("kind") String kind) throws IOException {
    Matcher m = CODE.matcher(code);
    if (!m.matches() || m.group(2) != null || !FILES.containsKey(kind)) throw notFound();
    ClassPathResource file = new ClassPathResource("weekly/files/" + code + "-" + kind + ".pdf");
    if (!file.exists()) throw notFound();
    String name = issue(code).path("title").asText() + " " + FILES.get(kind) + ".pdf";
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
        .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString())
        .body(file);
  }

  private JsonNode issue(String code) throws IOException {
    JsonNode cached = issues.get(code);
    if (cached != null) return cached;
    ClassPathResource file = new ClassPathResource("weekly/" + code + ".json");
    if (!file.exists()) throw notFound();
    try (var in = file.getInputStream()) {
      JsonNode read = json.readTree(in);
      issues.put(code, read);
      return read;
    }
  }

  private static ResponseStatusException notFound() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "주간지 쪽을 찾을 수 없습니다.");
  }
}
