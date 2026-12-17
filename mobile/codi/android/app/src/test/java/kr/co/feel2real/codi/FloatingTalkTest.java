package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.UUID;
import org.json.JSONObject;
import org.junit.Test;

public class FloatingTalkTest {
  @Test
  public void givenSpokenWords_whenRequest_thenVoiceTurnInCurrentConversation() throws Exception {
    // given
    UUID id = UUID.fromString("11111111-2222-3333-4444-555555555555");
    // when
    JSONObject body = new JSONObject(FloatingTalk.request("  이 화면 요약해 줘 ", id));
    // then
    assertEquals(id.toString(), body.getString("requestId"));
    assertEquals("이 화면 요약해 줘", body.getString("message"));
    assertTrue(body.getBoolean("voiceInput"));
    assertFalse(body.has("conversationId"));
  }

  @Test
  public void givenMarkdownAnswer_whenAnswer_thenPlainTextForThatScreen() {
    // given
    String body = "{\"message\":\"## 결과\\n**3건** 찾았어요\\n- 첫째\\n- 둘째\"}";
    // when
    String shown = FloatingTalk.answer(body);
    // then
    assertEquals("결과\n3건 찾았어요\n· 첫째\n· 둘째", shown);
  }

  @Test
  public void givenEmptyOrBrokenBody_whenAnswer_thenNull() {
    // given / when / then
    assertNull(FloatingTalk.answer(""));
    assertNull(FloatingTalk.answer("{\"message\":\"  \"}"));
    assertNull(FloatingTalk.answer("<html>"));
  }

  @Test
  public void givenLongAnswer_whenAnswer_thenClipped() {
    // given
    String body = "{\"message\":\"" + "가".repeat(1000) + "\"}";
    // when
    String shown = FloatingTalk.answer(body);
    // then
    assertEquals(FloatingTalk.ANSWER_CHARS, shown.length());
    assertTrue(shown.endsWith("…"));
  }

  @Test
  public void givenServerRefusal_whenRefusal_thenItsMessageOrDefault() {
    // given / when / then
    assertEquals("이전 답변을 마친 뒤 다시 보내 주세요.", FloatingTalk.refusal("{\"message\":\"이전 답변을 마친 뒤 다시 보내 주세요.\"}"));
    assertEquals(FloatingTalk.FAILED, FloatingTalk.refusal(""));
  }

  @Test
  public void givenNoiseOrWords_whenWorthSending_thenOnlyRealWords() {
    // given / when / then
    assertFalse(FloatingTalk.worthSending(null));
    assertFalse(FloatingTalk.worthSending(" 어 "));
    assertTrue(FloatingTalk.worthSending("카톡 열어"));
  }

  @Test
  public void givenStates_whenShown_thenOnlyOverOtherAppsWithoutCallOrClose() {
    // given / when / then
    assertTrue(FloatingTalk.shown(false, true, false, false));
    assertFalse(FloatingTalk.shown(true, true, false, false));
    assertFalse(FloatingTalk.shown(false, false, false, false));
    assertFalse(FloatingTalk.shown(false, true, true, false));
    assertFalse(FloatingTalk.shown(false, true, false, true));
  }

  @Test
  public void givenSmallOrBigFingerMove_whenIsDrag_thenOnlyBigMoveDrags() {
    // given / when / then
    assertFalse(FloatingTalk.isDrag(3, 4, 10));
    assertTrue(FloatingTalk.isDrag(30, 0, 10));
  }

  @Test
  public void givenFingerMovesUpLeft_whenMoved_thenWindowMovesAwayFromBottomRightWithinScreen() {
    // given: 오른쪽 아래 기준 x=40, y=300
    // when
    int[] upLeft = FloatingTalk.moved(40, 300, -100, -200, 1000, 2000);
    int[] offScreen = FloatingTalk.moved(40, 300, 500, 900, 1000, 2000);
    // then
    assertEquals(140, upLeft[0]);
    assertEquals(500, upLeft[1]);
    assertEquals(0, offScreen[0]);
    assertEquals(0, offScreen[1]);
  }

  @Test
  public void givenListeningFailed_whenMissedLine_thenMicHintOnlyWithoutPermission() {
    // given / when
    String noMic = FloatingTalk.missed(true);
    String again = FloatingTalk.missed(false);
    // then
    assertEquals(FloatingTalk.NO_MIC, noMic);
    assertTrue(again.contains("못 들었어요"));
  }

  @Test
  public void givenTopAnchoredLine_whenFingerMovesDown_thenLineMovesDownWithinScreen() {
    // given: 위 기준 줄(TaskBubble)은 dy를 뒤집어 넘긴다
    int start = 100;
    // when
    int down = FloatingTalk.moved(0, start, 0, -50f, 0, 1000)[1];
    int pastTop = FloatingTalk.moved(0, start, 0, 500f, 0, 1000)[1];
    // then
    assertEquals(150, down);
    assertEquals(0, pastTop);
  }

  @Test
  public void givenTextAlreadyTyped_whenSpeechHeard_thenItIsAppendedNotSent() {
    // given: 입력칸에 이미 쓴 말
    String before = "피클에게";

    // when: 잠깐 쉬었다 이어서 말함
    String joined = FloatingTalk.joined(before, " 오늘 일정 물어봐 ");

    // then: 이어 붙고 보내지 않는다
    assertEquals("피클에게 오늘 일정 물어봐", joined);
  }

  @Test
  public void givenEmptyField_whenSpeechHeard_thenOnlyTheSpeech() {
    // given / when
    String joined = FloatingTalk.joined(null, "안녕");

    // then
    assertEquals("안녕", joined);
    assertEquals("안녕", FloatingTalk.joined("  ", "안녕"));
  }

  @Test
  public void givenSpeaker_whenPausingToBreathe_thenSilenceToleranceIsAtLeastThreeSeconds() {
    // given / when
    int silence = FloatingTalk.SILENCE_MS;

    // then
    assertTrue(silence >= 3000);
  }

  @Test
  public void givenManyRounds_whenDecidingToListenAgain_thenStopsAtLimit() {
    // given / when / then: 이어 말하는 동안은 다시 듣고, 한도에서 멈춘다(시끄러운 곳 대비)
    assertTrue(FloatingTalk.listenAgain(1));
    assertFalse(FloatingTalk.listenAgain(FloatingTalk.MAX_ROUNDS));
  }

  @Test
  public void givenAnswerRunning_whenInterrupting_thenStopsThatTurn() {
    // given: 코디가 답하는 중인 턴
    UUID turn = UUID.fromString("11111111-2222-3333-4444-555555555555");

    // when
    String path = FloatingTalk.stopPath(turn);

    // then: 그 턴(답과 휴대폰 일)을 멈추는 곳
    assertEquals("/api/dashboard/codi-agent/conversation/turns/11111111-2222-3333-4444-555555555555/stop", path);
  }

  @Test
  public void givenNoTurn_whenPausing_thenStopsPhoneWorkOnly() {
    // given / when / then
    assertEquals(PhoneNow.STOP_PATH, FloatingTalk.stopPath(null));
  }

  @Test
  public void givenAnswerWithSourceLink_whenShownOnPanel_thenOnlyTheSiteNameRemains() {
    // given: 웹 링크 부호가 섞인 답(원장 실사용 2026-12-16, 주식 화면 위 패널)
    String text = "종가까지 주봉은 달라집니다. ([kr.investing.com](https://kr.investing.com/equities/wemade-historical-data))\n"
        + "자세한 건 https://example.com/a 참고, `코드`도 [여기](http://x.y/z)에.";

    // when
    String shown = FloatingTalk.plain(text);

    // then: 사이트 이름만 남고 주소·부호는 보이지 않는다
    assertEquals("종가까지 주봉은 달라집니다. (kr.investing.com)\n자세한 건  참고, 코드도 여기에.", shown);
    assertFalse(shown.contains("http"));
  }

  @Test
  public void faceLabelShowsNameWithoutMicMark() {
    // given: 떠다니는 코디가 평소 상태와 게임 보기 상태
    // when: 버튼 글자를 정하면
    String idle = FloatingTalk.faceLabel(false);
    String watching = FloatingTalk.faceLabel(true);
    // then: 평소엔 마이크 없이 「코디」(그림은 옆에), 게임 볼 땐 눈 표시
    assertEquals("코디", idle);
    assertFalse(idle.contains("🎤"));
    assertEquals(GameWatch.FACE, watching);
  }

  @Test
  public void givenSpokenWords_whenStartPath_thenGoesStraightToHands() {
    // given
    String said = " 버드에게 물어봐 ";
    // when
    String path = FloatingTalk.startPath(said);
    // then: 보내기 없이 코디 손 시작 주소로(글은 주소에 맞게 바뀜)
    assertTrue(path.startsWith("/api/codi/phone/now/start?text="));
    assertFalse(path.contains(" "));
  }

  @Test
  public void givenServerLine_whenStarted_thenShowsThatLine() {
    // given
    String body = "{\"started\":true,\"line\":\"코디 손이 시작했어요: 유튜브 열기\"}";
    // when / then
    assertEquals("코디 손이 시작했어요: 유튜브 열기", FloatingTalk.started(body));
    assertEquals(FloatingTalk.FAILED, FloatingTalk.started("not json"));
  }

  @Test
  public void givenNothingHeardYet_whenListeningClosed_thenListensOnceMore() {
    // given / when / then: 말 시작 전에 닫히면 한 번만 다시, 마이크 문제·받아 적은 말이 있으면 다시 듣지 않는다
    assertTrue(FloatingTalk.listenAgainQuiet(false, false, 0));
    assertFalse(FloatingTalk.listenAgainQuiet(false, false, 1));
    assertFalse(FloatingTalk.listenAgainQuiet(true, false, 0));
    assertFalse(FloatingTalk.listenAgainQuiet(false, true, 0));
    assertTrue(FloatingTalk.RETRY_DELAY_MS >= 1000);
  }

  @Test
  public void givenRecognizerError_whenMissedLine_thenShowsWhy() {
    // given / when / then: 원인을 사람 말로 붙이고, 0이면 붙이지 않는다
    assertTrue(FloatingTalk.missed(false, 8).contains("마이크를 다른 곳에서 쓰는 중"));
    assertTrue(FloatingTalk.missed(false, 42).contains("오류 42"));
    assertEquals(FloatingTalk.missed(false), FloatingTalk.missed(false, 0));
    assertEquals(FloatingTalk.NO_MIC, FloatingTalk.missed(true, 9));
  }

  @Test
  public void givenPartialOnly_whenListeningClosedWithoutResult_thenPartialIsSent() {
    // given: 말풍선에 「유튜브 열어」가 보였는데 끝 결과 없이 닫혔다(원장 실사용 2026-12-17)
    String partial = " 유튜브 열어 ";
    // when / then: 중간 결과를 보낸다. 잡음·빈 말은 보내지 않는다
    assertEquals("유튜브 열어", FloatingTalk.fallback(partial));
    assertNull(FloatingTalk.fallback("아"));
    assertNull(FloatingTalk.fallback(null));
  }
}
