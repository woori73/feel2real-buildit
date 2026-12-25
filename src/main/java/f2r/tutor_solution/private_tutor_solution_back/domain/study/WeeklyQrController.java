package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/**
 * 종이 주간지의 QR이 여는 화면(비로그인 공개). 쪽마다 해설이 바로 보이고, 있으면 칠판 인강이 위에 붙는다.
 *
 * <p>주소는 인쇄되므로 바꾸지 않는다: {@code /study/w/{시즌}-{호}}(목록), {@code /study/w/{시즌}-{호}-{과목}{요일}}(한 쪽).
 * 내용은 {@code resources/weekly/{시즌}-{호}.json} — 형식은 docs/codi/WEEKLY_QR.md.
 */
@Controller
public class WeeklyQrController {
  private static final Pattern CODE = Pattern.compile("(\\d{1,2}-\\d{1,2})(?:-([a-z]{2}\\d))?");
  private final ObjectMapper json = new ObjectMapper();
  private final Map<String, JsonNode> issues = new ConcurrentHashMap<>();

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
    model.addAttribute("page", page);
    return "public/study/weekly_page";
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
