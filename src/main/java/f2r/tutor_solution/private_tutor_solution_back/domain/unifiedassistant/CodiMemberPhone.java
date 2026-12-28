package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 회원용 코디 손(원장 승인 2026-12-22, 카페 공지의 약속). 처음에는 꺼져 있고, 회원이 직접 켜고 고른 앱에서만 움직인다.
 * 은행·카드 앱은 고를 수 없다. 원장·관리자의 휴대폰은 이 설정을 쓰지 않는다.
 */
@Service
public class CodiMemberPhone {
  static final int MAX_APPS = 30;
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Pattern MONEY_LABEL = Pattern.compile(
      "은행|뱅크|뱅킹|카드|페이(?!스|지)|증권|송금|토스(?!트)|저축|대출|캐피탈|보험|금고|신협|수협|농협|지갑|월렛|코인|인증서|홈택스|손택스"
          + "|업비트|빗썸|코인원|스타뱅킹|원큐|1Q|모니모|페이코|핀크|뱅크샐러드|영웅문|키움|카카오뱅크"
          + "|(?i:bank|\\bpay\\b|wallet|paypal|payco|venmo|revolut|\\bwise\\b|chase|\\bciti|\\bhsbc|binance|coinbase|won뱅킹|우리won)");
  private static final Pattern MONEY_PACKAGE = Pattern.compile(
      "(?i)bank|card(?!board)|pay|wallet|viva\\.republica|securities|coin|upbit|bithumb|insurance|hometax"
          + "|kbstar|shinhan|hanaskcard|kebhana|wooribank|nonghyup|\\bnh\\.smart|\\.ibk|\\.kdb|suhyup|kfcc|kiwoom|monimo|finnq|rainist"
          + "|chase\\.sig|\\.citi|hsbc|revolut|transferwise|venmo|binance|korbit");
  /** 권한·설치·비밀번호를 바꾸는 앱과 코디 자신: 비서가 스스로 허용 범위를 넓히지 못하게 한다. */
  private static final Pattern SYSTEM_PACKAGE = Pattern.compile(
      "(?i)settings|packageinstaller|permissioncontroller|com\\.android\\.vending|galaxyapps|samsungapps|securefolder|samsungpass"
          + "|authenticator|password|kr\\.co\\.feel2real");

  private final CodiMemberGate gate;
  private final CodiMemberPhoneRepository phones;
  private final PhoneTaskRunner runner;
  private final CodiMemberAi ai;
  private final Set<String> openUsers;
  private final LocalDate openFrom;

  /**
   * openUsers: 코디 손을 먼저 열어 줄 회원 id(쉼표, *는 감사회원 모두).
   * openFrom: 이 한국 날짜부터 감사회원 모두에게 연다(원장 지시 2026-12-23). 비우면 openUsers만 본다.
   */
  CodiMemberPhone(CodiMemberGate gate, CodiMemberPhoneRepository phones, PhoneTaskRunner runner, CodiMemberAi ai,
      @Value("${buildit.codi-app.member-phone-users:}") String openUsers,
      @Value("${buildit.codi-app.member-phone-from:}") String openFrom) {
    this.gate = gate;
    this.phones = phones;
    this.runner = runner;
    this.ai = ai;
    this.openUsers = java.util.Arrays.stream(openUsers.split(",")).map(String::strip).collect(Collectors.toUnmodifiableSet());
    this.openFrom = openFrom.isBlank() ? null : LocalDate.parse(openFrom.strip());
  }

  /** 코디 손을 켤 수 있는 회원인가(켰는지는 따로). */
  public boolean open(Object principal) {
    return open(principal, LocalDate.now(ZoneId.of("Asia/Seoul")));
  }

  boolean open(Object principal, LocalDate todayKst) {
    return principal instanceof AuthenticatedPrincipal p && gate.thanks(p)
        && (openFrom != null && !todayKst.isBefore(openFrom) || openUsers.contains("*") || openUsers.contains(String.valueOf(p.userId())) || gate.preview(p))
        && (gate.preview(p) || ai.open(java.time.Instant.now())); // 화면을 보는 일도 서버 AI를 쓴다
  }

  /** 지금 움직여도 되는 앱 {패키지: 이름}. 꺼져 있거나 열리지 않은 회원이면 빈 값. */
  public Map<String, String> allowed(AuthenticatedPrincipal principal) {
    if (!open(principal)) return Map.of();
    return phones.findById(principal.userId()).filter(row -> row.enabled).map(CodiMemberPhone::picked).orElse(Map.of());
  }

  static boolean refused(String packageName, String label) {
    return packageName == null || packageName.isBlank() || MONEY_PACKAGE.matcher(packageName).find()
        || SYSTEM_PACKAGE.matcher(packageName).find() || MONEY_LABEL.matcher(label == null ? "" : label).find();
  }

  private static Map<String, String> picked(CodiMemberPhoneSetting row) {
    Map<String, String> apps = JSON.readValue(row.apps, new TypeReference<LinkedHashMap<String, String>>() {});
    apps.entrySet().removeIf(app -> refused(app.getKey(), app.getValue()));
    return apps;
  }

  /** 화면용: 켜짐 여부, 고를 수 있는 앱(고른 것 표시). 휴대폰이 연결돼 있지 않으면 전에 고른 앱만 보인다. */
  Map<String, Object> view(long userId) {
    var row = phones.findById(userId);
    var mine = row.map(CodiMemberPhone::picked).orElse(Map.of());
    var installed = runner.installedApps(userId);
    var choices = new TreeMap<String, String>(mine);
    installed.forEach((pkg, label) -> {
      if (!refused(pkg, label)) choices.put(pkg, label);
    });
    var apps = choices.entrySet().stream().sorted(Map.Entry.comparingByValue())
        .map(app -> Map.of("packageName", app.getKey(), "label", app.getValue(), "picked", mine.containsKey(app.getKey()))).toList();
    return Map.of("open", true, "enabled", row.map(r -> r.enabled).orElse(false), "phoneReady", !installed.isEmpty(), "apps", apps);
  }

  void allow(long userId, Collection<String> packages) {
    if (packages == null || packages.isEmpty() || packages.size() > MAX_APPS)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "앱을 1개에서 " + MAX_APPS + "개까지 골라 주세요.");
    var before = stamp(userId);
    var known = new LinkedHashMap<>(phones.findById(userId).map(CodiMemberPhone::picked).orElse(Map.of()));
    known.putAll(runner.installedApps(userId));
    var apps = new LinkedHashMap<String, String>();
    for (var pkg : packages) {
      String label = pkg == null ? null : known.get(pkg);
      if (label == null || refused(pkg, label))
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "고를 수 없는 앱이 있어요. 화면을 새로 열어 다시 골라 주세요.");
      apps.put(pkg, label);
    }
    // 휴대폰에 앱 목록을 묻는 사이 회원이 「끄기」를 눌렀으면 끄기가 이긴다.
    if (!java.util.Objects.equals(before, stamp(userId)))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "그 사이 설정이 바뀌었어요. 다시 골라 주세요.");
    phones.save(new CodiMemberPhoneSetting(userId, true, JSON.writeValueAsString(apps), Instant.now()));
  }

  private Instant stamp(long userId) {
    return phones.findById(userId).map(row -> row.updatedAt).orElse(null);
  }

  /** 카페 감사회원인가. 회원의 코디 대화에는 앱 제한이 없는 휴대폰 도구를 주지 않는다. */
  public boolean member(AuthenticatedPrincipal principal) {
    return gate.allows(principal);
  }

  /** 끄기. 고른 앱은 남겨 다시 켤 때 보여 준다. */
  void off(long userId) {
    phones.findById(userId).ifPresent(row -> phones.save(new CodiMemberPhoneSetting(userId, false, row.apps, Instant.now())));
  }
}

/** 회원이 고른 앱과 켜짐 여부(V1259). 회원 한 명에 한 줄. */
@Entity
@Table(name = "codi_member_phones")
class CodiMemberPhoneSetting {
  @Id Long userId;
  boolean enabled;
  @Column(columnDefinition = "TEXT", nullable = false)
  String apps;
  Instant updatedAt;

  protected CodiMemberPhoneSetting() {}

  CodiMemberPhoneSetting(long userId, boolean enabled, String apps, Instant updatedAt) {
    this.userId = userId;
    this.enabled = enabled;
    this.apps = apps;
    this.updatedAt = updatedAt;
  }
}

interface CodiMemberPhoneRepository extends JpaRepository<CodiMemberPhoneSetting, Long> {}

/** 「내 폰 연결」 화면의 회원 칸. 언제나 로그인한 회원 본인 것만 다룬다. */
@RestController
@RequestMapping("/api/codi/phone/member")
class CodiMemberPhoneController {
  private final CodiMemberPhone phone;
  private final List<String> origins;

  CodiMemberPhoneController(CodiMemberPhone phone,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins) {
    this.phone = phone;
    this.origins = origins;
  }

  record Pick(List<String> packages) {}

  @GetMapping
  ResponseEntity<Map<String, Object>> view(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .body(phone.open(p) ? phone.view(p.userId()) : Map.of("open", false));
  }

  @PutMapping
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void allow(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestHeader(value = "Origin", defaultValue = "") String origin,
      @RequestBody Pick pick) {
    check(p, origin);
    phone.allow(p.userId(), pick.packages());
  }

  @DeleteMapping
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void off(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestHeader(value = "Origin", defaultValue = "") String origin) {
    check(p, origin);
    phone.off(p.userId());
  }

  private void check(AuthenticatedPrincipal p, String origin) {
    if (!origins.contains(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    if (!phone.open(p)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "아직 열리지 않은 기능이에요.");
  }
}
