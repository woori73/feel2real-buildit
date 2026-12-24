package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class TeacherAppNewsTest {
  private static final String PHONE = "https://web.push.apple.com/abc";
  private final TeacherAppPushTargetRepository targets = mock(TeacherAppPushTargetRepository.class);
  private final StudentCodiPushSender sender = mock(StudentCodiPushSender.class);
  private final TeacherAppNews news = at("2026-12-26T01:00:00Z");

  private TeacherAppNews at(String time) {
    return new TeacherAppNews(targets, sender, Clock.fixed(Instant.parse(time), ZoneId.of("Asia/Seoul")));
  }

  private static TeacherAppPushTarget target(long business) {
    return new TeacherAppPushTarget(7L, business, PHONE, StudentCodiPush.hash(PHONE), LocalDateTime.parse("2026-12-24T22:30:00"));
  }

  @Test
  void givenPhoneWithTwoAcademies_whenToldTwice_thenRingsOnce() {
    // given
    when(targets.findAll()).thenReturn(List.of(target(3L), target(4L)));
    when(sender.send(PHONE)).thenReturn(201);
    // when
    news.tell();
    news.tell();
    // then
    verify(sender, times(1)).send(PHONE);
  }

  @Test
  void givenGonePhoneOrOldNews_whenTold_thenForgottenOrSilent() {
    // given
    var gone = target(3L);
    when(targets.findAll()).thenReturn(List.of(gone));
    when(targets.findByEndpointHash(gone.getEndpointHash())).thenReturn(List.of(gone));
    when(sender.send(PHONE)).thenReturn(410);
    // when / then: 기간이 지나면 울리지도 보이지도 않는다
    var late = at("2027-01-15T01:00:00Z");
    late.tell();
    verify(sender, never()).send(any());
    assertThat(late.current()).isEmpty();
    news.tell();
    verify(targets).deleteAll(List.of(gone));
  }

  @Test
  void givenHoliday_whenTold_thenSilentButShownInApp() {
    // given: 12월 25일 휴업
    var holiday = at("2026-12-25T01:00:00Z");
    when(targets.findAll()).thenReturn(List.of(target(3L)));
    // when
    holiday.tell();
    // then
    verify(sender, never()).send(any());
    assertThat(holiday.current()).isPresent();
  }

  @Test
  void givenRungPhone_whenAsksForText_thenGivesNewsOnceAndOnlyToItsOwner() {
    // given
    var phone = target(3L);
    when(targets.findByEndpointHash(phone.getEndpointHash())).thenReturn(List.of(phone));
    // when / then
    assertThat(news.pending(7L, PHONE)).isEmpty(); // 아직 울리지 않음
    phone.newsTold(TeacherAppNews.NOW.id());
    assertThat(news.pending(8L, PHONE)).isEmpty();
    assertThat(news.pending(7L, null)).isEmpty();
    assertThat(news.pending(7L, PHONE).orElseThrow()).containsEntry("title", "새 기능 · 연습 문제 보내기");
    assertThat(news.pending(7L, PHONE)).isEmpty();
  }
}
