package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * 정부지원코디: 기업마당 공고를 월·목 07:10(KST)에 받아 프로필 매칭 후 저장하고, 코디 MCP 도구에 후보를 준다.
 * 키(BIZINFO_API_KEY)가 없으면 HTTP를 부르지 않고 SKIPPED로 기록한다. 수집 실패는 기록만 하고 앱을 멈추지 않는다.
 */
// @Transactional을 붙이지 않는다: 수집이 실패해도 실행 기록은 남아야 한다(저장소 호출마다 커밋).
@Service
@Slf4j
public class GovSupportService {

  static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  static final String SKIPPED_NO_KEY = "skipped: no key";
  static final int RETENTION_DAYS_AFTER_CLOSE = 180;
  static final int DEFAULT_SINCE_DAYS = 7;
  static final int DEFAULT_LIMIT = 30;
  static final int MAX_LIMIT = 100;
  static final Set<String> PROFILES = Set.of(GovSupportMatcher.ACADEMY, GovSupportMatcher.STARTUP, "ALL");
  static final String SOURCE_NOTE = "기업마당 공식 API, 서버 수집(월·목 07:10 KST)";

  private final GovSupportAnnouncementRepository announcements;
  private final GovSupportCollectionRunRepository runs;
  private final BizinfoClient client;
  private final String apiKey;
  private final Clock clock;

  @Autowired
  public GovSupportService(GovSupportAnnouncementRepository announcements, GovSupportCollectionRunRepository runs,
      BizinfoClient client, @Value("${BIZINFO_API_KEY:}") String apiKey) {
    this(announcements, runs, client, apiKey, Clock.system(SEOUL));
  }

  GovSupportService(GovSupportAnnouncementRepository announcements, GovSupportCollectionRunRepository runs,
      BizinfoClient client, String apiKey, Clock clock) {
    this.announcements = announcements;
    this.runs = runs;
    this.client = client;
    this.apiKey = apiKey;
    this.clock = clock;
  }

  @Scheduled(cron = "0 10 7 * * MON,THU", zone = "Asia/Seoul")
  public void scheduledCollect() {
    collect();
  }

  /** 한 번 수집한다. 예외를 밖으로 던지지 않고 실행 기록을 돌려준다. */
  public GovSupportCollectionRun collect() {
    LocalDateTime started = LocalDateTime.now(clock);
    if (apiKey == null || apiKey.isBlank()) {
      log.info("기업마당 수집 건너뜀: BIZINFO_API_KEY 없음");
      return runs.save(new GovSupportCollectionRun(GovSupportAnnouncement.SOURCE_BIZINFO, started,
          LocalDateTime.now(clock), GovSupportCollectionRun.Status.SKIPPED, 0, 0, SKIPPED_NO_KEY));
    }
    int received = 0;
    try {
      BizinfoParser.Parsed parsed = BizinfoParser.parse(client.fetchLatest(apiKey));
      if (!parsed.success()) return failed(started, 0, "응답 형식 오류: " + parsed.error());
      received = parsed.notices().size();
      int created = upsert(parsed.notices(), LocalDateTime.now(clock));
      int deleted = announcements.deleteClosedBefore(LocalDate.now(clock).minusDays(RETENTION_DAYS_AFTER_CLOSE));
      log.info("기업마당 수집 완료: 받은 {}건, 새 {}건, 오래된 공고 삭제 {}건", received, created, deleted);
      return runs.save(new GovSupportCollectionRun(GovSupportAnnouncement.SOURCE_BIZINFO, started,
          LocalDateTime.now(clock), GovSupportCollectionRun.Status.OK, received, created, null));
    } catch (BizinfoClient.FetchException e) {
      return failed(started, received, e.getMessage());
    } catch (RuntimeException e) {
      return failed(started, received, "저장 실패(" + e.getClass().getSimpleName() + ")");
    }
  }

  private GovSupportCollectionRun failed(LocalDateTime started, int received, String reason) {
    String safe = BizinfoClient.mask(reason);
    log.warn("기업마당 수집 실패: {}", safe);
    return runs.save(new GovSupportCollectionRun(GovSupportAnnouncement.SOURCE_BIZINFO, started,
        LocalDateTime.now(clock), GovSupportCollectionRun.Status.FAILED, received, 0, safe));
  }

  /** 같은 (source, pblancId)는 1건으로 유지한다. 새로 만든 건수를 돌려준다. */
  int upsert(List<BizinfoParser.Notice> notices, LocalDateTime now) {
    Map<String, BizinfoParser.Notice> byId = new LinkedHashMap<>();
    for (var notice : notices) byId.putIfAbsent(notice.externalId(), notice);
    Map<String, GovSupportAnnouncement> existing = announcements
        .findBySourceAndExternalIdIn(GovSupportAnnouncement.SOURCE_BIZINFO, byId.keySet()).stream()
        .collect(Collectors.toMap(GovSupportAnnouncement::getExternalId, Function.identity()));
    int created = 0;
    List<GovSupportAnnouncement> toSave = new ArrayList<>();
    for (var notice : byId.values()) {
      var match = GovSupportMatcher.match(notice);
      var row = existing.get(notice.externalId());
      if (row == null) {
        row = new GovSupportAnnouncement(GovSupportAnnouncement.SOURCE_BIZINFO, notice, match, now);
        created++;
      } else {
        row.refresh(notice, match, now);
      }
      toSave.add(row);
    }
    announcements.saveAll(toSave);
    return created;
  }

  /** 코디 MCP 도구 f2r_gov_support_list. 매칭된 후보만, 마감 임박 순(마감일 모름은 뒤). */
  public Map<String, Object> list(String profile, String since, Boolean includeClosed, Integer limit) {
    String wanted = profile == null || profile.isBlank() ? "ALL" : profile.strip().toUpperCase(java.util.Locale.ROOT);
    if (!PROFILES.contains(wanted)) throw new IllegalArgumentException("profile은 ACADEMY·STARTUP·ALL 중 하나입니다.");
    LocalDate today = LocalDate.now(clock);
    LocalDate from = since == null || since.isBlank() ? today.minusDays(DEFAULT_SINCE_DAYS) : LocalDate.parse(since.strip());
    int max = Math.max(1, Math.min(limit == null ? DEFAULT_LIMIT : limit, MAX_LIMIT));
    boolean withClosed = Boolean.TRUE.equals(includeClosed);

    List<Map<String, Object>> items = announcements
        .findByFirstSeenAtGreaterThanEqualAndMatchedProfilesIsNotNull(from.atStartOfDay()).stream()
        .filter(a -> "ALL".equals(wanted) || List.of(a.getMatchedProfiles().split(",")).contains(wanted))
        .filter(a -> withClosed || a.getApplyEndDate() == null || !a.getApplyEndDate().isBefore(today))
        .sorted(Comparator.comparing(GovSupportAnnouncement::getApplyEndDate,
                Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(GovSupportAnnouncement::getFirstSeenAt, Comparator.reverseOrder()))
        .limit(max)
        .map(a -> item(a, today))
        .toList();

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("items", items);
    out.put("count", items.size());
    out.put("since", from.toString());
    out.put("lastRun", runs.findFirstByOrderByStartedAtDescIdDesc().map(GovSupportService::lastRun).orElse(null));
    out.put("sourceNote", SOURCE_NOTE);
    return out;
  }

  private static Map<String, Object> item(GovSupportAnnouncement a, LocalDate today) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", a.getExternalId());
    m.put("title", a.getTitle());
    m.put("url", a.getUrl());
    m.put("ministry", a.getMinistry());
    m.put("agency", a.getAgency());
    m.put("applyPeriod", a.getApplyPeriodText());
    m.put("applyEndDate", a.getApplyEndDate() == null ? null : a.getApplyEndDate().toString());
    m.put("dDay", a.getApplyEndDate() == null ? null : ChronoUnit.DAYS.between(today, a.getApplyEndDate()));
    m.put("target", a.getTargetText());
    m.put("summary", a.getSummaryText());
    m.put("field", a.getField());
    m.put("hashtags", a.getHashtags());
    m.put("postedAt", a.getPostedAt() == null ? null : a.getPostedAt().toString());
    m.put("firstSeenAt", a.getFirstSeenAt().toString());
    m.put("matchedProfiles", List.of(a.getMatchedProfiles().split(",")));
    m.put("matchKeywords", a.getMatchKeywords() == null ? List.of() : List.of(a.getMatchKeywords().split(",")));
    return m;
  }

  private static Map<String, Object> lastRun(GovSupportCollectionRun run) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("at", run.getStartedAt().toString());
    m.put("status", run.getStatus().name());
    m.put("newCount", run.getNewCount());
    m.put("receivedCount", run.getReceivedCount());
    if (run.getErrorMessage() != null) m.put("note", run.getErrorMessage());
    return m;
  }
}
