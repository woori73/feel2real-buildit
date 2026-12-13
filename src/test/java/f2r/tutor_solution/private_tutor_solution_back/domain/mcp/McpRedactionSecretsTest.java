package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 흔한 열쇠 모양 가리기(2026-12-13). 시험용 열쇠는 저장소의 비밀 검사에 걸리지 않도록 실행 중에 이어 붙여 만든다(진짜 열쇠 아님).
 */
class McpRedactionSecretsTest {
  static String fake(String prefix, String body) {
    return prefix + body;
  }

  @Test
  void givenGithubTokens_whenRedacted_thenMasked() {
    // given
    String body = "a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6q7R8";
    for (String prefix : List.of("gh" + "p_", "gh" + "o_", "gh" + "u_", "gh" + "s_", "gh" + "r_")) {
      String text = "토큰 " + fake(prefix, body) + " 끝";

      // when
      String out = McpRedaction.withoutCredentials(text);

      // then
      assertThat(out).as(prefix).isEqualTo("토큰 [가림] 끝");
    }
    assertThat(McpRedaction.withoutCredentials(fake("github" + "_pat_", "11ABCDEFG0_" + body)))
        .isEqualTo("[가림]");
  }

  @Test
  void givenGoogleSlackAnthropicAwsAndPhoneKeys_whenRedacted_thenMasked() {
    // given
    String google = fake("AI" + "za", "SyA1234567890abcdefghijklmnopqrstuv");
    String slack = fake("xo" + "xb-", "1234567890-abcdefghij");
    String anthropic = fake("sk-" + "ant-", "api03-abcdefghijklmnop");
    String aws = fake("AK" + "IA", "ABCDEFGHIJKLMNOP");
    String phone = fake("f2r" + "p_", "Abcdefghijklmnopqrstuvwxyz0123456789_-abcd");

    // when / then
    for (String key : List.of(google, slack, anthropic, aws, phone))
      assertThat(McpRedaction.withoutCredentials("열쇠: " + key + ".")).as(key).isEqualTo("열쇠: [가림].");
  }

  @Test
  void givenBearerHeaderAndJwt_whenRedacted_thenValueMaskedButWordKept() {
    // given
    String jwt = "ey" + "JhbGciOiJIUzI1NiJ9.ey" + "JzdWIiOiI3In0.c2lnbmF0dXJl";

    // when / then
    assertThat(McpRedaction.withoutCredentials("Authorization: Bearer abc.DEF-123_xyz"))
        .isEqualTo("Authorization: Bearer [가림]");
    assertThat(McpRedaction.withoutCredentials("토큰 " + jwt + " 끝")).isEqualTo("토큰 [가림] 끝");
    assertThat(McpRedaction.withoutCredentials("bearer " + jwt)).isEqualTo("bearer [가림]");
  }

  @Test
  void givenPrivateKeyPem_whenRedacted_thenWholeBlockMaskedEvenIfCut() {
    // given
    String begin = "-----BEGIN " + "RSA PRIVATE KEY-----";
    String end = "-----END " + "RSA PRIVATE KEY-----";
    String full = "앞\n" + begin + "\nMIIEow\nAAAA\n" + end + "\n뒤";
    String cut = "앞 " + begin + "\nMIIEow";

    // when / then
    assertThat(McpRedaction.withoutCredentials(full)).isEqualTo("앞\n[가림]\n뒤");
    assertThat(McpRedaction.withoutCredentials(cut)).isEqualTo("앞 [가림]");
  }

  @Test
  void givenOrdinaryTextAndAmounts_whenRedacted_thenUnchanged() {
    // given
    String text = "수강료 350,000원, 교재비 ₩12,000, 합계 362000원. 학생 3명 결제 2026-12-13. Bearer 토큰은 쓰지 마세요."
        + " skill-check, task-123, github 저장소, AIza 문자, eyJ만 있음";

    // when / then
    assertThat(McpRedaction.withoutCredentials(text)).isEqualTo(text);
    assertThat(McpRedaction.text(McpRedaction.withoutCredentials(text))).isEqualTo(text);
  }

  @Test
  void givenRoomLinkToken_whenRedacted_thenOnlyRoomLinkHelperMasksIt() {
    // given
    String link = "https://feel2real.co.kr/r/" + "Ab1_-".repeat(8) + "xyz";

    // when / then
    assertThat(McpRedaction.withoutRoomLinks("링크 " + link)).isEqualTo("링크 https://feel2real.co.kr/r/[가림]");
    assertThat(McpRedaction.withoutCredentials("링크 " + link)).isEqualTo("링크 " + link);
    assertThat(McpRedaction.withoutRoomLinks("/r/short")).isEqualTo("/r/short");
  }

  @Test
  void givenRosterNames_whenMasking_thenOnlyExactFullNamesWithSafeBoundaries() {
    // given
    var names = List.of("김민수", "이다", " 최 지 우 ", "A", "김", "");

    // when / then
    assertThat(McpRedaction.maskNames("김민수와 최지우가 왔고 이다도 왔다", names)).isEqualTo("김○○와 최○○가 왔고 이○도 왔다");
    assertThat(McpRedaction.maskNames("이다음 시간, 있이다, 이다가오는", names)).isEqualTo("이다음 시간, 있이다, 이다가오는");
    assertThat(McpRedaction.maskNames("이다.", names)).isEqualTo("이○.");
    assertThat(McpRedaction.maskNames("김 민수", names)).isEqualTo("김 민수");
    assertThat(McpRedaction.maskNames("수강료 350000원", names)).isEqualTo("수강료 350000원");
    assertThat(McpRedaction.maskNames(null, names)).isNull();
    assertThat(McpRedaction.maskNames("김민수", List.of())).isEqualTo("김민수");
  }
}
