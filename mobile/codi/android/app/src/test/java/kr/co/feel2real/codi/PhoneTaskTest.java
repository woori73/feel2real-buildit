package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

/** 서버 모델의 phone_action 값 → 기기 실행 값. 낱말이 아니라 app/action 으로 고른다. 시험 값은 모두 가명이다. */
public class PhoneTaskTest {
  private static final String ROOM = "중2 예시반 공지방", TEXT = "내일 수업은 휴강입니다. 보강 일정은 따로 안내드릴게요.";

  @Test
  public void givenKakaoSend_whenValid_thenChatWithRoomAndFullText() {
    var task = PhoneTask.of("KAKAOTALK", "SEND", ROOM, TEXT);
    assertEquals(PhoneScenario.CHAT, task.scenario);
    assertEquals(ROOM, task.target);
    assertEquals(TEXT, task.message);
    assertTrue(task.describe().contains(TEXT));
  }

  @Test
  public void givenKakaoSend_whenPersonRoomOrContactOrMissing_thenNotRun() {
    assertNull(PhoneTask.of("KAKAOTALK", "SEND", ROOM, "010-0000-0000 으로 연락 주세요"));
    assertNull(PhoneTask.of("KAKAOTALK", "SEND", ROOM, "someone@example.com 로 보내 주세요"));
    assertNull(PhoneTask.of("KAKAOTALK", "SEND", "", TEXT));
    assertNull(PhoneTask.of("KAKAOTALK", "SEND", ROOM, ""));
    assertNull(PhoneTask.of("KAKAOTALK", "DELETE", ROOM, TEXT));
  }

  @Test
  public void givenRoomScreen_whenMemberCountShown_thenOnlyGroupRoomMaySend() {
    // given: 단체방은 제목 옆에 참여 인원이 보이고, 1:1 대화는 보이지 않는다(이름 규칙을 쓰지 않음).
    assertEquals(5, PhoneTask.memberCount(List.of("5")));
    assertEquals(12, PhoneTask.memberCount(List.of("메뉴", "(12)")));
    assertEquals(0, PhoneTask.memberCount(List.of("메뉴", "검색")));
    // then
    assertTrue(PhoneTask.groupRoom(5));
    assertFalse(PhoneTask.groupRoom(0));
    assertFalse(PhoneTask.groupRoom(2));
    // 「…님」「학부모님」으로 끝나는 단체방 이름도 막지 않는다(인원으로 판단).
    assertEquals(PhoneScenario.CHAT, PhoneTask.of("KAKAOTALK", "SEND", "중2 학부모님", TEXT).scenario);
    assertEquals(PhoneScenario.CHAT, PhoneTask.of("KAKAOTALK", "SEND", "선생님", TEXT).scenario);
  }

  @Test
  public void givenChangedText_whenApprovalTarget_thenDifferentSoReapprovalNeeded() {
    // given: 승인한 문장과 다른 문장
    String approved = SendApproval.target(ROOM, TEXT, "screen", 7);
    String changed = SendApproval.target(ROOM, TEXT + " 감사합니다.", "screen", 7);
    // then: 이전 승인은 새 문장에 쓰이지 않는다.
    assertNotEquals(approved, changed);
    var guard = new PhoneGuard();
    guard.start();
    guard.await(approved);
    assertFalse(guard.approve(changed));
  }

  @Test
  public void givenNoApproval_whenSend_thenNotAllowed() {
    var guard = new PhoneGuard();
    guard.start();
    // 승인 대기를 걸지 않았으면 어떤 보내기도 승인되지 않는다.
    assertFalse(guard.approve(SendApproval.target(ROOM, TEXT, "screen", 7)));
  }

  @Test
  public void givenRoomList_whenExactlyOneExactMatch_thenThatRoom() {
    var task = PhoneTask.of("KAKAOTALK", "SEND", ROOM, TEXT);
    var pick = task.pickRoom(List.of("다른 방", ROOM, "또 다른 방"));
    assertTrue(pick.unique());
    assertEquals(1, pick.index);
  }

  @Test
  public void givenRoomList_whenMissingOrSimilarNames_thenNotSentAndCandidatesShown() {
    var task = PhoneTask.of("KAKAOTALK", "SEND", ROOM, TEXT);
    // 없음
    var none = task.pickRoom(List.of("다른 방"));
    assertFalse(none.unique());
    assertTrue(task.roomNotice(none).contains("보내지 않았어요"));
    // 비슷한 이름이 여럿
    var similar = task.pickRoom(List.of(ROOM, ROOM + " (보조)", "다른 방"));
    assertFalse(similar.unique());
    assertEquals(List.of(ROOM, ROOM + " (보조)"), similar.candidates);
    assertTrue(task.roomNotice(similar).contains("후보"));
    // 같은 이름이 둘
    assertFalse(task.pickRoom(List.of(ROOM, ROOM)).unique());
  }

  @Test
  public void givenMapAndVideo_thenSearchWithModelQuery() {
    var map = PhoneTask.of("MAP", "SEARCH", "근처 조용한 카페", "");
    assertEquals(PhoneScenario.MAP, map.scenario);
    assertEquals("근처 조용한 카페", map.target);
    var video = PhoneTask.of("YOUTUBE", "SEARCH", "중학 영어 관계대명사", "");
    assertEquals(PhoneScenario.VIDEO, video.scenario);
    assertTrue(video.videoMatch("관계대명사 10분 정리"));
    assertFalse(video.videoMatch("관계대명사 광고"));
    assertFalse(video.videoMatch("수학 방정식"));
    assertNull(PhoneTask.of("MAP", "SEND", "카페", ""));
  }

  @Test
  public void givenDelegate_thenPrefixAddedAndPrivateDataBlocked() {
    var one = PhoneTask.of("ASSISTANT_A", "DELEGATE", "", "이번 주 공개 설명회 일정 찾아 줘");
    assertEquals(PhoneTask.DELEGATE_PREFIX + "이번 주 공개 설명회 일정 찾아 줘", one.message);
    assertEquals(List.of(PhoneScenario.ASSIST_A), one.assistants);
    var both = PhoneTask.of("ASSISTANTS", "DELEGATE", "", "[코디 위임] 이번 주 공개 설명회 일정 찾아 줘");
    assertEquals(List.of(PhoneScenario.ASSIST_A, PhoneScenario.ASSIST_B), both.assistants);
    assertFalse(both.message.startsWith("[코디 위임] [코디 위임]"));
    assertNull(PhoneTask.of("ASSISTANTS", "DELEGATE", "", "이번 주 학생 출결 정리해 줘"));
  }

  @Test
  public void givenRobot_thenActionMapsToCommand() {
    assertEquals(RobotCommand.START, PhoneTask.of("ROBOT", "START", "", "").robot);
    assertEquals(RobotCommand.STOP, PhoneTask.of("ROBOT", "STOP", "", "").robot);
    assertEquals(RobotCommand.DOCK, PhoneTask.of("ROBOT", "HOME", "", "").robot);
    assertNull(PhoneTask.of("ROBOT", "SEND", "", ""));
    assertNull(PhoneTask.of("UNKNOWN", "SEND", ROOM, TEXT));
  }
}
