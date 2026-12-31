package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyCollectionFreshnessService.Row;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionService.SiteRowsRequest;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 「장부 수집」 화면(/ledger/collect): 원장이 여신금융협회에 직접 로그인해 받은 카드매출 엑셀을 넣으면 건수·합계를 보여 주고,
 * 원장이 누르면 기존 수집 경로({@link EasySiteCollectionService})로 저장한다. 로그인·조회·내려받기는 사람이 한다(서버는 그 사이트에
 * 로그인하지 않고 비밀번호도 받지 않는다). 파일은 보관하지 않는다.
 */
@Service
public class LedgerCollectService {
  static final String DATASET = "CARD_SALES";
  /** 대화 첨부 파일 경로(CoordLedgerFileImport)와 같은 이름이어야 두 경로로 넣어도 한 번만 들어간다. */
  static final String ACCOUNT_REF = "카드매출";
  /** 여신금융협회 화면이 한 번에 조회해 주는 날 수. */
  static final int SLICE_DAYS = 31;
  /** 마지막으로 넣은 날부터 이만큼 지나면 알린다(원장 2026-12-24: 일주일에 한 번). */
  static final int REMIND_DAYS = 7;

  private final EasyTutorAccessService access;
  private final EasyCollectionFreshnessService freshness;
  private final EasySiteCollectionService sites;
  private final Clock clock;

  @Autowired
  public LedgerCollectService(EasyTutorAccessService access, EasyCollectionFreshnessService freshness,
      EasySiteCollectionService sites) {
    this(access, freshness, sites, Clock.system(KstTime.ZONE));
  }

  LedgerCollectService(EasyTutorAccessService access, EasyCollectionFreshnessService freshness,
      EasySiteCollectionService sites, Clock clock) {
    this.access = access;
    this.freshness = freshness;
    this.sites = sites;
    this.clock = clock;
  }

  public record Period(String from, String to) {}

  /** latest: 장부에 들어온 마지막 거래일(없으면 null). periods: 이번에 조회할 기간(31일씩). */
  public record Status(long businessId, String name, String collectedOn, String latest, List<Period> periods) {}

  /** 일주일 넘게 안 넣은 사업체 수와 가장 오래된 마지막 거래일. */
  public record Due(int businesses, LocalDate latest) {}

  public List<Status> status(AuthenticatedPrincipal principal) {
    LocalDate today = LocalDate.now(clock);
    return access.allowedBusinesses(principal).stream().map(b -> {
      Row row = cardSales(b.businessId(), today);
      return new Status(b.businessId(), b.name(), text(row.collectedOn()), text(row.latestTxnDate()),
          periods(row.suggestFrom(), today));
    }).toList();
  }

  /** 전에 카드매출을 넣은 적이 있고 {@value #REMIND_DAYS}일 이상 지난 사업체. 한 번도 안 쓴 사람에게는 알리지 않는다. 없으면 null. */
  public Due due(AuthenticatedPrincipal principal) {
    LocalDate today = LocalDate.now(clock);
    var late = access.allowedBusinesses(principal).stream().map(b -> cardSales(b.businessId(), today))
        .filter(r -> r.collectedOn() != null && !r.collectedOn().isAfter(today.minusDays(REMIND_DAYS))).toList();
    if (late.isEmpty()) return null;
    return new Due(late.size(), late.stream().map(r -> r.latestTxnDate() == null ? r.collectedOn() : r.latestTxnDate())
        .min(LocalDate::compareTo).orElseThrow());
  }

  /** 파일을 읽어 건수·합계와 새로 들어갈 건수를 보여 준다. 저장하지 않는다. */
  public Map<String, Object> preview(AuthenticatedPrincipal principal, long businessId, byte[] file, String filename) {
    var parsed = parse(file, filename);
    Map<String, Object> out = new LinkedHashMap<>(sites.preview(principal, request(businessId, parsed, file)));
    out.put("from", parsed.from().toString());
    out.put("to", parsed.to().toString());
    out.put("count", parsed.count());
    out.put("approvedTotal", parsed.depositTotal());
    out.put("canceledTotal", parsed.withdrawTotal());
    out.put("netTotal", parsed.depositTotal() - parsed.withdrawTotal());
    return out;
  }

  /** 원장이 본 건수·합계와 같은 파일일 때만 저장한다. 같은 파일을 다시 넣어도 한 번만 들어간다. */
  public Map<String, Object> save(AuthenticatedPrincipal principal, long businessId, byte[] file, String filename,
      int seenCount, long seenNetTotal) {
    var parsed = parse(file, filename);
    if (parsed.count() != seenCount || parsed.depositTotal() - parsed.withdrawTotal() != seenNetTotal) {
      throw new IllegalArgumentException("확인하신 파일과 다릅니다. 파일을 다시 골라 주세요. 저장하지 않았습니다.");
    }
    var saved = sites.save(principal, request(businessId, parsed, file));
    var run = saved.run();
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("saved", run == null ? 0 : run.acceptedCount());
    out.put("existing", run == null ? parsed.count() : run.duplicateCount());
    out.put("errors", run == null ? 0 : run.errorCount());
    out.put("review", run == null ? 0 : run.ledgerReviewCount());
    return out;
  }

  private Row cardSales(long businessId, LocalDate today) {
    return freshness.check(businessId, today).stream().filter(r -> DATASET.equals(r.dataset())).findFirst().orElseThrow();
  }

  private static EasyStatementFileParser.Parsed parse(byte[] file, String filename) {
    var parsed = EasyStatementFileParser.parse(file, filename);
    if (parsed.format() != EasyStatementFileParser.Format.CREFIA_CARDSALES) {
      throw new IllegalArgumentException("은행 거래내역 파일 같아요. 여신금융협회 「승인내역」에서 받은 엑셀을 넣어 주세요.");
    }
    return parsed;
  }

  private static SiteRowsRequest request(long businessId, EasyStatementFileParser.Parsed parsed, byte[] file) {
    String key = "collect-" + EasyCollectionDedupeKeys.rawHash(java.util.HexFormat.of().formatHex(file));
    return new SiteRowsRequest(businessId, "CREFIA_CARDSALES", DATASET, ACCOUNT_REF, parsed.from().toString(),
        parsed.to().toString(), parsed.count(), Math.addExact(parsed.depositTotal(), parsed.withdrawTotal()),
        key, parsed.rows());
  }

  static List<Period> periods(LocalDate from, LocalDate today) {
    var out = new ArrayList<Period>();
    for (LocalDate start = from; !start.isAfter(today); start = start.plusDays(SLICE_DAYS)) {
      LocalDate end = start.plusDays(SLICE_DAYS - 1);
      out.add(new Period(start.toString(), (end.isAfter(today) ? today : end).toString()));
    }
    return List.copyOf(out);
  }

  private static String text(LocalDate date) {
    return date == null ? null : date.toString();
  }
}
