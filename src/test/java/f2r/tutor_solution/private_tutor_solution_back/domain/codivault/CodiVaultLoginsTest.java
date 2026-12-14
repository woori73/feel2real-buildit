package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService.Owner;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpConnectionStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 모든 값은 가짜다. 화면 한 줄에 값이 들어가지 않는지 함께 본다. */
class CodiVaultLoginsTest {
  static final Owner OWNER = new Owner(7L, 70L);
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 13, 10, 0);

  CodiVaultItemRepository items = mock(CodiVaultItemRepository.class);
  CodiVaultSiteRepository sites = mock(CodiVaultSiteRepository.class);
  CodiVaultApprovalRepository approvals = mock(CodiVaultApprovalRepository.class);
  List<CodiVaultItem> store = new ArrayList<>();
  CodiVaultLogins logins;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(Instant.parse("2026-12-13T01:00:00Z"), ZoneId.of("Asia/Seoul"));
    logins = new CodiVaultLogins(items, sites, approvals, clock);
    when(items.findByAcademyIdOrderByCreatedAtDesc(anyLong()))
        .thenAnswer(a -> store.stream().filter(i -> i.getAcademyId().equals(a.getArgument(0))).toList());
    when(sites.findByAcademyIdAndSite(anyLong(), anyString())).thenReturn(Optional.empty());
  }

  CodiVaultItem item(CodiVaultKind kind, String label, String hint, LocalDate expiresOn, String site) {
    CodiVaultItem i = new CodiVaultItem(OWNER.academyId(), kind, label, hint, expiresOn, OWNER.userId(), NOW.minusDays(3));
    i.siteCode(site);
    store.add(i);
    return i;
  }

  @Test
  @DisplayName("given 홈택스 비밀번호·인증서·로그인 유지 when 목록을 보면 then 홈택스 한 줄에 세 방법이 모이고 오늘 승인 여부가 붙는다")
  void groupsBySite() {
    // given
    CodiVaultItem password = item(CodiVaultKind.PASSWORD, "홈택스", "아이디 ab••", null, "HOMETAX");
    item(CodiVaultKind.CERTIFICATE, "홈택스 인증서", "파일 2개 · 비밀번호 ••••", LocalDate.of(2027, 3, 31), "HOMETAX");
    store.add(CodiVaultItem.session(OWNER.academyId(), "www.hometax.go.kr", "홈택스", "로그인 상태",
        NOW.plusDays(7), OWNER.userId(), NOW));
    password.used(NOW.minusHours(1));
    when(approvals.existsByAcademyIdAndSiteAndStatusAndAutoApprovedFalseAndDecidedAtGreaterThanEqual(
        eq(7L), eq("HOMETAX"), eq("APPROVED"), any())).thenReturn(true);

    // when
    List<CodiVaultLogins.Row> rows = logins.rows(OWNER, List.of());

    // then
    assertThat(rows).hasSize(1);
    CodiVaultLogins.Row row = rows.get(0);
    assertThat(row.site()).isEqualTo("홈택스");
    assertThat(row.approvedToday()).isTrue();
    assertThat(row.ways()).extracting(CodiVaultLogins.Way::method)
        .containsExactly("PC가 저장된 비밀번호로", "공동인증서", "로그인 유지 12/20까지");
    assertThat(row.ways()).extracting(CodiVaultLogins.Way::remove).containsExactly("ITEM", "ITEM", "SESSION");
    assertThat(row.ways().get(1).note()).isEqualTo("03/31 만료");
    assertThat(row.ways().get(2).removeId()).isEqualTo("www.hometax.go.kr");
  }

  @Test
  @DisplayName("given 기타 사이트 비밀번호 when 목록을 보면 then 항목 이름이 사이트 이름이고 승인 칸은 비어 있다")
  void etcSiteNeedsNoApproval() {
    // given
    item(CodiVaultKind.PASSWORD, "학원 카페", "아이디 ca••", null, "ETC");

    // when
    List<CodiVaultLogins.Row> rows = logins.rows(OWNER, List.of());

    // then
    assertThat(rows).singleElement().satisfies(r -> {
      assertThat(r.site()).isEqualTo("학원 카페");
      assertThat(r.approvedToday()).isNull();
    });
  }

  @Test
  @DisplayName("given 만료된 로그인 유지와 다른 학원 항목 when 목록을 보면 then 둘 다 보이지 않는다")
  void hidesExpiredAndOtherAcademy() {
    // given
    store.add(CodiVaultItem.session(OWNER.academyId(), "shop.example.com", "쇼핑", "로그인 상태",
        NOW.minusMinutes(1), OWNER.userId(), NOW.minusDays(90)));
    store.add(new CodiVaultItem(8L, CodiVaultKind.PASSWORD, "남의 사이트", "아이디 x••", null, 80L, NOW));

    // when
    List<CodiVaultLogins.Row> rows = logins.rows(OWNER, List.of());

    // then
    assertThat(rows).isEmpty();
  }

  @Test
  @DisplayName("given 카드·내 정보·바깥 연결 when 목록을 보면 then 카드는 뒷자리만, 내 정보는 버튼 없이, 연결은 끊기로 보인다")
  void cardProfileAndConnection() {
    // given
    item(CodiVaultKind.CARD, "학원 카드", "•••• 1111", LocalDate.of(2028, 12, 31), null);
    store.add(CodiVaultItem.profile(OWNER.academyId(), CodiVaultProfileField.values()[0], "이름", "김••", OWNER.userId(), NOW));
    var connection = new CodiVaultLogins.Connection("g-1", "AI 비서", NOW.minusDays(2), null, false);

    // when
    List<CodiVaultLogins.Row> rows = logins.rows(OWNER, List.of(connection));

    // then
    assertThat(rows).extracting(CodiVaultLogins.Row::site).containsExactlyInAnyOrder("학원 카드", "내 정보", "AI 비서");
    var byName = rows.stream().collect(java.util.stream.Collectors.toMap(CodiVaultLogins.Row::site, r -> r.ways().get(0)));
    assertThat(byName.get("학원 카드").method()).isEqualTo("저장된 카드 •••• 1111");
    assertThat(byName.get("내 정보").method()).isEqualTo("신청서 칸 채우기 1칸");
    assertThat(byName.get("내 정보").remove()).isNull();
    assertThat(byName.get("AI 비서").method()).isEqualTo("연결됨");
    assertThat(byName.get("AI 비서").remove()).isEqualTo("CONNECTION");
    assertThat(byName.get("AI 비서").note()).isEqualTo("아직 안 씀 · 12/11 연결");
    assertThat(byName.get("AI 비서").lastUsedAt()).isNull();
  }

  @Test
  @DisplayName("given 최근 쓴 사이트와 안 쓴 사이트 when 목록을 보면 then 최근 쓴 사이트가 위에 온다")
  void recentFirst() {
    // given
    item(CodiVaultKind.PASSWORD, "가 사이트", "아이디 a••", null, "ETC");
    item(CodiVaultKind.PASSWORD, "나 사이트", "아이디 b••", null, "ETC").used(NOW.minusMinutes(5));

    // when
    List<CodiVaultLogins.Row> rows = logins.rows(OWNER, List.of());

    // then
    assertThat(rows).extracting(CodiVaultLogins.Row::site).containsExactly("나 사이트", "가 사이트");
  }

  @Test
  @DisplayName("given 끊긴 연결·코디 앱 연결·살아 있는 연결 when 연결을 고르면 then 살아 있는 바깥 연결만 남는다")
  void controllerKeepsLiveOutsideConnections() {
    // given
    Instant now = Instant.parse("2026-12-13T01:00:00Z");
    var live = new McpConnectionStatus("a", "AI 비서", false, now.minus(3, ChronoUnit.DAYS), now.plus(20, ChronoUnit.DAYS));
    var revoked = new McpConnectionStatus("b", "옛 비서", true, now.minus(3, ChronoUnit.DAYS), now.plus(20, ChronoUnit.DAYS));
    var codi = new McpConnectionStatus("c", "코디 앱", false, now.minus(3, ChronoUnit.DAYS), now.plus(20, ChronoUnit.DAYS));

    // when
    var out = CodiVaultController.connections(List.of(live, revoked, codi), java.util.Map.of(), now, "c"::equals);

    // then
    assertThat(out).singleElement().satisfies(c -> {
      assertThat(c.id()).isEqualTo("a");
      assertThat(c.renewSoon()).isFalse();
      assertThat(c.connectedAt()).isEqualTo(LocalDateTime.of(2026, 12, 10, 10, 0));
      assertThat(c.lastUsedAt()).isNull();
    });
  }

  @Test
  @DisplayName("given 바깥 AI가 쓴 기록이 있는 연결 when 연결을 고르면 then 마지막 사용이 한국 시각으로 붙는다")
  void controllerCarriesLastUsedInKst() {
    // given
    Instant now = Instant.parse("2026-12-13T01:00:00Z");
    var live = new McpConnectionStatus("a", "AI 비서", false, now.minus(3, ChronoUnit.DAYS), now.plus(20, ChronoUnit.DAYS));
    var used = java.util.Map.of("a", Instant.parse("2026-12-13T00:30:00Z"), "z", now);

    // when
    var out = CodiVaultController.connections(List.of(live), used, now, id -> false);

    // then
    assertThat(out).singleElement().extracting(CodiVaultLogins.Connection::lastUsedAt)
        .isEqualTo(LocalDateTime.of(2026, 12, 13, 9, 30));
  }

  @Test
  @DisplayName("given 오늘 쓴 바깥 연결 when 목록을 보면 then 연결 날짜 대신 마지막 사용만 보이고 최근 순서에 든다")
  void usedConnectionShowsLastUse() {
    // given
    item(CodiVaultKind.PASSWORD, "가 사이트", "아이디 a••", null, "ETC").used(NOW.minusDays(1));
    var connection = new CodiVaultLogins.Connection("g-1", "AI 비서", NOW.minusDays(2), NOW.minusMinutes(30), false);

    // when
    List<CodiVaultLogins.Row> rows = logins.rows(OWNER, List.of(connection));

    // then
    assertThat(rows).extracting(CodiVaultLogins.Row::site).containsExactly("AI 비서", "가 사이트");
    var way = rows.get(0).ways().get(0);
    assertThat(way.lastUsedAt()).isEqualTo(LocalDateTime.of(2026, 12, 13, 9, 30));
    assertThat(way.note()).isNull();
  }

  @Test
  @DisplayName("given 연결 날짜를 모르는 안 쓴 연결 when 메모를 만들면 then 「아직 안 씀」만 보인다")
  void connectionNoteWithoutDate() {
    // given
    var unknown = new CodiVaultLogins.Connection("g", "AI", null, null, false);
    var used = new CodiVaultLogins.Connection("g", "AI", NOW, NOW, false);
    // when / then
    assertThat(CodiVaultLogins.connectionNote(unknown)).isEqualTo("아직 안 씀");
    assertThat(CodiVaultLogins.connectionNote(used)).isNull();
  }

  @Test
  @DisplayName("given 날짜 when 짧게 쓰면 then MM/dd 모양이다")
  void dayFormat() {
    // given
    LocalDate d = LocalDate.of(2026, 1, 5);
    // when
    String text = CodiVaultLogins.day(d);
    // then
    assertThat(text).isEqualTo("01/05");
  }
}
