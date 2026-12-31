package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.DirectStep;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.ScreenRead;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.TapTarget;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class PhoneLessonsMySqlTest {
  static final String CHROME = "com.android.chrome";
  static final Instant NOW = Instant.parse("2026-12-31T12:00:00Z");
  @Autowired JdbcTemplate db;
  final long user = 900_000_000L + UUID.randomUUID().hashCode() % 1_000_000;

  PhoneLessons at(Instant when) {
    return new PhoneLessons(db, Clock.fixed(when, ZoneOffset.UTC));
  }

  static DirectStep screen(String app, String outcome, TapTarget... targets) {
    return new DirectStep(new ScreenRead(Status.DONE, "", false, "앱", app, "제목", List.of(), null), outcome, "id", List.of(targets));
  }

  @Test
  void givenSameStuckTapThreeTimes_whenAsked_thenRepeatIsToldAndReviewListsIt() {
    // given
    var lessons = at(NOW);
    lessons.after(user, "g", "screen", null, null, screen(CHROME, "READY", new TapTarget(3, "보내기", false)), "READY");
    // when
    Map<String, Object> reply = Map.of();
    for (int i = 0; i < 3; i++) {
      reply = lessons.after(user, "g", "tap", 3, null, screen(CHROME, "HUMAN_REQUIRED", new TapTarget(3, "보내기", false)), "HUMAN_REQUIRED");
      if (i < 2) assertThat(reply).doesNotContainKey("stuckBefore");
    }
    // then
    assertThat((String) reply.get("stuckBefore")).contains("3번째");
    assertThat(at(NOW).review(user).get("stuck").toString()).contains("app=" + CHROME, "action=tap", "outcome=HUMAN_REQUIRED", "target=보내기", "times=3");
    // 잠깐 바쁜 것은 세 번이어도 다른 방법을 쓰라고 하지 않는다
    for (int i = 0; i < 3; i++) reply = lessons.after(user, "g", "tap", 3, null, screen(CHROME, "BUSY", new TapTarget(3, "보내기", false)), "BUSY");
    assertThat(reply).doesNotContainKey("stuckBefore");
    // 잘 된 동작은 막힌 기록이 아니다
    assertThat(db.queryForObject("SELECT COUNT(*) FROM phone_slips WHERE user_id=?", Integer.class, user)).isEqualTo(2);
    // 다른 사람에게는 보이지 않는다
    assertThat((List<?>) at(NOW).review(user + 1).get("stuck")).isEmpty();
  }

  @Test
  void givenRules_whenAppComesToFront_thenOnlyThatAppAndCommonRulesOnce() {
    // given
    var lessons = at(NOW);
    long id = lessons.saveRule(user, null, CHROME, "주소를 연 뒤 5초 기다리기").orElseThrow();
    lessons.saveRule(user, null, "", "BUSY면 잠시 뒤 다시");
    lessons.saveRule(user, null, "com.other", "다른 앱 요령");
    // when
    var first = lessons.after(user, "g", "screen", null, null, screen(CHROME, "READY"), "READY");
    var again = lessons.after(user, "g", "screen", null, null, screen(CHROME, "READY"), "READY");
    // then
    assertThat(first.get("lessons")).isEqualTo(List.of("주소를 연 뒤 5초 기다리기", "BUSY면 잠시 뒤 다시"));
    assertThat(again).isEmpty();
    // 같은 요령은 두 번 쌓이지 않고, 남의 요령은 고치거나 지울 수 없다
    assertThat(lessons.saveRule(user, null, CHROME, "주소를 연 뒤 5초 기다리기")).contains(id);
    assertThat(lessons.saveRule(user + 1, id, CHROME, "바꾸기")).isEmpty();
    assertThat(lessons.dropRule(user + 1, id)).isFalse();
    assertThat(lessons.dropRule(user, id)).isTrue();
  }

  @Test
  void givenRuleBetweenSlips_whenReviewed_thenBeforeAndAfterAreCountedApart() {
    // given
    for (var day : List.of(-2, -1, 1)) {
      var then = at(NOW.plus(Duration.ofDays(day)));
      then.after(user, "g", "screen", null, null, screen(CHROME, "READY"), "READY");
      then.after(user, "g", "scroll", null, null, screen(CHROME, "STALE"), "STALE");
    }
    at(NOW).saveRule(user, null, CHROME, "다시 읽고 넘기기");
    // when
    var rules = at(NOW.plus(Duration.ofDays(1))).review(user).get("rules").toString();
    // then
    assertThat(rules).contains("stuckInAppBefore=2", "stuckInAppAfter=1");
  }

  @Test
  void givenCheck_whenRunAndSavedAgain_thenCountsStayAndResultIsUnknown() {
    // given
    var lessons = at(NOW);
    lessons.saveCheck(user, "설정", "[]", "연결");
    // when
    lessons.checked(user, "설정", true, null);
    lessons.checked(user, "설정", false, "LABEL_NOT_FOUND");
    var ran = lessons.check(user, "설정").orElseThrow();
    lessons.saveCheck(user, "설정", "[1]", "연결");
    var changed = lessons.check(user, "설정").orElseThrow();
    // then
    assertThat(List.of(ran.lastOk(), ran.lastStop(), ran.okCount(), ran.failCount())).isEqualTo(List.of(false, "LABEL_NOT_FOUND", 1, 1));
    assertThat(changed.lastOk()).isNull();
    assertThat(changed.stepsJson()).isEqualTo("[1]");
  }

  @Test
  void givenPeopleAppsLongOrNumberedLabels_whenKept_thenNamesAndNumbersAreNot() {
    // given / when / then
    assertThat(PhoneLessons.target("com.kakao.talk", "홍길동")).isEmpty();
    assertThat(PhoneLessons.target("com.samsung.android.messaging", "홍길동")).isEmpty();
    assertThat(PhoneLessons.target(CHROME, "스무 글자를 넘는 긴 화면 글은 남기지 않는다")).isEmpty();
    assertThat(PhoneLessons.target(CHROME, "010-1234-5678")).isEqualTo("[번호]");
    assertThat(PhoneLessons.target(CHROME, " 다운로드 ")).isEqualTo("다운로드");
  }
}
