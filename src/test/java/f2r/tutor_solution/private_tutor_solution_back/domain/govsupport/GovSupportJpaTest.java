package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import f2r.tutor_solution.private_tutor_solution_back.config.JpaConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 정부 지원 공고 저장(upsert)·삭제·조회 필터(임베디드 H2, MySQL 모드). */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import(JpaConfig.class)
@TestPropertySource(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.datasource.url=jdbc:h2:mem:govsupport;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
class GovSupportJpaTest {

  // 2026-12-04 07:10 KST
  static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-03T22:10:00Z"), GovSupportService.SEOUL);
  static final LocalDate TODAY = LocalDate.of(2026, 12, 4);

  @Autowired GovSupportAnnouncementRepository announcements;
  @Autowired GovSupportCollectionRunRepository runs;

  GovSupportService service;

  @BeforeEach
  void setUp() {
    service = new GovSupportService(announcements, runs, mock(BizinfoClient.class), "", CLOCK);
  }

  static BizinfoParser.Notice notice(String id, String title, LocalDate end) {
    return new BizinfoParser.Notice(id, title, BizinfoParser.SITE + "/v?id=" + id, "중소벤처기업부", "기관",
        end == null ? "상시" : "~ " + end, end, "소상공인", "요약", "경영", null, null);
  }

  @Test
  @DisplayName("given 같은 pblancId가 두 번 수집 when upsert then 1건이고 last_seen_at만 바뀐다")
  void givenSameIdTwice_whenUpsert_thenOneRowAndLastSeenUpdated() {
    // given
    LocalDateTime first = LocalDateTime.of(2026, 12, 1, 7, 10);
    LocalDateTime second = LocalDateTime.of(2026, 12, 4, 7, 10);
    var n = notice("P1", "소상공인 판로 지원", TODAY.plusDays(10));

    // when
    int createdFirst = service.upsert(List.of(n), first);
    int createdSecond = service.upsert(List.of(n, n), second);

    // then
    assertThat(createdFirst).isEqualTo(1);
    assertThat(createdSecond).isZero();
    var rows = announcements.findAll();
    assertThat(rows).singleElement().satisfies(row -> {
      assertThat(row.getFirstSeenAt()).isEqualTo(first);
      assertThat(row.getLastSeenAt()).isEqualTo(second);
      assertThat(row.getMatchedProfiles()).isEqualTo("ACADEMY");
    });
  }

  @Test
  @DisplayName("given 마감 후 180일 지난 공고와 마감일 모르는 공고 when 오래된 공고 삭제 then 지난 것만 물리 삭제")
  void givenOldClosed_whenDelete_thenOnlyExpiredRemoved() {
    // given
    LocalDateTime now = LocalDateTime.of(2026, 12, 4, 7, 10);
    service.upsert(List.of(notice("OLD", "소상공인 지원", TODAY.minusDays(181)),
        notice("KEEP", "소상공인 지원", TODAY.minusDays(30)), notice("ALWAYS", "소상공인 지원", null)), now);

    // when
    int deleted = announcements.deleteClosedBefore(TODAY.minusDays(180));

    // then
    assertThat(deleted).isEqualTo(1);
    assertThat(announcements.findAll()).extracting(GovSupportAnnouncement::getExternalId)
        .containsExactlyInAnyOrder("KEEP", "ALWAYS");
  }

  @Test
  @DisplayName("given 이전·최근 공고 when since로 조회 then 그 날 이후 처음 본 매칭 공고만, 마감 임박 순")
  void givenSince_whenList_thenFiltered() {
    // given
    service.upsert(List.of(notice("OLD", "소상공인 지원", TODAY.plusDays(3))), LocalDateTime.of(2026, 11, 1, 7, 10));
    service.upsert(List.of(notice("LATE", "소상공인 지원", TODAY.plusDays(20)),
        notice("SOON", "AI 창업 지원", TODAY.plusDays(5)),
        new BizinfoParser.Notice("NOMATCH", "해양 연구장비 공동활용", null, "해양수산부", null, null,
            TODAY.plusDays(1), "연구기관", null, null, null, null)),
        LocalDateTime.of(2026, 12, 1, 7, 10));

    // when
    Map<String, Object> result = service.list(null, "2026-11-30", null, null);
    Map<String, Object> startup = service.list("STARTUP", "2026-11-30", null, null);

    // then
    assertThat(ids(result)).containsExactly("SOON", "LATE");
    assertThat(ids(startup)).containsExactly("SOON");
    assertThat(items(result).get(0).get("dDay")).isEqualTo(5L);
    assertThat(result.get("sourceNote")).isEqualTo("기업마당 공식 API, 서버 수집(월·목 07:10 KST)");
  }

  @Test
  @DisplayName("given since 없음 when 조회 then 최근 7일")
  void givenNoSince_whenList_thenLastSevenDays() {
    // given
    service.upsert(List.of(notice("EIGHT", "소상공인 지원", null)), LocalDateTime.of(2026, 11, 26, 7, 10));
    service.upsert(List.of(notice("SIX", "소상공인 지원", null)), LocalDateTime.of(2026, 11, 28, 7, 10));

    // when
    Map<String, Object> result = service.list("ALL", null, null, null);

    // then
    assertThat(ids(result)).containsExactly("SIX");
    assertThat(result.get("since")).isEqualTo("2026-11-27");
  }

  @Test
  @DisplayName("given 마감 지난 공고 when includeClosed 없이·true로 조회 then 기본은 빼고 true면 포함")
  void givenClosed_whenIncludeClosed_thenToggled() {
    // given
    service.upsert(List.of(notice("CLOSED", "소상공인 지원", TODAY.minusDays(1)),
        notice("OPEN", "소상공인 지원", TODAY)), LocalDateTime.of(2026, 12, 1, 7, 10));

    // when
    var defaults = service.list("ACADEMY", "2026-11-30", null, null);
    var withClosed = service.list("ACADEMY", "2026-11-30", true, null);

    // then
    assertThat(ids(defaults)).containsExactly("OPEN");
    assertThat(ids(withClosed)).containsExactly("CLOSED", "OPEN");
  }

  @Test
  @DisplayName("given 120건 when limit 500·기본으로 조회 then 최대 100건·기본 30건")
  void givenMany_whenLimit_thenCapped() {
    // given
    List<BizinfoParser.Notice> many = new java.util.ArrayList<>();
    for (int i = 0; i < 120; i++) many.add(notice("N" + i, "소상공인 지원", TODAY.plusDays(i)));
    service.upsert(many, LocalDateTime.of(2026, 12, 1, 7, 10));

    // when
    var capped = service.list("ALL", "2026-11-30", null, 500);
    var defaults = service.list("ALL", "2026-11-30", null, null);

    // then
    assertThat(items(capped)).hasSize(100);
    assertThat(items(defaults)).hasSize(30);
  }

  @Test
  @DisplayName("given 수집 기록 when 조회 then lastRun에 최근 실행 시각·결과·새 건수")
  void givenRun_whenList_thenLastRun() {
    // given
    service.collect(); // 키가 없으므로 SKIPPED

    // when
    var result = service.list(null, null, null, null);

    // then
    @SuppressWarnings("unchecked")
    var lastRun = (Map<String, Object>) result.get("lastRun");
    assertThat(lastRun).containsEntry("status", "SKIPPED").containsEntry("newCount", 0)
        .containsEntry("note", "skipped: no key");
  }

  @Test
  @DisplayName("given 잘못된 profile when 조회 then 거부")
  void givenBadProfile_whenList_thenRejected() {
    // given
    String profile = "PARENT";

    // when / then
    assertThatThrownBy(() -> service.list(profile, null, null, null)).isInstanceOf(IllegalArgumentException.class);
  }

  @SuppressWarnings("unchecked")
  static List<Map<String, Object>> items(Map<String, Object> result) {
    return (List<Map<String, Object>>) result.get("items");
  }

  static List<Object> ids(Map<String, Object> result) {
    return items(result).stream().map(m -> m.get("id")).toList();
  }
}
