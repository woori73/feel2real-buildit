package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

@DisplayName("정부 지원 공고 수집 — 키 없음 SKIPPED, 실패 기록, 키 마스킹")
class GovSupportServiceTest {

  static final String SECRET = "SECRET-KEY-1234567890";
  static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-03T22:10:00Z"), GovSupportService.SEOUL);

  GovSupportAnnouncementRepository announcements = mock(GovSupportAnnouncementRepository.class);
  GovSupportCollectionRunRepository runs = mock(GovSupportCollectionRunRepository.class);
  ListAppender<ILoggingEvent> logs = new ListAppender<>();

  @BeforeEach
  void setUp() {
    when(runs.save(any())).thenAnswer(inv -> inv.getArgument(0));
    logs.start();
    ((Logger) LoggerFactory.getLogger(GovSupportService.class)).addAppender(logs);
    ((Logger) LoggerFactory.getLogger(BizinfoClient.class)).addAppender(logs);
  }

  @AfterEach
  void tearDown() {
    ((Logger) LoggerFactory.getLogger(GovSupportService.class)).detachAppender(logs);
    ((Logger) LoggerFactory.getLogger(BizinfoClient.class)).detachAppender(logs);
  }

  @Test
  @DisplayName("given 키 없음 when 수집 then SKIPPED 기록이고 HTTP를 부르지 않는다")
  void givenNoKey_whenCollect_thenSkippedWithoutHttp() {
    // given
    BizinfoClient client = mock(BizinfoClient.class);
    var service = new GovSupportService(announcements, runs, client, "  ", CLOCK);

    // when
    var run = service.collect();

    // then
    assertThat(run.getStatus()).isEqualTo(GovSupportCollectionRun.Status.SKIPPED);
    assertThat(run.getErrorMessage()).isEqualTo("skipped: no key");
    verifyNoInteractions(client);
    verifyNoInteractions(announcements);
  }

  @Test
  @DisplayName("given 키가 있고 접속 실패 when 수집 then FAILED 기록이고 로그·사유에 키가 없다")
  void givenKeyAndUnreachableHost_whenCollect_thenFailedAndKeyMasked() {
    // given
    var client = new BizinfoClient("http://127.0.0.1:1/uss/rss/bizinfoApi.do");
    var service = new GovSupportService(announcements, runs, client, SECRET, CLOCK);

    // when
    var run = service.collect();

    // then
    assertThat(run.getStatus()).isEqualTo(GovSupportCollectionRun.Status.FAILED);
    assertThat(run.getErrorMessage()).doesNotContain(SECRET).contains("crtfcKey=****");
    assertThat(logs.list).isNotEmpty();
    assertThat(logs.list).allSatisfy(e -> assertThat(e.getFormattedMessage()).doesNotContain(SECRET));
    verify(announcements, never()).saveAll(any());
  }

  @Test
  @DisplayName("given 형식이 다른 응답 when 수집 then FAILED 기록이고 공고는 저장하지 않는다")
  void givenUnexpectedBody_whenCollect_thenFailed() {
    // given
    BizinfoClient client = mock(BizinfoClient.class);
    when(client.fetchLatest(SECRET)).thenReturn("<html>점검 중</html>");
    var service = new GovSupportService(announcements, runs, client, SECRET, CLOCK);

    // when
    var run = service.collect();

    // then
    assertThat(run.getStatus()).isEqualTo(GovSupportCollectionRun.Status.FAILED);
    assertThat(run.getErrorMessage()).startsWith("응답 형식 오류");
    verify(announcements, never()).saveAll(any());
  }

  @Test
  @DisplayName("given 정상 응답 when 수집 then OK 기록·받은 건수·새 건수")
  void givenValidBody_whenCollect_thenOk() {
    // given
    BizinfoClient client = mock(BizinfoClient.class);
    when(client.fetchLatest(SECRET)).thenReturn(
        "{\"jsonArray\":[{\"pblancId\":\"P1\",\"pblancNm\":\"소상공인 판로 지원\"},{\"pblancId\":\"P2\",\"pblancNm\":\"AI 창업\"}]}");
    when(announcements.findBySourceAndExternalIdIn(any(), any())).thenReturn(List.of());
    var service = new GovSupportService(announcements, runs, client, SECRET, CLOCK);

    // when
    var run = service.collect();

    // then
    assertThat(run.getStatus()).isEqualTo(GovSupportCollectionRun.Status.OK);
    assertThat(run.getReceivedCount()).isEqualTo(2);
    assertThat(run.getNewCount()).isEqualTo(2);
    verify(announcements).deleteClosedBefore(java.time.LocalDate.of(2026, 12, 4).minusDays(180));
  }

  @Test
  @DisplayName("given 키가 든 요청 주소 when 마스킹 then crtfcKey 값만 가린다")
  void givenUrlWithKey_whenMask_thenHidden() {
    // given
    String url = "https://www.bizinfo.go.kr/uss/rss/bizinfoApi.do?crtfcKey=" + SECRET + "&dataType=json";

    // when
    String masked = BizinfoClient.mask(url);

    // then
    assertThat(masked).doesNotContain(SECRET)
        .isEqualTo("https://www.bizinfo.go.kr/uss/rss/bizinfoApi.do?crtfcKey=****&dataType=json");
  }
}
