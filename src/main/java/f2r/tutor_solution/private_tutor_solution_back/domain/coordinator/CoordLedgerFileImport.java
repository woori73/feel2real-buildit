package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionCatalog;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionService.SiteRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionService.SiteRowsRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyStatementFileParser;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 코디에 첨부한 거래내역 파일 → 장부 저장 초안(f2r_ledger_file_prepare) → 원장이 대화에서 건수·합계를 보고 동의 → 기존 사이트 수집
 * 저장 경로({@link EasySiteCollectionService#save}: 건수·합계 검증, 원본 보존, 중복 제외, 자동분류, 카드 취소 역분개)로 저장한다.
 *
 * <p>계획(plan)에는 행 값만 들어가고 계좌번호·카드번호 열은 처음부터 읽지 않는다. 적요·거래처의 긴 숫자는 저장 단계에서 끝 4자리만 남긴다.
 */
@Component
public class CoordLedgerFileImport {

  static final String KIND = "LEDGER_FILE_IMPORT";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final EasySiteCollectionService sites;
  private final Clock clock;

  @Autowired
  CoordLedgerFileImport(EasySiteCollectionService sites) {
    this(sites, Clock.system(KstTime.ZONE));
  }

  CoordLedgerFileImport(EasySiteCollectionService sites, Clock clock) {
    this.sites = sites;
    this.clock = clock;
  }

  /**
   * 홈택스 전자세금계산서·현금영수증 파일. 대금은 은행 이체·카드 결제로 이미 장부에 들어오므로 또 저장하면 두 번 잡힌다. 초안 대신 건수·합계
   * 요약(대조용)만 돌려준다.
   */
  static final class EvidenceOnly extends RuntimeException {
    private final transient Map<String, Object> summary;

    EvidenceOnly(Map<String, Object> summary) {
      super((String) summary.get("message"));
      this.summary = summary;
    }

    Map<String, Object> summary() {
      return summary;
    }
  }

  /** 원장이 함께 알려 준 사이트 화면 값. 하나라도 있으면 파일과 같아야 초안을 만든다. */
  record Expected(Integer count, Long depositTotal, Long withdrawTotal) {}

  /**
   * 파일을 읽어 초안을 만든다. 저장과 같은 판정으로 「새로 넣을 N건 / 이미 장부에 있어 제외 M건」을 미리 세어 승인 카드 제목에 붙인다
   * (원장은 새 거래만 넣는 것을 보고 승인한다). 건수·합계 검증은 파일 전체 행 기준이다.
   */
  CoordActions.Draft prepare(AuthenticatedPrincipal p, Long businessId, CoordStatementFiles.Staged file, String siteCode,
      String accountRef, Expected expected) {
    var parsed = EasyStatementFileParser.parse(file.bytes(), "statement." + file.extension());
    if (parsed.format().evidenceOnly()) {
      throw new EvidenceOnly(evidenceSummary(parsed));
    }
    EasySiteCollectionCatalog.Site site = site(parsed.format(), siteCode);
    String dataset = dataset(parsed.format());
    String ref = accountRef == null || accountRef.isBlank() ? defaultRef(parsed.format(), site) : accountRef.strip();
    ref = EasySiteCollectionService.requireAccountRef(ref);
    checkExpected(parsed, expected);
    if (ChronoUnit.DAYS.between(parsed.from(), parsed.to()) >= 366) {
      throw new IllegalArgumentException("거래 기간이 1년을 넘습니다. 기간을 나눠 내려받아 주세요.");
    }
    if (parsed.to().isAfter(LocalDate.now(clock))) {
      throw new IllegalArgumentException("오늘 이후 날짜의 거래가 있습니다. 예약 거래를 빼고 다시 내려받아 주세요.");
    }
    long gross = Math.addExact(parsed.depositTotal(), parsed.withdrawTotal());
    String fileHash = sha256Hex(file.bytes());
    // 같은 파일·같은 기관·같은 계좌 이름이면 같은 열쇠 → 두 번 올려도 장부에는 한 번만 들어간다.
    String key = "file-" + sha256Hex((site.code() + "|" + dataset + "|" + ref + "|" + fileHash)
        .getBytes(StandardCharsets.UTF_8)).substring(0, 40);

    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("origin", file.origin());
    plan.put("siteCode", site.code());
    plan.put("institution", site.name());
    plan.put("dataset", dataset);
    plan.put("accountRef", ref);
    plan.put("from", parsed.from().toString());
    plan.put("to", parsed.to().toString());
    plan.put("count", parsed.count());
    plan.put("depositTotal", parsed.depositTotal());
    plan.put("withdrawTotal", parsed.withdrawTotal());
    plan.put("grossTotal", gross);
    plan.put("idempotencyKey", key);
    plan.put("ignoredColumns", parsed.ignoredColumns());
    plan.put("rows", parsed.rows());
    Map<String, Object> preview = sites.preview(p, request(businessId, plan, parsed.rows()));
    String overlap = "";
    if (preview != null && preview.get("summary") instanceof String summary) {
      plan.put("newCount", preview.get("newCount"));
      plan.put("existingCount", preview.get("existingCount"));
      overlap = " · " + summary;
    }
    String title = title(site.name(), parsed, dataset) + overlap + " · 출처 " + file.origin();
    return new CoordActions.Draft(KIND, plan, title, title);
  }

  private static SiteRowsRequest request(Long businessId, Map<String, Object> plan, List<SiteRow> rows) {
    return new SiteRowsRequest(businessId, (String) plan.get("siteCode"), (String) plan.get("dataset"),
        (String) plan.get("accountRef"), (String) plan.get("from"), (String) plan.get("to"),
        (Integer) plan.get("count"), (Long) plan.get("grossTotal"), (String) plan.get("idempotencyKey"), rows);
  }

  /** 승인 뒤 실행. 저장 서비스가 권한·건수·합계를 다시 확인한다. 같은 열쇠의 저장은 앞선 결과를 그대로 돌려준다. */
  Map<String, Object> execute(AuthenticatedPrincipal p, Long businessId, JsonNode plan) {
    List<SiteRow> rows = JSON.convertValue(plan.get("rows"),
        JSON.getTypeFactory().constructCollectionType(List.class, SiteRow.class));
    var request = new SiteRowsRequest(businessId, plan.path("siteCode").asText(), plan.path("dataset").asText(),
        plan.path("accountRef").asText(), plan.path("from").asText(), plan.path("to").asText(),
        plan.path("count").asInt(), plan.path("grossTotal").asLong(), plan.path("idempotencyKey").asText(), rows);
    var saved = sites.save(p, request);
    var run = saved.run();
    Map<String, Object> result = new LinkedHashMap<>();
    if (run != null) {
      result.put("runId", run.runId());
      result.put("accepted", run.acceptedCount());
      result.put("duplicates", run.duplicateCount());
      result.put("errors", run.errorCount());
      result.put("ledgerSaved", run.ledgerSavedCount());
      result.put("review", run.ledgerReviewCount());
      String existing = saved.existingCount() == null ? run.duplicateCount() + "건"
          : saved.existingCount() + "건 · " + won(saved.existingTotal());
      if (saved.existingCount() != null) {
        result.put("existingCount", saved.existingCount());
        result.put("existingTotal", saved.existingTotal());
      }
      result.put("label", "장부 저장 · 새 거래 " + run.acceptedCount() + "건 · 이미 장부에 있어 제외 " + existing
          + (run.errorCount() == 0 ? "" : " · 확인 필요 " + run.errorCount() + "건"));
    } else {
      result.put("label", "장부 저장 · 새로 넣을 거래가 없습니다");
    }
    if (!saved.rowErrors().isEmpty()) {
      result.put("rowErrors", saved.rowErrors().stream().limit(5).toList());
    }
    return result;
  }

  static EasySiteCollectionCatalog.Site site(EasyStatementFileParser.Format format, String siteCode) {
    if (format == EasyStatementFileParser.Format.CREFIA_CARDSALES) {
      return EasySiteCollectionCatalog.find("CREFIA_CARDSALES").orElseThrow();
    }
    if (format == EasyStatementFileParser.Format.HOMETAX_CARD_PURCHASE) {
      // 홈택스 사업용 신용카드 = 카드사 자료의 사본. 기관을 늘 홈택스로 두어 저장 단계의 중복 판정(같은 날·같은 금액 카드 거래)을 탄다.
      return EasySiteCollectionCatalog.find("HOMETAX").orElseThrow();
    }
    if (format == EasyStatementFileParser.Format.CARD_PURCHASE) {
      if (siteCode == null || siteCode.isBlank()) {
        throw new IllegalArgumentException("카드 사용내역입니다. 어느 카드사 파일인지 원장님께 물어 siteCode(예: SHINHAN_CARD, KB_CARD)를"
            + " 넣어 다시 불러 주세요.");
      }
      return EasySiteCollectionCatalog.find(siteCode.strip().toUpperCase(Locale.ROOT))
          .filter(s -> s.category() == EasySiteCollectionCatalog.Category.CARD)
          .orElseThrow(() -> new IllegalArgumentException("카드사 siteCode가 아닙니다(예: SHINHAN_CARD, KB_CARD)."));
    }
    if (siteCode == null || siteCode.isBlank()) {
      throw new IllegalArgumentException("은행 거래내역입니다. 어느 은행 파일인지 원장님께 물어 siteCode(예: KB_BANK, SHINHAN_BANK)를"
          + " 넣어 다시 불러 주세요.");
    }
    var site = EasySiteCollectionCatalog.find(siteCode.strip().toUpperCase(Locale.ROOT))
        .filter(s -> s.category() == EasySiteCollectionCatalog.Category.BANK)
        .orElseThrow(() -> new IllegalArgumentException("은행 siteCode가 아닙니다(예: KB_BANK, SHINHAN_BANK)."));
    return site;
  }

  static void checkExpected(EasyStatementFileParser.Parsed parsed, Expected expected) {
    if (expected == null) {
      return;
    }
    boolean countDiffers = expected.count() != null && expected.count() != parsed.count();
    boolean inDiffers = expected.depositTotal() != null && expected.depositTotal() != parsed.depositTotal();
    boolean outDiffers = expected.withdrawTotal() != null && expected.withdrawTotal() != parsed.withdrawTotal();
    if (countDiffers || inDiffers || outDiffers) {
      throw new IllegalArgumentException("파일(" + parsed.count() + "건 · 입금 " + won(parsed.depositTotal()) + " · 출금 "
          + won(parsed.withdrawTotal()) + ")과 알려 주신 화면 값이 다릅니다. 저장하지 않았습니다. 조회 기간과 파일을 다시 확인해 주세요.");
    }
  }

  static String title(String institution, EasyStatementFileParser.Parsed parsed, String dataset) {
    if ("CARD_PURCHASE".equals(dataset)) {
      String note = parsed.format() == EasyStatementFileParser.Format.HOMETAX_CARD_PURCHASE
          ? " · 카드사 자료로 이미 넣은 같은 날·같은 금액 거래는 빼고 저장" : "";
      return institution + " " + parsed.format().label() + " · " + parsed.from() + " ~ " + parsed.to() + " · "
          + parsed.count() + "건 · 사용 " + won(parsed.withdrawTotal()) + " · 취소 " + won(parsed.depositTotal())
          + " → 장부 저장" + note;
    }
    boolean card = "CARD_SALES".equals(dataset);
    return institution + (card ? " 카드매출" : " 거래내역") + " · " + parsed.from() + " ~ " + parsed.to() + " · "
        + parsed.count() + "건 · " + (card ? "승인 " : "입금 ") + won(parsed.depositTotal()) + " · "
        + (card ? "취소 " : "출금 ") + won(parsed.withdrawTotal()) + " → 장부 저장";
  }

  /** 파일 형식 → 기존 사이트 수집 Dataset. 새 종류를 만들지 않고 BANK_ACCOUNT·CARD_PURCHASE·CARD_SALES만 쓴다. */
  static String dataset(EasyStatementFileParser.Format format) {
    return switch (format) {
      case BANK -> "BANK_ACCOUNT";
      case CREFIA_CARDSALES -> "CARD_SALES";
      case CARD_PURCHASE, HOMETAX_CARD_PURCHASE -> "CARD_PURCHASE";
      case HOMETAX_TAX_INVOICE, HOMETAX_CASH_RECEIPT ->
          throw new IllegalArgumentException(format.label() + "는 대조용 자료라 장부에 저장하지 않습니다.");
    };
  }

  /** accountRef를 주지 않았을 때 쓸 이름. 카드 사용내역은 「기관 사업용카드」. */
  static String defaultRef(EasyStatementFileParser.Format format, EasySiteCollectionCatalog.Site site) {
    return switch (format) {
      case BANK -> site.name() + " 통장";
      case CREFIA_CARDSALES -> "카드매출";
      default -> site.name() + " 사업용카드";
    };
  }

  /** 대조용 자료의 요약. 행 값(거래처·사업자번호)은 넣지 않고 기간·건수·합계만. */
  static Map<String, Object> evidenceSummary(EasyStatementFileParser.Parsed parsed) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("status", "EVIDENCE_ONLY");
    out.put("kind", parsed.format().label());
    out.put("from", parsed.from().toString());
    out.put("to", parsed.to().toString());
    out.put("count", parsed.count());
    out.put("issuedTotal", parsed.withdrawTotal());
    out.put("cancelTotal", parsed.depositTotal());
    String cancel = parsed.depositTotal() == 0 ? "" : " · 취소 " + won(parsed.depositTotal());
    out.put("message", "홈택스 " + parsed.format().label() + " · " + parsed.from() + " ~ " + parsed.to() + " · "
        + parsed.count() + "건 · 합계 " + won(parsed.withdrawTotal()) + cancel
        + ". 대금은 은행 이체·카드 결제로 이미 장부에 들어오므로 두 번 잡히지 않게 장부에는 저장하지 않았습니다(대조용)."
        + " 은행·카드 기록 없이 현금으로만 낸 건이 있으면 날짜·금액을 알려 주시면 장부에 넣겠습니다.");
    return out;
  }

  static String won(long amount) {
    return NumberFormat.getNumberInstance(Locale.KOREA).format(amount) + "원";
  }

  private static String sha256Hex(byte[] bytes) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
