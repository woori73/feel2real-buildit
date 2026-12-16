package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantTaskBoard.Visit;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CodiAssistantVisitsTest {
  static Visit visit(long task, long owner, String assignee, String status) {
    return new Visit(task, owner, 1L, 10L, "c" + task, assignee, status, "[코디 위임 #작업-c" + task + "]\n할 일");
  }

  @Test
  void givenAssistantNames_whenApp_thenPhoneAppOnlyForAppAssistants() {
    // given / when / then
    assertThat(CodiAssistantVisits.app("피클")).isEqualTo("피클");
    assertThat(CodiAssistantVisits.app("Pickle")).isEqualTo("피클");
    assertThat(CodiAssistantVisits.app("그록")).isEqualTo("Grok");
    assertThat(CodiAssistantVisits.app("뮤즈")).isNull();
    assertThat(CodiAssistantVisits.app(null)).isNull();
  }

  @Test
  void givenForegroundApps_whenIdle_thenOnlyHomeOrCodi() {
    // given / when / then
    assertThat(CodiAssistantVisits.idle("com.sec.android.app.launcher")).isTrue();
    assertThat(CodiAssistantVisits.idle("com.google.android.apps.nexuslauncher")).isTrue();
    assertThat(CodiAssistantVisits.idle("kr.co.feel2real.codi")).isTrue();
    assertThat(CodiAssistantVisits.idle("com.kakao.talk")).isFalse();
    assertThat(CodiAssistantVisits.idle(null)).isFalse();
  }

  @Test
  void givenTimes_whenAwake_thenSevenToEleven() {
    // given / when / then (UTC → 서울 +9)
    assertThat(CodiAssistantVisits.awake(Instant.parse("2026-12-16T00:00:00Z"))).isTrue(); // 9시
    assertThat(CodiAssistantVisits.awake(Instant.parse("2026-12-16T15:00:00Z"))).isFalse(); // 0시
    assertThat(CodiAssistantVisits.awake(Instant.parse("2026-12-15T22:00:00Z"))).isTrue(); // 7시
  }

  @Test
  void givenOpenTasks_whenDue_thenOnePerOwnerDeliverFirstAndSkipRecentOrNoApp() {
    // given
    var now = Instant.parse("2026-12-16T03:00:00Z");
    var collect = visit(1, 7, "피클", "IN_PROGRESS");
    var deliver = visit(2, 7, "피클", "REQUESTED");
    var noApp = visit(3, 8, "뮤즈", "REQUESTED");
    var recent = visit(4, 9, "피클", "REQUESTED");
    var other = visit(5, 10, "그록", "IN_PROGRESS");
    var last = Map.of(4L, now.minusSeconds(60), 5L, now.minusSeconds(3600));
    // when
    var due = CodiAssistantVisits.due(List.of(collect, deliver, noApp, recent, other), last, now);
    // then
    assertThat(due).extracting(Visit::taskId).containsExactly(2L, 5L);
  }

  @Test
  void givenGoals_whenBuilt_thenDeliverHasWholeHandoffAndCollectHasCode() {
    // given / when
    String deliver = CodiAssistantVisits.deliverGoal("피클", "[코디 위임 #작업-ab12]\n이벤트 찾기");
    String collect = CodiAssistantVisits.collectGoal("피클", "ab12");
    // then
    assertThat(deliver).contains("「피클」").endsWith("[코디 위임 #작업-ab12]\n이벤트 찾기").contains("답: ");
    assertThat(collect).contains("#작업-ab12").contains("아직");
  }

  @Test
  void givenResultLines_whenSentAndAnswer_thenReadsAssistantReply() {
    // given / when / then
    assertThat(CodiAssistantVisits.sent("보냄")).isTrue();
    assertThat(CodiAssistantVisits.sent("막힘 · 로그인 필요")).isFalse();
    assertThat(CodiAssistantVisits.answer("답: 이벤트 5개 참여, 1,200포인트")).isEqualTo("이벤트 5개 참여, 1,200포인트");
    assertThat(CodiAssistantVisits.answer("아직")).isNull();
    assertThat(CodiAssistantVisits.answer("답:  ")).isNull();
  }
}
