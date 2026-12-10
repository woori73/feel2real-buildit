package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultApprovalService.ApprovalView;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultRules.FileIn;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService.Owner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.data.domain.Pageable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 승인 한 번 · 목적 제한 · 「아니요」 작업 끝 삭제. 모든 값은 가짜(fake-*)다. */
class CodiVaultApprovalServiceTest {
  static final Owner OWNER = new Owner(7L, 70L);
  static final Instant NOW = Instant.parse("2026-12-07T01:00:00Z"); // KST 10:00
  static final String CERT_PASS = "fake-cert-pass-7731";
  static final String COOKIE = "fake-cookie-7731";
  static final JsonMapper JSON = JsonMapper.builder().build();

  CodiVaultSettingRepository settings = mock(CodiVaultSettingRepository.class);
  CodiVaultItemRepository items = mock(CodiVaultItemRepository.class);
  CodiVaultEventRepository events = mock(CodiVaultEventRepository.class);
  CodiVaultDeviceRepository devices = mock(CodiVaultDeviceRepository.class);
  CodiVaultSiteRepository sites = mock(CodiVaultSiteRepository.class);
  CodiVaultApprovalRepository approvals = mock(CodiVaultApprovalRepository.class);
  Map<Long, CodiVaultSetting> settingStore = new HashMap<>();
  List<CodiVaultItem> itemStore = new ArrayList<>();
  List<CodiVaultEvent> eventStore = new ArrayList<>();
  List<CodiVaultDevice> deviceStore = new ArrayList<>();
  List<CodiVaultSite> siteStore = new ArrayList<>();
  List<CodiVaultApproval> approvalStore = new ArrayList<>();
  CodiVaultCipher cipher = new CodiVaultCipher(CodiVaultCipherTest.TEST_KEY);
  String token;
  String certId;

  /** 같은 저장소를 쓰는 서비스 묶음. 시계만 바꿔 다음 날·15분 뒤를 본다. */
  record At(CodiVaultService vault, CodiVaultMemoryService memory, CodiVaultApprovalService approvals) {}

  At at(Instant instant) {
    Clock clock = Clock.fixed(instant, ZoneId.of("Asia/Seoul"));
    CodiVaultService vault = new CodiVaultService(settings, items, events, devices, sites, approvals, cipher, org.mockito.Mockito.mock(CodiVaultSecurityNotices.class), clock);
    return new At(vault, new CodiVaultMemoryService(vault, items, sites, approvals, cipher, clock),
        new CodiVaultApprovalService(vault, items, approvals, clock));
  }

  @BeforeEach
  void setUp() {
    when(settings.findById(anyLong())).thenAnswer(a -> Optional.ofNullable(settingStore.get(a.<Long>getArgument(0))));
    when(settings.save(any())).thenAnswer(a -> {
      CodiVaultSetting s = a.getArgument(0);
      settingStore.put(s.getAcademyId(), s);
      return s;
    });
    when(items.save(any())).thenAnswer(a -> {
      CodiVaultItem i = a.getArgument(0);
      if (!itemStore.contains(i)) itemStore.add(i);
      return i;
    });
    doAnswer(a -> itemStore.remove(a.<CodiVaultItem>getArgument(0))).when(items).delete(any());
    when(items.findByAcademyIdOrderByCreatedAtDesc(anyLong()))
        .thenAnswer(a -> itemStore.stream().filter(i -> i.getAcademyId().equals(a.getArgument(0))).toList());
    when(items.findByIdAndAcademyId(anyString(), anyLong())).thenAnswer(a -> itemStore.stream()
        .filter(i -> i.getId().equals(a.getArgument(0)) && i.getAcademyId().equals(a.getArgument(1))).findFirst());
    when(items.findFirstByAcademyIdAndKindAndSite(anyLong(), any(), anyString())).thenAnswer(a -> itemStore.stream()
        .filter(i -> i.getAcademyId().equals(a.getArgument(0)) && i.getKind() == a.getArgument(1)
            && a.getArgument(2).equals(i.getSite())).findFirst());
    when(sites.save(any())).thenAnswer(a -> {
      CodiVaultSite s = a.getArgument(0);
      if (!siteStore.contains(s)) siteStore.add(s);
      return s;
    });
    when(sites.saveAndFlush(any())).thenAnswer(a -> {
      CodiVaultSite s = a.getArgument(0);
      if (!siteStore.contains(s)) siteStore.add(s);
      return s;
    });
    when(sites.findByAcademyIdAndSite(anyLong(), anyString())).thenAnswer(a -> siteStore.stream()
        .filter(s -> s.getAcademyId().equals(a.getArgument(0)) && s.getSite().equals(a.getArgument(1))).findFirst());
    when(sites.findByAcademyIdOrderBySiteAsc(anyLong()))
        .thenAnswer(a -> siteStore.stream().filter(s -> s.getAcademyId().equals(a.getArgument(0))).toList());
    when(sites.findByAcademyIdAndOfferState(anyLong(), anyString())).thenAnswer(a -> siteStore.stream()
        .filter(s -> s.getAcademyId().equals(a.getArgument(0)) && a.getArgument(1).equals(s.getOfferState())).toList());
    when(events.save(any())).thenAnswer(a -> {
      eventStore.add(a.getArgument(0));
      return a.getArgument(0);
    });
    when(events.findByAcademyIdOrderByCreatedAtDescIdDesc(anyLong(), any(Pageable.class))).thenAnswer(a -> List.copyOf(eventStore));
    when(devices.save(any())).thenAnswer(a -> {
      deviceStore.add(a.getArgument(0));
      return a.getArgument(0);
    });
    when(devices.findByTokenHashAndRevokedAtIsNull(anyString())).thenAnswer(a -> deviceStore.stream()
        .filter(d -> d.active() && d.getTokenHash().equals(a.getArgument(0))).findFirst());
    when(approvals.save(any())).thenAnswer(a -> {
      CodiVaultApproval x = a.getArgument(0);
      if (!approvalStore.contains(x)) approvalStore.add(x);
      return x;
    });
    when(approvals.findByIdAndAcademyId(anyString(), anyLong())).thenAnswer(a -> approvalStore.stream()
        .filter(x -> x.getId().equals(a.getArgument(0)) && x.getAcademyId().equals(a.getArgument(1))).findFirst());
    when(approvals.findByAcademyIdAndStatusOrderByCreatedAtAsc(anyLong(), anyString())).thenAnswer(a -> approvalStore.stream()
        .filter(x -> x.getAcademyId().equals(a.getArgument(0)) && x.getStatus().equals(a.getArgument(1))).toList());
    when(approvals.findTop30ByAcademyIdOrderByCreatedAtDesc(anyLong())).thenAnswer(a -> approvalStore.stream()
        .filter(x -> x.getAcademyId().equals(a.getArgument(0)))
        .sorted(Comparator.comparing(CodiVaultApproval::getCreatedAt).reversed()).toList());
    when(approvals.existsByAcademyIdAndSiteAndStatusAndAutoApprovedFalseAndDecidedAtGreaterThanEqual(anyLong(), anyString(),
        anyString(), any())).thenAnswer(a -> approvalStore.stream().anyMatch(x -> x.getAcademyId().equals(a.getArgument(0))
            && x.getSite().equals(a.getArgument(1)) && x.getStatus().equals(a.getArgument(2)) && !x.isAutoApproved()
            && !x.getDecidedAt().isBefore(a.getArgument(3))));
    when(approvals.existsByAcademyIdAndStatusAndAutoApprovedFalseAndDecidedAtGreaterThanEqual(anyLong(), anyString(), any()))
        .thenAnswer(a -> approvalStore.stream().anyMatch(x -> x.getAcademyId().equals(a.getArgument(0))
            && x.getStatus().equals(a.getArgument(1)) && !x.isAutoApproved() && !x.getDecidedAt().isBefore(a.getArgument(2))));
    when(approvals.findByStatusAndExpiresAtLessThanEqual(anyString(), any())).thenAnswer(a -> approvalStore.stream()
        .filter(x -> x.getStatus().equals(a.getArgument(0)) && !x.getExpiresAt().isAfter(a.getArgument(1))).toList());

    At now = at(NOW);
    now.vault().updateSwitches(OWNER, true, true, true);
    certId = now.vault().saveCertificate(OWNER, "홈택스", CERT_PASS, LocalDate.of(2027, 3, 31),
        List.of(new FileIn("signPri.key", new byte[] {9, 8, 7})), "hometax").id();
    token = now.vault().issueDevice(OWNER, "학원 데스크 PC").token();
  }

  static JsonNode state() {
    return JSON.readTree("{\"cookies\":[{\"name\":\"fake-session\",\"value\":\"" + COOKIE
        + "\",\"domain\":\".hometax.go.kr\",\"path\":\"/\",\"expires\":-1}],\"origins\":[]}");
  }

  @Test
  @DisplayName("① given 승인 없음 when 워커가 인증서 값을 꺼내면 then 409, 대기 중 승인으로도 409")
  void certificateWithoutApprovalIs409() {
    // given
    At now = at(NOW);
    ApprovalView pending = now.approvals().workerRequest(token, certId, null, "HOMETAX_FILL", "job-1");
    // when / then
    assertThatThrownBy(() -> now.vault().workerSecret(token, certId, "HOMETAX_FILL", "job-1", null))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT))
        .hasMessageContaining("승인");
    assertThatThrownBy(() -> now.vault().workerSecret(token, certId, "HOMETAX_FILL", "job-1", pending.id()))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    assertThat(eventStore).noneMatch(e -> e.getAction().equals("USE"));
  }

  @Test
  @DisplayName("② given 워커 승인 요청 when 원장이 [승인]하면 then 그날 첫 승인은 지문 확인 표시, 승인 id로 값을 받는다")
  void approvedReleasesValue() {
    // given
    At now = at(NOW);
    ApprovalView asked = now.approvals().workerRequest(token, certId, "HOMETAX", "hometax_fill", "job-1");
    assertThat(asked.status()).isEqualTo("PENDING");
    assertThat(asked.question()).isEqualTo("홈택스에 공동인증서로 들어갈까요?");
    assertThat(now.approvals().pending(OWNER)).singleElement().satisfies(v -> assertThat(v.needsBiometric()).isTrue());
    // when
    ApprovalView decided = now.approvals().decide(OWNER, asked.id(), "approve");
    Map<String, Object> out = now.vault().workerSecret(token, certId, "HOMETAX_FILL", "job-1", asked.id());
    // then
    assertThat(decided.status()).isEqualTo("APPROVED");
    assertThat(JSON.valueToTree(out.get("secret")).path("password").asString()).isEqualTo(CERT_PASS);
    assertThat(now.approvals().workerStatus(token, asked.id()).message()).isEqualTo("원장님이 승인했어요.");
    assertThat(eventStore).extracting(CodiVaultEvent::getAction).contains("APPROVE_ASK", "APPROVE", "USE");
  }

  @Test
  @DisplayName("③ given 오늘 홈택스 승인 when 같은 날 홈택스를 다시 요청하면 then 묻지 않고 자동 승인으로 남는다")
  void sameDaySameSiteAutoApproved() {
    // given
    At now = at(NOW);
    now.approvals().decide(OWNER, now.approvals().workerRequest(token, certId, null, "HOMETAX_VIEW", "job-1").id(), "APPROVE");
    At later = at(NOW.plus(Duration.ofHours(5)));
    // when
    ApprovalView second = later.approvals().workerRequest(token, certId, null, "HOMETAX_FILL", "job-2");
    // then
    assertThat(second.status()).isEqualTo("APPROVED");
    assertThat(second.autoApproved()).isTrue();
    assertThat(second.message()).isEqualTo("자동 승인(오늘 승인됨)");
    assertThat(later.approvals().pending(OWNER)).isEmpty();
    assertThat(later.vault().workerSecret(token, certId, "HOMETAX_FILL", "job-2", second.id())).containsKey("secret");
    assertThat(eventStore).anySatisfy(e -> {
      assertThat(e.getAction()).isEqualTo("APPROVE_AUTO");
      assertThat(e.getActor()).isEqualTo("DEVICE:학원 데스크 PC");
    });
    // 다른 site는 다시 묻되, 오늘 이미 한 번 승인했으니 지문 확인은 없다.
    ApprovalView card = later.approvals().workerRequest(token, null, "CARD_SHINHAN", "CARD_SALES_VIEW", "job-3");
    assertThat(card.status()).isEqualTo("PENDING");
    assertThat(later.approvals().pending(OWNER)).singleElement().satisfies(v -> assertThat(v.needsBiometric()).isFalse());
  }

  @Test
  @DisplayName("④ given 어제 승인 when 다음 날 요청·어제 승인 id로 꺼내면 then 다시 PENDING, 어제 id는 409")
  void nextDayNeedsApprovalAgain() {
    // given
    At today = at(NOW);
    ApprovalView yesterday = today.approvals().workerRequest(token, certId, null, "HOMETAX_FILL", "job-1");
    today.approvals().decide(OWNER, yesterday.id(), "APPROVE");
    At tomorrow = at(NOW.plus(Duration.ofDays(1)));
    // when
    ApprovalView again = tomorrow.approvals().workerRequest(token, certId, null, "HOMETAX_FILL", "job-2");
    // then
    assertThat(again.status()).isEqualTo("PENDING");
    assertThat(tomorrow.approvals().pending(OWNER)).singleElement().satisfies(v -> assertThat(v.needsBiometric()).isTrue());
    assertThatThrownBy(() -> tomorrow.vault().workerSecret(token, certId, "HOMETAX_FILL", "job-2", yesterday.id()))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
  }

  @Test
  @DisplayName("⑤ given 대기 중 승인 when 15분이 지나면 then EXPIRED, 작업은 「승인을 기다려요」로 멈추고 [승인]은 409")
  void pendingExpiresAfter15Minutes() {
    // given
    ApprovalView asked = at(NOW).approvals().workerRequest(token, certId, null, "HOMETAX_FILL", "job-1");
    At later = at(NOW.plus(Duration.ofMinutes(15)));
    // when
    int expired = later.approvals().expireStale();
    ApprovalView status = later.approvals().workerStatus(token, asked.id());
    // then
    assertThat(expired).isEqualTo(1);
    assertThat(status.status()).isEqualTo("EXPIRED");
    assertThat(status.message()).startsWith("승인을 기다려요");
    assertThat(later.approvals().pending(OWNER)).isEmpty();
    assertThatThrownBy(() -> later.approvals().decide(OWNER, asked.id(), "APPROVE"))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    assertThat(eventStore).filteredOn(e -> e.getAction().equals("APPROVE_EXPIRE")).hasSize(1);
    // 14분 59초에는 아직 기다린다.
    ApprovalView fresh = at(NOW).approvals().workerRequest(token, certId, null, "HOMETAX_FILL", "job-2");
    assertThat(at(NOW.plusSeconds(899)).approvals().workerStatus(token, fresh.id()).status()).isEqualTo("PENDING");
  }

  @Test
  @DisplayName("⑥ given 카드사·홈택스 when 결제·이체·제출 목적으로 부르면 then 400(IllegalArgumentException), 값은 나가지 않는다")
  void forbiddenPurposesRejected() {
    // given
    At now = at(NOW);
    String cardLogin = now.vault().savePassword(OWNER, "신한카드", "fake-user", "fake-pass-7731", "card_shinhan").id();
    now.memory().workerSaveSession(token, "www.shinhancard.com", "신한카드", state(), null);
    // when / then
    for (String bad : List.of("CARD_PAYMENT", "CARD_TRANSFER", "CARD_LIMIT_CHANGE", "CARD_CANCEL")) {
      assertThatThrownBy(() -> now.approvals().workerRequest(token, cardLogin, null, bad, "job-1"))
          .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("원장님이 직접");
      assertThatThrownBy(() -> now.vault().workerSecret(token, cardLogin, bad, "job-1", null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> now.memory().workerOpenSession(token, "www.shinhancard.com", bad, "job-1"))
          .isInstanceOf(IllegalArgumentException.class);
    }
    assertThatThrownBy(() -> now.approvals().workerRequest(token, certId, null, "HOMETAX_SUBMIT", "job-1"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> now.approvals().workerRequest(token, null, "CARDSALES", "CARD_PAYMENT", "job-1"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(now.approvals().workerRequest(token, cardLogin, null, "card_sales_view", "job-1").status()).isEqualTo("PENDING");
    assertThat(eventStore).noneMatch(e -> e.getAction().equals("USE"));
  }

  @Test
  @DisplayName("⑦ given 작업 중 저장된 로그인 when 「아니요」 then 그 작업 동안은 쓰고, 작업 끝에 SESSION을 지운다")
  void offerNoDropsAtJobEnd() {
    // given
    At now = at(NOW);
    now.memory().workerSaveSession(token, "hometax.go.kr", "홈택스", state(), "job-7");
    now.memory().takeOffers(OWNER);
    // when
    CodiVaultMemoryService.SiteView answered = now.memory().answerOffer(OWNER, "hometax.go.kr", "NO");
    // then: 작업 중에는 남아 있고 그 작업만 꺼낼 수 있다
    assertThat(answered.keepLogin()).isFalse();
    assertThat(answered.dropAfterJob()).isTrue();
    assertThat(itemStore).anyMatch(i -> i.getKind() == CodiVaultKind.SESSION);
    String ok = approveSite(now, "HOMETAX", "HOMETAX_VIEW");
    assertThat(now.memory().workerOpenSession(token, "hometax.go.kr", "HOMETAX_VIEW", "job-7", ok)).containsKey("state");
    assertThatThrownBy(() -> now.memory().workerOpenSession(token, "hometax.go.kr", "HOMETAX_VIEW", "job-8", ok))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("꺼 두었습니다");
    assertThat(now.memory().workerSaveSession(token, "hometax.go.kr", "홈택스", state(), "job-7").get("saved")).isEqualTo(false);
    // 작업 끝
    Map<String, Object> finished = now.memory().workerFinishJob(token, "job-7");
    assertThat(finished.get("droppedSites")).isEqualTo(List.of("hometax.go.kr"));
    assertThat(itemStore).noneMatch(i -> i.getKind() == CodiVaultKind.SESSION);
    assertThat(eventStore).extracting(CodiVaultEvent::getAction).contains("OFFER_NO", "JOB_DROP");
    assertThat(now.memory().takeOffers(OWNER)).isEmpty();
  }

  @Test
  @DisplayName("⑦-2 given 「아니요」 뒤 작업 끝 신호가 오지 않음 when 12시간 뒤 정리하면 then SESSION을 지운다")
  void offerNoDroppedByPurgeWithoutFinish() {
    // given
    At now = at(NOW);
    now.memory().workerSaveSession(token, "hometax.go.kr", "홈택스", state(), "job-7");
    now.memory().answerOffer(OWNER, "hometax.go.kr", "NO");
    At later = at(NOW.plus(Duration.ofHours(CodiVaultMemoryService.DROP_AFTER_HOURS)));
    when(sites.findByDropJobIdIsNotNullAndAnsweredAtLessThanEqual(any())).thenAnswer(a -> siteStore.stream()
        .filter(s -> s.getDropJobId() != null).toList());
    // when
    int purged = later.memory().purgeExpiredSessions();
    // then
    assertThat(purged).isEqualTo(1);
    assertThat(itemStore).noneMatch(i -> i.getKind() == CodiVaultKind.SESSION);
    assertThat(siteStore).allSatisfy(s -> assertThat(s.getDropJobId()).isNull());
  }

  @Test
  @DisplayName("⑧ given 가짜 인증서 비밀번호·쿠키 when 승인·꺼내기·로그인 저장/열기·거절 전체를 돌리면 then 로그·기록·오류에 0건")
  void secretsNeverLogged() {
    // given
    Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
    Level before = root.getLevel();
    ListAppender<ILoggingEvent> captured = new ListAppender<>();
    captured.start();
    root.addAppender(captured);
    root.setLevel(Level.TRACE);
    List<String> texts = new ArrayList<>();
    try {
      // when
      At now = at(NOW);
      try {
        now.vault().workerSecret(token, certId, "HOMETAX_FILL", "job-1", null);
      } catch (RuntimeException e) {
        texts.add(e.getMessage());
      }
      ApprovalView a = now.approvals().workerRequest(token, certId, null, "HOMETAX_FILL", "job-1");
      now.approvals().pending(OWNER).forEach(v -> texts.add(v.toString()));
      texts.add(now.approvals().decide(OWNER, a.id(), "APPROVE").toString());
      now.vault().workerSecret(token, certId, "HOMETAX_FILL", "job-1", a.id());
      now.memory().workerSaveSession(token, "hometax.go.kr", "홈택스", state(), "job-1");
      try {
        now.memory().workerOpenSession(token, "hometax.go.kr", "HOMETAX_FILL", "job-1", null);
      } catch (RuntimeException e) {
        texts.add(e.getMessage());
      }
      now.memory().workerOpenSession(token, "hometax.go.kr", "HOMETAX_FILL", "job-1", a.id());
      now.memory().takeOffers(OWNER).forEach(o -> texts.add(o.toString()));
      now.memory().answerOffer(OWNER, "hometax.go.kr", "NO");
      now.memory().workerFinishJob(token, "job-1");
      texts.add(now.vault().overview(OWNER).toString());
      texts.add(now.memory().memory(OWNER).toString());
      texts.add(String.join("|", now.vault().codiFacts(OWNER.academyId())));
      now.approvals().history(OWNER).forEach(v -> texts.add(v.toString()));
      now.vault().events(OWNER).forEach(e -> texts.add(e.toString()));
    } finally {
      root.detachAppender(captured);
      root.setLevel(before);
    }
    // then
    for (ILoggingEvent e : captured.list) {
      texts.add(e.getFormattedMessage());
      for (IThrowableProxy t = e.getThrowableProxy(); t != null; t = t.getCause()) texts.add(t.getMessage());
    }
    for (CodiVaultEvent e : eventStore) {
      texts.add(e.getLabel() + "|" + e.getPurpose() + "|" + e.getJobId() + "|" + e.getActor());
    }
    for (CodiVaultApproval x : approvalStore) texts.add(x.getQuestion() + "|" + x.getRequestedBy() + "|" + x.getDecidedBy());
    for (CodiVaultItem i : itemStore) texts.add(i.getLabel() + "|" + i.getHint() + "|" + i.getCipherText());
    assertThat(texts).isNotEmpty().noneMatch(t -> t != null && (t.contains(CERT_PASS) || t.contains(COOKIE)));
    assertThat(itemStore).noneMatch(i -> i.getKind() == CodiVaultKind.SESSION);
  }

  /** 워커가 사이트 승인을 요청하고(오늘 첫 번째면) 원장이 [승인]한다. 승인 id를 돌려준다. */
  String approveSite(At at, String site, String purpose) {
    ApprovalView v = at.approvals().workerRequest(token, null, site, purpose, "job-s");
    if (v.status().equals("PENDING")) v = at.approvals().decide(OWNER, v.id(), "APPROVE");
    return v.id();
  }

  void savedHometaxSession(At at) {
    at.memory().workerSaveSession(token, "www.hometax.go.kr", "홈택스", state(), null);
  }

  static void assertConflictNeedsApproval(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT))
        .hasMessageContaining("원장님 승인이 필요해요").hasMessageNotContaining(COOKIE);
  }

  // ───── 로그인 유지 열기에도 같은 [승인] (원장 결정 12-08) ─────

  @Test
  @DisplayName("로그인 유지 ① given 저장된 홈택스 로그인 when 승인 없이 열면 then 409 「원장님 승인이 필요해요」, USE 기록 없음")
  void sessionOpenWithoutApprovalIs409() {
    // given
    At now = at(NOW);
    savedHometaxSession(now);
    // when / then
    assertConflictNeedsApproval(() -> now.memory().workerOpenSession(token, "www.hometax.go.kr", "HOMETAX_VIEW", "job-1", null));
    assertConflictNeedsApproval(() -> now.memory().workerOpenSession(token, "www.hometax.go.kr", "HOMETAX_VIEW", "job-1", "no-such-id"));
    assertThat(eventStore).noneMatch(e -> e.getAction().equals("USE"));
  }

  @Test
  @DisplayName("로그인 유지 ② given 카드사 승인만 있음 when 홈택스 로그인을 그 승인으로 열면 then 409")
  void sessionOpenWithOtherSiteApprovalIs409() {
    // given
    At now = at(NOW);
    savedHometaxSession(now);
    String cardApproval = approveSite(now, "CARD_SHINHAN", "CARD_SALES_VIEW");
    // when / then
    assertConflictNeedsApproval(() -> now.memory().workerOpenSession(token, "www.hometax.go.kr", "HOMETAX_VIEW", "job-1", cardApproval));
    // 같은 사이트라도 목적이 다르면 409
    String viewApproval = approveSite(now, "HOMETAX", "HOMETAX_VIEW");
    assertConflictNeedsApproval(() -> now.memory().workerOpenSession(token, "www.hometax.go.kr", "HOMETAX_FILL", "job-1", viewApproval));
  }

  @Test
  @DisplayName("로그인 유지 ③ given 어제 받은 홈택스 승인 when 오늘 그 승인으로 열면 then 409")
  void sessionOpenWithYesterdayApprovalIs409() {
    // given
    At yesterday = at(NOW);
    savedHometaxSession(yesterday);
    String old = approveSite(yesterday, "HOMETAX", "HOMETAX_VIEW");
    At today = at(NOW.plus(Duration.ofDays(1)));
    // when / then
    assertConflictNeedsApproval(() -> today.memory().workerOpenSession(token, "www.hometax.go.kr", "HOMETAX_VIEW", "job-2", old));
  }

  @Test
  @DisplayName("로그인 유지 ④ given 오늘 원장이 홈택스를 승인 when 그 승인으로 열면 then 로그인 상태를 돌려주고 USE를 남긴다")
  void sessionOpenWithTodayApproval() {
    // given
    At now = at(NOW);
    savedHometaxSession(now);
    String approved = approveSite(now, "HOMETAX", "HOMETAX_VIEW");
    // when
    Map<String, Object> out = now.memory().workerOpenSession(token, "www.hometax.go.kr", "hometax_view", "job-1", approved);
    // then
    assertThat(((JsonNode) out.get("state")).path("cookies").get(0).path("value").asString()).isEqualTo(COOKIE);
    assertThat(eventStore).anySatisfy(e -> {
      assertThat(e.getAction()).isEqualTo("USE");
      assertThat(e.getPurpose()).isEqualTo("HOMETAX_VIEW");
    });
  }

  @Test
  @DisplayName("로그인 유지 ⑤ given 오늘 홈택스 승인 when 같은 날 두 번째 작업이 승인을 요청하면 then 자동 승인으로 바로 열린다")
  void sessionOpenSecondRequestSameDayAutoApproved() {
    // given
    At morning = at(NOW);
    savedHometaxSession(morning);
    approveSite(morning, "HOMETAX", "HOMETAX_VIEW");
    At afternoon = at(NOW.plus(Duration.ofHours(4)));
    // when
    ApprovalView second = afternoon.approvals().workerRequest(token, null, "HOMETAX", "HOMETAX_VIEW", "job-2");
    // then
    assertThat(second.status()).isEqualTo("APPROVED");
    assertThat(second.autoApproved()).isTrue();
    assertThat(afternoon.approvals().pending(OWNER)).isEmpty();
    assertThat(afternoon.memory().workerOpenSession(token, "www.hometax.go.kr", "HOMETAX_VIEW", "job-2", second.id()))
        .containsKey("state");
    assertThat(approvalStore).filteredOn(a -> !a.isAutoApproved()).hasSize(1);
  }

  // ───── 금고 후속 (#1547 리뷰) ─────

  @Test
  @DisplayName("d) given 승인 없음 when 저장 안 된·꺼진·만료된 홈택스 로그인을 열면 then 모두 같은 409이고 저장 여부·만료를 알리지 않으며 지우지도 않는다")
  void approvalCheckedBeforeSessionLookup() {
    // given: 홈택스 로그인 없음
    At now = at(NOW);
    // when / then: 404가 아니라 409
    assertConflictNeedsApproval(() -> now.memory().workerOpenSession(token, "www.hometax.go.kr", "HOMETAX_VIEW", "job-1", null));
    // given: 저장 뒤 로그인 유지를 끔
    savedHometaxSession(now);
    now.memory().setKeepLogin(OWNER, "www.hometax.go.kr", false);
    assertConflictNeedsApproval(() -> now.memory().workerOpenSession(token, "www.hometax.go.kr", "HOMETAX_VIEW", "job-1", null));
    // given: 다시 켜고 저장한 뒤 91일이 지나 만료
    now.memory().setKeepLogin(OWNER, "www.hometax.go.kr", true);
    savedHometaxSession(now);
    At later = at(NOW.plus(Duration.ofDays(91)));
    assertConflictNeedsApproval(() -> later.memory().workerOpenSession(token, "www.hometax.go.kr", "HOMETAX_VIEW", "job-2", null));
    // then: 승인 없이 들어온 요청은 만료 줄을 지우지도 EXPIRE를 남기지도 않는다
    assertThat(itemStore).filteredOn(i -> i.getKind() == CodiVaultKind.SESSION).hasSize(1);
    assertThat(eventStore).noneMatch(e -> e.getAction().equals("EXPIRE") || e.getAction().equals("USE"));
  }

  @Test
  @DisplayName("e) given 다른 학원이 오늘 받은 홈택스 승인 when 그 approvalId로 로그인·값 꺼내기를 하면 then 409, USE 기록 없음")
  void otherAcademyApprovalIdIs409() {
    // given
    Owner other = new Owner(8L, 80L);
    At now = at(NOW);
    now.vault().updateSwitches(other, true, true, true);
    String otherToken = now.vault().issueDevice(other, "다른 학원 PC").token();
    ApprovalView asked = now.approvals().workerRequest(otherToken, null, "HOMETAX", "HOMETAX_VIEW", "job-x");
    String otherApproval = now.approvals().decide(other, asked.id(), "APPROVE").id();
    savedHometaxSession(now);
    // when / then
    assertConflictNeedsApproval(() -> now.memory().workerOpenSession(token, "www.hometax.go.kr", "HOMETAX_VIEW", "job-1", otherApproval));
    assertThatThrownBy(() -> now.vault().workerSecret(token, certId, "HOMETAX_VIEW", "job-1", otherApproval))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT))
        .hasMessageNotContaining(CERT_PASS);
    assertThat(eventStore).noneMatch(e -> e.getAction().equals("USE"));
  }

  @Test
  @DisplayName("given 사이트 코드·호스트 when 묶으면 then 홈택스·카드매출·카드사·기타로 나누고 모르는 코드는 거부한다")
  void siteCodes() {
    // given / when / then
    assertThat(CodiVaultSiteCode.parse(null)).isEqualTo("ETC");
    assertThat(CodiVaultSiteCode.parse(" card_kb ")).isEqualTo("CARD_KB");
    assertThatThrownBy(() -> CodiVaultSiteCode.parse("BANK")).isInstanceOf(IllegalArgumentException.class);
    assertThat(CodiVaultSiteCode.fromHost("www.hometax.go.kr")).isEqualTo("HOMETAX");
    assertThat(CodiVaultSiteCode.fromHost("www.cardsales.or.kr")).isEqualTo("CARDSALES");
    assertThat(CodiVaultSiteCode.fromHost("hometax.go.kr.example.com")).isEqualTo("ETC");
    assertThat(CodiVaultSiteCode.label("CARD_ZZ")).isEqualTo("카드사(ZZ)");
    assertThat(CodiVaultSiteCode.purpose("ETC", "order_fill")).isEqualTo("ORDER_FILL");
    assertThat(CodiVaultApprovalService.question("CARDSALES", null)).isEqualTo("여신금융협회 카드매출에 들어갈까요?");
    assertThat(LocalDateTime.ofInstant(NOW, ZoneId.of("Asia/Seoul")).getHour()).isEqualTo(10);
  }
}
