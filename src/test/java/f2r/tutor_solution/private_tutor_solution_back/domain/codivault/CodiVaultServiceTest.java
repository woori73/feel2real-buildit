package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultRules.FileIn;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService.Owner;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/** 모든 값은 가짜(테스트 카드 4111…, fake-*)다. */
class CodiVaultServiceTest {
  static final Owner OWNER = new Owner(7L, 70L);
  static final Owner OTHER = new Owner(8L, 80L);

  CodiVaultSettingRepository settings = mock(CodiVaultSettingRepository.class);
  CodiVaultItemRepository items = mock(CodiVaultItemRepository.class);
  CodiVaultEventRepository events = mock(CodiVaultEventRepository.class);
  CodiVaultDeviceRepository devices = mock(CodiVaultDeviceRepository.class);
  CodiVaultSiteRepository sites = mock(CodiVaultSiteRepository.class);
  CodiVaultApprovalRepository approvals = mock(CodiVaultApprovalRepository.class);
  Map<Long, CodiVaultSetting> settingStore = new HashMap<>();
  List<CodiVaultItem> itemStore = new ArrayList<>();
  List<CodiVaultDevice> deviceStore = new ArrayList<>();
  CodiVaultService service;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(Instant.parse("2026-12-07T01:00:00Z"), ZoneId.of("Asia/Seoul"));
    service = new CodiVaultService(settings, items, events, devices, sites, approvals, new CodiVaultCipher(CodiVaultCipherTest.TEST_KEY), clock);
    when(settings.findById(anyLong())).thenAnswer(a -> Optional.ofNullable(settingStore.get(a.<Long>getArgument(0))));
    when(settings.save(any())).thenAnswer(a -> {
      CodiVaultSetting s = a.getArgument(0);
      settingStore.put(s.getAcademyId(), s);
      return s;
    });
    when(items.save(any())).thenAnswer(a -> {
      itemStore.add(a.getArgument(0));
      return a.getArgument(0);
    });
    when(items.findByAcademyIdOrderByCreatedAtDesc(anyLong()))
        .thenAnswer(a -> itemStore.stream().filter(i -> i.getAcademyId().equals(a.getArgument(0))).toList());
    when(items.findByIdAndAcademyId(anyString(), anyLong())).thenAnswer(a -> itemStore.stream()
        .filter(i -> i.getId().equals(a.getArgument(0)) && i.getAcademyId().equals(a.getArgument(1))).findFirst());
    when(devices.save(any())).thenAnswer(a -> {
      deviceStore.add(a.getArgument(0));
      return a.getArgument(0);
    });
    when(devices.findByTokenHashAndRevokedAtIsNull(anyString())).thenAnswer(a -> deviceStore.stream()
        .filter(d -> d.active() && d.getTokenHash().equals(a.getArgument(0))).findFirst());
    when(devices.findByAcademyIdAndRevokedAtIsNullOrderByCreatedAtDesc(anyLong()))
        .thenAnswer(a -> deviceStore.stream().filter(d -> d.active() && d.getAcademyId().equals(a.getArgument(0))).toList());
  }

  @Test
  void givenOwnerIssuesCloudWorkerKey_whenResolvingIt_thenHashOnlyAndSeparateFromPcTokens() {
    // given
    var pc = service.issueDevice(OWNER, "시험 PC");

    // when
    var cloud = service.issueCloudDevice(OWNER, "시험 워커");

    // then
    assertThat(service.cloudDevice(cloud.token()).getAcademyId()).isEqualTo(OWNER.academyId());
    assertThat(deviceStore.getLast().getTokenHash()).hasSize(64).isNotEqualTo(cloud.token());
    assertThat(cloud.toString()).doesNotContain(cloud.token());
    assertThatThrownBy(() -> service.device(cloud.token())).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.cloudDevice(pc.token())).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void givenOneApprovedPasswordForTheSite_whenCloudReadsIt_thenItGetsOnlyThatPassword() {
    // given
    service.updateSwitches(OWNER, true, null, null);
    var item = service.savePassword(OWNER, "시험 계정", "fixture-user", "fake-cloud-pass", CodiVaultSiteCode.CARDSALES);
    var issued = service.issueCloudDevice(OWNER, "시험 워커");
    var device = service.cloudDevice(issued.token());
    when(items.findByAcademyIdAndKindAndSiteCode(OWNER.academyId(), CodiVaultKind.PASSWORD, CodiVaultSiteCode.CARDSALES))
        .thenReturn(List.copyOf(itemStore));
    var approval = mock(CodiVaultApproval.class);
    when(approvals.findByIdAndAcademyId("approval", OWNER.academyId())).thenReturn(Optional.of(approval));
    when(approval.allows(org.mockito.ArgumentMatchers.eq(item.id()), org.mockito.ArgumentMatchers.eq(CodiVaultSiteCode.CARDSALES),
        org.mockito.ArgumentMatchers.eq("CARD_SALES_VIEW"), any())).thenReturn(true);

    // when
    var value = service.cloudPassword(device, CodiVaultSiteCode.CARDSALES, "CARD_SALES_VIEW", "fixture-job", "approval");

    // then
    assertThat(value.path("password").asText()).isEqualTo("fake-cloud-pass");
    assertThatThrownBy(() -> service.cloudPassword(device, CodiVaultSiteCode.HOMETAX, "HOMETAX_VIEW", "fixture-job", "approval"))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> service.cloudPassword(device, CodiVaultSiteCode.CARDSALES, "CARD_SALES_VIEW", "fixture-job", null))
        .isInstanceOf(ResponseStatusException.class);
  }

  String token = "";

  @Test
  @DisplayName("given 기본 꺼짐 when 비밀번호를 저장하면 then 켜 달라고 거부한다")
  void defaultOff() {
    // given: 설정 행 없음
    // when / then
    assertThatThrownBy(() -> service.savePassword(OWNER, "홈택스", "demo-user", "fake-pass"))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("켜 주세요");
    assertThat(service.overview(OWNER).switches()).isEqualTo(new CodiVaultService.Switches(false, false, false));
  }

  @Test
  @DisplayName("given 비밀번호 켬 when 저장하면 then DB엔 암호문만 있고 화면·코디 메타엔 값이 없다")
  void savePasswordStoresCipherOnly() {
    // given
    service.updateSwitches(OWNER, true, null, null);
    // when
    var view = service.savePassword(OWNER, "홈택스", "demo-user", "fake-pass-9");
    // then
    CodiVaultItem saved = itemStore.get(0);
    assertThat(saved.getCipherText()).doesNotContain("fake-pass-9").doesNotContain("demo-user");
    assertThat(view.hint()).isEqualTo("아이디 de***");
    assertThat(view.toString()).doesNotContain("fake-pass-9");
    assertThat(service.codiFacts(7L)).containsExactly("홈택스 비밀번호 있음");
    assertThat(String.join(" ", service.codiFacts(7L))).doesNotContain("fake").doesNotContain("demo-user");
  }

  @Test
  @DisplayName("given 카드 켬 when 테스트 카드를 저장하면 then 뒷자리 4개와 만료일만 보인다")
  void saveCard() {
    // given
    service.updateSwitches(OWNER, null, true, null);
    // when
    var view = service.saveCard(OWNER, "학원 카드", "4111 1111 1111 1111", "12/28");
    // then
    assertThat(view.hint()).isEqualTo("•••• 1111");
    assertThat(view.expiresOn()).isEqualTo(LocalDate.of(2028, 12, 31));
    assertThat(itemStore.get(0).getCipherText()).doesNotContain("4111");
  }

  @Test
  @DisplayName("given 주민번호를 비밀번호 칸에 넣으면 when 저장하면 then 거부하고 아무것도 저장하지 않는다")
  void residentNumberNeverStored() {
    // given
    service.updateSwitches(OWNER, true, null, null);
    // when / then
    assertThatThrownBy(() -> service.savePassword(OWNER, "정부24", "900101-1234567", "fake-pass"))
        .hasMessageContaining("주민등록번호");
    assertThat(itemStore).isEmpty();
  }

  @Test
  @DisplayName("given 만료 20일·40일 남은 인증서 when 알림을 보면 then 20일 남은 것만 30일 전 알림에 나온다")
  void certificateAlerts() {
    // given
    service.updateSwitches(OWNER, null, null, true);
    var files = List.of(new FileIn("signPri.key", new byte[] {1, 2, 3}));
    service.saveCertificate(OWNER, "홈택스", "fake-cert-pass", LocalDate.of(2026, 12, 27), files);
    service.saveCertificate(OWNER, "4대보험", "fake-cert-pass", LocalDate.of(2027, 1, 16), files);
    // when
    var alerts = service.alerts(7L);
    // then
    assertThat(alerts).hasSize(1);
    assertThat(alerts.get(0).daysLeft()).isEqualTo(20);
    assertThat(alerts.get(0).message()).contains("홈택스").contains("20일 뒤");
    assertThat(service.codiFacts(7L)).anyMatch(f -> f.startsWith("홈택스 공동인증서 있음(만료 2026-12-27"));
  }

  @Test
  @DisplayName("given 학원 PC 열쇠 when 값을 꺼내면 then 그 학원 항목만 열리고 사용 기록이 남는다")
  void workerSecretIsolationAndLog() throws Exception {
    // given
    service.updateSwitches(OWNER, null, null, true);
    var cert = service.saveCertificate(OWNER, "홈택스", "fake-cert-pass", LocalDate.of(2027, 3, 31),
        List.of(new FileIn("signPri.key", new byte[] {9, 8, 7})));
    token = service.issueDevice(OWNER, "학원 PC").token();
    // 인증서는 원장 승인(오늘 APPROVED)이 있어야 열린다 — 승인 흐름은 CodiVaultApprovalServiceTest.
    var now = java.time.LocalDateTime.of(2026, 12, 7, 10, 0);
    var approval = new CodiVaultApproval(7L, cert.id(), "ETC", "HOMETAX_FILL", "job-1", "q", "DEVICE:학원 PC", now);
    approval.decide(CodiVaultApproval.APPROVED, "USER:70", now);
    when(approvals.findByIdAndAcademyId(approval.getId(), 7L)).thenReturn(Optional.of(approval));
    // when
    var out = service.workerSecret(token, cert.id(), "hometax_fill", "job-1", approval.getId());
    // then
    var secret = JsonMapper.builder().build().valueToTree(out.get("secret"));
    assertThat(secret.path("password").asText()).isEqualTo("fake-cert-pass");
    assertThat(secret.path("files").get(0).path("name").asText()).isEqualTo("signPri.key");
    ArgumentCaptor<CodiVaultEvent> logged = ArgumentCaptor.forClass(CodiVaultEvent.class);
    verify(events, org.mockito.Mockito.atLeastOnce()).save(logged.capture());
    CodiVaultEvent use = logged.getAllValues().get(logged.getAllValues().size() - 1);
    assertThat(use.getAction()).isEqualTo("USE");
    assertThat(use.getPurpose()).isEqualTo("HOMETAX_FILL");
    assertThat(use.getJobId()).isEqualTo("job-1");
    assertThat(use.getActor()).isEqualTo("DEVICE:학원 PC");
  }

  @Test
  @DisplayName("given 다른 학원 PC 열쇠·틀린 열쇠·꺼진 종류 when 값을 꺼내면 then 모두 막힌다")
  void workerSecretBlocked() {
    // given
    service.updateSwitches(OWNER, true, null, null);
    var pw = service.savePassword(OWNER, "홈택스", "demo-user", "fake-pass");
    token = service.issueDevice(OTHER, "다른 학원 PC").token();
    // when / then: 다른 학원
    assertThatThrownBy(() -> service.workerSecret(token, pw.id(), "WEB_LOGIN", null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("찾을 수 없습니다");
    // 틀린 열쇠
    assertThatThrownBy(() -> service.workerSecret("cv_wrong", pw.id(), "WEB_LOGIN", null))
        .isInstanceOf(AccessDeniedException.class);
    // 꺼진 종류
    token = service.issueDevice(OWNER, "학원 PC").token();
    service.updateSwitches(OWNER, false, null, null);
    assertThatThrownBy(() -> service.workerSecret(token, pw.id(), "WEB_LOGIN", null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("꺼져");
  }

  @Test
  @DisplayName("given 항목과 PC 연결 when 전체 삭제하면 then 항목이 지워지고 PC 연결이 끊기며 모두 꺼진다")
  void deleteAll() {
    // given
    service.updateSwitches(OWNER, true, true, null);
    service.savePassword(OWNER, "홈택스", "demo-user", "fake-pass");
    service.saveCard(OWNER, "학원 카드", "4111111111111111", "12/28");
    token = service.issueDevice(OWNER, "학원 PC").token();
    // when
    int deleted = service.deleteAll(OWNER);
    // then
    assertThat(deleted).isEqualTo(2);
    verify(items).deleteAll(any());
    assertThat(deviceStore).noneMatch(CodiVaultDevice::active);
    assertThat(service.overview(OWNER).switches()).isEqualTo(new CodiVaultService.Switches(false, false, false));
    assertThatThrownBy(() -> service.workerSecret(token, "x", "WEB_LOGIN", null)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @DisplayName("given 발급한 PC 열쇠 when 저장소를 보면 then 해시만 있고 열쇠 원문은 없다")
  void deviceTokenHashedOnly() {
    // given / when
    var issued = service.issueDevice(OWNER, "학원 PC");
    // then
    assertThat(issued.token()).startsWith("cv_");
    assertThat(deviceStore.get(0).getTokenHash()).isEqualTo(CodiVaultService.sha256(issued.token())).doesNotContain(issued.token());
    token = issued.token();
    assertThat(service.workerItems(token)).isEmpty();
  }
}
