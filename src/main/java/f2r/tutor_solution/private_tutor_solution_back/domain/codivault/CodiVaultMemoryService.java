package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService.Owner;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 코디 금고 2: 「내 정보」(PROFILE)와 사이트 로그인 유지(SESSION), 「다음부터 코디가 로그인할까요?」 한 번 묻기.
 *
 * <p>원장 원칙: 정보를 저장해 두어야 편하고, 편해야 매일 쓴다. 한 번 알려 준 것은 다시 묻지 않는다.
 * 값은 기존 금고와 같이 AES-GCM 암호문으로만 두고, 화면·코디(Claude)에는 가린 힌트만, 평문은 학원 PC 워커만 받는다.
 */
@Service
public class CodiVaultMemoryService {
  static final int SESSION_MAX_DAYS = 90;
  static final int SESSION_MAX_BYTES = 512 * 1024;
  /** 「아니요」 뒤 작업 끝 신호(jobs/{id}/finish)가 오지 않아도 이 시간이 지나면 정각 정리에서 지운다. */
  static final int DROP_AFTER_HOURS = 12;
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String HOST = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+";

  private final CodiVaultService vault;
  private final CodiVaultItemRepository items;
  private final CodiVaultSiteRepository sites;
  private final CodiVaultEventRepository events;
  private final CodiVaultApprovalRepository approvals;
  private final CodiVaultCipher cipher;
  private final Clock clock;
  /** 로그인 상태 저장은 첫 저장 충돌 때 새 트랜잭션으로 한 번 더 하므로 직접 트랜잭션을 연다. */
  private final TransactionOperations tx;

  @Autowired
  public CodiVaultMemoryService(CodiVaultService vault, CodiVaultItemRepository items, CodiVaultSiteRepository sites,
      CodiVaultEventRepository events, CodiVaultApprovalRepository approvals, CodiVaultCipher cipher,
      PlatformTransactionManager transactions) {
    this(vault, items, sites, events, approvals, cipher, Clock.system(KstTime.ZONE), new TransactionTemplate(transactions));
  }

  CodiVaultMemoryService(CodiVaultService vault, CodiVaultItemRepository items, CodiVaultSiteRepository sites,
      CodiVaultEventRepository events, CodiVaultApprovalRepository approvals, CodiVaultCipher cipher, Clock clock) {
    this(vault, items, sites, events, approvals, cipher, clock, TransactionOperations.withoutTransaction());
  }

  CodiVaultMemoryService(CodiVaultService vault, CodiVaultItemRepository items, CodiVaultSiteRepository sites,
      CodiVaultEventRepository events, CodiVaultApprovalRepository approvals, CodiVaultCipher cipher, Clock clock,
      TransactionOperations tx) {
    this.tx = tx;
    this.vault = vault;
    this.items = items;
    this.sites = sites;
    this.events = events;
    this.approvals = approvals;
    this.cipher = cipher;
    this.clock = clock;
  }

  public record FieldView(String field, String label, boolean multiple, List<ProfileValue> values) {}

  public record ProfileValue(String itemId, String label, String hint, LocalDateTime updatedAt) {}

  /** dropAfterJob: 「아니요」를 받았고 지금 작업이 끝나면 지운다. */
  public record SiteView(String site, String label, boolean keepLogin, boolean saved, LocalDateTime expiresAt,
      LocalDateTime lastUsedAt, boolean dropAfterJob) {}

  public record Offer(String site, String label, String question) {}

  public record Memory(boolean ready, List<FieldView> profile, List<SiteView> sites) {}

  // ───────────── 원장 화면 ─────────────

  @Transactional(readOnly = true)
  public Memory memory(Owner o) {
    LocalDateTime now = now();
    Map<String, List<ProfileValue>> byField = new LinkedHashMap<>();
    for (CodiVaultItem i : items.findByAcademyIdAndKindOrderByCreatedAtAsc(o.academyId(), CodiVaultKind.PROFILE)) {
      byField.computeIfAbsent(i.getField(), k -> new ArrayList<>())
          .add(new ProfileValue(i.getId(), i.getLabel(), i.getHint(), i.getUpdatedAt() == null ? i.getCreatedAt() : i.getUpdatedAt()));
    }
    List<FieldView> profile = new ArrayList<>();
    for (CodiVaultProfileField f : CodiVaultProfileField.values()) {
      profile.add(new FieldView(f.name(), f.label, f.multiple(), byField.getOrDefault(f.name(), List.of())));
    }
    List<SiteView> siteViews = new ArrayList<>();
    for (CodiVaultSite s : sites.findByAcademyIdOrderBySiteAsc(o.academyId())) {
      Optional<CodiVaultItem> session = items.findFirstByAcademyIdAndKindAndSite(o.academyId(), CodiVaultKind.SESSION, s.getSite())
          .filter(i -> !i.expired(now));
      siteViews.add(new SiteView(s.getSite(), s.getLabel(), s.isKeepLogin(), session.isPresent(),
          session.map(CodiVaultItem::getExpiresAt).orElse(null), session.map(CodiVaultItem::getLastUsedAt).orElse(null),
          s.getDropJobId() != null && session.isPresent()));
    }
    return new Memory(cipher.ready(), profile, siteViews);
  }

  /**
   * 「내 정보」 저장. 한 칸짜리는 같은 칸을 덮어쓰고, 배송지는 itemId가 있으면 그 항목을 덮어쓰고 없으면 새로 더한다.
   * 돌려주는 것은 가린 힌트뿐이다(예전 값·새 값 모두 다시 보여 주지 않는다).
   */
  @Transactional
  public ProfileValue saveProfile(Owner o, String rawField, String value, String itemId, String rawLabel) {
    CodiVaultProfileField field = CodiVaultProfileField.parse(rawField);
    String clean = field.normalize(value);
    String label = profileLabel(field, rawLabel);
    if (!cipher.ready()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, CodiVaultCipher.NOT_READY);
    List<CodiVaultItem> same = items.findByAcademyIdAndKindAndField(o.academyId(), CodiVaultKind.PROFILE, field.name());
    CodiVaultItem target;
    if (field.multiple()) {
      target = itemId == null || itemId.isBlank() ? null : same.stream().filter(i -> i.getId().equals(itemId)).findFirst()
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "배송지를 찾을 수 없습니다."));
      if (target == null && same.size() >= CodiVaultProfileField.MAX_SHIPPING) {
        throw new IllegalArgumentException("배송지는 " + CodiVaultProfileField.MAX_SHIPPING + "개까지 저장합니다. 안 쓰는 배송지를 고치거나 지워 주세요.");
      }
      if (target == null) label = label != null ? label : "배송지 " + (same.size() + 1);
    } else {
      target = same.isEmpty() ? null : same.get(0);
      label = field.label;
    }
    Map<String, Object> secret = new LinkedHashMap<>();
    secret.put("field", field.name());
    secret.put("value", clean);
    LocalDateTime now = now();
    String action;
    if (target == null) {
      target = CodiVaultItem.profile(o.academyId(), field, label, field.mask(clean), o.userId(), now);
      action = "SAVE";
    } else {
      target.overwrite(label == null ? target.getLabel() : label, field.mask(clean), null, now);
      action = "UPDATE";
    }
    target.seal(cipher.seal(JSON.writeValueAsBytes(secret), target.aad()), CodiVaultCipher.KEY_VERSION);
    items.save(target);
    events.save(new CodiVaultEvent(o.academyId(), target, action, null, null, o.actor(), now));
    return new ProfileValue(target.getId(), target.getLabel(), target.getHint(), now);
  }

  /** 사이트별 로그인 유지. 끄면 저장된 로그인 상태를 바로 지운다. */
  @Transactional
  public SiteView setKeepLogin(Owner o, String rawSite, boolean keep) {
    String site = site(rawSite);
    CodiVaultSite s = sites.findByAcademyIdAndSite(o.academyId(), site)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "로그인 유지 사이트를 찾을 수 없습니다."));
    LocalDateTime now = now();
    s.keepLogin(keep, now);
    if (!keep) dropSession(o.academyId(), site, "SESSION_OFF", o.actor(), now);
    events.save(new CodiVaultEvent(o.academyId(), CodiVaultKind.SESSION, s.getLabel(), keep ? "KEEP_ON" : "KEEP_OFF",
        null, null, o.actor(), now));
    return memory(o).sites().stream().filter(v -> v.site().equals(site)).findFirst().orElseThrow();
  }

  /** 저장된 로그인 상태만 지운다(사이트 켜기/끄기는 그대로). */
  @Transactional
  public void deleteSession(Owner o, String rawSite) {
    String site = site(rawSite);
    if (!dropSession(o.academyId(), site, "DELETE", o.actor(), now())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "저장된 로그인 상태가 없습니다.");
    }
  }

  /**
   * 「다음부터 코디가 로그인할까요?」 카드. 물어볼 차례(PENDING)인 사이트를 돌려주고 바로 SHOWN으로 바꿔 한 번만 보이게 한다.
   */
  @Transactional
  public List<Offer> takeOffers(Owner o) {
    LocalDateTime now = now();
    List<Offer> out = new ArrayList<>();
    for (CodiVaultSite s : sites.findByAcademyIdAndOfferState(o.academyId(), CodiVaultSite.PENDING)) {
      s.shown(now);
      out.add(new Offer(s.getSite(), s.getLabel(), "다음부터 코디가 " + s.getLabel() + "에 로그인할까요?"));
    }
    return out;
  }

  /**
   * 예: 로그인 유지 켬. 아니요: 그 사이트 로그인 유지를 끄고, 저장한 작업이 아직 돌고 있으면 그 작업이 끝날 때(jobs/{id}/finish)
   * 로그인 상태를 지운다. 작업이 이미 끝났으면 바로 지운다.
   */
  @Transactional
  public SiteView answerOffer(Owner o, String rawSite, String answer) {
    String site = site(rawSite);
    String a = answer == null ? "" : answer.strip().toUpperCase(Locale.ROOT);
    if (!a.equals("YES") && !a.equals("NO")) throw new IllegalArgumentException("answer는 YES 또는 NO입니다.");
    CodiVaultSite s = sites.findByAcademyIdAndSite(o.academyId(), site)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "로그인 유지 사이트를 찾을 수 없습니다."));
    LocalDateTime now = now();
    boolean yes = a.equals("YES");
    boolean later = s.answer(yes, now);
    if (!yes && !later) dropSession(o.academyId(), site, "SESSION_OFF", o.actor(), now);
    events.save(new CodiVaultEvent(o.academyId(), CodiVaultKind.SESSION, s.getLabel(), yes ? "OFFER_YES" : "OFFER_NO",
        null, null, o.actor(), now));
    return memory(o).sites().stream().filter(v -> v.site().equals(site)).findFirst().orElseThrow();
  }

  // ───────────── 학원 PC(워커) ─────────────

  /**
   * 워커가 로그인에 성공한 뒤 넘긴 Playwright storageState(쿠키·localStorage)를 봉인한다.
   * 만료 = min(가장 늦은 쿠키 만료, 지금+90일). 사이트 로그인 유지가 꺼져 있으면 저장하지 않는다.
   */
  public Map<String, Object> workerSaveSession(String deviceToken, String rawSite, String rawLabel, JsonNode state) {
    return workerSaveSession(deviceToken, rawSite, rawLabel, state, null);
  }

  /**
   * jobId를 주면 「아니요」일 때 그 작업이 끝날 때까지 로그인 상태를 두었다가 지운다.
   * 같은 사이트를 두 PC가 동시에 처음 저장하면 한쪽이 유일키(academy_id, site)에 걸린다. 그때는 새 트랜잭션에서
   * 다시 조회해 그 줄을 덮어쓴다(500 대신). 두 번째도 걸리면 409.
   */
  public Map<String, Object> workerSaveSession(String deviceToken, String rawSite, String rawLabel, JsonNode state,
      String jobId) {
    try {
      return tx.execute(st -> saveSessionOnce(deviceToken, rawSite, rawLabel, state, jobId));
    } catch (DataIntegrityViolationException firstSaveRace) {
      try {
        return tx.execute(st -> saveSessionOnce(deviceToken, rawSite, rawLabel, state, jobId));
      } catch (DataIntegrityViolationException again) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "같은 사이트를 동시에 저장하고 있습니다. 잠시 뒤 다시 저장해 주세요.");
      }
    }
  }

  private Map<String, Object> saveSessionOnce(String deviceToken, String rawSite, String rawLabel, JsonNode state,
      String jobId) {
    CodiVaultDevice d = vault.device(deviceToken);
    String job = CodiVaultRules.jobId(jobId);
    String site = site(rawSite);
    String label = sessionLabel(rawLabel, site);
    byte[] packed = checkState(state);
    LocalDateTime now = now();
    LocalDateTime expiresAt = sessionExpiry(state, now);
    if (!cipher.ready()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, CodiVaultCipher.NOT_READY);
    CodiVaultSite found = sites.findByAcademyIdAndSite(d.getAcademyId(), site).orElse(null);
    CodiVaultSite s = found != null ? found : new CodiVaultSite(d.getAcademyId(), site, label, now);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("site", site);
    if (!s.isKeepLogin()) {
      out.put("saved", false);
      out.put("reason", "원장님이 이 사이트 로그인 유지를 꺼 두었습니다.");
      return out;
    }
    s.sessionSaved(label, job, now);
    // 새 줄은 바로 flush해 유일키 충돌을 여기서(재시도 가능한 자리에서) 알게 한다.
    if (found == null) sites.saveAndFlush(s);
    else sites.save(s);
    String hint = "쿠키 " + state.path("cookies").size() + "개 · " + expiresAt.toLocalDate() + "까지";
    CodiVaultItem item = items.findFirstByAcademyIdAndKindAndSite(d.getAcademyId(), CodiVaultKind.SESSION, site).orElse(null);
    if (item == null) {
      // created_by 0 = 학원 PC가 저장(사람 계정 아님).
      item = CodiVaultItem.session(d.getAcademyId(), site, label, hint, expiresAt, 0L, now);
    } else {
      item.overwrite(label, hint, expiresAt, now);
    }
    item.seal(cipher.seal(packed, item.aad()), CodiVaultCipher.KEY_VERSION);
    items.save(item);
    d.used(now);
    events.save(new CodiVaultEvent(d.getAcademyId(), item, "SESSION_SAVE", null, null, "DEVICE:" + d.getName(), now));
    out.put("saved", true);
    out.put("expiresAt", expiresAt);
    return out;
  }

  /**
   * 저장된 로그인 상태 꺼내기. 없거나 만료·꺼짐이면 404/409 — 워커는 사람 로그인으로 돌아간다.
   * 목적은 사이트별 허용 목록만(홈택스: HOMETAX_VIEW·HOMETAX_FILL, 카드사: CARD_SALES_VIEW·CARD_STATEMENT_DOWNLOAD).
   * 「아니요」를 받았어도 저장한 그 작업 안에서는 끝날 때까지 쓴다.
   * 홈택스·여신협회·카드사는 값 꺼내기와 같이 원장 승인(approvalId: 같은 학원·APPROVED·같은 사이트·같은 목적·오늘 KST)이 있어야 연다.
   * 승인은 세션 조회보다 먼저 확인한다(승인 없이 저장 여부·만료를 알 수 없게).
   * 만료 분기는 지운 뒤 404를 던진다. 그 삭제·EXPIRE 기록이 롤백되지 않게 ResponseStatusException은 롤백하지 않는다
   * (이 메서드에서 그 예외는 만료 분기 말고는 쓰기 전에만 난다).
   */
  @Transactional(noRollbackFor = ResponseStatusException.class)
  public Map<String, Object> workerOpenSession(String deviceToken, String rawSite, String purpose, String jobId) {
    return workerOpenSession(deviceToken, rawSite, purpose, jobId, null);
  }

  @Transactional(noRollbackFor = ResponseStatusException.class)
  public Map<String, Object> workerOpenSession(String deviceToken, String rawSite, String purpose, String jobId,
      String approvalId) {
    CodiVaultDevice d = vault.device(deviceToken);
    String site = site(rawSite);
    String code = CodiVaultSiteCode.fromHost(site);
    String why = CodiVaultSiteCode.purpose(code, purpose);
    String job = jobId(jobId);
    LocalDateTime now = now();
    if (CodiVaultSiteCode.needsApproval(code) && (approvalId == null
        || approvals.findByIdAndAcademyId(approvalId, d.getAcademyId()).filter(a -> a.allowsSite(code, why, now)).isEmpty())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "원장님 승인이 필요해요. /approvals로 " + CodiVaultSiteCode.label(code) + " 승인을 받은 뒤 approvalId를 함께 보내 주세요.");
    }
    if (sites.findByAcademyIdAndSite(d.getAcademyId(), site)
        .map(s -> !s.isKeepLogin() && (job == null || !job.equals(s.getDropJobId()))).orElse(false)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "원장님이 이 사이트 로그인 유지를 꺼 두었습니다.");
    }
    CodiVaultItem item = items.findFirstByAcademyIdAndKindAndSite(d.getAcademyId(), CodiVaultKind.SESSION, site)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "저장된 로그인 상태가 없습니다."));
    if (item.expired(now)) {
      items.delete(item);
      events.save(new CodiVaultEvent(d.getAcademyId(), item, "EXPIRE", null, null, "SYSTEM", now));
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "로그인 유지 기간이 끝났습니다. 다시 로그인해 주세요.");
    }
    JsonNode state = JSON.readTree(cipher.open(item.getCipherText(), item.aad()));
    item.used(now);
    d.used(now);
    events.save(new CodiVaultEvent(d.getAcademyId(), item, "USE", why, job, "DEVICE:" + d.getName(), now));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("site", site);
    out.put("label", item.getLabel());
    out.put("expiresAt", item.getExpiresAt());
    out.put("state", state);
    out.put("handling", "브라우저 context에 바로 넣고 파일·로그·대화로 내보내지 말 것. 작업이 끝나면 새 상태를 sessions로 다시 저장.");
    return out;
  }

  /** 「내 정보」 평문. 주문·신청서 칸 채우기에만 쓴다. 읽을 때마다 USE 기록 한 줄. */
  @Transactional
  public Map<String, Object> workerProfile(String deviceToken, String purpose, String jobId) {
    CodiVaultDevice d = vault.device(deviceToken);
    String why = purpose(purpose);
    String job = jobId(jobId);
    Map<String, Object> fields = new LinkedHashMap<>();
    List<Map<String, Object>> shipping = new ArrayList<>();
    List<CodiVaultItem> all = items.findByAcademyIdAndKindOrderByCreatedAtAsc(d.getAcademyId(), CodiVaultKind.PROFILE);
    LocalDateTime now = now();
    for (CodiVaultItem i : all) {
      String value = JSON.readTree(cipher.open(i.getCipherText(), i.aad())).path("value").asString();
      if (CodiVaultProfileField.SHIPPING_ADDRESS.name().equals(i.getField())) {
        Map<String, Object> one = new LinkedHashMap<>();
        one.put("itemId", i.getId());
        one.put("label", i.getLabel());
        one.put("value", value);
        shipping.add(one);
      } else {
        fields.put(i.getField(), value);
      }
      i.used(now);
    }
    d.used(now);
    events.save(new CodiVaultEvent(d.getAcademyId(), CodiVaultKind.PROFILE, "내 정보 " + all.size() + "칸", "USE", why, job,
        "DEVICE:" + d.getName(), now));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("fields", fields);
    out.put("shippingAddresses", shipping);
    out.put("handling", "칸 채우기에만 쓰고 저장·출력·대화 전달 금지. 제출·결제 마지막 버튼은 원장님이 누른다.");
    return out;
  }

  /**
   * 작업 끝. 이 작업에서 「아니요」를 받은 사이트의 로그인 상태를 지운다(기록 JOB_DROP).
   * 돌려주는 것은 지운 사이트 호스트뿐이다.
   */
  @Transactional
  public Map<String, Object> workerFinishJob(String deviceToken, String jobId) {
    CodiVaultDevice d = vault.device(deviceToken);
    String job = CodiVaultRules.jobId(jobId);
    if (job == null) throw new IllegalArgumentException("jobId를 적어 주세요.");
    LocalDateTime now = now();
    List<String> dropped = new ArrayList<>();
    for (CodiVaultSite s : sites.findByAcademyIdOrderBySiteAsc(d.getAcademyId())) {
      if (s.jobFinished(job) && dropSession(d.getAcademyId(), s.getSite(), "JOB_DROP", "DEVICE:" + d.getName(), now)) {
        dropped.add(s.getSite());
      }
    }
    d.used(now);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("jobId", job);
    out.put("droppedSites", dropped);
    return out;
  }

  /** 만료된 로그인 상태 정리(매시간). 기록은 남긴다. */
  @Scheduled(fixedDelayString = "${codi.vault.session-purge-ms:3600000}", initialDelayString = "${codi.vault.session-purge-ms:3600000}")
  @Transactional
  public int purgeExpiredSessions() {
    LocalDateTime now = now();
    List<CodiVaultItem> expired = items.findByKindAndExpiresAtLessThanEqual(CodiVaultKind.SESSION, now);
    for (CodiVaultItem i : expired) {
      items.delete(i);
      events.save(new CodiVaultEvent(i.getAcademyId(), i, "EXPIRE", null, null, "SYSTEM", now));
    }
    int dropped = 0;
    // 「아니요」인데 작업 끝 신호가 오지 않은 사이트(워커가 꺼졌을 때 등).
    for (CodiVaultSite s : sites.findByDropJobIdIsNotNullAndAnsweredAtLessThanEqual(now.minusHours(DROP_AFTER_HOURS))) {
      s.dropped();
      if (dropSession(s.getAcademyId(), s.getSite(), "JOB_DROP", "SYSTEM", now)) dropped++;
    }
    return expired.size() + dropped;
  }

  // ───────────── 내부 ─────────────

  /** 사이트는 호스트 이름으로만 묶는다(https://www.hometax.go.kr/xx → www.hometax.go.kr). */
  /** 로그인 상태 이름: 비면 사이트 주소. 표 칸(60자)을 넘으면 자른다(사이트 주소는 100자까지라 그대로 넣으면 500). */
  static String sessionLabel(String rawLabel, String site) {
    String v = rawLabel == null || rawLabel.isBlank() ? site : rawLabel.strip();
    return v.length() > CodiVaultSite.LABEL_MAX ? v.substring(0, CodiVaultSite.LABEL_MAX) : v;
  }

  static String site(String raw) {
    String v = raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
    if (v.contains("://")) {
      try {
        v = Optional.ofNullable(URI.create(v).getHost()).orElse("");
      } catch (IllegalArgumentException e) {
        v = "";
      }
    }
    if (v.length() > 100 || !v.matches(HOST)) throw new IllegalArgumentException("사이트 주소(예: hometax.go.kr)를 확인해 주세요.");
    return v;
  }

  static LocalDateTime sessionExpiry(JsonNode state, LocalDateTime now) {
    LocalDateTime cap = now.plusDays(SESSION_MAX_DAYS);
    double latest = -1;
    for (JsonNode c : state.path("cookies")) {
      double exp = c.path("expires").asDouble(-1);
      if (exp > latest) latest = exp;
    }
    if (latest <= 0) return cap;
    LocalDateTime cookieEnd = LocalDateTime.ofInstant(Instant.ofEpochSecond((long) latest), KstTime.ZONE);
    if (!cookieEnd.isAfter(now)) throw new IllegalArgumentException("이미 만료된 로그인 상태입니다.");
    return cookieEnd.isBefore(cap) ? cookieEnd : cap;
  }

  private static byte[] checkState(JsonNode state) {
    if (state == null || !state.isObject() || !state.path("cookies").isArray()) {
      throw new IllegalArgumentException("state는 Playwright storageState(cookies·origins) 형식이어야 합니다.");
    }
    byte[] packed = JSON.writeValueAsBytes(state);
    if (packed.length > SESSION_MAX_BYTES) throw new IllegalArgumentException("로그인 상태가 너무 큽니다(512KB 이하).");
    return packed;
  }

  private boolean dropSession(long academyId, String site, String action, String actor, LocalDateTime now) {
    Optional<CodiVaultItem> item = items.findFirstByAcademyIdAndKindAndSite(academyId, CodiVaultKind.SESSION, site);
    item.ifPresent(i -> {
      items.delete(i);
      events.save(new CodiVaultEvent(academyId, i, action, null, null, actor, now));
    });
    return item.isPresent();
  }

  private static String profileLabel(CodiVaultProfileField field, String raw) {
    if (!field.multiple() || raw == null || raw.isBlank()) return null;
    return CodiVaultRules.label(raw);
  }

  private static String purpose(String purpose) {
    String why = purpose == null ? "" : purpose.strip().toUpperCase(Locale.ROOT);
    if (!why.matches("[A-Z][A-Z0-9_]{2,39}")) throw new IllegalArgumentException("purpose(예: ORDER_FILL)를 적어 주세요.");
    return why;
  }

  private static String jobId(String jobId) {
    String job = jobId == null || jobId.isBlank() ? null : jobId.strip();
    if (job != null && !job.matches("[A-Za-z0-9-]{1,36}")) throw new IllegalArgumentException("jobId 형식이 올바르지 않습니다.");
    return job;
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock);
  }
}
