package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PhoneReadLogTest {

  @Test
  void givenScrolledBlog_whenScreensAdded_thenEachLineKeptOnceInOrder() {
    // given
    var log = new PhoneReadLog(1000);

    // when: 스크롤로 겹치는 화면 두 장
    log.add(List.of("네이버 버드 분석", "첫째, 앱 안 브라우저"));
    log.add(List.of("첫째, 앱 안 브라우저", "둘째, 네이버 연결"));

    // then
    assertThat(log.text()).isEqualTo("네이버 버드 분석\n첫째, 앱 안 브라우저\n둘째, 네이버 연결");
    assertThat(log.staleSteps()).isZero();
  }

  @Test
  void givenSameScreenAgain_whenAdded_thenCountsRepeatSteps() {
    // given
    var log = new PhoneReadLog(1000);
    log.add(List.of("같은 글"));

    // when: 새 줄 없는 화면 두 번
    log.add(List.of("같은 글"));
    log.add(List.of("같은 글"));

    // then
    assertThat(log.staleSteps()).isEqualTo(2);
  }

  @Test
  void givenLimitReached_whenMoreText_thenKeepsWithinLimitAndDoesNotCountAsRepeat() {
    // given
    var log = new PhoneReadLog(12);

    // when
    log.add(List.of("가나다라마바", "사아자차카타파하"));

    // then: 상한을 넘는 줄은 버리지만 되풀이로 세지 않는다
    assertThat(log.text()).isEqualTo("가나다라마바");
    assertThat(log.staleSteps()).isZero();
  }
}
