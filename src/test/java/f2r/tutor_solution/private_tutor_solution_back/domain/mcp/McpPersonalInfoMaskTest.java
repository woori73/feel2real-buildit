package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("NewStart·입시상담 자유 글 개인정보 가림")
class McpPersonalInfoMaskTest {

  @Test
  @DisplayName("given 이름 칸·호칭이 붙은 이름 when 가림 then 가린 이름(김○수)이 되고 일반 호칭은 그대로")
  void names() {
    // given
    String text = "성명: 김민수 / 예금주 박영희. 이수진 씨가 상담했고 홍길동님이 답함. 회원님·선생님·상담사님께 감사";

    // when
    String out = McpPersonalInfoMask.mask(text);

    // then
    assertThat(out).contains("성명: 김○수", "예금주 박○희", "이○진 씨가", "홍○동님이", "회원님", "선생님", "상담사님")
        .doesNotContain("김민수", "박영희", "이수진", "홍길동");
  }

  @Test
  @DisplayName("given 전화번호 when 가림 then 가운데 자리를 가린다")
  void phone() {
    // given / when
    String out = McpPersonalInfoMask.mask("연락처 010-1234-5678");
    // then
    assertThat(out).contains("010-****-5678").doesNotContain("1234");
  }

  @Test
  @DisplayName("given 주민등록번호 when 가림 then 뒷자리를 가린다")
  void residentNumber() {
    // given / when
    String out = McpPersonalInfoMask.mask("주민번호 900101-1234567");
    // then
    assertThat(out).contains("900101-*******").doesNotContain("1234567");
  }

  @Test
  @DisplayName("given 계좌번호·카드번호 when 가림 then 가운데·앞자리를 가린다")
  void accountAndCard() {
    // given / when
    String out = McpPersonalInfoMask.mask("계좌 123-456789-01 카드 1234-5678-9012-3456");
    // then
    assertThat(out).contains("123-****-01", "****-****-****-3456").doesNotContain("456789", "5678-9012");
  }

  @Test
  @DisplayName("given 이메일 when 가림 then 첫 글자와 도메인만 남긴다")
  void email() {
    // given / when
    String out = McpPersonalInfoMask.mask("메일 kimminsu@example.com");
    // then
    assertThat(out).contains("k***@example.com").doesNotContain("kimminsu");
  }

  @Test
  @DisplayName("given 상세 주소 when 가림 then 시·구까지만 남는다")
  void address() {
    // given
    String text = "경기도 성남시 분당구 정자동 178-1 거주, 전에는 테헤란로 123 / 101동 1203호 / 역삼동 45-6번지";

    // when
    String out = McpPersonalInfoMask.mask(text);

    // then
    assertThat(out).contains("성남시", "분당구 (이하 주소 가림)", "(도로명 주소 가림)", "(동·호수 가림)", "(지번 주소 가림)")
        .doesNotContain("정자동", "178-1", "테헤란로 123", "1203호", "45-6");
  }

  @Test
  @DisplayName("given 숫자가 붙은 일반 문장 when 가림 then 주소로 보지 않는다")
  void ordinaryNumbersStay() {
    // given
    String text = "월 50만원으로 3년 상환, 자산 변동 2건, 지하철 3호선";

    // when
    String out = McpPersonalInfoMask.mask(text);

    // then
    assertThat(out).isEqualTo(text);
  }

  @Test
  @DisplayName("given 이름·작성자 칸이 있는 JSON when 가림 then 이름은 가린 이름, 작성자는 (작성자), 글은 자유 글 가림")
  void jsonFields() {
    // given
    var json = JsonMapper.builder().build();
    var node = json.readTree("{\"memberName\":\"김민수\",\"nickname\":\"새출발123\",\"rows\":[{\"content\":\"이수진 씨 010-1111-2222\"}]}");

    // when
    var out = McpPersonalInfoMask.mask(node);

    // then
    assertThat(out.path("memberName").asString()).isEqualTo("김○수");
    assertThat(out.path("nickname").asString()).isEqualTo("(작성자)");
    assertThat(out.path("rows").get(0).path("content").asString()).isEqualTo("이○진 씨 010-****-2222");
  }

  @Test
  @DisplayName("given 「~로」 뒤의 금액 when 가림 then 금액은 그대로, 도로명 주소는 가린다")
  void amountsAfterRoAreNotRoads() {
    // given
    String text = "생계비로 2000-3000만원 공제, 공제로 1,384만원, 테헤란로 123-4 거주, 중앙로 123,101동";
    // when
    String masked = McpPersonalInfoMask.mask(text);
    // then
    assertThat(masked).isEqualTo("생계비로 2000-3000만원 공제, 공제로 1,384만원, (도로명 주소 가림) 거주, (도로명 주소 가림),101동");
  }

  @Test
  void 조사_로_뒤의_날짜는_주소로_가리지_않고_도로명_주소는_그대로_가린다() {
    // given
    String dates = "이 내용으로 2026-12-23 08:31 답변, 기준으로 2026.12.23 확인, 자료로 2026/1/5 정리";
    String addresses = "테헤란로 123, 중앙로12번길 5, 세종대로 2010-12 거주";

    // when
    String maskedDates = McpPersonalInfoMask.maskCase(dates);
    String maskedAddresses = McpPersonalInfoMask.maskCase(addresses);

    // then
    assertThat(maskedDates).isEqualTo(dates);
    assertThat(maskedAddresses).doesNotContain("테헤란로", "중앙로", "세종대로");
  }
}
