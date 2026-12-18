package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CodiPhonePlannerWebLinkTest {

  @Test
  void given_도우미_두뇌_when_시스템_글을_보면_then_AWS_GitHub_목표_화면_주소를_바로_열도록_안내한다() {
    // given
    String system = CodiPhonePlanner.PORTAL_SYSTEM;
    // when
    boolean hasAws = system.contains("https://console.aws.amazon.com/ec2globalview/home#Resources");
    boolean hasGithub = system.contains("https://github.com/소유자/저장소/pulls");
    // then
    assertThat(hasAws).isTrue();
    assertThat(hasGithub).isTrue();
    assertThat(system).contains("phone_open_link로 바로 엽니다");
    assertThat(system).contains("https://github.com/search?q=이름&type=repositories");
  }

  @Test
  void given_도우미_두뇌_when_시스템_글을_보면_then_공공_AI_비서의_기능과_가는_길을_안다() {
    // given
    String system = CodiPhonePlanner.PORTAL_SYSTEM;
    // when
    boolean knowsKakao = system.contains("카카오 AI 국민비서") && system.contains("com.kakao.talk");
    boolean knowsAdotAll = system.contains("sms:1532-1000?body=");
    // then
    assertThat(knowsKakao).isTrue();
    assertThat(knowsAdotAll).isTrue();
    assertThat(system).contains("본인 인증").contains("제공 가능한 서비스를 모두 알려 줘");
    assertThat(system).contains("모두의 AI 톡톡박사").contains("tel:100");
  }

  @Test
  void givenScreenRecordRequest_whenReadingPortalPrompt_thenTapsStartDirectlyWithMicrophoneSound() {
    // given / when
    String prompt = CodiPhonePlanner.PORTAL_SYSTEM;

    // then: 녹화 시작은 승인 카드 없이 직접 누르고, 목소리가 담기게 마이크 소리를 고른다(2026-12-15 실사용)
    assertThat(prompt).contains("승인 카드 없이 직접 누름", "「미디어 소리와 마이크」", "「녹화 시작」", "「녹화 중지」");
  }

  @Test
  void givenSettingsResumesLastScreen_whenReadingPortalPrompt_thenChecksTitleAndGoesBackOrSearchesBeforeDone() {
    // given: 2026-12-15 실사용 「와이파이 설정 화면 열어 줘」가 설정 앱의 마지막 화면(무선 디버깅)에서 끝남
    String prompt = CodiPhonePlanner.PORTAL_SYSTEM;
    // when / then
    assertThat(prompt).contains("마지막에 보던 화면").contains("무선 디버깅")
        .contains("phone_back으로 설정 첫 화면까지").contains("원하는 화면의 제목이 보인 뒤에만 phone_done");
  }

  @Test
  void given_도우미_두뇌_when_시스템_글을_보면_then_세_모두의_AI가_정부_민원과_기차_예매를_한다고_안다() {
    // given
    String system = CodiPhonePlanner.PORTAL_SYSTEM;
    // when
    String eumcube = system.substring(system.indexOf("- KT 이음큐브"));
    // then
    assertThat(eumcube).startsWith("- KT 이음큐브").contains("정부 민원").contains("기차(KTX) 예매");
  }

  @Test
  void givenCaptureRequest_whenReadingRules_thenCodiTakesTheShotItselfWithKeep() {
    // given / when
    String prompt = CodiPhonePlanner.PORTAL_SYSTEM;

    // then: 캡처는 코디가 phone_keep으로 직접, 캡처 단추·접근성 메뉴를 찾지 않고 원장님께 부탁하지 않는다
    org.assertj.core.api.Assertions.assertThat(prompt)
        .contains("「캡처」", "phone_keep으로 지금 화면 사진을 직접", "원장님께 캡처를 부탁(phone_wait_user)하지 않습니다", "접근성 메뉴");
  }

  @Test
  void givenRealUse1218_whenReadingPortalPrompt_thenKnowsAppsAndOwnerOrderedSendAndNumberCheck() {
    // given
    String prompt = CodiPhonePlanner.PORTAL_SYSTEM;

    // when / then: 에이닷올 화면·한계
    assertThat(prompt).contains("무엇이 궁금하세요?", "↑ 화살표", "추천·브리핑·증명서·일정·공공혜택", "맡기기",
        "문자 보내기를 아직 못 합니다", "SKT 고객일 때만");
    // 톡톡박사·Kanana·삼성 메시지·Galaxy AI
    assertThat(prompt).contains("공공시설 예약, 세금·세무", "사주·타로", "「Kanana」", "연락처에 저장하지 않은 번호",
        "설정 → Galaxy AI", "통화 스크리닝", "노트 어시스트", "오디오 지우개");
    // 지시한 보내기·번호 확인·다시 열지 않기·같은 동작·목록 읽기
    assertThat(prompt).contains("보내기 단추 한 번은 다시 묻지", "number_check", "다시 열지 않고", "「막힘:」",
        "phone_scroll로 넘기며 읽어 모읍니다");
  }

  @Test
  void givenGalaxyAiGuide_whenReadingPortalPrompt_thenKnowsFeaturesAndLaunchPathsWithinLimit() {
    // given
    String guide = CodiPhonePlanner.GALAXY_AI_GUIDE;

    // when
    String prompt = CodiPhonePlanner.PORTAL_SYSTEM;

    // then: 기능과 여는 길이 함께 있고, 캐시되는 시스템 글에 그대로 들어가며, 짧게 유지된다
    assertThat(guide).contains("서클 투 서치", "탐색 막대를 길게", "통화 스크리닝", "「통화 어시스트」", "빠른 설정창의 「통역」",
        "키보드 위 글쓰기 어시스트", "삼성 노트", "음성 녹음 앱", "삼성 인터넷", "갤러리 사진 → 포토 어시스트", "Now bar",
        "측면 버튼", "설정 → Galaxy AI");
    assertThat(prompt).contains(guide);
    assertThat(guide.length()).isLessThanOrEqualTo(CodiPhonePlanner.GALAXY_AI_GUIDE_LIMIT);
  }
}
