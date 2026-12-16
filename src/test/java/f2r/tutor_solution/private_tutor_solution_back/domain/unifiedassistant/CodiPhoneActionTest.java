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
        "로그인이 필요하면 사용자가 직접, 끝나면 로그아웃","끝나면 결과 전체를 공유 → 코디로 보내 주세요");
    // 메일·계정 일이 아니므로 메일 규칙은 붙지 않는다
    assertThat(plan.device().get("message")).doesNotContain("광고·뉴스레터","어느 계정을 봤는지");
    assertThat(plan.summary()).doesNotContain("보내 주세요");
  }

  @Test void givenLongJobForUsersClaude_whenDelegating_thenInstructionIsNotCutAt500() {
    // given: 코디 도구로 못 하는 일을 사용자의 Claude에 넘길 때는 지시가 길 수 있다(500자 상한 제거, 2026-12-11)
    String longJob = "공개 자료로 시장 동향 보고서를 써 주세요. ".repeat(30).strip();
    // when
    var plan = CodiPhoneAction.parse(Map.of("app","ASSISTANT_3","action","DELEGATE","message",longJob),false);
    // then
    assertThat(longJob.length()).isGreaterThan(500);
    assertThat(plan.message()).isEqualTo(longJob);
  }

  @Test void givenStudentDataInLongHandoff_whenDelegating_thenPrivacyGuardStillRefuses() {
    // given: 길이 상한을 걷어도 서버 개인정보 차단은 그대로다
    var args = Map.<String, Object>of("app","ASSISTANT_3","action","DELEGATE","message","우리 학원 학생 명단을 정리해 주세요. ".repeat(20));
    // when / then
    assertThatThrownBy(() -> CodiPhoneAction.parse(args,false)).hasMessage(CodiPhoneAction.privateRefusal("학원 학생"));
  }

  @Test void givenMailTask_whenDelegating_thenAllMailAndAccountRules() {
    // given
    var args = Map.<String, Object>of("app","ASSISTANT_A","action","DELEGATE","message","받은 메일함에서 이번 주 설명회 안내 메일을 정리해 주세요.");
    // when
    var plan = CodiPhoneAction.parse(args, true);
    // then
    assertThat(plan.device().get("message")).endsWith(CodiPhoneAction.HANDOFF_RULES)
        .contains("광고·뉴스레터 제외","어느 계정을 봤는지 먼저","찾기·정리만, 보내기·결제·예약·삭제 금지");
  }

  @Test void givenPlainQuestionToAnotherAi_whenDelegating_thenOnlyAskForTheAnswerBack() {
    // given: 「피클에게 코디와 협업할 수 있는 기능을 물어봐」에 메일 규칙이 붙어 원장이 시킨 말과 달라 보인 일(2026-12-11)
    var args = Map.<String, Object>of("app","ASSISTANT_4","action","DELEGATE","message","코디와 연결해서 어떤 기능을 함께 할 수 있는지 알려 주세요.");
    // when
    var plan = CodiPhoneAction.parse(args, false);
    // then: 답 공유 한 줄만, 원장용 안내(직접 보내 주세요)는 복사되는 글에 없다
    assertThat(plan.device().get("message"))
        .isEqualTo("코디와 연결해서 어떤 기능을 함께 할 수 있는지 알려 주세요.\n\n끝나면 답을 공유 → 코디로 보내 주세요");
    assertThat(plan.device().get("message")).doesNotContain("직접 보내 주세요","뉴스레터","계정","결제");
    // 카드 글에는 지시만 보이고, 원장용 안내는 카드 아래 한 줄(화면)에서만 나온다(2026-12-11 세 번 반복 정리)
    assertThat(plan.summary()).isEqualTo("비서 4에게 맡길 지시:\n[코디 위임] 코디와 연결해서 어떤 기능을 함께 할 수 있는지 알려 주세요.");
    assertThat(plan.summary()).doesNotContain("보내 주세요");
  }

  @Test void givenModelCopiedDeviceContext_whenDelegating_thenInternalLinesAndCodesAreRemoved() {
    // given: 지시문에 기기 상태·등록 비서 목록이 그대로 들어가 「딥시크가 왜 나오나」가 된 일(2026-12-11)
    String leaked = "코디와 연결해서 어떤 기능을 함께 할 수 있는지 알려 주세요."
        + CodiPhoneAction.readinessNote(false)
        + "\n[휴대폰의 다른 비서 앱 — 이 대화·자료를 보지 못함] 「예시 비서」=ASSISTANT_A, 「다른 비서」=ASSISTANT_3, 「피클」=ASSISTANT_4";
    var args = Map.<String, Object>of("app","ASSISTANT_4","action","DELEGATE","message",leaked);
    // when
    var plan = CodiPhoneAction.parse(args, false);
    // then
    assertThat(plan.message()).isEqualTo("코디와 연결해서 어떤 기능을 함께 할 수 있는지 알려 주세요.");
    assertThat(plan.device().get("message")).doesNotContain("[기기 상태]","[기기에 등록한 비서]","ASSISTANT_",
        "다른 비서","공유로 보내기");
  }

  @Test void givenInlineCardCode_whenCleaningHandoffText_thenOnlyTheCodeIsDropped() {
    // given
    String text = "「피클」=ASSISTANT_4 에게 묻는 말: 오늘 할 일 정리 방법을 알려 줘 (phone_action)";
    // when
    String clean = CodiPhoneAction.handoffText(text);
    // then
    assertThat(clean).isEqualTo("「피클」 에게 묻는 말: 오늘 할 일 정리 방법을 알려 줘 ()");
    assertThat(CodiPhoneAction.handoffText(null)).isEmpty();
  }

  @Test void givenTaskKinds_whenChoosingRules_thenMailWebOrQuestion() {
    // given / when / then
    assertThat(CodiPhoneAction.handoffRules("지메일 받은편지함 정리")).isEqualTo(CodiPhoneAction.HANDOFF_RULES);
    assertThat(CodiPhoneAction.handoffRules("제주 항공권 가격을 찾아 줘")).isEqualTo(CodiPhoneAction.WEB_RULES);
    assertThat(CodiPhoneAction.handoffRules("너는 어떤 걸 잘해?")).isEqualTo(CodiPhoneAction.QUESTION_RULE);
  }

  @Test void givenStudentParentOrLedgerInformation_whenDelegating_thenModelToldWhatMatchedWithoutCard() {
    // given / when / then: 막되, 모델이 걸린 말을 보고 다시 쓸 수 있게 그 말을 돌려준다
    var matched = Map.of("학생: 가명나래의 여행 일정", "학생: 가명나래",
        "가명나래 어머님 상담 기록", "가명나래 어머님", "이번 달 장부와 매출을 정리해", "장부");
    matched.forEach((text, phrase) ->
      assertThatThrownBy(() -> CodiPhoneAction.parse(Map.of("app","ASSISTANT_A","action","DELEGATE","message",text), true))
          .isInstanceOf(IllegalArgumentException.class).hasMessage(CodiPhoneAction.privateRefusal(phrase))
          .hasMessageContaining("「" + phrase + "」").hasMessageContaining("assistant_task_assign"));
  }

  /** 2026-12-14 원장 실사용 문장(받아쓰기 그대로). 하지 말라는 말은 학생 자료가 아니다. */
  static final String OWNER_ROOM_REQUEST = "아 비 학교라에 질문 올리고 각 비서에게 일을 맡겨 줘. 질문: 2027년 코디 계획을 각자 조사해 주세요"
      + " … 출처 링크를 달고, 학생 이름·연락처는 쓰지 마세요.";

  @Test void givenOwnersOwnSafetyInstruction_whenCheckingPrivacy_thenNotRestricted() {
    // given
    var variants = List.of(OWNER_ROOM_REQUEST,
        "출처 링크를 달고 학생 이름·연락처는 쓰지 마세요",
        "우리 학원 학생 정보는 넣지 말고 공개 자료만 찾아 줘",
        "학생 실명이나 연락처 같은 개인정보는 빼고 정리해 줘",
        "학부모 연락처는 제외하고 설명회 일정만 찾아 줘");
    // when / then
    for (var text : variants) assertThat(CodiPhoneAction.restricted(text)).as(text).isFalse();
    var plan = CodiPhoneAction.parse(Map.of("app", "ASSISTANTS", "action", "DELEGATE",
        "message", "2027년 AI 비서 앱 동향을 조사해 출처 링크와 함께 정리해 주세요. 학생 이름·연락처는 쓰지 마세요."), true);
    assertThat(plan.message()).contains("학생 이름·연락처는 쓰지 마세요");
  }

  @Test void givenRealStudentOrParentData_whenCheckingPrivacy_thenStillRestricted() {
    // given: 가짜 이름만 쓴다
    var real = List.of("가명민수 학생 점수 85점", "학부모 010-1234-5678", "출석부 정리해 줘",
        "가명민수 학생 이름은 쓰지 마",   // 이름이 이미 글에 있다
        "학생 이름은 빼고 출결 기록을 정리해",  // 부정 뒤 실제 자료 요청
        "학생 명단을 정리해 줘");
    // when / then
    for (var text : real) assertThat(CodiPhoneAction.restricted(text)).as(text).isTrue();
    assertThat(CodiPhoneAction.privateMatch("학부모 010-1234-5678")).isEqualTo(CodiPhoneAction.CONTACT_MATCH);
    assertThat(CodiPhoneAction.privateMatch("가명민수 학생 점수 85점")).isEqualTo("가명민수 학생");
  }

  @Test void givenVerbEndingBeforeStudentWord_whenCheckingPrivacy_thenNotTakenAsName() {
    // given / when / then: 「달고 학생」의 「달고」는 이름이 아니다
    assertThat(CodiPhoneAction.restricted("링크를 달고 학생 이름은 쓰지 마세요")).isFalse();
    assertThat(CodiPhoneAction.restricted("가명나래 학생 대전 여행")).isTrue();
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
    assertThat(dial.summary()).contains("통화 버튼은 직접 누릅니다").doesNotContain("원장");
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
    assertThat(CodiPhoneAction.readinessNote(false)).contains("phone_action 직접 실행 꺼짐");
    assertThat(CodiPhoneAction.DESCRIPTION).contains("알람·타이머·일정");
  }

  @Test void givenModelLeadAndCard_whenStoredAndShownLive_thenCardTextStaysOutOfTheAnswerBody() {
    // given: 모델 글과 알람 카드
    var plan = CodiPhoneAction.parse(Map.of("app", "ALARM", "action", "SET", "when", "07:00", "target", "기상"), true);
    // when
    String stored = CodiPhoneAction.withCard("알람을 준비했어요.", plan);
    // then: 저장(모델 기록)에는 카드 내용이 남고, 방금 받은 답 화면에는 모델 글만 보인다
    assertThat(stored).isEqualTo("알람을 준비했어요.\n\n" + CodiPhoneAction.CARD_RECORD + plan.summary());
    assertThat(CodiPhoneAction.visibleReply(stored, true)).isEqualTo("알람을 준비했어요.");
  }

  @Test void givenCardOnlyReply_whenShownLiveOrReopened_thenLiveSaysSeeCardAndReopenedKeepsCardText() {
    // given: 모델이 글 없이 카드만 만들었다(다시 연 대화에는 카드가 저장되지 않는다)
    var plan = CodiPhoneAction.parse(Map.of("app", "TIMER", "action", "START", "minutes", 10), true);
    String stored = CodiPhoneAction.withCard("  ", plan);
    // when
    String live = CodiPhoneAction.visibleReply(stored, true);
    String reopened = CodiPhoneAction.visibleReply(stored, false);
    // then
    assertThat(live).isEqualTo(CodiPhoneAction.CARD_BELOW);
    assertThat(reopened).isEqualTo(plan.summary()).doesNotContain(CodiPhoneAction.CARD_RECORD);
    assertThat(CodiPhoneAction.visibleReply("그냥 답", true)).isEqualTo("그냥 답");
  }

  @Test void givenHelperConnected_whenBuildingDeviceLine_thenModelIsToldPhoneTaskCanDoItDirectlyAndCardIsFallback() {
    // given
    var connected = f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Snapshot.of(true);
    var disconnected = f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Snapshot.of(false);
    // when
    String on = CodiPhoneAction.readinessNote(true, connected);
    String off = CodiPhoneAction.readinessNote(true, disconnected);
    String noHelper = CodiPhoneAction.readinessNote(true, null);
    // then
    // then: 기기 상태는 사실만(연결 여부·할 수 있는 일·휴대폰 도구 이름), 무엇을 할지는 모델이 정한다
    assertThat(on).contains("「코디 손」 연결됨", "할 수 있는 일", "phone_task", "phone_screen_read", "phone_ask_device_assistant")
        .contains(CodiPhoneAction.readinessNote(true)).endsWith(CodiPhoneAction.CODI_SELF).doesNotContain("진행 중");
    assertThat(off).contains("「코디 손」 연결 안 됨", "phone_task를 부르면", "[연결] 카드", "같은 일을 이어 간다")
        .doesNotContain("연결됨", "할 수 있는 일");
    assertThat(noHelper).isEqualTo(CodiPhoneAction.readinessNote(true)).doesNotContain("코디 도우미");
  }

  @Test void givenHelperTurn_whenBuildingDeviceLine_thenCodiKnowsItsOwnHandsFloatingButtonAndStop() {
    // given: 원장 실사용 2026-12-16 「손이 편리한데 코디는 자기 기능을 아직 모름」
    var connected = f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Snapshot.of(true);
    var disconnected = f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Snapshot.of(false);
    // when
    String on = CodiPhoneAction.readinessNote(true, connected);
    String off = CodiPhoneAction.readinessNote(false, disconnected);
    // then: 연결 여부와 상관없이 코디 손·떠 있는 코디·정지 사실이 붙는다(사실만, 지시문 없음)
    for (String line : java.util.List.of(on, off)) {
      assertThat(line).contains("「코디 손」", "0.4.36", "「🎤 코디」", "[말하기]", "[닫기]", "[정지]", "■ 정지", "마스코트")
          .doesNotContain("하지 마세요");
    }
  }

  @Test void givenHelperConnectedOnStoreApp_whenBuildingDeviceLine_thenCardDirectRunOffIsNotReadAsPhonePermissionOff() {
    // given: 스토어 앱(phoneReady=false) + 도우미 접속 + 진행 중 작업 + 접근성 거절
    var helper = new f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Snapshot(true, true, "퍼플렉시티 설치", java.time.Instant.parse("2026-12-11T23:44:00Z"));
    // when
    String line = CodiPhoneAction.readinessNote(false, helper);
    // then
    assertThat(line).contains("「코디 손」 연결됨", "진행 중 작업 「퍼플렉시티 설치」(08:44부터)",
            "접근성 꺼짐으로 거절", "phone_action 직접 실행 꺼짐(카드는 공유로 보냄)")
        .doesNotContain("휴대폰 직접 조작 꺼짐");
  }

  @Test void givenPhoneActionDescription_whenSplittingOrCollectingWork_thenItNamesTheToolsThatSendAndCollect() {
    // given: 원장 훈련 2026-12-16 — 「2곳에 나눠 맡기고 모아 줘」「적중 리포트」「#작업 결과 정리」에 수동 DELEGATE 카드가 떴다
    // when
    String description = CodiPhoneAction.DESCRIPTION;
    // then: 수동 카드라는 사실과, 보내고 모으는 도구 이름을 사실로만 적는다
    assertThat(description).contains("수동 카드", "ask_assistants", "assistant_task_assign", "assistant_task_status", "f2r_hit_report_draft")
        .doesNotContain("하지 마세요");
  }

  @Test void givenPhoneActionDescription_thenItSaysTheUserRunsTheCard() {
    // given / when / then: 카드는 서버가 실행하지 않고 사용자가 확인해 실행한다는 사실만
    assertThat(CodiPhoneAction.DESCRIPTION).contains("카드", "서버는 실행하지 않고").doesNotContain("하지 마세요");
  }

  @Test void givenStoredCardTurn_whenReopened_thenOnlyLeadTextBecauseCardIsRedrawn() {
    // given: 일정 카드가 저장된 턴
    var plan = CodiPhoneAction.parse(Map.of("app", "CALENDAR", "action", "ADD", "target", "상담", "when", "2026-12-13T15:00"), true);
    String stored = CodiPhoneAction.withCard("", plan);
    // when
    String withCard = CodiPhoneAction.visibleReply(stored, true);
    String legacy = CodiPhoneAction.visibleReply(stored, false);
    // then: 카드가 함께 오면 카드 문구는 글에 겹치지 않는다. 카드가 없는 예전 턴만 글로 남긴다.
    assertThat(withCard).isEqualTo(CodiPhoneAction.CARD_BELOW);
    assertThat(legacy).contains("일정 「상담」 2026-12-13 15:00");
  }

  @Test
  void given_비서방_사실_when_휴대폰_영상을_올리라고_하면_then_카드로_올리고_나누는_길을_안다() {
    // given
    String rule = CodiPhoneAction.ASSISTANT_ROOM_RULE;
    // when / then: 파일 앱을 도우미로 누르지 않고 카드로, 큰 영상은 나누기 도구로
    assertThat(rule).contains("room_video_upload_card").contains("[동영상 고르기]")
        .contains("파일 앱(내 파일)").contains("assistant_room_video_split");
  }

  @Test
  void givenHandsConnected_whenReadingWhatTheyCanDo_thenAskingOtherAssistantsIsByHands() {
    // given: 2026-12-16 원장 실사용 — 코디 손이 켜져 있는데 여러 비서 묻기를 수동 위임 카드로 넘김
    String can = CodiPhoneAction.HELPER_CAN;

    // when
    boolean mentionsAsk = can.contains("ask_assistants") && can.contains("assistant_task_assign");

    // then
    assertThat(mentionsAsk).isTrue();
    assertThat(can).contains("코디 손이 그 앱들을 차례로 열어 보낸다");
  }

  @Test
  void alarmKeepsDateWhenGiven() {
    // given: 날짜가 있는 알람(예: 12/24 10:33)
    var args = Map.<String, Object>of("app", "ALARM", "action", "SET", "when", "2026-12-24T10:33", "target", "이벤트 당첨 연락 확인");
    // when
    var plan = CodiPhoneAction.parse(args, false);
    // then: 날짜를 버리지 않고 앱에 넘기며, 카드 글은 읽기 쉽게
    assertThat(plan.device()).containsEntry("when", "2026-12-24T10:33");
    assertThat(CodiPhoneAction.alarmTime("2026-12-24T9:05")).isEqualTo("2026-12-24T09:05");
    assertThat(CodiPhoneAction.alarmTime("7:30")).isEqualTo("07:30");
  }

  @Test
  void alarmRejectsBadDate() {
    // given / when / then
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> CodiPhoneAction.alarmTime("2026-13-40T10:00"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void delegateCardGoesToHandsWhenHandsAreOn() {
    // given: 코디 손이 연결된 턴
    var args = Map.<String, Object>of("app", "ASSISTANTS", "action", "DELEGATE", "message", "학원장이 코디를 간편하게 쓰는 법을 제안해 주세요.");
    // when / then: 수동 위임 카드 대신 코디 손 길로 다시 부르라는 말을 돌려준다
    assertThatThrownBy(() -> CodiMessages.withSituation("\n[기기 상태] 「코디 손」 연결됨. 할 수 있는 일: …",
        () -> CodiPhoneAction.parse(args, true)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("ask_assistants").hasMessageContaining("phone_task");
  }

  @Test
  void delegateCardStaysWhenHandsAreOff() {
    // given: 코디 손이 없는 턴
    var args = Map.<String, Object>of("app", "ASSISTANTS", "action", "DELEGATE", "message", "학원장이 코디를 간편하게 쓰는 법을 제안해 주세요.");
    // when
    var plan = CodiMessages.withSituation("\n[기기 상태] 「코디 손」 연결 안 됨.", () -> CodiPhoneAction.parse(args, true));
    // then: 지금처럼 위임 카드
    assertThat(plan.app()).isEqualTo(CodiPhoneAction.App.ASSISTANTS);
  }
}
