package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.server.ResponseStatusException;

class CodiMemberPhoneTest {
  static final String SITE = "https://feel2real.co.kr";
  final AuthenticatedPrincipal member = new AuthenticatedPrincipal(70L, "member", "STUDENT");
  final AuthenticatedPrincipal second = new AuthenticatedPrincipal(71L, "second", "STUDENT");
  final AuthenticatedPrincipal pupil = new AuthenticatedPrincipal(72L, "pupil", "STUDENT");
  final CodiMemberGate gate = mock(CodiMemberGate.class);
  final PhoneTaskRunner runner = mock(PhoneTaskRunner.class);
  final CodiMemberPhoneRepository phones = mock(CodiMemberPhoneRepository.class);
  final Map<Long, CodiMemberPhoneSetting> rows = new HashMap<>();

  @BeforeEach void store() {
    when(ai.open(any())).thenReturn(true);
    when(gate.allows(member)).thenReturn(true);
    when(gate.thanks(member)).thenReturn(true);
    when(gate.allows(second)).thenReturn(true);
    when(gate.thanks(second)).thenReturn(true);
    when(phones.findById(any())).thenAnswer(call -> Optional.ofNullable(rows.get(call.<Long>getArgument(0))));
    when(phones.save(any())).thenAnswer(call -> {
      CodiMemberPhoneSetting row = call.getArgument(0);
      rows.put(row.userId, row);
      return row;
    });
    when(runner.installedApps(70L)).thenReturn(Map.of("com.nhn.android.nmap", "네이버지도", "com.kakaobank.channel", "카카오뱅크",
        "com.android.settings", "설정", "com.samsung.memo", "메모"));
  }

  final CodiMemberAi ai = mock(CodiMemberAi.class);

  private CodiMemberPhone phone(String open) {
    return new CodiMemberPhone(gate, phones, runner, ai, open, "");
  }

  @Test void givenMemberAiClosed_whenChecking_thenHandIsClosedToo() {
    // given
    when(ai.open(any())).thenReturn(false);
    // when / then
    assertThat(phone("*").open(member)).isFalse();
  }

  @Test void givenOpenList_whenChecking_thenOnlyListedMembers() {
    // given / when / then
    assertThat(phone("").open(member)).isFalse();
    assertThat(phone("70, 72").open(member)).isTrue();
    assertThat(phone("70, 72").open(second)).isFalse();
    assertThat(phone("70, 72").open(pupil)).isFalse();
    assertThat(phone("*").open(second)).isTrue();
    assertThat(phone("*").open(null)).isFalse();
  }

  @Test void givenOpenDate_whenDayArrives_thenAllMembersOpenButStillOffUntilTheyTurnItOn() {
    // given
    var phone = new CodiMemberPhone(gate, phones, runner, ai, "70", "2026-12-29");
    var before = java.time.LocalDate.of(2026, 12, 28);
    var openDay = java.time.LocalDate.of(2026, 12, 29);
    // when / then
    assertThat(phone.open(member, before)).isTrue();
    assertThat(phone.open(second, before)).isFalse();
    assertThat(phone.open(second, openDay)).isTrue();
    assertThat(phone.open(second, openDay.plusDays(30))).isTrue();
    assertThat(phone.open(pupil, openDay)).isFalse();
    assertThat(phone.open(null, openDay)).isFalse();
    assertThat(phone.view(71)).containsEntry("enabled", false);
    assertThat(new CodiMemberPhone(gate, phones, runner, ai, "", "2000-01-01").allowed(second)).isEmpty();
  }

  @Test void givenNewMember_whenPickingAndTurningOff_thenOffFirstAndPicksRemain() {
    // given
    var phone = phone("70");
    assertThat(phone.allowed(member)).isEmpty();
    // when
    phone.allow(70, List.of("com.nhn.android.nmap"));
    var on = phone.allowed(member);
    phone.off(70);
    // then
    assertThat(on).isEqualTo(Map.of("com.nhn.android.nmap", "네이버지도"));
    assertThat(phone.allowed(member)).isEmpty();
    var view = phone.view(70);
    assertThat(view).containsEntry("enabled", false).containsEntry("phoneReady", true);
    assertThat(view.get("apps").toString()).contains("네이버지도", "메모").doesNotContain("카카오뱅크", "설정");
  }

  @Test void givenMoneyMissingOrNoApp_whenAllowing_thenRefusedAndStillOff() {
    // given
    var phone = phone("70");
    // when / then
    for (var packages : List.of(List.of("com.kakaobank.channel"), List.of("com.android.settings"), List.of("not.installed"), List.<String>of()))
      assertThatThrownBy(() -> phone.allow(70, packages)).isInstanceOf(ResponseStatusException.class);
    assertThat(rows).isEmpty();
  }

  @Test void givenOffPressedWhileListingApps_whenAllowFinishesLate_thenStaysOff() {
    // given: 켜 둔 회원이 앱을 바꾸는 사이 「끄기」를 누른다
    var phone = phone("70");
    phone.allow(70, List.of("com.samsung.memo"));
    var installed = runner.installedApps(70L);
    when(runner.installedApps(70L)).thenAnswer(call -> {
      phone.off(70);
      return installed;
    });
    // when / then
    assertThatThrownBy(() -> phone.allow(70, List.of("com.nhn.android.nmap"))).hasMessageContaining("409");
    assertThat(phone.allowed(member)).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({"viva.republica.toss,토스,true", "com.shinhan.sbanking,신한 SOL뱅크,true", "com.hyundaicard.appcard,현대카드,true",
      "com.samsung.android.spay,Samsung Wallet,true", "com.android.vending,Play 스토어,true", "kr.co.feel2real.codi,코디,true",
      "com.example.x,우리은행,true", "com.chase.sig.android,Chase,true", "com.kbstar.kbbank,KB스타뱅킹,true",
      "com.kiwoom.heromts,영웅문S#,true", "com.nhn.android.blog,네이버 블로그,false", "com.google.android.apps.bard,Gemini,false", "com.facebook.katana,페이스북,false", "com.kakao.talk,카카오톡,false",
      "com.nhn.android.search,NAVER,false", "com.sec.android.app.popupcalculator,계산기,false", "com.google.android.youtube,YouTube,false"})
  void givenApp_whenJudging_thenMoneyAndSystemAppsAreRefused(String packageName, String label, boolean refused) {
    // given / when / then
    assertThat(CodiMemberPhone.refused(packageName, label)).isEqualTo(refused);
  }

  @Test void givenOtherSiteOrClosedMember_whenCallingApi_thenRefused() {
    // given
    var api = new CodiMemberPhoneController(phone("70"), List.of(SITE));
    var pick = new CodiMemberPhoneController.Pick(List.of("com.samsung.memo"));
    // when
    api.allow(member, SITE, pick);
    // then
    assertThat(rows.get(70L).enabled).isTrue();
    assertThat(api.view(second).getBody()).isEqualTo(Map.of("open", false));
    assertThatThrownBy(() -> api.allow(second, SITE, pick)).hasMessageContaining("403");
    assertThatThrownBy(() -> api.off(member, "https://evil.example")).hasMessageContaining("403");
    api.off(member, SITE);
    assertThat(rows.get(70L).enabled).isFalse();
  }
}
