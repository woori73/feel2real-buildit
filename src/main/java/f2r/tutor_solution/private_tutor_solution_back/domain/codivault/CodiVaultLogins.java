package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService.Owner;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 「코디 금고 화면 하나」: 사이트마다 코디가 어떻게 들어가는지 한 줄씩.
 * 이미 저장된 금고 항목·로그인 유지·바깥 AI 연결만 읽는다. 값(비밀번호·인증서·로그인 상태)은 읽지도 돌려주지도 않는다.
 */
@Service
class CodiVaultLogins {
  private static final DateTimeFormatter MD = DateTimeFormatter.ofPattern("MM/dd");

  private final CodiVaultItemRepository items;
  private final CodiVaultSiteRepository sites;
  private final CodiVaultApprovalRepository approvals;
  private final Clock clock;

  @Autowired
  CodiVaultLogins(CodiVaultItemRepository items, CodiVaultSiteRepository sites, CodiVaultApprovalRepository approvals) {
    this(items, sites, approvals, Clock.system(KstTime.ZONE));
  }

  CodiVaultLogins(CodiVaultItemRepository items, CodiVaultSiteRepository sites, CodiVaultApprovalRepository approvals,
      Clock clock) {
    this.items = items;
    this.sites = sites;
    this.approvals = approvals;
    this.clock = clock;
  }

  /** 바깥 AI 연결 한 건(이름·연결한 때·마지막으로 쓴 때(없으면 null)·곧 다시 연결해야 하는지). 열쇠 값은 없다. */
  record Connection(String id, String name, LocalDateTime connectedAt, LocalDateTime lastUsedAt, boolean renewSoon) {}

  /**
   * 들어가는 방법 하나. remove: ITEM(금고 항목 지우기) · SESSION(로그인 상태 지우기) · CONNECTION(연결 끊기) · null(버튼 없음).
   * removeId: ITEM=항목 id, SESSION=사이트 주소, CONNECTION=연결 id.
   */
  record Way(String method, LocalDateTime lastUsedAt, String note, String remove, String removeId) {}

  /** approvedToday: 승인이 필요한 사이트만 true/false, 필요 없으면 null. */
  record Row(String site, List<Way> ways, Boolean approvedToday) {}

  @Transactional(readOnly = true)
  public List<Row> rows(Owner o, List<Connection> connections) {
    LocalDateTime now = LocalDateTime.now(clock);
    Map<String, String> names = new LinkedHashMap<>();
    Map<String, String> approvalSite = new LinkedHashMap<>();
    Map<String, List<Way>> ways = new LinkedHashMap<>();
    List<CodiVaultItem> profile = new ArrayList<>();
    for (CodiVaultItem i : items.findByAcademyIdOrderByCreatedAtDesc(o.academyId())) {
      if (i.expired(now)) continue;
      switch (i.getKind()) {
        case PASSWORD, CERTIFICATE -> {
          String code = CodiVaultSiteCode.of(i);
          String key = code.equals(CodiVaultSiteCode.ETC) ? "LABEL:" + i.getLabel() : code;
          add(names, ways, approvalSite, key, code.equals(CodiVaultSiteCode.ETC) ? i.getLabel() : CodiVaultSiteCode.label(code),
              code, new Way(i.getKind() == CodiVaultKind.PASSWORD ? "PC가 저장된 비밀번호로" : "공동인증서",
                  i.getLastUsedAt(), i.getExpiresOn() == null ? null : day(i.getExpiresOn()) + " 만료", "ITEM", i.getId()));
        }
        case SESSION -> {
          String host = i.getSite();
          String code = CodiVaultSiteCode.fromHost(host);
          String name = code.equals(CodiVaultSiteCode.ETC) ? siteLabel(o.academyId(), host, i.getLabel())
              : CodiVaultSiteCode.label(code);
          add(names, ways, approvalSite, code.equals(CodiVaultSiteCode.ETC) ? "HOST:" + host : code, name, code,
              new Way("로그인 유지 " + day(i.getExpiresAt().toLocalDate()) + "까지", i.getLastUsedAt(), null, "SESSION", host));
        }
        case CARD -> add(names, ways, approvalSite, "CARD:" + i.getId(), i.getLabel(), CodiVaultSiteCode.ETC,
            new Way("저장된 카드 " + i.getHint(), i.getLastUsedAt(), null, "ITEM", i.getId()));
        case LG_PAT -> add(names, ways, approvalSite, "LG", CodiVaultKind.LG_PAT.label, CodiVaultSiteCode.ETC,
            new Way("연결됨", i.getLastUsedAt(), null, "ITEM", i.getId()));
        case PROFILE -> profile.add(i);
      }
    }
    if (!profile.isEmpty()) {
      LocalDateTime last = profile.stream().map(CodiVaultItem::getLastUsedAt).filter(Objects::nonNull)
          .max(Comparator.naturalOrder()).orElse(null);
      add(names, ways, approvalSite, "PROFILE", CodiVaultKind.PROFILE.label, CodiVaultSiteCode.ETC,
          new Way("신청서 칸 채우기 " + profile.size() + "칸", last, null, null, null));
    }
    for (Connection c : connections) {
      add(names, ways, approvalSite, "CONNECTION:" + c.id(), c.name(), CodiVaultSiteCode.ETC,
          new Way(c.renewSoon() ? "연결됨 · 곧 다시 연결" : "연결됨", c.lastUsedAt(), connectionNote(c), "CONNECTION", c.id()));
    }
    LocalDateTime today = now.toLocalDate().atStartOfDay();
    List<Row> out = new ArrayList<>();
    for (Map.Entry<String, List<Way>> e : ways.entrySet()) {
      String code = approvalSite.get(e.getKey());
      Boolean approved = CodiVaultSiteCode.needsApproval(code)
          ? approvals.existsByAcademyIdAndSiteAndStatusAndAutoApprovedFalseAndDecidedAtGreaterThanEqual(o.academyId(),
              code, CodiVaultApproval.APPROVED, today)
          : null;
      out.add(new Row(names.get(e.getKey()), List.copyOf(e.getValue()), approved));
    }
    out.sort(Comparator.comparing(CodiVaultLogins::lastUsed, Comparator.nullsLast(Comparator.reverseOrder()))
        .thenComparing(Row::site));
    return out;
  }

  private static void add(Map<String, String> names, Map<String, List<Way>> ways, Map<String, String> approvalSite,
      String key, String name, String code, Way way) {
    names.putIfAbsent(key, name);
    approvalSite.putIfAbsent(key, code);
    ways.computeIfAbsent(key, k -> new ArrayList<>()).add(way);
  }

  /** 로그인 유지 사이트 이름: 원장이 본 이름(사이트 설정) → 저장할 때 받은 이름 → 주소. */
  private String siteLabel(long academyId, String host, String itemLabel) {
    return sites.findByAcademyIdAndSite(academyId, host).map(CodiVaultSite::getLabel).filter(s -> !s.isBlank())
        .orElse(itemLabel == null || itemLabel.isBlank() ? host : itemLabel);
  }

  private static LocalDateTime lastUsed(Row r) {
    return r.ways().stream().map(Way::lastUsedAt).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
  }

  /** 쓴 적이 있으면 메모 없음(화면이 「마지막 오늘 09:30」을 보인다). 안 썼으면 「아직 안 씀 · 12/11 연결」. */
  static String connectionNote(Connection c) {
    if (c.lastUsedAt() != null) return null;
    return c.connectedAt() == null ? "아직 안 씀" : "아직 안 씀 · " + day(c.connectedAt().toLocalDate()) + " 연결";
  }

  static String day(LocalDate d) {
    return MD.format(d);
  }
}
