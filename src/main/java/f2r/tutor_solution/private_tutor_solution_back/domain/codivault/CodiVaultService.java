package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultRules.FileIn;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 코디 금고(비밀번호·카드·공동인증서).
 *
 * <ul>
 *   <li>학원(academy) 단위. 모든 조회·삭제는 academyId로 묶는다.
 *   <li>항목별 켜기/끄기는 기본 꺼짐. 꺼진 종류는 저장·PC 사용이 막힌다.
 *   <li>값은 서버 키 AES-GCM 암호문만 DB에 둔다. 화면·코디(Claude)·MCP·로그로 나가는 것은 이름·뒷자리·만료일 메타뿐이다.
 *   <li>값을 꺼내는 길은 학원 PC 토큰으로 부르는 {@link #workerSecret} 하나뿐이고, 꺼낼 때마다 기록을 남긴다.
 * </ul>
 */
@Service
public class CodiVaultService {
  static final int ALERT_DAYS = 30;
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String TOKEN_PREFIX = "cv_";

  private final CodiVaultSettingRepository settings;
  private final CodiVaultItemRepository items;
  private final CodiVaultEventRepository events;
  private final CodiVaultDeviceRepository devices;
  private final CodiVaultSiteRepository sites;
  private final CodiVaultApprovalRepository approvals;
  private final CodiVaultCipher cipher;
  private final CodiVaultSecurityNotices notices;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  @Autowired
  public CodiVaultService(CodiVaultSettingRepository settings, CodiVaultItemRepository items,
      CodiVaultEventRepository events, CodiVaultDeviceRepository devices, CodiVaultSiteRepository sites,
      CodiVaultApprovalRepository approvals, CodiVaultCipher cipher, CodiVaultSecurityNotices notices) {
    this(settings, items, events, devices, sites, approvals, cipher, notices, Clock.system(KstTime.ZONE));
  }

  CodiVaultService(CodiVaultSettingRepository settings, CodiVaultItemRepository items, CodiVaultEventRepository events,
      CodiVaultDeviceRepository devices, CodiVaultSiteRepository sites, CodiVaultApprovalRepository approvals,
      CodiVaultCipher cipher, CodiVaultSecurityNotices notices, Clock clock) {
    this.settings = settings;
    this.items = items;
    this.events = events;
    this.devices = devices;
    this.sites = sites;
    this.approvals = approvals;
    this.cipher = cipher;
    this.notices = notices;
    this.clock = clock;
  }

  /** 금고를 쓰는 원장. academyId는 서버가 고른 값만 넣는다(요청 본문 값 금지). */
  public record Owner(long academyId, long userId) {
    String actor() { return "USER:" + userId; }
  }

  public record Switches(boolean password, boolean card, boolean certificate) {}

  public record ItemView(String id, CodiVaultKind kind, String kindLabel, String label, String hint,
      LocalDate expiresOn, Long daysLeft, boolean enabled, LocalDateTime createdAt, LocalDateTime lastUsedAt,
      String site, String siteLabel) {}

  public record Alert(String itemId, String label, LocalDate expiresOn, long daysLeft, String message) {}

  public record DeviceView(String id, String name, LocalDateTime createdAt, LocalDateTime lastUsedAt) {}

  public record IssuedDevice(String id, String name, String token, String notice) {}

  public record EventView(LocalDateTime at, String action, String actionLabel, String kindLabel, String label,
      String purpose, String jobId, String actor) {}

  /** savedCount: 저장된 것 전부(내 정보·로그인 유지 포함), usedToday: 오늘(KST) 코디가 값을 꺼내 쓴 횟수. */
  public record Overview(boolean ready, Switches switches, List<ItemView> items, List<Alert> alerts,
      List<DeviceView> devices, int savedCount, long usedToday) {}

  // ───────────── 원장 화면 ─────────────

  @Transactional
  public Overview overview(Owner o) {
    CodiVaultSetting s = setting(o.academyId());
    LocalDateTime now = now();
    List<CodiVaultItem> saved = items.findByAcademyIdOrderByCreatedAtDesc(o.academyId()).stream()
        .filter(i -> !i.expired(now)).toList();
    // 「내 정보」·로그인 유지는 같은 화면의 자기 칸(/memory)에서 보여 준다.
    List<CodiVaultItem> all = saved.stream().filter(i -> !isMemory(i.getKind())).toList();
    long usedToday = events.countByAcademyIdAndActionAndCreatedAtGreaterThanEqual(o.academyId(), "USE",
        now.toLocalDate().atStartOfDay());
    recordEvent(new CodiVaultEvent(o.academyId(), null, "VIEW", null, null, o.actor(), now));
    return new Overview(cipher.ready(), switches(s), all.stream().map(i -> view(i, s)).toList(), alerts(all),
        devices.findByAcademyIdAndRevokedAtIsNullOrderByCreatedAtDesc(o.academyId()).stream()
            .map(d -> new DeviceView(d.getId(), d.getName(), d.getCreatedAt(), d.getLastUsedAt())).toList(),
        saved.size(), usedToday);
  }

  @Transactional
  public Switches updateSwitches(Owner o, Boolean password, Boolean card, Boolean certificate) {
    CodiVaultSetting s = settings.findById(o.academyId()).orElseGet(() -> new CodiVaultSetting(o.academyId()));
    s.update(password, card, certificate, o.userId(), now());
    settings.save(s);
    recordEvent(new CodiVaultEvent(o.academyId(), null, "SETTING", summary(switches(s)), null, o.actor(), now()));
    return switches(s);
  }

  @Transactional
  public ItemView savePassword(Owner o, String label, String loginId, String password) {
    return savePassword(o, label, loginId, password, null);
  }

  /** site: 이 비밀번호를 쓰는 사이트 묶음(HOMETAX·CARDSALES·CARD_*·ETC, 비우면 ETC). */
  @Transactional
  public ItemView savePassword(Owner o, String label, String loginId, String password, String site) {
    String code = CodiVaultSiteCode.parse(site);
    String name = CodiVaultRules.label(label);
    CodiVaultRules.required(loginId, "아이디", 120);
    CodiVaultRules.required(password, "비밀번호", 200);
    CodiVaultRules.rejectResidentNumber(name, loginId, password);
    Map<String, Object> secret = new LinkedHashMap<>();
    secret.put("loginId", loginId.strip());
    secret.put("password", password);
    return store(o, CodiVaultKind.PASSWORD, name, "아이디 " + CodiVaultRules.maskLogin(loginId), null, code, secret);
  }

  /** Replacement and first insert serialize on the same academy, even when its vault is empty. */
  @Transactional
  public void saveLgKey(Owner owner, String pat) {
    if (!f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ.pilotAcademy(owner.academyId()))
      throw new AccessDeniedException("이 학원에서는 LG 기기 제어를 사용할 수 없어요.");
    if (pat == null || !pat.matches("[!-~]{8,2048}"))
      throw new IllegalArgumentException("LG에서 발급한 열쇠를 확인해 주세요.");
    items.lockAcademy(owner.academyId());
    var now = now();
    String hint = "저장됨 · •••• " + pat.substring(pat.length() - 4);
    var item = items.findFirstByAcademyIdAndKindAndSite(owner.academyId(), CodiVaultKind.LG_PAT, "LG_THINQ")
        .orElseGet(() -> CodiVaultItem.lgKey(owner.academyId(), owner.userId(), hint, now));
    item.overwrite("LG 열쇠", hint, null, now);
    var bytes = pat.getBytes(StandardCharsets.UTF_8);
    try {
      item.seal(cipher.seal(bytes, item.aad()), CodiVaultCipher.KEY_VERSION);
    } finally {
      java.util.Arrays.fill(bytes, (byte) 0);
    }
    items.save(item);
    recordEvent(new CodiVaultEvent(owner.academyId(), item, "SAVE", null, null, owner.actor(), now));
  }

  /** Only the ThinQ transport consumes these bytes. End the DB transaction before contacting LG. */
  @Transactional
  public byte[] openLgKey(Owner owner) {
    if (!f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ.pilotAcademy(owner.academyId()))
      throw new AccessDeniedException("이 학원에서는 LG 기기 제어를 사용할 수 없어요.");
    var row = items.findFirstByAcademyIdAndKindAndSite(owner.academyId(), CodiVaultKind.LG_PAT, "LG_THINQ");
    if (row.isEmpty()) return null;
    var item = row.get();
    item.used(now());
    recordEvent(new CodiVaultEvent(owner.academyId(), item, "USE", "LG 청소기", null, owner.actor(), now()));
    return cipher.open(item.getCipherText(), item.aad());
  }

  @Transactional
  public ItemView saveCard(Owner o, String label, String number, String expiry) {
    String name = CodiVaultRules.label(label);
    CodiVaultRules.rejectResidentNumber(name, number);
    String digits = CodiVaultRules.cardDigits(number);
    LocalDate expiresOn = CodiVaultRules.cardExpiry(expiry);
    Map<String, Object> secret = new LinkedHashMap<>();
    secret.put("number", digits);
    secret.put("expiry", String.format("%02d/%02d", expiresOn.getMonthValue(), expiresOn.getYear() % 100));
    return store(o, CodiVaultKind.CARD, name, "•••• " + digits.substring(digits.length() - 4), expiresOn, null, secret);
  }

  @Transactional
  public ItemView saveCertificate(Owner o, String label, String certificatePassword, LocalDate typedExpiry,
      List<FileIn> files) {
    return saveCertificate(o, label, certificatePassword, typedExpiry, files, null);
  }

  /** 인증서는 site와 상관없이 꺼낼 때마다 원장 승인이 필요하다(같은 날 같은 site는 자동 승인). */
  @Transactional
  public ItemView saveCertificate(Owner o, String label, String certificatePassword, LocalDate typedExpiry,
      List<FileIn> files, String site) {
    String code = CodiVaultSiteCode.parse(site);
    String name = CodiVaultRules.label(label);
    CodiVaultRules.required(certificatePassword, "인증서 비밀번호", 200);
    CodiVaultRules.rejectResidentNumber(name, certificatePassword);
    CodiVaultRules.checkFiles(files);
    LocalDate expiresOn = CodiVaultRules.certificateExpiry(files, typedExpiry);
    List<Map<String, String>> packed = new ArrayList<>();
    for (FileIn f : files) {
      packed.add(Map.of("name", CodiVaultRules.safeFileName(f.name()),
          "base64", Base64.getEncoder().encodeToString(f.bytes())));
    }
    Map<String, Object> secret = new LinkedHashMap<>();
    secret.put("password", certificatePassword);
    secret.put("files", packed);
    return store(o, CodiVaultKind.CERTIFICATE, name, "파일 " + files.size() + "개 · 비밀번호 ••••", expiresOn, code, secret);
  }

  @Transactional
  public void delete(Owner o, String itemId) {
    CodiVaultItem item = items.findByIdAndAcademyId(itemId, o.academyId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "금고 항목을 찾을 수 없습니다."));
    items.delete(item);
    recordEvent(new CodiVaultEvent(o.academyId(), item, "DELETE", null, null, o.actor(), now()));
  }

  /** 전체 삭제: 항목 전부(내 정보·로그인 유지 포함) 삭제 + 사이트 설정 삭제 + 학원 PC 연결 해제 + 모든 항목 끄기. 기록(메타)은 남긴다. */
  @Transactional
  public int deleteAll(Owner o) {
    List<CodiVaultItem> all = items.findByAcademyIdOrderByCreatedAtDesc(o.academyId());
    items.deleteAll(all);
    sites.deleteAll(sites.findByAcademyIdOrderBySiteAsc(o.academyId()));
    LocalDateTime now = now();
    devices.findByAcademyIdAndRevokedAtIsNullOrderByCreatedAtDesc(o.academyId()).forEach(d -> d.revoke(now));
    CodiVaultSetting s = settings.findById(o.academyId()).orElseGet(() -> new CodiVaultSetting(o.academyId()));
    s.update(false, false, false, o.userId(), now);
    settings.save(s);
    recordEvent(new CodiVaultEvent(o.academyId(), null, "DELETE_ALL", all.size() + "개", null, o.actor(), now));
    return all.size();
  }

  @Transactional(readOnly = true)
  public List<EventView> events(Owner o) {
    return events.findByAcademyIdOrderByCreatedAtDescIdDesc(o.academyId(), PageRequest.of(0, 50)).stream()
        .map(e -> new EventView(e.getCreatedAt(), e.getAction(), actionLabel(e.getAction()),
            e.getKind() == null ? null : e.getKind().label, e.getLabel(), e.getPurpose(), e.getJobId(), e.getActor()))
        .toList();
  }

  /** 학원 PC 연결. 토큰은 이 응답에서 한 번만 보이고 DB엔 해시만 남는다. */
  @Transactional
  public IssuedDevice issueDevice(Owner o, String name) {
    String deviceName = CodiVaultRules.label(name);
    byte[] raw = new byte[32];
    random.nextBytes(raw);
    String token = TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    CodiVaultDevice d = devices.save(new CodiVaultDevice(o.academyId(), deviceName, sha256(token), o.userId(), now()));
    recordEvent(new CodiVaultEvent(o.academyId(), null, "DEVICE_ADD", deviceName, null, o.actor(), now()));
    return new IssuedDevice(d.getId(), deviceName, token,
        "이 열쇠는 지금 한 번만 보입니다. 학원 PC의 F2R_VAULT_DEVICE_TOKEN 환경변수에만 넣고 대화·메신저에 붙이지 마세요.");
  }

  @Transactional
  public void revokeDevice(Owner o, String deviceId) {
    CodiVaultDevice d = devices.findByIdAndAcademyId(deviceId, o.academyId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "연결된 PC를 찾을 수 없습니다."));
    d.revoke(now());
    recordEvent(new CodiVaultEvent(o.academyId(), null, "DEVICE_REMOVE", d.getName(), null, o.actor(), now()));
  }

  // ───────────── 코디(Claude)가 보는 메타 ─────────────

  /**
   * 코디 대화·MCP에 넣어도 되는 사실만. 예: 「홈택스 공동인증서 있음(만료 2027-03-31, 114일 남음)」.
   * 값·아이디·카드번호·파일은 절대 넣지 않는다. 꺼진 종류는 「꺼짐」으로 알린다.
   */
  @Transactional(readOnly = true)
  public List<String> codiFacts(long academyId) {
    CodiVaultSetting s = setting(academyId);
    List<String> out = new ArrayList<>();
    List<String> profile = new ArrayList<>();
    LocalDateTime now = now();
    for (CodiVaultItem i : items.findByAcademyIdOrderByCreatedAtDesc(academyId)) {
      if (i.getKind() == CodiVaultKind.LG_PAT) continue;
      if (i.getKind() == CodiVaultKind.PROFILE) {
        profile.add(0, i.getLabel());
        continue;
      }
      if (i.getKind() == CodiVaultKind.SESSION) {
        if (!i.expired(now)) out.add(i.getLabel() + " 로그인 유지 중(" + i.getExpiresAt().toLocalDate() + "까지)");
        continue;
      }
      StringBuilder b = new StringBuilder(i.getLabel());
      if (!i.getLabel().contains(i.getKind().label)) b.append(' ').append(i.getKind().label);
      b.append(" 있음");
      if (i.getExpiresOn() != null) b.append("(만료 ").append(i.getExpiresOn()).append(", ")
          .append(daysLeft(i.getExpiresOn())).append("일 남음)");
      if (!s.enabled(i.getKind())) b.append(" · 사용 꺼짐");
      out.add(b.toString());
    }
    if (!profile.isEmpty()) out.add(0, "내 정보 저장됨: " + String.join(", ", profile.stream().distinct().toList()));
    return out;
  }

  @Transactional(readOnly = true)
  public List<Alert> alerts(long academyId) {
    return alerts(items.findByAcademyIdOrderByCreatedAtDesc(academyId));
  }

  // ───────────── 학원 PC(워커) ─────────────

  @Transactional
  public List<ItemView> workerItems(String deviceToken) {
    CodiVaultDevice d = device(deviceToken);
    CodiVaultSetting s = setting(d.getAcademyId());
    LocalDateTime now = now();
    recordEvent(new CodiVaultEvent(d.getAcademyId(), null, "VIEW", null, null, "DEVICE:" + d.getName(), now));
    return items.findByAcademyIdOrderByCreatedAtDesc(d.getAcademyId()).stream()
        .filter(i -> i.getKind() != CodiVaultKind.LG_PAT && !i.expired(now))
        .map(i -> view(i, s)).toList();
  }

  /**
   * 값을 꺼내는 유일한 길. 학원 PC 토큰의 학원 항목만, 켜진 종류만. 꺼낼 때마다 USE 기록.
   * 돌려준 값은 PC 작업(Playwright)이 칸에 채우는 데만 쓰고 저장·출력·Claude 대화 전달 금지(워커 계약 문서 참고).
   */
  @Transactional
  public Map<String, Object> workerSecret(String deviceToken, String itemId, String purpose, String jobId) {
    return workerSecret(deviceToken, itemId, purpose, jobId, null);
  }

  /**
   * 인증서이거나 site가 홈택스·카드매출·카드사인 항목은 원장 승인(approvalId, 오늘 APPROVED, 같은 site·목적)이 있어야 값을 준다.
   * 목적은 site별 허용 목록만(카드사 결제·이체·한도·해지 → 400).
   */
  @Transactional
  public Map<String, Object> workerSecret(String deviceToken, String itemId, String purpose, String jobId,
      String approvalId) {
    CodiVaultDevice d = device(deviceToken, itemId, approvalId);
    String job = CodiVaultRules.jobId(jobId);
    CodiVaultItem item = items.findByIdAndAcademyId(itemId, d.getAcademyId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "금고 항목을 찾을 수 없습니다."));
    if (item.getKind() == CodiVaultKind.LG_PAT) throw new AccessDeniedException("기기 전용 열쇠입니다.");
    if (isMemory(item.getKind())) {
      throw new IllegalArgumentException("내 정보는 /profile, 로그인 유지는 /sessions/open 으로 꺼내 주세요.");
    }
    String site = CodiVaultSiteCode.of(item);
    String why = CodiVaultSiteCode.purpose(site, purpose);
    if (!setting(d.getAcademyId()).enabled(item.getKind())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "「코디 금고」에서 " + item.getKind().label + " 사용이 꺼져 있습니다.");
    }
    LocalDateTime now = now();
    if (needsApproval(item)) {
      boolean approved = approvalId != null && approvals.findByIdAndAcademyId(approvalId, d.getAcademyId())
          .filter(a -> a.allows(item.getId(), site, why, now)).isPresent();
      if (!approved) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
            "원장님 승인이 필요해요. /approvals로 승인을 받은 뒤 approvalId를 함께 보내 주세요.");
      }
    }
    JsonNode secret = JSON.readTree(cipher.open(item.getCipherText(), item.aad()));
    item.used(now);
    d.used(now);
    recordEvent(new CodiVaultEvent(d.getAcademyId(), item, "USE", why, job, "DEVICE:" + d.getName(), now));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("itemId", item.getId());
    out.put("kind", item.getKind().name());
    out.put("label", item.getLabel());
    out.put("expiresOn", item.getExpiresOn());
    out.put("secret", secret);
    out.put("handling", "칸 채우기에만 쓰고 저장·출력·대화 전달 금지. 인증서는 임시 폴더에 풀고 작업 직후 삭제.");
    return out;
  }

  // ───────────── 내부 ─────────────

  /** 인증서 전부, 그리고 홈택스·카드매출·카드사용 항목은 원장 승인 뒤에만 꺼낸다. */
  static boolean needsApproval(CodiVaultItem item) {
    return item.getKind() == CodiVaultKind.CERTIFICATE || CodiVaultSiteCode.needsApproval(CodiVaultSiteCode.of(item));
  }

  private ItemView store(Owner o, CodiVaultKind kind, String label, String hint, LocalDate expiresOn, String site,
      Map<String, Object> secret) {
    CodiVaultSetting s = setting(o.academyId());
    if (!s.enabled(kind)) {
      throw new IllegalArgumentException("「코디 금고」에서 " + kind.label + " 저장을 먼저 켜 주세요.");
    }
    if (!cipher.ready()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, CodiVaultCipher.NOT_READY);
    CodiVaultItem item = new CodiVaultItem(o.academyId(), kind, label, hint, expiresOn, o.userId(), now());
    item.siteCode(site);
    item.seal(cipher.seal(JSON.writeValueAsBytes(secret), item.aad()), CodiVaultCipher.KEY_VERSION);
    items.save(item);
    recordEvent(new CodiVaultEvent(o.academyId(), item, "SAVE", null, null, o.actor(), now()));
    return view(item, s);
  }

  void recordEvent(CodiVaultEvent event) {
    events.save(event);
    notices.count(event);
  }

  CodiVaultDevice device(String token) {
    return device(token, null, null);
  }

  CodiVaultDevice device(String token, String itemId, String approvalId) {
    String hash = token != null && token.startsWith(TOKEN_PREFIX) && token.length() <= 80 ? sha256(token) : null;
    if (hash != null) {
      var device = devices.findByTokenHashAndRevokedAtIsNull(hash);
      if (device.isPresent()) return device.get();
    }
    notices.denied(hash, itemId, approvalId);
    throw new AccessDeniedException("등록된 학원 PC 금고 열쇠가 필요합니다.");
  }

  private static boolean isMemory(CodiVaultKind kind) {
    return kind == CodiVaultKind.PROFILE || kind == CodiVaultKind.SESSION;
  }

  private CodiVaultSetting setting(long academyId) {
    return settings.findById(academyId).orElseGet(() -> new CodiVaultSetting(academyId));
  }

  private List<Alert> alerts(List<CodiVaultItem> all) {
    List<Alert> out = new ArrayList<>();
    for (CodiVaultItem i : all) {
      if (i.getKind() != CodiVaultKind.CERTIFICATE || i.getExpiresOn() == null) continue;
      long left = daysLeft(i.getExpiresOn());
      if (left > ALERT_DAYS) continue;
      String msg = left < 0 ? i.getLabel() + " 공동인증서가 만료됐어요. 새 인증서로 바꿔 주세요."
          : left == 0 ? i.getLabel() + " 공동인증서가 오늘 만료돼요. 오늘 안에 갱신해 주세요."
          : i.getLabel() + " 공동인증서가 " + left + "일 뒤(" + i.getExpiresOn() + ") 만료돼요. 미리 갱신해 주세요.";
      out.add(new Alert(i.getId(), i.getLabel(), i.getExpiresOn(), left, msg));
    }
    out.sort((a, b) -> Long.compare(a.daysLeft(), b.daysLeft()));
    return out;
  }

  private ItemView view(CodiVaultItem i, CodiVaultSetting s) {
    return new ItemView(i.getId(), i.getKind(), i.getKind().label, i.getLabel(), i.getHint(), i.getExpiresOn(),
        i.getExpiresOn() == null ? null : daysLeft(i.getExpiresOn()), s.enabled(i.getKind()), i.getCreatedAt(),
        i.getLastUsedAt(), i.getSiteCode(), i.getSiteCode() == null ? null : CodiVaultSiteCode.label(i.getSiteCode()));
  }

  private long daysLeft(LocalDate expiresOn) {
    return ChronoUnit.DAYS.between(LocalDate.now(clock), expiresOn);
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock);
  }

  private static Switches switches(CodiVaultSetting s) {
    return new Switches(s.enabled(CodiVaultKind.PASSWORD), s.enabled(CodiVaultKind.CARD),
        s.enabled(CodiVaultKind.CERTIFICATE));
  }

  private static String summary(Switches s) {
    return "P" + (s.password() ? 1 : 0) + "C" + (s.card() ? 1 : 0) + "R" + (s.certificate() ? 1 : 0);
  }

  private static String actionLabel(String action) {
    return switch (action) {
      case "VIEW" -> "열람";
      case "DEVICE_DENIED" -> "미등록 기기 차단";
      case "SAVE" -> "저장";
      case "USE" -> "PC 작업에 사용";
      case "DELETE" -> "삭제";
      case "DELETE_ALL" -> "전체 삭제";
      case "SETTING" -> "켜기/끄기 변경";
      case "DEVICE_ADD" -> "학원 PC 연결";
      case "DEVICE_REMOVE" -> "학원 PC 연결 해제";
      case "UPDATE" -> "덮어쓰기";
      case "SESSION_SAVE" -> "로그인 상태 저장";
      case "SESSION_OFF" -> "로그인 상태 지움";
      case "EXPIRE" -> "로그인 유지 기간 끝남";
      case "KEEP_ON" -> "로그인 유지 켬";
      case "KEEP_OFF" -> "로그인 유지 끔";
      case "OFFER_YES" -> "다음부터 코디 로그인: 예";
      case "OFFER_NO" -> "다음부터 코디 로그인: 아니요";
      case "APPROVE_ASK" -> "승인 요청";
      case "APPROVE" -> "승인";
      case "APPROVE_AUTO" -> "자동 승인(오늘 승인됨)";
      case "DENY" -> "거절";
      case "APPROVE_EXPIRE" -> "15분 무응답으로 멈춤";
      case "JOB_DROP" -> "작업 끝나 로그인 상태 지움";
      default -> action;
    };
  }

  static String sha256(String s) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
