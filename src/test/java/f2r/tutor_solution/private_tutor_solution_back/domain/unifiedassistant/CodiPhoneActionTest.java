package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** phone_action 입력 검사. 시험 값은 모두 가명이고 실제 번호·실명이 없다. */
class CodiPhoneActionTest {
  static final String ROOM = "중2 예시반 공지방", TEXT = "내일 수업은 휴강입니다. 보강 일정은 따로 안내드릴게요.";

  @Test void givenKakaoSend_whenValid_thenPlanCarriesRoomAndFullTextAndNeedsApproval() {
    // given / when
    var plan = CodiPhoneAction.parse(Map.of("app", "KAKAOTALK", "action", "SEND", "target", ROOM, "message", TEXT), true);
    // then
    assertThat(plan.needsApproval()).isTrue();
    assertThat(plan.device()).containsEntry("app", "KAKAOTALK").containsEntry("target", ROOM)
        .containsEntry("message", TEXT).containsEntry("record", "false");
    assertThat(plan.summary()).contains(ROOM).contains(TEXT).contains("아직 보내지 않았습니다");
  }

  @Test void givenPhoneOff_whenShareableAction_thenShareOnlyCardAndRobotRejected() {
    // 스토어 앱(직접 조작 없음)도 카드를 만든다 — 공유로 보내기만 보인다.
    var plan = CodiPhoneAction.parse(Map.of("app", "KAKAOTALK", "action", "SEND", "target", ROOM, "message", TEXT), false);
    assertThat(plan.cardStatus()).isEqualTo("phone_share_only");
    assertThat(plan.summary()).contains("[공유로 보내기]").doesNotContain("직접 실행");
    // 공유할 수 없는 로봇청소기만 거절
    assertThatThrownBy(() -> CodiPhoneAction.parse(Map.of("app", "ROBOT", "action", "START"), false))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test void givenGroupRoomNamesEndingWithHonorific_thenNotBlockedByName() {
    // 1:1 대화는 이름이 아니라 기기의 참여 인원으로 거른다. 「…님」「학부모님」 단체방은 서버가 막지 않는다.
    for (String room : List.of("나와의 채팅", "중2 학부모님", "선생님", "예시반 어머님들"))
      assertThat(CodiPhoneAction.parse(Map.of("app", "KAKAOTALK", "action", "SEND", "target", room, "message", TEXT), true).target())
          .isEqualTo(room);
  }

  @Test void givenKakaoSend_whenMissingRoomPersonRoomOrContact_thenRejected() {
    for (var args : new Map[] {
        Map.of("app", "KAKAOTALK", "action", "SEND", "target", "", "message", TEXT),
        Map.of("app", "KAKAOTALK", "action", "SEND", "target", ROOM, "message", ""),
        Map.of("app", "KAKAOTALK", "action", "SEND", "target", ROOM, "message", "010-0000-0000 으로 연락 주세요"),
        Map.of("app", "KAKAOTALK", "action", "SEND", "target", ROOM, "message", "someone@example.com 으로 보내 주세요"),
        Map.of("app", "KAKAOTALK", "action", "DELETE", "target", ROOM, "message", TEXT)}) {
      @SuppressWarnings("unchecked") Map<String, Object> a = args;
      assertThatThrownBy(() -> CodiPhoneAction.parse(a, true)).isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Test void givenDelegate_whenPrivateAcademyData_thenRejectedAndPublicSearchAllowed() {
    // 실제 학원·개인 자료(출결·학생 실명·점수)는 막는다.
    for (String s : List.of("이번 주 학생 출결 정리해 줘", "김예시 학생 점수 비교해 줘", "민수의 성적 알려 줘", "85점 받은 아이 찾아 줘"))
      assertThatThrownBy(() -> CodiPhoneAction.parse(Map.of("app", "ASSISTANTS", "action", "DELEGATE", "message", s), true))
          .as(s).isInstanceOf(IllegalArgumentException.class);
    // 「학생」 낱말만 있는 공개 검색은 통과한다.
    for (String s : List.of("고등학생 대상 입시 설명회 일정 찾아 줘", "중학생 학부모 대상 진학 설명회 찾아 줘", "수능 성적 발표일 알려 줘"))
      assertThat(CodiPhoneAction.parse(Map.of("app", "ASSISTANTS", "action", "DELEGATE", "message", s), true).message())
          .as(s).isEqualTo(s);
    var plan = CodiPhoneAction.parse(
        Map.of("app", "ASSISTANTS", "action", "DELEGATE", "message", "[코디 위임] 이번 주 공개 설명회 일정 찾아 줘", "record", true), true);
    assertThat(plan.message()).isEqualTo("이번 주 공개 설명회 일정 찾아 줘");
    assertThat(plan.summary()).contains("[코디 위임] 이번 주 공개 설명회 일정 찾아 줘");
    assertThat(plan.device()).containsEntry("record", "true");
  }

  @Test void givenRegisteredAssistant_whenPreparingDaejeonDayTrip_thenOfficialShareWithSafetyInstructions() {
    var plan = CodiPhoneAction.parse(Map.of("app","ASSISTANT_A","action","DELEGATE",
        "message","다음 주 토요일 대전 당일치기 교통과 공개 일정을 찾아 주세요."),true);
    assertThat(plan.cardStatus()).isEqualTo("phone_share_only");
    assertThat(plan.device().get("message")).contains("대전 당일치기","찾기·정리만, 보내기·결제·예약·삭제 금지",
        "광고·뉴스레터 제외","로그인이 필요하면 원장이 직접, 끝나면 로그아웃",
        "어느 계정을 봤는지 먼저","끝나면 결과 전체를 공유 → 코디로 보내 주세요");
    assertThat(plan.summary()).contains("직접 보내 주세요");
  }

  @Test void givenStudentParentOrLedgerInformation_whenDelegating_thenNoticeWithoutCard() {
    for (var text : List.of("학생: 가명나래의 여행 일정","가명나래 어머님 상담 기록","이번 달 장부와 매출을 정리해"))
      assertThatThrownBy(() -> CodiPhoneAction.parse(Map.of("app","ASSISTANT_A","action","DELEGATE","message",text), true))
          .isInstanceOf(IllegalArgumentException.class).hasMessage(CodiPhoneAction.PRIVATE_NOTICE);
  }

  @Test void givenReversibleActions_thenNoApprovalNeeded() {
    assertThat(CodiPhoneAction.parse(Map.of("app", "MAP", "action", "SEARCH", "target", "근처 카페"), true).needsApproval()).isFalse();
    assertThat(CodiPhoneAction.parse(Map.of("app", "YOUTUBE", "action", "SEARCH", "target", "관계대명사 강의"), true).needsApproval()).isFalse();
    assertThat(CodiPhoneAction.parse(Map.of("app", "ROBOT", "action", "START"), true).needsApproval()).isFalse();
  }

  @Test void givenToolList_thenPhoneActionAlwaysPresentForStableCache() {
    // 기기 상태와 상관없이 도구 목록이 같아야 시스템·도구 캐시가 깨지지 않는다.
    var names = CodiAgentPrompt.tools().stream().map(t -> t.name()).toList();
    assertThat(names).contains(CodiPhoneAction.TOOL);
    assertThat(CodiAgentPrompt.tools().stream().map(t -> t.name()).toList()).isEqualTo(names);
  }

  // ── 휴대폰 기본 기능(공식 intent, 화면 조작 없음, 시연·스토어 앱 공통) ──

  @Test void givenBasicFeatures_whenStoreAppWithoutPhoneControl_thenIntentCardsWithStructuredValues() {
    // given: 직접 조작이 꺼진 앱(스토어)도 기본 기능은 연다
    var alarm = CodiPhoneAction.parse(Map.of("app", "ALARM", "action", "SET", "when", "7:30", "target", "등원 준비"), false);
    var timer = CodiPhoneAction.parse(Map.of("app", "TIMER", "action", "START", "minutes", 5), false);
    var event = CodiPhoneAction.parse(Map.of("app", "CALENDAR", "action", "ADD", "target", "예시 학부모 상담",
        "when", "2026-12-11T15:00"), false);
    var route = CodiPhoneAction.parse(Map.of("app", "NAVIGATE", "action", "ROUTE", "target", "예시 학원"), false);
    // then
    for (var plan : List.of(alarm, timer, event, route)) {
      assertThat(plan.cardStatus()).isEqualTo("phone_intent");
      assertThat(plan.needsApproval()).isFalse();
      assertThat(plan.device()).containsKeys("app", "action", "target", "message", "record");
    }
    assertThat(alarm.device()).containsEntry("when", "07:30").doesNotContainKey("minutes");
    assertThat(timer.device()).containsEntry("minutes", "5").doesNotContainKey("when");
    assertThat(event.device()).containsEntry("when", "2026-12-11T15:00").containsEntry("minutes", "60");
    assertThat(event.summary()).contains("예시 학부모 상담", "2026-12-11 15:00", "저장을 누르면");
    assertThat(route.summary()).startsWith("길 안내: 예시 학원");
  }

  @Test void givenSmsEmailDial_whenNoNumberOrAddress_thenComposeCardAndRecipientPickedOnDevice() {
    var sms = CodiPhoneAction.parse(Map.of("app", "SMS", "action", "COMPOSE", "target", "예시 어머님", "message", TEXT), false);
    var mail = CodiPhoneAction.parse(Map.of("app", "EMAIL", "action", "COMPOSE", "target", "예시 학부모",
        "subject", "설명회 안내", "message", TEXT), false);
    var dial = CodiPhoneAction.parse(Map.of("app", "PHONE", "action", "DIAL", "target", "예시 어머님"), false);
    assertThat(sms.summary()).contains(TEXT, "연락처에서 고르고", "아직 보내지 않았습니다");
    assertThat(mail.device()).containsEntry("subject", "설명회 안내");
    assertThat(dial.summary()).contains("통화 버튼은 원장님이 누릅니다");
    assertThat(dial.device()).containsEntry("message", "");
  }

  @Test void givenBasicFeatures_whenNumberAddressOrBadValue_thenRejected() {
    for (var args : new Map[] {
        Map.of("app", "SMS", "action", "COMPOSE", "target", "010-0000-0000", "message", TEXT),
        Map.of("app", "SMS", "action", "COMPOSE", "target", "예시", "message", "010 0000 0000 으로 연락 주세요"),
        Map.of("app", "EMAIL", "action", "COMPOSE", "target", "someone@example.com", "message", TEXT),
        Map.of("app", "PHONE", "action", "DIAL", "target", "01000000000"),
        Map.of("app", "SMS", "action", "COMPOSE", "target", "예시"),
        Map.of("app", "ALARM", "action", "SET", "when", "아침"),
        Map.of("app", "TIMER", "action", "START", "minutes", 0),
        Map.of("app", "CALENDAR", "action", "ADD", "target", "상담", "when", "금요일 3시"),
        Map.of("app", "CALENDAR", "action", "ADD", "when", "2026-12-11T15:00"),
        Map.of("app", "NAVIGATE", "action", "ROUTE", "target", ""),
        Map.of("app", "PHONE", "action", "SEND")}) {
      @SuppressWarnings("unchecked") Map<String, Object> a = args;
      assertThatThrownBy(() -> CodiPhoneAction.parse(a, true)).as(a.toString()).isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Test void givenSchemaAndRules_thenBasicFeaturesDescribedWithoutContactValues() {
    assertThat(CodiPhoneAction.schema()).containsKeys("when", "minutes", "subject");
    assertThat(CodiPhoneAction.readinessNote(false)).contains("휴대폰 직접 조작 꺼짐", "알람·타이머·일정");
  }

  // ── 말로 앱 찾아 켜기(APP OPEN): 이름만 기기로 가고, 설치된 앱 목록은 기기 밖으로 나가지 않는다 ──
  @Test void givenOpenApp_whenPhoneOff_thenOpenAppCardWithNameOnlyAndNoApproval() {
    // given: 직접 조작이 꺼진 앱(스토어)에서도 앱 열기는 쓸 수 있다.
    var args = Map.<String, Object>of("app", "APP", "action", "OPEN", "target", "카카오맵");
    // when
    var plan = CodiPhoneAction.parse(args, false);
    // then
    assertThat(plan.cardStatus()).isEqualTo("phone_open_app");
    assertThat(plan.needsApproval()).isFalse();
    assertThat(plan.device()).containsEntry("app", "APP").containsEntry("action", "OPEN")
        .containsEntry("target", "카카오맵").containsEntry("message", "");
    assertThat(plan.summary()).contains("앱 열기", "카카오맵", "휴대폰 밖으로 보내지 않습니다");
  }

  @Test void givenOpenApp_whenCategoryWordWithMessage_thenMessageDroppedAndNameKept() {
    // given: 모델이 message 를 붙여도 기기로는 이름만 간다.
    var args = Map.<String, Object>of("app", "APP", "action", "OPEN", "target", " 배달앱 ", "message", "아무 말");
    // when
    var plan = CodiPhoneAction.parse(args, true);
    // then
    assertThat(plan.target()).isEqualTo("배달앱");
    assertThat(plan.message()).isEmpty();
  }

  @Test void givenOpenApp_whenWrongActionEmptyLongOrContact_thenRejected() {
    // given
    for (var args : List.<Map<String, Object>>of(
        Map.of("app", "APP", "action", "SEND", "target", "카카오톡"),
        Map.of("app", "APP", "action", "OPEN", "target", ""),
        Map.of("app", "APP", "action", "OPEN", "target", "가".repeat(41)),
        Map.of("app", "APP", "action", "OPEN", "target", "010-0000-0000"))) {
      // when / then
      assertThatThrownBy(() -> CodiPhoneAction.parse(args, true)).as(args.toString())
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Test void givenSchemaAndRules_thenOpenAppDescribedForModel() {
    // given / when
    var schema = CodiPhoneAction.schema();
    // then
    assertThat(schema.get("app").get("enum").toString()).contains("APP");
    assertThat(schema.get("action").get("enum").toString()).contains("OPEN");
    assertThat(CodiPhoneAction.DESCRIPTION).contains("app=APP", "action=OPEN");
    assertThat(CodiPhoneAction.readinessNote(false)).contains("APP OPEN");
  }
}
