package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CodiSelfCheckTest {
  private static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(7L, "owner", "ADMIN", null);
  private static final CodiSelfCheck.Target TARGET = new CodiSelfCheck.Target(OWNER, 3L);
  private static final CodiSelfCheck.Task CLASSES = new CodiSelfCheck.Task("출결부 반 목록 보여줘", "반과 수업 확인");

  private static CodiWorkAgent.Answer answer(String message, List<CodiToolActivity.Step> steps) {
    return new CodiWorkAgent.Answer(UUID.randomUUID(), message, List.of(), null, "m", null, steps, List.of(), List.of());
  }

  @Test
  void given_맞는_도구를_끝까지_쓰고_답이_있을_때_when_판정_then_통과() {
    // given
    var a = answer("반은 2개입니다.", List.of(new CodiToolActivity.Step(1, "반과 수업 확인", "done", "")));
    // when
    var result = CodiSelfCheck.judge(CLASSES, a, Instant.EPOCH, 10);
    // then
    assertThat(result.ok()).isTrue();
    assertThat(result.reason()).isEqualTo("ok");
  }

  @Test
  void given_도구를_쓰지_않은_답_when_판정_then_tool_not_used로_실패() {
    // given
    var a = answer("반 목록을 볼 수 없어요.", List.of());
    // when
    var result = CodiSelfCheck.judge(CLASSES, a, Instant.EPOCH, 10);
    // then
    assertThat(result.ok()).isFalse();
    assertThat(result.reason()).isEqualTo("tool_not_used");
  }

  @Test
  void given_도구가_실패한_답_when_판정_then_tool_failed로_실패() {
    // given
    var a = answer("오류가 났어요.", List.of(new CodiToolActivity.Step(1, "반과 수업 확인", "failed", "")));
    // when
    var result = CodiSelfCheck.judge(CLASSES, a, Instant.EPOCH, 10);
    // then
    assertThat(result.reason()).isEqualTo("tool_failed");
  }

  @Test
  void given_빈_답_when_판정_then_empty_reply로_실패() {
    // given
    var a = answer(" ", List.of(new CodiToolActivity.Step(1, "반과 수업 확인", "done", "")));
    // when
    var result = CodiSelfCheck.judge(CLASSES, a, Instant.EPOCH, 10);
    // then
    assertThat(result.reason()).isEqualTo("empty_reply");
  }

  @Test
  void given_원장이_대화_중이라_409일_때_when_한_과제_점검_then_http_409로_기록하고_멈추지_않는다() {
    // given
    var check = new CodiSelfCheck(true, (o, a, q) -> { throw new ResponseStatusException(HttpStatus.CONFLICT); },
        () -> List.of(TARGET), InstantSource.fixed(Instant.EPOCH));
    // when
    var result = check.runOne(TARGET, CLASSES);
    // then
    assertThat(result.ok()).isFalse();
    assertThat(result.reason()).isEqualTo("http_409");
  }

  @Test
  void given_대상_방_하나_when_전체_점검_then_모든_과제를_시키고_최근_결과에_남긴다() {
    // given
    var asked = new ArrayList<String>();
    var check = new CodiSelfCheck(true, (o, a, q) -> {
      asked.add(q);
      String label = CodiSelfCheck.TASKS.stream().filter(t -> t.question().equals(q)).findFirst().orElseThrow().expectedStep();
      return answer("답", List.of(new CodiToolActivity.Step(1, label, "done", "")));
    }, () -> List.of(TARGET), InstantSource.fixed(Instant.EPOCH));
    // when
    var results = check.runAll();
    // then
    assertThat(asked).hasSize(CodiSelfCheck.TASKS.size());
    assertThat(results).allMatch(CodiSelfCheck.Result::ok);
    assertThat(check.recent()).hasSize(CodiSelfCheck.TASKS.size());
  }

  @Test
  void given_꺼진_점검_when_예약_시각_then_아무것도_시키지_않는다() {
    // given
    var asked = new ArrayList<String>();
    var check = new CodiSelfCheck(false, (o, a, q) -> { asked.add(q); return null; },
        () -> List.of(TARGET), InstantSource.fixed(Instant.EPOCH));
    // when
    check.scheduled();
    // then
    assertThat(asked).isEmpty();
  }

  @Test
  void given_같은_방_when_점검_대화_id_then_늘_같고_방마다_다르다() {
    // given
    UUID room = UUID.randomUUID();
    // when
    UUID first = CodiAgentConversation.selfCheckConversation(room);
    UUID second = CodiAgentConversation.selfCheckConversation(room);
    // then
    assertThat(first).isEqualTo(second);
    assertThat(CodiAgentConversation.selfCheckConversation(UUID.randomUUID())).isNotEqualTo(first);
  }
}
