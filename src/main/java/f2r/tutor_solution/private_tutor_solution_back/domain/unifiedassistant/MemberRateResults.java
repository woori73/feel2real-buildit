package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 회원이 이름 없이 남기는 감면율 결과(원장 승인 2026-12-28). 누가 남겼는지는 저장하지도 로그에 적지도 않는다. */
@RestController
@RequestMapping("/api/dashboard/codi-agent/rate-results")
@PreAuthorize("@codiMemberGate.allows(principal)")
class MemberRateResults {
  /** 이보다 적으면 한 사람의 결과가 드러날 수 있어 보여 주지 않는다. */
  static final int SHOW_FROM = 3;
  static final int MAX_AMOUNT = 1_000_000; // 만원
  private static final Pattern MONTH = Pattern.compile("20[2-3]\\d-(0[1-9]|1[0-2])");
  private static final Set<String> REGIONS = Set.of("seoul", "metro", "city", "etc");
  private static final Set<Integer> AGES = Set.of(20, 30, 40, 50, 60, 70); // 나이대. 70 = 70세 이상

  record Result(String kind, Integer rate, String appliedMonth, int debt, int income, int family, boolean weak, String region, int asset, Integer age) {
    boolean valid() {
      return ("FINAL".equals(kind) || "TEMP".equals(kind)) && rate != null && rate >= 0 && rate <= 100
          && (appliedMonth == null || MONTH.matcher(appliedMonth).matches()) && amount(debt) && debt > 0 && amount(income) && amount(asset)
          && family >= 1 && family <= 20 && (age == null || AGES.contains(age)) && region != null && REGIONS.contains(region);
    }

    private static boolean amount(int value) { return value >= 0 && value <= MAX_AMOUNT; }
  }

  private final JdbcTemplate db;
  private final List<String> origins;

  MemberRateResults(JdbcTemplate db,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins) {
    this.db = db;
    this.origins = origins;
  }

  /** 확정안만 센다. */
  @GetMapping
  Map<String, Object> summary() {
    return db.queryForObject("SELECT COUNT(*), MIN(rate), MAX(rate) FROM member_rate_results WHERE kind='FINAL'", (rs, i) ->
        rs.getInt(1) < SHOW_FROM ? Map.<String, Object>of("count", 0) : Map.<String, Object>of("count", rs.getInt(1), "min", rs.getInt(2), "max", rs.getInt(3)));
  }

  @PutMapping("/{key}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void save(@RequestHeader(value = "Origin", defaultValue = "") String origin, @PathVariable UUID key, @RequestBody Result r) {
    ours(origin);
    if (!r.valid()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "숫자를 다시 확인해 주세요.");
    db.update("INSERT INTO member_rate_results (entry_key, kind, rate, applied_month, debt, income, family, weak, region, asset, age, updated_on)"
        + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?) AS n ON DUPLICATE KEY UPDATE kind=n.kind, rate=n.rate, applied_month=n.applied_month, debt=n.debt,"
        + " income=n.income, family=n.family, weak=n.weak, region=n.region, asset=n.asset, age=n.age, updated_on=n.updated_on",
        key.toString(), r.kind(), r.rate(), r.appliedMonth(), r.debt(), r.income(), r.family(), r.weak(), r.region(), r.asset(), r.age(), LocalDate.now(KstTime.ZONE));
  }

  @DeleteMapping("/{key}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void remove(@RequestHeader(value = "Origin", defaultValue = "") String origin, @PathVariable UUID key) {
    ours(origin);
    db.update("DELETE FROM member_rate_results WHERE entry_key=?", key.toString());
  }

  private void ours(String origin) {
    if (!origins.contains(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
  }
}
