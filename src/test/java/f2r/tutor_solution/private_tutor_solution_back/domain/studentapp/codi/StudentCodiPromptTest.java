package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;

import com.anthropic.models.messages.Base64ImageSource;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StudentCodiPromptTest {
  static final StudentCodiPrompt.Context CTX = new StudentCodiPrompt.Context("하늘", 2, "가명중", "기말고사", 12L,
      "p.30~42", "워크북 p.40", List.of("관계대명사"), List.of("디지털 내신문제: 가명중 2학년 기말"));

  @Test
  @DisplayName("given 대화 기록 when 요청을 만들면 then 시스템 2블록·마지막 답에 캐시가 걸리고 최근 12턴만 보낸다")
  void cachesSystemAndHistory() {
    // given
    List<StudentCodiPrompt.Turn> history = new ArrayList<>();
    for (int i = 0; i < 14; i++) history.add(new StudentCodiPrompt.Turn("q" + i, "a" + i));
    // when
    var params = StudentCodiPrompt.params("m", CTX, history, "다음 문제", null);
    // then
    var system = params.system().orElseThrow().asTextBlockParams();
    assertThat(system).hasSize(2).allSatisfy(b -> assertThat(b.cacheControl()).isPresent());
    assertThat(system.get(0).text()).contains("F2R 학원 전용 코디");
    assertThat(system.get(1).text()).contains("기말고사", "관계대명사").doesNotContain("q0");
    var messages = params.messages();
    assertThat(messages).hasSize(25);
    assertThat(messages.get(0).toString()).contains("q2");
    assertThat(messages.get(23).toString()).contains("a13", "CacheControlEphemeral");
    assertThat(messages.get(21).toString()).doesNotContain("CacheControlEphemeral");
  }

  @Test
  @DisplayName("given 6000자 수행평가 초안 when 요청을 만들면 then 글이 잘리지 않는다")
  void longTurnIsNotClipped() {
    // given
    String draft = "가".repeat(6000);
    // when
    var params = StudentCodiPrompt.params("m", CTX, List.of(), draft, null);
    // then
    assertThat(params.messages().getLast().toString()).contains(draft);
  }

  @Test
  @DisplayName("given 문제 사진 when 요청을 만들면 then 이미지 블록 뒤에 질문 글이 붙는다")
  void photoBlock() {
    // given
    var photo = new StudentCodiPrompt.Photo(new byte[] {1, 2, 3}, Base64ImageSource.MediaType.IMAGE_JPEG);
    // when
    var params = StudentCodiPrompt.params("m", CTX, List.of(), "풀어 줘", photo);
    // then
    var blocks = params.messages().get(0).content().asBlockParams();
    assertThat(blocks).hasSize(2);
    assertThat(blocks.get(0).isImage()).isTrue();
    assertThat(blocks.get(1).asText().text()).isEqualTo("풀어 줘");
  }

  @Test
  @DisplayName("given 페르소나 when 읽으면 then 수행평가 대신 쓰지 않기·시험 중 촬영 거부·다른 학생 얘기 금지가 있다")
  void personaRules() {
    // given / when / then
    assertThat(StudentCodiPrompt.PERSONA).contains("수행평가", "시험 중", "다른 학생");
  }

  @Test
  @DisplayName("given 페르소나 when 수능·모의고사 문제를 번호로만 말하는 경우를 읽으면 then 기억으로 풀지 않고 문항 자료나 사진을 받는다")
  void csatNumberOnlyAsksForPhoto() {
    // given
    String persona = StudentCodiPrompt.PERSONA;
    // when
    String instructions = StudentCodiPrompt.instructions(CTX);
    // then
    assertThat(persona).contains("번호로만", "기억으로", "사진 한 장 찍어 줄래", "내 도구 결과에 그 시험의 문항");
    assertThat(instructions).contains("번호로만");
  }

  @Test
  @DisplayName("given 페르소나 when 사진 풀이 범위를 읽으면 then 수능·모의고사도 환영하고 「우리 학교 자료 기준으로만」 풀라는 제한이 없다")
  void photoSolveNotLimitedToSchoolMaterials() {
    // given / when
    String persona = StudentCodiPrompt.PERSONA;
    // then
    assertThat(persona).contains("수능·모의고사", "수능 해설·자료")
        .doesNotContain("[우리 학교 자료]와 학원 수업 범위를 기준으로 풀어");
  }

  @Test
  @DisplayName("given 자유대화 자리 when 요청을 만들면 then 캐시된 페르소나·맥락 뒤에 넘기기 약속만 캐시 없이 붙고 OpenAI 지시문에도 같은 규칙이 들어간다")
  void chatRuleKeepsCacheAndGuards() {
    // given / when
    var params = StudentCodiPrompt.params("m", CTX, List.of(), "모의고사 언제야?", null, "RULE");
    String instructions = StudentCodiPrompt.instructions(CTX);
    // then
    var system = params.system().orElseThrow().asTextBlockParams();
    assertThat(system).hasSize(3);
    assertThat(system.get(0).cacheControl()).isPresent();
    assertThat(system.get(1).cacheControl()).isPresent();
    assertThat(system.get(2).text()).isEqualTo("RULE");
    assertThat(system.get(2).cacheControl()).isEmpty();
    assertThat(instructions).startsWith(StudentCodiPrompt.PERSONA).contains("디지털 내신문제", "시험 중");
  }

  @Test
  @DisplayName("given 하이쿠 답 when 넘기기 표시를 보면 then 표시가 든 답만 솔로 간다")
  void handedOff() {
    // given / when / then
    assertThat(StudentCodiPrompt.handedOff("[[어려움]]")).isTrue();
    assertThat(StudentCodiPrompt.handedOff("이건 [[어려움]]")).isTrue();
    assertThat(StudentCodiPrompt.handedOff("정답은 3이야. 어려움이 있으면 물어봐.")).isFalse();
    assertThat(StudentCodiPrompt.handedOff(null)).isFalse();
    assertThat(StudentCodiPrompt.HANDOFF).contains(StudentCodiPrompt.HANDOFF_MARK);
  }

  @Test
  void 회원_학생에게는_학원_숙제를_찾지_않고_학년은_고1로_말한다() {
    // given
    var member = new StudentCodiPrompt.Context("견본", 10, "견본고", null, null, null, null, java.util.List.of(), java.util.List.of(), true);
    var enrolled = new StudentCodiPrompt.Context("견본", 1, "견본고", null, null, null, null, java.util.List.of(), java.util.List.of());
    // when / then
    assertThat(StudentCodiPrompt.context(member)).contains("- 학년: 고1", "다니지 않는 회원");
    assertThat(StudentCodiPrompt.context(enrolled)).contains("- 학년: 1학년").doesNotContain("다니지 않는 회원");
  }
}
