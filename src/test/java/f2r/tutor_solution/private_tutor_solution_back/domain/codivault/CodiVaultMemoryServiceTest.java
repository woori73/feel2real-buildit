package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService.Owner;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 모든 값은 가짜(fake-*, 010-0000-1234 등)다. */
class CodiVaultMemoryServiceTest {
  static final Owner OWNER = new Owner(7L, 70L);
  static final Owner OTHER = new Owner(8L, 80L);
  static final JsonMapper JSON = JsonMapper.builder().build();
  static final Instant NOW = Instant.parse("2026-12-07T01:00:00Z");

  CodiVaultSettingRepository settings = mock(CodiVaultSettingRepository.class);
  CodiVaultItemRepository items = mock(CodiVaultItemRepository.class);
  CodiVaultEventRepository events = mock(CodiVaultEventRepository.class);
  CodiVaultDeviceRepository devices = mock(CodiVaultDeviceRepository.class);
  CodiVaultSiteRepository sites = mock(CodiVaultSiteRepository.class);
  CodiVaultApprovalRepository approvals = mock(CodiVaultApprovalRepository.class);
  List<CodiVaultItem> itemStore = new ArrayList<>();
  List<CodiVaultSite> siteStore = new ArrayList<>();
  List<CodiVaultDevice> deviceStore = new ArrayList<>();
  List<CodiVaultEvent> eventStore = new ArrayList<>();
  CodiVaultCipher cipher = new CodiVaultCipher(CodiVaultCipherTest.TEST_KEY);
  CodiVaultService vault;
  CodiVaultMemoryService memory;
  String token;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Seoul"));
    vault = new CodiVaultService(settings, items, events, devices, sites, approvals, cipher, org.mockito.Mockito.mock(CodiVaultSecurityNotices.class), clock);
    memory = new CodiVaultMemoryService(vault, items, sites, approvals, cipher, clock);
    when(settings.findById(anyLong())).thenReturn(Optional.empty());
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
    when(items.findByAcademyIdAndKindOrderByCreatedAtAsc(anyLong(), any())).thenAnswer(a -> itemStore.stream()
        .filter(i -> i.getAcademyId().equals(a.getArgument(0)) && i.getKind() == a.getArgument(1)).toList());
    when(items.findByAcademyIdAndKindAndField(anyLong(), any(), anyString())).thenAnswer(a -> itemStore.stream()
        .filter(i -> i.getAcademyId().equals(a.getArgument(0)) && i.getKind() == a.getArgument(1)
            && a.getArgument(2).equals(i.getField())).toList());
    when(items.findFirstByAcademyIdAndKindAndSite(anyLong(), any(), anyString())).thenAnswer(a -> itemStore.stream()
        .filter(i -> i.getAcademyId().equals(a.getArgument(0)) && i.getKind() == a.getArgument(1)
            && a.getArgument(2).equals(i.getSite())).findFirst());
    when(items.findByKindAndExpiresAtLessThanEqual(any(), any())).thenAnswer(a -> itemStore.stream()
        .filter(i -> i.getKind() == a.getArgument(0) && i.getExpiresAt() != null
            && !i.getExpiresAt().isAfter(a.getArgument(1))).toList());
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
    when(devices.save(any())).thenAnswer(a -> {
      deviceStore.add(a.getArgument(0));
      return a.getArgument(0);
    });
    when(devices.findByTokenHashAndRevokedAtIsNull(anyString())).thenAnswer(a -> deviceStore.stream()
        .filter(d -> d.active() && d.getTokenHash().equals(a.getArgument(0))).findFirst());
    token = vault.issueDevice(OWNER, "학원 데스크 PC").token();
  }

  static JsonNode state(long... cookieExpires) {
    StringBuilder b = new StringBuilder("{\"cookies\":[");
    for (int i = 0; i < cookieExpires.length; i++) {
      if (i > 0) b.append(',');
      b.append("{\"name\":\"fake-").append(i).append("\",\"value\":\"fake-cookie\",\"domain\":\".example.go.kr\",\"path\":\"/\",\"expires\":")
          .append(cookieExpires[i]).append('}');
    }
    return JSON.readTree(b.append("],\"origins\":[]}").toString());
  }

  // ───── 내 정보 ─────

  @Test
  @DisplayName("given 빈 내 정보 when 휴대폰을 저장하면 then 화면에는 끝자리만, DB에는 암호문만 남는다")
  void profileSavedMasked() {
    // given: 저장된 내 정보 없음
    // when
    CodiVaultMemoryService.ProfileValue v = memory.saveProfile(OWNER, "OWNER_PHONE", "010-0000-1234", null, null);
    // then
    assertThat(v.hint()).isEqualTo("끝자리 1234");
    CodiVaultItem stored = itemStore.get(0);
    assertThat(stored.getKind()).isEqualTo(CodiVaultKind.PROFILE);
    assertThat(stored.getCipherText()).doesNotContain("01000001234");
    assertThat(memory.memory(OWNER).profile()).filteredOn(f -> f.field().equals("OWNER_PHONE"))
        .singleElement().satisfies(f -> assertThat(f.values()).singleElement()
            .satisfies(p -> assertThat(p.toString()).doesNotContain("01000001234")));
  }

  @Test
  @DisplayName("given 저장된 휴대폰 when 다른 번호로 다시 저장하면 then 같은 항목을 덮어쓰고 UPDATE를 남긴다")
  void profileOverwrites() {
    // given
    memory.saveProfile(OWNER, "OWNER_PHONE", "010-0000-1234", null, null);
    String id = itemStore.get(0).getId();
    // when
    memory.saveProfile(OWNER, "owner_phone", "010 1111 5678", null, null);
    // then
    assertThat(itemStore).singleElement().satisfies(i -> {
      assertThat(i.getId()).isEqualTo(id);
      assertThat(i.getHint()).isEqualTo("끝자리 5678");
    });
    assertThat(eventStore).extracting(CodiVaultEvent::getAction).contains("SAVE", "UPDATE");
    Map<String, Object> out = memory.workerProfile(token, "ORDER_FILL", null);
    assertThat(((Map<?, ?>) out.get("fields")).get("OWNER_PHONE")).isEqualTo("01011115678");
  }

  @Test
  @DisplayName("given 배송지 when 여러 개 더하고 하나를 고치면 then 고친 것만 바뀌고 6번째는 막는다")
  void shippingMultiple() {
    // given
    CodiVaultMemoryService.ProfileValue first = memory.saveProfile(OWNER, "SHIPPING_ADDRESS", "서울 강남구 가짜로 1", null, "학원");
    memory.saveProfile(OWNER, "SHIPPING_ADDRESS", "서울 서초구 가짜로 2", null, null);
    // when
    memory.saveProfile(OWNER, "SHIPPING_ADDRESS", "경기 성남시 가짜로 3", first.itemId(), null);
    // then
    assertThat(itemStore).hasSize(2);
    assertThat(itemStore.get(0).getLabel()).isEqualTo("학원");
    assertThat(itemStore.get(0).getHint()).startsWith("경기 …");
    assertThat(itemStore.get(1).getLabel()).isEqualTo("배송지 2");
    for (int i = 3; i <= 5; i++) memory.saveProfile(OWNER, "SHIPPING_ADDRESS", "부산 가짜로 " + i, null, null);
    assertThatThrownBy(() -> memory.saveProfile(OWNER, "SHIPPING_ADDRESS", "부산 가짜로 6", null, null))
        .hasMessageContaining("5개까지");
  }

  @Test
  @DisplayName("given 내 정보 칸 when 주민등록번호·틀린 형식을 넣으면 then 값을 메시지에 넣지 않고 거부한다")
  void profileRejects() {
    // given / when / then
    assertThatThrownBy(() -> memory.saveProfile(OWNER, "ORDER_MEMO", "900101-1234567 로 주문", null, null))
        .hasMessage("주민등록번호는 코디 금고에 저장하지 않습니다.");
    assertThatThrownBy(() -> memory.saveProfile(OWNER, "BUSINESS_NUMBER", "12345", null, null))
        .hasMessage("사업자번호는 숫자 10자리입니다.");
    assertThatThrownBy(() -> memory.saveProfile(OWNER, "EMAIL", "not-mail", null, null))
        .hasMessageNotContaining("not-mail");
    assertThatThrownBy(() -> memory.saveProfile(OWNER, "PASSWORD", "x", null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(itemStore).isEmpty();
  }

  @Test
  @DisplayName("given 다른 학원 배송지 id when 덮어쓰려 하면 then 찾을 수 없다")
  void profileIsolated() {
    // given
    String otherId = memory.saveProfile(OTHER, "SHIPPING_ADDRESS", "대구 가짜로 1", null, null).itemId();
    // when / then
    assertThatThrownBy(() -> memory.saveProfile(OWNER, "SHIPPING_ADDRESS", "서울 가짜로 1", otherId, null))
        .isInstanceOf(ResponseStatusException.class);
  }

  @Test
  @DisplayName("given 내 정보 when 코디 사실·금고 목록을 만들면 then 칸 이름만 있고 값은 없다")
  void factsHaveNoValues() {
    // given
    memory.saveProfile(OWNER, "OWNER_NAME", "김가짜", null, null);
    memory.saveProfile(OWNER, "BUSINESS_NUMBER", "123-45-67890", null, null);
    // when
    List<String> facts = vault.codiFacts(OWNER.academyId());
    // then
    assertThat(facts).anySatisfy(f -> assertThat(f).contains("내 정보 저장됨").contains("원장 이름").contains("사업자번호"));
    assertThat(String.join("|", facts)).doesNotContain("김가짜").doesNotContain("67890");
    assertThat(vault.overview(OWNER).items()).isEmpty();
  }

  // ───── 로그인 유지 ─────

  @Test
  @DisplayName("given 쿠키 만료가 30일 뒤 when 워커가 저장하면 then 만료는 30일 뒤, 제안 카드는 한 번만 나온다")
  void sessionSavedAndOfferedOnce() {
    // given
    long in30days = NOW.plusSeconds(30L * 86400).getEpochSecond();
    // when
    Map<String, Object> saved = memory.workerSaveSession(token, "https://www.hometax.go.kr/websquare", "홈택스",
        state(-1, in30days));
    // then
    assertThat(saved.get("saved")).isEqualTo(true);
    assertThat(saved.get("site")).isEqualTo("www.hometax.go.kr");
    assertThat((LocalDateTime) saved.get("expiresAt")).isEqualTo(LocalDateTime.of(2027, 1, 6, 10, 0));
    assertThat(itemStore).singleElement().satisfies(i -> assertThat(i.getCipherText()).doesNotContain("fake-cookie"));
    assertThat(memory.takeOffers(OWNER)).singleElement()
        .satisfies(o -> assertThat(o.question()).isEqualTo("다음부터 코디가 홈택스에 로그인할까요?"));
    assertThat(memory.takeOffers(OWNER)).isEmpty();
    memory.workerSaveSession(token, "www.hometax.go.kr", "홈택스", state(in30days));
    assertThat(memory.takeOffers(OWNER)).isEmpty();
  }

  @Test
  @DisplayName("given 쿠키 만료가 1년 뒤이거나 세션 쿠키뿐 when 저장하면 then 90일로 자른다")
  void sessionCappedAt90Days() {
    // given
    long nextYear = NOW.plusSeconds(365L * 86400).getEpochSecond();
    LocalDateTime cap = LocalDateTime.of(2026, 12, 7, 10, 0).plusDays(90);
    // when / then
    assertThat(memory.workerSaveSession(token, "a.example.com", null, state(nextYear)).get("expiresAt")).isEqualTo(cap);
    assertThat(memory.workerSaveSession(token, "b.example.com", null, state(-1)).get("expiresAt")).isEqualTo(cap);
    assertThatThrownBy(() -> memory.workerSaveSession(token, "c.example.com", null, state(NOW.getEpochSecond() - 60)))
        .hasMessageContaining("이미 만료");
  }

  /** 오늘 원장이 [승인]한 홈택스 HOMETAX_FILL 승인 id(학원 7). 승인 흐름 자체는 CodiVaultApprovalServiceTest. */
  String todayHometaxFillApproval() {
    LocalDateTime decided = LocalDateTime.of(2026, 12, 7, 9, 0);
    CodiVaultApproval approval = new CodiVaultApproval(7L, null, "HOMETAX", "HOMETAX_FILL", "job-1", "q", "DEVICE:x", decided);
    approval.decide(CodiVaultApproval.APPROVED, "USER:70", decided);
    when(approvals.findByIdAndAcademyId(approval.getId(), 7L)).thenReturn(Optional.of(approval));
    return approval.getId();
  }

  @Test
  @DisplayName("given 저장된 로그인 when 워커가 꺼내면 then storageState를 돌려주고 USE를 남긴다")
  void sessionOpened() {
    // given
    memory.workerSaveSession(token, "hometax.go.kr", "홈택스", state(-1));
    // 홈택스는 원장 승인 뒤에만 연다 — 승인 흐름은 CodiVaultApprovalServiceTest.
    LocalDateTime decided = LocalDateTime.of(2026, 12, 7, 9, 0);
    CodiVaultApproval approval = new CodiVaultApproval(7L, null, "HOMETAX", "HOMETAX_FILL", "job-1", "q", "DEVICE:x", decided);
    approval.decide(CodiVaultApproval.APPROVED, "USER:70", decided);
    when(approvals.findByIdAndAcademyId(approval.getId(), 7L)).thenReturn(Optional.of(approval));
    // when
    Map<String, Object> out = memory.workerOpenSession(token, "hometax.go.kr", "hometax_fill", "job-1", approval.getId());
    // then
    assertThat(((JsonNode) out.get("state")).path("cookies").get(0).path("value").asString()).isEqualTo("fake-cookie");
    assertThat(eventStore).anySatisfy(e -> {
      assertThat(e.getAction()).isEqualTo("USE");
      assertThat(e.getPurpose()).isEqualTo("HOMETAX_FILL");
      assertThat(e.getJobId()).isEqualTo("job-1");
    });
  }

  @Test
  @DisplayName("given 제안 카드 when 아니요를 누르면 then 저장된 로그인을 지우고 다음 저장도 하지 않는다")
  void offerNoDeletes() {
    // given
    memory.workerSaveSession(token, "hometax.go.kr", "홈택스", state(-1));
    memory.takeOffers(OWNER);
    // when
    CodiVaultMemoryService.SiteView v = memory.answerOffer(OWNER, "hometax.go.kr", "no");
    // then
    assertThat(v.keepLogin()).isFalse();
    assertThat(v.saved()).isFalse();
    assertThat(itemStore).isEmpty();
    assertThat(memory.workerSaveSession(token, "hometax.go.kr", "홈택스", state(-1)).get("saved")).isEqualTo(false);
    // 승인이 있어도(승인 확인이 먼저) 꺼 둔 사이트는 열지 않는다.
    String approved = todayHometaxFillApproval();
    assertThatThrownBy(() -> memory.workerOpenSession(token, "hometax.go.kr", "HOMETAX_FILL", null, approved))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("꺼 두었습니다");
  }

  @Test
  @DisplayName("given 로그인 유지 중 when 원장이 끄고 다시 켜면 then 끌 때 지우고, 켠 뒤엔 다시 저장된다")
  void keepLoginToggle() {
    // given
    memory.workerSaveSession(token, "hometax.go.kr", "홈택스", state(-1));
    // when
    memory.setKeepLogin(OWNER, "hometax.go.kr", false);
    // then
    assertThat(itemStore).isEmpty();
    memory.setKeepLogin(OWNER, "hometax.go.kr", true);
    assertThat(memory.workerSaveSession(token, "hometax.go.kr", "홈택스", state(-1)).get("saved")).isEqualTo(true);
    memory.deleteSession(OWNER, "hometax.go.kr");
    assertThat(itemStore).isEmpty();
    assertThat(memory.memory(OWNER).sites()).singleElement().satisfies(s -> {
      assertThat(s.keepLogin()).isTrue();
      assertThat(s.saved()).isFalse();
    });
  }

  @Test
  @DisplayName("given 만료 시각이 지난 로그인 when 정리하거나 꺼내면 then 지우고 EXPIRE를 남긴다")
  void expiredPurged() {
    // given
    Clock later = Clock.fixed(NOW.plusSeconds(91L * 86400), ZoneId.of("Asia/Seoul"));
    memory.workerSaveSession(token, "hometax.go.kr", "홈택스", state(-1));
    memory.workerSaveSession(token, "other.example.com", null, state(-1));
    CodiVaultMemoryService afterwards = new CodiVaultMemoryService(vault, items, sites, approvals, cipher, later);
    // when
    assertThatThrownBy(() -> afterwards.workerOpenSession(token, "other.example.com", "ORDER_FILL", null))
        .hasMessageContaining("기간이 끝났습니다");
    int purged = afterwards.purgeExpiredSessions();
    // then
    assertThat(purged).isEqualTo(1);
    assertThat(itemStore).isEmpty();
    assertThat(eventStore).filteredOn(e -> e.getAction().equals("EXPIRE")).hasSize(2);
  }

  @Test
  @DisplayName("b) given 100자 사이트 주소·70자 이름 when 로그인 상태를 저장하면 then 이름을 60자로 잘라 저장한다(500 없음)")
  void longSessionLabelTruncated() {
    // given
    String longHost = "a".repeat(60) + ".b" + "c".repeat(20) + ".example.com";
    assertThat(longHost.length()).isBetween(61, 100);
    // when
    memory.workerSaveSession(token, longHost, null, state(-1));
    memory.workerSaveSession(token, "shop.example.com", "가".repeat(70), state(-1));
    // then
    assertThat(siteStore).extracting(CodiVaultSite::getLabel).allSatisfy(l -> assertThat(l).hasSizeLessThanOrEqualTo(60));
    assertThat(itemStore).extracting(CodiVaultItem::getLabel)
        .containsExactlyInAnyOrder(longHost.substring(0, 60), "가".repeat(60));
  }

  @Test
  @DisplayName("b) given 두 PC가 같은 사이트를 동시에 처음 저장 when 한쪽이 유일키에 걸리면 then 다시 조회해 그 줄을 덮어쓰고 저장한다")
  void concurrentFirstSaveRetriesWithLookup() {
    // given: 조회 시점에는 줄이 없었지만, flush 직전에 다른 PC가 같은 (학원, 사이트) 줄을 먼저 넣었다.
    CodiVaultSite other = new CodiVaultSite(7L, "hometax.go.kr", "홈택스", LocalDateTime.ofInstant(NOW, ZoneId.of("Asia/Seoul")));
    int[] flushes = {0};
    doAnswer(a -> {
      if (flushes[0]++ == 0) {
        siteStore.add(other);
        throw new org.springframework.dao.DataIntegrityViolationException("Duplicate entry for key codi_vault_site_unique");
      }
      return a.getArgument(0);
    }).when(sites).saveAndFlush(any());
    // when
    Map<String, Object> out = memory.workerSaveSession(token, "hometax.go.kr", "홈택스", state(-1), "job-1");
    // then
    assertThat(out).containsEntry("saved", true);
    assertThat(flushes[0]).isEqualTo(1);
    assertThat(siteStore).singleElement().isSameAs(other);
    assertThat(other.getLastJobId()).isEqualTo("job-1");
    assertThat(itemStore).filteredOn(i -> i.getKind() == CodiVaultKind.SESSION).hasSize(1);
  }

  @Test
  @DisplayName("b) given 두 번 연속 유일키 충돌 when 저장하면 then 500이 아니라 409로 다시 저장하라고 알린다")
  void repeatedRaceIs409() {
    // given
    org.mockito.Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("dup")).when(sites).saveAndFlush(any());
    // when / then
    assertThatThrownBy(() -> memory.workerSaveSession(token, "hometax.go.kr", "홈택스", state(-1), null))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(409));
  }

  @Test
  @DisplayName("c) given 주문 메모 when 카드번호 꼴을 넣으면 then 거절하고, 전화번호·주문번호 메모는 받는다")
  void orderMemoRejectsCardNumber() {
    // given / when / then
    for (String memo : List.of("결제 카드 4111 1111 1111 1111 사용", "4111-1111-1111-1111", "카드 4111111111111111",
        "1234-5678-9012-3456 로 결제")) {
      assertThatThrownBy(() -> memory.saveProfile(OWNER, "ORDER_MEMO", memo, null, null))
          .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("카드번호는 메모에 저장하지 않습니다")
          .hasMessageNotContaining("1111").hasMessageNotContaining("3456");
    }
    assertThat(itemStore).isEmpty();
    memory.saveProfile(OWNER, "ORDER_MEMO", "문 앞에 두세요. 연락 010-0000-1234, 주문번호 2026120812345", null, null);
    assertThat(itemStore).hasSize(1);
  }

  @Test
  @DisplayName("given 잘못된 열쇠·사이트·상태 when 워커가 부르면 then 거부한다")
  void workerRejects() {
    // given / when / then
    assertThatThrownBy(() -> memory.workerProfile("cv_wrong", "ORDER_FILL", null)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> memory.workerSaveSession(token, "not a host", null, state(-1)))
        .hasMessageContaining("사이트 주소");
    assertThatThrownBy(() -> memory.workerSaveSession(token, "hometax.go.kr", null, JSON.readTree("{\"a\":1}")))
        .hasMessageContaining("storageState");
    assertThatThrownBy(() -> memory.workerProfile(token, "x", null)).hasMessageContaining("purpose");
  }

  @Test
  @DisplayName("given 로그인 유지·내 정보 항목 when 예전 secrets 길로 꺼내려 하면 then 전용 길로 안내한다")
  void secretsPathRefusesMemory() {
    // given
    memory.saveProfile(OWNER, "OWNER_NAME", "김가짜", null, null);
    String id = itemStore.get(0).getId();
    // when / then
    assertThatThrownBy(() -> vault.workerSecret(token, id, "ORDER_FILL", null)).hasMessageContaining("/profile");
  }

  @Test
  @DisplayName("given 칸별 값 when 가리면 then 이름·이메일·사업자번호·메모 모두 일부만 보인다")
  void masks() {
    // given / when / then
    assertThat(CodiVaultProfileField.OWNER_NAME.mask("김가짜")).isEqualTo("김*짜");
    assertThat(CodiVaultProfileField.EMAIL.mask("fake@example.com")).isEqualTo("fa***@example.com");
    assertThat(CodiVaultProfileField.BUSINESS_NUMBER.mask(CodiVaultProfileField.BUSINESS_NUMBER.normalize("1234567890")))
        .isEqualTo("***-**-*7890");
    assertThat(CodiVaultProfileField.ORDER_MEMO.mask("문 앞에 두세요")).isEqualTo("메모 8자");
  }
}
