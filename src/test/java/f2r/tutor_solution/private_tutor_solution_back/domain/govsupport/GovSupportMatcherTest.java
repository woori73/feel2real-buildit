package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("정부 지원 공고 프로필 매칭 — 규칙 기반 후보 선별")
class GovSupportMatcherTest {

  static BizinfoParser.Notice notice(String title, String ministry, String target, String summary, String hashtags) {
    return new BizinfoParser.Notice("P", title, null, ministry, null, null, null, target, summary, null, hashtags, null);
  }

  @Test
  @DisplayName("given 키워드 상수 when 확인 then 지시서 표와 추가 STARTUP 키워드가 고정돼 있다")
  void givenConstants_whenRead_thenPinned() {
    // given
    var include = GovSupportMatcher.INCLUDE;

    // when
    var academy = include.get(GovSupportMatcher.ACADEMY);
    var startup = include.get(GovSupportMatcher.STARTUP);

    // then
    assertThat(academy).containsExactly("소상공인", "자영업", "교육서비스", "학원", "교습소", "경영안정", "바우처", "판로",
        "디지털 전환", "스마트상점", "고용", "서울", "혁신 소상공인", "스마트서비스");
    assertThat(startup).containsExactly("창업", "예비창업", "초기창업", "스타트업", "AI", "인공지능", "에듀테크", "SW", "데이터",
        "바우처", "R&D", "클라우드", "AI바우처", "AI 바우처", "데이터바우처", "데이터 바우처", "클라우드 바우처",
        "AI 통합 바우처", "AX", "원스톱 바우처", "모두의 창업", "공급기업", "희망리턴", "재기사업화", "재창업", "TIPS", "POOL");
    assertThat(GovSupportMatcher.EXCLUDE).contains("농업", "어업");
  }

  @Test
  @DisplayName("given 교습소 경영안정바우처 when 매칭 then ACADEMY")
  void givenAcademyVoucher_whenMatch_thenAcademy() {
    // given
    var n = notice("교습소 경영안정바우처 지원", "중소벤처기업부", "소상공인", null, null);

    // when
    var match = GovSupportMatcher.match(n);

    // then
    assertThat(match.profiles()).contains(GovSupportMatcher.ACADEMY);
    assertThat(match.keywords()).contains("교습소", "경영안정", "바우처", "소상공인");
  }

  @Test
  @DisplayName("given AI 초기창업 when 매칭 then STARTUP")
  void givenAiEarlyStartup_whenMatch_thenStartup() {
    // given
    var n = notice("AI 분야 초기창업 패키지", "중소벤처기업부", "업력 3년 이내", null, null);

    // when
    var match = GovSupportMatcher.match(n);

    // then
    assertThat(match.profiles()).containsExactly(GovSupportMatcher.STARTUP);
    assertThat(match.keywords()).contains("AI", "초기창업", "창업");
  }

  @Test
  @DisplayName("given 부산 한정 공고 when 매칭 then 제외")
  void givenBusanOnly_whenMatch_thenExcluded() {
    // given
    var n = notice("[부산] 소상공인 창업 지원", "부산광역시", "부산 소재 소상공인", null, null);

    // when
    var match = GovSupportMatcher.match(n);

    // then
    assertThat(match.profiles()).isEmpty();
  }

  @Test
  @DisplayName("given 지방 기관이지만 전국 대상 when 매칭 then 제외하지 않음")
  void givenRegionWithNationwide_whenMatch_thenKept() {
    // given
    var n = notice("전국 소상공인 판로 지원", "부산광역시", null, null, null);

    // when
    var match = GovSupportMatcher.match(n);

    // then
    assertThat(match.profiles()).contains(GovSupportMatcher.ACADEMY);
  }

  @Test
  @DisplayName("given 농업 공고 when 매칭 then 제외")
  void givenAgriculture_whenMatch_thenExcluded() {
    // given
    var n = notice("스마트 농업 창업 바우처", "농림축산식품부", "농업인", null, null);

    // when
    var match = GovSupportMatcher.match(n);

    // then
    assertThat(match.profiles()).isEmpty();
    assertThat(match.keywords()).isEmpty();
  }

  @Test
  @DisplayName("given AI바우처·데이터 바우처 공고 when 매칭 then STARTUP이고 띄어쓰기가 달라도 같은 키워드")
  void givenVoucherVariants_whenMatch_thenStartup() {
    // given
    var ai = notice("2027 AI 바우처 수요기업 모집", "과학기술정보통신부", null, null, null);
    var data = notice("데이터바우처 공급기업 등록", "과학기술정보통신부", null, null, null);

    // when
    var aiMatch = GovSupportMatcher.match(ai);
    var dataMatch = GovSupportMatcher.match(data);

    // then
    assertThat(aiMatch.profiles()).contains(GovSupportMatcher.STARTUP);
    assertThat(aiMatch.keywords()).contains("AI바우처").doesNotContain("AI 바우처");
    assertThat(dataMatch.profiles()).contains(GovSupportMatcher.STARTUP);
    assertThat(dataMatch.keywords()).contains("데이터바우처", "공급기업");
  }

  @Test
  @DisplayName("given 모두의 창업·원스톱 바우처 when 매칭 then STARTUP")
  void givenNewStartupPrograms_whenMatch_thenStartup() {
    // given
    var n = notice("모두의 창업 프로젝트 참가자 모집", null, null, "원스톱바우처 연계", null);

    // when
    var match = GovSupportMatcher.match(n);

    // then
    assertThat(match.profiles()).contains(GovSupportMatcher.STARTUP);
    assertThat(match.keywords()).contains("모두의 창업", "원스톱 바우처");
  }

  @Test
  @DisplayName("given AX 전환 공고와 TAX가 든 공고 when 매칭 then AX는 단어로만 잡힌다")
  void givenAx_whenMatch_thenWholeTokenOnly() {
    // given
    var ax = notice("중소기업 AX 전환 지원", null, null, null, null);
    var tax = notice("TAX 신고 안내 설명회", null, null, null, null);

    // when
    var axMatch = GovSupportMatcher.match(ax);
    var taxMatch = GovSupportMatcher.match(tax);

    // then
    assertThat(axMatch.keywords()).contains("AX");
    assertThat(taxMatch.profiles()).isEmpty();
  }

  @Test
  @DisplayName("given 어떤 키워드도 없는 공고 when 매칭 then 후보 아님")
  void givenNoKeyword_whenMatch_thenNone() {
    // given
    var n = notice("해양 연구장비 공동활용", "해양수산부", "연구기관", null, null);

    // when
    var match = GovSupportMatcher.match(n);

    // then
    assertThat(match.profiles()).isEmpty();
  }

  @Test
  @DisplayName("given 희망리턴패키지 재기사업화 공고 when 매칭 then STARTUP이고 희망리턴·재기사업화·재창업 키워드가 잡힌다")
  void givenHopeReturnRestart_whenMatch_thenStartup() {
    // given
    var n = notice("2027년 희망리턴패키지 재기사업화(재창업) 지원사업 공고", "중소벤처기업부", "폐업(예정) 소상공인", null, null);

    // when
    var match = GovSupportMatcher.match(n);

    // then
    assertThat(match.profiles()).contains(GovSupportMatcher.STARTUP, GovSupportMatcher.ACADEMY);
    assertThat(match.keywords()).contains("희망리턴", "재기사업화", "재창업", "소상공인");
  }

  @Test
  @DisplayName("given 혁신 소상공인 AI 활용·스마트서비스 공고 when 매칭 then ACADEMY 키워드로 잡힌다")
  void givenInnovativeSmallBizAi_whenMatch_thenAcademy() {
    // given
    var n = notice("혁신 소상공인 AI 활용 지원 및 스마트서비스 보급", "소상공인시장진흥공단", null, null, null);

    // when
    var match = GovSupportMatcher.match(n);

    // then
    assertThat(match.profiles()).contains(GovSupportMatcher.ACADEMY);
    assertThat(match.keywords()).contains("혁신 소상공인", "스마트서비스");
  }

  @Test
  @DisplayName("given TIPS·기술창업 POOL 공고 when 매칭 then STARTUP이고 영문 키워드는 단어 단위로만 잡힌다")
  void givenTipsPool_whenMatch_thenStartupWordBoundary() {
    // given
    var hit = notice("TIPS 운영사 추천 기술창업 POOL 등록 안내", "중소벤처기업부", null, null, null);
    var miss = notice("SPOOLER 장비 TIPSY 안내", "중소벤처기업부", null, null, null);

    // when
    var hitMatch = GovSupportMatcher.match(hit);
    var missMatch = GovSupportMatcher.match(miss);

    // then
    assertThat(hitMatch.keywords()).contains("TIPS", "POOL");
    assertThat(missMatch.keywords()).doesNotContain("TIPS", "POOL");
  }
}
